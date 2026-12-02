import type { MatchReport as Report } from '../report';
import ShareButtons from './ShareButtons';
import { Panel } from './ui';

/**
 * The match report as a newspaper column: a dateline, an italic headline, the result
 * pulled out between rules like a scoreline, then the copy and the moments as quotes.
 */
export default function MatchReport({ report }: { report: Report }) {
  return (
    <Panel title="Match Report">
      <article className="px-5 sm:px-8 py-6 max-w-[680px]">
        <p className="font-scoreboard text-[12px] tracking-[0.3em] text-muted">{report.dateline}</p>
        <h2 className="font-display italic font-bold text-[30px] sm:text-[38px] leading-[1.05] text-ink mt-1">
          {report.headline}
        </h2>

        {report.scoreline && report.scoreline !== report.headline && (
          <p className="my-5 py-2 border-y-2 border-ink font-scoreboard text-[26px] sm:text-[30px] tracking-[0.06em] text-ink">
            {report.scoreline}
          </p>
        )}

        {report.lines.length > 0 && (
          <div className="space-y-2 text-[16px] leading-relaxed text-ink-soft sm:columns-2 sm:gap-8 [&>p]:break-inside-avoid">
            {report.lines.map((line) => <p key={line}>{line}</p>)}
          </div>
        )}

        {report.moments.length > 0 && (
          <div className="mt-6 pt-4 border-t border-rule space-y-3">
            <p className="font-scoreboard text-[12px] tracking-[0.3em] text-muted">From the honours board</p>
            {report.moments.map((m) => (
              <blockquote key={m} className="border-l-[3px] border-gold pl-4 font-display italic text-[18px] leading-snug text-ink">
                {m}
              </blockquote>
            ))}
          </div>
        )}
      </article>
      <div className="px-5 py-3 border-t border-rule bg-cream">
        <ShareButtons text={report.text} label="Copy report" />
      </div>
    </Panel>
  );
}
