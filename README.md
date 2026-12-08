# MusclesPro: gym booking system

Final project, supporting material for the presentation and the demo.

**Live demo:** http://bis-project.izettaioni.fvds.ru. The demo accounts are listed [below](#demo-accounts).

| | |
|---|---|
| **Topic** | Gym class booking and access management system |
| **Aim** | By the Week 15 defense, deliver a deployed web system in which a gym member books a class and gets through the entrance with a single-use QR code in under one minute, in English, Russian and Kazakh. |
| **Stack** | Java 17+ / Spring Boot 4, PostgreSQL 17 + Flyway, React 18 + Vite + Tailwind, Docker, GitHub Actions |

## Contents

1. [Objectives](#objectives)
2. [Competitive analysis](#competitive-analysis)
3. [SWOT analysis](#swot-analysis)
4. [Use-Case diagram](#use-case-diagram)
5. [ER diagram](#er-diagram)
6. [Features, mapped to the demo criteria](#features-mapped-to-the-demo-criteria)
7. [How to run](#how-to-run)
8. [Architecture and API](#architecture-and-api)
9. [Deployment](#deployment)

## Objectives

1. **Database and API.** Design a normalized PostgreSQL schema with 10+ entities, PK/FK and constraints that block double booking and schedule clashes. Expose it as a REST API with role-based access (`CLIENT`, `STAFF`, `ADMIN`).
2. **Member web app.** Schedule, booking and cancellation, memberships, a single-use QR entry code, workout tracking with progress charts, and a full EN / RU / KZ interface.
3. **Admin panel.** QR scanner for reception, create and cancel classes, change the trainer of a class, edit the exercise catalog, and manage user roles.
4. **AI coach.** Answers questions using the member's own bookings, membership and workouts, and falls back to rule-based answers when the model is unavailable.
5. **Quality and delivery.** 224 automated tests on a real database, plus CI/CD that tests and deploys every push to a public server.

## Competitive analysis

| Criterion | **MusclesPro** | [1Fit](https://1fit.app/en) | [Mindbody](https://www.mindbodyonline.com/) |
|---|---|---|---|
| What it is | A gym's own booking and access system | A single subscription to many partner gyms in the city | Management software for studios and gyms |
| Who uses it | One gym: its members, reception and admins | The member, across many venues | Studio owners and their clients |
| Gym runs its own schedule, trainers, rooms and roles | Yes, in the admin panel | No, it is a consumer membership | Yes |
| Kazakh and Russian interface | Yes: EN / RU / KZ | Yes: RU / KZ / EN | No Kazakh |
| Cost for the gym | Free, self-hosted | Becomes a partner venue of the aggregator | From $79 / month (Starter plan, per Capterra) |
| Entry control | Single-use QR, valid 5 minutes, checked by reception | QR code in the app at the entrance | Front-desk check-in tools |

**Our niche:** small and mid-size gyms in Kazakhstan that want their own system in the local languages, without a monthly fee and without handing their members over to an aggregator.

**What we add on top:**
- an AI coach that answers from the member's own bookings, membership and workouts;
- workout analytics;
- database-level protection against double bookings and schedule clashes.

## SWOT analysis

![SWOT analysis](docs/diagrams/swot.png)

**Decision: GO, launch a pilot in one gym.** The strengths already cover the full member journey and are covered by tests. Before the pilot we close the critical weaknesses: real payments, HTTPS, workout data on the server, and backups.

## Use-Case diagram

There are three human actors (Client, Reception staff, Administrator) and two external systems (Gemini AI, Fitness device). The diagram has 15 use cases and 2 «include» relationships. Administrator is a generalization of Reception staff: an admin can do everything reception can do.

![Use-Case diagram](docs/diagrams/use-case.png)

## ER diagram

The diagram shows 10 core entities with primary keys (PK), foreign keys (FK) and unique keys (UK), drawn in crow's-foot notation.

![ER diagram](docs/diagrams/er-diagram.png)

**Relationships:**
- **1:1 (optional):**
  - `users` – `trainers`;
  - `bookings` – `visits`.
- **1:N:**
  - `users` → `bookings`, `memberships`, `devices`, `visits`;
  - `trainers` → `gym_classes`;
  - `gym_classes` → `bookings`;
  - `membership_plans` → `memberships`;
  - `devices` → `metrics`.
- **M:N:**
  - `users` ↔ `gym_classes` through `bookings`;
  - `exercises` ↔ `muscle_groups` through `exercise_muscle_groups`.

**Integrity rules enforced by the database itself:**

| Constraint | What it blocks |
|---|---|
| `uq_users_email` | The same email registered twice, in any letter case |
| `uq_bookings_active` | Booking the same class twice |
| `ex_classes_trainer_time` | A trainer in two overlapping classes |
| `ex_classes_room_time` | A room used by two overlapping classes |
| `used_qr_nonces` | Using the same QR code twice |

The full ER diagram, with every table including the training and gamification ones, is in [`docs/database-erd.md`](docs/database-erd.md). The schema itself is in the Flyway migrations in [`db/migration`](src/main/resources/db/migration).

The diagram sources are `docs/diagrams/*.svg`, generated by [`build.py`](docs/diagrams/build.py). Run [`render.sh`](docs/diagrams/render.sh) to export the PNGs.

## Features, mapped to the demo criteria

### Core features

| # | Feature | Who uses it |
|---|---|---|
| 1 | Registration and login with JWT: access token for 15 minutes, refresh token for 30 days with rotation | Everyone |
| 2 | User profile and interface language | Everyone |
| 3 | Class schedule for 14 days, with free places, trainer and room | Client |
| 4 | Book a class and cancel a booking; capacity and duplicate checks | Client |
| 5 | Memberships: choose a plan, see visits left and the expiry date | Client |
| 6 | Single-use QR entry code, valid 5 minutes. Reception scans it, a visit is deducted, the booking is marked attended | Client, Staff |
| 7 | Workout log, XP and badges, analytics charts by muscle group and exercise progress | Client |
| 8 | Fitness device connection and metrics: heart rate, steps, calories | Client |
| 9 | AI coach (Google Gemini) that answers using the member's own data | Client |
| 10 | Toast notifications for every action and error, translated into the current language | Everyone |

### Multilanguage support (EN / RU / KZ)

- The language switch is in the header and applies to the whole UI instantly. The choice is saved in the browser and in the profile.
- The translations live in [`web/src/lib/localization.ts`](web/src/lib/localization.ts): the key is the English text and the value is `[Russian, Kazakh]`.
- Backend error codes are translated into the same language.
- The AI coach replies in the interface language.

### Search

The header search bar looks across **three data types** at once and groups the results:
- class schedule;
- exercises and their muscle groups;
- workout plans.

It searches the translated names, so it works in any of the three languages. Code: `GlobalSearch` in [`AppShell.tsx`](web/src/components/AppShell.tsx).

The admin panel adds a server-side search over users by name, email and role: `GET /users?q=&role=`, a case-insensitive SQL `LIKE` with bound parameters.

### Admin panel (role-based)

| Operation | What the admin panel does | Role |
|---|---|---|
| **Create** | Create a class: type, trainer, room, time, capacity | ADMIN |
| **Read** | Schedule for 14 days with participants, user list with search, visit log | STAFF, ADMIN |
| **Update** | Change the trainer of a scheduled class, edit an exercise (name, description, muscle groups), change a user's role | ADMIN |
| **Delete** | Cancel a class. This is a soft delete: the class stays in history, and its bookings are cancelled | ADMIN |
| Scanner | Check the entry QR: GRANTED or DENIED with the reason | STAFF, ADMIN |

How access is enforced:
- The backend checks the role on every endpoint with `@PreAuthorize`. A request without a token gets 401, and a request with the wrong role gets 403.
- The frontend hides the panel from clients, but that is only for convenience. The real check is on the server.
- Tests prove it: see [`AdminEditingIT`](src/test/java/kz/gymbooking/db/AdminEditingIT.java).

### Demo accounts

All demo accounts share the password `password123`. These are demo data only.

| Email | Role |
|---|---|
| client@gym.kz | CLIENT: active membership, booking history, a device with 14 days of metrics |
| client2@gym.kz, client3@gym.kz | CLIENT |
| staff@gym.kz | STAFF: QR scanner, schedule and participants |
| admin@gym.kz | ADMIN: everything above, plus creating classes, editing exercises and changing roles |

## How to run

You need Docker, JDK 17 or 21, Maven and Node.js 18+.

**1. Database** (PostgreSQL 17 in Docker, on port 5433):

```bash
DB_PORT=5433 docker compose up -d
```

**2. Backend** (http://localhost:8080/api/v1). Flyway creates the schema and loads the demo data:

```bash
mvn spring-boot:run
```

**3. Frontend** (http://localhost:5173). Vite proxies `/api` to the backend:

```bash
cd web && npm install && npm run dev
```

**Tests** use Testcontainers, so Docker must be running:

```bash
mvn test
```

To build the frontend with a type check, run `npm run build` in `web/`.

### Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/gym` | Database address |
| `DB_USER` / `DB_PASSWORD` | `gym` / `gym` | Database credentials |
| `APP_JWT_SECRET` | dev value | JWT signing secret, at least 32 bytes; required in production |
| `GEMINI_API_KEY` | empty | Google Gemini key for the AI coach; never commit it |
| `GEMINI_MODEL` | `gemini-flash-lite-latest` | Gemini model |
| `GEMINI_BASE_URL` | `https://generativelanguage.googleapis.com` | Gemini endpoint; set it to a proxy where Google blocks the region (see `deploy/gemini-proxy/`) |
| `ANTHROPIC_API_KEY` | empty | Optional Claude key |
| `ASSISTANT_PROVIDER` | `auto` | `gemini`, `claude` or `auto` |

The AI coach works without a key too: it then answers from the member's data with rule-based logic.

## Architecture and API

```
Browser (React) ──► Caddy ──/api/*──► Spring Boot (/api/v1) ──JDBC──► PostgreSQL
                                          │
                                          └──► Gemini API (through a proxy)
```

### Project layout

```
src/main/java/kz/gymbooking/
  controller/   REST endpoints
  service/      business logic: schedule, bookings, memberships, QR access, devices
  assistant/    AI coach: context builder, Gemini and Claude clients, fallback, rate limit
  repository/   Spring Data JPA (training tables use JdbcTemplate)
  domain/, dto/ entities, request and response bodies
  security/     JWT, roles, access rules
  job/          scheduled jobs: finishing past classes, expiring memberships
src/main/resources/db/   Flyway migrations and the demo seed
src/test/                224 tests: unit, integration (*IT) on a real database
web/src/                 React app: routes/, lib/api.ts, lib/app-store.tsx, lib/localization.ts
docs/diagrams/           SWOT, Use-Case, ER diagrams
```

### Main endpoints

The base URL is `/api/v1`. The full OpenAPI contract is in [`gym-booking-api.yaml`](src/main/resources/static/gym-booking-api.yaml). Errors are returned as `application/problem+json` with a `code` field.

| Method | Path | Purpose |
|---|---|---|
| POST | /auth/register, /auth/login, /auth/refresh, /auth/logout | Accounts and tokens |
| GET, PATCH | /users/me | Own profile |
| GET, PATCH | /users, /users/{id}/role | User list with search, role change (ADMIN) |
| GET, POST, PATCH | /classes, /classes/{id} | Schedule; create and change classes |
| POST | /classes/{id}/cancel | Cancel a class |
| GET | /classes/{id}/bookings | Participants of a class |
| POST | /bookings, /bookings/{id}/cancel | Book a class, cancel a booking |
| GET, POST | /membership-plans, /memberships | Plans and buying a membership |
| POST | /access/qr-token | Entry QR (CLIENT) |
| POST | /access/check-in | Check the QR at the door (STAFF, ADMIN) |
| GET | /access/visits | Visit log |
| GET, PUT | /exercises, /exercises/{id} | Exercise catalog, edit an exercise (ADMIN) |
| GET, POST, DELETE | /users/me/devices[/{id}], /users/me/metrics | Fitness devices and metrics |
| GET, POST | /assistant/messages | AI coach |

## Deployment

GitHub Actions ([`deploy.yml`](.github/workflows/deploy.yml)) runs on every push to `master` of the fork `IzettaIonni/BIS_project`:
1. runs the backend tests and the frontend build;
2. builds the Docker images `bis-project-api` and `bis-project-web`;
3. copies them to the server and starts them with [`deploy/docker-compose.yml`](deploy/docker-compose.yml).

Secrets (`DB_PASSWORD`, `APP_JWT_SECRET`, `GEMINI_API_KEY`) live only in the server's `.env` and in the GitHub secrets.
