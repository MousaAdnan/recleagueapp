export interface Player {
  id: number;
  name: string;
}

export interface Match {
  id: number;
  startTime: string; // ISO datetime
  location: string;
  pitch: number | null;
  teamA: string | null;
  teamB: string | null;
  result: string | null;
  momId: number | null;
  capacity: number;     // confirmed spots; later signups are waitlisted
}

export interface MatchPlayerStats {
  id: number;
  player: Player;
  match: Match;
  teamName: string | null;
  runs: number | null;
  runsConceded: number | null;
  wickets: number | null;
  oversBowled: number | null;
  contributions: number | null;
}

export type SignupStatus = 'CONFIRMED' | 'WAITLISTED';

export interface MatchSignup {
  id: number;
  player: Player;
  signedUpAt: string;
  status: SignupStatus;
  waitlistPosition: number | null;  // 1-based, only for WAITLISTED
  promotedAt: string | null;        // set when the player came off the waitlist
}

export interface WithdrawalResult {
  removed: MatchSignup;
  promoted: MatchSignup[];
}

/** Published teams for a match, in listed order. Both empty when none are published. */
export interface TeamSheet {
  teamA: Player[];
  teamB: Player[];
}

export interface FairTeamResult {
  teamA: Player[];
  teamB: Player[];
  teamAScore: number;
  teamBScore: number;
}

export type PostKind = 'comments' | 'moments';

/** A comment or memorable moment. `mine` is the server's view (members); guests also keep tokens locally. */
export interface Post {
  id: number;
  authorName: string;
  guest: boolean;
  body: string;
  player: Player | null;
  createdAt: string;
  mine: boolean;
}

// Aggregated across all matches for the leaderboard
export interface PlayerAggregate {
  player: Player;
  matches: number;
  totalRuns: number;
  totalWickets: number;
  totalRunsConceded: number;
  totalOversBowled: number;
  totalContributions: number;
  economy: number | null;
  wins: number;
  decided: number;          // matches with a winner where the player's side is known
  winPct: number | null;    // wins / decided, 0-100; null when nothing decided
  runsPerGame: number;
  wicketsPerGame: number;
  contributionsPerGame: number;
}

// ── Scorecard scanning ─────────────────────────────────────────────────────

export type NameMatch = 'EXACT' | 'FUZZY' | 'NONE';
export type CardSide = 'HOME' | 'AWAY';

export interface ParsedScorecardRow {
  playerName: string;            // as printed on the card
  playerId: number | null;       // resolved roster player, if we found one
  matchedName: string | null;
  matchType: NameMatch;
  side: CardSide | null;
  runs: number | null;
  wickets: number | null;
  runsConceded: number | null;
  oversBowled: number | null;
  contributions: number | null;
  confidence: string | null;     // HIGH | MEDIUM | LOW
}

export interface ParsedScorecard {
  matchDateTime: string | null;
  homeTotal: number | null;
  awayTotal: number | null;
  homeSkins: number | null;
  awaySkins: number | null;
  winningSide: CardSide | 'TIE' | null;
  summaryTruncated: boolean;
  warnings: string[];
  rows: ParsedScorecardRow[];
}

// ── Organizer usage metrics ────────────────────────────────────────────────

export interface UsageMetrics {
  from: string;
  to: string;
  trackingSince: string | null;
  players: { total: number; active: number };
  matches: { inRange: number; withSignups: number; withStats: number };
  signups: { total: number; confirmed: number; waitlisted: number; averagePerMatch: number };
  activity: {
    signups: number;
    selfServiceSignups: number;
    organizerSignups: number;
    waitlistJoins: number;
    autoPromotions: number;
    withdrawals: number;
    selfServiceWithdrawals: number;
    teamsGenerated: number;
    scorecardsScanned: number;
    statsSaves: number;
  };
}
