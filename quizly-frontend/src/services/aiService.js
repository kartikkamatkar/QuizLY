import api from '../api/axios';

/**
 * Generates an MCQ quiz on a given topic using Spring AI.
 * @param {{ title: string, topic: string, category: string, difficulty: string, questionCount: number }} payload - Generation parameters.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Generated quiz payload.
 */
export function generateAiQuiz(payload) {
  return api.post('/api/ai/quiz/generate', payload);
}

/**
 * Uploads a study PDF and generates an MCQ quiz grounded in its content.
 * @param {FormData} formData - Multipart form containing `file`, `title`, `topic`, `category`, `difficulty`, and `questionCount`.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Generated quiz payload.
 */
export function generateAiQuizFromPdf(formData) {
  return api.post('/api/ai/quiz/generate-from-pdf', formData, {
    headers: { 'Content-Type': undefined },
  });
}

/**
 * Requests an AI-generated explanation for a quiz question.
 * @param {object} payload - Question, options, and correct answer.
 * @returns {Promise<import('axios').AxiosResponse<{ explanation: string }>>} Explanation text.
 */
export function explainQuestionAnswer(payload) {
  return api.post('/api/ai/explain', payload);
}

/**
 * Fetches weak topics and AI study coach recommendations for a user.
 * @param {number|string} userId - User ID.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Analytics and recommendations payload.
 */
export function fetchAiRecommendations(userId) {
  return api.get(`/api/ai/analytics/recommendations/${userId}`);
}

/**
 * Sends a prompt to the RAG-augmented AI learning assistant.
 * @param {number|string} userId - User ID.
 * @param {string} message - User question.
 * @returns {Promise<import('axios').AxiosResponse<{ response: string }>>} Assistant reply.
 */
export function askAiAssistant(userId, message) {
  return api.post('/api/ai/chat', { userId, message });
}

/**
 * Generates a structured 4-week learning path for a topic interest.
 * @param {number|string} userId - User ID.
 * @param {string} topicInterest - Subject to plan.
 * @returns {Promise<import('axios').AxiosResponse<{ learningPath: string }>>} Markdown study roadmap.
 */
export function generateLearningPath(userId, topicInterest) {
  return api.post('/api/ai/learning-path', { userId, topicInterest });
}
