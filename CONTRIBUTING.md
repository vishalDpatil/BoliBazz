# Contributing to BoliBazz

## Before you start

Read `AGENTS.md`, `docs/decision-log.md`, and the relevant files under `docs/requirements/` before changing business behavior. Confirmed business rules must not be changed in code without updating the requirements, acceptance criteria, and tests together.

## Local checks

Use JDK 21. From the repository root:

```powershell
.\mvnw.cmd verify
```

For frontend-only work, the focused checks are:

```powershell
cd web
npm ci
npm run lint
npm run typecheck
npm run test
```

Do not commit generated build output, local databases, credentials, or backup files. The repository `.gitignore` covers the usual cases; use `.env.example` as the safe configuration template.

## Pull requests

- Keep each change focused and explain the user-visible or operational impact.
- Add or update automated tests for every acceptance criterion touched. Test names should include the criterion ID.
- Preserve tournament isolation, viewer allow-lists, CSRF/idempotency/version headers, and append-only Flyway migrations.
- Include verification commands and their results in the pull request description.
- Do not deploy to a public server from a pull request.

