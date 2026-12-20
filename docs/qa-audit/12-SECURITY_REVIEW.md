# Security Review

## Static findings

- Spring Security protects organizer, admin and scorer API namespaces by role.
- CSRF uses the XSRF cookie/header pattern and excludes public viewer/registration endpoints.
- Organizer routes use tournament ownership checks in inspected services/controllers.
- Viewer responses use an explicit public summary record.
- The Compose file exposes the database only on loopback by default.

## Pending verification

Brute-force behavior, session expiry, CSRF negative tests through a browser, IDOR attempts, viewer privacy payloads, cookie attributes, headers and concurrent authorization require runtime execution.

The targeted `SecurityHardeningIT`, `OwnershipIT`, `ViewerIsolationIT`, `PublicPortalPrivacyAndSseIT` and `ScorerLoginIT` slice was started with embedded PostgreSQL and successful Flyway migration, but stalled after Spring context startup and was stopped. It is not a pass.

