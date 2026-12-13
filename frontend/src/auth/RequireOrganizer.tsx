import { Link, Navigate, useLocation } from 'react-router-dom';
import { useAuth } from './useAuth';
import MembershipCard from '../components/MembershipCard';

/**
 * Logged out: off to the login page, then back here. Logged in without the admin role: say
 * so (redirecting to login would just bounce straight back).
 */
export default function RequireOrganizer({ children }: { children: React.ReactNode }) {
  const { isLoggedIn, isOrganizer, loading } = useAuth();
  const location = useLocation();
  if (loading) return null;
  if (!isLoggedIn) {
    return <Navigate to={`/login?next=${encodeURIComponent(location.pathname)}`} replace />;
  }
  if (!isOrganizer) {
    return (
      <MembershipCard label="Pavilion" title="Admins only">
        <p className="text-[15px] text-ink-soft mb-5">
          This part of the book is kept by the league's admins. If you should be one, ask an admin to
          promote you from the members list.
        </p>
        <Link to="/" className="btn-primary">To the matches</Link>
      </MembershipCard>
    );
  }
  return <>{children}</>;
}
