package com.bolibazz.registration;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantDtos.*;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.shared.ImageResponses;
import com.bolibazz.shared.RequestHeaders;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Organizer API for module 2 (LLD 07 §6). Ownership is checked in the service on every call. */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/applicants")
public class ApplicantController {

    private final ApplicantService service;

    public ApplicantController(ApplicantService service) {
        this.service = service;
    }

    @GetMapping
    public List<ApplicantView> list(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                    @RequestParam(required = false) List<String> status) {
        return service.list(user, tid, status);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicantView create(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                @RequestBody CreateApplicantRequest body) {
        return service.create(user, tid, body);
    }

    @GetMapping("/import-template")
    public ResponseEntity<byte[]> importTemplate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return ResponseEntity.ok()
                .header("Content-Type", ApplicantExcel.XLSX_MIME)
                .header("Content-Disposition", "attachment; filename=\"players-template.xlsx\"")
                .body(service.excelTemplate(user, tid));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportApplicantsResult importExcel(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                              @RequestParam("file") MultipartFile file) throws IOException {
        return service.importExcel(user, tid, file.getBytes());
    }

    @GetMapping("/{id}")
    public ApplicantView get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id) {
        return service.get(user, tid, id);
    }

    @PatchMapping("/{id}")
    public ApplicantView update(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                @RequestHeader("If-Match") String ifMatch, @RequestBody UpdateApplicantRequest body) {
        return service.update(user, tid, id, body, RequestHeaders.parseVersion(ifMatch));
    }

    @PutMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApplicantView setPhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                  @RequestParam("file") MultipartFile file) throws IOException {
        return service.setPhoto(user, tid, id, file.getBytes());
    }

    @DeleteMapping("/{id}/photo")
    public ApplicantView removePhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id) {
        return service.removePhoto(user, tid, id);
    }

    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id) {
        return ImageResponses.privateCached(service.photo(user, tid, id));
    }

    @PostMapping("/{id}/verify-payment")
    public AlreadyRecorded verifyPayment(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id) {
        return service.verifyPayment(user, tid, id);
    }

    @PostMapping("/{id}/approve")
    public ApplicantView approve(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                 @RequestBody ApproveRequest body) {
        return service.approve(user, tid, id, body);
    }

    @PatchMapping("/{id}/price-group")
    public ApplicantView priceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                    @RequestHeader("If-Match") String ifMatch, @RequestBody SetPriceGroupRequest body) {
        return service.setPriceGroup(user, tid, id, body, RequestHeaders.parseVersion(ifMatch));
    }

    @PostMapping("/{id}/reject")
    public AlreadyRecorded reject(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                  @RequestBody(required = false) CloseRequest body) {
        return service.reject(user, tid, id, body == null ? null : body.reason());
    }

    @PostMapping("/{id}/release")
    public AlreadyRecorded release(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                   @RequestBody(required = false) RefundRequest body) {
        return service.release(user, tid, id, body);
    }

    @PostMapping("/{id}/withdraw")
    public AlreadyRecorded withdraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                    @RequestBody(required = false) RefundRequest body) {
        return service.withdraw(user, tid, id, body);
    }

    // Literal segments ("pool", "replacement-list", "refunds") rank above the "/{id}" pattern above,
    // so these are matched correctly and never treated as an applicant ID.

    @GetMapping("/pool")
    public PoolFeasibilityChecker.PoolStatus pool(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.pool(user, tid);
    }

    @GetMapping("/replacement-list")
    public List<ReplacementCandidate> replacementList(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.replacementList(user, tid);
    }

    @GetMapping("/refunds")
    public List<RefundView> refunds(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.refunds(user, tid);
    }

    @PostMapping("/bulk-approve")
    public BulkApproveResult bulkApprove(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.bulkApprove(user, tid);
    }

    @DeleteMapping
    public RemoveAllApplicantsResult removeAll(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.removeAll(user, tid);
    }

}
