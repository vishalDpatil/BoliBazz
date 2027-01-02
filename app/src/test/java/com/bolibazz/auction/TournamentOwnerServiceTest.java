package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.TournamentOwnerRepository.OwnerRow;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.viewer.ViewerService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class TournamentOwnerServiceTest {

    private static byte[] validPng() throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static TournamentRow activeTournament(UUID tid, UUID ownerId) {
        return new TournamentRow(tid, ownerId, "Cup", "SETUP", "CODE1", 1, "TOK",
                null, null, null, null, null, Instant.now(), 1);
    }

    @Test
    void coversAllOwnerCrudAndPhotoBranches() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tid = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID oldImgId = UUID.randomUUID();
        SessionUser user = new SessionUser(userId, "org", false, 1);
        byte[] png = validPng();
        String sha = "abcdef0123456789abcdef0123456789";
        ImageRepository.Image storedImg = new ImageRepository.Image(oldImgId, "image/png", 16, 16, sha, png);

        TournamentService tournaments = mock(TournamentService.class);
        TournamentOwnerRepository owners = mock(TournamentOwnerRepository.class);
        ImageRepository images = mock(ImageRepository.class);
        ViewerService viewer = mock(ViewerService.class);
        Audit audit = mock(Audit.class);
        TournamentOwnerService svc = new TournamentOwnerService(tournaments, owners, images, viewer, audit);

        when(tournaments.owned(user, tid)).thenReturn(activeTournament(tid, userId));
        when(tournaments.ownedForUpdate(user, tid)).thenReturn(activeTournament(tid, userId));

        OwnerRow withPhoto = new OwnerRow(ownerId, tid, "Alice", oldImgId, sha, Instant.now());
        OwnerRow withoutPhoto = new OwnerRow(ownerId, tid, "Bob", null, null, Instant.now());

        // list (with and without photo)
        when(owners.list(tid)).thenReturn(List.of(withPhoto, withoutPhoto));
        var listed = svc.list(user, tid);
        assertThat(listed).hasSize(2);
        assertThat(listed.get(0).photoUrl()).contains("/owners/" + ownerId + "/photo?v=abcdef012345");
        assertThat(listed.get(1).photoUrl()).isNull();

        // create: invalid names (null, blank, >80)
        assertThatThrownBy(() -> svc.create(user, tid, null, null))
                .isInstanceOf(ApiException.class).hasMessageContaining("1 to 80");
        assertThatThrownBy(() -> svc.create(user, tid, "   ", null))
                .isInstanceOf(ApiException.class).hasMessageContaining("1 to 80");
        assertThatThrownBy(() -> svc.create(user, tid, "x".repeat(81), null))
                .isInstanceOf(ApiException.class).hasMessageContaining("1 to 80");

        // create: name taken
        when(owners.existsByName(tid, "Alice", null)).thenReturn(true);
        assertThatThrownBy(() -> svc.create(user, tid, "  Alice  ", null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.CONFLICT);

        // create: without photo (null and empty array)
        when(owners.existsByName(tid, "Bob", null)).thenReturn(false);
        when(owners.find(eq(tid), any())).thenReturn(Optional.of(withoutPhoto));
        assertThat(svc.create(user, tid, "Bob", null).name()).isEqualTo("Bob");
        assertThat(svc.create(user, tid, "Bob", new byte[0]).name()).isEqualTo("Bob");
        verify(images, never()).insert(any(), any(), any(), any());

        // create: with photo
        when(owners.existsByName(tid, "Cara", null)).thenReturn(false);
        when(owners.find(eq(tid), any())).thenReturn(Optional.of(withPhoto));
        assertThat(svc.create(user, tid, "Cara", png).photoUrl()).isNotNull();
        verify(images).insert(any(), eq(tid), eq("PHOTO"), any());

        // setPhoto: not found
        when(owners.find(tid, ownerId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.setPhoto(user, tid, ownerId, png))
                .isInstanceOf(ApiException.class);

        // setPhoto: replacing existing photo
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withPhoto));
        assertThat(svc.setPhoto(user, tid, ownerId, png).photoUrl()).isNotNull();
        verify(images).delete(tid, oldImgId);

        // setPhoto: adding first photo (no previous photoImageId)
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withoutPhoto));
        assertThat(svc.setPhoto(user, tid, ownerId, png).name()).isEqualTo("Bob");

        // removePhoto: not found
        when(owners.find(tid, ownerId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.removePhoto(user, tid, ownerId))
                .isInstanceOf(ApiException.class);

        // removePhoto: no photo (no-op)
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withoutPhoto));
        assertThat(svc.removePhoto(user, tid, ownerId).photoUrl()).isNull();

        // removePhoto: has photo
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withPhoto));
        svc.removePhoto(user, tid, ownerId);
        verify(owners).setPhoto(tid, ownerId, null);

        // delete: not found
        when(owners.find(tid, ownerId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.delete(user, tid, ownerId))
                .isInstanceOf(ApiException.class);

        // delete: without photo
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withoutPhoto));
        svc.delete(user, tid, ownerId);
        verify(owners).delete(tid, ownerId);

        // delete: with photo
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withPhoto));
        svc.delete(user, tid, ownerId);

        // photo: owner missing / no photo / found
        when(owners.find(tid, ownerId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.photo(user, tid, ownerId)).isInstanceOf(ApiException.class);
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withoutPhoto));
        assertThatThrownBy(() -> svc.photo(user, tid, ownerId)).isInstanceOf(ApiException.class);
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withPhoto));
        when(images.find(tid, oldImgId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.photo(user, tid, ownerId)).isInstanceOf(ApiException.class);
        when(images.find(tid, oldImgId)).thenReturn(Optional.of(storedImg));
        assertThat(svc.photo(user, tid, ownerId).sha256()).isEqualTo(sha);

        // publicPhoto: owner missing / found
        when(viewer.resolve("CODE1")).thenReturn(new ViewerService.Resolved(tid, "Cup"));
        when(owners.find(tid, ownerId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.publicPhoto("CODE1", ownerId)).isInstanceOf(ApiException.class);
        when(owners.find(tid, ownerId)).thenReturn(Optional.of(withPhoto));
        assertThat(svc.publicPhoto("CODE1", ownerId).sha256()).isEqualTo(sha);
    }
}
