# TeamSpace

TeamSpace is an existing React and Spring Boot MVP for multi-tenant project tracking. Current capabilities are registration/login, owner workspace creation, tenant-scoped projects and tasks, basic status changes, task assignment fields/API, and route-preserving navigation. It is not yet the complete SaaS described in the product brief; see [API_DOCUMENTATION.md](API_DOCUMENTATION.md) and [DEPLOYMENT.md](DEPLOYMENT.md) for implemented scope and gaps.

## Stack

- React 18, TypeScript, Vite, React Router, Axios
- Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA, JWT
- PostgreSQL 17, Flyway, Docker Compose

## Requirements

Java 21, Node.js 20.19+ or 22.12+, npm, and Docker Desktop.

## Local development

From the repository root, start PostgreSQL:

```powershell
docker compose up -d postgres
docker compose ps
```

Run the backend in a PowerShell terminal:

```powershell
cd backend
$env:DB_URL = "jdbc:postgresql://localhost:5434/teamspace_db"
$env:DB_USERNAME = "teamspace"
$env:DB_PASSWORD = "teamspace_dev_password"
$env:JWT_SECRET = "replace-with-at-least-32-random-bytes"
.\mvnw.cmd spring-boot:run
```

Run the frontend in another terminal:

```powershell
cd frontend
npm ci
npm run dev
```

Open http://localhost:5174. Vite proxies `/api` to the backend at http://localhost:8081. Flyway runs migrations on backend startup. Health is at http://localhost:8081/actuator/health.

## Verification

```powershell
cd frontend
npm run build
cd ..\backend
.\mvnw.cmd test
.\mvnw.cmd clean package
```

The Spring context test requires a reachable PostgreSQL instance compatible with the JVM timezone. The local database credentials above match `docker-compose.yml`.

## Tenant model

JWT identifies the user. `X-Organization-Id` selects the current workspace but grants no access by itself: tenant-scoped endpoints verify that the authenticated user is a member and scope project/task queries by organization. The selected organization is stored in browser local storage and survives refresh. Never treat this header as trusted authorization.

## API and deployment

- [API_DOCUMENTATION.md](API_DOCUMENTATION.md)
- [DEPLOYMENT.md](DEPLOYMENT.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- [docs/PRE_DEPLOYMENT_CHECKLIST.md](docs/PRE_DEPLOYMENT_CHECKLIST.md)
