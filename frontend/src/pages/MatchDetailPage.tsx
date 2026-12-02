import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import CricketBatBg from '../components/CricketBatBg';
import PlayerCombobox from '../components/PlayerCombobox';
import ScorecardScanner from '../components/ScorecardScanner';
import { useAuth } from '../auth/useAuth';
import ShareButtons from '../components/ShareButtons';
import { signupMessage, teamsMessage } from '../share';
import { getSignupToken } from '../auth/session';
import type { FairTeamResult, Match, MatchPlayerStats, MatchSignup, Player } from '../types';
import { fetchMatches, fetchAllStats, fetchPlayers, fetchSignups, addSignup, removeSignup, generateMatchTeams, deleteMatch, fetchScorecardAvailable, updateMatch } from '../api';
import { formatTime, formatOvers, isUpcoming } from '../utils';

function getWinner(match: Match): string | null {
  if (!match.result) return null;
  const r = match.result.toLowerCase().trim();
  if (match.teamA && r.startsWith(match.teamA.toLowerCase())) return match.teamA;
  if (match.teamB && r.startsWith(match.teamB.toLowerCase())) return match.teamB;
  return null;
}

function StatCell({ value }: { value: number | null | undefined }) {
  if (value == null) return <span style={{ color: '#D0C0A0' }}>—</span>;
  return <span>{value}</span>;
}

function SectionHeader({ title, badge }: { title: string; badge?: React.ReactNode }) {
  return (
    <div
      className="px-5 py-3 flex items-center justify-between gap-2"
      style={{ borderBottom: '2px solid #1a1208', background: '#FDFAF4' }}
    >
      <div className="flex items-center gap-2">
        <span className="block" style={{ width: 3, height: 16, background: '#C9A84C', flexShrink: 0 }} />
        <h3 className="font-scoreboard text-[13px] tracking-[0.2em]" style={{ color: '#1a1208' }}>
          {title}
        </h3>
        <span className="flex items-center gap-[3px] ml-2">
          {Array.from({ length: 6 }).map((_, i) => (
            <span key={i} className="block w-[4px] h-[4px] rounded-full" style={{ background: '#C9A84C', opacity: 0.3 }} />
          ))}
        </span>
      </div>
      {badge}
    </div>
  );
}

function TeamStatsTable({ label, rows }: { label: string; rows: MatchPlayerStats[] }) {
  return (
    <section style={{ background: 'white', border: '1px solid #E8DFD0', overflow: 'hidden' }}>
      <SectionHeader title={label} />
      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr style={{ borderBottom: '1px solid #F0E8D8' }}>
              {['Player', 'Runs', 'Wkts', 'RC', 'Overs', 'Pts'].map((h, i) => (
                <th
                  key={h}
                  className={`px-5 py-2.5 font-scoreboard text-[11px] tracking-[0.2em] ${i === 0 ? 'text-left' : 'text-right'}`}
                  style={{ color: '#A08060' }}
                >
                  {h}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((s) => (
              <tr
                key={s.id}
                style={{ borderBottom: '1px solid #F0E8D8' }}
                onMouseEnter={(e) => (e.currentTarget.style.background = '#FDFAF4')}
                onMouseLeave={(e) => (e.currentTarget.style.background = '')}
              >
                <td className="px-5 py-3 font-semibold" style={{ color: '#1a1208' }}>
                  {s.player.name}
                </td>
                <td className="px-5 py-3 text-right tabular-nums" style={{ color: '#3d2810' }}>
                  <StatCell value={s.runs} />
                </td>
                <td className="px-5 py-3 text-right tabular-nums" style={{ color: '#3d2810' }}>
                  <StatCell value={s.wickets} />
                </td>
                <td className="px-5 py-3 text-right tabular-nums" style={{ color: '#3d2810' }}>
                  <StatCell value={s.runsConceded} />
                </td>
                <td className="px-5 py-3 text-right tabular-nums" style={{ color: '#3d2810' }}>
                  {formatOvers(s.oversBowled)}
                </td>
                <td className="px-5 py-3 text-right tabular-nums" style={{ color: '#3d2810' }}>
                  <StatCell value={s.contributions} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

// ── Signup Panel ──────────────────────────────────────────────────────────────

interface SignupPanelProps {
  match: Match;
  signups: MatchSignup[];
  players: Player[];
  onSignupsChange: (signups: MatchSignup[]) => void;
  onPlayersChange: (players: Player[]) => void;
  onMatchChange: (match: Match) => void;
  isOrganizer: boolean;
}

function SignupRow({
  signup,
  label,
  labelColor,
  removing,
  onRemove,
}: {
  signup: MatchSignup;
  label: string;
  labelColor: string;
  removing: boolean;
  /** Absent when this viewer can't remove the signup. */
  onRemove?: () => void;
}) {
  return (
    <li
      className="flex items-center justify-between px-5 py-3"
      style={{ borderBottom: '1px solid #F0E8D8' }}
      onMouseEnter={(e) => (e.currentTarget.style.background = '#FDFAF4')}
      onMouseLeave={(e) => (e.currentTarget.style.background = '')}
    >
      <div className="flex items-center gap-3">
        <span
          className="font-scoreboard text-[13px] tabular-nums w-7 text-right"
          style={{ color: labelColor }}
        >
          {label}
        </span>
        <span className="font-semibold text-sm" style={{ color: '#1a1208' }}>
          {signup.player.name}
        </span>
        {signup.promotedAt && (
          <span
            className="text-[10px] font-bold tracking-wide px-1.5 py-0.5"
            style={{ color: '#1B5E3B', background: 'rgba(27,94,59,0.08)', border: '1px solid rgba(27,94,59,0.25)' }}
            title="Moved up automatically when a spot opened"
          >
            ↑ FROM WAITLIST
          </span>
        )}
      </div>
      {onRemove && (
        <button
          onClick={onRemove}
          disabled={removing}
          className="text-[11px] font-bold transition-colors px-2 py-1"
          style={{ color: '#C8B090' }}
          onMouseEnter={(e) => (e.currentTarget.style.color = '#EF4444')}
          onMouseLeave={(e) => (e.currentTarget.style.color = '#C8B090')}
          aria-label={`Remove ${signup.player.name}`}
        >
          {removing ? '…' : '✕'}
        </button>
      )}
    </li>
  );
}

function SignupPanel({ match, signups, players, onSignupsChange, onPlayersChange, onMatchChange, isOrganizer }: SignupPanelProps) {
  const [selectedPlayerId, setSelectedPlayerId] = useState(0);
  const [adding, setAdding]     = useState(false);
  const [removing, setRemoving] = useState<number | null>(null);
  const [error, setError]       = useState<string | null>(null);
  const [notice, setNotice]     = useState<string | null>(null);
  const [savingCap, setSavingCap] = useState(false);

  const confirmed = signups.filter((s) => s.status === 'CONFIRMED');
  const waitlist  = signups.filter((s) => s.status === 'WAITLISTED');
  const capacity  = match.capacity;
  const isFull    = confirmed.length >= capacity;

  const signedUpIds      = new Set(signups.map((s) => s.player.id));
  const availablePlayers = players.filter((p) => !signedUpIds.has(p.id));

  // Organisers can remove anyone; players can withdraw signups made from this browser.
  function removeHandler(playerId: number) {
    return isOrganizer || getSignupToken(match.id, playerId)
      ? () => handleRemove(playerId)
      : undefined;
  }

  async function refresh() {
    onSignupsChange(await fetchSignups(match.id));
  }

  async function handleAdd() {
    if (!selectedPlayerId || adding) return;
    setAdding(true);
    setError(null);
    setNotice(null);
    try {
      const signup = await addSignup(match.id, selectedPlayerId);
      if (signup.status === 'WAITLISTED') {
        setNotice(`${signup.player.name} is #${signup.waitlistPosition} on the waitlist.`);
      }
      setSelectedPlayerId(0);
      await refresh();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Failed to sign up');
    } finally {
      setAdding(false);
    }
  }

  async function handleRemove(playerId: number) {
    setRemoving(playerId);
    setError(null);
    setNotice(null);
    try {
      const { promoted } = await removeSignup(match.id, playerId);
      if (promoted.length > 0) {
        setNotice(`${promoted.map((s) => s.player.name).join(', ')} moved up from the waitlist.`);
      }
      await refresh();
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Failed to remove player');
    } finally {
      setRemoving(null);
    }
  }

  async function changeCapacity(next: number) {
    if (savingCap || next < 2 || next > 50) return;
    setSavingCap(true);
    setError(null);
    setNotice(null);
    try {
      const before = new Set(confirmed.map((s) => s.player.id));
      onMatchChange(await updateMatch(match.id, { capacity: next }));
      const fresh = await fetchSignups(match.id);
      onSignupsChange(fresh);
      const moved = fresh.filter((s) => s.status === 'CONFIRMED' && !before.has(s.player.id));
      if (moved.length > 0) {
        setNotice(`${moved.map((s) => s.player.name).join(', ')} moved up from the waitlist.`);
      }
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Failed to change spots');
    } finally {
      setSavingCap(false);
    }
  }

  return (
    <section style={{ background: 'white', border: '1px solid #E8DFD0', overflow: 'hidden' }}>
      <SectionHeader
        title="Player Signups"
        badge={
          <span
            className="font-scoreboard text-[13px] tabular-nums"
            style={{ color: isFull ? '#FF4E00' : '#4A7A5E' }}
          >
            {confirmed.length} / {capacity}
            {waitlist.length > 0 && (
              <span style={{ color: '#A08060' }}> · +{waitlist.length} waiting</span>
            )}
          </span>
        }
      />

      {signups.length === 0 ? (
        <p className="px-5 py-6 text-sm text-center" style={{ color: '#A08060' }}>
          No players signed up yet.
        </p>
      ) : (
        <ul>
          {confirmed.map((signup, i) => (
            <SignupRow
              key={signup.id}
              signup={signup}
              label={String(i + 1)}
              labelColor="#C9A84C"
              removing={removing === signup.player.id}
              onRemove={removeHandler(signup.player.id)}
            />
          ))}
        </ul>
      )}

      {waitlist.length > 0 && (
        <>
          <div
            className="px-5 py-2 flex items-center justify-between"
            style={{ background: 'rgba(255,78,0,0.04)', borderBottom: '1px solid #F0E8D8' }}
          >
            <span className="font-scoreboard text-[12px] tracking-[0.2em]" style={{ color: '#FF4E00' }}>
              Waitlist
            </span>
            <span className="text-[11px]" style={{ color: '#A08060' }}>
              Moves up automatically when a spot opens
            </span>
          </div>
          <ul>
            {waitlist.map((signup) => (
              <SignupRow
                key={signup.id}
                signup={signup}
                label={`W${signup.waitlistPosition}`}
                labelColor="#FF4E00"
                removing={removing === signup.player.id}
                onRemove={removeHandler(signup.player.id)}
              />
            ))}
          </ul>
        </>
      )}

      <div
        className="flex flex-wrap items-center gap-3 px-5 py-3"
        style={{
          borderTop: signups.length > 0 ? '1px solid #F0E8D8' : 'none',
          background: '#FAFAF7',
        }}
      >
        <PlayerCombobox
          players={availablePlayers}
          value={selectedPlayerId}
          onChange={setSelectedPlayerId}
          onNewPlayer={(p) => {
            onPlayersChange([...players, p]);
            setSelectedPlayerId(p.id);
          }}
          allowCreate={isOrganizer}
        />
        <button
          onClick={handleAdd}
          disabled={!selectedPlayerId || adding}
          className="btn-primary text-[12px] py-[7px]"
          style={{ opacity: !selectedPlayerId || adding ? 0.5 : 1 }}
        >
          {adding ? 'Adding…' : isFull ? '+ Join Waitlist' : '+ Sign Up'}
        </button>

        {!isOrganizer && (
          <span className="text-[11px]" style={{ color: '#A08060' }}>
            Not on the list? Ask an organiser to add you.
          </span>
        )}

        {isOrganizer && (
        <div className="flex items-center gap-1.5 ml-auto" title="Confirmed spots for this match">
          <span className="font-scoreboard text-[11px] tracking-[0.2em]" style={{ color: '#A08060' }}>
            Spots
          </span>
          <button
            onClick={() => changeCapacity(capacity - 1)}
            disabled={savingCap || capacity <= Math.max(2, confirmed.length)}
            className="w-6 h-6 text-sm font-bold"
            style={{ border: '1px solid #E8DFD0', color: '#1a1208', opacity: capacity <= Math.max(2, confirmed.length) ? 0.35 : 1 }}
            aria-label="Remove a spot"
          >
            −
          </button>
          <span className="font-scoreboard text-[14px] tabular-nums w-6 text-center" style={{ color: '#1a1208' }}>
            {capacity}
          </span>
          <button
            onClick={() => changeCapacity(capacity + 1)}
            disabled={savingCap || capacity >= 50}
            className="w-6 h-6 text-sm font-bold"
            style={{ border: '1px solid #E8DFD0', color: '#1a1208' }}
            aria-label="Add a spot"
          >
            +
          </button>
        </div>
        )}
      </div>

      {signups.length > 0 && (
        <div className="px-5 py-2.5" style={{ borderTop: '1px solid #F0E8D8', background: '#FAFAF7' }}>
          <ShareButtons text={signupMessage(match, signups, `${window.location.origin}/match/${match.id}`)} />
        </div>
      )}

      {notice && (
        <p className="px-5 pb-3 text-[12px] font-semibold" style={{ color: '#1B5E3B', background: '#FAFAF7' }}>{notice}</p>
      )}
      {error && (
        <p className="px-5 pb-3 text-[12px]" style={{ color: '#EF4444', background: '#FAFAF7' }}>{error}</p>
      )}
    </section>
  );
}

// ── Fair Teams Panel ──────────────────────────────────────────────────────────

interface FairTeamsPanelProps {
  match: Match;
  matchId: number;
  confirmedCount: number;
  waitlistCount: number;
}

function balanceLabel(a: number, b: number): { text: string; color: string } {
  if (a + b === 0) return { text: 'No history', color: '#A08060' };
  const pct = Math.abs(a - b) / ((a + b) / 2) * 100;
  if (pct < 5)  return { text: 'Very Balanced', color: '#1B5E3B' };
  if (pct < 12) return { text: 'Balanced',      color: '#4A7A5E' };
  if (pct < 20) return { text: 'Slight Lean',   color: '#A08060' };
  return              { text: 'Uneven',          color: '#FF4E00' };
}

/** Remounted (via `key`) whenever the confirmed list changes, so stale teams never show. */
function FairTeamsPanel({ match, matchId, confirmedCount, waitlistCount }: FairTeamsPanelProps) {
  const [result,     setResult]     = useState<FairTeamResult | null>(null);
  const [generating, setGenerating] = useState(false);
  const [error,      setError]      = useState<string | null>(null);

  const canGenerate = confirmedCount >= 2;

  async function handleGenerate() {
    if (!canGenerate || generating) return;
    setGenerating(true);
    setError(null);
    try {
      const res = await generateMatchTeams(matchId);
      setResult(res);
    } catch (e: unknown) {
      setError(e instanceof Error ? e.message : 'Failed to generate teams');
    } finally {
      setGenerating(false);
    }
  }

  const balance = result ? balanceLabel(result.teamAScore, result.teamBScore) : null;

  return (
    <section style={{ background: 'white', border: '1px solid #E8DFD0', overflow: 'hidden' }}>
      <SectionHeader
        title="Fair Team Generator"
        badge={
          balance && (
            <span
              className="text-[11px] font-bold tracking-wide px-2.5 py-0.5"
              style={{
                border: `1px solid ${balance.color}`,
                color: balance.color,
                background: `${balance.color}18`,
              }}
            >
              {balance.text}
            </span>
          )
        }
      />

      <div className="px-5 py-4">
        {!canGenerate && (
          <p className="text-sm mb-3" style={{ color: '#A08060' }}>
            Sign up at least 2 players to generate fair teams.
          </p>
        )}
        {canGenerate && waitlistCount > 0 && (
          <p className="text-[12px] mb-3" style={{ color: '#A08060' }}>
            Uses the {confirmedCount} confirmed players.{' '}
            {waitlistCount === 1 ? 'The 1 player on the waitlist is' : `The ${waitlistCount} on the waitlist are`} left out.
          </p>
        )}
        <button
          onClick={handleGenerate}
          disabled={!canGenerate || generating}
          className="btn-primary"
          style={{ opacity: !canGenerate ? 0.4 : 1 }}
        >
          {generating ? 'Generating…' : result ? '↺ Regenerate' : '⚡ Generate Fair Teams'}
        </button>
        {error && (
          <p className="mt-3 text-sm" style={{ color: '#EF4444' }}>{error}</p>
        )}
        {result && (
          <div className="mt-3">
            <ShareButtons text={teamsMessage(match, result)} label="Copy teams" />
          </div>
        )}
      </div>

      {result && (
        <>
          {/* Strength balance bar */}
          <div className="px-5 pb-3">
            {(() => {
              const total  = result.teamAScore + result.teamBScore;
              const aWidth = total > 0 ? (result.teamAScore / total) * 100 : 50;
              return (
                <div className="flex items-center gap-2">
                  <span className="font-scoreboard text-[11px]" style={{ color: '#A08060' }}>A</span>
                  <div className="flex-1 h-[5px] rounded-full overflow-hidden" style={{ background: '#F0E8D8' }}>
                    <div
                      className="h-full transition-all duration-700"
                      style={{
                        width: `${aWidth}%`,
                        background: 'linear-gradient(to right, #C9A84C, #4A7A5E)',
                      }}
                    />
                  </div>
                  <span className="font-scoreboard text-[11px]" style={{ color: '#A08060' }}>B</span>
                </div>
              );
            })()}
          </div>

          {/* Two-column team list */}
          <div className="grid grid-cols-2" style={{ borderTop: '1px solid #F0E8D8' }}>
            {([
              { label: 'Team A', players: result.teamA, score: result.teamAScore },
              { label: 'Team B', players: result.teamB, score: result.teamBScore },
            ] as const).map((team, ti) => (
              <div
                key={team.label}
                style={{ borderRight: ti === 0 ? '1px solid #F0E8D8' : 'none' }}
              >
                <div
                  className="px-4 py-2 flex items-center justify-between"
                  style={{ borderBottom: '1px solid #F0E8D8', background: '#FDFAF4' }}
                >
                  <span className="font-scoreboard text-[12px] tracking-[0.2em]" style={{ color: '#1a1208' }}>
                    {team.label}
                  </span>
                  <span
                    className="font-scoreboard text-[11px] tabular-nums"
                    style={{ color: '#C9A84C' }}
                    title="Relative strength score"
                  >
                    {team.score.toFixed(1)}
                  </span>
                </div>
                <ul>
                  {team.players.map((p, i) => (
                    <li
                      key={p.id}
                      className="flex items-center gap-2 px-4 py-2.5 text-sm"
                      style={{ borderBottom: i < team.players.length - 1 ? '1px solid #F5EFE0' : 'none' }}
                      onMouseEnter={(e) => (e.currentTarget.style.background = '#FDFAF4')}
                      onMouseLeave={(e) => (e.currentTarget.style.background = '')}
                    >
                      <span
                        className="font-scoreboard text-[11px] tabular-nums"
                        style={{ color: '#C9A84C', minWidth: 16 }}
                      >
                        {i + 1}
                      </span>
                      <span style={{ color: '#1a1208' }}>{p.name}</span>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </>
      )}
    </section>
  );
}

// ── Match Detail Page ─────────────────────────────────────────────────────────

export default function MatchDetailPage() {
  const { id }    = useParams<{ id: string }>();
  const matchId   = Number(id);
  const navigate  = useNavigate();
  const { isOrganizer } = useAuth();

  const [match,    setMatch]    = useState<Match | null>(null);
  const [stats,    setStats]    = useState<MatchPlayerStats[]>([]);
  const [players,  setPlayers]  = useState<Player[]>([]);
  const [signups,  setSignups]  = useState<MatchSignup[]>([]);
  const [loading,  setLoading]  = useState(true);
  const [error,    setError]    = useState<string | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [canScan,  setCanScan]  = useState(false);

  async function handleDelete() {
    if (!window.confirm('Delete this match? This cannot be undone.')) return;
    setDeleting(true);
    try {
      await deleteMatch(matchId);
      navigate('/');
    } catch {
      setDeleting(false);
      alert('Failed to delete match.');
    }
  }

  useEffect(() => {
    fetchScorecardAvailable().then(setCanScan);
  }, []);

  useEffect(() => {
    Promise.all([
      fetchMatches(),
      fetchAllStats(),
      fetchPlayers(),
      fetchSignups(matchId).catch(() => [] as MatchSignup[]),
    ])
      .then(([matches, allStats, allPlayers, matchSignups]) => {
        const m = matches.find((m) => m.id === matchId) ?? null;
        setMatch(m);
        setStats(allStats.filter((s) => s.match.id === matchId));
        setPlayers(allPlayers);
        setSignups(matchSignups);
      })
      .catch((e) => setError(e.message))
      .finally(() => setLoading(false));
  }, [matchId]);

  const mom        = match?.momId ? players.find((p) => p.id === match.momId) : null;
  const teamAStats = stats.filter((s) => s.teamName === match?.teamA);
  const teamBStats = stats.filter((s) => s.teamName === match?.teamB);
  const ungrouped  = stats.filter(
    (s) => s.teamName !== match?.teamA && s.teamName !== match?.teamB,
  );

  if (loading) {
    return (
      <main className="max-w-5xl mx-auto px-4 sm:px-6 py-8">
        <div className="skeleton h-3 w-20 mb-6 rounded-sm" />
        <div
          className="relative overflow-hidden mb-6"
          style={{ background: '#0C2A17', minHeight: 180, borderBottom: '2px solid rgba(201,168,76,0.4)' }}
        >
          <div className="px-10 py-10">
            <div className="skeleton-dark h-2.5 w-28 mb-5 rounded-sm" />
            <div className="skeleton-dark h-10 w-56 mb-3 rounded-sm" />
            <div className="skeleton-dark h-10 w-44 mb-5 rounded-sm" />
            <div className="skeleton-dark h-3.5 w-72 rounded-sm" />
          </div>
        </div>
        <div className="skeleton h-48 rounded-sm" />
      </main>
    );
  }

  if (error || !match) {
    return (
      <main className="max-w-5xl mx-auto px-4 sm:px-6 py-8">
        <div className="px-5 py-4 text-sm" style={{ border: '1px solid #FCA5A5', background: '#FEF2F2', color: '#991B1B' }}>
          {error ?? 'Match not found.'}
        </div>
      </main>
    );
  }

  const hasTeams      = match.teamA && match.teamB && match.teamA !== 'TBA';
  const confirmedSignups = signups.filter((s) => s.status === 'CONFIRMED');
  const waitlistCount    = signups.length - confirmedSignups.length;
  const matchUpcoming = isUpcoming(match);
  const winner        = getWinner(match);

  return (
    <>
      <CricketBatBg />
      <main className="page-enter max-w-5xl mx-auto px-4 sm:px-6 py-8 pb-14" style={{ position: 'relative', zIndex: 2 }}>

        {/* Back */}
        <Link
          to="/"
          className="inline-flex items-center gap-1.5 font-scoreboard text-[11px] tracking-[0.2em] uppercase mb-6 transition-colors"
          style={{ color: '#A08060' }}
          onMouseEnter={(e) => (e.currentTarget.style.color = '#FF4E00')}
          onMouseLeave={(e) => (e.currentTarget.style.color = '#A08060')}
        >
          ← All Matches
        </Link>

        {/* ── Match hero ────────────────────────────────── */}
        <div
          className="relative overflow-hidden mb-6 animate-pop-in"
          style={{ borderBottom: '2px solid rgba(201,168,76,0.5)' }}
        >
          <div
            className="absolute inset-0"
            style={{
              background:
                'radial-gradient(ellipse 110% 70% at 50% 115%, rgba(27,94,59,0.75) 0%, transparent 62%), radial-gradient(ellipse 75% 55% at 50% 50%, #163D25 0%, #0C2A17 75%), #0C2A17',
            }}
          />
          <div className="absolute inset-0 bg-gradient-to-r from-[#0C2A17]/50 via-transparent to-[#0C2A17]/30 pointer-events-none" />

          <div className="relative z-10 flex flex-col sm:flex-row sm:items-stretch">
            {/* Left: teams / upcoming */}
            <div className="flex flex-col justify-center px-8 sm:px-12 py-8 sm:py-10 flex-1">
              {matchUpcoming ? (
                <>
                  <span
                    className="font-scoreboard text-[11px] tracking-[0.3em] block mb-3 flex items-center gap-1.5"
                    style={{ color: '#C9A84C' }}
                  >
                    <span
                      className="w-2 h-2 rounded-full inline-block"
                      style={{ background: '#C9A84C', animation: 'pulseGold 2s ease infinite' }}
                    />
                    Upcoming
                  </span>
                  <span
                    className="font-display font-bold italic text-white leading-tight"
                    style={{ fontSize: 'clamp(28px,5vw,44px)' }}
                  >
                    Upcoming Match
                  </span>
                  {signups.length > 0 && (
                    <span className="mt-2 font-scoreboard text-[13px] tracking-wide" style={{ color: '#4A7A5E' }}>
                      {confirmedSignups.length} / {match.capacity} signed up
                      {waitlistCount > 0 && ` · ${waitlistCount} on waitlist`}
                    </span>
                  )}
                </>
              ) : hasTeams ? (
                <>
                  <span
                    className="font-scoreboard text-[11px] tracking-[0.3em] block mb-4"
                    style={{ color: '#4A7A5E' }}
                  >
                    Match #{match.id}
                  </span>
                  <p
                    className="font-scoreboard leading-none tracking-wide mb-1"
                    style={{ fontSize: 'clamp(28px,5vw,48px)', color: winner === match.teamA ? '#C9A84C' : 'white' }}
                  >
                    {match.teamA}
                    {winner === match.teamA && <span className="ml-3 text-[18px] align-middle">★</span>}
                  </p>
                  <p className="font-scoreboard text-xl leading-none mb-1" style={{ color: '#FF4E00' }}>
                    VS
                  </p>
                  <p
                    className="font-scoreboard leading-none tracking-wide"
                    style={{ fontSize: 'clamp(28px,5vw,48px)', color: winner === match.teamB ? '#C9A84C' : 'white' }}
                  >
                    {match.teamB}
                    {winner === match.teamB && <span className="ml-3 text-[18px] align-middle">★</span>}
                  </p>
                </>
              ) : (
                <>
                  <span
                    className="font-scoreboard text-[11px] tracking-[0.3em] block mb-3"
                    style={{ color: '#4A7A5E' }}
                  >
                    Match #{match.id}
                  </span>
                  <span
                    className="font-display font-bold italic text-white"
                    style={{ fontSize: 'clamp(28px,5vw,44px)' }}
                  >
                    No Teams
                  </span>
                </>
              )}
            </div>

            {/* Right: meta */}
            <div
              className="flex flex-col justify-center items-start sm:items-end text-left sm:text-right px-8 sm:px-10 py-6 sm:py-10 shrink-0"
              style={{ borderTop: '1px solid rgba(201,168,76,0.12)' }}
            >
              <p
                className="font-scoreboard text-lg leading-none tracking-wide mb-2"
                style={{ color: 'rgba(201,168,76,0.7)' }}
              >
                {new Date(match.startTime).toLocaleDateString('en-AU', {
                  weekday: 'long', day: 'numeric', month: 'long', year: 'numeric',
                })}
              </p>
              <p
                className="font-scoreboard text-lg leading-none tracking-wide mb-1"
                style={{ color: 'rgba(255,255,255,0.35)' }}
              >
                {formatTime(match.startTime)}
              </p>
              {match.location && (
                <p
                  className="font-scoreboard text-base leading-none tracking-wide"
                  style={{ color: 'rgba(255,255,255,0.25)' }}
                >
                  {match.location}
                  {match.pitch != null && ` · Pitch ${match.pitch}`}
                </p>
              )}

              {(match.result || mom) && (
                <div
                  className="flex flex-wrap items-center gap-2 mt-4 pt-4 w-full sm:justify-end"
                  style={{ borderTop: '1px solid rgba(201,168,76,0.15)' }}
                >
                  {match.result && (
                    <span className="text-sm font-semibold" style={{ color: '#6EA804' }}>
                      {match.result}
                    </span>
                  )}
                  {mom && (
                    <span
                      className="inline-flex items-center gap-1.5 px-3 py-1 text-[11px] font-bold tracking-wide"
                      style={{
                        background: 'rgba(201,168,76,0.15)',
                        border: '1px solid rgba(201,168,76,0.35)',
                        color: '#C9A84C',
                      }}
                    >
                      ★ MOM — {mom.name}
                    </span>
                  )}
                </div>
              )}
            </div>
          </div>
        </div>

        {/* ── Upcoming: Signups + Fair Teams ────────────── */}
        {matchUpcoming && (
          <div className="space-y-5">
            <SignupPanel
              match={match}
              signups={signups}
              players={players}
              onSignupsChange={setSignups}
              onPlayersChange={setPlayers}
              onMatchChange={setMatch}
              isOrganizer={isOrganizer}
            />
            {isOrganizer && <FairTeamsPanel
              key={confirmedSignups.map((s) => s.player.id).join(',')}
              match={match}
              matchId={matchId}
              confirmedCount={confirmedSignups.length}
              waitlistCount={waitlistCount}
            />}
          </div>
        )}

        {/* ── Past match: Stats ──────────────────────────── */}
        {!matchUpcoming && (
          <div className="space-y-5">
            {stats.length === 0 ? (
              <div
                className="px-5 py-12 text-center"
                style={{ border: '1px solid #E8DFD0', background: 'white' }}
              >
                <p className="text-sm" style={{ color: '#A08060' }}>
                  No player stats recorded for this match.
                </p>
              </div>
            ) : (
              [
                { label: match.teamA ?? 'Team A', rows: teamAStats },
                { label: match.teamB ?? 'Team B', rows: teamBStats },
                ...(ungrouped.length > 0 ? [{ label: 'Players', rows: ungrouped }] : []),
              ]
                .filter((g) => g.rows.length > 0)
                .map((group) => (
                  <TeamStatsTable key={group.label} label={group.label} rows={group.rows} />
                ))
            )}

            {canScan && isOrganizer && (
              <ScorecardScanner
                match={match}
                players={players}
                hasExistingStats={stats.length > 0}
                onPlayersChange={setPlayers}
                onSaved={(saved, replaced) =>
                  setStats((current) => (replaced ? saved : [...current, ...saved]))
                }
              />
            )}
          </div>
        )}

        {/* ── Delete ───────────────────────────────────── */}
        {isOrganizer && (
        <div className="mt-10 pt-6" style={{ borderTop: '1px solid #E8DFD0' }}>
          <button
            onClick={handleDelete}
            disabled={deleting}
            className="text-[12px] font-semibold transition-colors"
            style={{ color: '#C8B090' }}
            onMouseEnter={(e) => (e.currentTarget.style.color = '#EF4444')}
            onMouseLeave={(e) => (e.currentTarget.style.color = '#C8B090')}
          >
            {deleting ? 'Deleting…' : 'Delete match'}
          </button>
        </div>
        )}

      </main>
    </>
  );
}
