import type { Match, MatchPlayerStats, Player, Post } from './types';
import { computeEconomy, formatOvers, getWinner } from './utils';

// A match report written from the scorebook: no AI, just the numbers put into sentences.

export interface MatchReport {
  headline: string;
  /** "INSPORTZ · PITCH 2 · SUN 8 NOV" */
  dateline: string;
  /** The result, pulled out like a scoreline. */
  scoreline: string | null;
  lines: string[];
  /** Up to three memorable moments, "(player)" appended when tagged. */
  moments: string[];
  /** Plain text for WhatsApp (*bold* headings). */
  text: string;
}

const norm = (s: string | null | undefined) => (s ?? '').trim().toLowerCase();

function names(rows: MatchPlayerStats[]): string {
  const n = rows.map((r) => r.player.name);
  return n.length <= 1 ? n.join('') : `${n.slice(0, -1).join(', ')} and ${n[n.length - 1]}`;
}

/** Everyone tied on the best value of `pick` (higher is better), if it's above zero. */
function leaders(rows: MatchPlayerStats[], pick: (r: MatchPlayerStats) => number): MatchPlayerStats[] {
  const best = Math.max(0, ...rows.map(pick));
  return best > 0 ? rows.filter((r) => pick(r) === best) : [];
}

export function reportDateline(match: Match): string {
  const d = new Date(match.startTime);
  const day = d.toLocaleDateString('en-AU', { weekday: 'short', day: 'numeric', month: 'short' }).replace(/,/g, '');
  return [match.location, match.pitch != null ? `Pitch ${match.pitch}` : null, day]
    .filter(Boolean)
    .join(' · ')
    .toUpperCase();
}

export function buildMatchReport(
  match: Match,
  stats: MatchPlayerStats[],
  players: Player[],
  moments: Post[],
): MatchReport {
  const a = match.teamA?.trim() || 'Team A';
  const b = match.teamB?.trim() || 'Team B';
  const winner = getWinner(match);
  const loser = winner == null ? null : norm(winner) === norm(a) ? b : a;
  const headline = winner && loser ? `${winner} beat ${loser}` : match.result?.trim() || `${a} v ${b}`;
  const scoreline = match.result?.trim() || null;
  const lines: string[] = [];

  // Top scorer on each side.
  for (const team of [a, b]) {
    const side = stats.filter((s) => norm(s.teamName) === norm(team));
    const top = leaders(side, (r) => r.runs ?? 0);
    if (top.length > 0) {
      lines.push(`${team}: ${names(top)} top-scored with ${top[0].runs}.`);
    }
  }

  // Best bowling: most wickets, then the cheaper economy.
  const bowlers = stats
    .filter((s) => (s.wickets ?? 0) > 0)
    .map((s) => ({ s, eco: computeEconomy(s.runsConceded ?? 0, s.oversBowled ?? 0) }))
    .sort((x, y) => (y.s.wickets ?? 0) - (x.s.wickets ?? 0) || (x.eco ?? Infinity) - (y.eco ?? Infinity));
  if (bowlers.length > 0) {
    const { s } = bowlers[0];
    const figures = `${s.wickets} for ${s.runsConceded ?? 0}`;
    const overs = s.oversBowled ? ` off ${formatOvers(s.oversBowled)} overs` : '';
    lines.push(`Best with the ball: ${s.player.name}, ${figures}${overs}.`);
  }

  const contributors = leaders(stats, (r) => r.contributions ?? 0);
  if (contributors.length > 0) {
    lines.push(`Most contributions: ${names(contributors)} (${contributors[0].contributions}).`);
  }

  const mom = match.momId != null ? players.find((p) => p.id === match.momId) : undefined;
  if (mom) lines.push(`Man of the match: ${mom.name}.`);

  const picked = moments.slice(0, 3).map((m) => (m.player ? `${m.body} (${m.player.name})` : m.body));

  const dateline = reportDateline(match);
  const text = [
    `🏏 *${headline}*`,
    dateline,
    ...(scoreline && scoreline !== headline ? ['', scoreline] : []),
    ...(lines.length ? ['', ...lines] : []),
    ...(picked.length ? ['', '*Moments*', ...picked.map((m) => `• ${m}`)] : []),
  ].join('\n');

  return { headline, dateline, scoreline, lines, moments: picked, text };
}
