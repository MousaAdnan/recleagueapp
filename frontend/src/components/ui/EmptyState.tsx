import type { ReactNode } from 'react';

/** An empty page of the book. Say something specific ("No one has padded up yet"). */
export default function EmptyState({ children, action }: { children: ReactNode; action?: ReactNode }) {
  return (
    <div className="px-5 py-8 text-center">
      <p className="font-display italic text-[17px] text-muted">{children}</p>
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}
