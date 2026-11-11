import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import type { Match, Player } from '../types';
import { fetchPlayers, createMatch, createStats, updateMatch } from '../api';
import CustomSelect from '../components/CustomSelect';
import PlayerCombobox from '../components/PlayerCombobox';
import OrganizerAccountPanel from '../components/OrganizerAccountPanel';
import UsagePanel from '../components/UsagePanel';
import MembersPanel from '../components/MembersPanel';
import RosterPanel from '../components/RosterPanel';

type MatchType = 'past' | 'upcoming' | null;
type Step = 'match' | 'stats' | 'result';

interface StatRow {
  playerId: number;
  teamName: string;
  runs: string;
  runsConceded: string;
  wickets: string;
  oversBowled: string;
  contributions: string;
}

function FieldGroup({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div>
      <label className="field-label">{label}</label>
      {children}
    </div>
  );
}

function TypeCard({
  title,
  subtitle,
  icon,
  onClick,
}: {
  title: string;
  subtitle: string;
  icon: string;
  onClick: () => void;
}) {
  const [hover, setHover] = useState(false);
  return (
    <button
      onClick={onClick}
      onMouseEnter={() => setHover(true)}
      onMouseLeave={() => setHover(false)}
      className="flex-1 text-left p-6 transition-all duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--orange)]"
      style={{
        border: `1px solid ${hover ? 'var(--gold)' : 'var(--border)'}`,
        borderBottom: `3px solid ${hover ? 'var(--gold)' : 'var(--text-dark)'}`,
        background: hover ? 'var(--cream)' : 'white',
      }}
    >
      <p className="font-scoreboard text-[28px] leading-none mb-3" style={{ color: 'var(--gold)' }}>{icon}</p>
      <p className="font-scoreboard text-[15px] tracking-[0.15em] mb-1" style={{ color: 'var(--text-dark)' }}>
        {title}
      </p>
      <p className="text-sm" style={{ color: 'var(--text-muted)' }}>
        {subtitle}
      </p>
    </button>
  );
}

export default function AdminPage() {
  const navigate = useNavigate();
  const [matchType,    setMatchType]    = useState<MatchType>(null);
  const [step,         setStep]         = useState<Step>('match');
  const [players,      setPlayers]      = useState<Player[]>([]);
  const [createdMatch, setCreatedMatch] = useState<Match | null>(null);
  const [submitting,   setSubmitting]   = useState(false);
  const [error,        setError]        = useState<string | null>(null);

  const [date,     setDate]     = useState('');
  const [time,     setTime]     = useState('10:00');
  const [location, setLocation] = useState('Insportz');
  const [pitch,    setPitch]    = useState('');
  const [teamA,    setTeamA]    = useState('');
  const [teamB,    setTeamB]    = useState('');
  const [capacity, setCapacity] = useState('16');

  const [rows,      setRows]      = useState<StatRow[]>([]);
  const [winner,    setWinner]    = useState('');
  const [winMargin, setWinMargin] = useState('');
  const [momId,     setMomId]     = useState('');

  useEffect(() => {
    fetchPlayers().then(setPlayers).catch(() => {});
  }, []);

  const STEPS: { key: Step; label: string; num: string }[] =
    matchType === 'upcoming'
      ? [{ key: 'match', label: 'Match Details', num: '01' }]
      : [
          { key: 'match',  label: 'Match Details', num: '01' },
          { key: 'stats',  label: 'Player Stats',  num: '02' },
          { key: 'result', label: 'Result & MOM',  num: '03' },
        ];

  const currentStepIdx = STEPS.findIndex((s) => s.key === step);

  function addPlayerRow() {
    setRows((r) => [...r, {
      playerId: 0, teamName: '', runs: '', runsConceded: '',
      wickets: '', oversBowled: '', contributions: '',
    }]);
  }

  function updateRow(i: number, field: keyof StatRow, value: string | number) {
    setRows((r) => r.map((row, idx) => idx === i ? { ...row, [field]: value } : row));
  }

  function removeRow(i: number) {
    setRows((r) => r.filter((_, idx) => idx !== i));
  }

  async function submitMatch() {
    if (!date) { setError('Date is required'); return; }
    setError(null);
    setSubmitting(true);
    try {
      const m = await createMatch({
        startTime: `${date}T${time}:00`,
        location:  location || 'Insportz',
        pitch:     pitch ? Number(pitch) : null,
        teamA:     teamA || null,
        teamB:     teamB || null,
        capacity:  capacity ? Number(capacity) : 16,
      });
      setCreatedMatch(m);
      if (matchType === 'upcoming') {
        navigate(`/match/${m.id}`);
      } else {
        setStep('stats');
      }
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Error');
    } finally {
      setSubmitting(false);
    }
  }

  async function submitStats() {
    if (!createdMatch) return;
    const valid = rows.filter((r) => r.playerId > 0);
    if (valid.length === 0) { setStep('result'); return; }
    setError(null);
    setSubmitting(true);
    try {
      for (const row of valid) {
        await createStats({
          playerId:      row.playerId,
          matchId:       createdMatch.id,
          teamName:      row.teamName,
          runs:          row.runs          ? Number(row.runs)          : null,
          runsConceded:  row.runsConceded  ? Number(row.runsConceded)  : null,
          wickets:       row.wickets       ? Number(row.wickets)       : null,
          oversBowled:   row.oversBowled   ? Number(row.oversBowled)   : null,
          contributions: row.contributions ? Number(row.contributions) : null,
        });
      }
      setStep('result');
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Error saving stats');
    } finally {
      setSubmitting(false);
    }
  }

  async function submitResult() {
    if (!createdMatch) return;
    setError(null);
    setSubmitting(true);
    try {
      const updates: Parameters<typeof updateMatch>[1] = {};
      if (winner) updates.result = winMargin ? `${winner} won by ${winMargin} runs` : `${winner} won`;
      if (momId)  updates.momId  = Number(momId);
      if (teamA)  updates.teamA  = teamA;
      if (teamB)  updates.teamB  = teamB;
      if (Object.keys(updates).length > 0) {
        await updateMatch(createdMatch.id, updates);
      }
      navigate(`/match/${createdMatch.id}`);
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Error');
    } finally {
      setSubmitting(false);
    }
  }

  const playersInMatch = players.filter((p) => rows.some((r) => r.playerId === p.id));

  // ── Type selection ─────────────────────────────────────────────────────────

  if (matchType === null) {
    return (
      <main className="page-enter max-w-3xl mx-auto px-4 sm:px-6 py-8 pb-16">
        <div className="border-b-2 border-[var(--text-dark)] pb-3 mb-8">
          <p className="font-scoreboard text-[11px] tracking-[0.3em] mb-0.5" style={{ color: 'var(--gold)' }}>
            Organiser
          </p>
          <h1 className="font-display font-bold text-[32px] leading-tight text-[var(--text-dark)]">
            Add Match
          </h1>
        </div>

        <p className="text-sm mb-6" style={{ color: 'var(--text-muted)' }}>
          What are you adding?
        </p>

        <div className="flex flex-col sm:flex-row gap-4">
          <TypeCard
            icon="Fixture"
            title="Upcoming Match"
            subtitle="Schedule a future match so players can sign up."
            onClick={() => setMatchType('upcoming')}
          />
          <TypeCard
            icon="Result"
            title="Past Match"
            subtitle="Log results and player stats from a match that's been played."
            onClick={() => setMatchType('past')}
          />
        </div>

        <MembersPanel />
        <RosterPanel />
        <UsagePanel />
        <OrganizerAccountPanel />
      </main>
    );
  }

  // ── Wizard ─────────────────────────────────────────────────────────────────

  return (
    <main className="page-enter max-w-3xl mx-auto px-4 sm:px-6 py-8 pb-16">

      <div className="border-b-2 border-[var(--text-dark)] pb-3 mb-8">
        <p className="font-scoreboard text-[11px] tracking-[0.3em] mb-0.5" style={{ color: 'var(--gold)' }}>
          Organiser · {matchType === 'upcoming' ? 'Upcoming Match' : 'Past Match'}
        </p>
        <div className="flex items-center gap-4">
          <h1 className="font-display font-bold text-[32px] leading-tight text-[var(--text-dark)]">
            Add Match
          </h1>
          <button
            onClick={() => { setMatchType(null); setStep('match'); setError(null); }}
            className="text-[11px] font-semibold transition-colors"
            style={{ color: 'var(--text-muted)' }}
            onMouseEnter={(e) => (e.currentTarget.style.color = 'var(--orange)')}
            onMouseLeave={(e) => (e.currentTarget.style.color = 'var(--text-muted)')}
          >
            ← Change
          </button>
        </div>
      </div>

      {/* Step indicator */}
      <div className="flex gap-0 mb-8" style={{ border: '1px solid var(--border)' }}>
        {STEPS.map((s, i) => {
          const active   = step === s.key;
          const complete = i < currentStepIdx;
          return (
            <div
              key={s.key}
              className="flex-1 px-4 py-3 text-center"
              style={{
                borderRight: i < STEPS.length - 1 ? '1px solid var(--border)' : 'none',
                background: active ? 'var(--pitch-dark)' : complete ? 'var(--cream-2)' : 'white',
              }}
            >
              <p
                className="font-scoreboard text-[22px] leading-none"
                style={{ color: active ? 'var(--gold)' : complete ? 'var(--text-muted)' : 'var(--text-ghost)' }}
              >
                {s.num}
              </p>
              <p
                className="font-scoreboard text-[10px] tracking-[0.2em] mt-0.5"
                style={{ color: active ? 'rgba(201,168,76,0.6)' : complete ? 'var(--text-muted)' : 'var(--text-ghost)' }}
              >
                {s.label}
              </p>
            </div>
          );
        })}
      </div>

      {error && (
        <div
          className="px-4 py-3 text-sm mb-5"
          style={{ border: '1px solid var(--error-rule)', background: 'var(--error-bg)', color: 'var(--error-ink)' }}
        >
          {error}
        </div>
      )}

      {/* ── Step 1: Match Details ───────────────────────────── */}
      {step === 'match' && (
        <div className="space-y-4">
          <div className="grid grid-cols-2 gap-4">
            <FieldGroup label="Date">
              <input type="date" value={date} onChange={(e) => setDate(e.target.value)} required className="field-input" />
            </FieldGroup>
            <FieldGroup label="Time">
              <input type="time" value={time} onChange={(e) => setTime(e.target.value)} className="field-input" />
            </FieldGroup>
          </div>
          <div className="grid grid-cols-2 gap-4">
            <FieldGroup label="Location">
              <input value={location} onChange={(e) => setLocation(e.target.value)} placeholder="Insportz" className="field-input" />
            </FieldGroup>
            <FieldGroup label="Pitch (optional)">
              <input type="number" value={pitch} onChange={(e) => setPitch(e.target.value)} placeholder="1" className="field-input" />
            </FieldGroup>
          </div>
          {matchType === 'upcoming' && (
            <div className="grid grid-cols-2 gap-4">
              <FieldGroup label="Spots">
                <input
                  type="number"
                  min="2"
                  max="50"
                  value={capacity}
                  onChange={(e) => setCapacity(e.target.value)}
                  className="field-input"
                />
              </FieldGroup>
              <p className="text-[12px] self-end pb-2" style={{ color: 'var(--text-muted)' }}>
                Signups past this go on a waitlist and move up automatically when someone drops out.
              </p>
            </div>
          )}
          {matchType === 'past' && (
            <div className="grid grid-cols-2 gap-4">
              <FieldGroup label="Team A Name (optional)">
                <input value={teamA} onChange={(e) => setTeamA(e.target.value)} placeholder="Dads" className="field-input" />
              </FieldGroup>
              <FieldGroup label="Team B Name (optional)">
                <input value={teamB} onChange={(e) => setTeamB(e.target.value)} placeholder="Lads" className="field-input" />
              </FieldGroup>
            </div>
          )}
          <div className="pt-2">
            <button onClick={submitMatch} disabled={submitting} className="btn-primary">
              {submitting
                ? 'Creating…'
                : matchType === 'upcoming'
                ? 'Schedule Match →'
                : 'Next — Add Stats →'}
            </button>
          </div>
        </div>
      )}

      {/* ── Step 2: Player Stats ────────────────────────────── */}
      {step === 'stats' && createdMatch && (
        <div>
          <p className="text-sm mb-4" style={{ color: 'var(--text-muted)' }}>
            Add a row for each player who played — leave fields blank if not applicable.
          </p>

          {rows.length > 0 && (
            <div className="mb-4 overflow-x-auto" style={{ border: '1px solid var(--border)' }}>
              <table className="w-full text-sm">
                <thead>
                  <tr style={{ background: 'var(--cream)', borderBottom: '1px solid var(--border)' }}>
                    {['Player', 'Team', 'Runs', 'RC', 'Wkts', 'Overs', 'Pts', ''].map((h) => (
                      <th
                        key={h}
                        className="px-3 py-2 text-left font-scoreboard text-[11px] tracking-[0.2em]"
                        style={{ color: 'var(--text-muted)' }}
                      >
                        {h}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {rows.map((row, i) => (
                    <tr key={i} style={{ borderBottom: '1px solid var(--cream-3)' }}>
                      <td className="px-2 py-2">
                        <PlayerCombobox
                          players={players}
                          value={row.playerId}
                          onChange={(id) => updateRow(i, 'playerId', id)}
                          onNewPlayer={(p) => setPlayers((prev) => [...prev, p])}
                        />
                      </td>
                      <td className="px-2 py-2">
                        <input
                          value={row.teamName}
                          onChange={(e) => updateRow(i, 'teamName', e.target.value)}
                          placeholder="Team A"
                          className="w-24 border px-2 py-1 text-sm focus:border-[var(--orange)]"
                          style={{ borderColor: 'var(--border)' }}
                        />
                      </td>
                      {(['runs', 'runsConceded', 'wickets', 'oversBowled', 'contributions'] as (keyof StatRow)[]).map((f) => (
                        <td key={f} className="px-2 py-2">
                          <input
                            type="number"
                            min="0"
                            step={f === 'oversBowled' ? '0.1' : '1'}
                            value={row[f] as string}
                            onChange={(e) => updateRow(i, f, e.target.value)}
                            className="w-14 border px-2 py-1 text-sm text-right tabular-nums focus:border-[var(--orange)] appearance-none"
                            style={{ borderColor: 'var(--border)', MozAppearance: 'textfield' } as React.CSSProperties}
                          />
                        </td>
                      ))}
                      <td className="px-2 py-2">
                        <button
                          onClick={() => removeRow(i)}
                          className="text-[11px] font-bold transition-colors"
                          style={{ color: 'var(--text-muted)' }}
                          onMouseEnter={(e) => (e.currentTarget.style.color = 'var(--ball-red)')}
                          onMouseLeave={(e) => (e.currentTarget.style.color = 'var(--text-muted)')}
                        >
                          ✕
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          <div className="flex flex-wrap gap-3 pt-1">
            <button onClick={addPlayerRow} className="btn-outline">
              + Add Player
            </button>
            <button onClick={submitStats} disabled={submitting} className="btn-primary">
              {submitting ? 'Saving…' : rows.filter((r) => r.playerId > 0).length > 0 ? 'Save Stats →' : 'Skip →'}
            </button>
          </div>
        </div>
      )}

      {/* ── Step 3: Result & MOM ────────────────────────────── */}
      {step === 'result' && createdMatch && (
        <div className="space-y-4">
          <p className="text-sm" style={{ color: 'var(--text-muted)' }}>
            Stats saved. Optionally record the result and Man of the Match.
          </p>
          <FieldGroup label="Winner (optional)">
            <div className="flex gap-2">
              {[teamA || 'Team A', teamB || 'Team B'].map((name) => (
                <button
                  key={name}
                  type="button"
                  onClick={() => setWinner(winner === name ? '' : name)}
                  className="flex-1 px-4 py-2 text-sm font-semibold transition-colors duration-150"
                  style={{
                    border: '1px solid',
                    borderColor:   winner === name ? 'var(--orange)' : 'var(--border)',
                    borderBottom: `2px solid ${winner === name ? 'var(--orange)' : 'var(--text-dark)'}`,
                    background:    winner === name ? 'rgba(255,78,0,0.06)' : 'white',
                    color:         winner === name ? 'var(--orange)' : 'var(--text-dark)',
                  }}
                >
                  {name}
                </button>
              ))}
            </div>
          </FieldGroup>
          {winner && (
            <FieldGroup label="Won by (runs, optional)">
              <input
                type="number"
                min="0"
                value={winMargin}
                onChange={(e) => setWinMargin(e.target.value)}
                placeholder="e.g. 14"
                className="field-input sm:max-w-xs"
              />
            </FieldGroup>
          )}
          <FieldGroup label="Man of the Match">
            <CustomSelect
              value={momId}
              onChange={(val) => setMomId(String(val))}
              placeholder="None"
              options={[
                { value: '', label: 'None' },
                ...playersInMatch.map((p) => ({ value: p.id, label: p.name })),
              ]}
              className="sm:max-w-xs"
            />
          </FieldGroup>
          <div className="pt-2">
            <button onClick={submitResult} disabled={submitting} className="btn-primary">
              {submitting ? 'Saving…' : 'Done — View Match →'}
            </button>
          </div>
        </div>
      )}

    </main>
  );
}
