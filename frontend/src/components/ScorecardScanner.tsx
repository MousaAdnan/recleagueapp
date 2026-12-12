import { useRef, useState } from 'react';
import PlayerCombobox from './PlayerCombobox';
import type { CardSide, Match, MatchPlayerStats, ParsedScorecard, ParsedScorecardRow, Player } from '../types';
import { createStatsBulk, parseScorecard } from '../api';

interface Props {
  match: Match;
  players: Player[];
  hasExistingStats: boolean;
  onPlayersChange: (players: Player[]) => void;
  /** `replaced` is true when these rows replaced the match's previous stats. */
  onSaved: (stats: MatchPlayerStats[], replaced: boolean) => void;
}

/** A row being reviewed: the card's reading, plus whatever the user has corrected. */
interface DraftRow extends ParsedScorecardRow {
  key: string;
  include: boolean;
}

const GOLD  = 'var(--gold)';
const GREEN = 'var(--pitch-dark)';
const CREAM = 'var(--cream)';
const ORANGE = 'var(--orange)';

function toDraft(rows: ParsedScorecardRow[]): DraftRow[] {
  return rows.map((r, i) => ({
    ...r,
    key: `${r.playerName}-${r.side}-${i}`,
    // Rows we couldn't link to a player still need one picked before they can save.
    include: true,
  }));
}

/** Empty string clears the value; anything unparseable leaves the previous value alone. */
function parseNum(raw: string, decimal = false): number | null | undefined {
  const t = raw.trim();
  if (t === '') return null;
  const n = decimal ? Number(t) : parseInt(t, 10);
  return Number.isNaN(n) ? undefined : n;
}

function confidenceStyle(confidence: string | null) {
  switch ((confidence ?? '').toUpperCase()) {
    case 'LOW':    return { label: 'Low',    color: 'var(--error-ink)', bg: 'var(--error-bg)', border: 'var(--error-rule)' };
    case 'MEDIUM': return { label: 'Medium', color: 'var(--notice-ink)', bg: 'var(--notice-bg)', border: 'var(--notice-rule)' };
    case 'HIGH':   return { label: 'High',   color: 'var(--success-ink)', bg: 'var(--success-bg)', border: 'var(--success-rule)' };
    default:       return null;
  }
}

export default function ScorecardScanner({
  match, players, hasExistingStats, onPlayersChange, onSaved,
}: Props) {
  const [card,     setCard]     = useState<ParsedScorecard | null>(null);
  const [rows,     setRows]     = useState<DraftRow[]>([]);
  const [homeTeam, setHomeTeam] = useState<'A' | 'B'>('A');
  const [replace,  setReplace]  = useState(false);
  const [scanning, setScanning] = useState(false);
  const [saving,   setSaving]   = useState(false);
  const [error,    setError]    = useState<string | null>(null);
  const [dragging, setDragging] = useState(false);
  const [preview,  setPreview]  = useState<string | null>(null);

  const fileRef = useRef<HTMLInputElement>(null);

  const teamA = match.teamA ?? 'Team A';
  const teamB = match.teamB ?? 'Team B';
  const teamFor = (side: CardSide | null) =>
    side === 'HOME' ? (homeTeam === 'A' ? teamA : teamB)
  : side === 'AWAY' ? (homeTeam === 'A' ? teamB : teamA)
  : '';

  async function handleFile(file: File) {
    setError(null);
    setScanning(true);
    setPreview(URL.createObjectURL(file));
    try {
      const parsed = await parseScorecard(file);
      setCard(parsed);
      setRows(toDraft(parsed.rows));
      setReplace(hasExistingStats);
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Could not read that scorecard.');
      setPreview(null);
    } finally {
      setScanning(false);
    }
  }

  function update(key: string, patch: Partial<DraftRow>) {
    setRows((current) => current.map((r) => (r.key === key ? { ...r, ...patch } : r)));
  }

  function reset() {
    setCard(null);
    setRows([]);
    setPreview(null);
    setError(null);
    if (fileRef.current) fileRef.current.value = '';
  }

  const included   = rows.filter((r) => r.include);
  const unassigned = included.filter((r) => !r.playerId);
  const canSave    = included.length > 0 && unassigned.length === 0 && !saving;

  async function handleSave() {
    if (!canSave) return;
    setSaving(true);
    setError(null);
    try {
      const saved = await createStatsBulk({
        matchId: match.id,
        replaceExisting: replace,
        rows: included.map((r) => ({
          playerId: r.playerId!,
          matchId: match.id,
          teamName: teamFor(r.side),
          runs: r.runs,
          runsConceded: r.runsConceded,
          wickets: r.wickets,
          oversBowled: r.oversBowled,
          contributions: r.contributions,
        })),
      });
      onSaved(saved, replace);
      reset();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Failed to save the scorecard.');
    } finally {
      setSaving(false);
    }
  }

  // ── Drop zone ────────────────────────────────────────────────────────────

  if (!card) {
    return (
      <section style={{ background: 'white', border: '1px solid var(--border)', overflow: 'hidden' }}>
        <div
          className="px-5 py-3 flex items-center gap-2"
          style={{ borderBottom: '2px solid var(--text-dark)', background: CREAM }}
        >
          <span className="block" style={{ width: 3, height: 16, background: GOLD, flexShrink: 0 }} />
          <h3 className="font-scoreboard text-[13px] tracking-[0.2em]" style={{ color: 'var(--text-dark)' }}>
            Scan Scorecard
          </h3>
        </div>

        <div className="p-5">
          <label
            onDragOver={(e) => { e.preventDefault(); setDragging(true); }}
            onDragLeave={() => setDragging(false)}
            onDrop={(e) => {
              e.preventDefault();
              setDragging(false);
              const file = e.dataTransfer.files?.[0];
              if (file) handleFile(file);
            }}
            className="flex flex-col items-center justify-center text-center cursor-pointer transition-all"
            style={{
              padding: '40px 20px',
              border: `2px dashed ${dragging ? ORANGE : 'var(--text-ghost)'}`,
              background: dragging ? 'rgba(255,78,0,0.04)' : CREAM,
              opacity: scanning ? 0.7 : 1,
            }}
          >
            <input
              ref={fileRef}
              type="file"
              accept="image/jpeg,image/png,image/webp,image/gif"
              capture="environment"
              className="hidden"
              disabled={scanning}
              onChange={(e) => {
                const file = e.target.files?.[0];
                if (file) handleFile(file);
              }}
            />

            {/* Cricket ball — spins while the card is being read. */}
            <svg
              width="46" height="46" viewBox="0 0 46 46"
              style={{ animation: scanning ? 'seamSpin 1.2s ease-in-out infinite' : 'none', marginBottom: 14 }}
            >
              <circle cx="23" cy="23" r="21" style={{ fill: 'var(--ball-red)', stroke: GREEN }} strokeWidth="1.5" />
              <path d="M11 6 Q17 23 11 40" fill="none" stroke={CREAM} strokeWidth="1.5" strokeDasharray="3 3" />
              <path d="M35 6 Q29 23 35 40" fill="none" stroke={CREAM} strokeWidth="1.5" strokeDasharray="3 3" />
            </svg>

            <p className="font-scoreboard text-[15px] tracking-[0.15em]" style={{ color: 'var(--text-dark)' }}>
              {scanning ? 'Reading the card…' : 'Drop a photo of the scorecard'}
            </p>
            <p className="text-[12px] mt-1.5" style={{ color: 'var(--text-muted)' }}>
              {scanning
                ? 'This takes a few seconds — the numbers get checked as they are read.'
                : 'or tap to choose one. Every row is yours to review before anything saves.'}
            </p>
          </label>

          {error && (
            <div className="mt-4 px-4 py-3 text-sm"
                 style={{ border: '1px solid var(--error-rule)', background: 'var(--error-bg)', color: 'var(--error-ink)' }}>
              {error}
            </div>
          )}
        </div>
      </section>
    );
  }

  // ── Review table ─────────────────────────────────────────────────────────

  const sides: CardSide[] = ['HOME', 'AWAY'];

  return (
    <section style={{ background: 'white', border: '1px solid var(--border)', overflow: 'hidden' }}>
      <div
        className="px-5 py-3 flex items-center justify-between gap-2 flex-wrap"
        style={{ borderBottom: '2px solid var(--text-dark)', background: CREAM }}
      >
        <div className="flex items-center gap-2">
          <span className="block" style={{ width: 3, height: 16, background: GOLD, flexShrink: 0 }} />
          <h3 className="font-scoreboard text-[13px] tracking-[0.2em]" style={{ color: 'var(--text-dark)' }}>
            Review Scan
          </h3>
        </div>
        <button
          onClick={reset}
          className="font-scoreboard text-[11px] tracking-[0.2em] transition-colors"
          style={{ color: 'var(--text-muted)' }}
          onMouseEnter={(e) => (e.currentTarget.style.color = ORANGE)}
          onMouseLeave={(e) => (e.currentTarget.style.color = 'var(--text-muted)')}
        >
          Start Over
        </button>
      </div>

      {/* What the card said at a glance */}
      <div className="px-5 py-4 flex flex-wrap items-center gap-x-6 gap-y-2"
           style={{ background: GREEN, borderBottom: '1px solid rgba(201,168,76,0.2)' }}>
        {card.matchDateTime && (
          <span className="font-scoreboard text-[13px] tracking-wide" style={{ color: 'rgba(255,255,255,0.45)' }}>
            {card.matchDateTime}
          </span>
        )}
        {card.homeTotal != null && card.awayTotal != null && (
          <span className="font-scoreboard text-[15px] tracking-wide" style={{ color: GOLD }}>
            {card.homeTotal}
            {card.homeSkins != null && <span className="text-[11px]"> ({card.homeSkins})</span>}
            <span style={{ color: ORANGE }} className="mx-2">vs</span>
            {card.awayTotal}
            {card.awaySkins != null && <span className="text-[11px]"> ({card.awaySkins})</span>}
          </span>
        )}
        {card.winningSide && card.winningSide !== 'TIE' && (
          <span className="font-scoreboard text-[13px] tracking-[0.2em]" style={{ color: 'white' }}>
            ★ {teamFor(card.winningSide)} won
          </span>
        )}
      </div>

      {/* Anything the model wasn't sure about */}
      {card.warnings.length > 0 && (
        <ul className="px-5 py-3 space-y-1.5" style={{ background: 'var(--notice-bg)', borderBottom: '1px solid var(--notice-rule)' }}>
          {card.warnings.map((w, i) => (
            <li key={i} className="text-[12px] flex gap-2" style={{ color: 'var(--notice-ink)' }}>
              <span aria-hidden>▲</span><span>{w}</span>
            </li>
          ))}
        </ul>
      )}

      {/* Which team batted at home */}
      <div className="px-5 py-3 flex flex-wrap items-center gap-3"
           style={{ borderBottom: '1px solid var(--cream-3)' }}>
        <span className="font-scoreboard text-[11px] tracking-[0.2em]" style={{ color: 'var(--text-muted)' }}>
          Home Team Is
        </span>
        {(['A', 'B'] as const).map((which) => (
          <button
            key={which}
            onClick={() => setHomeTeam(which)}
            className="px-3 py-1.5 text-[12px] font-semibold transition-colors"
            style={{
              border: `1px solid ${homeTeam === which ? GREEN : 'var(--border)'}`,
              background: homeTeam === which ? GREEN : 'white',
              color: homeTeam === which ? 'white' : 'var(--ink-soft)',
            }}
          >
            {which === 'A' ? teamA : teamB}
          </button>
        ))}
      </div>

      {sides.map((side) => {
        const sideRows = rows.filter((r) => r.side === side);
        if (sideRows.length === 0) return null;
        return (
          <div key={side}>
            <div className="px-5 py-2 font-scoreboard text-[11px] tracking-[0.2em]"
                 style={{ background: CREAM, color: 'var(--text-muted)', borderBottom: '1px solid var(--cream-3)' }}>
              {teamFor(side) || side}
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-sm" style={{ minWidth: 720 }}>
                <thead>
                  <tr style={{ borderBottom: '1px solid var(--cream-3)' }}>
                    {['', 'Card', 'Player', 'Runs', 'Wkts', 'RC', 'Overs', 'Pts', ''].map((h, i) => (
                      <th key={i}
                          className={`px-3 py-2 font-scoreboard text-[11px] tracking-[0.2em] ${i > 2 && i < 8 ? 'text-right' : 'text-left'}`}
                          style={{ color: 'var(--text-muted)' }}>
                        {h}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {sideRows.map((r) => {
                    const conf = confidenceStyle(r.confidence);
                    const needsPlayer = r.include && !r.playerId;
                    return (
                      <tr key={r.key}
                          style={{
                            borderBottom: '1px solid var(--cream-3)',
                            background: !r.include ? 'var(--cream)' : needsPlayer ? 'var(--error-bg)' : undefined,
                            opacity: r.include ? 1 : 0.5,
                          }}>
                        <td className="px-3 py-2">
                          <input
                            type="checkbox"
                            checked={r.include}
                            onChange={(e) => update(r.key, { include: e.target.checked })}
                            aria-label={`Include ${r.playerName}`}
                            style={{ accentColor: ORANGE }}
                          />
                        </td>
                        <td className="px-3 py-2 whitespace-nowrap">
                          <span className="font-semibold" style={{ color: 'var(--text-dark)' }}>{r.playerName}</span>
                          {r.matchType === 'FUZZY' && (
                            <span className="ml-2 text-[10px] px-1.5 py-0.5"
                                  style={{ background: 'var(--notice-bg)', border: '1px solid var(--notice-rule)', color: 'var(--notice-ink)' }}>
                              guessed
                            </span>
                          )}
                          {r.matchType === 'NONE' && (
                            <span className="ml-2 text-[10px] px-1.5 py-0.5"
                                  style={{ background: 'var(--error-bg)', border: '1px solid var(--error-rule)', color: 'var(--error-ink)' }}>
                              new
                            </span>
                          )}
                        </td>
                        <td className="px-3 py-2" style={{ minWidth: 190 }}>
                          <PlayerCombobox
                            players={players}
                            value={r.playerId ?? 0}
                            onChange={(playerId) => update(r.key, { playerId })}
                            onNewPlayer={(p) => {
                              onPlayersChange([...players, p]);
                              update(r.key, { playerId: p.id, matchedName: p.name });
                            }}
                          />
                        </td>
                        {([
                          ['runs',          r.runs,          false],
                          ['wickets',       r.wickets,       false],
                          ['runsConceded',  r.runsConceded,  false],
                          ['oversBowled',   r.oversBowled,   true ],
                          ['contributions', r.contributions, false],
                        ] as const).map(([field, value, decimal]) => (
                          <td key={field} className="px-3 py-2 text-right">
                            <input
                              type="number"
                              step={decimal ? '0.1' : '1'}
                              value={value ?? ''}
                              placeholder="—"
                              onChange={(e) => {
                                const next = parseNum(e.target.value, decimal);
                                if (next !== undefined) update(r.key, { [field]: next });
                              }}
                              className="w-16 px-2 py-1 text-right tabular-nums"
                              style={{ border: '1px solid var(--border)', background: 'white', color: 'var(--ink-soft)' }}
                            />
                          </td>
                        ))}
                        <td className="px-3 py-2">
                          {conf && (
                            <span className="text-[10px] px-1.5 py-0.5 whitespace-nowrap"
                                  style={{ background: conf.bg, border: `1px solid ${conf.border}`, color: conf.color }}>
                              {conf.label}
                            </span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        );
      })}

      {/* Save */}
      <div className="px-5 py-4 flex flex-wrap items-center justify-between gap-3"
           style={{ borderTop: '2px solid var(--text-dark)', background: CREAM }}>
        <div className="flex flex-col gap-1.5">
          {hasExistingStats && (
            <label className="flex items-center gap-2 text-[12px]" style={{ color: 'var(--ink-soft)' }}>
              <input
                type="checkbox"
                checked={replace}
                onChange={(e) => setReplace(e.target.checked)}
                style={{ accentColor: ORANGE }}
              />
              Replace the {`match's`} existing stats instead of adding to them
            </label>
          )}
          {unassigned.length > 0 && (
            <span className="text-[12px]" style={{ color: 'var(--error-ink)' }}>
              Pick a player for {unassigned.length} highlighted {unassigned.length === 1 ? 'row' : 'rows'} first.
            </span>
          )}
        </div>

        <button
          onClick={handleSave}
          disabled={!canSave}
          className="px-6 py-2.5 font-scoreboard text-[13px] tracking-[0.2em] transition-colors"
          style={{
            background: canSave ? ORANGE : 'var(--border)',
            color: canSave ? 'white' : 'var(--text-muted)',
            cursor: canSave ? 'pointer' : 'not-allowed',
          }}
        >
          {saving ? 'Saving…' : `Save ${included.length} ${included.length === 1 ? 'Row' : 'Rows'}`}
        </button>
      </div>

      {error && (
        <div className="px-5 py-3 text-sm"
             style={{ borderTop: '1px solid var(--error-rule)', background: 'var(--error-bg)', color: 'var(--error-ink)' }}>
          {error}
        </div>
      )}

      {preview && (
        <details className="px-5 py-3" style={{ borderTop: '1px solid var(--cream-3)' }}>
          <summary className="font-scoreboard text-[11px] tracking-[0.2em] cursor-pointer"
                   style={{ color: 'var(--text-muted)' }}>
            Show The Photo
          </summary>
          <img src={preview} alt="Uploaded scorecard" className="mt-3 max-w-full" style={{ border: '1px solid var(--border)' }} />
        </details>
      )}
    </section>
  );
}
