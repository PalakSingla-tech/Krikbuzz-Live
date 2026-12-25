# Krikbuzz-Live

A real-time, mobile-first cricket match centre engineered for low-latency live score fan-out, gap-free reconnect replay, next-over predictions, moderated fan chat, and grounded AI commentary & Q&A.

**Tech Stack:** `Java 21` · `Spring Boot 4` · `Spring Security (JWT)` · `WebSockets` · `PostgreSQL 16` · `Flyway` · `Redis 7 (Pub/Sub, Lua, Locks)` · `Docker` · `Nginx` · `Gemini AI` · `React` · `TypeScript` · `Tailwind CSS`

---

## Key Engineering Highlights

### Real-Time Feed & Reliability
- **Gap-Free WebSocket Replay:** `/ws?matchId=<id>&since=<seq>` buffers concurrent live messages while replaying missed deliveries from PostgreSQL, deduplicating `ball` frames by `seq` while forwarding non-ball events (`commentary`, `chat`, `leaderboard_update`, `summary`) in order.
- **Strict Concurrency & Data Integrity:** Globally monotonic `seq` per match enforced via PostgreSQL `SELECT ... FOR UPDATE` row locking and unique constraints; overs and run rates are computed strictly from legal deliveries, with `match_run` supporting infinite match loops.
- **Horizontal Scaling:** Redis Pub/Sub (`match:*`) fans out every event across **2 Spring Boot instances behind Nginx** (`docker-compose.scale.yml`), while a TTL Redis leader lock ensures only one instance drives the match simulator (with automatic failover).
- **25s WebSocket Heartbeats** and automatic dead-session cleanup.

### Auth, Predictions & Moderated Chat
- **Role-Based Auth:** BCrypt password hashing, HS256 JWT Bearer auth, `FAN` role enforced on signup, startup-seeded `ADMIN`, and server-enforced `401`/`403` on admin simulation endpoints.
- **Next-Over Predictions & Live Leaderboard:** Predictions (`0-5`, `6-10`, `11+`) lock as soon as any ball (including wides/no-balls) begins the over, enforce one pick per fan per over via DB unique constraint (`409`), and score idempotently in a `REQUIRES_NEW` transaction (`10` exact, `3` adjacent, `0` otherwise), voiding incomplete overs on all-out/chase.
- **Atomic Rate-Limited & Moderated Chat:** Per-user sliding window (**5 messages / 10s** → `429`) executed atomically via a **Redis Lua script** (with in-memory fallback), paired with instant local blocklist + Gemini AI moderation (**`422`** on abuse) and persistent history.

### Grounded AI & Progressive Web App UX
- **Non-Blocking AI Commentary:** Generated asynchronously on a bounded `aiExecutor` (`DiscardPolicy` so AI latency can never block live delivery) with deterministic template fallback when rate-limited or offline.
- **Grounded "Ask the Match":** Computes match facts in Java/SQL first, answers core stats deterministically, explicitly refuses unanswerable questions, and validates every numeric token in LLM responses before returning an answer.
- **Innings Summaries:** Automatically generates and persists 3 highlights when an innings concludes (idempotent per `match_run` & `innings`), with deterministic SQL fallback and live WebSocket broadcast.
- **Voice Ask & Offline Support:** Browser Web Speech API (`en-IN`) voice input (populates input for confirmation), browser wicket notifications, and a service worker + `localStorage` snapshot keeping the last saved scorecard visible offline with automatic reconnect catch-up.
- **Accessibility & Responsive UI:** Mobile-first layout, loading/empty/retry states, `aria-live="polite"` score updates, `aria-live="assertive"` wicket announcements, keyboard-navigable tabs, focus rings, and `prefers-reduced-motion` support.

---

## Architecture

```mermaid
flowchart LR
    Client["React Web Client (Mobile-first / PWA)"] -- "REST + JWT (/api)" --> Nginx["Nginx Load Balancer (:8080)"]
    Client -- "WebSocket (/ws?matchId&since)" --> Nginx
    Nginx --> B1["Spring Boot #1 (Simulator Leader)"]
    Nginx --> B2["Spring Boot #2"]
    B1 --> PG[("PostgreSQL 16 + Flyway")]
    B2 --> PG
    B1 <--> Redis[("Redis 7 (Pub/Sub · Lua · Lock)")]
    B2 <--> Redis
    B1 -. "Async (non-blocking)" .-> AI["Gemini API"]
    B2 -. "Async (non-blocking)" .-> AI
```

---

## Performance Benchmarks

Verified with `node scripts/ws-load-test.mjs` against live servers (SLA target: **all 50 clients within `< 1000 ms`**, zero gaps/duplicates):

**Single Spring Boot instance:**
```text
[1/2] Opening 50 concurrent WebSocket clients at since=13086...
  PASS: 50/50 clients got seq=13087 | spread=41ms | p95=40ms | duplicates=0

[2/2] Reconnect replay test from since=13087 (waiting ~8s for missed balls)...
  PASS: Replayed 3 missed balls (#13088..#13090, backend at #13090) in exact order with 0 gaps and 0 duplicates
```

**Scaled deployment (2 Spring Boot instances + Redis Pub/Sub + Nginx):**
```text
[1/2] Opening 50 concurrent WebSocket clients at since=56...
  PASS: 50/50 clients got seq=57 | spread=202ms | p95=188ms | duplicates=0

[2/2] Reconnect replay test from since=57 (waiting ~8s for missed balls)...
  PASS: Replayed 5 missed balls (#58..#62, backend at #62) in exact order with 0 gaps and 0 duplicates
```

---

## API & WebSocket Contract

| Method / Channel | Path | Auth | Notes |
|---|---|---|---|
| `GET` | `/api/health` | Public | Exact `{"status":"ok"}` |
| `POST` | `/api/auth/signup` | Public | `{email, password, name}` → `201 {token, user}` (always `FAN`) |
| `POST` | `/api/auth/login` | Public | `{email, password}` → `200 {token, user}` |
| `GET` | `/api/matches` | Public | Matches with live `scorecard` (incl. `lastSeq`, `nextOver`) |
| `GET` | `/api/matches/{id}/balls?since={seq}` | Public | `{balls: [...]}` strictly after `seq` |
| `POST` | `/api/matches/{id}/simulate` | `ADMIN` | Optional delivery override body (`401` guest, `403` fan) |
| `POST` | `/api/matches/{id}/predictions` | Auth | `{innings, over, bucket: "0-5" \| "6-10" \| "11+"}` (`409` locked/dup) |
| `GET` | `/api/matches/{id}/predictions/me` | Auth | Current fan's predictions for active `matchRun` |
| `GET` | `/api/matches/{id}/leaderboard` | Public | Live ranked leaderboard |
| `GET` | `/api/matches/{id}/chat?limit=50` | Public | Recent chat history (oldest → newest) |
| `POST` | `/api/matches/{id}/chat` | Auth | `{text}` (`201`, `429` rate limit, `422` moderation) |
| `POST` | `/api/matches/{id}/ask` | Auth | `{question}` → `{answer}` |
| `GET` | `/api/matches/{id}/summary` | Public | Latest innings 3-highlight summary (or `204`) |
| `WS` | `/ws?matchId={id}&since={seq}` | Public | Emits `ball`, `commentary`, `chat`, `leaderboard_update`, `summary` |

---

## Environment Variables

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/krikbuzz` | PostgreSQL JDBC URL |
| `DB_USER` / `DB_PASSWORD` | `krikbuzz` / `krikbuzz` | Database credentials |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis connection |
| `JWT_SECRET` | local dev fallback (≥32 bytes) | HS256 signing key |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin@krikbuzz.local` / `Admin@12345` | Local demo admin account seeded on startup |
| `SIMULATOR_ENABLED` | `true` | Enables 2.5s auto-simulator for `demo` |
| `GEMINI_MODEL` | `gemini-2.5-flash` | Configurable Gemini model ID |

---

## Running Locally

### 1. Start PostgreSQL & Redis
```powershell
docker compose up -d
```

### 2. Run the Backend (`http://localhost:8080`)
```powershell
.\mvnw.cmd spring-boot:run
```

### 3. Run the Scaled Stack (2 Instances + Redis Pub/Sub + Nginx)
```powershell
docker compose -f docker-compose.scale.yml up --build -d
```
Nginx exposes both instances at `http://localhost:8080` and `ws://localhost:8080/ws`.

### 4. Run the Frontend (`http://localhost:5173`)
In the frontend repository (`krikbuzz-live-cd5`):
```powershell
pnpm install
pnpm dev
```
*(Vite proxies `/api` and `/ws` directly to `http://localhost:8080`.)*

---

## Automated Tests

### Unit & Contract Tests
```powershell
.\mvnw.cmd test
```
- `CoreLogicUnitTest` — bucket scoring, legal-ball overs/run rate, match fact calculation, moderation rules, grounded Q&A, and hallucination blocking.
- `KrikbuzzContractTest` — `/api/health`, auth/roles (`401`/`403`/`409`), simulation & `balls?since=`, prediction locking/duplicates, chat rate limiting (`429`) & moderation (`422`), and Ask refusal/grounding.

### 50-Client WebSocket Fan-Out & Reconnect Replay Test
With the backend running on `http://localhost:8080`:
```powershell
npm install --no-save ws   # only needed on Node < 22
node scripts/ws-load-test.mjs
```

# Krikbuzz Live

A real-time, mobile-first cricket match centre engineered for low-latency live score fan-out, gap-free reconnect replay, next-over predictions, moderated fan chat, and grounded AI commentary & Q&A.

**Tech Stack:** `Java 21` · `Spring Boot 4` · `Spring Security (JWT)` · `WebSockets` · `PostgreSQL 16` · `Flyway` · `Redis 7 (Pub/Sub, Lua, Locks)` · `Docker` · `Nginx` · `Gemini AI` · `React` · `TypeScript` · `Tailwind CSS`

---

## Key Engineering Highlights

### Real-Time Feed & Reliability
- **Gap-Free WebSocket Replay:** `/ws?matchId=<id>&since=<seq>` buffers concurrent live messages while replaying missed deliveries from PostgreSQL, deduplicating `ball` frames by `seq` while forwarding non-ball events (`commentary`, `chat`, `leaderboard_update`, `summary`) in order.
- **Strict Concurrency & Data Integrity:** Globally monotonic `seq` per match enforced via PostgreSQL `SELECT ... FOR UPDATE` row locking and unique constraints; overs and run rates are computed strictly from legal deliveries, with `match_run` supporting infinite match loops.
- **Horizontal Scaling:** Redis Pub/Sub (`match:*`) fans out every event across **2 Spring Boot instances behind Nginx** (`docker-compose.scale.yml`), while a TTL Redis leader lock ensures only one instance drives the match simulator (with automatic failover).
- **25s WebSocket Heartbeats** and automatic dead-session cleanup.

### Auth, Predictions & Moderated Chat
- **Role-Based Auth:** BCrypt password hashing, HS256 JWT Bearer auth, `FAN` role enforced on signup, startup-seeded `ADMIN`, and server-enforced `401`/`403` on admin simulation endpoints.
- **Next-Over Predictions & Live Leaderboard:** Predictions (`0-5`, `6-10`, `11+`) lock as soon as any ball (including wides/no-balls) begins the over, enforce one pick per fan per over via DB unique constraint (`409`), and score idempotently in a `REQUIRES_NEW` transaction (`10` exact, `3` adjacent, `0` otherwise), voiding incomplete overs on all-out/chase.
- **Atomic Rate-Limited & Moderated Chat:** Per-user sliding window (**5 messages / 10s** → `429`) executed atomically via a **Redis Lua script** (with in-memory fallback), paired with instant local blocklist + Gemini AI moderation (**`422`** on abuse) and persistent history.

### Grounded AI & Progressive Web App UX
- **Non-Blocking AI Commentary:** Generated asynchronously on a bounded `aiExecutor` (`DiscardPolicy` so AI latency can never block live delivery) with deterministic template fallback when rate-limited or offline.
- **Grounded "Ask the Match":** Computes match facts in Java/SQL first, answers core stats deterministically, explicitly refuses unanswerable questions, and validates every numeric token in LLM responses before returning an answer.
- **Innings Summaries:** Automatically generates and persists 3 highlights when an innings concludes (idempotent per `match_run` & `innings`), with deterministic SQL fallback and live WebSocket broadcast.
- **Voice Ask & Offline Support:** Browser Web Speech API (`en-IN`) voice input (populates input for confirmation), browser wicket notifications, and a service worker + `localStorage` snapshot keeping the last saved scorecard visible offline with automatic reconnect catch-up.
- **Accessibility & Responsive UI:** Mobile-first layout, loading/empty/retry states, `aria-live="polite"` score updates, `aria-live="assertive"` wicket announcements, keyboard-navigable tabs, focus rings, and `prefers-reduced-motion` support.

---

## Architecture

```mermaid
flowchart LR
    Client["React Web Client (Mobile-first / PWA)"] -- "REST + JWT (/api)" --> Nginx["Nginx Load Balancer (:8080)"]
    Client -- "WebSocket (/ws?matchId&since)" --> Nginx
    Nginx --> B1["Spring Boot #1 (Simulator Leader)"]
    Nginx --> B2["Spring Boot #2"]
    B1 --> PG[("PostgreSQL 16 + Flyway")]
    B2 --> PG
    B1 <--> Redis[("Redis 7 (Pub/Sub · Lua · Lock)")]
    B2 <--> Redis
    B1 -. "Async (non-blocking)" .-> AI["Gemini API"]
    B2 -. "Async (non-blocking)" .-> AI
```

---

## Performance Benchmarks

Verified with `node scripts/ws-load-test.mjs` against live servers (SLA target: **all 50 clients within `< 1000 ms`**, zero gaps/duplicates):

**Single Spring Boot instance:**
```text
[1/2] Opening 50 concurrent WebSocket clients at since=13086...
  PASS: 50/50 clients got seq=13087 | spread=41ms | p95=40ms | duplicates=0

[2/2] Reconnect replay test from since=13087 (waiting ~8s for missed balls)...
  PASS: Replayed 3 missed balls (#13088..#13090, backend at #13090) in exact order with 0 gaps and 0 duplicates
```

**Scaled deployment (2 Spring Boot instances + Redis Pub/Sub + Nginx):**
```text
[1/2] Opening 50 concurrent WebSocket clients at since=56...
  PASS: 50/50 clients got seq=57 | spread=202ms | p95=188ms | duplicates=0

[2/2] Reconnect replay test from since=57 (waiting ~8s for missed balls)...
  PASS: Replayed 5 missed balls (#58..#62, backend at #62) in exact order with 0 gaps and 0 duplicates
```

---

## API & WebSocket Contract

| Method / Channel | Path | Auth | Notes |
|---|---|---|---|
| `GET` | `/api/health` | Public | Exact `{"status":"ok"}` |
| `POST` | `/api/auth/signup` | Public | `{email, password, name}` → `201 {token, user}` (always `FAN`) |
| `POST` | `/api/auth/login` | Public | `{email, password}` → `200 {token, user}` |
| `GET` | `/api/matches` | Public | Matches with live `scorecard` (incl. `lastSeq`, `nextOver`) |
| `GET` | `/api/matches/{id}/balls?since={seq}` | Public | `{balls: [...]}` strictly after `seq` |
| `POST` | `/api/matches/{id}/simulate` | `ADMIN` | Optional delivery override body (`401` guest, `403` fan) |
| `POST` | `/api/matches/{id}/predictions` | Auth | `{innings, over, bucket: "0-5" \| "6-10" \| "11+"}` (`409` locked/dup) |
| `GET` | `/api/matches/{id}/predictions/me` | Auth | Current fan's predictions for active `matchRun` |
| `GET` | `/api/matches/{id}/leaderboard` | Public | Live ranked leaderboard |
| `GET` | `/api/matches/{id}/chat?limit=50` | Public | Recent chat history (oldest → newest) |
| `POST` | `/api/matches/{id}/chat` | Auth | `{text}` (`201`, `429` rate limit, `422` moderation) |
| `POST` | `/api/matches/{id}/ask` | Auth | `{question}` → `{answer}` |
| `GET` | `/api/matches/{id}/summary` | Public | Latest innings 3-highlight summary (or `204`) |
| `WS` | `/ws?matchId={id}&since={seq}` | Public | Emits `ball`, `commentary`, `chat`, `leaderboard_update`, `summary` |

---

## Environment Variables

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/krikbuzz` | PostgreSQL JDBC URL |
| `DB_USER` / `DB_PASSWORD` | `krikbuzz` / `krikbuzz` | Database credentials |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis connection |
| `JWT_SECRET` | local dev fallback (≥32 bytes) | HS256 signing key |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin@krikbuzz.local` / `Admin@12345` | Local demo admin account seeded on startup |
| `SIMULATOR_ENABLED` | `true` | Enables 2.5s auto-simulator for `demo` |
| `GEMINI_API_KEY` | *(optional)* | Enables live Gemini AI; falls back cleanly when unset |
| `GEMINI_MODEL` | `gemini-2.5-flash` | Configurable Gemini model ID |

---

## Running Locally

### 1. Start PostgreSQL & Redis
```powershell
docker compose up -d
```

### 2. Run the Backend (`http://localhost:8080`)
```powershell
.\mvnw.cmd spring-boot:run
```

### 3. Run the Scaled Stack (2 Instances + Redis Pub/Sub + Nginx)
```powershell
docker compose -f docker-compose.scale.yml up --build -d
```
Nginx exposes both instances at `http://localhost:8080` and `ws://localhost:8080/ws`.

### 4. Run the Frontend (`http://localhost:5173`)
In the frontend repository (`krikbuzz-live-cd5`):
```powershell
pnpm install
pnpm dev
```
*(Vite proxies `/api` and `/ws` directly to `http://localhost:8080`.)*

---

## Automated Tests

### Unit & Contract Tests
```powershell
.\mvnw.cmd test
```
- `CoreLogicUnitTest` — bucket scoring, legal-ball overs/run rate, match fact calculation, moderation rules, grounded Q&A, and hallucination blocking.
- `KrikbuzzContractTest` — `/api/health`, auth/roles (`401`/`403`/`409`), simulation & `balls?since=`, prediction locking/duplicates, chat rate limiting (`429`) & moderation (`422`), and Ask refusal/grounding.

### 50-Client WebSocket Fan-Out & Reconnect Replay Test
With the backend running on `http://localhost:8080`:
```powershell
npm install --no-save ws   # only needed on Node < 22
node scripts/ws-load-test.mjs
```

---

## Test Logins & Environment Template

- **Environment template:** see [`.env.example`](./.env.example) for all configuration variables.
- **Architecture & trade-offs:** see [`ARCHITECTURE.md`](./ARCHITECTURE.md) for the data model, flows, and 100k-fan scaling notes.
- **Fan account:** sign up directly via `POST /api/auth/signup` or the **Sign up** tab in the UI (signup always enforces the `FAN` role).
- **Admin account (local default):** seeded automatically on startup from `ADMIN_EMAIL` / `ADMIN_PASSWORD` (`admin@krikbuzz.local` / `Admin@12345` locally — always override with a strong password in deployed environments).

---

## Feature Status

| Feature | Status | Notes |
|---|---|---|
| Auth & roles (`FAN` / `ADMIN`, JWT, BCrypt) | Done | Server-enforced `401`/`403` on `/simulate` |
| Sequenced live feed, scorecard, infinite loop | Done | `SELECT ... FOR UPDATE`, legal-ball overs, `match_run` |
| WebSocket fan-out & reconnect replay | Done | Tested: 50/50 clients at `41 ms` single / `202 ms` scaled |
| Next-over predictions & live leaderboard | Done | Exact next-over lock, `409` dup, idempotent `10/3/0` scoring |
| Fan chat (rate limit + AI moderation) | Done | Atomic Redis Lua 5/10s (`429`) + blocklist/Gemini (`422`) |
| Non-blocking AI commentary & grounded Ask | Done | Async `aiExecutor`, SQL facts, refusal + numeric validator |
| 2-instance scaling with Redis Pub/Sub + Nginx | Done | `docker-compose.scale.yml` verified with 50 WS clients |
| AI innings summary (3 highlights) | Done | Persisted idempotently + live WS `summary` event |
| Voice "Ask the match" | Done | Browser Web Speech API (`en-IN`, confirm before submit) |
| Offline PWA scorecard | Done | Service worker + `localStorage` snapshot |
| Browser wicket alerts | Done | Web Notification API (background tab when enabled) |
| Redis replay cache & DB-persisted crease state | Planned | Documented in `ARCHITECTURE.md` |
| Server-side VAPID web push | Planned | Optional enhancement for closed-tab mobile alerts |

---

## AI Usage Log

| Area | How AI Was Used | Verification |
|---|---|---|
| Architecture & planning | Reviewed system design, Spring Boot 4 / Jackson 3 compatibility, and edge cases (replay buffering, `AFTER_COMMIT`, Lua rate limiting) | Verified locally against Postgres 16, Redis 7, and Maven builds |
| Backend implementation & tests | Assisted with scaffolding WebSocket replay handler, unit/contract tests, and the 50-client WS load script | Ran `.\mvnw.cmd test` (`BUILD SUCCESS`) and `node scripts/ws-load-test.mjs` (single + 2-instance Docker/Nginx) |
| Frontend UI | Rewired an AI-generated React/TS UI to real Spring Boot REST and WebSocket endpoints, replacing all mocked state | Manually verified live feeds, Guest/Fan/Admin flows, chat `429`/`422`, predictions, Ask + voice, and network drop/reconnect |
| Documentation | Drafted and refined `README.md`, `ARCHITECTURE.md`, and `.env.example` | Checked against actual code, endpoints, and benchmark logs |


---
