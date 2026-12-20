package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Platform admin only (SecurityConfig): every tournament, no private data; permanent delete (C-64). */
@RestController
@RequestMapping("/api/v1/admin/tournaments")
public class AdminTournamentController {

    private final LifecycleService lifecycle;

    public AdminTournamentController(LifecycleService lifecycle) {
        this.lifecycle = lifecycle;
    }

    @GetMapping
    public List<LifecycleService.AdminTournament> list(@RequestParam(required = false) UUID ownerId) {
        return lifecycle.listAll(ownerId);
    }

    @PostMapping("/{tid}/delete")
    public LifecycleService.AdminDeleteResult delete(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID tid,
                                                     @RequestBody LifecycleService.AdminDeleteRequest body) {
        return lifecycle.deleteByAdmin(admin.id(), tid, body);
    }
}
