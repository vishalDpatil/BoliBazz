package com.bolibazz.identity;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/** What the server keeps in the session for a signed-in account. Checked against the database on every request. */
public record SessionUser(UUID id, String username, boolean platformAdmin, int credentialVersion)
        implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public String getName() {
        return username;
    }
}
