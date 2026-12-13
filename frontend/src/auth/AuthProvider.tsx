import { useCallback, useEffect, useState } from 'react';
import type { Session } from '@supabase/supabase-js';
import { devToken, setDevToken, supabase } from '../lib/supabase';
import { fetchMe } from '../api';
import { AuthContext, type Me } from './context';

/** Where to land after a Google login round trip (set before leaving for Google). */
export const AFTER_LOGIN_KEY = 'after_login';

/**
 * Who is logged in, and what the API says they are. Roles come from GET /auth/me (our
 * league_members table), never from the Supabase session's own claims.
 */
export default function AuthProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<Session | null>(null);
  const [hasDevToken, setHasDevToken] = useState(() => import.meta.env.DEV && devToken() != null);
  const [sessionLoading, setSessionLoading] = useState(supabase != null);
  // undefined: not asked yet; null: asked, and the API doesn't accept this login.
  const [me, setMe] = useState<Me | null | undefined>(undefined);

  useEffect(() => {
    if (!supabase) return;
    supabase.auth.getSession().then(({ data }) => {
      setSession(data.session);
      setSessionLoading(false);
    });
    const { data } = supabase.auth.onAuthStateChange((_event, next) => {
      setSession(next);
      if (!next) setMe(undefined);
    });
    return () => data.subscription.unsubscribe();
  }, []);

  const loggedIn = session != null || hasDevToken;

  const applyMe = useCallback((next: Me | null) => {
    setMe(next);
    if (import.meta.env.DEV && next == null && devToken()) {
      // A dev token the API rejects (expired, wrong secret): drop it.
      setDevToken(null);
      setHasDevToken(false);
    }
  }, []);

  const refresh = useCallback(async (): Promise<Me | null> => {
    const next = await fetchMe().catch(() => null);
    applyMe(next);
    return next;
  }, [applyMe]);

  // Ask the API who this is whenever the login (or its token) changes.
  const accessToken = session?.access_token;
  useEffect(() => {
    if (sessionLoading || !loggedIn) return;
    let live = true;
    fetchMe()
      .catch(() => null)
      .then((next) => { if (live) applyMe(next); });
    return () => { live = false; };
  }, [loggedIn, accessToken, sessionLoading, applyMe]);

  async function login(email: string, password: string) {
    if (!supabase) throw new Error('Login is not set up on this site.');
    const { data, error } = await supabase.auth.signInWithPassword({ email, password });
    if (error) throw new Error(error.message);
    setSession(data.session);
    return refresh();
  }

  async function signUp(email: string, password: string) {
    if (!supabase) throw new Error('Login is not set up on this site.');
    const { data, error } = await supabase.auth.signUp({
      email,
      password,
      options: { emailRedirectTo: window.location.origin + '/login' },
    });
    if (error) throw new Error(error.message);
    if (data.session) {
      setSession(data.session);
      await refresh();
    }
    return { needsConfirmation: data.session == null };
  }

  async function loginWithGoogle() {
    if (!supabase) throw new Error('Login is not set up on this site.');
    const { error } = await supabase.auth.signInWithOAuth({
      provider: 'google',
      options: { redirectTo: window.location.origin + '/login' },
    });
    if (error) throw new Error(error.message);
  }

  async function logout() {
    if (import.meta.env.DEV) {
      setDevToken(null);
      setHasDevToken(false);
    }
    await supabase?.auth.signOut();
    setSession(null);
    setMe(undefined);
  }

  // What the API said, only while there is a login to say it about.
  const current = loggedIn ? me : undefined;

  return (
    <AuthContext.Provider
      value={{
        configured: supabase != null || import.meta.env.DEV,
        loading: sessionLoading || (loggedIn && current === undefined),
        isLoggedIn: current != null,
        isMember: current?.member ?? false,
        isOrganizer: current?.organizer ?? false,
        email: current?.email ?? session?.user.email ?? null,
        displayName: current?.displayName ?? null,
        login,
        signUp,
        loginWithGoogle,
        logout,
        refresh,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}
