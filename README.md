<h3 align="center">IT Helpdesk System</h3>

<p align="center">
    <strong>
    Corporate IT incident and service request management system.
    </strong>
</p>
<p align="center">
    <img src="https://img.shields.io/badge/Java-21-blue?style=flat-square&logo=openjdk" alt="Java 21">
    <img src="https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?style=flat-square&logo=spring" alt="Spring Boot 4.1">
    <img src="https://img.shields.io/badge/PostgreSQL-16-4169E1?style=flat-square&logo=postgresql" alt="PostgreSQL 16">
    <img src="https://img.shields.io/badge/React-18-61DAFB?style=flat-square&logo=react" alt="React 18">
    <img src="https://img.shields.io/badge/License-GPLv3-yellow?style=flat-square" alt="License GPLv3">
</p>
<p align="center">
    <a href="#features">Features</a> •
    <a href="#tech-stack">Tech Stack</a> •
    <a href="#development">Development</a> •
    <a href="#configuration">Configuration</a> •
    <a href="#production">Production</a> •
    <a href="#api">API</a> •
    <a href="#quality-checks">Quality Checks</a> •
    <a href="#security">Security</a> •
    <a href="#license">License</a>
</p>
<hr>

A coursework project aimed at building an internal Service Desk application for corporate IT support teams. The system handles the intake of employee issues, distributes tickets among support specialists, and tracks each incident through an explicit state machine with a complete action history.

<br>
<p align="center">
  <img src=".github/assets/demo.png" alt="IT Helpdesk System interface" width="600"/>
</p>
<br>

## Features

- **Role-based access**: employees submit and track their own tickets, specialists work the support queue, managers supervise workload and SLA, administrators manage reference data and accounts.
- **Ticket lifecycle**: a strict `NEW` → `IN_PROGRESS` → `WAITING_USER` → `ANSWERED` → `RESOLVED` → `CLOSED` state machine, including reopening with a mandatory reason.
- **Assignment and capacity**: specialists claim unassigned tickets; a per-agent active-ticket limit is enforced under a database lock. Release and reassignment requests are decided by a manager or administrator.
- **SLA and deadlines**: per-agent resolution limits, a configurable fallback for unassigned tickets, deadline extensions with a reason, and automatic prolongation after release or reassignment.
- **Conversation history**: immutable ticket messages; a reply from the author moves a paused ticket back to `ANSWERED`.
- **Closure and reopen history**: unfulfillable tickets are closed by the assignee with a mandatory reason; every such closure and every reopening is stored as a separate immutable record.
- **Statistics**: per-agent workload and overdue counts, ticket dynamics by month or year, and average resolution time.
- **Automation**: a scheduler closes resolved tickets after a configurable window.
- **Administration**: departments, categories, users and roles are managed from the admin console; managers and administrators adjust agent limits in the statistics screen.

## Tech Stack

| Layer | Technology |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1 (Spring Web, Spring Data JPA, Spring Security, Validation), MapStruct |
| Database | PostgreSQL 16, Hibernate ORM, Flyway migrations |
| API documentation | Springdoc OpenAPI 3.1 (Swagger UI) |
| Frontend | React 18, TypeScript, Vite, Tailwind CSS |
| Build | Gradle 9, npm |

## Development

Requirements:

- JDK 21.
- Docker with Docker Compose (for PostgreSQL and the integration tests).
- Node.js 18 or newer and npm (for the frontend).

```bash
# 1. Clone the repository and enter the project directory
git clone https://github.com/b1sted/ithelpdesk.git
cd ithelpdesk

# 2. Start PostgreSQL
docker compose up -d

# 3. Run the backend (REST API and Swagger UI on http://localhost:8080)
./gradlew bootRun

# 4. Run the frontend (SPA on http://localhost:5173, proxies /api to :8080)
cd frontend && npm ci && npm run dev
```

On first startup Flyway creates the schema and reference data (the `IT Service Desk` department, four default categories and the support settings row), then the backend creates the initial administrator account. Local defaults are `admin@company.ru` / `Admin2024!`; override them with `ADMIN_EMAIL`, `ADMIN_PASSWORD` and `ADMIN_FULL_NAME`. Seeding is idempotent and can be disabled with `SEED_ENABLED=false`.

## Configuration

The application reads its settings from environment variables; local development works with the defaults. Production deployments use the `.env` file described in [`.env.example`](.env.example).

| Variable | Default | Description |
| --- | --- | --- |
| `DB_PASSWORD` | `postgres` locally | PostgreSQL password. **Required** in production. |
| `JWT_SECRET` | development-only value | HS256 signing secret, at least 32 bytes. **Required** in production. |
| `ADMIN_PASSWORD` | `Admin2024!` locally | Initial administrator password. **Required** in production. |
| `ADMIN_EMAIL` | `admin@company.ru` | Initial administrator email. |
| `ADMIN_FULL_NAME` | `Главный администратор` | Initial administrator display name. |
| `SEED_ENABLED` | `true` | Enables creation of the initial administrator account. |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` locally, `http://localhost:8080` in production Compose | Comma-separated list of allowed frontend origins. |
| `RATE_LIMIT_MAX_ATTEMPTS` | `5` | Failed login attempts per email and client address. |
| `RATE_LIMIT_MAX_ATTEMPTS_PER_IP` | `20` | Failed login attempts per client address across all accounts. |
| `RATE_LIMIT_WINDOW_SECONDS` | `300` | Length of the rate-limit window. |
| `TICKET_OVERDUE_HOURS` | `24` | Fallback SLA for tickets without an assigned specialist. |
| `TICKET_AUTO_CLOSE_CHECK_MS` | `3600000` | Interval between auto-close checks for resolved tickets. |
| `PORT` | `8080` | Public nginx port in the production stack. |

The `prod` profile enables strict secret validation and disables Springdoc. In that profile the application refuses to start with the development JWT secret or the development administrator password.

## Production

```bash
# 1. Configure secrets (copy the template and replace every required value)
cp .env.example .env

# 2. Build the images and start the stack (nginx + backend + PostgreSQL)
docker compose --env-file .env -f docker-compose.prod.yml up -d --build
```

The unprivileged nginx container serves the SPA on port `8080` (override with `PORT`) and proxies `/api` to the backend. PostgreSQL is reachable only from the internal Compose network. Both application images run as non-root users and expose health checks that Compose uses to order startup.

The SPA shell (`index.html`) is served with `Cache-Control: no-store`, while hashed files under `/assets/` are cached immutably for 30 days, so a rebuilt frontend is picked up on the next navigation.

## API

All endpoints are served under `/api/v1`:

- `GET /api/v1/health` — public health probe, returns `{"status":"UP"}`.
- `POST /api/v1/auth/login` — authentication and JWT issuance.
- `/api/v1/tickets` — ticket queues, details, claims, status transitions, deadlines and messages.
- `/api/v1/requests` — release and reassignment requests and manager decisions.
- `/api/v1/users`, `/api/v1/departments`, `/api/v1/categories` — user administration and reference data.
- `/api/v1/statistics` — agent workload and period dynamics.
- `/api/v1/settings/support` — the auto-close window for resolved tickets.

In development, Swagger UI is available at `http://localhost:8080/swagger-ui.html` and the OpenAPI document at `http://localhost:8080/v3/api-docs`. The production image disables both.

## Quality Checks

```bash
./gradlew test                 # unit and PostgreSQL integration tests (Docker required)
./gradlew build -x test        # build the backend archive
cd frontend && npm run lint    # frontend linting
cd frontend && npm run build   # type-check and production bundle
```

## Security

- Passwords are hashed with BCrypt; accounts are deactivated rather than deleted, preserving ticket and message history.
- JWTs use HS256 with a 24-hour lifetime. Every request re-validates the account, its role and its token version, so role changes, password changes and deactivation apply immediately.
- Protected resources are masked as `404 Not Found` for unauthenticated and unauthorized requests instead of returning `401` or `403`.
- Login attempts are limited per email and client address and separately per client address. The limiter is in-memory, so the limits apply per application instance.
- Production containers run as non-root users, and PostgreSQL is not published to the host.

## License

Distributed under the **GNU General Public License v3.0**. See [LICENSE](./LICENSE) for the full text.
