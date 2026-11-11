import type { ReactNode } from 'react';

type Tone = 'ink' | 'gold' | 'muted' | 'orange' | 'pitch' | 'red';

const TONE: Record<Tone, string> = {
  ink: 'border-ink text-ink',
  gold: 'border-gold text-ink bg-notice-bg',
  muted: 'border-rule text-muted',
  orange: 'border-orange text-orange',
  pitch: 'border-pitch-mid text-pitch-mid',
  red: 'border-ball text-ball',
};

/** Square Bebas label: MEMBER, GUEST, ADMIN, WAITLIST, a player's name on a moment. */
export default function Tag({ children, tone = 'ink', title }: { children: ReactNode; tone?: Tone; title?: string }) {
  return (
    <span
      title={title}
      className={`inline-flex items-center px-1.5 pt-[2px] pb-[1px] border font-scoreboard text-[11px] leading-none tracking-[0.15em] whitespace-nowrap ${TONE[tone]}`}
    >
      {children}
    </span>
  );
}
