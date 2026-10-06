import type { FairTeamResult, Match, MatchPlayerStats, MatchSignup, ParsedScorecard, Player } from './types';

const BASE = '';

export async function fetchPlayers(): Promise<Player[]> {
  const res = await fetch(`${BASE}/players`);
  if (!res.ok) throw new Error('Failed to fetch players');
  return res.json();
}

export async function fetchMatches(): Promise<Match[]> {
  const res = await fetch(`${BASE}/matches`);
  if (!res.ok) throw new Error('Failed to fetch matches');
  return res.json();
}

export async function fetchAllStats(): Promise<MatchPlayerStats[]> {
  const res = await fetch(`${BASE}/match_player_stats`);
  if (!res.ok) throw new Error('Failed to fetch stats');
  return res.json();
}

export async function createMatch(data: {
  startTime: string;
  location: string;
  pitch: number | null;
  teamA: string | null;
  teamB: string | null;
}): Promise<Match> {
  const res = await fetch(`${BASE}/matches`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw new Error('Failed to create match');
  return res.json();
}

export async function updateMatch(id: number, data: Partial<{
  teamA: string;
  teamB: string;
  result: string;
  momId: number;
}>): Promise<Match> {
  const res = await fetch(`${BASE}/matches/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw new Error('Failed to update match');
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
  const res = await fetch(`${BASE}/match_player_stats`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw new Error('Failed to save stats');
  return res.json();
}

export async function createPlayer(name: string): Promise<Player> {
  const res = await fetch(`${BASE}/players`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name }),
  });
  if (!res.ok) throw new Error('Failed to create player');
  return res.json();
}

export async function deleteMatch(id: number): Promise<void> {
  const res = await fetch(`${BASE}/matches/${id}`, { method: 'DELETE' });
  if (!res.ok) throw new Error('Failed to delete match');
}

// ── Signups ────────────────────────────────────────────────────────────────

export async function fetchSignups(matchId: number): Promise<MatchSignup[]> {
  const res = await fetch(`${BASE}/matches/${matchId}/signups`);
  if (!res.ok) throw new Error('Failed to fetch signups');
  return res.json();
}

export async function addSignup(matchId: number, playerId: number): Promise<MatchSignup> {
  const res = await fetch(`${BASE}/matches/${matchId}/signups`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ playerId }),
  });
  if (!res.ok) {
    const msg = await res.text().catch(() => 'Failed to sign up');
    throw new Error(msg);
  }
  return res.json();
}

export async function removeSignup(matchId: number, playerId: number): Promise<void> {
  const res = await fetch(`${BASE}/matches/${matchId}/signups/${playerId}`, {
    method: 'DELETE',
  });
  if (!res.ok) throw new Error('Failed to remove signup');
}

// ── Fair Teams ─────────────────────────────────────────────────────────────

export async function generateFairTeams(playerIds: number[]): Promise<FairTeamResult> {
  const res = await fetch(`${BASE}/fair-teams/generate`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ playerIds }),
  });
  if (!res.ok) throw new Error('Failed to generate teams');
  return res.json();
}

// ── Scorecard scanning ─────────────────────────────────────────────────────

export async function fetchScorecardAvailable(): Promise<boolean> {
  try {
    const res = await fetch(`${BASE}/scorecards/status`);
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
  const res = await fetch(`${BASE}/scorecards/parse`, { method: 'POST', body: form });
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
  const res = await fetch(`${BASE}/match_player_stats/bulk`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw new Error('Failed to save the scorecard');
  return res.json();
}
