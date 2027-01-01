/**
 * Extracts a safe human-readable error message from an Axios/Error object.
 *
 * @param {unknown} error - Caught error from an API request or runtime call.
 * @param {string} [fallback='An unexpected error occurred.'] - Fallback message if none is found.
 * @returns {string} Display-safe error string.
 */
export function getErrorMessage(error, fallback = 'An unexpected error occurred.') {
  const data = error?.response?.data;
  if (typeof data === 'string' && data.trim()) {
    return data;
  }
  if (data && typeof data === 'object') {
    if (typeof data.message === 'string' && data.message.trim()) {
      return data.message;
    }
    if (typeof data.error === 'string' && data.error.trim()) {
      return data.error;
    }
  }
  return error?.message || fallback;
}
