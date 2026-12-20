package com.bolibazz.identity;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/** A scorer session: one tournament only (BR-ACC-03). Checked against the database on every request. */
public record ScorerUser(UUID id, UUID tournamentId, String username, int credentialVersion)
        implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public String getName() {
        return "scorer:" + username;
    }
}
