# BoliBazz documentation

Use this page as the map for the repository documentation.

## Start here

- [Project README](../README.md) — run the application, tests, Docker Compose, and API journeys.
- [Development tracker](planning/development-tracker.md) — current module and milestone status.
- [Decision log](decision-log.md) — confirmed product and business decisions.
- [Requirements index](requirements/00-README.md) — product requirements, workflows, edge cases, and acceptance criteria.
- [Contributing guide](../CONTRIBUTING.md) — repository rules and verification expectations.
- [QA audit index](qa-audit/README.md) — test evidence, browser findings and release gates.

## By purpose

| Need | Read |
| --- | --- |
| Understand product behavior | `requirements/` and `decision-log.md` |
| Understand the system design | `architecture/` |
| Run or operate the application | `operations/PROD-GO-LIVE.md`, `architecture/15-module-8-production-readiness.md` |
| Review quality and test evidence | `qa-audit/` |
| Reconstruct the implementation from documentation | `rebuild/00-REBUILD-GUIDE.md` |
| Review prior market research | `research/` |

## Source-of-truth rules

- Business rules come from `decision-log.md` and `requirements/`.
- Acceptance criteria are defined in `requirements/05-acceptance-criteria.md`.
- Architecture documents explain implementation decisions; they do not override confirmed requirements.
- The `rebuild/source/` files are generated/reconstructed reference material. Prefer the actual source code and primary requirements when making changes.
