import api from '../api/axios';

/**
 * Fetches a single attempt record by ID.
 * @param {number|string} attemptId - Attempt ID.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Attempt response object.
 */
export function fetchAttemptById(attemptId) {
  return api.get(`/api/attempts/${attemptId}`);
}

/**
 * Fetches all quiz attempts submitted by a specific user.
 * @param {number|string} userId - User ID.
 * @returns {Promise<import('axios').AxiosResponse<Array<object>>>} Attempt history list.
 */
export function fetchUserAttempts(userId) {
  return api.get(`/api/attempts/dashboard/user/${userId}`);
}

/**
 * Fetches the top-10 global leaderboard served from Redis ZSet (with PostgreSQL fallback).
 * @returns {Promise<import('axios').AxiosResponse<Array<object>>>} Ranked leaderboard entries.
 */
export function fetchLeaderboard() {
  return api.get('/api/attempts/leaderboard');
}
