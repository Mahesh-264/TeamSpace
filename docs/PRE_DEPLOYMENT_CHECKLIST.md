# Pre-deployment checklist

The current codebase is an MVP and does not satisfy the requested SaaS acceptance criteria. Treat all unchecked items as required release work.

## Implemented in this repository

- [x] JWT authentication, BCrypt password hashing and protected API routes
- [x] Shared-schema organization discriminator and backend membership checks
- [x] Tenant-filtered project/task reads and role-gated writes
- [x] Same-organization task assignment validation and assignment cleanup on member removal
- [x] Additive Flyway migration with composite project/organization constraint and indexes
- [x] Production profile with required JWT/database/CORS secrets
- [x] SPA hosting fallback, container health checks and deployment/backup instructions
- [x] Frontend production build and backend context test (requires UTC test JVM in this environment)

## Required before public deployment

- [ ] Complete invitation workflow, secure tokens, SMTP delivery and invitation acceptance tests
- [ ] Implement email verification, password reset, refresh-token rotation/revocation and account recovery
- [ ] Replace localStorage bearer token storage with a reviewed secure browser session strategy
- [ ] Add API rate limiting, abuse protection and a complete role/authorization test matrix
- [ ] Add project membership/permissions and test cross-organization isolation through manipulated IDs
- [ ] Implement comments, attachment storage/access, activity, notifications, sprints, search and reports
- [ ] Add integration tests for registration/login, org/member changes, task CRUD/assignment and tenant isolation
- [ ] Add OpenAPI/Swagger generation and API contract checks
- [ ] Configure an actual SMTP provider if email features are enabled; this release sends no email
- [ ] Provision production secrets, HTTPS reverse proxy, monitoring, alerting, encrypted off-host backups and a restore drill
- [ ] Scan dependencies and container images; review privacy, retention, deletion and incident-response requirements
- [ ] Deploy to staging and exercise the two-user workflow, nested-route refresh, browser history and persistent data before production

The production Compose file and sample environment variables prepare a portable deployment shape; they do not constitute a completed or verified production deployment.
