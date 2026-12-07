# TeamSpace API

Base URL: `http://localhost:8081`. JSON requests use `Content-Type: application/json`.

## Authentication and tenant selection

Register/login return a bearer JWT. Send it as `Authorization: Bearer <token>`. For organization-scoped requests, also send `X-Organization-Id: <organization UUID>`. The server checks membership on every tenant endpoint. The organization header is a selector, not an authorization grant.

## Endpoints currently implemented

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Public | Create user and initial OWNER organization |
| POST | `/api/auth/login` | Public | Authenticate and return JWT plus memberships |
| GET | `/api/me` | Authenticated | Current user profile |
| PATCH | `/api/me` | Authenticated | Update display name |
| PATCH | `/api/me/password` | Authenticated | Change password after verifying current password |
| GET | `/api/organizations` | Authenticated | Current user's organizations |
| POST | `/api/organizations` | Authenticated | Create an organization with current user as OWNER |
| GET | `/api/organizations/members` | Tenant member | List organization members |
| PATCH | `/api/organizations` | OWNER, ADMIN | Rename selected organization |
| PATCH | `/api/organizations/members/{userId}/role` | OWNER, ADMIN | Change a non-owner member role |
| DELETE | `/api/organizations/members/{userId}` | OWNER, ADMIN | Remove a non-owner member |
| GET | `/api/projects` | Tenant member | List projects in selected organization |
| POST | `/api/projects` | OWNER, ADMIN, PROJECT_MANAGER | Create project |
| GET | `/api/projects/{id}` | Tenant member | Get project within selected organization |
| PATCH | `/api/projects/{id}` | OWNER, ADMIN, PROJECT_MANAGER | Update project |
| DELETE | `/api/projects/{id}` | OWNER, ADMIN | Delete project |
| GET | `/api/projects/{projectId}/tasks` | Tenant member | List project tasks |
| POST | `/api/projects/{projectId}/tasks` | OWNER, ADMIN, PROJECT_MANAGER, MEMBER | Create task, optionally assigned to an organization member |
| GET | `/api/my-tasks` | Tenant member | List tasks assigned to current user |
| PATCH | `/api/tasks/{id}` | OWNER, ADMIN, PROJECT_MANAGER, MEMBER | Update task, status, priority, due date or assignee |
| DELETE | `/api/tasks/{id}` | OWNER, ADMIN, PROJECT_MANAGER | Delete task |
| GET | `/actuator/health` | Public | Liveness/health endpoint |

## Example requests

Register:

```json
{"name":"Alex Morgan","email":"alex@example.com","password":"ChangeThisPassword123!","organizationName":"Acme Studio"}
```

Create a project:

```json
{"name":"Website refresh","description":"Public site improvements"}
```

Create a task:

```json
{"title":"Review landing page","description":"Check copy and accessibility","priority":"HIGH","dueDate":"2026-12-20","assigneeId":null}
```

Update a task:

```json
{"status":"IN_PROGRESS","assigneeId":"member-user-uuid"}
```

`assigneeId` must belong to the selected organization. Valid task statuses are `BACKLOG`, `TODO`, `IN_PROGRESS`, `IN_REVIEW`, `BLOCKED`, `DONE`, and `CANCELLED`. Valid priorities are `LOWEST`, `LOW`, `MEDIUM`, `HIGH`, `HIGHEST`, `CRITICAL`, and legacy `URGENT`.

## Not implemented yet

Invitation workflow/email, project membership, password reset/refresh tokens, comments, attachments, sprints, notifications, global search, analytics, issue keys, and OpenAPI/Swagger generation remain future work. Organization creation, basic profile rename, member listing, role updates, and removal are implemented, but adding members requires a future invitation or provisioning flow. No invitation or email delivery is implied.
