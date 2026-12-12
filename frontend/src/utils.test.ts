import { describe, expect, it } from 'vitest';
import { aggregateStats, getWinner, isWin } from './utils';
import type { Match, MatchPlayerStats } from './types';

const match = (over: Partial<Match> = {}): Match => ({
  id: 1, startTime: '2026-11-08T10:00:00', location: 'Insportz', pitch: 2,
  teamA: 'Dads', teamB: 'Lads', result: null, momId: null, capacity: 16, ...over,
});

let nextId = 1;
const stat = (playerId: number, teamName: string | null, m: Match): MatchPlayerStats => ({
  id: nextId++, player: { id: playerId, name: `P${playerId}` }, match: m, teamName,
  runs: 10, runsConceded: 0, wickets: 0, oversBowled: 0, contributions: 0,
});

describe('getWinner', () => {
  it('reads the team named at the start of the result', () => {
    expect(getWinner(match({ result: 'Lads won by 12 runs' }))).toBe('Lads');
    expect(getWinner(match({ result: 'dads won by 3 wickets' }))).toBe('Dads');
  });

  it('returns null for no result, a tie or unknown text', () => {
    expect(getWinner(match())).toBeNull();
    expect(getWinner(match({ result: '   ' }))).toBeNull();
    expect(getWinner(match({ result: 'Match tied' }))).toBeNull();
    expect(getWinner(match({ result: 'Abandoned, rain' }))).toBeNull();
  });

  it('prefers the longer name when one team name starts with the other', () => {
    expect(getWinner(match({ teamA: 'Lads', teamB: 'Lads FC', result: 'Lads FC won by 2 runs' }))).toBe('Lads FC');
    expect(getWinner(match({ teamA: 'Lads', teamB: 'Lads FC', result: 'Lads won by 2 runs' }))).toBe('Lads');
  });

  it('ignores missing team names', () => {
    expect(getWinner(match({ teamA: null, teamB: null, result: 'Dads won' }))).toBeNull();
  });
});

describe('wins aggregation', () => {
  const won = match({ id: 1, result: 'Dads won by 5 runs' });
  const lost = match({ id: 2, result: 'Lads won by 1 wicket' });
  const tied = match({ id: 3, result: 'Match tied' });
  const pending = match({ id: 4 });

  it('counts a win when the stat row is on the winning side', () => {
    expect(isWin(stat(1, 'Dads', won))).toBe(true);
    expect(isWin(stat(1, ' dads ', won))).toBe(true);
    expect(isWin(stat(1, 'Lads', won))).toBe(false);
    expect(isWin(stat(1, null, won))).toBe(false);
    expect(isWin(stat(1, 'Dads', tied))).toBe(false);
  });

  it('tracks wins and win % over decided matches only', () => {
    const [p1] = aggregateStats([
      stat(1, 'Dads', won), stat(1, 'Dads', lost), stat(1, 'Dads', tied), stat(1, 'Dads', pending),
    ]);
    expect(p1.matches).toBe(4);
    expect(p1.wins).toBe(1);
    expect(p1.decided).toBe(2);
    expect(p1.winPct).toBe(50);
  });

  it('leaves out a match when the row names neither side', () => {
    const [p] = aggregateStats([stat(2, 'Dads XI', won), stat(2, null, won), stat(2, 'Lads', won)]);
    expect(p.decided).toBe(1);
    expect(p.wins).toBe(0);
    expect(p.winPct).toBe(0);
  });

  it('leaves win % empty when nothing has been decided', () => {
    const [p] = aggregateStats([stat(3, 'Dads', tied), stat(3, 'Dads', pending)]);
    expect(p.wins).toBe(0);
    expect(p.winPct).toBeNull();
  });
});
