import type { Match, MatchSignup } from './types';

// Plain-text summaries for pasting into the league's WhatsApp group. WhatsApp renders
// *bold*, so headings use it.

function when(match: Match): string {
  const d = new Date(match.startTime);
  const date = d.toLocaleDateString('en-AU', { weekday: 'short', day: 'numeric', month: 'short' });
  const time = d.toLocaleTimeString('en-AU', { hour: 'numeric', minute: '2-digit' });
  const where = match.location ? ` · ${match.location}${match.pitch != null ? ` (Pitch ${match.pitch})` : ''}` : '';
  return `${date}, ${time}${where}`;
}

export function signupMessage(match: Match, signups: MatchSignup[], link: string): string {
  const confirmed = signups.filter((s) => s.status === 'CONFIRMED');
  const waitlist = signups.filter((s) => s.status === 'WAITLISTED');
  const open = match.capacity - confirmed.length;

  const lines = [
    `🏏 *Dads v Lads* — ${when(match)}`,
    '',
    `*Confirmed (${confirmed.length}/${match.capacity})*`,
    ...confirmed.map((s, i) => `${i + 1}. ${s.player.name}`),
  ];
  if (confirmed.length === 0) lines.push('No one yet');
  if (waitlist.length > 0) {
    lines.push('', '*Waitlist*', ...waitlist.map((s) => `W${s.waitlistPosition}. ${s.player.name}`));
  }
  lines.push('', open > 0 ? `${open} spot${open === 1 ? '' : 's'} left — sign up: ${link}` : `Full — join the waitlist: ${link}`);
  return lines.join('\n');
}

export function teamsMessage(match: Match, teams: { teamA: { name: string }[]; teamB: { name: string }[] }): string {
  const block = (name: string, players: { name: string }[]) =>
    [`*${name}*`, ...players.map((p, i) => `${i + 1}. ${p.name}`)];
  return [
    `🏏 *Teams* — ${when(match)}`,
    '',
    ...block(match.teamA || 'Team A', teams.teamA),
    '',
    ...block(match.teamB || 'Team B', teams.teamB),
  ].join('\n');
}

export function whatsappLink(text: string): string {
  return `https://wa.me/?text=${encodeURIComponent(text)}`;
}

/** Clipboard API where allowed, with a fallback for older mobile browsers. */
export async function copyText(text: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    const area = document.createElement('textarea');
    area.value = text;
    area.style.position = 'fixed';
    area.style.opacity = '0';
    document.body.appendChild(area);
    area.select();
    const ok = document.execCommand('copy');
    area.remove();
    return ok;
  }
}
