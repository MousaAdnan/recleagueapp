import type { ReactNode } from 'react';

type Kind = 'error' | 'info' | 'success';

const KIND: Record<Kind, string> = {
  error: 'bg-error-bg border-error-rule text-error-ink',
  info: 'bg-notice-bg border-notice-rule text-notice-ink',
  success: 'bg-success-bg border-success-rule text-success-ink',
};

/** A slip tucked into the book: errors in ball red, notices in gold, done in pitch green. */
export default function Notice({ kind = 'info', children, className = '' }: { kind?: Kind; children: ReactNode; className?: string }) {
  return (
    <div role={kind === 'error' ? 'alert' : 'status'} className={`px-4 py-3 text-sm border ${KIND[kind]} ${className}`}>
      {children}
    </div>
  );
}
