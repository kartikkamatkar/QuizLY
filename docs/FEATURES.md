# QuizLY Features & Internal Working

This document describes every major user and admin feature in QuizLY along with how it works internally.

---

## 1. Authentication, OTP Verification & Password Reset

- **User-Facing:** Register with name/email/password, verify a 6-digit OTP sent via email, sign in, log out securely, and reset forgotten passwords.
- **Internal Working:**
  - `RegisterService` checks duplicate email, hashes passwords with **BCrypt**, generates a 6-digit OTP using `java.security.SecureRandom`, stores the OTP (`OTP:{email}`) and pending user (`USER:{email}`) in Redis with a 5-minute TTL, and emails the OTP.
  - Public registration **always** assigns `Role.USER` (preventing email-based privilege escalation).
  - `/auth/verifyotp` persists the user to PostgreSQL, deletes both the pending user and OTP from Redis (blocking replay), and returns a signed HS256 JWT (1-hour expiry).
  - `/auth/logout` stores the active token under `BLACKLIST:{token}` in Redis so `JwtFilter` rejects it immediately.
  - `/auth/forgetpass` always returns a generic message to prevent email enumeration.

---

## 2. Quiz Catalog, Timed Quiz Taking & Server-Side Grading

- **User-Facing:** Filter quizzes by search query, category (`src/data/categories.json`), and difficulty (`src/data/difficulties.json`); view instructions and safe external PDF sheets; complete timed quizzes with a navigation matrix and automatic submission at `00:00`.
- **Internal Working:**
  - `QuizService.startQuiz()` returns `QuestionResponse` DTOs that intentionally omit `correctAnswer` so answers cannot be inspected in DevTools.
  - `QuizTaking.jsx` keeps answers in a ref mirror (`answersRef`) and runs a pure countdown interval so auto-submit always sends the latest selections without React StrictMode side-effect duplication.
  - `QuizService.submitQuiz()` grades case-insensitively with whitespace trimming on the server, calls `attempt-service` via OpenFeign, and returns score, accuracy %, and verdict feedback.

---

## 3. Real-Time Leaderboard & Gamification

- **User-Facing:** Global Top-10 leaderboard, personal attempt dashboard, XP progress bar, levels, daily UTC streaks, and unlockable badges (`First Step`, `Streak Starter`, `Master Climber`).
- **Internal Working:**
  - `AttemptService.getLeaderboard()` applies the **Cache-Aside** pattern over a Redis Sorted Set (`quizly:leaderboard`) serialized as plain strings (`StringRedisSerializer`).
  - Cache misses query PostgreSQL and prime Redis idempotently using `ZADD` (`setScore`). Deleting an attempt clears the cache to prevent stale scores.
  - After saving an attempt, `AttemptService` asynchronously publishes to Kafka topic `quiz-attempted`.
  - `AttemptEventListener` in `auth-service` consumes the event and updates XP (`10 XP` per correct answer), level-ups (`level * 100 XP` threshold), UTC streaks, and badges inside a transaction.

---

## 4. Live Multiplayer Competitions (Arena)

- **User-Facing:** Create a private lobby room with a 6-character code, share the invite link, watch players join in real time, start simultaneously (host only), and track live standings.
- **Internal Working:**
  - `CompetitionController` creates rooms using `SecureRandom` codes and enforces `LOBBY` → `ACTIVE` → `COMPLETED` transitions inside `@Transactional` methods.
  - `Participant` enforces a unique `(room_code, user_id)` constraint so concurrent joins cannot create duplicates.
  - Both WebSocket (`/app/room/{code}/*`) and REST (`/api/competitions/{code}/*`) handlers broadcast updates to `/topic/room/{code}`.
  - `Lobby.jsx` falls back gracefully to REST + 2-second HTTP polling if SockJS/STOMP fails to connect.

---

## 5. AI Hub (Generator, PDF-to-Quiz, Coach & RAG Chatbot)

- **User-Facing:**
  - **Quiz Generator:** Create MCQs from a topic prompt or an uploaded PDF study sheet.
  - **Explain Answer:** Request concise technical explanations per question.
  - **Study Coach:** View weak topics (`< 65%` average) and tailored study advice.
  - **RAG Assistant & Learning Path:** Ask questions grounded in indexed PDF content and generate 4-week markdown roadmaps.
- **Internal Working:**
  - `AiQuizGeneratorService` extracts PDF text with **Apache PDFBox 3.0.1**, indexes excerpts into Qdrant via `VectorStoreService`, and parses JSON question arrays with strict bounds checking.
  - `AnalyticsService` caches quiz questions per `quizId` during aggregation to avoid N+1 Feign calls and guards against division by zero.
  - `FallbackAiConfig` provides real Spring AI `ChatResponse` / `Generation` / `AssistantMessage` mock beans whenever `AI_MOCK_CHAT=true`.

---

## 6. Admin Panel

- **User-Facing:** Users with `Role.ADMIN` can toggle Admin Mode inside the Dashboard to create/delete quizzes, create/delete questions, and link questions to quizzes.
- **Internal Working:** Uses `src/services/quizService.js` and externalized `src/data/categories.json` / `src/data/difficulties.json`. All destructive actions confirm with the user and refresh backend state cleanly.
