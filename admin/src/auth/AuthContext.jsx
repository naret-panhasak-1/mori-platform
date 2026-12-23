import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { api, tokenStore } from '../api/client.js';
import { tokenPermissions } from '../utils/jwt.js';
import { defaultPermissions } from './permissions.js';

export const ADMIN_ROLES = ['SUPER_ADMIN', 'ADMIN'];
export const STAFF_ROLES = ['OUTLET_MANAGER', 'OUTLET_STAFF'];
export const ALL_ROLES = [...ADMIN_ROLES, ...STAFF_ROLES];

export const homeFor = (role) => (ADMIN_ROLES.includes(role) ? '/dashboard' : '/kitchen');

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [session, setSession] = useState(() => tokenStore.get());

  useEffect(() => {
    const onLogout = () => setSession(null);
    window.addEventListener('mori:logout', onLogout);
    return () => window.removeEventListener('mori:logout', onLogout);
  }, []);

  const login = useCallback(async (email, password) => {
    const { data } = await api.post('/auth/admin/login', {
      email,
      password,
      deviceId: 'admin-web',
      deviceName: navigator.userAgent.slice(0, 150),
    });
    const next = { accessToken: data.accessToken, refreshToken: data.refreshToken, user: data.user };
    tokenStore.set(next);
    setSession(next);
    return next.user;
  }, []);

  const logout = useCallback(async () => {
    const current = tokenStore.get();
    try {
      if (current?.refreshToken) await api.post('/auth/logout', { refreshToken: current.refreshToken });
    } catch {
      // The session is cleared locally either way.
    }
    tokenStore.clear();
    setSession(null);
  }, []);

  // Permissions come from the access token (refreshed automatically); role defaults cover tokens without them.
  const can = useCallback(
    (permission) => {
      const user = session?.user;
      if (!user) return false;
      const fromToken = tokenPermissions(tokenStore.get()?.accessToken);
      return (fromToken ?? defaultPermissions(user.role)).includes(permission);
    },
    [session],
  );

  const value = useMemo(() => ({ user: session?.user ?? null, login, logout, can }), [session, login, logout, can]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
