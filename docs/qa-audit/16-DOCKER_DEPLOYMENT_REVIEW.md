# Docker Deployment Review

The Dockerfile is multi-stage, packages the frontend into the Spring Boot JAR, runs as non-root and defines an HTTP healthcheck. Compose has database health dependency and named persistence volumes. Production deployment is not approved: environment secrets, secure cookies, HTTPS/reverse proxy, backups/restore and resource limits need explicit deployment configuration and verification.

