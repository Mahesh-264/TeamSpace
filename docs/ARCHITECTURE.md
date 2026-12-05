# Architecture
React SPA -> Spring Boot REST API -> PostgreSQL.
JWT identifies the user. `X-Organization-Id` selects an organization, but the backend checks membership on every tenant-scoped request. Project/task repositories query by both resource ID and organization ID. Flyway owns schema changes; Hibernate uses `ddl-auto: validate`.
This release uses a shared-schema multi-tenant model with an `organization_id` discriminator.
Known gaps: no row-level security, invitations/member admin, granular roles, refresh-token rotation, email verification, password reset, audit events, attachments, comments, sprints or WebSockets. Frontend token storage uses localStorage for this local MVP; choose and implement a production browser session strategy before deployment.
