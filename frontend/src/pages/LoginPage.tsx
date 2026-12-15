import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { AFTER_LOGIN_KEY } from '../auth/AuthProvider';
import { setDevToken, supabase } from '../lib/supabase';
import MembershipCard from '../components/MembershipCard';
import { Button, Notice, TextField } from '../components/ui';

/** Only lets the app navigate to its own pages after login, never to another site. */
function safeNext(next: string | null): string | null {
  // Browsers drop tabs/newlines and treat "\\" like "/" in URLs, so "/\t/evil.com" and
  // "/\\evil.com" would become another site. Refuse anything with them.
  // eslint-disable-next-line no-control-regex
  if (!next || !next.startsWith('/') || /[\u0000-\u001f\\]/.test(next) || next.startsWith('//')) return null;
  return next;
}

type Mode = 'login' | 'signup';

function readAfterLogin(): string | null {
  try {
    const v = sessionStorage.getItem(AFTER_LOGIN_KEY);
    sessionStorage.removeItem(AFTER_LOGIN_KEY);
    return safeNext(v);
  } catch {
    return null;
  }
}

/** Development only: paste a token from scripts/dev-token.mjs. Stripped from production builds. */
function DevLogin({ next }: { next: string }) {
  const [token, setToken] = useState('');
  return (
    <form
      className="mt-6 pt-4 border-t border-dashed border-rule space-y-2"
      onSubmit={(e) => {
        e.preventDefault();
        setDevToken(token.trim());
        window.location.assign(next);
      }}
    >
      <TextField label="Dev token (local only)" value={token} onChange={(e) => setToken(e.target.value)}
        placeholder="node scripts/dev-token.mjs …" autoComplete="off" />
      <Button type="submit" variant="text">Use dev token</Button>
    </form>
  );
}

export default function LoginPage() {
  const { isLoggedIn, isOrganizer, loading, login, signUp, loginWithGoogle, configured } = useAuth();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const requested = safeNext(params.get('next'));

  const [mode, setMode] = useState<Mode>(params.get('mode') === 'signup' ? 'signup' : 'login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [checkEmail, setCheckEmail] = useState(false);

  // Already logged in (or just back from Google): go where they were heading.
  useEffect(() => {
    if (loading || !isLoggedIn || busy) return;
    const dest = requested ?? readAfterLogin() ?? (isOrganizer ? '/admin' : '/');
    navigate(dest, { replace: true });
  }, [loading, isLoggedIn, isOrganizer, busy, requested, navigate]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      if (mode === 'login') {
        const me = await login(email.trim(), password);
        navigate(requested ?? (me?.organizer ? '/admin' : '/'), { replace: true });
      } else {
        const { needsConfirmation } = await signUp(email.trim(), password);
        if (needsConfirmation) {
          setCheckEmail(true);
          setBusy(false);
        } else {
          navigate(requested ?? '/', { replace: true });
        }
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Something went wrong');
      setBusy(false);
    }
  }

  async function handleGoogle() {
    setError(null);
    try {
      if (requested) sessionStorage.setItem(AFTER_LOGIN_KEY, requested);
    } catch {
      // storage blocked: they land on the home page instead
    }
    try {
      await loginWithGoogle();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Google login failed');
    }
  }

  const tab = (m: Mode, label: string) => (
    <button
      type="button"
      onClick={() => { setMode(m); setError(null); setCheckEmail(false); }}
      aria-pressed={mode === m}
      className={`font-scoreboard text-[15px] tracking-[0.2em] pb-1 -mb-[2px] border-b-2 transition-colors ${
        mode === m ? 'text-ink border-orange' : 'text-muted border-transparent hover:text-ink'
      }`}
    >
      {label}
    </button>
  );

  return (
    <MembershipCard label="Members" title={mode === 'login' ? 'Log in' : 'Create an account'}>
      <div className="flex gap-6 border-b-2 border-rule mb-5">
        {tab('login', 'Log in')}
        {tab('signup', 'New account')}
      </div>

      {!configured && (
        <Notice kind="info" className="mb-5">Login isn't set up on this site yet.</Notice>
      )}

      {checkEmail ? (
        <Notice kind="success">
          Check {email.trim() || 'your inbox'} for a confirmation link, then log in here.
        </Notice>
      ) : (
        <form onSubmit={handleSubmit} className="space-y-4">
          <TextField label="Email" type="email" autoComplete="email" value={email}
            onChange={(e) => setEmail(e.target.value)} required />
          <TextField label="Password" type="password" value={password}
            autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
            minLength={mode === 'signup' ? 8 : undefined}
            hint={mode === 'signup' ? 'At least 8 characters.' : undefined}
            onChange={(e) => setPassword(e.target.value)} required />
          {error && <Notice kind="error">{error}</Notice>}
          <Button type="submit" variant="primary" className="w-full justify-center" disabled={busy || !supabase}>
            {busy ? 'One moment…' : mode === 'login' ? 'Log in' : 'Create account'}
          </Button>
        </form>
      )}

      <div className="flex items-center gap-3 my-5" aria-hidden>
        <span className="flex-1 h-px bg-rule" />
        <span className="font-scoreboard text-[11px] tracking-[0.3em] text-muted">or</span>
        <span className="flex-1 h-px bg-rule" />
      </div>
      <Button variant="outline" className="w-full justify-center" onClick={handleGoogle} disabled={!supabase}>
        Continue with Google
      </Button>

      <p className="text-[13px] text-muted mt-6 leading-relaxed">
        No account needed to sign up for a match. An account lets you join the league with the
        invite link and post under your own name. <Link to="/" className="underline underline-offset-2 text-ink">Back to matches</Link>
      </p>

      {import.meta.env.DEV && !supabase && <DevLogin next={requested ?? '/'} />}
    </MembershipCard>
  );
}
