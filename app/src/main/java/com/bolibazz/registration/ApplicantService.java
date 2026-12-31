package com.bolibazz.registration;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantDtos.*;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.RefundRepository.RefundRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.LogoImages;
import com.bolibazz.tournament.PriceGroupRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration, cash payment, approval, price groups, withdrawal and refunds (LLD 07). Public registration
 * methods take a token or viewer code, never a session; organizer methods resolve ownership through
 * {@link TournamentService#owned} exactly as module 1 does, so isolation (BR-ACC-02) is identical everywhere.
 */
@Service
public class ApplicantService {

    private final TournamentService tournamentService;
    private final TournamentRepository tournaments;
    private final RulesRepository rules;
    private final PriceGroupRepository priceGroups;
    private final ApplicantRepository applicants;
    private final RefundRepository refunds;
    private final ImageRepository images;
    private final Audit audit;

    public ApplicantService(TournamentService tournamentService, TournamentRepository tournaments, RulesRepository rules,
                            PriceGroupRepository priceGroups, ApplicantRepository applicants, RefundRepository refunds,
                            ImageRepository images, Audit audit) {
        this.tournamentService = tournamentService;
        this.tournaments = tournaments;
        this.rules = rules;
        this.priceGroups = priceGroups;
        this.applicants = applicants;
        this.refunds = refunds;
        this.images = images;
        this.audit = audit;
    }

    // ================================================================== public registration

    @Transactional(readOnly = true)
    public RegistrationInfo registrationInfo(String token) {
        TournamentRow t = byToken(token);
        Rules r = currentRules(t.id());
        return new RegistrationInfo(t.name(), r.registrationFeeInr(), r.photoRequired());
    }

    @Transactional
    public RegisterResult register(String token, String rawName, String rawPhone, boolean declaredBatting,
                                   boolean declaredBowling, String rawSubmittedBy, String rawJerseySize, byte[] photo) {
        TournamentRow t = byToken(token);
        Rules r = currentRules(t.id());
        String name = cleanName(rawName);
        String phone = cleanPhone(rawPhone);
        requireSkill(declaredBatting, declaredBowling);
        String submittedBy = "HELPER".equalsIgnoreCase(rawSubmittedBy) ? "HELPER" : "SELF";
        String jerseySize = cleanJerseySize(rawJerseySize);
        if (applicants.existsActiveByNameAndPhone(t.id(), name, phone)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_APPLICANT",
                    "A player with this name and phone number is already registered for this tournament.");
        }
        if (r.photoRequired() && (photo == null || photo.length == 0)) {
            throw ApiException.unprocessable("PHOTO_REQUIRED", "Add a photo to submit your application.");
        }
        UUID id = Ids.newId();
        UUID statusToken = Ids.newId();
        applicants.insert(id, t.id(), name, phone, declaredBatting, declaredBowling, submittedBy, jerseySize);
        applicants.setStatusToken(t.id(), id, statusToken);
        if (photo != null && photo.length > 0) {
            ImageRepository.Image img = LogoImages.process(photo); // same crop-square + strip-metadata pipeline (BR-REG-06)
            UUID imageId = Ids.newId();
            images.insert(imageId, t.id(), "PHOTO", img);
            applicants.setPhoto(t.id(), id, imageId);
        }
        audit.record(t.id(), Audit.Actor.SYSTEM, null, "APPLICANT_SUBMITTED", "applicant", id, null,
                Map.of("name", name, "submittedBy", submittedBy));
        return new RegisterResult(id, "Submitted \u2013 pay the organizer \u20B9" + fmt(r.registrationFeeInr()) + " in cash",
                statusToken);
    }

    @Transactional(readOnly = true)
    public RegistrationStatus registrationStatus(String token, UUID statusToken) {
        TournamentRow t = byToken(token);
        ApplicantRow a = applicants.findByStatusToken(t.id(), statusToken)
                .orElseThrow(ApplicantService::statusTokenInvalid);
        Rules r = currentRules(t.id());
        String statusLabel = switch (a.status()) {
            case "SUBMITTED" -> r.registrationFeeInr() > 0 ? "Payment verification pending" : "Approval pending";
            case "PAYMENT_VERIFIED" -> "Payment confirmed";
            case "APPROVED" -> "Approved for auction";
            case "REJECTED" -> "Not approved";
            case "RELEASED" -> "Released";
            case "WITHDRAWN" -> "Withdrawn";
            default -> a.status();
        };
        String message = switch (a.status()) {
            case "SUBMITTED" -> r.registrationFeeInr() > 0
                    ? "Pay the organizer \u20B9" + fmt(r.registrationFeeInr()) + " in cash. The organizer will confirm your payment and review your application."
                    : "Your application has been submitted and is waiting for the organizer to review it.";
            case "PAYMENT_VERIFIED" -> "Your cash payment has been confirmed. The organizer will approve your player role shortly.";
            case "APPROVED" -> "You are approved for the tournament auction.";
            case "REJECTED" -> "Your application was not approved. Contact the organizer if you have questions.";
            case "RELEASED" -> "Your application was released before approval. Contact the organizer about any fee refund.";
            case "WITHDRAWN" -> "You have been withdrawn from this tournament. Contact the organizer if needed.";
            default -> "Contact the organizer for more information.";
        };
        return new RegistrationStatus(a.name(), a.status(), statusLabel, message, r.registrationFeeInr(),
                a.declaredBatting(), a.declaredBowling(), a.jerseySize(), a.createdAt(),
                a.paymentVerifiedAt(), a.approvedAt());
    }

    static ApiException statusTokenInvalid() {
        return ApiException.notFound("STATUS_TOKEN_INVALID",
                "This payment status link isn't active. Check your receipt link with the organizer.");
    }

    /** Gated on APPROVED (E-45): a pending, rejected, released or withdrawn applicant's photo is never public. */
    @Transactional(readOnly = true)
    public ImageRepository.Image approvedPhoto(UUID tournamentId, UUID applicantId) {
        ApplicantRow a = applicants.find(tournamentId, applicantId).orElseThrow(ApplicantService::photoNotFound);
        if (!"APPROVED".equals(a.status()) || a.photoImageId() == null) {
            throw photoNotFound();
        }
        return images.find(tournamentId, a.photoImageId()).orElseThrow(ApplicantService::photoNotFound);
    }

    // ================================================================== organizer: list, detail, edit

    private static final java.util.Set<String> VALID_STATUSES = java.util.Set.of(
            "SUBMITTED", "PAYMENT_VERIFIED", "APPROVED", "REJECTED", "RELEASED", "WITHDRAWN");

    @Transactional(readOnly = true)
    public List<ApplicantView> list(SessionUser user, UUID tid, List<String> statuses) {
        tournamentService.owned(user, tid);
        List<String> cleanStatuses = null;
        if (statuses != null && !statuses.isEmpty()) {
            cleanStatuses = new ArrayList<>(statuses.size());
            for (String s : statuses) {
                String upper = s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
                if (!VALID_STATUSES.contains(upper)) {
                    throw ApiException.unprocessable("STATUS_INVALID", "Unknown applicant status: " + s);
                }
                cleanStatuses.add(upper);
            }
        }
        return applicants.list(tid, cleanStatuses).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public ApplicantView get(SessionUser user, UUID tid, UUID id) {
        tournamentService.owned(user, tid);
        return view(applicants.find(tid, id).orElseThrow(ApplicantService::notFound));
    }

    @Transactional
    public ApplicantView create(SessionUser user, UUID tid, CreateApplicantRequest body) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        String name = cleanName(body == null ? null : body.name());
        String phone = cleanPhone(body == null ? null : body.phone());
        boolean bat = body != null && Boolean.TRUE.equals(body.declaredBatting());
        boolean bowl = body != null && Boolean.TRUE.equals(body.declaredBowling());
        requireSkill(bat, bowl);
        String jerseySize = cleanJerseySize(body == null ? null : body.jerseySize());
        if (applicants.existsActiveByNameAndPhone(tid, name, phone)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_APPLICANT",
                    "A player with this name and phone number is already registered for this tournament.");
        }
        UUID id = Ids.newId();
        applicants.insert(id, tid, name, phone, bat, bowl, "HELPER", jerseySize);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_SUBMITTED", "applicant", id, null,
                Map.of("name", name, "submittedBy", "HELPER"));
        return view(applicants.find(tid, id).orElseThrow());
    }

    @Transactional(readOnly = true)
    public byte[] excelTemplate(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        return ApplicantExcel.templateBytes();
    }

    @Transactional
    public ImportApplicantsResult importExcel(SessionUser user, UUID tid, byte[] fileBytes) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        List<ApplicantExcel.RawPlayerRow> rows = ApplicantExcel.parse(fileBytes);
        int imported = 0;
        int skipped = 0;
        List<ImportRowError> errors = new ArrayList<>();
        for (ApplicantExcel.RawPlayerRow row : rows) {
            try {
                String name = cleanName(row.name());
                boolean[] skills = ApplicantExcel.parseRole(row.role());
                boolean bat = skills[0];
                boolean bowl = skills[1];
                String jerseySize = cleanJerseySize(row.jerseySize());
                String phone = ApplicantExcel.placeholderPhone(name);
                if (applicants.existsActiveByNameAndPhone(tid, name, phone)) {
                    skipped++;
                    errors.add(new ImportRowError(row.rowNumber(), name, "Already registered with this name."));
                    continue;
                }
                UUID id = Ids.newId();
                applicants.insert(id, tid, name, phone, bat, bowl, "HELPER", jerseySize);
                if (ApplicantExcel.isCaptainRole(row.role())) {
                    applicants.setCaptain(tid, id, true);
                }
                if (row.basePrice() != null && !row.basePrice().isBlank()) {
                    try {
                        int price = Integer.parseInt(row.basePrice().trim().replaceAll("[,₹\\s]", ""));
                        if (price > 0) {
                            UUID groupId = priceGroups.list(tid).stream()
                                    .filter(g -> g.price() == price)
                                    .map(com.bolibazz.tournament.PriceGroupRepository.PriceGroup::id)
                                    .findFirst()
                                    .orElseGet(() -> {
                                        UUID newGroupId = Ids.newId();
                                        priceGroups.insert(newGroupId, tid, "Base " + price, price);
                                        return newGroupId;
                                    });
                            applicants.setPriceGroup(tid, id, groupId, 0);
                        }
                    } catch (NumberFormatException ignored) {
                        // Optional base price: ignore non-numeric text instead of rejecting the player row.
                    }
                }
                imported++;
            } catch (ApiException e) {
                skipped++;
                errors.add(new ImportRowError(row.rowNumber(), row.name(), e.getMessage()));
            }
        }
        if (imported > 0) {
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANTS_IMPORTED", "tournament", tid, null,
                    Map.of("importedCount", imported, "skippedCount", skipped));
        }
        return new ImportApplicantsResult(imported, skipped, errors);
    }

    @Transactional
    public ApplicantView update(SessionUser user, UUID tid, UUID id, UpdateApplicantRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        String name = cleanName(body.name() != null ? body.name() : a.name());
        String phone = cleanPhone(body.phone() != null ? body.phone() : a.phone());
        boolean bat = body.declaredBatting() != null ? body.declaredBatting() : a.declaredBatting();
        boolean bowl = body.declaredBowling() != null ? body.declaredBowling() : a.declaredBowling();
        String jerseySize = body.jerseySize() != null ? cleanJerseySize(body.jerseySize()) : a.jerseySize();
        requireSkill(bat, bowl);
        if (!applicants.updateDetails(tid, id, name, phone, bat, bowl, jerseySize, expectedVersion)) {
            throw stale();
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_UPDATED", "applicant", id,
                Map.of("name", a.name(), "phone", a.phone()), Map.of("name", name, "phone", phone));
        return view(applicants.find(tid, id).orElseThrow());
    }

    @Transactional
    public ApplicantView setPhoto(SessionUser user, UUID tid, UUID id, byte[] bytes) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        ImageRepository.Image img = LogoImages.process(bytes);
        UUID imageId = Ids.newId();
        images.insert(imageId, tid, "PHOTO", img);
        applicants.setPhoto(tid, id, imageId);
        if (a.photoImageId() != null) {
            images.delete(tid, a.photoImageId());
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_PHOTO_SET", "applicant", id, null,
                Map.of("sha256", img.sha256()));
        return view(applicants.find(tid, id).orElseThrow());
    }

    @Transactional
    public ApplicantView removePhoto(SessionUser user, UUID tid, UUID id) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if (a.photoImageId() != null) {
            applicants.setPhoto(tid, id, null);
            images.delete(tid, a.photoImageId());
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_PHOTO_REMOVED", "applicant", id, null, null);
        }
        return view(applicants.find(tid, id).orElseThrow());
    }

    /** Organizer view: always available, whatever the status (approval screens need to see it before approval). */
    @Transactional(readOnly = true)
    public ImageRepository.Image photo(SessionUser user, UUID tid, UUID id) {
        tournamentService.owned(user, tid);
        ApplicantRow a = applicants.find(tid, id).orElseThrow(ApplicantService::notFound);
        if (a.photoImageId() == null) {
            throw photoNotFound();
        }
        return images.find(tid, a.photoImageId()).orElseThrow(ApplicantService::photoNotFound);
    }

    // ================================================================== organizer: payment, approval, price group

    @Transactional
    public AlreadyRecorded verifyPayment(SessionUser user, UUID tid, UUID id) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if (List.of("PAYMENT_VERIFIED", "APPROVED", "WITHDRAWN", "RELEASED").contains(a.status())) {
            return new AlreadyRecorded(true, view(a)); // BR-REG-04, E-02: a repeated tap records nothing new
        }
        if (!"SUBMITTED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_REJECTED", "This application was rejected; there's no payment to verify.");
        }
        applicants.verifyPayment(tid, id, user.id());
        tournaments.markFirstPaymentVerified(tid); // C-62, set once
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PAYMENT_VERIFIED", "applicant", id, null, null);
        return new AlreadyRecorded(false, view(applicants.find(tid, id).orElseThrow()));
    }

    @Transactional
    public ApplicantView approve(SessionUser user, UUID tid, UUID id, ApproveRequest body) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if ("SUBMITTED".equals(a.status())) {
            throw ApiException.unprocessable("PAYMENT_NOT_VERIFIED", "Verify payment first."); // C-67, AC-REG-02
        }
        if (!"PAYMENT_VERIFIED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_PENDING", "This application isn't waiting for approval.");
        }
        Role role = parseRole(body == null ? null : body.role());
        List<Role> eligible = PoolFeasibilityChecker.eligibleRoles(a.declaredBatting(), a.declaredBowling());
        if (!eligible.contains(role)) {
            String declared = a.declaredBatting() ? "batting" : a.declaredBowling() ? "bowling" : "fielding";
            throw ApiException.unprocessable("ROLE_NOT_DECLARED", a.name() + " only declared "
                    + declared + "; approve as " + label(eligible.get(0)) + ".");
        }
        UUID priceGroupId = body == null ? null : body.priceGroupId();
        if (priceGroupId != null && priceGroups.list(tid).stream().noneMatch(g -> g.id().equals(priceGroupId))) {
            throw ApiException.notFound("PRICE_GROUP_NOT_FOUND", "Price group not found.");
        }
        Rules r = currentRules(tid);
        PoolFeasibilityChecker.Limits limits = PoolFeasibilityChecker.limitsOf(r);
        PoolFeasibilityChecker.RoleCounts counts = applicants.approvedCounts(tid);
        PoolFeasibilityChecker.Check check = PoolFeasibilityChecker.canApprove(role, counts, limits);
        if (!check.allowed()) {
            Violation v = check.violation();
            String detail = v.message();
            if (eligible.size() > 1) {
                for (Role alt : eligible) {
                    if (alt != role && PoolFeasibilityChecker.canApprove(alt, counts, limits).allowed()) {
                        detail += " Try approving as " + label(alt) + " instead.";
                        break;
                    }
                }
            }
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), detail, List.of(v), Map.of());
        }
        applicants.approve(tid, id, role.name(), priceGroupId, user.id());
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_APPROVED", "applicant", id, null,
                Map.of("role", role.name()));
        return view(applicants.find(tid, id).orElseThrow());
    }

    @Transactional
    public BulkApproveResult bulkApprove(SessionUser user, UUID tid) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        List<ApplicantRow> pending = applicants.list(tid, List.of("SUBMITTED", "PAYMENT_VERIFIED"));
        PoolFeasibilityChecker.Limits limits = PoolFeasibilityChecker.limitsOf(currentRules(tid));
        PoolFeasibilityChecker.RoleCounts counts = applicants.approvedCounts(tid);
        int verifiedCount = 0;
        int approvedCount = 0;
        int skippedCount = 0;
        for (ApplicantRow a : pending) {
            if ("SUBMITTED".equals(a.status()) && applicants.verifyPayment(tid, a.id(), user.id())) {
                tournaments.markFirstPaymentVerified(tid);
                audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PAYMENT_VERIFIED", "applicant", a.id(), null, null);
                verifiedCount++;
            }
            Role role = a.declaredBatting() && a.declaredBowling() ? Role.ALL_ROUNDER
                    : a.declaredBatting() ? Role.BATSMAN
                    : a.declaredBowling() ? Role.BOWLER : Role.FIELDER;
            if (PoolFeasibilityChecker.canApprove(role, counts, limits).allowed()) {
                applicants.approve(tid, a.id(), role.name(), a.priceGroupId(), user.id());
                audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_APPROVED", "applicant", a.id(), null,
                        Map.of("role", role.name()));
                counts = counts.plus(role);
                approvedCount++;
            } else {
                skippedCount++;
            }
        }
        return new BulkApproveResult(verifiedCount, approvedCount, skippedCount);
    }

    @Transactional
    public RemoveAllApplicantsResult removeAll(SessionUser user, UUID tid) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (t.auctionStartedAt() != null) {
            throw ApiException.unprocessable("AUCTION_ALREADY_STARTED",
                    "Players can only be removed before the auction starts.");
        }
        if (applicants.hasAuctionLinks(tid)) {
            throw ApiException.unprocessable("PLAYERS_IN_USE",
                    "Players can't be removed because auction lots already exist for this tournament.");
        }
        int removed = applicants.deleteAllBeforeAuction(tid);
        if (removed > 0) {
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANTS_REMOVED_ALL", "tournament", tid, null,
                    Map.of("removedCount", removed));
        }
        return new RemoveAllApplicantsResult(removed);
    }

    @Transactional
    public ApplicantView setPriceGroup(SessionUser user, UUID tid, UUID id, SetPriceGroupRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (t.auctionStartedAt() != null) { // BR-APP-08, BR-SET-11b
            throw ApiException.unprocessable("FIELD_LOCKED", "Locked because the auction started.");
        }
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if (!"APPROVED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_APPROVED", "Only an approved player can have a price group.");
        }
        UUID priceGroupId = body == null ? null : body.priceGroupId();
        if (priceGroupId != null && priceGroups.list(tid).stream().noneMatch(g -> g.id().equals(priceGroupId))) {
            throw ApiException.notFound("PRICE_GROUP_NOT_FOUND", "Price group not found.");
        }
        if (!applicants.setPriceGroup(tid, id, priceGroupId, expectedVersion)) {
            throw stale();
        }
        // Map.of rejects null values, and clearing the group is exactly that (priceGroupId null).
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PRICE_GROUP_ASSIGNED", "applicant", id,
                java.util.Collections.singletonMap("priceGroupId", a.priceGroupId()),
                java.util.Collections.singletonMap("priceGroupId", priceGroupId));
        return view(applicants.find(tid, id).orElseThrow());
    }

    // ================================================================== organizer: close an application

    @Transactional
    public AlreadyRecorded reject(SessionUser user, UUID tid, UUID id, String reason) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if ("REJECTED".equals(a.status())) {
            return new AlreadyRecorded(true, view(a));
        }
        if (!"SUBMITTED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_SUBMITTED",
                    "Only an application that hasn't been paid yet can be rejected.");
        }
        applicants.reject(tid, id, user.id(), blankToNull(reason));
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_REJECTED", "applicant", id, null,
                java.util.Collections.singletonMap("reason", reason)); // Map.of rejects a null (optional) reason
        return new AlreadyRecorded(false, view(applicants.find(tid, id).orElseThrow()));
    }

    @Transactional
    public AlreadyRecorded release(SessionUser user, UUID tid, UUID id, RefundRequest body) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if ("RELEASED".equals(a.status())) {
            return new AlreadyRecorded(true, view(a)); // BR-FEE-03, P-36
        }
        if (!"PAYMENT_VERIFIED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_RELEASABLE",
                    "Only a paid applicant who hasn't been approved can be released.");
        }
        Rules r = currentRules(tid);
        int proposed = r.refundReleasedUnapproved() == Rules.Refund.FULL ? r.registrationFeeInr() : 0;
        closeWithRefund(user, tid, id, a, "RELEASED", "RELEASED_UNAPPROVED", proposed, body);
        return new AlreadyRecorded(false, view(applicants.find(tid, id).orElseThrow()));
    }

    @Transactional
    public AlreadyRecorded withdraw(SessionUser user, UUID tid, UUID id, RefundRequest body) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if ("WITHDRAWN".equals(a.status())) {
            return new AlreadyRecorded(true, view(a)); // BR-FEE-03, P-36
        }
        if (!"APPROVED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_APPROVED", "Only an approved player can withdraw here.");
        }
        if (t.auctionStartedAt() != null) { // BR-WDR-02: a sold player withdraws through the auction screens (module 3)
            throw ApiException.unprocessable("WITHDRAW_AFTER_AUCTION_START",
                    "Withdrawals after the auction starts happen in the auction screens.");
        }
        Rules r = currentRules(tid);
        int proposed = r.refundBeforeAuction() == Rules.Refund.FULL ? r.registrationFeeInr() : 0;
        closeWithRefund(user, tid, id, a, "WITHDRAWN", "WITHDRAWAL_BEFORE_AUCTION", proposed, body);
        applicants.releasePreAuctionCaptain(tid, id, Ids.newId());
        return new AlreadyRecorded(false, view(applicants.find(tid, id).orElseThrow()));
    }

    private void closeWithRefund(SessionUser user, UUID tid, UUID id, ApplicantRow a, String newStatus,
                                 String defaultReasonCode, int proposed, RefundRequest body) {
        Integer requested = body == null ? null : body.refundAmount();
        int recorded = requested != null ? requested : proposed;
        if (recorded < 0) {
            throw ApiException.unprocessable("REFUND_INVALID", "The refund amount can't be negative.");
        }
        String reasonText = body == null ? null : body.reason();
        String reasonCode = recorded == proposed ? defaultReasonCode : "ORGANIZER_OVERRIDE";
        if (recorded != proposed && (reasonText == null || reasonText.isBlank())) {
            throw ApiException.unprocessable("REASON_REQUIRED", "Give a reason for a different refund amount.");
        }
        boolean closed = "RELEASED".equals(newStatus) ? applicants.release(tid, id, user.id(), blankToNull(reasonText))
                : applicants.withdraw(tid, id, user.id(), blankToNull(reasonText));
        if (!closed) {
            return; // raced with another close; the caller already re-reads the current row
        }
        refunds.insert(Ids.newId(), tid, id, reasonCode, proposed, recorded, blankToNull(reasonText), user.id());
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "applicant_" + newStatus.toLowerCase(Locale.ROOT), "applicant", id,
                Map.of("status", a.status()), Map.of("status", newStatus, "refund", recorded));
    }

    // ================================================================== organizer: pool, replacement list, refunds

    @Transactional(readOnly = true)
    public PoolFeasibilityChecker.PoolStatus pool(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        return PoolFeasibilityChecker.status(applicants.approvedCounts(tid), PoolFeasibilityChecker.limitsOf(currentRules(tid)));
    }

    @Transactional(readOnly = true)
    public List<ReplacementCandidate> replacementList(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        PoolFeasibilityChecker.Limits limits = PoolFeasibilityChecker.limitsOf(currentRules(tid));
        PoolFeasibilityChecker.RoleCounts counts = applicants.approvedCounts(tid);
        return applicants.list(tid, List.of("PAYMENT_VERIFIED")).stream().map(a -> {
            List<Role> eligible = PoolFeasibilityChecker.eligibleRoles(a.declaredBatting(), a.declaredBowling());
            List<String> feasible = eligible.stream().filter(role -> PoolFeasibilityChecker.canApprove(role, counts, limits).allowed())
                    .map(Enum::name).toList();
            return new ReplacementCandidate(a.id(), a.name(), a.declaredBatting(), a.declaredBowling(), feasible);
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<RefundView> refunds(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        Map<UUID, String> names = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, ApplicantRow::name, (x, y) -> x));
        List<RefundRow> rows = refunds.list(tid);
        List<RefundView> out = new ArrayList<>();
        for (RefundRow r : rows) {
            out.add(new RefundView(r.id(), r.applicantId(), names.getOrDefault(r.applicantId(), ""), r.reasonCode(),
                    r.proposedAmount(), r.recordedAmount(), r.reasonText(), r.recordedAt()));
        }
        return out;
    }

    // ================================================================== helpers

    private TournamentRow byToken(String token) {
        String t = token == null ? "" : token.trim();
        TournamentRow row = tournaments.findByRegistrationToken(t).orElseThrow(ApplicantService::invalidToken);
        if ("ARCHIVED".equals(row.status())) {
            throw invalidToken();
        }
        return row;
    }

    private Rules currentRules(UUID tid) {
        return rules.find(tid).orElseThrow(TournamentService::notFound).rules();
    }

    private ApplicantView view(ApplicantRow a) {
        String photoUrl = a.photoImageId() == null ? null
                : "/api/v1/tournaments/" + a.tournamentId() + "/applicants/" + a.id() + "/photo?v="
                        + a.photoImageId().toString().substring(0, 12);
        return new ApplicantView(a.id(), a.name(), a.phone(), a.declaredBatting(), a.declaredBowling(), a.submittedBy(),
                a.status(), photoUrl, a.approvedRole(), a.priceGroupId(), a.closedReason(), a.createdAt(), a.version(),
                a.jerseySize(), a.isCaptain());
    }

    static String cleanJerseySize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "38";
        }
        String s = raw.trim();
        int size;
        try {
            size = Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw invalidJerseySize();
        }
        if (size < 24 || size > 64 || size % 2 != 0) {
            throw invalidJerseySize();
        }
        return Integer.toString(size);
    }

    private static ApiException invalidJerseySize() {
        String msg = "Choose an even jersey size from 24 to 64 (e.g. 24, 26, 28, ..., 64).";
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "JERSEY_SIZE_INVALID", msg,
                List.of(Violation.of("jerseySize", "JERSEY_SIZE_INVALID", msg)), Map.of());
    }

    static Role parseRole(String raw) {
        try {
            return Role.valueOf(raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("ROLE_INVALID", "Choose Batsman, Bowler, All-rounder or Fielder.");
        }
    }

    static String label(Role role) {
        return switch (role) {
            case BATSMAN -> "Batsman";
            case BOWLER -> "Bowler";
            case ALL_ROUNDER -> "All-rounder";
            case FIELDER -> "Fielder";
        };
    }

    static void requireSkill(boolean declaredBatting, boolean declaredBowling) {
        // Both false represents a Fielder (optional role).
    }

    static String cleanName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 60) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NAME_INVALID", "Names must be 2 to 60 characters.",
                    List.of(Violation.of("name", "NAME_INVALID", "Names must be 2 to 60 characters.")), Map.of());
        }
        return name;
    }

    static String cleanPhone(String raw) {
        String phone = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        if (phone.length() < 6 || phone.length() > 15) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PHONE_INVALID", "Enter a valid phone number.",
                    List.of(Violation.of("phone", "PHONE_INVALID", "Enter a valid phone number.")), Map.of());
        }
        return phone;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String fmt(long n) {
        return java.text.NumberFormat.getIntegerInstance(Locale.ENGLISH).format(n);
    }

    static ApiException notFound() {
        return ApiException.notFound("APPLICANT_NOT_FOUND", "Application not found.");
    }

    static ApiException photoNotFound() {
        return ApiException.notFound("PHOTO_NOT_FOUND", "This applicant has no photo.");
    }

    static ApiException invalidToken() {
        return ApiException.notFound("REGISTRATION_LINK_INVALID", "This registration link isn't active.");
    }

    private static ApiException stale() {
        return new ApiException(HttpStatus.CONFLICT, "STALE_VERSION", "Someone saved changes in another tab. Reload to see them.");
    }
}
