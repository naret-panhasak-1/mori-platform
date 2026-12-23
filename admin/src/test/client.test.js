import axios from 'axios';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, tokenStore } from '../api/client.js';

function responseFor(config, status, data) {
  return { data, status, statusText: '', headers: {}, config };
}

function unauthorized(config, data = {}) {
  const error = new Error('Unauthorized');
  error.config = config;
  error.response = responseFor(config, 401, data);
  return error;
}

describe('api client', () => {
  beforeEach(() => {
    localStorage.clear();
    tokenStore.set({ accessToken: 'old-access', refreshToken: 'old-refresh', user: { id: '1' } });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('attaches the bearer token', async () => {
    let seen;
    api.defaults.adapter = async (config) => {
      seen = config.headers.Authorization;
      return responseFor(config, 200, { ok: true });
    };
    await api.get('/ping');
    expect(seen).toBe('Bearer old-access');
  });

  it('refreshes once on 401 and retries the request with the new token', async () => {
    const post = vi.spyOn(axios, 'post').mockResolvedValue({
      data: { accessToken: 'new-access', refreshToken: 'new-refresh', user: { id: '1' } },
    });
    const calls = [];
    api.defaults.adapter = async (config) => {
      calls.push(config.headers.Authorization);
      if (config.headers.Authorization === 'Bearer old-access') throw unauthorized(config);
      return responseFor(config, 200, { ok: true });
    };

    const result = await api.get('/secure');

    expect(result.data).toEqual({ ok: true });
    expect(calls).toEqual(['Bearer old-access', 'Bearer new-access']);
    expect(post).toHaveBeenCalledTimes(1);
    expect(tokenStore.get().refreshToken).toBe('new-refresh');
  });

  it('shares one refresh between concurrent 401s', async () => {
    const post = vi.spyOn(axios, 'post').mockResolvedValue({
      data: { accessToken: 'new-access', refreshToken: 'new-refresh', user: { id: '1' } },
    });
    api.defaults.adapter = async (config) => {
      if (config.headers.Authorization === 'Bearer old-access') throw unauthorized(config);
      return responseFor(config, 200, { ok: true });
    };

    await Promise.all([api.get('/a'), api.get('/b'), api.get('/c')]);

    expect(post).toHaveBeenCalledTimes(1);
  });

  it('logs out when the refresh fails', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(new Error('refresh denied'));
    const onLogout = vi.fn();
    window.addEventListener('mori:logout', onLogout);
    api.defaults.adapter = async (config) => {
      throw unauthorized(config);
    };

    await expect(api.get('/secure')).rejects.toBeTruthy();

    expect(tokenStore.get()).toBeNull();
    expect(onLogout).toHaveBeenCalled();
    window.removeEventListener('mori:logout', onLogout);
  });

  it('does not try to refresh failed login attempts', async () => {
    const post = vi.spyOn(axios, 'post');
    api.defaults.adapter = async (config) => {
      throw unauthorized(config, { message: 'Email or password is incorrect' });
    };

    await expect(api.post('/auth/admin/login', {})).rejects.toBeTruthy();
    expect(post).not.toHaveBeenCalled();
  });
});
