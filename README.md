# SmartFinAgent

AI-powered personal finance management application built as a modular monolith backend (`sfa-backend`) and a separate React + TypeScript frontend (`sfa-ui`).

> **Core execution principle:** Gemini interprets the request. Java validates and executes the business operation. The database persists the result. React presents the result.

## Architecture

- **Backend (`sfa-backend/`)**: Java 21 target, Spring Boot `3.5.16`, Spring AI `1.1.8` (Google GenAI / Gemini), Spring Security `6.5.11` (HS256 JWT + rotating SHA-256 refresh tokens + BCrypt), Spring Data JPA / Hibernate `6.6.53.Final`, Flyway `11.7.2`, Actuator, Springdoc OpenAPI `2.10.2`, H2 (dev/test), PostgreSQL (prod).
- **Frontend (`sfa-ui/`)**: React `19.3.1`, TypeScript `7.1.2` (strict mode), Vite `8.4.4`, Tailwind CSS `4.3.5`, React Router `7.18.8`, Axios `1.22.0`, Recharts `3.11.3`, Lucide React `1.94.0`, Vitest + React Testing Library.
- **Documentation**:
  - [AGENTS.md](AGENTS.md) — mandatory architecture, security, and contributor rules
  - [ARCHITECTURE.md](ARCHITECTURE.md) — detailed system specification and roadmap
  - [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md) — verified implementation progress, versions, and test history

## Local Development

### 1. Run the Backend (`sfa-backend/`)

With Gemini enabled (requires a Google AI Studio API key):

```bash
cd sfa-backend
export GEMINI_API_KEY="your-gemini-api-key"
mvn spring-boot:run
```

Without Gemini (for local API/UI work):

```bash
cd sfa-backend
SPRING_AI_CHAT_MODEL=none mvn spring-boot:run
```

Local development endpoints:
- API base URL: `http://localhost:8080`
- Health / probes: `http://localhost:8080/actuator/health`
- Swagger UI (`dev` only): `http://localhost:8080/swagger-ui.html`
- H2 console (`dev` only, localhost): `http://localhost:8080/h2-console` (`jdbc:h2:mem:smartfinagent`, user `sa`, empty password)

### 2. Run the Frontend (`sfa-ui/`)

```bash
cd sfa-ui
npm install
npm run dev
```

Vite runs at `http://localhost:5173` and proxies `/api` requests to `http://localhost:8080`.
See `sfa-ui/.env.example` for `VITE_API_BASE_URL` when deploying frontend and backend on separate origins. Never place API keys or secrets in frontend env vars.

## Docker Compose Deployment (PostgreSQL + Backend)

```bash
cd sfa-backend
cp .env.example .env
# Edit .env and set strong POSTGRES_PASSWORD, DB_PASSWORD, JWT_SECRET (>= 32 bytes), and GEMINI_API_KEY
docker compose up --build -d
```

Production profile (`SPRING_PROFILES_ACTIVE=prod`) enforces:
- Flyway migrations with Hibernate `ddl-auto: validate`
- `JWT_SECRET` required (fails fast if missing or `< 32` bytes)
- H2 console disabled and Swagger/OpenAPI disabled by default (`OPENAPI_ENABLED=false`)
- Actuator exposes only `/actuator/health` (with `show-details: never`)
- Security headers (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`)

## Environment Variables (`sfa-backend/.env.example`)

| Variable | Required in prod | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Yes | PostgreSQL JDBC connection |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | For Compose | Postgres container init |
| `JWT_SECRET` | Yes (≥32 bytes) | HS256 signing key (ephemeral random key in `dev`/`test` only) |
| `CORS_ALLOWED_ORIGINS` | Recommended | Comma-separated allowed frontend origins (default `http://localhost:5173`) |
| `SPRING_AI_CHAT_MODEL` | No (`google-genai`) | Set `none` to disable Gemini integration |
| `GEMINI_API_KEY` | Yes (when chat enabled) | Google GenAI API key |
| `GEMINI_MODEL` | No (`gemini-3.5-flash-lite`) | Gemini model name |
| `RATE_LIMIT_AUTH_PER_MINUTE` | No (`20`) | Per-IP rate limit on `/api/auth/**` |
| `RATE_LIMIT_CHAT_PER_MINUTE` | No (`20`) | Per-user rate limit on `/api/chat` |
| `OPENAPI_ENABLED` | No (`false`) | Enable OpenAPI / Swagger UI in non-dev environments |

## API Overview

| Method | Path | Auth | Notes |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | BCrypt password, returns access JWT + refresh token |
| `POST` | `/api/auth/login` | Public | Returns access JWT + refresh token |
| `POST` | `/api/auth/refresh` | Public | Atomic rotation with reuse/theft detection |
| `POST` | `/api/auth/logout` | Public | Revokes supplied refresh token |
| `POST/GET` | `/api/expenses` | `ROLE_USER` | Create & filter user-scoped expenses |
| `GET/PUT` | `/api/expenses/{id}` | `ROLE_USER` | Retrieve & update owned expense |
| `DELETE` | `/api/expenses/{id}` | `ROLE_USER` | Returns `202 Accepted` confirmation challenge (does **not** delete directly) |
| `GET` | `/api/analytics/monthly` | `ROLE_USER` | Backend-calculated `BigDecimal` monthly summary |
| `GET` | `/api/analytics/categories` | `ROLE_USER` | Backend-calculated top spending categories |
| `POST/GET` | `/api/budgets` | `ROLE_USER` | Create & list overall/category monthly budgets |
| `GET/PUT` | `/api/budgets/{id}` | `ROLE_USER` | Retrieve & update owned budget |
| `GET` | `/api/budgets/utilization` | `ROLE_USER` | Backend-calculated utilization & overrun status |
| `POST` | `/api/budgets/alerts/check` | `ROLE_USER` | Evaluates & deduplicates `50/75/90/100%` alerts |
| `GET` | `/api/confirmations/pending` | `ROLE_USER` | Lists pending confirmations (no raw tokens) |
| `POST` | `/api/confirmations/{id}` | `ROLE_USER` | Atomically consumes token & deletes owned expense |
| `POST` | `/api/confirmations/{id}/cancel` | `ROLE_USER` | Cancels pending confirmation |
| `POST` | `/api/chat` | `ROLE_USER` | Gemini assistant with 10 registered Java tools & user-scoped `conversationId` |
| `GET` | `/actuator/health{,/liveness,/readiness}` | Public | Safe health probes |

## Verification Commands

```bash
# Backend build & tests
mvn -f sfa-backend/pom.xml -B clean verify

# Frontend tests, typecheck & production build
cd sfa-ui
npm test
npm run build
```

## Production Hardening Checklist

- Deploy behind TLS termination (HTTPS) and configure explicit `CORS_ALLOWED_ORIGINS`.
- Back rate limiting with a distributed store (e.g. Redis or API gateway) for multi-instance deployments.
- Add idempotency keys for mutating AI tools (`addExpense`, `createBudget`) before high-traffic production use.
- Configure automated PostgreSQL backups, point-in-time recovery, and secret rotation for `JWT_SECRET` and `GEMINI_API_KEY`.
- Verify live PostgreSQL, Docker Compose, and opt-in `GEMINI_API_KEY` workflows in the target environment before go-live.
