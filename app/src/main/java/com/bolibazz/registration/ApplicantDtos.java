package com.bolibazz.registration;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** API records for module 2 (LLD 07 §5, §6). Entities never leave the service layer. */
public final class ApplicantDtos {

    private ApplicantDtos() {
    }

    public record RegistrationInfo(String tournamentName, int registrationFeeInr, boolean photoRequired) {
    }

    public record RegisterResult(UUID applicantId, String message, UUID statusToken) {
    }

    /** Private returning payment-status receipt for one player (never exposes phone or other players). */
    public record RegistrationStatus(String playerName, String status, String statusLabel, String message,
                                     int registrationFeeInr, boolean declaredBatting, boolean declaredBowling,
                                     String jerseySize, Instant submittedAt, Instant paymentVerifiedAt,
                                     Instant approvedAt) {
    }

    /** Organizer list/detail view. Phone is private: never served by any viewer-reachable endpoint (BR-ACC-02 pattern). */
    public record ApplicantView(UUID id, String name, String phone, boolean declaredBatting, boolean declaredBowling,
                                String submittedBy, String status, String photoUrl, String approvedRole,
                                UUID priceGroupId, String closedReason, Instant createdAt, int version,
                                String jerseySize, boolean isCaptain) {
    }

    public record BulkApproveResult(int verifiedCount, int approvedCount, int skippedCount) {
    }

    public record RemoveAllApplicantsResult(int removedCount) {
    }

    public record CreateApplicantRequest(String name, String phone, Boolean declaredBatting, Boolean declaredBowling,
                                         String jerseySize) {
    }

    public record ImportRowError(int row, String name, String message) {
    }

    public record ImportApplicantsResult(int importedCount, int skippedCount, List<ImportRowError> errors) {
    }

    public record UpdateApplicantRequest(String name, String phone, Boolean declaredBatting, Boolean declaredBowling,
                                         String jerseySize) {
    }

    public record ApproveRequest(String role, UUID priceGroupId) {
    }

    // Named distinctly from tournament.SetupExtrasService.PriceGroupRequest: two Java types sharing a simple
    // name collapse into one OpenAPI schema (springdoc keys schemas by simple name), silently corrupting
    // whichever one loses - this field (priceGroupId) is not name/price.
    public record SetPriceGroupRequest(UUID priceGroupId) {
    }

    public record CloseRequest(String reason) {
    }

    public record RefundRequest(Integer refundAmount, String reason) {
    }

    public record AlreadyRecorded(boolean alreadyRecorded, ApplicantView applicant) {
    }

    public record ReplacementCandidate(UUID id, String name, boolean declaredBatting, boolean declaredBowling,
                                       List<String> eligibleRoles) {
    }

    public record RefundView(UUID id, UUID applicantId, String applicantName, String reasonCode, int proposedAmount,
                             int recordedAmount, String reasonText, Instant recordedAt) {
    }
}
