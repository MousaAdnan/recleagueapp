import { describe, expect, it } from 'vitest';
import { signupMessage, teamsMessage, whatsappLink } from './share';
import type { Match, MatchSignup } from './types';

const match: Match = {
  id: 7, startTime: '2026-12-01T10:00:00', location: 'Insportz', pitch: 2,
  teamA: null, teamB: null, result: null, momId: null, capacity: 3,
};

function signup(id: number, name: string, status: MatchSignup['status'], waitlistPosition: number | null = null): MatchSignup {
  return { id, player: { id, name }, signedUpAt: '2026-11-28T09:00:00', status, waitlistPosition, promotedAt: null };
}

describe('signupMessage', () => {
  it('lists confirmed players, the waitlist and the link', () => {
    const text = signupMessage(match, [
      signup(1, 'Ali', 'CONFIRMED'),
      signup(2, 'Bob', 'CONFIRMED'),
      signup(3, 'Cat', 'CONFIRMED'),
      signup(4, 'Dan', 'WAITLISTED', 1),
    ], 'https://league.example/match/7');

    expect(text).toContain('*Confirmed (3/3)*');
    expect(text).toContain('1. Ali\n2. Bob\n3. Cat');
    expect(text).toContain('*Waitlist*\nW1. Dan');
    expect(text).toContain('Full — join the waitlist: https://league.example/match/7');
    expect(text).toContain('Insportz (Pitch 2)');
  });

  it('counts open spots and handles an empty list', () => {
    expect(signupMessage(match, [], 'L')).toContain('No one yet');
    expect(signupMessage(match, [], 'L')).toContain('3 spots left');
    expect(signupMessage(match, [signup(1, 'Ali', 'CONFIRMED'), signup(2, 'Bob', 'CONFIRMED')], 'L'))
      .toContain('1 spot left');
  });

  it('leaves the waitlist section out when nobody is waiting', () => {
    expect(signupMessage(match, [signup(1, 'Ali', 'CONFIRMED')], 'L')).not.toContain('Waitlist');
  });
});

describe('teamsMessage', () => {
  it('uses the match team names when set, else Team A/B', () => {
    const teams = { teamA: [{ id: 1, name: 'Ali' }], teamB: [{ id: 2, name: 'Bob' }], teamAScore: 1, teamBScore: 1 };
    expect(teamsMessage(match, teams)).toContain('*Team A*\n1. Ali\n\n*Team B*\n1. Bob');
    expect(teamsMessage({ ...match, teamA: 'Dads', teamB: 'Lads' }, teams)).toContain('*Dads*\n1. Ali');
  });
});

describe('whatsappLink', () => {
  it('URL-encodes the message', () => {
    expect(whatsappLink('a b\n*c*&')).toBe('https://wa.me/?text=a%20b%0A*c*%26');
  });
});
