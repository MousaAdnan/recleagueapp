import type { Match, MatchPlayerStats, PlayerAggregate } from './types';

export function isUpcoming(match: Match): boolean {
  return new Date(match.startTime) > new Date();
}

export function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString('en-AU', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  });
}

export function formatTime(iso: string): string {
  return new Date(iso).toLocaleTimeString('en-AU', {
    hour: '2-digit',
    minute: '2-digit',
  });
}

/** "SUN 8 NOV · 14:32" for a post's dateline. */
export function formatDateline(iso: string): string {
  const d = new Date(iso);
  const day = d.toLocaleDateString('en-AU', { weekday: 'short', day: 'numeric', month: 'short' });
  const time = d.toLocaleTimeString('en-AU', { hour: '2-digit', minute: '2-digit', hour12: false });
  return `${day} · ${time}`.replace(/,/g, '');
}

export function formatOvers(overs: number | null): string {
  if (overs == null) return '—';
  return overs % 1 === 0 ? `${overs}.0` : `${overs}`;
}

export function computeEconomy(runsConceded: number, oversBowled: number): number | null {
  if (!oversBowled || oversBowled === 0) return null;
  return Math.round((runsConceded / oversBowled) * 10) / 10;
}

const norm = (s: string | null | undefined) => (s ?? '').trim().toLowerCase();

/**
 * The winning team's name, read from the result text ("Lads won by 12 runs"), or null
 * for no result, a tie, or text that names neither team. The longer team name is tried
 * first so "Lads FC" is not mistaken for "Lads".
 */
export function getWinner(match: Match): string | null {
  const result = norm(match.result);
  if (!result) return null;
  const teams = [match.teamA, match.teamB]
    .filter((t): t is string => !!t && !!t.trim())
    .sort((a, b) => b.trim().length - a.trim().length);
  return teams.find((t) => result.startsWith(norm(t))) ?? null;
}

/** True when this stat row's player was on the winning side. */
export function isWin(stat: MatchPlayerStats): boolean {
  const winner = getWinner(stat.match);
  return winner != null && norm(winner) === norm(stat.teamName);
}

export function aggregateStats(allStats: MatchPlayerStats[]): PlayerAggregate[] {
  const map = new Map<number, PlayerAggregate>();

  for (const s of allStats) {
    const pid = s.player.id;
    if (!map.has(pid)) {
      map.set(pid, {
        player: s.player,
        matches: 0,
        totalRuns: 0,
        totalWickets: 0,
        totalRunsConceded: 0,
        totalOversBowled: 0,
        totalContributions: 0,
        economy: null,
        wins: 0,
        decided: 0,
        winPct: null,
        runsPerGame: 0,
        wicketsPerGame: 0,
        contributionsPerGame: 0,
      });
    }
    const agg = map.get(pid)!;
    agg.matches += 1;
    agg.totalRuns += s.runs ?? 0;
    agg.totalWickets += s.wickets ?? 0;
    agg.totalRunsConceded += s.runsConceded ?? 0;
    agg.totalOversBowled += s.oversBowled ?? 0;
    agg.totalContributions += s.contributions ?? 0;
    // Only count matches with a winner where we know which side the player was on.
    const team = norm(s.teamName);
    const onASide = team !== '' && (team === norm(s.match.teamA) || team === norm(s.match.teamB));
    if (onASide && getWinner(s.match) != null) {
      agg.decided += 1;
      if (isWin(s)) agg.wins += 1;
    }
  }

  for (const agg of map.values()) {
    agg.economy = computeEconomy(agg.totalRunsConceded, agg.totalOversBowled);
    const m = agg.matches || 1;
    agg.runsPerGame         = Math.round((agg.totalRuns         / m) * 10) / 10;
    agg.wicketsPerGame      = Math.round((agg.totalWickets      / m) * 10) / 10;
    agg.contributionsPerGame = Math.round((agg.totalContributions / m) * 10) / 10;
    agg.winPct = agg.decided > 0 ? Math.round((agg.wins / agg.decided) * 100) : null;
  }

  return Array.from(map.values());
}
