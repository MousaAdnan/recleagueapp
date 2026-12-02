import type { ReactNode } from 'react';
import SectionHeader from './SectionHeader';

/** A ruled page of the book: white sheet, hairline edge, optional section head. */
export default function Panel({
  title,
  badge,
  children,
  className = '',
  id,
}: {
  title?: string;
  badge?: ReactNode;
  children: ReactNode;
  className?: string;
  id?: string;
}) {
  return (
    <section id={id} className={`bg-white border border-rule overflow-hidden ${className}`}>
      {title && <SectionHeader title={title} badge={badge} />}
      {children}
    </section>
  );
}
