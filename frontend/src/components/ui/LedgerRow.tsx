import type { ReactNode } from 'react';

/**
 * One line in a ruled ledger: a hairline under each entry, content left, optional
 * plain-text actions right. Used for comments, the members register and the roster.
 */
export default function LedgerRow({
  children,
  actions,
  className = '',
}: {
  children: ReactNode;
  actions?: ReactNode;
  className?: string;
}) {
  return (
    <li className={`px-5 py-3 flex items-start gap-4 border-b border-rule last:border-b-0 ${className}`}>
      <div className="flex-1 min-w-0">{children}</div>
      {actions && <div className="shrink-0 flex items-center gap-3">{actions}</div>}
    </li>
  );
}
