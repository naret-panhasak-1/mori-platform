export function money(value, currency = 'USD') {
  if (value === null || value === undefined || value === '') return '';
  return new Intl.NumberFormat('en-US', { style: 'currency', currency }).format(Number(value));
}

export function dateTime(iso) {
  return iso ? new Date(iso).toLocaleString() : '';
}

export function humanize(value) {
  if (!value) return '';
  const text = String(value).replaceAll('_', ' ').toLowerCase();
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** "2026-10-01T14:30" (datetime-local value) -> ISO instant, or null when empty. */
export function toIsoOrNull(local) {
  return local ? new Date(local).toISOString() : null;
}

/** ISO instant -> value for <input type="datetime-local"> in the browser's time zone. */
export function toLocalInput(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function errorMessage(error) {
  const data = error?.response?.data;
  if (data?.fieldErrors) {
    const first = Object.entries(data.fieldErrors)[0];
    if (first) return `${first[0]}: ${first[1]}`;
  }
  return data?.message ?? error?.message ?? 'Something went wrong';
}

/** Removes empty values so they are not sent as query parameters. */
export function cleanParams(params) {
  return Object.fromEntries(
    Object.entries(params ?? {}).filter(([, v]) => v !== '' && v !== null && v !== undefined),
  );
}

export function minutesSince(iso, now = Date.now()) {
  if (!iso) return 0;
  return Math.max(0, Math.floor((now - new Date(iso).getTime()) / 60000));
}
