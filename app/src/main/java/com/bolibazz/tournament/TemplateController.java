package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** My settings templates (LLD 4.3a). Another organizer's template is "not found". */
@RestController
@RequestMapping("/api/v1/templates")
public class TemplateController {

    public record RenameRequest(String name) {
    }

    private final TemplateService templates;

    public TemplateController(TemplateService templates) {
        this.templates = templates;
    }

    @GetMapping
    public List<TemplateService.TemplateSummary> list(@AuthenticationPrincipal SessionUser user) {
        return templates.list(user);
    }

    @GetMapping("/{id}")
    public TemplateService.TemplateSummary get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id) {
        return templates.get(user, id);
    }

    @PatchMapping("/{id}")
    public TemplateService.TemplateSummary rename(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id,
                                                  @RequestBody RenameRequest body) {
        return templates.rename(user, id, body == null ? null : body.name());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id) {
        templates.delete(user, id);
        return ResponseEntity.noContent().build();
    }
}
