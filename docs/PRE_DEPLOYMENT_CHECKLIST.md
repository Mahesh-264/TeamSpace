# Pre-deployment checklist — required before public hosting

## Security
- [ ] Replace the local JWT secret with >=256 bits of random secret material.
- [ ] Store secrets in a production secret manager; never commit `.env`.
- [ ] HTTPS end-to-end and trusted proxy configuration.
- [ ] Decide secure browser token storage; localStorage is used only for this MVP.
- [ ] Add refresh-token rotation/revocation, email verification, password reset and optional MFA.
- [ ] Add login/API rate limiting and abuse protection.
- [ ] Add authorization tests for all tenant endpoints and role levels.
- [ ] Consider PostgreSQL row-level security as defense in depth.
- [ ] Review CORS origins and headers for production.

## Reliability
- [ ] Production database, automated backups and restore drill.
- [ ] Structured logs, metrics, tracing and alerting.
- [ ] Pagination, filtering, query limits and database query-plan review.
- [ ] Connection pool/resource limits, graceful shutdown and readiness probes.
- [ ] Dependency/container vulnerability scanning.

## Product
- [ ] Invitations and member management.
- [ ] Granular role matrix and project membership.
- [ ] Validate task assignees are members of the same organization.
- [ ] Comments, attachments, notifications, audit history and sprints.
- [ ] Search, pagination, analytics, accessibility and responsive QA.
- [ ] Privacy policy, terms, retention and deletion workflows.

## Release
- [ ] Backend tests and package build pass.
- [ ] Frontend production build passes.
- [ ] Test cross-tenant access with two independent organizations.
- [ ] Test invalid/expired JWT and non-member organization access.
- [ ] Test Flyway migration on empty DB and restored backup.
- [ ] Verify production environment variables, rollback and incident plan.
