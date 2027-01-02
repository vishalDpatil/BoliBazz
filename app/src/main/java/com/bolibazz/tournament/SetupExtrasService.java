package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.PriceGroupRepository.PriceGroup;
import com.bolibazz.tournament.TournamentDtos.TeamView;
import com.bolibazz.tournament.rules.RulesValidator;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Price groups (BR-SET-04) and team logos (LLD 4.5). */
@Service
public class SetupExtrasService {

    public record PriceGroupRequest(String name, Integer price) {
    }

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("d MMM yyyy 'at' HH:mm", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    private final TournamentService tournaments;
    private final PriceGroupRepository groups;
    private final RulesRepository rules;
    private final TeamRepository teams;
    private final ImageRepository images;
    private final Audit audit;

    public SetupExtrasService(TournamentService tournaments, PriceGroupRepository groups, RulesRepository rules,
                              TeamRepository teams, ImageRepository images, Audit audit) {
        this.tournaments = tournaments;
        this.groups = groups;
        this.rules = rules;
        this.teams = teams;
        this.images = images;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- price groups

    @Transactional(readOnly = true)
    public List<PriceGroup> listGroups(SessionUser user, UUID tid) {
        tournaments.owned(user, tid);
        return groups.list(tid);
    }

    @Transactional
    public PriceGroup addGroup(SessionUser user, UUID tid, PriceGroupRequest body) {
        TournamentRow t = editableGroups(user, tid);
        String name = groupName(body);
        int price = groupPrice(body);
        List<PriceGroup> current = groups.list(tid);
        requireUniqueName(current, name, null);
        Map<String, Integer> after = prices(current);
        after.put(name, price);
        requireValidRules(tid, after);
        UUID id = Ids.newId();
        groups.insert(id, t.id(), name, price);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PRICE_GROUP_ADDED", "price_group", id, null,
                Map.of("name", name, "price", price));
        return find(tid, id);
    }

    @Transactional
    public PriceGroup updateGroup(SessionUser user, UUID tid, UUID groupId, PriceGroupRequest body, int expectedVersion) {
        editableGroups(user, tid);
        List<PriceGroup> current = groups.list(tid);
        PriceGroup old = current.stream().filter(g -> g.id().equals(groupId)).findFirst().orElseThrow(SetupExtrasService::groupNotFound);
        String name = groupName(body);
        int price = groupPrice(body);
        requireUniqueName(current, name, groupId);
        Map<String, Integer> after = prices(current);
        after.remove(old.name());
        after.put(name, price);
        requireValidRules(tid, after);
        if (!groups.update(tid, groupId, name, price, expectedVersion)) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION", "Someone saved changes in another tab. Reload to see them.");
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PRICE_GROUP_UPDATED", "price_group", groupId,
                Map.of("name", old.name(), "price", old.price()), Map.of("name", name, "price", price));
        return find(tid, groupId);
    }

    /** Module 2 adds: refuse while players are assigned to the group. */
    @Transactional
    public void deleteGroup(SessionUser user, UUID tid, UUID groupId) {
        editableGroups(user, tid);
        List<PriceGroup> current = groups.list(tid);
        PriceGroup old = current.stream().filter(g -> g.id().equals(groupId)).findFirst().orElseThrow(SetupExtrasService::groupNotFound);
        Map<String, Integer> after = prices(current);
        after.remove(old.name());
        requireValidRules(tid, after);
        groups.delete(tid, groupId);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PRICE_GROUP_DELETED", "price_group", groupId,
                Map.of("name", old.name(), "price", old.price()), null);
    }

    private TournamentRow editableGroups(SessionUser user, UUID tid) {
        TournamentRow t = tournaments.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (t.auctionStartedAt() != null) { // C-38
            throw ApiException.unprocessable("FIELD_LOCKED",
                    "Locked because the auction started on " + WHEN.format(t.auctionStartedAt()) + ".");
        }
        return t;
    }

    /** A group change may make the purse too small for the cheapest squad (V-04). */
    private void requireValidRules(UUID tid, Map<String, Integer> prices) {
        RulesValidator.Result r = RulesValidator.validate(rules.find(tid).orElseThrow().rules(), prices);
        if (!r.valid()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "RULES_INVALID", r.violations().get(0).message(),
                    r.violations(), Map.of());
        }
    }

    private PriceGroup find(UUID tid, UUID id) {
        return groups.list(tid).stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
    }

    private static Map<String, Integer> prices(List<PriceGroup> list) {
        Map<String, Integer> m = new LinkedHashMap<>();
        list.forEach(g -> m.put(g.name(), g.price()));
        return m;
    }

    private static void requireUniqueName(List<PriceGroup> current, String name, UUID except) {
        if (current.stream().anyMatch(g -> !g.id().equals(except) && g.name().equalsIgnoreCase(name))) {
            throw groupInvalid("name", "PRICE_GROUP_NAME_TAKEN", "There's already a price group called " + name + ".");
        }
    }

    private static String groupName(PriceGroupRequest body) {
        String name = body == null || body.name() == null ? "" : body.name().trim().replaceAll("\\s+", " ");
        if (name.isEmpty() || name.length() > 30) {
            throw groupInvalid("name", "PRICE_GROUP_NAME_INVALID", "Price group names must be 1 to 30 characters.");
        }
        return name;
    }

    private static int groupPrice(PriceGroupRequest body) {
        Integer p = body == null ? null : body.price();
        if (p == null || p <= 0 || p > RulesValidator.MAX_AMOUNT) {
            throw groupInvalid("price", "MUST_BE_POSITIVE", "The price must be more than 0.");
        }
        return p;
    }

    private static ApiException groupInvalid(String field, String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message, List.of(Violation.of(field, code, message)), Map.of());
    }

    private static ApiException groupNotFound() {
        return ApiException.notFound("PRICE_GROUP_NOT_FOUND", "Price group not found.");
    }

    // ---------------------------------------------------------------- logos

    @Transactional
    public TeamView setLogo(SessionUser user, UUID tid, UUID teamId, byte[] upload) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        TeamRepository.TeamRow team = teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound);
        ImageRepository.Image img = LogoImages.process(upload);
        UUID imageId = Ids.newId();
        images.insert(imageId, tid, "LOGO", img);
        teams.setLogo(tid, teamId, imageId);
        if (team.logoImageId() != null) {
            images.delete(tid, team.logoImageId());
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEAM_LOGO_SET", "team", teamId, null, Map.of("sha256", img.sha256()));
        return TournamentService.teamView(teams.find(tid, teamId).orElseThrow());
    }

    @Transactional
    public TeamView removeLogo(SessionUser user, UUID tid, UUID teamId) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        TeamRepository.TeamRow team = teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound);
        if (team.logoImageId() != null) {
            teams.setLogo(tid, teamId, null);
            images.delete(tid, team.logoImageId());
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEAM_LOGO_REMOVED", "team", teamId, null, null);
        }
        return TournamentService.teamView(teams.find(tid, teamId).orElseThrow());
    }

    @Transactional(readOnly = true)
    public ImageRepository.Image logo(SessionUser user, UUID tid, UUID teamId) {
        tournaments.owned(user, tid);
        return logoOf(tid, teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound));
    }

    public ImageRepository.Image logoOf(UUID tid, TeamRepository.TeamRow team) {
        if (team.logoImageId() == null) {
            throw ApiException.notFound("LOGO_NOT_FOUND", "This team has no logo.");
        }
        return images.find(tid, team.logoImageId()).orElseThrow(() -> ApiException.notFound("LOGO_NOT_FOUND", "This team has no logo."));
    }

    // ---------------------------------------------------------------- owner photos

    @Transactional
    public TeamView setOwnerPhoto(SessionUser user, UUID tid, UUID teamId, byte[] upload) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        TeamRepository.TeamRow team = teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound);
        ImageRepository.Image img = LogoImages.process(upload);
        UUID imageId = Ids.newId();
        images.insert(imageId, tid, "PHOTO", img);
        teams.setOwnerPhoto(tid, teamId, imageId);
        if (team.ownerPhotoImageId() != null) {
            images.delete(tid, team.ownerPhotoImageId());
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEAM_OWNER_PHOTO_SET", "team", teamId, null, Map.of("sha256", img.sha256()));
        return TournamentService.teamView(teams.find(tid, teamId).orElseThrow());
    }

    @Transactional
    public TeamView removeOwnerPhoto(SessionUser user, UUID tid, UUID teamId) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        TeamRepository.TeamRow team = teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound);
        if (team.ownerPhotoImageId() != null) {
            teams.setOwnerPhoto(tid, teamId, null);
            images.delete(tid, team.ownerPhotoImageId());
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEAM_OWNER_PHOTO_REMOVED", "team", teamId, null, null);
        }
        return TournamentService.teamView(teams.find(tid, teamId).orElseThrow());
    }

    @Transactional(readOnly = true)
    public ImageRepository.Image ownerPhoto(SessionUser user, UUID tid, UUID teamId) {
        tournaments.owned(user, tid);
        TeamRepository.TeamRow team = teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound);
        if (team.ownerPhotoImageId() == null) {
            throw ApiException.notFound("OWNER_PHOTO_NOT_FOUND", "This team has no owner photo.");
        }
        return images.find(tid, team.ownerPhotoImageId())
                .orElseThrow(() -> ApiException.notFound("OWNER_PHOTO_NOT_FOUND", "This team has no owner photo."));
    }

    private static ApiException teamNotFound() {
        return ApiException.notFound("TEAM_NOT_FOUND", "Team not found.");
    }

}
