import { useState } from 'react';
import type { MatchPlayerStats } from '../types';
import { deleteStatRow, updateStatRow, type StatValues } from '../api';
import { formatOvers } from '../utils';
import { Button, Notice, Panel } from './ui';

type NumKey = 'runs' | 'wickets' | 'runsConceded' | 'oversBowled' | 'contributions';

const COLS: { key: NumKey; label: string; step?: string }[] = [
  { key: 'runs', label: 'Runs' },
  { key: 'wickets', label: 'Wkts' },
  { key: 'runsConceded', label: 'RC' },
  { key: 'oversBowled', label: 'Overs', step: '0.1' },
  { key: 'contributions', label: 'Pts' },
];

function Cell({ value, overs }: { value: number | null | undefined; overs?: boolean }) {
  if (value == null) return <span className="text-ghost">—</span>;
  return <span>{overs ? formatOvers(value) : value}</span>;
}

const toDraft = (s: MatchPlayerStats): Record<NumKey, string> => ({
  runs: s.runs?.toString() ?? '',
  wickets: s.wickets?.toString() ?? '',
  runsConceded: s.runsConceded?.toString() ?? '',
  oversBowled: s.oversBowled?.toString() ?? '',
  contributions: s.contributions?.toString() ?? '',
});

/**
 * One side's batting and bowling lines. Organisers correct a row in place, the way you'd
 * correct the book: same row, figures become fields, Save or Cancel.
 */
export default function TeamStatsTable({
  label,
  rows,
  isOrganizer = false,
  onChanged,
  onRemoved,
}: {
  label: string;
  rows: MatchPlayerStats[];
  isOrganizer?: boolean;
  onChanged?: (row: MatchPlayerStats) => void;
  onRemoved?: (id: number) => void;
}) {
  const [editing, setEditing] = useState<number | null>(null);
  const [draft, setDraft] = useState<Record<NumKey, string>>(
    { runs: '', wickets: '', runsConceded: '', oversBowled: '', contributions: '' },
  );
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function start(s: MatchPlayerStats) {
    setEditing(s.id);
    setDraft(toDraft(s));
    setError(null);
  }

  async function save(s: MatchPlayerStats) {
    setBusy(true);
    setError(null);
    const num = (v: string) => (v.trim() === '' ? null : Number(v));
    const values: StatValues = {
      teamName: s.teamName,
      runs: num(draft.runs),
      wickets: num(draft.wickets),
      runsConceded: num(draft.runsConceded),
      oversBowled: num(draft.oversBowled),
      contributions: num(draft.contributions),
    };
    try {
      const updated = await updateStatRow(s.id, values);
      onChanged?.(updated);
      setEditing(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not save');
    } finally {
      setBusy(false);
    }
  }

  async function remove(s: MatchPlayerStats) {
    if (!window.confirm(`Strike ${s.player.name}'s line from this match?`)) return;
    setBusy(true);
    setError(null);
    try {
      await deleteStatRow(s.id);
      onRemoved?.(s.id);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not remove');
    } finally {
      setBusy(false);
    }
  }

  return (
    <Panel title={label}>
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b border-cream-3">
              <th className="px-5 py-2.5 text-left font-scoreboard text-[11px] tracking-[0.2em] text-muted">Player</th>
              {COLS.map((c) => (
                <th key={c.key} className="px-3 sm:px-5 py-2.5 text-right font-scoreboard text-[11px] tracking-[0.2em] text-muted">
                  {c.label}
                </th>
              ))}
              {isOrganizer && <th className="px-5 py-2.5"><span className="sr-only">Corrections</span></th>}
            </tr>
          </thead>
          <tbody>
            {rows.map((s) => {
              const open = editing === s.id;
              return (
                <tr key={s.id} className={`border-b border-cream-3 last:border-b-0 ${open ? 'bg-notice-bg' : 'hover:bg-cream'}`}>
                  <td className="px-5 py-3 font-semibold text-ink whitespace-nowrap">{s.player.name}</td>
                  {COLS.map((c) => (
                    <td key={c.key} className="px-3 sm:px-5 py-1.5 text-right tabular-nums text-ink-soft">
                      {open ? (
                        <input
                          type="number"
                          min={c.key === 'contributions' ? undefined : 0}
                          step={c.step ?? '1'}
                          inputMode={c.step ? 'decimal' : 'numeric'}
                          aria-label={`${c.label} for ${s.player.name}`}
                          className="w-11 sm:w-14 bg-white border border-rule border-b-2 border-b-ink px-1.5 py-1 text-right font-scoreboard text-[15px] focus:border-b-orange"
                          value={draft[c.key]}
                          onChange={(e) => setDraft((d) => ({ ...d, [c.key]: e.target.value }))}
                          onKeyDown={(e) => { if (e.key === 'Enter') save(s); if (e.key === 'Escape') setEditing(null); }}
                        />
                      ) : (
                        <span className="inline-block py-1.5"><Cell value={s[c.key]} overs={c.key === 'oversBowled'} /></span>
                      )}
                    </td>
                  ))}
                  {isOrganizer && (
                    <td className="px-5 py-1.5">
                      <div className="flex justify-end gap-3 whitespace-nowrap">
                        {open ? (
                          <>
                            <Button variant="text" onClick={() => save(s)} disabled={busy}>Save</Button>
                            <Button variant="text" onClick={() => setEditing(null)} disabled={busy}>Cancel</Button>
                          </>
                        ) : (
                          <>
                            <Button variant="text" onClick={() => start(s)} disabled={busy || editing != null}>Edit</Button>
                            <Button variant="text-danger" onClick={() => remove(s)} disabled={busy || editing != null}>Remove</Button>
                          </>
                        )}
                      </div>
                    </td>
                  )}
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      {error && <Notice kind="error" className="m-4">{error}</Notice>}
    </Panel>
  );
}
