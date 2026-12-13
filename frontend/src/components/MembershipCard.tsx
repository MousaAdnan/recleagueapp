import type { ReactNode } from 'react';

/**
 * The club membership card: one narrow ruled panel on cream, the league wordmark on top,
 * a dateline label and an italic headline. Used by login and join.
 */
export default function MembershipCard({
  label,
  title,
  children,
}: {
  label: string;
  title: string;
  children: ReactNode;
}) {
  return (
    <main className="page-enter max-w-[400px] mx-auto px-4 py-10 sm:py-14">
      <div className="bg-white border border-rule">
        <div className="bg-pitch px-6 pt-5 pb-4 border-b-2 border-gold">
          <p className="font-display font-bold text-[15px] tracking-wider text-gold leading-none">
            DADS <span className="text-gold/60">v</span> <span className="text-white">LADS</span>
          </p>
          <p className="font-scoreboard text-[10px] tracking-[0.32em] text-pitch-muted mt-1">Cricket League · Members</p>
        </div>
        <div className="px-6 pt-5 pb-6">
          <p className="font-scoreboard text-[11px] tracking-[0.3em] text-muted">{label}</p>
          <h1 className="font-display italic font-bold text-[30px] leading-tight text-ink pb-3 mb-5 border-b-2 border-ink">
            {title}
          </h1>
          {children}
        </div>
      </div>
    </main>
  );
}
