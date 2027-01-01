# QuizLY Architecture Guide

This document explains **what** QuizLY's architecture looks like and **why** each component and design decision was chosen.

---

## 1. High-Level Architecture

QuizLY uses a **microservices architecture** behind a single **API Gateway**, backed by service discovery, centralized configuration, an event broker, a vector store, and a full observability stack.

```mermaid
flowchart TD
    Client["React 19 Vite SPA (Nginx / Vite)"] --> Gateway["API Gateway (6063)"]

    subgraph Control["Control Plane"]
        Eureka["Eureka Registry (8761)"]
        ConfigServer["Config Server (8888)"]
        ConfigRepo["config-repo/ (Git)"]
        ConfigServer --> ConfigRepo
    end

    Gateway -.-> Eureka
    ConfigServer -.-> Gateway
    ConfigServer -.-> Auth["Auth Service (9090)"]
    ConfigServer -.-> Quiz["Quiz Service (6060)"]
    ConfigServer -.-> Attempt["Attempt Service (6061)"]
    ConfigServer -.-> Comp["Competition Service (6062)"]
    ConfigServer -.-> AI["AI Service (6065)"]

    Gateway --> Auth
    Gateway --> Quiz
    Gateway --> Attempt
    Gateway --> Comp
    Gateway --> AI

    Quiz -- "OpenFeign" --> Attempt
    Attempt -- "OpenFeign" --> Quiz
    AI -- "OpenFeign" --> Quiz
    AI -- "OpenFeign" --> Attempt

    Auth --> DBAuth[("PostgreSQL: auth_core")]
    Auth --> Redis[("Redis (6379)")]
    Quiz --> DBQuiz[("PostgreSQL: quizly")]
    Attempt --> DBQuiz
    Attempt --> Redis
    Comp --> DBQuiz
    AI --> Qdrant[("Qdrant (6333/6334)")]

    Attempt -- "Publish: quiz-attempted" --> Kafka[("Apache Kafka (9092)")]
    Kafka -- "Consume: quizly-auth-group" --> Auth
```

**Why microservices instead of a monolith?**
- **Independent scaling:** AI PDF parsing and live WebSocket tournaments have very different CPU/memory profiles from CRUD quizzes or login requests.
- **Fault isolation:** If `ai-service` is slow or offline, login, quizzes, and leaderboards continue working.
- **Technology fit:** `api-gateway` uses non-blocking WebFlux, `competition-service` maintains stateful STOMP connections, and `ai-service` isolates Spring AI + PDFBox dependencies.

---

## 2. Module Responsibilities

| Module | Role | Database / Store |
| :--- | :--- | :--- |
| **`config-server`** | Serves shared & per-service `.properties` from `config-repo/`. | Local Git repo |
| **`eureka-server`** | Registry of live service instances (`lb://service-name`). | In-memory registry |
| **`api-gateway`** | Single entry point; CORS, header sanitization, JWT validation, route forwarding. | Stateless |
| **`auth-service`** | Registration (OTP), login (JWT), password reset, token blacklisting, RBAC, gamification. | `auth_core`, Redis, Kafka consumer |
| **`QuizService`** | Quizzes, questions, pagination, category/difficulty filters, server-side grading. | `quizly` |
| **`attemptservice`** | Attempt history, top-10 Redis ZSet leaderboard, topic analytics, Kafka event producer. | `quizly`, Redis, Kafka producer |
| **`competition-service`** | Room creation, STOMP/SockJS real-time lobbies, live score updates. | `quizly` |
| **`ai-service`** | Quiz generation (prompt & PDF), explanations, difficulty evaluation, RAG chat, learning paths. | Qdrant (or Mock) |
| **`quizly-frontend`** | React 19 SPA with modular `src/config/`, `src/data/`, `src/services/`, `src/utils/`. | Browser `localStorage` |

---

## 3. Data Flow Patterns

### A. Authenticated Request Flow
1. User logs in via `POST /auth/login`; `auth-service` verifies BCrypt password hash and signs a 1-hour HS256 JWT.
2. React stores the token via `storageUtils.saveAuthSession()` and attaches `Authorization: Bearer <token>` on every Axios call.
3. `JwtGatewayFilter` strips any client-supplied `X-User-Email`, `X-User-Role`, and `X-User-Id` headers, verifies the JWT signature and expiry, and injects trusted downstream headers.

### B. Quiz Attempt & Async Gamification Flow
```mermaid
sequenceDiagram
    participant UI as React SPA
    participant GW as API Gateway
    participant QS as Quiz Service
    participant AS as Attempt Service
    participant RD as Redis (ZSet)
    participant KF as Kafka
    participant AU as Auth Service

    UI->>GW: POST /api/quizzes/submit
    GW->>QS: Forward (verified JWT)
    QS->>QS: Grade answers server-side
    QS->>AS: OpenFeign POST /api/attempts
    AS->>AS: Save QuizAttempt to PostgreSQL
    AS->>RD: Increment quizly:leaderboard (if primed)
    AS-->>KF: Publish quiz-attempted event
    QS-->>UI: Return score, percentage, feedback
    KF->>AU: AttemptEventListener awards XP, Level, Streak & Badges
```

**Why async Kafka here?** Updating XP, levels, UTC streaks, and badges does not need to block the user's quiz result screen. If `auth-service` restarts, Kafka holds the event until it recovers.

### C. Live Multiplayer Competition Flow
- Clients connect to `/ws` using SockJS + STOMP and subscribe to `/topic/room/{roomCode}`.
- Host starts the match via `/app/room/{roomCode}/start`; `competition-service` transitions `LOBBY` → `ACTIVE` and broadcasts `COMPETITION_STARTED`.
- Both REST (`/api/competitions/{code}/*`) and WebSocket handlers broadcast identical STOMP events so states never drift.
- If WebSockets cannot connect (e.g., corporate proxy), `Lobby.jsx` gracefully falls back to REST + 2-second HTTP polling.

---

## 4. Key Frontend Architecture Decisions

| Layer | Directory | Responsibility |
| :--- | :--- | :--- |
| **Runtime Config** | `src/config/env.js` | Single source of truth for `API_BASE_URL`, timeouts, public paths, default limits. |
| **External Static Data** | `src/data/*.json` | Categories, difficulties, tournaments, and sample quiz questions outside UI code. |
| **HTTP Client** | `src/api/axios.js` | Shared Axios instance with JWT request interceptor & safe 401 redirect interceptor. |
| **API Services** | `src/services/*.js` | Feature-specific API modules (`authService`, `quizService`, `attemptService`, `competitionService`, `aiService`). |
| **Utilities** | `src/utils/*.js` | Pure reusable helpers (`errorUtils`, `storageUtils`, `urlUtils`, `formatUtils`). |
| **Pages & Components** | `src/pages/`, `src/component/` | Focused UI rendering and interaction logic without embedded URLs or static datasets. |

---

## 5. Key Design Decisions & Trade-Offs

| Decision | Benefit | Trade-Off |
| :--- | :--- | :--- |
| **Redis Sorted Set (`ZSet`) for leaderboard** | `O(log N)` updates & reads instead of disk `SUM/GROUP BY` queries | Eventual consistency; cleared on attempt deletion to stay accurate |
| **Mock AI beans (`@ConditionalOnProperty`)** | Entire platform runs free & offline on any machine | Mock answers are static until a real `OPENAI_API_KEY` is configured |
| **Two logical DBs (`auth_core`, `quizly`)** | Clean identity isolation | `quizly` is shared by Quiz/Attempt/Competition for simplicity; can be split further in production |
| **Nginx reverse proxy in Docker** | Frontend uses same-origin `/api`, `/auth`, `/ws` — zero CORS errors across machines | Requires `VITE_API_BASE_URL=""` at Docker build time |
| **In-memory STOMP simple broker** | Zero extra infrastructure to run locally | Single-instance state; horizontally scaling `competition-service` requires a Redis/RabbitMQ STOMP relay |
