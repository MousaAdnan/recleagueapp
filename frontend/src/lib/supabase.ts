import { createClient, type SupabaseClient } from '@supabase/supabase-js';

// Login runs through Supabase Auth. Both values are public by design (the anon key only
// identifies the project; the API never trusts it for anything). They're baked in at
// build time from VITE_SUPABASE_URL / VITE_SUPABASE_ANON_KEY.
const url = import.meta.env.VITE_SUPABASE_URL as string | undefined;
const anonKey = import.meta.env.VITE_SUPABASE_ANON_KEY as string | undefined;

/** Null when the build has no Supabase config: the app works, login is off. */
export const supabase: SupabaseClient | null =
  url && anonKey
    ? createClient(url, anonKey, {
        auth: {
          persistSession: true,
          autoRefreshToken: true,
          detectSessionInUrl: true,
          // PKCE: Google and email-confirmation redirects come back with a one-time code
          // instead of the access token in the URL, so the token never lands in browser
          // history or a Referer header.
          flowType: 'pkce',
        },
      })
    : null;

/**
 * Development only: a token minted by scripts/dev-token.mjs and pasted into localStorage,
 * so the app can be clicked through without a Supabase project. Every use sits behind
 * `import.meta.env.DEV`, which Vite replaces with `false` in production builds, so none
 * of this reaches the bundle (CI checks for the key in dist/).
 */
export function devToken(): string | null {
  if (!import.meta.env.DEV) return null;
  try {
    return localStorage.getItem('dev_access_token');
  } catch {
    return null;
  }
}

export function setDevToken(token: string | null) {
  if (!import.meta.env.DEV) return;
  try {
    if (token) localStorage.setItem('dev_access_token', token);
    else localStorage.removeItem('dev_access_token');
  } catch {
    // storage blocked: dev login just won't stick
  }
}

/** The current access token, refreshed by supabase-js if it's about to expire. */
export async function getAccessToken(): Promise<string | null> {
  if (supabase) {
    const { data } = await supabase.auth.getSession();
    if (data.session) return data.session.access_token;
  }
  if (import.meta.env.DEV) return devToken();
  return null;
}
