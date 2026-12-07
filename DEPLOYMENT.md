# Deployment guide

This repository includes a production-oriented container layout. It does not mean the product has been deployed or is production-certified. The current feature gaps and security work listed below must be addressed before a public multi-tenant launch.

## Local commands

```powershell
docker compose up -d postgres
cd backend
$env:DB_URL = "jdbc:postgresql://localhost:5434/teamspace_db"
$env:DB_USERNAME = "teamspace"
$env:DB_PASSWORD = "teamspace_dev_password"
$env:JWT_SECRET = "replace-with-at-least-32-random-bytes"
.\mvnw.cmd spring-boot:run
```

In a second terminal:

```powershell
cd frontend
npm ci
npm run dev
```

## Container deployment

1. Provision a Linux host with Docker Engine and Compose, persistent encrypted storage, and a DNS name.
2. Put an HTTPS reverse proxy/load balancer in front of the frontend container. Configure certificate renewal and forward `X-Forwarded-Proto` / `X-Forwarded-For`.
3. Copy `.env.example` to `.env` on the deployment host only. Generate unique values for `DB_PASSWORD` and `JWT_SECRET`; keep the file out of source control and restrict file permissions. Set `CORS_ALLOWED_ORIGINS` to the exact public origin.
4. Review `docker-compose.prod.yml` and use an externally managed PostgreSQL instance for higher availability. If using the bundled database, set up encrypted automated backups and perform a restore test before launch.
5. Build and start:

```sh
docker compose --env-file .env -f docker-compose.prod.yml build
docker compose --env-file .env -f docker-compose.prod.yml up -d
docker compose --env-file .env -f docker-compose.prod.yml ps
```

6. Verify `/actuator/health`, register a test account, and verify login, direct nested frontend route refresh, project CRUD, task status persistence, and tenant isolation using two organizations.
7. Back up PostgreSQL before every schema release. Flyway migrations run automatically on API startup; review migration SQL and test against a restored staging backup before production.

For a manual logical backup of the bundled container, stream the dump to protected storage outside the Compose volume:

```sh
docker compose --env-file .env -f docker-compose.prod.yml exec -T postgres \
  sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' > teamspace-$(date -u +%Y%m%dT%H%M%SZ).sql
```

Restore into a freshly provisioned database after verifying the target and backup:

```sh
cat teamspace-backup.sql | docker compose --env-file .env -f docker-compose.prod.yml exec -T postgres \
  sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
```

Automate encrypted off-host retention and run a restore drill; a local Docker volume alone is not a backup.

The Nginx container serves the Vite build, proxies `/api/` to Spring Boot, and falls back to `index.html` for nested React Router paths. The API and database ports are not published to the host in the production Compose file. Publish only through the reverse proxy, and do not expose PostgreSQL publicly.

## Environment variables

| Variable | Required | Description |
| --- | --- | --- |
| `POSTGRES_DB` | No | Database name, default `teamspace_db` |
| `POSTGRES_USER` | No | Database user, default `teamspace` |
| `DB_PASSWORD` | Yes | Strong database password |
| `DB_URL` | API | JDBC URL; container Compose sets this automatically |
| `DB_USERNAME` | API | Database user; container Compose sets this automatically |
| `JWT_SECRET` | Yes | At least 32 random bytes; use a secret manager |
| `JWT_EXPIRATION_MS` | No | JWT lifetime, defaults to one hour in prod |
| `CORS_ALLOWED_ORIGINS` | Yes | Comma-separated exact trusted browser origins |
| `HTTP_PORT` | No | Host port for frontend, default `8080` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_ENABLED`, `APP_BASE_URL` | No/currently unused | Reserved configuration for email features; SMTP delivery is not implemented yet |

Do not set secrets in Dockerfiles, commit `.env`, or print secrets in logs. Terminate TLS at a trusted proxy and restrict forwarded headers to that proxy.

## Current release limitations

Email invitations, organization member management, password reset, refresh tokens, account verification, rate limiting, complete role management, project-level permissions, comments, secure attachments, notifications, reports, and API documentation generation are not implemented. The current bearer token is stored in browser local storage. Assess and replace this session approach before a public launch. The bundled PostgreSQL volume is a single-host development/small deployment option, not a backup strategy or high-availability database.
