import api from '../api/axios';

/**
 * Lists all available quizzes.
 * @returns {Promise<import('axios').AxiosResponse<Array<object>>>} Array of quiz summaries.
 */
export function fetchAllQuizzes() {
  return api.get('/api/quizzes');
}

/**
 * Fetches details for a single quiz by ID.
 * @param {number|string} quizId - Quiz ID.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Quiz detail object.
 */
export function fetchQuizById(quizId) {
  return api.get(`/api/quizzes/${quizId}`);
}

/**
 * Initiates a quiz session and returns randomized/assigned questions without correct answers.
 * @param {number|string} quizId - Quiz ID.
 * @returns {Promise<import('axios').AxiosResponse<object>>} StartQuizResponse payload.
 */
export function startQuizSession(quizId) {
  return api.get(`/api/quizzes/${quizId}/start`);
}

/**
 * Submits user answers for server-side grading and attempt persistence.
 * @param {{ userId: number, quizId: number, answers: Record<string, string> }} payload - Submission body.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Score, percentage, and feedback.
 */
export function submitQuizAnswers(payload) {
  return api.post('/api/quizzes/submit', payload);
}

/**
 * Creates a new quiz (Admin operation).
 * @param {object} payload - QuizRequest payload.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Created quiz.
 */
export function createQuiz(payload) {
  return api.post('/api/quizzes', payload);
}

/**
 * Deletes a quiz by ID (Admin operation).
 * @param {number|string} quizId - Quiz ID.
 * @returns {Promise<import('axios').AxiosResponse<string>>} Server confirmation message.
 */
export function deleteQuiz(quizId) {
  return api.delete(`/api/quizzes/${quizId}`);
}

/**
 * Fetches a paginated list of questions.
 * @param {number} [page=0] - Zero-indexed page number.
 * @param {number} [size=100] - Page size.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Spring Data Page response.
 */
export function fetchQuestionsPage(page = 0, size = 100) {
  return api.get(`/api/questions?page=${page}&size=${size}`);
}

/**
 * Fetches questions belonging to a specific category.
 * @param {string} category - Category enum string (e.g. `JAVA`, `DSA`).
 * @returns {Promise<import('axios').AxiosResponse<Array<object>>>} Matching questions.
 */
export function fetchQuestionsByCategory(category) {
  return api.get(`/api/questions/category/${category}`);
}

/**
 * Creates a new question (Admin operation).
 * @param {object} payload - QuestionRequest payload.
 * @returns {Promise<import('axios').AxiosResponse<object>>} Created question.
 */
export function createQuestion(payload) {
  return api.post('/api/questions', payload);
}

/**
 * Links an existing question to a quiz (Admin operation).
 * @param {number|string} quizId - Target quiz ID.
 * @param {number|string} questionId - Question ID to link.
 * @returns {Promise<import('axios').AxiosResponse<string>>} Confirmation message.
 */
export function linkQuestionToQuiz(quizId, questionId) {
  return api.post(`/api/quizzes/${quizId}/questions/${questionId}`);
}

/**
 * Deletes a question by ID (Admin operation).
 * @param {number|string} questionId - Question ID.
 * @returns {Promise<import('axios').AxiosResponse<string>>} Confirmation message.
 */
export function deleteQuestion(questionId) {
  return api.delete(`/api/questions/${questionId}`);
}
