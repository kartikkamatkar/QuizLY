/**
 * Centralized frontend runtime configuration loaded from Vite environment variables.
 * Never hardcode deployment URLs or secrets inside components.
 */

/** Base URL for the Spring Cloud API Gateway. Empty string uses same-origin Nginx proxy. */
export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL !== undefined
    ? import.meta.env.VITE_API_BASE_URL
    : 'http://localhost:6063';

/** Default HTTP request timeout in milliseconds. */
export const REQUEST_TIMEOUT_MS = Number(import.meta.env.VITE_REQUEST_TIMEOUT_MS) || 30000;

/** Public authentication paths that must not trigger a global 401 redirect. */
export const PUBLIC_AUTH_PATHS = [
  '/auth/login',
  '/auth/register',
  '/auth/verifyotp',
  '/auth/forgetpass',
  '/auth/resetpass',
];

/** Default quiz time limit (minutes) when backend quiz metadata omits timeLimit. */
export const DEFAULT_QUIZ_TIME_LIMIT_MINUTES = 30;
