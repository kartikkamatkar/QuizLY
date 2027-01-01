/**
 * Formats seconds as zero-padded MM:SS for quiz and lobby countdown timers.
 *
 * @param {number} totalSeconds - Remaining time in seconds.
 * @returns {string} Formatted MM:SS string.
 */
export function formatMinutesSeconds(totalSeconds) {
  const safe = Math.max(0, Math.floor(totalSeconds || 0));
  const minutes = Math.floor(safe / 60)
    .toString()
    .padStart(2, '0');
  const seconds = (safe % 60).toString().padStart(2, '0');
  return `${minutes}:${seconds}`;
}

/**
 * Computes a rounded accuracy percentage safely without dividing by zero.
 *
 * @param {number} score - Number of correct answers.
 * @param {number} total - Total number of questions.
 * @returns {number} Integer percentage between 0 and 100.
 */
export function calculateAccuracyPercentage(score, total) {
  if (!total || total <= 0) {
    return 0;
  }
  return Math.round((score / total) * 100);
}
