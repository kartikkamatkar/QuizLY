# QuizLY Setup & Deployment Guide

This guide helps you run QuizLY on **any machine** (Windows, macOS, or Linux) with zero hardcoded credentials.

---

## 1. Prerequisites

| Tool | Minimum Version | Needed For |
| :--- | :---: | :--- |
| **Docker & Docker Compose** | Docker 24+ | One-command full stack deployment (recommended) |
| **Java JDK** | 21 | Local backend development & Maven tests |
| **Node.js & npm** | Node 20+ | Local frontend development & builds |
| **Git** | 2.30+ | Version control & local `config-repo` |

---

## 2. One-Command Bootstrap (Recommended for Any Machine)

Clone the repository and run the bootstrap script to generate `.env` (with cryptographically random `DB_PASSWORD`, `JWT_SECRET`, and `GRAFANA_ADMIN_PASSWORD`), create `quizly-frontend/.env`, and ensure `config-repo` is initialized as a local Git repo:

### Windows (PowerShell)
```powershell
.\scripts\setup.ps1
```

### Linux / macOS
```bash
chmod +x scripts/setup.sh
./scripts/setup.sh
```

> **Security:** Both `.env` and `quizly-frontend/.env` are listed in `.gitignore`. Never commit them.

### Optional Environment Variables in `.env`
- **Email OTP (Signup & Password Reset):** Set `MAIL_USERNAME` and `MAIL_PASSWORD` (use a Gmail App Password).
- **Live AI (instead of offline mock mode):**
  ```env
  AI_MOCK_CHAT=false
  AI_MOCK_VECTORSTORE=false
  OPENAI_API_KEY=your-real-api-key
  OPENAI_BASE_URL=https://open.bigmodel.cn/api/paas/v4
  OPENAI_MODEL=glm-4
  QDRANT_HOST=qdrant
  ```

---

## 3. Option A — Full Stack via Docker Compose (Easiest)

After running the setup script:

```bash
docker compose up --build -d
```

Check container status:
```bash
docker compose ps
```

### URLs After Startup
- **QuizLY Web App (Nginx + React):** http://localhost:3001
- **API Gateway:** http://localhost:6063
- **Eureka Dashboard:** http://localhost:8761
- **Zipkin Tracing:** http://localhost:9411
- **Grafana Dashboards:** http://localhost:3000 (credentials from `.env`)
- **Prometheus:** http://localhost:9090

Stop everything cleanly:
```bash
docker compose down
```

---

## 4. Option B — Local Development Mode

### Step 1: Start Infrastructure Containers Only
```bash
docker compose up -d postgres redis zookeeper kafka qdrant zipkin
```

### Step 2: Export `.env` Variables & Run Backend Services
Start in this order:
1. `config-server` (`8888`)
2. `eureka-server` (`8761`)
3. `api-gateway` (`6063`)
4. `auth-service` (`9090`)
5. `QuizService` (`6060`)
6. `attemptservice` (`6061`)
7. `competition-service` (`6062`)
8. `ai-service` (`6065`)

```bash
# Example (Linux/macOS): load .env and start a service
set -a && source .env && set +a
cd eureka-server && ./mvnw spring-boot:run
```
*(Note: `competition-service` has no wrapper folder of its own; run `../api-gateway/mvnw spring-boot:run` from inside `competition-service/`.)*

### Step 3: Start React Frontend
```bash
cd quizly-frontend
npm ci
npm run dev
```
Open http://localhost:5173. Vite proxies `/api`, `/auth`, and `/ws` directly to `http://localhost:6063`.

---

## 5. Promoting an Admin Account

Because public registration strictly assigns `Role.USER`, promote an admin directly in PostgreSQL:

```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'your-email@example.com';
```

---

## 6. Running Tests & Checks

### Backend Unit Tests
```bash
cd auth-service && ./mvnw test
cd ../QuizService && ./mvnw test
cd ../attemptservice && ./mvnw test
cd ../ai-service && ./mvnw test
cd ../competition-service && ../api-gateway/mvnw test
```
*(On Windows PowerShell use `.\mvnw.cmd test`.)*

### Frontend Lint & Build
```bash
cd quizly-frontend
npm run lint
npm run build
```

---

## 7. Troubleshooting

| Symptom | Cause | Fix |
| :--- | :--- | :--- |
| `docker compose` exits with `Set DB_PASSWORD in .env` | Missing `.env` file | Run `.\scripts\setup.ps1` or `./scripts/setup.sh` |
| `Placeholder 'JWT_SECRET' could not be resolved` | Running Spring service locally without exporting `.env` | Load `.env` into your shell environment before `spring-boot:run` |
| `config-server` fails loading Git properties | `config-repo/` is not a Git repository or has uncommitted files | Run `git -C config-repo init && git -C config-repo add -A && git -C config-repo commit -m "init"` |
| `npm` blocked on Windows PowerShell | PowerShell script execution policy | Use `npm.cmd` instead of `npm` |
| Port `9090` already in use | Prometheus uses host `9090` in Docker | `auth-service` automatically binds to host `AUTH_HOST_PORT` (`9091`) |
| AI endpoints return mock answers | Default offline-safe mode is active | Set `AI_MOCK_CHAT=false` and `OPENAI_API_KEY` in `.env` |
