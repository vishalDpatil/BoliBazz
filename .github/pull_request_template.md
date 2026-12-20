## Summary

<!-- What changed and why? -->

## Verification

- [ ] `./mvnw verify` / `.\mvnw.cmd verify` passes
- [ ] Frontend lint/typecheck/tests pass when applicable
- [ ] Acceptance tests were added or updated for changed criteria

## Safety checklist

- [ ] Business rules and requirements remain aligned
- [ ] Tournament-owned queries preserve tournament isolation and 404 behavior
- [ ] Viewer responses use the explicit public allow-list
- [ ] Writes preserve CSRF, idempotency, and `If-Match` requirements
- [ ] Flyway migrations are append-only
- [ ] No secrets, credentials, generated output, or production data are included
- [ ] No deployment was performed

