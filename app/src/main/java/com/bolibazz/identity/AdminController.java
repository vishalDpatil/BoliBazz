package com.bolibazz.identity;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/v1/admin/organizers")
public class AdminController {

    public record CreateOrganizerRequest(String username, String displayName, String phone) {
    }

    private final AuthService auth;
    private final UserRepository users;

    public AdminController(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    @GetMapping
    public List<UserRepository.OrganizerRow> list() {
        return users.listOrganizers();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AuthService.CreatedAccount create(@AuthenticationPrincipal SessionUser admin,
                                             @RequestBody CreateOrganizerRequest body) {
        return auth.createOrganizer(admin.id(), body.username(), body.displayName(), body.phone());
    }

    @PostMapping("/{id}/disable")
    public org.springframework.http.ResponseEntity<Void> disable(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        auth.setOrganizerStatus(admin.id(), id, false);
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/enable")
    public org.springframework.http.ResponseEntity<Void> enable(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        auth.setOrganizerStatus(admin.id(), id, true);
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/reset-password")
    public AuthService.CreatedAccount reset(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id) {
        return auth.resetPassword(admin.id(), id);
    }
}
