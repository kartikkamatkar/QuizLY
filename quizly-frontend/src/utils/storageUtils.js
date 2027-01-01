const TOKEN_KEY = 'token';
const USER_KEY = 'user';

/**
 * Safely reads and parses the current user profile from localStorage.
 *
 * @returns {object | null} Parsed user object, or null when missing or malformed.
 */
export function safeParseUser() {
  try {
    const raw = localStorage.getItem(USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

/**
 * Reads the persisted JWT bearer token from localStorage.
 *
 * @returns {string | null} Raw JWT string or null if unauthenticated.
 */
export function getStoredToken() {
  return localStorage.getItem(TOKEN_KEY);
}

/**
 * Persists the JWT token and user profile to localStorage.
 *
 * @param {string} token - JWT bearer token returned by auth-service.
 * @param {object} [user] - Optional user profile object from /auth/me.
 */
export function saveAuthSession(token, user) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  }
  if (user) {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
  }
}

/**
 * Removes all authentication session data from localStorage.
 */
export function clearAuthSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}
