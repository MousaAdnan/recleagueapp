import type { UsageMetrics, FairTeamResult, Match, MatchPlayerStats, MatchSignup, ParsedScorecard, Player, WithdrawalResult, TeamSheet, Post, PostKind } from './types';

import { forgetPostToken, forgetSignupToken, getPostToken, getSignupToken, savePostToken, saveSignupToken } from './auth/session';
import { getAccessToken } from './lib/supabase';
import type { Me } from './auth/context';

const BASE = '';

/** fetch with the organiser's Supabase access token attached when logged in. */
async function apiFetch(path: string, init: RequestInit = {}): Promise<Response> {
  const token = await getAccessToken();
  const headers: Record<string, string> = {
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(init.headers as Record<string, string> | undefined),
  };
  return fetch(`${BASE}${path}`, { ...init, headers });
}

/** The API sends `{ "message": "..." }` on errors; fall back to `fallback` if it didn't. */
async function errorFrom(res: Response, fallback: string): Promise<Error> {
  const body = await res.json().catch(() => null);
  return new Error(body?.message || fallback);
}

export async function fetchPlayers(): Promise<Player[]> {
  const res = await apiFetch(`/players`);
  if (!res.ok) throw new Error('Failed to fetch players');
  return res.json();
}

export async function fetchMatches(): Promise<Match[]> {
  const res = await apiFetch(`/matches`);
  if (!res.ok) throw new Error('Failed to fetch matches');
  return res.json();
}

export async function fetchAllStats(): Promise<MatchPlayerStats[]> {
  const res = await apiFetch(`/match_player_stats`);
  if (!res.ok) throw new Error('Failed to fetch stats');
  return res.json();
}

export async function createMatch(data: {
  startTime: string;
  location: string;
  pitch: number | null;
  teamA: string | null;
  teamB: string | null;
  capacity?: number;
}): Promise<Match> {
  const res = await apiFetch(`/matches`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to create match');
  return res.json();
}

export async function updateMatch(id: number, data: Partial<{
  teamA: string;
  teamB: string;
  result: string;
  momId: number;
  capacity: number;
}>): Promise<Match> {
  const res = await apiFetch(`/matches/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to update match');
  return res.json();
}

export async function createStats(data: {
  playerId: number;
  matchId: number;
  teamName: string;
  runs: number | null;
  runsConceded: number | null;
  wickets: number | null;
  oversBowled: number | null;
  contributions: number | null;
}): Promise<MatchPlayerStats> {
  const res = await apiFetch(`/match_player_stats`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to save stats');
  return res.json();
}

export async function createPlayer(name: string): Promise<Player> {
  const res = await apiFetch(`/players`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name }),
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to create player');
  return res.json();
}

export async function deleteMatch(id: number): Promise<void> {
  const res = await apiFetch(`/matches/${id}`, { method: 'DELETE' });
  if (!res.ok) throw await errorFrom(res, 'Failed to delete match');
}

// ── Signups ────────────────────────────────────────────────────────────────

export async function fetchSignups(matchId: number): Promise<MatchSignup[]> {
  const res = await apiFetch(`/matches/${matchId}/signups`);
  if (!res.ok) throw new Error('Failed to fetch signups');
  return res.json();
}

/** Signs a player up. Returns WAITLISTED (with a position) once the match is full. */
export async function addSignup(matchId: number, playerId: number): Promise<MatchSignup> {
  const res = await apiFetch(`/matches/${matchId}/signups`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ playerId }),
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to sign up');
  const signup: MatchSignup & { cancelToken?: string } = await res.json();
  if (signup.cancelToken) saveSignupToken(matchId, playerId, signup.cancelToken);
  return signup;
}

/** Removes a signup. `promoted` lists anyone moved up from the waitlist as a result. */
export async function removeSignup(matchId: number, playerId: number): Promise<WithdrawalResult> {
  const token = getSignupToken(matchId, playerId);
  const res = await apiFetch(`/matches/${matchId}/signups/${playerId}`, {
    method: 'DELETE',
    headers: token ? { 'X-Signup-Token': token } : {},
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to remove signup');
  forgetSignupToken(matchId, playerId);
  return res.json();
}

// ── Fair Teams ─────────────────────────────────────────────────────────────

export async function generateFairTeams(playerIds: number[]): Promise<FairTeamResult> {
  const res = await apiFetch(`/fair-teams/generate`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ playerIds }),
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to generate teams');
  return res.json();
}

/** Balanced teams from the match's confirmed players (the waitlist is left out). */
export async function generateMatchTeams(matchId: number): Promise<FairTeamResult> {
  const res = await apiFetch(`/matches/${matchId}/fair-teams`, { method: 'POST' });
  if (!res.ok) throw await errorFrom(res, 'Failed to generate teams');
  return res.json();
}

// ── Published team sheets ──────────────────────────────────────────────────

export async function fetchTeams(matchId: number): Promise<TeamSheet> {
  const res = await apiFetch(`/matches/${matchId}/teams`);
  if (!res.ok) throw await errorFrom(res, 'Failed to load teams');
  return res.json();
}

export async function publishTeams(matchId: number, teamA: number[], teamB: number[]): Promise<TeamSheet> {
  const res = await apiFetch(`/matches/${matchId}/teams`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ teamA, teamB }),
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to publish teams');
  return res.json();
}

export async function clearTeams(matchId: number): Promise<void> {
  const res = await apiFetch(`/matches/${matchId}/teams`, { method: 'DELETE' });
  if (!res.ok) throw await errorFrom(res, 'Failed to clear teams');
}

// ── Scorecard scanning ─────────────────────────────────────────────────────

export async function fetchScorecardAvailable(): Promise<boolean> {
  try {
    const res = await apiFetch(`/scorecards/status`);
    if (!res.ok) return false;
    const body = await res.json();
    return Boolean(body.available);
  } catch {
    return false;
  }
}

export async function parseScorecard(image: File): Promise<ParsedScorecard> {
  const form = new FormData();
  form.append('image', image);
  const res = await apiFetch(`/scorecards/parse`, { method: 'POST', body: form });
  if (!res.ok) {
    // Spring puts our message in `message`; fall back to something readable.
    const detail = await res.json().catch(() => null);
    throw new Error(detail?.message || 'Could not read that scorecard.');
  }
  return res.json();
}

export async function createStatsBulk(data: {
  matchId: number;
  replaceExisting: boolean;
  rows: Array<{
    playerId: number;
    matchId: number;
    teamName: string;
    runs: number | null;
    runsConceded: number | null;
    wickets: number | null;
    oversBowled: number | null;
    contributions: number | null;
  }>;
}): Promise<MatchPlayerStats[]> {
  const res = await apiFetch(`/match_player_stats/bulk`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw await errorFrom(res, 'Failed to save the scorecard');
  return res.json();
}

// ── Organizer metrics ──────────────────────────────────────────────────────

export async function fetchUsageMetrics(from: string, to: string): Promise<UsageMetrics> {
  const res = await apiFetch(`/admin/metrics?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`);
  if (!res.ok) throw await errorFrom(res, 'Failed to load usage');
  return res.json();
}

// ── Accounts and league membership ─────────────────────────────────────────

/** What the API makes of the current login; null when not logged in or the token is refused. */
export async function fetchMe(): Promise<Me | null> {
  const res = await apiFetch('/auth/me');
  if (res.status === 401) return null;
  if (!res.ok) throw await errorFrom(res, 'Could not check your login');
  return res.json();
}

export interface LeagueInfo {
  name: string;
  guestsEnabled: boolean;
}

export async function fetchLeague(): Promise<LeagueInfo> {
  const res = await apiFetch('/league');
  if (!res.ok) throw await errorFrom(res, 'Failed to load the league');
  return res.json();
}

export async function joinLeague(code: string, displayName: string): Promise<void> {
  const res = await apiFetch('/league/join', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ code, displayName }),
  });
  if (!res.ok) throw await errorFrom(res, 'Could not join the league');
}

export type LeagueRole = 'MEMBER' | 'ADMIN';

export interface Member {
  id: number;
  displayName: string;
  email: string | null;
  role: LeagueRole;
  joinedAt: string;
}

export async function fetchMembers(): Promise<Member[]> {
  const res = await apiFetch('/league/members');
  if (!res.ok) throw await errorFrom(res, 'Failed to load members');
  return res.json();
}

export async function changeMemberRole(id: number, role: LeagueRole): Promise<Member> {
  const res = await apiFetch(`/league/members/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ role }),
  });
  if (!res.ok) throw await errorFrom(res, 'Could not change the role');
  return res.json();
}

export async function removeMember(id: number): Promise<void> {
  const res = await apiFetch(`/league/members/${id}`, { method: 'DELETE' });
  if (!res.ok) throw await errorFrom(res, 'Could not remove the member');
}

export async function fetchInviteCode(): Promise<string> {
  const res = await apiFetch('/league/invite');
  if (!res.ok) throw await errorFrom(res, 'Failed to load the invite link');
  return (await res.json()).code;
}

export async function rotateInviteCode(): Promise<string> {
  const res = await apiFetch('/league/invite/rotate', { method: 'POST' });
  if (!res.ok) throw await errorFrom(res, 'Could not make a new invite link');
  return (await res.json()).code;
}

/** The link members are sent. The code is in the fragment so it never reaches server logs. */
export function inviteLink(code: string): string {
  return `${window.location.origin}/join#code=${encodeURIComponent(code)}`;
}

// ── Comments and memorable moments ─────────────────────────────────────────

export async function fetchPosts(matchId: number, kind: PostKind): Promise<Post[]> {
  const res = await apiFetch(`/matches/${matchId}/${kind}`);
  if (!res.ok) throw await errorFrom(res, `Failed to load ${kind}`);
  return res.json();
}

/** Members post as themselves; guests send a name and get an edit token, kept in this browser. */
export async function createPost(
  matchId: number,
  kind: PostKind,
  post: { body: string; authorName?: string; playerId?: number | null },
): Promise<Post> {
  const res = await apiFetch(`/matches/${matchId}/${kind}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(post),
  });
  if (!res.ok) throw await errorFrom(res, 'Could not post that');
  const created: { post: Post; editToken: string | null } = await res.json();
  if (created.editToken) savePostToken(kind, created.post.id, created.editToken);
  return created.post;
}

export async function deletePost(matchId: number, kind: PostKind, postId: number): Promise<void> {
  const token = getPostToken(kind, postId);
  const res = await apiFetch(`/matches/${matchId}/${kind}/${postId}`, {
    method: 'DELETE',
    headers: token ? { 'X-Post-Token': token } : {},
  });
  if (!res.ok && res.status !== 404) throw await errorFrom(res, 'Could not remove that');
  forgetPostToken(kind, postId);
}

/** True when this browser posted it as a guest (and so can remove it). */
export function canRemoveAsGuest(kind: PostKind, postId: number): boolean {
  return getPostToken(kind, postId) != null;
}

// ── Roster and stat corrections (organisers) ───────────────────────────────

export async function renamePlayer(id: number, name: string): Promise<Player> {
  const res = await apiFetch(`/players/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name }),
  });
  if (!res.ok) throw await errorFrom(res, 'Could not rename the player');
  return res.json();
}

export async function deletePlayer(id: number): Promise<void> {
  const res = await apiFetch(`/players/${id}`, { method: 'DELETE' });
  if (!res.ok) throw await errorFrom(res, 'Could not delete the player');
}

export interface StatValues {
  teamName: string | null;
  runs: number | null;
  runsConceded: number | null;
  wickets: number | null;
  oversBowled: number | null;
  contributions: number | null;
}

export async function updateStatRow(id: number, values: StatValues): Promise<MatchPlayerStats> {
  const res = await apiFetch(`/match_player_stats/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(values),
  });
  if (!res.ok) throw await errorFrom(res, 'Could not save the correction');
  return res.json();
}

export async function deleteStatRow(id: number): Promise<void> {
  const res = await apiFetch(`/match_player_stats/${id}`, { method: 'DELETE' });
  if (!res.ok) throw await errorFrom(res, 'Could not remove the row');
}
