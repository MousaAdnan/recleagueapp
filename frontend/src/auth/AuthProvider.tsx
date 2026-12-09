import { useEffect, useState } from 'react';
import type { Session } from '@supabase/supabase-js';
import { supabase } from '../lib/supabase';
import { AuthContext } from './context';

/** Organiser rights live in app_metadata, which only the Supabase dashboard / admin API can set. */
function isOrganizerSession(session: Session | null): boolean {
  const meta = session?.user.app_metadata as { role?: unknown; roles?: unknown } | undefined;
  if (!meta) return false;
  if (typeof meta.role === 'string' && meta.role.toLowerCase() === 'organizer') return true;
  return Array.isArray(meta.roles) && meta.roles.some((r) => String(r).toLowerCase() === 'organizer');
}

export default function AuthProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<Session | null>(null);
  const [loading, setLoading] = useState(supabase != null);

  useEffect(() => {
    if (!supabase) return;
    supabase.auth.getSession().then(({ data }) => {
      setSession(data.session);
      setLoading(false);
    });
    const { data } = supabase.auth.onAuthStateChange((_event, next) => setSession(next));
    return () => data.subscription.unsubscribe();
  }, []);

  async function login(email: string, password: string) {
    if (!supabase) throw new Error('Organiser login is not set up on this site.');
    const { data, error } = await supabase.auth.signInWithPassword({ email, password });
    if (error) throw new Error(error.message);
    if (!isOrganizerSession(data.session)) {
      await supabase.auth.signOut();
      throw new Error('That account is not an organiser.');
    }
  }

  async function logout() {
    await supabase?.auth.signOut();
  }

  return (
    <AuthContext.Provider
      value={{
        configured: supabase != null,
        email: session?.user.email ?? null,
        isOrganizer: isOrganizerSession(session),
        loading,
        login,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}
