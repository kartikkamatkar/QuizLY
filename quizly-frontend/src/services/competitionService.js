import api from '../api/axios';

/**
 * Creates a new live multiplayer competition lobby.
 * @param {object} payload - Lobby details (`title`, `category`, `questionCount`, `timeLimit`, `hostUserId`, `hostUserName`).
 * @returns {Promise<import('axios').AxiosResponse<object>>} Created competition room with `roomCode`.
 */
export function createCompetition(payload) {
  return api.post('/api/competitions', payload);
}

/**
 * Fetches room metadata and participant standings for a room code.
 * @param {string} roomCode - 6-character alphanumeric room code.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Payload `{ competition, participants }`.
 */
export function fetchCompetitionRoom(roomCode) {
  return api.get(`/api/competitions/${roomCode}`);
}

/**
 * Starts a competition room via REST fallback when WebSocket is unavailable.
 * @param {string} roomCode - Room code.
 * @param {number|string} hostUserId - Host user ID.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Updated competition record.
 */
export function startCompetitionRest(roomCode, hostUserId) {
  return api.post(`/api/competitions/${roomCode}/start?userId=${hostUserId}`);
}

/**
 * Submits a participant's score via REST fallback when WebSocket is unavailable.
 * @param {string} roomCode - Room code.
 * @param {number|string} userId - Participant user ID.
 * @param {number} score - Computed score.
 * @returns {Promise<import('axios').AxiosResponse<Array<object>>>} Updated participant list.
 */
export function submitCompetitionScoreRest(roomCode, userId, score) {
  return api.post(`/api/competitions/${roomCode}/submit`, { userId, score });
}
