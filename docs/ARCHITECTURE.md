# Architecture

React SPA (Vite build served by Nginx in deployment) -> Spring Boot REST API -> PostgreSQL.

JWT identifies the user. The `X-Organization-Id` header chooses an active organization, but `TenantService` verifies membership before tenant-scoped operations. Project/task repository access includes organization IDs. Task assignment validates that the assignee is a member of the same organization, and removing a member clears their assignments in that organization. Flyway owns schema changes; Hibernate uses `ddl-auto: validate`.

## Current implemented surfaces

- Registration/login and owner organization creation
- Multiple organization creation and browser switching
- Organization member listing, role update and member removal
- Role-gated project/task writes and tenant-scoped project/task reads
- Task status/priority/due-date updates, assignment, reporter ID and My Tasks endpoint
- React Router routes with authenticated route guards, login return navigation and a persistent selected organization
- Production profile, frontend/backend container definitions, SPA Nginx fallback, health checks and deployment docs

## Current limitations

This MVP does not yet include invitations or a way to onboard a second member, SMTP email, project-level membership, refresh-token rotation, email verification, password reset, comments, attachments, sprints, notifications, global search, reports, issue keys, configurable workflows or generated OpenAPI. Browser authentication uses localStorage bearer tokens. Add integration/security tests for API workflows and cross-tenant authorization before public deployment. The production Compose file is a deployment starting point; it is not deployed or monitored in a live environment.
