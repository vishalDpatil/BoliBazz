package com.bolibazz.identity;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Platform admin only (enforced in SecurityConfig): invite-only organizer accounts (C-51). */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    public record CreateOrganizerRequest(String username, String displayName, String phone) {
    }

    private final AuthService auth;
    private final UserRepository users;

    public AdminController(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    @GetMapping("/organizers")
    public List<UserRepository.OrganizerRow> list() {
        return users.listOrganizers();
    }

    @PostMapping("/organizers")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthService.ActionLink create(@AuthenticationPrincipal SessionUser admin,
                                         @RequestBody CreateOrganizerRequest body) {
        return auth.createOrganizer(admin.id(), body.username(), body.displayName(), body.phone());
    }

    @PostMapping("/organizers/{id}/disable")
    public ResponseEntity<Void> disable(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        auth.setOrganizerStatus(admin.id(), id, false);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/organizers/{id}/enable")
    public ResponseEntity<Void> enable(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        auth.setOrganizerStatus(admin.id(), id, true);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/organizers/{id}/reset-password")
    public AuthService.ActionLink reset(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        return auth.resetPassword(admin.id(), id);
    }

    @GetMapping("/password-reset-requests")
    public List<PasswordActionRepository.ResetRequestRow> listResetRequests() {
        return auth.listPendingResetRequests();
    }

    @PostMapping("/password-reset-requests/{id}/reset")
    public AuthService.ActionLink resolveResetRequest(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        return auth.resolveResetRequest(admin.id(), id);
    }

    @PostMapping("/password-reset-requests/{id}/dismiss")
    public ResponseEntity<Void> dismissResetRequest(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        auth.dismissResetRequest(admin.id(), id);
        return ResponseEntity.noContent().build();
    }
}
