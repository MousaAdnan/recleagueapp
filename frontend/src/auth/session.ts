// Organizer login session and players' signup cancel tokens, kept in localStorage.
// Storage can be unavailable (private mode, blocked site data), so every access is guarded
// and the app still works — you just stay logged out.

export interface Session {
  token: string;
  username: string;
  expiresAt: string; // ISO instant
}

const SESSION_KEY = 'dvl.session';
const SIGNUP_TOKENS_KEY = 'dvl.signupTokens';

type Listener = (session: Session | null) => void;
const listeners = new Set<Listener>();

function read<T>(key: string): T | null {
  try {
    const raw = localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : null;
  } catch {
    return null;
  }
}

function write(key: string, value: unknown) {
  try {
    if (value == null) localStorage.removeItem(key);
    else localStorage.setItem(key, JSON.stringify(value));
  } catch {
    /* storage unavailable: nothing to persist to */
  }
}

export function loadSession(): Session | null {
  const s = read<Session>(SESSION_KEY);
  if (!s?.token || !s.expiresAt) return null;
  if (new Date(s.expiresAt).getTime() <= Date.now()) {
    write(SESSION_KEY, null);
    return null;
  }
  return s;
}

export function saveSession(session: Session | null) {
  write(SESSION_KEY, session);
  listeners.forEach((l) => l(session));
}

export function onSessionChange(listener: Listener): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function authHeader(): Record<string, string> {
  const s = loadSession();
  return s ? { Authorization: `Bearer ${s.token}` } : {};
}

// ── Signup cancel tokens ─────────────────────────────────────────────────────
// Signing up returns a token that lets this browser withdraw that signup later.

function tokenKey(matchId: number, playerId: number) {
  return `${matchId}:${playerId}`;
}

export function saveSignupToken(matchId: number, playerId: number, token: string) {
  const all = read<Record<string, string>>(SIGNUP_TOKENS_KEY) ?? {};
  all[tokenKey(matchId, playerId)] = token;
  write(SIGNUP_TOKENS_KEY, all);
}

export function getSignupToken(matchId: number, playerId: number): string | null {
  return read<Record<string, string>>(SIGNUP_TOKENS_KEY)?.[tokenKey(matchId, playerId)] ?? null;
}

export function forgetSignupToken(matchId: number, playerId: number) {
  const all = read<Record<string, string>>(SIGNUP_TOKENS_KEY);
  if (!all) return;
  delete all[tokenKey(matchId, playerId)];
  write(SIGNUP_TOKENS_KEY, all);
}
