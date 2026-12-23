import { describe, expect, it } from 'vitest';
import { isExpiring, tokenExpiry } from '../utils/jwt.js';

function token(exp) {
  const body = btoa(JSON.stringify({ sub: 'u', exp })).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `header.${body}.signature`;
}

describe('jwt helpers', () => {
  it('reads the expiry claim', () => {
    expect(tokenExpiry(token(2000000000))).toBe(2000000000);
  });

  it('treats unreadable tokens as expired', () => {
    expect(tokenExpiry('garbage')).toBe(0);
    expect(isExpiring('garbage')).toBe(true);
  });

  it('flags tokens that expire within the skew window', () => {
    const now = 1_000_000_000_000;
    expect(isExpiring(token(now / 1000 + 10), 30, now)).toBe(true);
    expect(isExpiring(token(now / 1000 + 600), 30, now)).toBe(false);
  });
});

import { tokenPermissions } from '../utils/jwt.js';
import { defaultPermissions, PERMISSIONS } from '../auth/permissions.js';

function tokenWith(payload) {
  const body = btoa(JSON.stringify(payload)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `header.${body}.signature`;
}

describe('permissions', () => {
  it('reads the permission list from the token', () => {
    expect(tokenPermissions(tokenWith({ perms: ['VIEW_ORDERS'] }))).toEqual(['VIEW_ORDERS']);
  });

  it('returns null when the token has no list or cannot be read', () => {
    expect(tokenPermissions(tokenWith({ sub: 'u' }))).toBeNull();
    expect(tokenPermissions('garbage')).toBeNull();
  });

  it('mirrors the backend role defaults', () => {
    expect(defaultPermissions('SUPER_ADMIN')).toHaveLength(PERMISSIONS.length);
    expect(defaultPermissions('ADMIN')).not.toContain('MANAGE_ADMINS');
    expect(defaultPermissions('OUTLET_STAFF')).toEqual(['VIEW_ORDERS', 'UPDATE_ORDER']);
  });
});
