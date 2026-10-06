import { createClient, type SupabaseClient } from '@supabase/supabase-js';

// Organizer login runs through Supabase Auth. Both values are public by design (the anon
// key only identifies the project; the API never trusts it for anything). They're baked in
// at build time from VITE_SUPABASE_URL / VITE_SUPABASE_ANON_KEY.
const url = import.meta.env.VITE_SUPABASE_URL as string | undefined;
const anonKey = import.meta.env.VITE_SUPABASE_ANON_KEY as string | undefined;

/** Null when the build has no Supabase config: the app works, organizer login is off. */
export const supabase: SupabaseClient | null =
  url && anonKey
    ? createClient(url, anonKey, {
        auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: true },
      })
    : null;

/** The current access token, refreshed by supabase-js if it's about to expire. */
export async function getAccessToken(): Promise<string | null> {
  if (!supabase) return null;
  const { data } = await supabase.auth.getSession();
  return data.session?.access_token ?? null;
}
