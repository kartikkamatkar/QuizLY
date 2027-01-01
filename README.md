# QuizLY — Distributed AI-Powered Quiz & Live Competition Platform

**GitHub Repository:** https://github.com/kartikkamatkar/QuizLY

QuizLY is a full-stack, microservice-based quiz, learning, and live multiplayer competition platform built with **Java 21**, **Spring Boot 3.4.4**, **Spring Cloud 2024.0.1**, **Spring AI 1.0.1**, **Apache Kafka**, **Redis**, **PostgreSQL**, **Qdrant**, **WebSockets (STOMP)**, and a **React 19 + Vite 8 + Tailwind CSS v4** SPA.

> **New here?** Run `.\scripts\setup.ps1` (Windows) or `./scripts/setup.sh` (Linux/macOS), then `docker compose up --build -d` to launch the entire platform with auto-generated local secrets—no hardcoded credentials anywhere.

---

## Documentation Suite

| Document | Purpose |
| :--- | :--- |
| [`docs/ARCHITECTURE.md`](./docs/ARCHITECTURE.md) | System diagrams, data flow, module roles, and trade-offs |
| [`docs/SETUP.md`](./docs/SETUP.md) | Step-by-step setup for any machine (Docker & local dev) + troubleshooting |
| [`docs/FEATURES.md`](./docs/FEATURES.md) | Feature breakdown and internal working |
| [`docs/API.md`](./docs/API.md) | Complete REST & WebSocket/STOMP endpoint reference with examples |
| [`docs/CONTRIBUTING.md`](./docs/CONTRIBUTING.md) | Coding standards, formatting, and Git workflow |
| [`docs/INTERVIEW_GUIDE.md`](./docs/INTERVIEW_GUIDE.md) | Placement & system design Q&A, design patterns, and security talking points |
| [`devops/README.md`](./devops/README.md) | Kubernetes manifests and observability configurations |

---

## Key Features

- **Secure Auth & Gamification:** OTP-verified registration, password reset, stateless JWT auth with Redis blacklisting, XP, levels, UTC streaks, and unlockable badges.
- **Quiz Catalog & Timed Attempts:** Category/difficulty filtering driven by external JSON metadata (`quizly-frontend/src/data/`), server-side grading, and Admin CRUD panel.
- **Real-Time Leaderboards & Analytics:** Redis Sorted Sets (`ZSet`) with cache-aside priming, async Kafka `quiz-attempted` events, and weak-topic analytics.
- **Live Multiplayer Arena:** Room-code lobbies over STOMP/WebSockets with automatic REST + HTTP-polling fallback.
- **AI Hub (RAG + PDF-to-Quiz):** Spring AI quiz synthesis from prompts or PDFs (Apache PDFBox), explanations, difficulty evaluation, and 4-week study paths (with zero-cost offline mock mode).
- **One-Command Any-Machine Deployment:** Dockerized Nginx frontend + all 8 microservices + infrastructure + observability stack driven strictly by `.env`.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 3.4.4, Spring Cloud 2024.0.1 (Gateway, Eureka, Config, OpenFeign), Spring Security, JJWT, Spring AI 1.0.1, Apache PDFBox 3.0.1 |
| **Data & Messaging** | PostgreSQL 15 (`auth_core`, `quizly`), Redis 7 (`ZSet`, TTL keys), Apache Kafka + Zookeeper, Qdrant Vector DB |
| **Real-Time** | WebSockets (STOMP + SockJS) |
| **Frontend** | React 19, Vite 8, Tailwind CSS v4, React Router v7, Axios, Framer Motion, React Icons, ESLint 10, Prettier |
| **DevOps & Observability** | Docker Compose, Nginx, Kubernetes manifests, GitHub Actions CI/CD, Prometheus, Grafana, Zipkin, Loki/Promtail, ELK |

---

## Folder Structure

```text
QuizLY/
├── .github/workflows/deploy.yml   # GitHub Actions CI/CD (8 services + frontend)
├── .env.example                   # Environment template (real .env is git-ignored)
├── docker-compose.yml             # Full-stack compose (infra + 8 services + frontend)
├── scripts/
│   ├── setup.ps1                  # Windows bootstrap (generates .env + random secrets)
│   └── setup.sh                   # Linux/macOS bootstrap
├── docs/                          # Complete architecture, setup, API & interview docs
├── config-repo/                   # Externalized Spring Cloud Config properties
├── config-server/                 # Config Server (8888)
├── eureka-server/                 # Eureka Service Registry (8761)
├── api-gateway/                   # Spring Cloud Gateway + JwtGatewayFilter (6063)
├── auth-service/                  # Auth, OTP, JWT blacklist, Kafka consumer, gamification (9090)
├── QuizService/                   # Quizzes, questions, server-side grading (6060)
├── attemptservice/                # Attempts, Redis ZSet leaderboard, Kafka producer (6061)
├── competition-service/           # Live multiplayer lobbies & STOMP WebSockets (6062)
├── ai-service/                    # Spring AI, PDFBox, Qdrant RAG, mock fallback (6065)
├── quizly-frontend/
│   ├── Dockerfile                 # Multi-stage Node 22 -> Nginx 1.27 build
│   ├── nginx.conf                 # SPA fallback + /api, /auth, /ws reverse proxy
│   ├── .env.example               # Frontend env template
│   ├── .prettierrc                # Prettier formatting config
│   └── src/
│       ├── api/axios.js           # Shared Axios client + interceptors
│       ├── config/env.js          # Centralized runtime env config
│       ├── data/                  # External JSON (categories, difficulties, tournaments, samples)
│       ├── services/              # Feature API modules (auth, quiz, attempt, competition, ai)
│       ├── utils/                 # Pure helpers (error, storage, url, format)
│       ├── component/             # Navbar, ProtectedRoute, AdminPanel
│       ├── pages/                 # Route views
│       └── routes/AppRoutes.jsx   # React Router routes
└── devops/                        # K8s manifests, Prometheus, Grafana, Loki, ELK, init.sql
```

---

## Quick Start

### 1. Bootstrap Environment (Any Machine)
```powershell
# Windows PowerShell
.\scripts\setup.ps1
```
```bash
# Linux / macOS
chmod +x scripts/setup.sh && ./scripts/setup.sh
```

### 2. Launch Full Stack with Docker
```bash
docker compose up --build -d
```
Open **http://localhost:3001** (Nginx serves the React SPA and proxies `/api`, `/auth`, and `/ws` directly to `api-gateway`).

### 3. Local Development Commands
```bash
# Frontend (inside quizly-frontend/)
npm ci
npm run dev      # Dev server on http://localhost:5173
npm run lint     # ESLint check
npm run build    # Production Vite build

# Backend tests (per service)
./mvnw test      # Windows: .\mvnw.cmd test
```

See [`docs/SETUP.md`](./docs/SETUP.md) for detailed local setup, admin promotion, and troubleshooting.

---

## Environment Variables

All credentials live strictly in `.env` (git-ignored) and are never committed:

- **Required (auto-generated by setup script):** `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `GRAFANA_ADMIN_PASSWORD`
- **Optional Email OTP:** `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`
- **Optional Live AI:** `AI_MOCK_CHAT`, `AI_MOCK_VECTORSTORE`, `OPENAI_API_KEY`, `OPENAI_BASE_URL`, `OPENAI_MODEL`, `QDRANT_HOST`, `QDRANT_PORT`, `QDRANT_API_KEY`
- **Optional Frontend:** `VITE_API_BASE_URL`, `VITE_REQUEST_TIMEOUT_MS`

See [`.env.example`](./.env.example) and [`quizly-frontend/.env.example`](./quizly-frontend/.env.example) for the complete reference.

---

## Design Patterns Used

- **Architectural:** API Gateway, Service Discovery, Externalized Config, Database per Domain, Event-Driven Pub/Sub (Kafka), Cache-Aside (Redis ZSet), Circuit Breaker & Fallback (OpenFeign + Resilience4j), Graceful Degradation (WebSocket → HTTP polling).
- **GoF / Spring:** Repository, DTO & Mapper, Chain of Responsibility (filters & interceptors), Observer (STOMP topics), Adapter (`CustomUserDetailsService`), Facade (`AiQuizGeneratorService`, `AnalyticsService`), Dynamic Proxy & Conditional Bean (`FallbackAiConfig`), Builder, Dependency Injection, Controller Advice (`GlobalExceptionHandler`).
- **Frontend:** Route Guard (`ProtectedRoute`), State Machine (`LOBBY` → `ACTIVE` → `COMPLETED`), Ref Mirror Pattern, Modular Service Layer (`src/services/*`).

---

## Security & Privacy Note

No real credentials exist in the codebase. Always keep `.env` out of Git (`.gitignore` blocks `.env`, `.env.*`, and `quizly-frontend/.env*` while allowing `*.env.example`). If you previously committed real API keys or SMTP passwords on an earlier commit, rotate them in their provider dashboards immediately.
