# Contributing to QuizLY

Thank you for contributing to QuizLY! Follow these standards so the codebase stays clean, secure, and easy for every developer to understand.

---

## 1. Branch & Git Conventions

- **Never push directly to `main`.** Create a descriptive branch from `main`:
  - `feat/<short-name>` — new feature
  - `fix/<short-name>` — bug fix
  - `refactor/<short-name>` — internal cleanup without behavior change
  - `docs/<short-name>` — documentation updates
  - `test/<short-name>` — adding or fixing tests
- **Commit Messages:** Write short, imperative summaries explaining *what* changed (e.g., `Add Redis cache invalidation on attempt delete`).
- **Never commit:** `.env`, credentials, API keys, `target/`, `node_modules/`, `dist/`, `.vite/`, or `.idea/`.

---

## 2. Backend Coding Standards (Java 21 / Spring Boot)

- **Constructor injection** only — avoid `@Autowired` field injection.
- **DTOs & Mappers:** Never expose JPA entities containing sensitive fields (`password`, `correctAnswer`) directly from controllers.
- **Validation:** Annotate request DTOs with Jakarta Validation (`@NotBlank`, `@Email`, `@Min`, `@Size`) and use `@Valid` on controller methods.
- **Logging:** Use SLF4J (`LoggerFactory.getLogger(...)`), never `System.out.println` or `e.printStackTrace()`.
- **Exceptions:** Throw meaningful exceptions (`NoSuchElementException`, `IllegalArgumentException`, `IllegalStateException`) and let `@RestControllerAdvice` map HTTP status codes.
- **Transactions:** Mark multi-write service/controller methods with `@Transactional`.
- **Secrets:** Always use environment variable placeholders (`${VAR_NAME}`) — never commit literal secrets or passwords.

---

## 3. Frontend Coding Standards (React 19 / Vite)

- **Modularity:**
  - Runtime config → `src/config/env.js`
  - Static quiz/tournament/category data → `src/data/*.json`
  - API calls → `src/services/*.js` (never call `axios` directly from pages/components)
  - Shared pure helpers → `src/utils/*.js`
- **Formatting:** Follow [`quizly-frontend/.prettierrc`](../quizly-frontend/.prettierrc) (`semi: true`, `singleQuote: true`, `tabWidth: 2`, `printWidth: 100`).
- **JSDoc:** Add JSDoc comments to exported functions in `src/services/`, `src/utils/`, and `src/config/`.
- **React Hooks:** Never call hooks conditionally, never run side effects inside `setState` updaters, and initialize synchronous `localStorage` state lazily via `useState(() => ...)`.
- **Security:** Validate external URLs with `isSafeHttpUrl()` before rendering `<a href>`.

---

## 4. Pull Request Checklist

Before opening a PR, verify:
- [ ] All affected Spring Boot services compile and pass `./mvnw test`.
- [ ] Frontend passes `npm run lint` (0 errors, 0 warnings) and `npm run build`.
- [ ] No hardcoded URLs, passwords, or API keys were introduced.
- [ ] Relevant documentation in `README.md` or `docs/` is updated.
