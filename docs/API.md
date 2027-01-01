# QuizLY API & WebSocket Reference

All HTTP requests are routed through the **Spring Cloud API Gateway** (`http://localhost:6063` in local dev, or same-origin via Nginx on `http://localhost:3001` in Docker).

Protected routes require:
```http
Authorization: Bearer <jwt_token>
```

---

## 1. Auth & Gamification (`auth-service`)

| Method | Path | Auth | Description |
| :--- | :--- | :---: | :--- |
| `POST` | `/auth/register` | Public | Create pending user & email 6-digit OTP |
| `POST` | `/auth/verifyotp` | Public | Verify OTP, save user, return JWT string |
| `POST` | `/auth/login` | Public | Authenticate & return JWT string |
| `POST` | `/auth/forgetpass` | Public | Send password reset OTP (generic message) |
| `POST` | `/auth/resetpass` | Public | Reset password with valid OTP |
| `POST` | `/auth/logout` | JWT | Blacklist active Bearer JWT in Redis |
| `GET` | `/auth/me` | JWT | Return current user profile (no password) |
| `GET` | `/auth/validate` | JWT | Return `{ valid, email, role }` |
| `GET` | `/auth/gamification/user/{userId}` | JWT | Return `{ stats, badges }` |
| `GET` | `/api/user/profile` | USER / ADMIN | Sample user-protected endpoint |
| `GET` | `/api/admin/stats` | ADMIN | Admin stats endpoint |
| `GET` | `/auth/stats` | ADMIN | Admin stats endpoint |

### Example: Login
```bash
curl -X POST http://localhost:6063/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","password":"your-password"}'
```
**Response (`200 OK`):** Raw JWT string.

---

## 2. Quizzes & Questions (`QuizService`)

| Method | Path | Auth | Description |
| :--- | :--- | :---: | :--- |
| `GET` | `/api/quizzes` | JWT | List all quizzes |
| `POST` | `/api/quizzes` | JWT | Create a quiz |
| `GET` | `/api/quizzes/{id}` | JWT | Get quiz details |
| `DELETE` | `/api/quizzes/{id}` | JWT | Delete a quiz |
| `GET` | `/api/quizzes/{id}/start` | JWT | Start quiz (returns questions without `correctAnswer`) |
| `POST` | `/api/quizzes/submit` | JWT | Grade answers & record attempt via `attempt-service` |
| `POST` | `/api/quizzes/{quizId}/questions/{questionId}` | JWT | Link question to quiz |
| `GET` | `/api/quizzes/{quizId}/questions` | JWT | List questions in a quiz |
| `GET` | `/api/questions?page=0&size=10` | JWT | Paginated question bank |
| `POST` | `/api/questions` | JWT | Create question |
| `GET` | `/api/questions/{id}` | JWT | Get question by ID |
| `PUT` | `/api/questions/{id}` | JWT | Update question |
| `DELETE` | `/api/questions/{id}` | JWT | Delete question |
| `GET` | `/api/questions/category/{category}` | JWT | Filter by category enum |
| `GET` | `/api/questions/difficulty/{difficulty}` | JWT | Filter by difficulty enum |
| `GET` | `/api/questions/quiz/{quizId}` | JWT | List questions by quiz ID |

### Example: Submit Quiz
```bash
curl -X POST http://localhost:6063/api/quizzes/submit \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{"userId":1,"quizId":5,"answers":{"10":"optionA","11":"optionC"}}'
```
**Response (`200 OK`):**
```json
{
  "score": 2,
  "totalQuestions": 2,
  "percentage": 100.0,
  "feedback": "Excellent! Great job!"
}
```

---

## 3. Attempts, Leaderboard & Analytics (`attemptservice`)

| Method | Path | Auth | Description |
| :--- | :--- | :---: | :--- |
| `POST` | `/api/attempts` | JWT | Save attempt, update Redis (if primed), publish Kafka event |
| `GET` | `/api/attempts` | JWT | List all attempts |
| `GET` | `/api/attempts/{id}` | JWT | Get single attempt by ID |
| `DELETE` | `/api/attempts/{id}` | JWT | Delete attempt & invalidate leaderboard cache |
| `GET` | `/api/attempts/dashboard/user/{userId}` | JWT | Attempt history for a user |
| `GET` | `/api/attempts/leaderboard` | JWT | Top-10 global leaderboard (Redis ZSet + DB fallback) |
| `GET` | `/api/attempts/analytics/{userId}` | JWT | Rule-based weak-topic recommendations |

---

## 4. Live Competitions (`competition-service`)

### REST Endpoints
| Method | Path | Auth | Description |
| :--- | :--- | :---: | :--- |
| `POST` | `/api/competitions` | JWT | Create room (`title`, `category`, `questionCount`, `timeLimit`, `hostUserId`, `hostUserName`) |
| `GET` | `/api/competitions/{roomCode}` | JWT | Fetch room details & participants |
| `POST` | `/api/competitions/{roomCode}/join` | JWT | Join a `LOBBY` room & broadcast `USER_JOINED` |
| `POST` | `/api/competitions/{roomCode}/start?userId={id}` | JWT | Host starts match (`LOBBY` → `ACTIVE`) & broadcasts |
| `POST` | `/api/competitions/{roomCode}/submit` | JWT | Submit score once while `ACTIVE` & broadcast standings |

### WebSocket / STOMP Contract
- **Handshake Endpoint (SockJS):** `/ws`
- **Subscribe Topic:** `/topic/room/{roomCode}`
- **Inbound Destinations:**
  - `/app/room/{roomCode}/join` → `{ "userId": 1, "userName": "Alice" }`
  - `/app/room/{roomCode}/start` → `{ "hostUserId": 1 }`
  - `/app/room/{roomCode}/score` → `{ "userId": 1, "score": 8 }`
- **Broadcast Event Types:** `USER_JOINED`, `COMPETITION_STARTED`, `LEADERBOARD_UPDATE`

---

## 5. AI Hub (`ai-service`)

| Method | Path | Auth | Description |
| :--- | :--- | :---: | :--- |
| `POST` | `/api/ai/quiz/generate` | JWT | Generate MCQ quiz from topic prompt |
| `POST` | `/api/ai/quiz/generate-from-pdf` | JWT | Multipart PDF upload (`file`, `title`, `topic`, `category`, `difficulty`, `questionCount`) |
| `POST` | `/api/ai/quiz/evaluate-difficulty` | JWT | Returns `EASY`, `MEDIUM`, or `HARD` |
| `POST` | `/api/ai/explain` | JWT | Explain why an answer is correct |
| `POST` | `/api/ai/chat` | JWT | RAG-augmented study assistant chat |
| `POST` | `/api/ai/learning-path` | JWT | Generate 4-week markdown roadmap |
| `GET` | `/api/ai/analytics/recommendations/{userId}` | JWT | LLM-generated recommendations for weak topics |
