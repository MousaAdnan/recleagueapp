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

export interface MatchSignup {
  id: number;
  player: Player;
  signedUpAt: string;
}

export interface FairTeamResult {
  teamA: Player[];
  teamB: Player[];
  teamAScore: number;
  teamBScore: number;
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
