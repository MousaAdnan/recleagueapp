import { describe, expect, it } from 'vitest';
import { buildMatchReport, reportDateline } from './report';
import type { Match, MatchPlayerStats, Post } from './types';

const match: Match = {
  id: 4, startTime: '2026-11-08T10:00:00', location: 'Insportz', pitch: 2,
  teamA: 'Dads', teamB: 'Lads', result: 'Lads won by 12 runs', momId: 3, capacity: 16,
};

let id = 1;
const row = (playerId: number, name: string, team: string, over: Partial<MatchPlayerStats> = {}): MatchPlayerStats => ({
  id: id++, player: { id: playerId, name }, match, teamName: team,
  runs: 0, runsConceded: 0, wickets: 0, oversBowled: 0, contributions: 0, ...over,
});

const stats = [
  row(1, 'Ali', 'Dads', { runs: 30, wickets: 2, runsConceded: 20, oversBowled: 2, contributions: 4 }),
  row(2, 'Bob', 'Dads', { runs: 12, wickets: 0 }),
  row(3, 'Cat', 'Lads', { runs: 41, wickets: 2, runsConceded: 10, oversBowled: 2, contributions: 7 }),
  row(4, 'Dan', 'Lads', { runs: 41 }),
];
const players = stats.map((s) => s.player);

const moment = (body: string, player: { id: number; name: string } | null = null): Post => ({
  id: id++, authorName: 'Sam', guest: false, body, player, createdAt: '2026-11-08T12:00:00', mine: false,
});

describe('buildMatchReport', () => {
  it('leads with the winner and pulls out the result', () => {
    const r = buildMatchReport(match, stats, players, []);
    expect(r.headline).toBe('Lads beat Dads');
    expect(r.scoreline).toBe('Lads won by 12 runs');
    expect(r.dateline).toBe('INSPORTZ · PITCH 2 · SUN 8 NOV');
  });

  it('names top scorers per side, sharing a tie', () => {
    const r = buildMatchReport(match, stats, players, []);
    expect(r.lines).toContain('Dads: Ali top-scored with 30.');
    expect(r.lines).toContain('Lads: Cat and Dan top-scored with 41.');
  });

  it('breaks a tie on wickets by economy', () => {
    const r = buildMatchReport(match, stats, players, []);
    expect(r.lines).toContain('Best with the ball: Cat, 2 for 10 off 2.0 overs.');
  });

  it('adds the top contributor, man of the match and up to three moments', () => {
    const r = buildMatchReport(match, stats, players, [
      moment('One-handed catch', { id: 1, name: 'Ali' }),
      moment('Six onto the roof'),
      moment('Run out from the boundary'),
      moment('Fourth moment is left out'),
    ]);
    expect(r.lines).toContain('Most contributions: Cat (7).');
    expect(r.lines).toContain('Man of the match: Cat.');
    expect(r.text).toContain('• One-handed catch (Ali)');
    expect(r.text).toContain('• Run out from the boundary');
    expect(r.text).not.toContain('Fourth moment');
    expect(r.moments).toEqual(['One-handed catch (Ali)', 'Six onto the roof', 'Run out from the boundary']);
    expect(r.text.startsWith('🏏 *Lads beat Dads*')).toBe(true);
  });

  it('copes with no result, no stats and no team names', () => {
    const bare: Match = { ...match, teamA: null, teamB: null, result: null, momId: null, pitch: null };
    const r = buildMatchReport(bare, [], [], []);
    expect(r.headline).toBe('Team A v Team B');
    expect(r.scoreline).toBeNull();
    expect(r.lines).toEqual([]);
    expect(reportDateline(bare)).toBe('INSPORTZ · SUN 8 NOV');
  });

  it('uses the result text as the headline when it names neither side', () => {
    const r = buildMatchReport({ ...match, result: 'Match tied' }, stats, players, []);
    expect(r.headline).toBe('Match tied');
    expect(r.text).not.toContain('\n\nMatch tied');
  });
});
