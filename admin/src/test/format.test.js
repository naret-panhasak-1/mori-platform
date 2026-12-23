import { describe, expect, it } from 'vitest';
import { cleanParams, errorMessage, humanize, minutesSince, money, toIsoOrNull, toLocalInput } from '../utils/format.js';

describe('format helpers', () => {
  it('formats money', () => {
    expect(money(3.5)).toBe('$3.50');
    expect(money('12')).toBe('$12.00');
    expect(money(null)).toBe('');
  });

  it('humanizes enum values', () => {
    expect(humanize('PENDING_PAYMENT')).toBe('Pending payment');
    expect(humanize(undefined)).toBe('');
  });

  it('round-trips datetime-local values', () => {
    const iso = toIsoOrNull('2026-10-01T14:30');
    expect(toLocalInput(iso)).toBe('2026-10-01T14:30');
    expect(toIsoOrNull('')).toBeNull();
    expect(toLocalInput(null)).toBe('');
  });

  it('extracts API error messages', () => {
    expect(errorMessage({ response: { data: { message: 'Nope' } } })).toBe('Nope');
    expect(errorMessage({ response: { data: { message: 'Invalid', fieldErrors: { name: 'must not be blank' } } } })).toBe(
      'name: must not be blank',
    );
    expect(errorMessage(new Error('Network Error'))).toBe('Network Error');
  });

  it('drops empty query params', () => {
    expect(cleanParams({ a: 1, b: '', c: null, d: undefined, e: 0, f: false })).toEqual({ a: 1, e: 0, f: false });
  });

  it('computes minutes since a timestamp', () => {
    const now = Date.parse('2026-10-01T10:10:00Z');
    expect(minutesSince('2026-10-01T10:00:00Z', now)).toBe(10);
    expect(minutesSince('2026-10-01T10:20:00Z', now)).toBe(0);
  });
});
