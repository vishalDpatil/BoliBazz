# Docker Environment Report

## Discovery result

The Docker CLI reports Docker Engine Community 29.10.2 on context `desktop-linux`, but all engine operations attempted in this session failed with:

```text
permission denied while trying to connect to the docker API at npipe:////./pipe/dockerDesktopLinuxEngine
```

Therefore the following are unverified: running containers, exposed runtime ports, health, inter-container networking, database connectivity, persistent volume state, active profile, logs and resource usage.

Read-only probes to `http://localhost:8080/`, `/actuator/health` and `/api/v1/auth/me` were refused, so no application endpoint was reachable from this session.

## Static configuration observations

- Services: `db` (`postgres:17-alpine`) and `app`.
- App port default: `8080`.
- Database data, exports and backups use named volumes.
- Database healthcheck uses `pg_isready`.
- App waits for a healthy database.
- Runtime image uses a non-root `bolibazz` user and has an HTTP healthcheck.
- Default Compose values include local development credentials, `BOLIBAZZ_SECURE_COOKIES=false`, Swagger disabled and an initial admin password placeholder. These defaults must not be used for production.

## Required follow-up

Re-run engine discovery from a session with Docker Desktop pipe permission, then capture `docker compose ps`, health, logs, stats and the resolved non-secret Compose configuration. Do not reset or recreate the environment during the audit.

