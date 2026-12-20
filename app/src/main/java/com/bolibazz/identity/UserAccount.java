package com.bolibazz.identity;

import java.time.Instant;
import java.util.UUID;

public record UserAccount(UUID id, String username, String displayName, String phone, String passwordHash,
                          boolean platformAdmin, boolean mustChangePassword, String status, int credentialVersion,
                          Instant lastSignInAt) {
}
