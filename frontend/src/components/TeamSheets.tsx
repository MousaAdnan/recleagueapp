import { useState } from 'react';
import type { Match, TeamSheet } from '../types';
import { clearTeams } from '../api';
import { teamsMessage } from '../share';
import ShareButtons from './ShareButtons';
import { Button, Notice, Panel } from './ui';

/**
 * Published teams, pinned side by side like two team sheets on the pavilion board:
 * a gold rule on top, the side's name in italic, players numbered like a batting order.
 */
export default function TeamSheets({
  match,
  sheet,
  isOrganizer,
  onCleared,
}: {
  match: Match;
  sheet: TeamSheet;
  isOrganizer: boolean;
  onCleared: () => void;
}) {
  const [clearing, setClearing] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleClear() {
    if (!window.confirm('Take the published teams down?')) return;
    setClearing(true);
    setError(null);
    try {
      await clearTeams(match.id);
      onCleared();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to clear teams');
      setClearing(false);
    }
  }

  const sides = [
    { name: match.teamA || 'Team A', players: sheet.teamA },
    { name: match.teamB || 'Team B', players: sheet.teamB },
  ];

  return (
    <Panel
      title="Team Sheets"
      badge={isOrganizer && (
        <Button variant="text-danger" onClick={handleClear} disabled={clearing}>
          {clearing ? 'Clearing…' : 'Take down'}
        </Button>
      )}
    >
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-px bg-rule">
        {sides.map((side) => (
          <div key={side.name} className="bg-white">
            <div className="px-5 pt-4 pb-2 border-t-[3px] border-gold">
              <p className="font-scoreboard text-[11px] tracking-[0.25em] text-muted">
                {side.players.length} {side.players.length === 1 ? 'player' : 'players'}
              </p>
              <h4 className="font-display italic font-bold text-[24px] leading-tight text-ink truncate">
                {side.name}
              </h4>
            </div>
            <ol className="stagger-children">
              {side.players.map((p, i) => (
                <li key={p.id} className="flex items-baseline gap-3 px-5 py-2 border-t border-rule">
                  <span className="font-scoreboard text-[15px] text-gold w-5 text-right tabular-nums">{i + 1}</span>
                  <span className="text-[15px] text-ink">{p.name}</span>
                </li>
              ))}
            </ol>
          </div>
        ))}
      </div>
      <div className="px-5 py-3 border-t border-rule bg-cream">
        <ShareButtons text={teamsMessage(match, sheet)} label="Copy teams" />
      </div>
      {error && <Notice kind="error" className="m-4">{error}</Notice>}
    </Panel>
  );
}
