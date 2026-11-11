import { useState } from 'react';
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { Notice } from '../components/ui';

/** Only lets the app navigate to its own pages after login, never to another site. */
function safeNext(next: string | null): string {
  return next && next.startsWith('/') && !next.startsWith('//') ? next : '/admin';
}

export default function LoginPage() {
  const { isOrganizer, login, configured } = useAuth();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const next = safeNext(params.get('next'));

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (isOrganizer && !busy) return <Navigate to={next} replace />;

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      await login(email.trim(), password);
      navigate(next, { replace: true });
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Login failed');
      setBusy(false);
    }
  }

  return (
    <main className="page-enter max-w-sm mx-auto px-4 sm:px-6 py-12">
      <div className="border-b-2 border-[var(--text-dark)] pb-3 mb-8">
        <p className="font-scoreboard text-[11px] tracking-[0.3em] mb-0.5" style={{ color: 'var(--gold)' }}>
          Organiser
        </p>
        <h1 className="font-display font-bold text-[32px] leading-tight text-[var(--text-dark)]">Log in</h1>
      </div>

      <p className="text-sm mb-6" style={{ color: 'var(--text-muted)' }}>
        Players don't need an account — sign up for matches straight from the match page.
      </p>

      {!configured && (
        <div className="px-4 py-3 text-sm mb-6" style={{ border: '1px solid var(--border)', background: 'white', color: 'var(--text-muted)' }}>
          Organiser login isn't set up on this site yet.
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="field-label" htmlFor="email">Email</label>
          <input
            id="email"
            type="email"
            className="field-input"
            autoComplete="username"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </div>
        <div>
          <label className="field-label" htmlFor="password">Password</label>
          <input
            id="password"
            type="password"
            className="field-input"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        </div>
        {error && (
          <Notice kind="error" className="px-4 py-3">
            {error}
          </Notice>
        )}
        <button type="submit" disabled={busy || !configured} className="btn-primary w-full">
          {busy ? 'Logging in…' : 'Log in'}
        </button>
      </form>
    </main>
  );
}
