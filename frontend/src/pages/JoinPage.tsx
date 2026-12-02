import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { joinLeague } from '../api';
import MembershipCard from '../components/MembershipCard';
import { Button, Notice, TextField } from '../components/ui';

const PENDING_CODE_KEY = 'pending_join_code';

/**
 * Reads the invite code from the link (#code=… preferred, ?code=… accepted), keeps it for
 * the trip through login, and takes it out of the address bar. Never logged.
 */
function takeCodeFromUrl(): string | null {
  const fromHash = new URLSearchParams(window.location.hash.slice(1)).get('code');
  const fromQuery = new URLSearchParams(window.location.search).get('code');
  const code = (fromHash || fromQuery || '').trim();
  if (code) {
    try { sessionStorage.setItem(PENDING_CODE_KEY, code); } catch { /* storage blocked */ }
    window.history.replaceState(null, '', '/join');
    return code;
  }
  try { return sessionStorage.getItem(PENDING_CODE_KEY); } catch { return null; }
}

export default function JoinPage() {
  const { loading, isLoggedIn, isMember, email, displayName: currentName, refresh } = useAuth();
  const navigate = useNavigate();
  const [code] = useState(takeCodeFromUrl);
  // Until they type, suggest the part of their email before the @.
  const [typed, setTyped] = useState<string | null>(null);
  const name = typed ?? (email ? email.split('@')[0].slice(0, 60) : '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleJoin(e: React.FormEvent) {
    e.preventDefault();
    if (!code || busy) return;
    setBusy(true);
    setError(null);
    try {
      await joinLeague(code, name.trim());
      try { sessionStorage.removeItem(PENDING_CODE_KEY); } catch { /* ignore */ }
      await refresh();
      navigate('/', { replace: true });
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Could not join');
      setBusy(false);
    }
  }

  if (loading) return null;

  if (isMember) {
    return (
      <MembershipCard label="Membership" title="You're on the books">
        <p className="text-[15px] text-ink-soft mb-5">
          Signed in as <span className="font-semibold text-ink">{currentName ?? email}</span>. Nothing more to do here.
        </p>
        <Link to="/" className="btn-primary">To the matches</Link>
      </MembershipCard>
    );
  }

  if (!code) {
    return (
      <MembershipCard label="Membership" title="No invite code">
        <p className="text-[15px] text-ink-soft">
          Joining needs the invite link from the league's WhatsApp group. Ask an admin to send it again.
        </p>
      </MembershipCard>
    );
  }

  if (!isLoggedIn) {
    return (
      <MembershipCard label="Invitation" title="Join Dads v Lads">
        <p className="text-[15px] text-ink-soft mb-5">
          You've been sent the league's invite. Log in, or make an account (Google works), and you'll come
          straight back here.
        </p>
        <Link to="/login?next=/join" className="btn-primary w-full justify-center">Log in to join</Link>
        <p className="text-[13px] text-muted mt-4">
          New here? <Link to="/login?next=/join&mode=signup" className="underline underline-offset-2 text-ink">Create an account</Link>
        </p>
      </MembershipCard>
    );
  }

  return (
    <MembershipCard label="Invitation" title="Join Dads v Lads">
      <form onSubmit={handleJoin} className="space-y-4">
        <TextField
          label="Name in the book"
          value={name}
          onChange={(e) => setTyped(e.target.value)}
          maxLength={60}
          required
          hint="Shown next to your comments and moments. Use what the group calls you."
        />
        {error && <Notice kind="error">{error}</Notice>}
        <Button type="submit" variant="primary" className="w-full justify-center" disabled={busy || !name.trim()}>
          {busy ? 'Joining…' : 'Join the league'}
        </Button>
      </form>
    </MembershipCard>
  );
}
