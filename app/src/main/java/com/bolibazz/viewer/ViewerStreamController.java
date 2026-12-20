package com.bolibazz.viewer;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Public SSE live-update endpoint (C-55, 02-technical-architecture §6): replays missed events by
 * {@code Last-Event-ID} or {@code ?afterSeq=} and keeps connections open on virtual threads.
 */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class ViewerStreamController {

    private final ViewerCodeGuard guard;
    private final TournamentEventService events;

    public ViewerStreamController(ViewerCodeGuard guard, TournamentEventService events) {
        this.guard = guard;
        this.events = events;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @PathVariable String code,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId,
            @RequestParam(value = "afterSeq", required = false) Long afterSeq,
            HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        Long cursor = afterSeq != null ? afterSeq : parseSeq(lastEventId);
        return events.subscribe(tid, cursor);
    }

    private static Long parseSeq(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
