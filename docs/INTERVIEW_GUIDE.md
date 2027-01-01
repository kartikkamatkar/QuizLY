# QuizLY Placement & System Design Interview Guide

This guide gives you concise, technically accurate talking points, trade-offs, and Q&A based strictly on QuizLY's actual implementation.

---

## 1. 60-Second Project Elevator Pitch

> *"QuizLY is a distributed AI quiz and live multiplayer competition platform built with Java 21, Spring Boot 3.4, Spring Cloud, Apache Kafka, Redis, PostgreSQL, Qdrant, WebSockets, and React 19. An API Gateway validates JWTs and routes traffic via Eureka discovery to five domain microservices. Quiz submissions grade server-side, update a Redis Sorted Set leaderboard in O(log N), and publish Kafka events so gamification (XP, levels, streaks, badges) runs asynchronously. Live tournaments use STOMP/WebSockets with automatic HTTP-polling fallback, and the AI Hub implements RAG with Spring AI, Qdrant, and Apache PDFBox—complete with safe offline mocks."*

---

## 2. Architecture Questions & Strong Answers

### Q1. Why did you use an API Gateway + Eureka instead of letting React call services directly?
- **Answer:** React only needs one origin (`6063` locally or same-origin Nginx in Docker). `JwtGatewayFilter` enforces authentication once, strips spoofed `X-User-*` headers, handles CORS centrally, and routes via `lb://service-name` resolved by Eureka—so service IPs and ports can scale or move without touching client code.
- **Trade-off:** The Gateway is a single entry point, so in production it should run multiple replicas behind a load balancer.

### Q2. How do you prevent JWT reuse after logout if JWTs are stateless?
- **Answer:** On `POST /auth/logout`, `auth-service` stores `BLACKLIST:{token}` in Redis with a 1-hour TTL (matching the token's lifetime). `JwtFilter` checks Redis before accepting a token.
- **Trade-off:** Adds one fast in-memory Redis lookup per protected request to `auth-service`, trading pure zero-lookup statelessness for instant revocation.

### Q3. Why Redis Sorted Sets (`ZSet`) for the leaderboard instead of SQL `SUM/GROUP BY`?
- **Answer:** Computing rankings on PostgreSQL requires scanning and aggregating attempts on every read. Redis Sorted Sets keep scores ordered continuously: `ZINCRBY` / `ZADD` and `ZREVRANGE` run in `O(log N)`.
- **Edge case handled:** We use **Cache-Aside** with `ZADD` (idempotent) on DB fallback, skip incremental updates if the cache isn't primed (preventing partial-cache poisoning where only 1 user appears), and clear the cache on attempt deletion.

### Q4. Why use Kafka between `attempt-service` and `auth-service`?
- **Answer:** Awarding XP, calculating UTC streaks, and unlocking badges are secondary side effects. Publishing `quiz-attempted` to Kafka decouples submission latency from gamification processing. If `auth-service` restarts, Kafka retains the message until it resumes.

### Q5. How does your RAG pipeline work in `ai-service`?
- **Answer:** Uploaded PDFs are parsed with **Apache PDFBox** and excerpts are indexed via `VectorStoreService` into **Qdrant** as embeddings. During chat queries, `VectorStoreService.findSimilar(message, 3)` retrieves the top 3 matching chunks and injects them into the Spring AI prompt before calling the LLM.
- **Zero-cost dev mode:** `@ConditionalOnProperty(name = "ai.mock.chat", havingValue = "true")` registers a mock `ChatModel` returning valid Spring AI `ChatResponse` objects so anyone can run QuizLY offline without paid API keys.

### Q6. How do you keep REST and WebSockets consistent in `competition-service`?
- **Answer:** Both `CompetitionController` (REST) and `LobbyWebSocketController` (STOMP) validate room status transitions (`LOBBY` → `ACTIVE` → `COMPLETED`) inside `@Transactional` methods and broadcast identical STOMP event payloads to `/topic/room/{roomCode}`. A unique `(room_code, user_id)` DB constraint prevents duplicate participants under concurrent joins.
- **Scalability note:** The current in-memory simple broker works on one instance; horizontal scaling requires an external STOMP broker relay (e.g., RabbitMQ or Redis pub/sub).

### Q7. How did you handle N+1 calls and stale closures?
- **Backend:** Both `AnalyticsService` classes cache fetched quiz questions per `quizId` in a local `HashMap` to avoid calling `QuizService` repeatedly for multiple attempts of the same quiz.
- **Frontend:** `QuizTaking.jsx` and `Lobby.jsx` mirror mutable state (`answers`, `questions`, `user`) into React refs (`answersRef`, `questionsRef`, `userRef`) so countdown timers and WebSocket callbacks always submit fresh values.

---

## 3. Design Patterns Summary (Quick Recall)

- **Microservices:** API Gateway, Service Discovery, Externalized Config, Database per Domain, Event-Driven Pub/Sub, Cache-Aside, Circuit Breaker & Fallback.
- **GoF / Spring:** Repository, DTO & Mapper, Chain of Responsibility (Gateway/Security/Axios filters), Observer (STOMP topics), Adapter (`CustomUserDetailsService`), Facade (`AiQuizGeneratorService`, `AnalyticsService`), Feature Toggle Proxy (`FallbackAiConfig`), Builder, Dependency Injection, Controller Advice (`GlobalExceptionHandler`).
- **Frontend:** Route Guard (`ProtectedRoute`), State Machine (`LOBBY`/`ACTIVE`/`COMPLETED`), Ref Mirror Pattern, Service Layer (`src/services/*`).

---

## 4. Security Hardening Talking Points

1. **No privilege escalation:** Public registration always forces `Role.USER`, ignoring email substrings like `"admin"`.
2. **No header spoofing:** `JwtGatewayFilter` strips `X-User-Email`, `X-User-Role`, and `X-User-Id` before injecting verified JWT claims.
3. **No open secrets:** All credentials live in `.env` (git-ignored) and K8s Secrets; `setup.ps1`/`setup.sh` generate random secrets per machine.
4. **Strong OTP hygiene:** `SecureRandom` 6-digit OTPs, prefixed Redis keys, 5-minute TTL, immediate deletion after use, non-enumerating forgot-password response.
5. **XSS protection:** External quiz PDF URLs are validated with `isSafeHttpUrl()` to allow only `http:` and `https:`.
