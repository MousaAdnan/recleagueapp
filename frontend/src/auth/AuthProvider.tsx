import { useEffect, useState } from 'react';
import { login as apiLogin } from '../api';
import { AuthContext } from './context';
import { loadSession, onSessionChange, saveSession, type Session } from './session';

export default function AuthProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<Session | null>(() => loadSession());

  // The API layer clears the session on a 401 (expired or revoked token); follow it.
  useEffect(() => onSessionChange(setSession), []);

  async function login(username: string, password: string) {
    const res = await apiLogin(username, password);
    saveSession({ token: res.token, username: res.username, expiresAt: res.expiresAt });
  }

  function logout() {
    saveSession(null);
  }

  return (
    <AuthContext.Provider value={{ session, isOrganizer: session != null, login, logout }}>
      {children}
    </AuthContext.Provider>
  );
}
