import api from '../api/axios';

/**
 * Authenticates a user with email and password.
 * @param {string} email - User email address.
 * @param {string} password - User password.
 * @returns {Promise<import('axios').AxiosResponse<string>>} Response containing the JWT token string.
 */
export function loginUser(email, password) {
  return api.post('/auth/login', { email, password });
}

/**
 * Registers a pending user account and triggers a 6-digit OTP email.
 * @param {{ name: string, email: string, password: string }} payload - Registration form data.
 * @returns {Promise<import('axios').AxiosResponse<string>>} Server confirmation message.
 */
export function registerUser(payload) {
  return api.post('/auth/register', payload);
}

/**
 * Verifies a registration OTP and returns an authenticated JWT token.
 * @param {string} email - Registered email address.
 * @param {string} otp - 6-digit verification code.
 * @returns {Promise<import('axios').AxiosResponse<string>>} Response containing the JWT token string.
 */
export function verifyRegistrationOtp(email, otp) {
  return api.post('/auth/verifyotp', { email, otp });
}

/**
 * Requests a password reset OTP email.
 * @param {string} email - Account email address.
 * @returns {Promise<import('axios').AxiosResponse<string>>} Generic confirmation message.
 */
export function requestPasswordReset(email) {
  return api.post('/auth/forgetpass', { email });
}

/**
 * Resets a user's password using a valid OTP.
 * @param {{ email: string, otp: string, newPassword: string }} payload - Reset request payload.
 * @returns {Promise<import('axios').AxiosResponse<string>>} Server confirmation message.
 */
export function resetPassword(payload) {
  return api.post('/auth/resetpass', payload);
}

/**
 * Fetches the authenticated user's profile (without password).
 * @param {string} [token] - Optional explicit JWT token to override stored token.
 * @returns {Promise<import('axios').AxiosResponse<object>>} User profile object.
 */
export function fetchCurrentUser(token) {
  const config = token ? { headers: { Authorization: `Bearer ${token}` } } : undefined;
  return api.get('/auth/me', config);
}

/**
 * Fetches XP, level, daily streak, and unlocked badges for a user.
 * @param {number|string} userId - User ID.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Gamification payload `{ stats, badges }`.
 */
export function fetchUserGamification(userId) {
  return api.get(`/auth/gamification/user/${userId}`);
}
