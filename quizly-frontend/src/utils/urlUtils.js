/**
 * Validates that an external URL uses an explicit http: or https: scheme
 * to prevent javascript: or data: XSS injection in anchor tags.
 *
 * @param {string} url - Candidate URL string.
 * @returns {boolean} True if the URL uses http or https.
 */
export function isSafeHttpUrl(url) {
  if (typeof url !== 'string' || !url.trim()) {
    return false;
  }
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}
