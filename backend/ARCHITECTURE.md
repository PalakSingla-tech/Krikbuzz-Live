# Architecture — Krikbuzz Live

## System Overview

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

## Core Flows

### 1. Ball Ingestion & `AFTER_COMMIT` Fan-Out
1. `BallSimulatorService` (every 2.5s, guarded by Redis TTL leader lock) or `POST /api/matches/{id}/simulate` (`ADMIN` only) invokes `MatchService`.
2. Inside a single `@Transactional` method, `MatchState` is locked via **`SELECT ... FOR UPDATE`** (`PESSIMISTIC_WRITE`) so concurrent writers can never assign duplicate `seq` values.
3. The ball row is inserted with a globally monotonic `seq`, `match_state` is updated (legal balls only advance `overs` and `runRate`), and `BallCommittedEvent` is published **inside** the transaction.
4. `@TransactionalEventListener(phase = AFTER_COMMIT)` guarantees a ball is broadcast to Redis (`match:{matchId}`) **only after** PostgreSQL commits it.
5. Every Spring Boot instance subscribed to `match:*` pushes the pre-serialized message to its connected WebSocket clients.

### 2. Gap-Free WebSocket Replay
1. On connect (`/ws?matchId=<id>&since=<seq>`), `MatchWebSocketHandler` registers the session in the room with **`replaying = true` before** querying PostgreSQL.
2. All missed deliveries (`seq > since`, ascending) are replayed and `state.lastSeq` advances.
3. While replay runs, any concurrent live broadcast is queued in `state.buffer` instead of racing the replay.
4. Inside a synchronized drain, buffered `type: "ball"` frames are deduplicated against `state.lastSeq`; non-ball events (`commentary`, `chat`, `leaderboard_update`, `summary`) pass straight through in order; `replaying` then flips to `false`.
5. Dead sessions are cleaned up on close, transport error, and 25s `PingMessage` heartbeats.

### 3. Next-Over Predictions & Idempotent Scoring
- `POST /api/matches/{id}/predictions` locks `match_state` (`FOR UPDATE`), verifies `innings` and exact `nextOver`, rejects if **any** delivery (including wides/no-balls) exists in that over, and relies on a DB unique constraint (`match_id, match_run, user_id, innings, over_number`) to return `409` on duplicates.
- On `overCompleted`, `PredictionScoringService` runs in a fresh `REQUIRES_NEW` transaction after commit, awards `10` (exact), `3` (adjacent), or `0`, sets `scored = true` so retries cannot double-award, and broadcasts `leaderboard_update`. Incomplete overs (all-out or target chased mid-over) are voided cleanly.

### 4. Fan Chat Rate Limiting & Moderation
- **Rate limit (first):** atomic **Redis Lua** sliding window (`chat:rate:{userId}` sorted set, **5 msgs / 10s** → `429`), with a synchronized in-memory fallback.
- **Moderation:** instant local regex blocklist, then Gemini `ALLOW`/`BLOCK` verdict (**`422`** on abuse), falling back to the local blocklist if the AI call is unconfigured or times out.
- **Broadcast:** allowed messages persist to `chat_messages` and broadcast to `match:{matchId}` (`type: "chat"`).

### 5. Non-Blocking AI Commentary & Grounded "Ask the Match"
- **Commentary:** runs on a bounded `@Async("aiExecutor")` pool configured with `DiscardPolicy` (never `CallerRunsPolicy`, so slow AI calls can never stall live delivery). Updates only the `commentary` column via a targeted `UPDATE` query, then emits `type: "commentary"`.
- **Ask the Match:** `MatchFactsService` computes ground-truth stats from stored deliveries (excluding wides from batter runs/balls and run-outs from bowler wickets). Core stat questions are answered deterministically; out-of-scope questions are immediately refused; open-ended LLM replies must pass a **numeric token check** against the fact snapshot before returning.
- **Innings Summary:** generated asynchronously once per `(match_id, match_run, innings)` with a unique DB constraint and deterministic 3-bullet fallback.

---

## Data Model (PostgreSQL 16 + Flyway)

| Table | Primary Key | Key Columns / Constraints |
|---|---|---|
| `users` | `id` (`uuid`) | `email` (`unique`), `password_hash`, `name`, `role` (`FAN` / `ADMIN`), `created_at` (`timestamptz`) |
| `matches` | `id` (`varchar(50)`) | `title`, `team_a`, `team_b`, `status`, `total_overs`, `created_at` (`timestamptz`) |
| `match_state` | `match_id` (FK → `matches`) | `match_run`, `innings`, `runs`, `wickets`, `legal_balls`, `last_seq`, `target`, `updated_at` |
| `balls` | `id` (`bigserial`) | `match_id`, `match_run`, `seq`, `innings`, `over_number`, `ball_in_over`, `batsman`, `bowler`, `runs`, `is_legal`, `extra_type`, `is_wicket`, `wicket_type`, `commentary`, `created_at` · **`unique (match_id, seq)`** · index `(match_id, match_run, innings, over_number)` |
| `predictions` | `id` (`bigserial`) | `match_id`, `match_run`, `user_id`, `innings`, `over_number`, `bucket`, `points_awarded`, `scored`, `created_at` · **`unique (match_id, match_run, user_id, innings, over_number)`** |
| `chat_messages` | `id` (`bigserial`) | `match_id`, `user_id`, `user_name` (denormalized for join-free reads), `text`, `created_at` · index `(match_id, created_at desc)` |
| `innings_summaries` | `id` (`bigserial`) | `match_id`, `match_run`, `innings`, `summary`, `created_at` · **`unique (match_id, match_run, innings)`** |

All foreign keys use `ON DELETE CASCADE` and all timestamps consistently use `timestamptz`.

### Redis Keyspace
| Key / Channel | Type | Purpose |
|---|---|---|
| `match:{matchId}` | Pub/Sub channel | Multi-instance fan-out of all realtime events |
| `chat:rate:{userId}` | Sorted Set (`ZSET`) | Atomic Lua sliding window (5 msgs / 10s, 10s TTL) |
| `simulator:lock:demo` | String (`SET NX EX`) | Leader lock with 10s TTL renewed every 2.5s tick |

---

## Key Design Trade-Offs

| Decision | Trade-Off |
|---|---|
| **Monotonic `seq` + `match_run` looping** | Keeps `seq` strictly increasing forever so reconnecting clients never break across demo restarts, at the cost of scoping stats/predictions by `match_run`. |
| **Graceful in-memory fallbacks for Redis** | Enables zero-cost single-instance deploys (e.g., Cloud Run `--max-instances 1`), while `docker-compose.scale.yml` uses real Redis across 2 instances behind Nginx. |
| **Deterministic SQL routes + numeric check for Ask** | Zero hallucinated stats on common questions and safe rejection of bad LLM numbers; less free-form conversational flair than an unconstrained LLM. |
| **Bounded `aiExecutor` with `DiscardPolicy`** | Guarantees the live score feed never blocks on Gemini latency or free-tier quota limits; under extreme queue saturation, a ball keeps its fallback commentary. |
| **Denormalized `user_name` in `chat_messages`** | Eliminates joins on every chat load/broadcast; acceptable since users cannot rename profiles. |
| **In-memory crease state in `DeliveryGenerator`** | Keeps batting rotation accurate (odd runs, end of over, no dismissed batter returning) without extra schema columns; resets on mid-innings server restart. |

---

## Scaling Bottlenecks at 100,000 Concurrent Fans

1. **Single-JVM WebSocket fan-out:** One Tomcat node saturates memory, file descriptors, and per-session send loops. *Next step:* horizontally scale stateless WS gateways behind L4/L7 load balancing with Redis Pub/Sub (or Kafka/NATS) and pre-serialize JSON once per ball.
2. **Reconnect storm ("thundering herd"):** 100k clients simultaneously executing `SELECT ... FROM balls WHERE seq > since` would spike PostgreSQL load. *Next step:* serve recent deliveries from a **Redis replay ring buffer / cache** (clients already use jittered exponential backoff).
3. **Database read/write contention:** `match_state` row locking easily handles 1 ball/2.5s, whereas high chat writes, pre-over prediction bursts, and leaderboard reads scale with audience size. *Next step:* cache leaderboard in Redis, add read replicas, and batch/queue chat writes.
4. **LLM rate limits & cost:** Commentary runs **O(1) per ball** (shared across all fans); moderation and Ask scale **O(users)**. *Next step:* cache common Ask answers per `lastSeq`, tighten per-user rate limits, and keep local pre-filters ahead of LLM calls.
