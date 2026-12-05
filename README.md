# TeamSpace — Pre-deployment MVP

A local-first multi-tenant project management SaaS starter.

## Stack
- React + TypeScript + Vite + Tailwind CSS
- Java 21 + Spring Boot 3.5.x
- PostgreSQL 17 + Flyway + Spring Data JPA
- Spring Security + JWT + BCrypt
- Docker Compose

## Included functionality
- User registration creates a user and an owner organization
- Login returns a JWT and organization memberships
- Organization membership verification on tenant-scoped endpoints
- Project create/list/get/update/delete
- Task create/list/update/delete and status transitions
- Premium responsive dark/light frontend
- PostgreSQL migration, local Docker setup, API docs and pre-deployment checklist

This is an MVP source deliverable, not a production-certified SaaS. Team invitations, granular role permissions, refresh-token rotation, email verification, password reset, attachments, comments, sprints, notifications, audit history and production deployment are future work. Review `docs/PRE_DEPLOYMENT_CHECKLIST.md` before any public deployment.

## Requirements
Java 21, Node.js 20.19+ or 22.12+, npm, Docker Desktop.

## Start database
From the TeamSpace root:
```powershell
docker compose up -d postgres
docker compose ps
```

## Start backend
```powershell
cd backend
$env:DB_URL="jdbc:postgresql://localhost:5434/teamspace_db"
$env:DB_USERNAME="teamspace"
$env:DB_PASSWORD="teamspace_dev_password"
$env:JWT_SECRET="replace-with-a-random-secret-of-at-least-32-bytes"
.\mvnw.cmd spring-boot:run
```
API: http://localhost:8081  
Health: http://localhost:8081/actuator/health

## Start frontend (new terminal)
```powershell
cd frontend
Copy-Item .env.example .env
npm install
npm run dev
```
UI: http://localhost:5174

## Build verification
```powershell
cd backend
.\mvnw.cmd test
.\mvnw.cmd clean package
```
In another terminal:
```powershell
cd frontend
npm install
npm run build
```

## Register
POST `/api/auth/register`
```json
{"name":"Demo User","email":"demo@example.com","password":"ChangeThisPassword123!","organizationName":"Demo Workspace"}
```
Registration requires a password of at least 12 characters. Use the returned token as `Authorization: Bearer <token>` and returned organization ID as `X-Organization-Id`.

## API
- POST `/api/auth/register`
- POST `/api/auth/login`
- GET `/api/me`
- GET `/api/organizations`
- GET/POST `/api/projects`
- GET/PATCH/DELETE `/api/projects/{id}`
- GET/POST `/api/projects/{projectId}/tasks`
- PATCH/DELETE `/api/tasks/{id}`

## Tenant isolation
The `X-Organization-Id` header selects the active organization but is not authorization. The backend verifies membership for the authenticated user. Tenant-owned repository queries include organization ID. Test with two separate users/organizations before deployment.
