import { createContext, useContext, useEffect, useState } from 'react';
import { api, setToken, hasToken } from './api.js';

const AuthCtx = createContext(null);
export const useAuth = () => useContext(AuthCtx);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(!hasToken());

  useEffect(() => {
    if (!hasToken()) return;
    api('/api/me').then(setUser).catch(() => setToken(null)).finally(() => setReady(true));
  }, []);

  const finish = (res) => { setToken(res.accessToken); setUser(res.user); return res.user; };
  const login = (email, password) => api('/api/auth/login', { method: 'POST', body: { email, password } }).then(finish);
  const register = (b) => api('/api/auth/register', { method: 'POST', body: b }).then(finish);
  const logout = () => { setToken(null); setUser(null); };
  const refreshUser = () => api('/api/me').then(setUser);

  return <AuthCtx.Provider value={{ user, ready, login, register, logout, refreshUser }}>{children}</AuthCtx.Provider>;
}
