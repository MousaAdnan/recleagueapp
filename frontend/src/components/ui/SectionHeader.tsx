import type { ReactNode } from 'react';

/** Section head of a scorebook panel: gold tick, Bebas title, over-dots, 2px ink rule. */
export default function SectionHeader({ title, badge }: { title: string; badge?: ReactNode }) {
  return (
    <div className="px-5 py-3 flex items-center justify-between gap-2 bg-cream border-b-2 border-ink">
      <div className="flex items-center gap-2 min-w-0">
        <span className="block w-[3px] h-4 shrink-0 bg-gold" />
        <h3 className="font-scoreboard text-[13px] tracking-[0.2em] text-ink truncate">{title}</h3>
        <span className="flex items-center gap-[3px] ml-2" aria-hidden>
          {Array.from({ length: 6 }).map((_, i) => (
            <span key={i} className="block w-[4px] h-[4px] rounded-full bg-gold opacity-30" />
          ))}
        </span>
      </div>
      {badge}
    </div>
  );
}
