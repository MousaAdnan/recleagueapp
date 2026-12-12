import { useEffect, useState } from 'react';
import { fetchUsageMetrics } from '../api';
import type { UsageMetrics } from '../types';

function Stat({ label, value, sub }: { label: string; value: string | number; sub?: string }) {
  return (
    <div className="px-4 py-3" style={{ borderRight: '1px solid var(--cream-3)', borderBottom: '1px solid var(--cream-3)' }}>
      <p className="font-scoreboard text-[28px] leading-none tabular-nums" style={{ color: 'var(--text-dark)' }}>{value}</p>
      <p className="font-scoreboard text-[11px] tracking-[0.18em] mt-1" style={{ color: 'var(--text-muted)' }}>{label}</p>
      {sub && <p className="text-[11px] mt-0.5" style={{ color: 'var(--text-muted)' }}>{sub}</p>}
    </div>
  );
}

function pct(part: number, whole: number) {
  return whole === 0 ? '—' : `${Math.round((part / whole) * 100)}%`;
}

/** Real usage counts from the database, for the date range picked. */
export default function UsagePanel() {
  const year = new Date().getFullYear();
  const [from, setFrom] = useState(`${year}-01-01`);
  const [to, setTo] = useState(`${year}-12-31`);
  const [data, setData] = useState<UsageMetrics | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    fetchUsageMetrics(from, to)
      .then((m) => { if (!cancelled) { setData(m); setError(null); } })
      .catch((e: unknown) => { if (!cancelled) setError(e instanceof Error ? e.message : 'Failed to load usage'); });
    return () => { cancelled = true; };
  }, [from, to]);

  const a = data?.activity;

  return (
    <section className="mt-12" style={{ border: '1px solid var(--border)', background: 'white' }}>
      <div className="flex flex-wrap items-center justify-between gap-3 px-5 py-3" style={{ borderBottom: '2px solid var(--text-dark)', background: 'var(--cream)' }}>
        <p className="font-scoreboard text-[13px] tracking-[0.2em]" style={{ color: 'var(--text-dark)' }}>League usage</p>
        <div className="flex items-center gap-2 text-[12px]" style={{ color: 'var(--text-muted)' }}>
          <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} className="border px-2 py-1" style={{ borderColor: 'var(--border)' }} aria-label="From" />
          to
          <input type="date" value={to} onChange={(e) => setTo(e.target.value)} className="border px-2 py-1" style={{ borderColor: 'var(--border)' }} aria-label="To" />
        </div>
      </div>

      {error && <p className="px-5 py-4 text-sm" style={{ color: 'var(--ball-red)' }}>{error}</p>}

      {data && a && (
        <>
          <div className="grid grid-cols-2 sm:grid-cols-4">
            <Stat label="Players" value={data.players.total} sub={`${data.players.active} active in range`} />
            <Stat label="Matches" value={data.matches.inRange} sub={`${data.matches.withStats} with stats`} />
            <Stat label="Signups" value={data.signups.total} sub={`${data.signups.averagePerMatch} per match`} />
            <Stat label="Waitlisted" value={data.signups.waitlisted} />
          </div>
          <p className="px-5 pt-4 pb-1 font-scoreboard text-[11px] tracking-[0.2em]" style={{ color: 'var(--text-muted)' }}>
            Activity{data.trackingSince ? ` (tracked since ${new Date(data.trackingSince).toLocaleDateString('en-AU')})` : ' (nothing tracked yet)'}
          </p>
          <div className="grid grid-cols-2 sm:grid-cols-4">
            <Stat label="Self-service signups" value={a.selfServiceSignups} sub={`${pct(a.selfServiceSignups, a.signups)} of ${a.signups}`} />
            <Stat label="Auto-promotions" value={a.autoPromotions} sub="from waitlist, no organiser needed" />
            <Stat label="Self-withdrawals" value={a.selfServiceWithdrawals} sub={`of ${a.withdrawals} withdrawals`} />
            <Stat label="Teams generated" value={a.teamsGenerated} sub={`${a.scorecardsScanned} scorecards scanned`} />
          </div>
        </>
      )}
    </section>
  );
}
