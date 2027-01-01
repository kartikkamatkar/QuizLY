import axios from 'axios';
import { API_BASE_URL, PUBLIC_AUTH_PATHS, REQUEST_TIMEOUT_MS } from '../config/env';
import { clearAuthSession, getStoredToken } from '../utils/storageUtils';

/**
 * Shared Axios HTTP client configured to target the Spring Cloud API Gateway.
 */
const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: REQUEST_TIMEOUT_MS,
  headers: {
    'Content-Type': 'application/json',
  },
});

api.interceptors.request.use(
  (config) => {
    const token = getStoredToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const requestUrl = error.config?.url || '';
    const isPublicAuthRequest = PUBLIC_AUTH_PATHS.some((path) => requestUrl.includes(path));

    if (error.response?.status === 401 && !isPublicAuthRequest) {
      clearAuthSession();
      if (window.location.pathname !== '/login') {
        window.location.href = '/login';
      }
    }
    return Promise.reject(error);
  }
);

export { API_BASE_URL };
export { getErrorMessage } from '../utils/errorUtils';
export { safeParseUser } from '../utils/storageUtils';
export default api;
