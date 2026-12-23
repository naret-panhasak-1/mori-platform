/** Seconds since epoch at which the token expires, or 0 if it cannot be read. */
export function tokenExpiry(token) {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(atob(payload)).exp ?? 0;
  } catch {
    return 0;
  }
}

export function isExpiring(token, skewSeconds = 30, nowMs = Date.now()) {
  return tokenExpiry(token) * 1000 - nowMs < skewSeconds * 1000;
}

/** The permission names inside the access token, or null when the token carries none (older tokens). */
export function tokenPermissions(token) {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const perms = JSON.parse(atob(payload)).perms;
    return Array.isArray(perms) ? perms : null;
  } catch {
    return null;
  }
}
