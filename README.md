# QuizLY — Distributed AI-Powered Quiz & Live Competition Platform

**GitHub Repository:** https://github.com/kartikkamatkar/QuizLY

QuizLY is a full-stack, microservice-based quiz, learning, and live multiplayer competition platform built with **Java 21**, **Spring Boot 3.4.4**, **Spring Cloud 2024.0.1**, **Spring AI 1.0.1**, **Apache Kafka**, **Redis**, **PostgreSQL**, **Qdrant**, **WebSockets (STOMP)**, and a **React 19 + Vite + Tailwind CSS v4** SPA.

It brings together:
- **Secure Authentication & Gamification** — OTP-verified registration, password reset, JWT stateless auth with Redis token blacklisting, XP, levels, streaks, and badges.
- **Quiz & Question Bank Management** — Categorized quizzes (`JAVA`, `SPRING`, `REACT`, `DSA`, `DBMS`, `OS`, `CN`, `APTITUDE`), difficulty tiers (`EASY`, `MEDIUM`, `HARD`), timed attempts, and Admin CRUD panel.
- **Real-Time Leaderboards & Analytics** — Redis Sorted Sets (`ZSet`) backed by PostgreSQL with cache-aside priming, plus Kafka event streaming and weak-topic analysis.
- **Live Multiplayer Competitions** — Room-code lobbies synchronized in real time over STOMP/WebSockets with automatic REST/HTTP-polling fallback.
- **AI Hub (RAG + PDF-to-Quiz)** — Spring AI quiz generation from topics or uploaded PDFs (Apache PDFBox), answer explanations, difficulty evaluation, personalized study recommendations, and a vector-augmented learning assistant.
- **Production-Grade Observability & DevOps** — Docker Compose, Kubernetes manifests, Prometheus + Grafana metrics, Zipkin distributed tracing, Loki/Promtail & ELK log stacks, and GitHub Actions CI/CD.

---

## Table of Contents

1. [System Design](#system-design)
   - [High-Level Architecture](#high-level-architecture)
   - [Quiz Submission & Event-Driven Sequence](#quiz-submission--event-driven-sequence)
   - [Live Competition WebSocket Flow](#live-competition-websocket-flow)
   - [AI RAG & PDF-to-Quiz Pipeline](#ai-rag--pdf-to-quiz-pipeline)
   - [Data Model (ER Diagram)](#data-model-er-diagram)
2. [Technology Stack: What, Why & How](#technology-stack-what-why--how)
3. [Design Patterns Followed in QuizLY](#design-patterns-followed-in-quizly)
4. [Infrastructure Port Matrix](#infrastructure-port-matrix)
5. [API & WebSocket Endpoint Reference](#api--websocket-endpoint-reference)
6. [Project Folder Structure](#project-folder-structure)
7. [Environment Variables & Security](#environment-variables--security)
8. [How to Run Locally](#how-to-run-locally)
9. [How to Run with Docker Compose](#how-to-run-with-docker-compose)
10. [Kubernetes & DevOps](#kubernetes--devops)
11. [CI/CD Pipeline](#cicd-pipeline)
12. [Troubleshooting & Notes](#troubleshooting--notes)

---

## System Design

### High-Level Architecture

```mermaid
flowchart TD
    Client["React 19 Vite SPA (Port 5173)"] --> Gateway["Spring Cloud API Gateway (Port 6063)"]

    subgraph ControlPlane["Service Discovery & Config"]
        Eureka["Eureka Server (Port 8761)"]
        ConfigServer["Config Server (Port 8888)"]
        ConfigRepo["Git Config Repo (config-repo/)"]
        ConfigServer --> ConfigRepo
    end

    Gateway -.-> Eureka
    ConfigServer -.-> Gateway
    ConfigServer -.-> AuthService
    ConfigServer -.-> QuizService
    ConfigServer -.-> AttemptService
    ConfigServer -.-> CompService
    ConfigServer -.-> AIService

    subgraph Services["Core Microservices"]
        AuthService["Auth & Gamification Service (Port 9090)"]
        QuizService["Quiz Service (Port 6060)"]
        AttemptService["Attempt & Leaderboard Service (Port 6061)"]
        CompService["Competition Service (Port 6062)"]
        AIService["AI Service (Port 6065)"]
    end

    Gateway --> AuthService
    Gateway --> QuizService
    Gateway --> AttemptService
    Gateway --> CompService
    Gateway --> AIService

    QuizService -- "OpenFeign + Resilience4j" --> AttemptService
    AttemptService -- "OpenFeign" --> QuizService
    AIService -- "OpenFeign" --> QuizService
    AIService -- "OpenFeign" --> AttemptService

    subgraph DataLayer["Databases, Cache & Messaging"]
        DB_Auth[("PostgreSQL: auth_core")]
        DB_Quiz[("PostgreSQL: quizly")]
        Redis[("Redis (Port 6379)")]
        Kafka[("Apache Kafka (Port 9092)")]
        Qdrant[("Qdrant Vector DB (Port 6333/6334)")]
    end

    AuthService --> DB_Auth
    AuthService --> Redis
    QuizService --> DB_Quiz
    AttemptService --> DB_Quiz
    AttemptService --> Redis
    CompService --> DB_Quiz
    AIService --> Qdrant

    AttemptService -- "Publish: quiz-attempted" --> Kafka
    Kafka -- "Consume: quizly-auth-group" --> AuthService

    subgraph Observability["Observability Stack"]
        Prometheus["Prometheus (Port 9090)"]
        Grafana["Grafana (Port 3000)"]
        Zipkin["Zipkin Tracing (Port 9411)"]
        Loki["Loki + Promtail (Port 3100)"]
        ELK["Elasticsearch + Logstash + Kibana"]
    end

    Services --> Prometheus
    Prometheus --> Grafana
    Services --> Zipkin
    Services --> Loki
    Services --> ELK
```

### Quiz Submission & Event-Driven Sequence

```mermaid
sequenceDiagram
    actor User
    participant UI as React SPA
    participant GW as API Gateway
    participant QS as Quiz Service
    participant AS as Attempt Service
    participant PG as PostgreSQL
    participant RD as Redis (ZSet)
    participant KF as Apache Kafka
    participant AU as Auth Service

    User->>UI: Click Submit Quiz
    UI->>GW: POST /api/quizzes/submit (Bearer JWT)
    GW->>GW: Strip spoofed X-User-* headers, validate JWT, inject identity headers
    GW->>QS: Forward request
    QS->>PG: Fetch quiz questions & grade answers server-side
    QS->>AS: OpenFeign POST /api/attempts
    AS->>PG: Save QuizAttempt row
    AS->>RD: Update quizly:leaderboard (ZINCRBY if primed)
    AS-->>KF: Publish event to topic quiz-attempted
    AS-->>QS: AttemptResponse
    QS-->>GW: SubmitQuizResponse (score, %, feedback)
    GW-->>UI: HTTP 200 OK
    UI-->>User: Render Result & Accuracy Ring

    KF->>AU: AttemptEventListener consumes quiz-attempted
    AU->>PG: Award XP, update Level, UTC Streak & Badges
```

### Live Competition WebSocket Flow

```mermaid
sequenceDiagram
    actor Host
    actor Player
    participant GW as API Gateway
    participant CS as Competition Service
    participant DB as PostgreSQL

    Host->>GW: POST /api/competitions
    GW->>CS: Create room (SecureRandom 6-char code)
    CS->>DB: Persist Competition (LOBBY) & Host Participant
    Host->>CS: STOMP CONNECT /ws & SEND /app/room/{code}/join
    Player->>CS: STOMP CONNECT /ws & SEND /app/room/{code}/join
    CS-->>Host: Broadcast USER_JOINED to /topic/room/{code}
    CS-->>Player: Broadcast USER_JOINED to /topic/room/{code}

    Host->>CS: SEND /app/room/{code}/start
    CS->>DB: Transition LOBBY -> ACTIVE
    CS-->>Host: Broadcast COMPETITION_STARTED
    CS-->>Player: Broadcast COMPETITION_STARTED

    Player->>CS: SEND /app/room/{code}/score (or REST /submit)
    CS->>DB: Save score, mark submitted (COMPLETED when all submitted)
    CS-->>Host: Broadcast LEADERBOARD_UPDATE
    CS-->>Player: Broadcast LEADERBOARD_UPDATE
```

### AI RAG & PDF-to-Quiz Pipeline

```mermaid
flowchart LR
    PDF["Study PDF Upload"] --> PDFBox["Apache PDFBox Text Extraction"]
    PDFBox --> Chunker["Excerpt Extraction"]
    Chunker --> VS["VectorStoreService"]
    VS --> Qdrant[("Qdrant Vector DB (or Mock fallback)")]

    Query["Student Chat Query"] --> VS
    Qdrant -->|"Similarity Search (topK=3)"| Prompt["Prompt Augmentation"]
    Prompt --> LLM["Spring AI ChatModel (OpenAI-compatible / Mock)"]
    LLM --> Answer["Structured Answer / Quiz JSON / Study Plan"]
```

### Data Model (ER Diagram)

```mermaid
erDiagram
    USERS {
        bigint id PK
        string name
        string email UK
        string password
        string role "USER | ADMIN"
    }
    USER_GAMIFICATION {
        bigint id PK
        bigint user_id UK
        bigint current_xp
        int current_level
        int current_streak
        date last_attempt_date
    }
    BADGES {
        bigint id PK
        string name UK
        string description
        string image_url
    }
    USER_BADGES {
        bigint id PK
        bigint user_id
        bigint badge_id FK
        datetime unlocked_at
    }
    REFRESH_TOKEN {
        bigint id PK
        string token
        date expirydate
        string name
    }

    QUIZZES {
        bigint id PK
        string title
        string description
        string category
        string difficulty
        int time_limit
        string pdf_url
    }
    QUESTIONS {
        bigint id PK
        bigint quiz_id FK
        string question
        string category
        string difficulty
        string option_a
        string option_b
        string option_c
        string option_d
        string correct_answer
        string topic
    }
    QUIZ_ATTEMPTS {
        bigint id PK
        bigint user_id
        bigint quiz_id
        int score
        int total_questions
        datetime submitted_at
    }
    COMPETITIONS {
        bigint id PK
        string room_code UK
        string title
        string category
        int question_count
        int time_limit
        bigint host_user_id
        string status "LOBBY | ACTIVE | COMPLETED"
    }
    COMPETITION_PARTICIPANTS {
        bigint id PK
        string room_code
        bigint user_id
        string user_name
        int score
        boolean submitted
    }

    BADGES ||--o{ USER_BADGES : "awarded via"
    QUIZZES ||--o{ QUESTIONS : "contains"
```

*(Note: `USERS`, `USER_GAMIFICATION`, `BADGES`, `USER_BADGES`, and `REFRESH_TOKEN` live in the `auth_core` database. `QUIZZES`, `QUESTIONS`, `QUIZ_ATTEMPTS`, `COMPETITIONS`, and `COMPETITION_PARTICIPANTS` live in the `quizly` database.)*

---

## Technology Stack: What, Why & How

| Component / Tool | **What** it is | **Why** it is used in QuizLY | **How** it is implemented |
| :--- | :--- | :--- | :--- |
| **Java 21 & Spring Boot 3.4.4** | Modern LTS JVM & backend framework | Strong typing, mature microservices ecosystem, fast startup, records/pattern matching | Powers all 8 backend modules with Maven and `eclipse-temurin:21-jre-alpine` containers |
| **Spring Cloud Gateway** | Reactive API Gateway (WebFlux) | Single entry point, centralized CORS, JWT verification, and load-balanced routing | `JwtGatewayFilter` (`GlobalFilter`) strips spoofed `X-User-*` headers, verifies JWTs, and injects verified identity headers before routing via `lb://` |
| **Netflix Eureka Server** | Service Registry & Discovery | Eliminates hardcoded service IPs/ports and enables dynamic horizontal scaling | `@EnableEurekaServer` on port `8761`; all services register with `@EnableDiscoveryClient` and 10s heartbeats |
| **Spring Cloud Config Server** | Centralized Git-backed config | Keeps shared properties (Kafka, Zipkin, Resilience4j, Eureka) in one place | `@EnableConfigServer` reads `config-repo/`; services import via `spring.config.import=optional:configserver:...` |
| **Spring Security + JJWT + BCrypt** | Authentication & Authorization | Protects user accounts, hashes passwords securely, enforces stateless JWT & RBAC | `SecurityConfig` sets `SessionCreationPolicy.STATELESS`, `JwtFilter` checks Redis blacklist & validates signatures, `OtpService` uses `SecureRandom` |
| **PostgreSQL 15** | Relational ACID Database | Reliable structured storage with strong indexing & uniqueness constraints | Two logical databases (`auth_core` & `quizly`) initialized via `devops/postgres/init.sql` |
| **Redis 7** | In-memory Key-Value & Data Structures store | Sub-millisecond reads for leaderboards, OTP TTLs, pending registrations, and JWT blacklists | `AttemptService` uses Sorted Sets (`quizly:leaderboard`) with `StringRedisSerializer`; `AuthService` stores prefixed keys (`OTP:`, `USER:`, `BLACKLIST:`) with TTLs |
| **Apache Kafka** | Distributed Event Streaming Broker | Decouples slow side effects (gamification XP/streaks/badges) from quiz submission latency | `AttemptService` publishes to `quiz-attempted`; `AttemptEventListener` in `auth-service` consumes asynchronously under `quizly-auth-group` |
| **OpenFeign & Resilience4j** | Declarative REST client + Fault Tolerance | Clean inter-service calls with circuit-breaker settings and fallback classes | `AttemptClient`, `QuizServiceClient`, `AttemptServiceClient` interfaces with configured sliding window, retry, rate limiter, and bulkhead defaults in `config-repo/application.properties` |
| **WebSockets (STOMP + SockJS)** | Full-duplex real-time transport | Eliminates wasteful HTTP polling in multiplayer quiz rooms | `WebSocketConfig` configures `/ws` SockJS endpoint, `/app` inbound prefix, `/topic` broker; `LobbyWebSocketController` broadcasts `USER_JOINED`, `COMPETITION_STARTED`, `LEADERBOARD_UPDATE` |
| **Spring AI 1.0.1 & Qdrant** | AI framework + Vector Database | Enables LLM quiz generation, explanations, coaching, and RAG over uploaded PDFs | `FallbackAiConfig` provides real `ChatResponse`/`Generation` mock beans when `AI_MOCK_CHAT=true`; switches to OpenAI-compatible API + Qdrant when configured |
| **Apache PDFBox 3.0.1** | PDF text extraction library | Converts study manuals into plain text for RAG indexing and quiz synthesis | Used in `AiQuizGeneratorService.generateQuizFromPdf` inside a try-with-resources `PDDocument` loader |
| **React 19 + Vite 8 + Tailwind CSS v4** | Modern SPA frontend toolchain | Fast HMR builds, utility-first responsive design, smooth animations via Framer Motion | `quizly-frontend/` with React Router v7, Axios interceptors, Framer Motion, and Lucide/Feather icons (`react-icons`) |
| **Micrometer + Zipkin + Prometheus + Grafana** | Observability Triad (Tracing & Metrics) | Trace requests across services and monitor JVM/HTTP health visually | Micrometer Brave bridges traces to Zipkin (`9411`); Prometheus scrapes `/actuator/prometheus` every 5s; Grafana auto-provisions datasources |
| **Loki + Promtail / ELK Stack** | Centralized Log Aggregation | Search container logs from all services in one UI instead of tailing each container | Configs included under `devops/loki/`, `devops/promtail/`, and `devops/logstash/` |
| **Docker Compose & Kubernetes** | Containerization & Orchestration | Reproducible local stacks and declarative cluster deployments with health probes | Multi-stage Dockerfiles (`exec java`, non-root user, `-XX:MaxRAMPercentage=75.0`), `docker-compose.yml`, and `devops/k8s/*.yaml` |
| **GitHub Actions** | CI/CD Automation | Build-checks all 8 microservices & frontend on every push/PR and publishes Docker images | `.github/workflows/deploy.yml` matrix builds every backend service plus `build-frontend` job |

---

## Design Patterns Followed in QuizLY

Below are the concrete architectural and Gang-of-Four (GoF) / enterprise design patterns actually implemented in this repository:

| Category | Pattern | Where It Is Implemented | Why It Is Used |
| :--- | :--- | :--- | :--- |
| **Microservices** | **API Gateway** | `api-gateway/` (`JwtGatewayFilter`, `config-repo/api-gateway.properties`) | Single entry point for routing, CORS, header sanitization, and JWT auth |
| **Microservices** | **Service Discovery / Registry** | `eureka-server/` + `@EnableDiscoveryClient` on all services | Dynamic `lb://` routing without hardcoded IPs or ports |
| **Microservices** | **Externalized Configuration** | `config-server/` + `config-repo/` | Environment-specific config updates without rebuilding JARs |
| **Microservices** | **Database per Domain** | `auth_core` (identity/gamification) vs `quizly` (domain data) | Isolates authentication data from core quiz workloads |
| **Microservices** | **Event-Driven Pub/Sub** | `AttemptService` (Kafka producer) → `AttemptEventListener` (consumer) | Decouples quiz submission from XP, streak, and badge calculation |
| **Resilience** | **Circuit Breaker & Fallback** | `AttemptClient`/`AttemptClientFallback`, `QuizServiceClient`/`QuizServiceClientFallback`, `config-repo/application.properties` | Prevents cascading failures across services |
| **Resilience** | **Graceful Degradation (Frontend)** | `quizly-frontend/src/pages/Lobby.jsx` | Falls back from SockJS/STOMP WebSockets to REST + HTTP polling seamlessly |
| **Data / Caching** | **Cache-Aside (Lazy Loading)** | `AttemptService.getLeaderboard()` + `LeaderboardCacheService` | Reads top-10 from Redis ZSet first; falls back to PostgreSQL and primes cache idempotently via `ZADD` |
| **Data / Caching** | **Repository Pattern** | `*Repository` / `RegisterRepo` extending `JpaRepository` | Abstracts database persistence behind clean Java interfaces |
| **Data / Caching** | **DTO & Mapper Pattern** | `QuizRequest`/`QuizResponse`, `QuizMapper`, `AttemptRequest`/`AttemptResponse`, `QuestionDto` | Prevents exposing JPA entities (and sensitive fields like `password` or `correctAnswer`) over APIs |
| **Behavioral** | **Chain of Responsibility (Filter Chain)** | `JwtGatewayFilter` (`GlobalFilter`), `JwtFilter` (`OncePerRequestFilter`), Axios request/response interceptors | Processes auth, logging, and error handling sequentially |
| **Behavioral** | **Observer / Pub-Sub (STOMP)** | `WebSocketConfig`, `LobbyWebSocketController`, `Lobby.jsx` | Broadcasts live room events to all subscribed players |
| **Structural** | **Adapter** | `CustomUserDetailsService` | Adapts QuizLY's `User` entity to Spring Security's `UserDetails` contract |
| **Structural** | **Facade / Orchestration** | `AiQuizGeneratorService.generateQuizFromPdf`, `AnalyticsService.getWeakTopicsAndRecommendations` | Hides multi-step PDF parsing, vector indexing, Feign calls, and LLM prompting behind one method |
| **Structural** | **Dynamic Proxy & Conditional Bean (Feature Toggle)** | `FallbackAiConfig` (`@ConditionalOnProperty`, `@Primary`, `Proxy.newProxyInstance`) | Toggles between offline mock AI/VectorStore and live cloud LLM/Qdrant via env vars |
| **Creational** | **Builder** | `Jwts.builder()`, `SearchRequest.builder()` | Constructs immutable complex objects (JWT tokens, Qdrant queries) cleanly |
| **Creational** | **Singleton & Dependency Injection** | Spring `@Service`, `@Component`, `@Configuration` beans with constructor injection | Promotes testability, loose coupling, and lifecycle management |
| **Cross-Cutting** | **Controller Advice (Global Exception Handler)** | `QuizService/.../GlobalExceptionHandler.java`, `attemptservice/.../GlobalExceptionHandler.java`, `auth-service/.../GlobalExceptionHandler.java` | Maps exceptions to consistent HTTP status codes (`400`, `404`, `500`) without leaking stack traces |
| **Frontend** | **Route Guard (Wrapper)** | `quizly-frontend/src/component/ProtectedRoute.jsx` | Protects authenticated routes from unauthenticated navigation |
| **Frontend** | **State Machine / Wizard** | `Lobby.jsx` (`LOBBY` → `ACTIVE` → `COMPLETED`), `Register.jsx`, `Login.jsx` | Keeps multi-step UI transitions predictable and explicit |
| **Frontend** | **Ref Mirror Pattern** | `Lobby.jsx`, `QuizTaking.jsx` | Prevents stale closures inside timers and WebSocket callbacks |

---

## Infrastructure Port Matrix

| Component | Internal Port | Host Port (Local) | Host Port (Docker Compose) | Description |
| :--- | :---: | :---: | :---: | :--- |
| **React Frontend (Vite)** | `5173` | `5173` | — | SPA client |
| **Config Server** | `8888` | `8888` | `8888` | Centralized Git-backed config |
| **Eureka Server** | `8761` | `8761` | `8761` | Service registry dashboard |
| **API Gateway** | `6063` | `6063` | `6063` | Single entry point & JWT filter |
| **Auth Service** | `9090` | `9090` | `9091`\* | Accounts, OTP, JWT, gamification |
| **Quiz Service** | `6060` | `6060` | `6060` | Quizzes, questions, grading |
| **Attempt Service** | `6061` | `6061` | `6061` | Attempts, Redis leaderboard, Kafka producer |
| **Competition Service** | `6062` | `6062` | `6062` | Multiplayer rooms & STOMP WebSockets |
| **AI Service** | `6065` | `6065` | `6065` | Spring AI, PDF-to-quiz, RAG chatbot |
| **PostgreSQL** | `5432` | `5432` | `5432` | Databases `auth_core` and `quizly` |
| **Redis** | `6379` | `6379` | `6379` | Cache, OTPs, JWT blacklist, ZSet leaderboard |
| **Apache Kafka** | `9092` | `9092` | `9092` | Event broker (`quiz-attempted`) |
| **Zookeeper** | `2181` | `2181` | `2181` | Kafka coordinator |
| **Qdrant Vector DB** | `6333` / `6334` | `6333` / `6334` | `6333` / `6334` | HTTP & gRPC vector search |
| **Zipkin** | `9411` | `9411` | `9411` | Distributed tracing UI |
| **Prometheus** | `9090` | `9090` | `9090` | Metrics scraping |
| **Grafana** | `3000` | `3000` | `3000` | Dashboards (default user/pass: `admin`/`admin`) |
| **Loki** | `3100` | `3100` | `3100` | Log storage |
| **Elasticsearch / Kibana** | `9200` / `5601` | `9200` / `5601` | `9200` / `5601` | Optional ELK stack |

*\*In `docker-compose.yml`, `auth-service` maps host port `9091` → container port `9090` to avoid colliding with Prometheus on host port `9090`.*

---

## API & WebSocket Endpoint Reference

All client requests flow through the API Gateway at `http://localhost:6063`.

### Auth & Gamification (`auth-service`)
- `POST /auth/register` — Register user & send 6-digit OTP email (Public)
- `POST /auth/verifyotp` — Verify OTP, persist user, return JWT (Public)
- `POST /auth/login` — Authenticate & return JWT (Public)
- `POST /auth/forgetpass` — Request password reset OTP (Public, non-enumerating)
- `POST /auth/resetpass` — Reset password with OTP (Public)
- `POST /auth/logout` — Blacklist active Bearer JWT in Redis (Authenticated)
- `GET /auth/me` — Fetch current user profile (no password) (Authenticated)
- `GET /auth/validate` — Validate active JWT (Authenticated)
- `GET /auth/gamification/user/{userId}` — XP, level, streak & badges (Authenticated)
- `GET /api/user/profile` — User role endpoint (`USER`/`ADMIN`)
- `GET /api/admin/stats` & `GET /auth/stats` — Admin role endpoints (`ADMIN`)

### Quizzes & Questions (`QuizService`)
- `POST /api/quizzes`, `GET /api/quizzes`, `GET /api/quizzes/{id}`, `DELETE /api/quizzes/{id}`
- `POST /api/quizzes/{quizId}/questions/{questionId}`, `GET /api/quizzes/{quizId}/questions`
- `GET /api/quizzes/{id}/start`, `POST /api/quizzes/submit`
- `POST /api/questions`, `GET /api/questions?page=0&size=10`, `GET /api/questions/{id}`, `PUT /api/questions/{id}`, `DELETE /api/questions/{id}`
- `GET /api/questions/category/{category}`, `GET /api/questions/difficulty/{difficulty}`, `GET /api/questions/quiz/{quizId}`

### Attempts, Leaderboard & Analytics (`attemptservice`)
- `POST /api/attempts`, `GET /api/attempts`, `GET /api/attempts/{id}`, `DELETE /api/attempts/{id}`
- `GET /api/attempts/dashboard/user/{userId}` — User attempt history
- `GET /api/attempts/leaderboard` — Top-10 Redis ZSet leaderboard
- `GET /api/attempts/analytics/{userId}` — Weak topics & rule-based study tips

### Competitions (`competition-service`)
- REST: `POST /api/competitions`, `GET /api/competitions/{roomCode}`, `POST /api/competitions/{roomCode}/join`, `POST /api/competitions/{roomCode}/start?userId={id}`, `POST /api/competitions/{roomCode}/submit`
- STOMP/SockJS: endpoint `/ws` | subscribe `/topic/room/{roomCode}` | send `/app/room/{roomCode}/join`, `/app/room/{roomCode}/start`, `/app/room/{roomCode}/score`

### AI Hub (`ai-service`)
- `POST /api/ai/quiz/generate` — Generate structured MCQ quiz via LLM
- `POST /api/ai/quiz/generate-from-pdf` — Multipart PDF upload → PDFBox → RAG index → MCQ quiz
- `POST /api/ai/quiz/evaluate-difficulty` — Classify question as `EASY` / `MEDIUM` / `HARD`
- `POST /api/ai/explain` — Explain why an answer is correct
- `POST /api/ai/chat` — RAG-augmented learning assistant chat
- `POST /api/ai/learning-path` — Generate a 4-week study roadmap
- `GET /api/ai/analytics/recommendations/{userId}` — LLM study advice based on weak topics

---

## Project Folder Structure

```text
QuizLY/
├── .github/workflows/deploy.yml   # GitHub Actions CI/CD (8 services + frontend)
├── .env.example                   # Environment variable template (no real secrets)
├── docker-compose.yml             # Full local stack + observability
├── config-repo/                   # Externalized Spring Cloud Config properties
├── config-server/                 # Spring Cloud Config Server (Port 8888)
├── eureka-server/                 # Netflix Eureka Registry (Port 8761)
├── api-gateway/                   # Spring Cloud Gateway + JWT filter (Port 6063)
├── auth-service/                  # Auth, OTP, Redis blacklist, Kafka consumer, Gamification
├── QuizService/                   # Quizzes, questions, grading, OpenFeign client
├── attemptservice/                # Attempts, Redis ZSet leaderboard, Kafka producer
├── competition-service/           # Live multiplayer lobbies & STOMP WebSockets
├── ai-service/                    # Spring AI, Qdrant RAG, PDFBox quiz generator
├── quizly-frontend/               # React 19 + Vite 8 + Tailwind CSS v4 SPA
├── devops/                        # K8s manifests, Prometheus, Grafana, Loki, ELK, init.sql
├── INTERVIEW_PREP.md              # Architecture interview preparation notes
└── README.md
```

---

## Environment Variables & Security

No secrets are hardcoded in the repository. Copy [`.env.example`](./.env.example) to `.env` (which is git-ignored) and configure:

| Variable | Description |
| :--- | :--- |
| `DB_USERNAME` / `DB_PASSWORD` | PostgreSQL credentials |
| `JWT_SECRET` | Strong random signing secret (minimum 32 characters) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed origins (defaults to `http://localhost:5173,http://localhost:3000`) |
| `MAIL_HOST` / `MAIL_PORT` / `MAIL_USERNAME` / `MAIL_PASSWORD` | SMTP server credentials for OTP emails |
| `AI_MOCK_CHAT` / `AI_MOCK_VECTORSTORE` | `true` (default offline mock) or `false` (live LLM / Qdrant) |
| `OPENAI_API_KEY` / `OPENAI_BASE_URL` / `OPENAI_MODEL` | OpenAI-compatible LLM provider credentials |
| `QDRANT_HOST` / `QDRANT_PORT` / `QDRANT_API_KEY` | Qdrant vector DB connection settings |
| `VITE_API_BASE_URL` | Frontend Gateway base URL (defaults to `http://localhost:6063`) |

> **Security Highlights:**
> - Public registration always assigns `Role.USER` (never self-escalates to `ADMIN`).
> - `JwtGatewayFilter` strips client-supplied `X-User-Email`, `X-User-Role`, and `X-User-Id` headers on every request before injecting verified JWT claims.
> - OTP generation uses `java.security.SecureRandom`; OTPs are invalidated immediately after use and stored with prefixed Redis keys and TTLs.
> - Forgot-password returns a generic response to prevent account enumeration.
> - Rotate any API keys or SMTP app passwords immediately if they were ever committed to an earlier branch or fork.

---

## How to Run Locally

### Prerequisites
- **Java 21 JDK**
- **Node.js 20+** and **npm**
- **Docker & Docker Compose** (for PostgreSQL, Redis, Kafka, Qdrant)

### 1. Start Backing Infrastructure
```bash
docker compose up -d postgres redis zookeeper kafka qdrant zipkin
```

### 2. Initialize `config-repo` (first time only)
```bash
cd config-repo
git init
git add .
git commit -m "Initialize QuizLY config properties"
cd ..
```

### 3. Build & Start Backend Services (in order)
Use each module's Maven wrapper (`./mvnw` on Linux/macOS or `.\mvnw.cmd` on Windows; `competition-service` can use `../api-gateway/mvnw`):

1. `config-server` (`8888`)
2. `eureka-server` (`8761`)
3. `api-gateway` (`6063`)
4. `auth-service` (`9090`)
5. `QuizService` (`6060`)
6. `attemptservice` (`6061`)
7. `competition-service` (`6062`)
8. `ai-service` (`6065`)

Example:
```bash
cd eureka-server
./mvnw spring-boot:run
```

### 4. Start the React Frontend
```bash
cd quizly-frontend
npm install
npm run dev
```
Open http://localhost:5173 in your browser.

---

## How to Run with Docker Compose

1. Copy `.env.example` to `.env` and fill in your values.
2. Start the entire platform:
   ```bash
   docker compose up --build -d
   ```
3. Verify Eureka registry at http://localhost:8761, Zipkin at http://localhost:9411, and Grafana at http://localhost:3000.

---

## Kubernetes & DevOps

All Kubernetes manifests (`configmap.yaml`, `secrets.yaml`, `postgres-k8s.yaml`, `redis-k8s.yaml`, `kafka-k8s.yaml`, `qdrant-k8s.yaml`, `infra-services.yaml`, `app-services.yaml`, `ingress.yaml`) and observability configurations are documented in [`devops/README.md`](./devops/README.md).

Before applying `devops/k8s/secrets.yaml`, replace all placeholder Base64 values with your real secrets.

---

## CI/CD Pipeline

[`.github/workflows/deploy.yml`](./.github/workflows/deploy.yml) runs on every push and pull request to `main`:
1. **`build-and-test`** — Matrix build & test across all 8 Spring Boot services on JDK 21.
2. **`build-frontend`** — Installs dependencies via `npm ci` and verifies production Vite build.
3. **`publish-docker-images`** — On pushes to `main`, builds and pushes all 8 Docker images to Docker Hub.

---

## Troubleshooting & Notes

- **Mock AI Mode:** By default, `AI_MOCK_CHAT=true` and `AI_MOCK_VECTORSTORE=true` so every service starts cleanly without paid API keys or Qdrant running. Set them to `false` and supply `OPENAI_API_KEY` + Qdrant to enable live RAG & LLM generation.
- **Port 9090 in Docker:** `auth-service` uses container port `9090` internally and is mapped to host port `9091` so it does not conflict with Prometheus on host port `9090`.
- **Admin Account Creation:** Because public registration strictly creates `Role.USER`, promote an initial admin account directly in PostgreSQL (`UPDATE users SET role = 'ADMIN' WHERE email = 'you@example.com';`).
- **Windows PowerShell npm:** If `npm` is blocked by execution policy in PowerShell, run `npm.cmd` instead.
