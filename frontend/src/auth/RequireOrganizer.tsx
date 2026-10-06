import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from './useAuth';

/** Sends anyone who isn't logged in as an organizer to the login page, then back here. */
export default function RequireOrganizer({ children }: { children: React.ReactNode }) {
  const { isOrganizer, loading } = useAuth();
  const location = useLocation();
  if (loading) return null;
  if (!isOrganizer) {
    return <Navigate to={`/login?next=${encodeURIComponent(location.pathname)}`} replace />;
  }
  return <>{children}</>;
}
