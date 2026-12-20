# Rules for anyone (human or AI) changing BoliBazz

1. Business rules come from `docs/decision-log.md` and `docs/requirements/`. Don't change a confirmed rule in code; ask the owner first, then update requirements, acceptance criteria and tests together.
2. Tournament isolation (BR-ACC-02): every query on tournament-owned data takes the tournament ID, and organizer access goes through `TournamentService.owned(...)`. Someone else's tournament or child ID returns 404, never 403.
3. Viewer responses are built from an explicit allow-list (`ViewerService.PublicSummary`). Never return contact details, fees, refunds, registration tokens, pending applications or top-up cash records to viewers.
4. Validation and impact numbers live in plain Java (`RulesValidator`, `ImpactCalculator`). Preview and save must use the same code. User-facing messages are plain English and are asserted in tests.
5. Layers: controller → service (transactions) → repository (`JdbcClient`, explicit SQL). API types are records. Constructor injection only. No Lombok.
6. Flyway migrations are append-only. Never edit a migration that has been run anywhere; add a new one.
7. Writes need CSRF (`X-XSRF-TOKEN`). Creates need `Idempotency-Key`. Updates need `If-Match: <version>`.
8. Every acceptance criterion gets an automated test whose name contains its ID (e.g. `AC_SET_01_...`). Run `./mvnw verify` before handing over.
9. No deployment to any public server without the owner's approval; production needs its own separate approval.
