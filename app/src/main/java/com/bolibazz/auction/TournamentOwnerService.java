package com.bolibazz.auction;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.LogoImages;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.viewer.ViewerService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organizer and allow-listed viewer operations for standalone tournament owners. */
@Service
public class TournamentOwnerService {

    public record OwnerView(UUID id, String name, String photoUrl) {
    }

    private final TournamentService tournaments;
    private final TournamentOwnerRepository owners;
    private final ImageRepository images;
    private final ViewerService viewer;
    private final Audit audit;

    public TournamentOwnerService(TournamentService tournaments, TournamentOwnerRepository owners,
                                  ImageRepository images, ViewerService viewer, Audit audit) {
        this.tournaments = tournaments;
        this.owners = owners;
        this.images = images;
        this.viewer = viewer;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<OwnerView> list(SessionUser user, UUID tid) {
        tournaments.owned(user, tid);
        return owners.list(tid).stream().map(TournamentOwnerService::view).toList();
    }

    @Transactional
    public OwnerView create(SessionUser user, UUID tid, String rawName, byte[] photoBytes) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        String name = cleanName(rawName);
        if (owners.existsByName(tid, name, null)) {
            throw new ApiException(HttpStatus.CONFLICT, "OWNER_NAME_TAKEN",
                    name + " is already registered as an owner.");
        }
        UUID imageId = null;
        if (photoBytes != null && photoBytes.length > 0) {
            ImageRepository.Image img = LogoImages.process(photoBytes);
            imageId = Ids.newId();
            images.insert(imageId, tid, "PHOTO", img);
        }
        UUID id = Ids.newId();
        owners.insert(id, tid, name, imageId);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "OWNER_REGISTERED", "tournament_owner", id, null,
                Map.of("name", name));
        return view(owners.find(tid, id).orElseThrow());
    }

    @Transactional
    public OwnerView setPhoto(SessionUser user, UUID tid, UUID ownerId, byte[] photoBytes) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        var owner = owners.find(tid, ownerId).orElseThrow(TournamentOwnerService::notFound);
        ImageRepository.Image img = LogoImages.process(photoBytes);
        UUID imageId = Ids.newId();
        images.insert(imageId, tid, "PHOTO", img);
        owners.setPhoto(tid, ownerId, imageId);
        if (owner.photoImageId() != null) {
            images.delete(tid, owner.photoImageId());
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "OWNER_PHOTO_SET", "tournament_owner", ownerId, null,
                Map.of("sha256", img.sha256()));
        return view(owners.find(tid, ownerId).orElseThrow());
    }

    @Transactional
    public OwnerView removePhoto(SessionUser user, UUID tid, UUID ownerId) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        var owner = owners.find(tid, ownerId).orElseThrow(TournamentOwnerService::notFound);
        if (owner.photoImageId() != null) {
            owners.setPhoto(tid, ownerId, null);
            images.delete(tid, owner.photoImageId());
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "OWNER_PHOTO_REMOVED", "tournament_owner", ownerId, null, null);
        }
        return view(owners.find(tid, ownerId).orElseThrow());
    }

    @Transactional
    public void delete(SessionUser user, UUID tid, UUID ownerId) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        var owner = owners.find(tid, ownerId).orElseThrow(TournamentOwnerService::notFound);
        owners.delete(tid, ownerId);
        if (owner.photoImageId() != null) {
            images.delete(tid, owner.photoImageId());
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "OWNER_REMOVED", "tournament_owner", ownerId,
                Map.of("name", owner.name()), null);
    }

    @Transactional(readOnly = true)
    public ImageRepository.Image photo(SessionUser user, UUID tid, UUID ownerId) {
        tournaments.owned(user, tid);
        var owner = owners.find(tid, ownerId).orElseThrow(TournamentOwnerService::notFound);
        return photoOf(tid, owner);
    }

    @Transactional(readOnly = true)
    public ImageRepository.Image publicPhoto(String code, UUID ownerId) {
        UUID tid = viewer.resolve(code).tournamentId();
        var owner = owners.find(tid, ownerId).orElseThrow(TournamentOwnerService::photoNotFound);
        return photoOf(tid, owner);
    }

    private ImageRepository.Image photoOf(UUID tid, TournamentOwnerRepository.OwnerRow owner) {
        if (owner.photoImageId() == null) {
            throw photoNotFound();
        }
        return images.find(tid, owner.photoImageId()).orElseThrow(TournamentOwnerService::photoNotFound);
    }

    static OwnerView view(TournamentOwnerRepository.OwnerRow o) {
        String photoUrl = o.photoSha() == null ? null
                : "/api/v1/tournaments/" + o.tournamentId() + "/owners/" + o.id() + "/photo?v=" + o.photoSha().substring(0, 12);
        return new OwnerView(o.id(), o.name(), photoUrl);
    }

    private static String cleanName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (name.isEmpty() || name.length() > 80) {
            throw ApiException.unprocessable("OWNER_NAME_INVALID", "Owner names must be 1 to 80 characters.");
        }
        return name;
    }

    private static ApiException notFound() {
        return ApiException.notFound("OWNER_NOT_FOUND", "Owner not found.");
    }

    private static ApiException photoNotFound() {
        return ApiException.notFound("OWNER_PHOTO_NOT_FOUND", "This owner has no photo.");
    }
}
