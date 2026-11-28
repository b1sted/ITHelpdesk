<h3 align="center">IT Helpdesk System</h3>

<p align="center">
    <strong>
    Corporate IT incident and service request management system.
    </strong>
</p>
<p align="center">
    <img src="https://img.shields.io/badge/Status-In_Development-yellow?style=flat-square" alt="Status">
    <img src="https://img.shields.io/badge/Java-21-blue?style=flat-square&logo=openjdk" alt="Java 21">
    <img src="https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?style=flat-square&logo=spring" alt="Spring Boot">
    <img src="https://img.shields.io/badge/PostgreSQL-16-4169E1?style=flat-square&logo=postgresql" alt="PostgreSQL">
    <img src="https://img.shields.io/badge/React-18-61DAFB?style=flat-square&logo=react" alt="React">
</p>
<hr>

<br>
<p align="center">
  <img src=".github/assets/demo.png" alt="IT Helpdesk System interface" width="600"/>
</p>
<br>

<hr>

## 📌 About

A coursework project aimed at developing an internal Service Desk / Helpdesk application for corporate IT support teams.

The system automates the intake of employee issues, facilitates transparent ticket assignment for support specialists, and tracks incident lifecycles through a strict state machine.

## 🛠 Tech Stack

* **Backend:** Java 21, Spring Boot 4.1 (Spring Web, Spring Data JPA, Spring Security, Validation), MapStruct, Gradle 9
* **Database:** PostgreSQL 16, Hibernate ORM, Flyway migrations
* **API Documentation:** Springdoc OpenAPI 3.1 (Swagger UI)
* **Frontend:** React 18, TypeScript, Vite, Tailwind CSS

## 🚀 Development

```bash
# 1. Clone the repository and enter the project directory
git clone https://github.com/b1sted/ItHelpdesk.git
cd ItHelpdesk

# 2. Start PostgreSQL
docker compose up -d

# 3. Run backend (REST API + Swagger UI on http://localhost:8080/swagger-ui.html)
./gradlew bootRun

# 4. Run frontend (SPA on http://localhost:5173, proxies /api to :8080)
cd frontend && npm ci && npm run dev
```

On first startup Flyway creates the schema and reference data (the `IT Service Desk`
department, four default categories and the support settings row), then the backend
creates the admin account `admin@company.ru` / `Admin2024!`
(overridable via `ADMIN_EMAIL` / `ADMIN_PASSWORD` / `ADMIN_FULL_NAME`).

## 📦 Production

```bash
# 1. Configure secrets (copy the template and replace every required value)
cp .env.example .env

# 2. Build images and start the whole stack (nginx + backend + postgres)
docker compose --env-file .env -f docker-compose.prod.yml up -d --build
```

The unprivileged nginx container serves the built SPA on port `8080`
(override with `PORT`) and proxies `/api` to the backend container. It also
proxies the Swagger UI and OpenAPI paths, but the production image runs with
`SPRING_PROFILES_ACTIVE=prod`, which disables Springdoc, so the API
documentation is available only in local development. PostgreSQL is only
reachable from the internal network and is never published to the host.

The SPA shell (`index.html`) is served with `Cache-Control: no-store`, while
hashed files under `/assets/` are cached immutably for 30 days. This guarantees
that a rebuilt frontend (for example, after enabling the statistics screen) is
picked up on the next navigation instead of an outdated cached bundle.

Environment variables (see `.env.example`):

| Variable | Description |
|:---|:---|
| `DB_PASSWORD` | PostgreSQL password, **required** |
| `JWT_SECRET` | HMAC secret, **required**, at least 32 bytes (`openssl rand -base64 48`) |
| `ADMIN_PASSWORD` | Initial admin password, **required** |
| `CORS_ALLOWED_ORIGINS` | Allowed frontend origins for the API (default `http://localhost:8080`) |
| `ADMIN_EMAIL` / `ADMIN_FULL_NAME` | Initial admin identity (sensible defaults) |
| `RATE_LIMIT_MAX_ATTEMPTS` / `RATE_LIMIT_MAX_ATTEMPTS_PER_IP` | Failed login attempts per email + client and per client address in 5 minutes (defaults `5` / `20`) |
| `TICKET_OVERDUE_HOURS` | Fallback SLA for unassigned tickets (default `24`) |
| `TICKET_AUTO_CLOSE_CHECK_MS` | How often resolved tickets are auto-closed (default `3600000`) |
| `PORT` | Public nginx port (default `8080`) |

Both images are built without secrets, run as non-root users and expose
container health checks that Compose uses to order startup.

## ✅ Quality Checks

```bash
./gradlew test                 # unit + PostgreSQL integration tests (Docker required)
./gradlew build -x test        # build the backend archive
cd frontend && npm run lint    # frontend linting
cd frontend && npm run build   # type-check + production bundle
```

## 📚 API

* Base path: `/api/v1`
* Health probe: `GET /api/v1/health` (public)
* Swagger UI (development): `http://localhost:8080/swagger-ui.html`
* OpenAPI JSON (development): `http://localhost:8080/v3/api-docs`

The production profile disables Springdoc, so the two documentation URLs
above are not available in the production stack.

## 🔐 Security Notes

* JWT (HS256, 24 h) with user re-validation on every request.
* Login rate limiting: 5 failed attempts per email + client address and 20 per
  client address in 5 minutes → `429`. The limiter is in-memory, so the limits
  apply per application instance.
* Protected resources are masked as `404` for unauthenticated / unauthorized requests.
* Production containers run as non-root; PostgreSQL stays on an internal Docker network.

## 📄 License

This project is licensed under the [GNU General Public License v3.0](https://www.gnu.org/licenses/gpl-3.0.html).
See the [LICENSE](LICENSE) file for the full text.
