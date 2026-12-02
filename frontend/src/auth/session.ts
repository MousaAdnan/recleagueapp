// Players' signup cancel tokens, kept in localStorage. Signing up returns a token that
// lets this browser withdraw that signup later. Storage can be unavailable (private mode,
// blocked site data), so every access is guarded; withdrawing then needs an organiser.

const SIGNUP_TOKENS_KEY = 'dvl.signupTokens';

function readAll(): Record<string, string> {
  try {
    const raw = localStorage.getItem(SIGNUP_TOKENS_KEY);
    return raw ? (JSON.parse(raw) as Record<string, string>) : {};
  } catch {
    return {};
  }
}

function writeAll(all: Record<string, string>) {
  try {
    localStorage.setItem(SIGNUP_TOKENS_KEY, JSON.stringify(all));
  } catch {
    /* storage unavailable */
  }
}

function tokenKey(matchId: number, playerId: number) {
  return `${matchId}:${playerId}`;
}

export function saveSignupToken(matchId: number, playerId: number, token: string) {
  const all = readAll();
  all[tokenKey(matchId, playerId)] = token;
  writeAll(all);
}

export function getSignupToken(matchId: number, playerId: number): string | null {
  return readAll()[tokenKey(matchId, playerId)] ?? null;
}

export function forgetSignupToken(matchId: number, playerId: number) {
  const all = readAll();
  delete all[tokenKey(matchId, playerId)];
  writeAll(all);
}

// Edit tokens for comments and moments posted as a guest, and the name they posted under.

const POST_TOKENS_KEY = 'dvl.postTokens';
const GUEST_NAME_KEY = 'dvl.guestName';

function readPostTokens(): Record<string, string> {
  try {
    const raw = localStorage.getItem(POST_TOKENS_KEY);
    return raw ? (JSON.parse(raw) as Record<string, string>) : {};
  } catch {
    return {};
  }
}

function writePostTokens(all: Record<string, string>) {
  try {
    localStorage.setItem(POST_TOKENS_KEY, JSON.stringify(all));
  } catch {
    /* storage unavailable */
  }
}

export function savePostToken(kind: string, postId: number, token: string) {
  const all = readPostTokens();
  all[`${kind}:${postId}`] = token;
  writePostTokens(all);
}

export function getPostToken(kind: string, postId: number): string | null {
  return readPostTokens()[`${kind}:${postId}`] ?? null;
}

export function forgetPostToken(kind: string, postId: number) {
  const all = readPostTokens();
  delete all[`${kind}:${postId}`];
  writePostTokens(all);
}

export function getGuestName(): string {
  try {
    return localStorage.getItem(GUEST_NAME_KEY) ?? '';
  } catch {
    return '';
  }
}

export function saveGuestName(name: string) {
  try {
    localStorage.setItem(GUEST_NAME_KEY, name);
  } catch {
    /* storage unavailable */
  }
}
