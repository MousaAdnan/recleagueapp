import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { getGuestName, saveGuestName } from '../auth/session';
import { useLeague } from '../lib/useLeague';
import { Button, Notice } from './ui';

/**
 * The bit under a ledger where you add an entry. Members write under their own name;
 * guests give a name once (remembered in this browser) when the league allows it.
 */
export default function PostComposer({
  matchId,
  maxLength,
  placeholder,
  action,
  extra,
  onSubmit,
}: {
  matchId: number;
  maxLength: number;
  placeholder: string;
  action: string;
  extra?: React.ReactNode;
  onSubmit: (body: string, guestName: string | undefined) => Promise<void>;
}) {
  const { isMember, isLoggedIn, displayName, loading } = useAuth();
  const league = useLeague();
  const [body, setBody] = useState('');
  const [name, setName] = useState(getGuestName);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (loading || !league) return null;

  if (!isMember && !league.guestsEnabled) {
    return (
      <p className="px-5 py-4 text-[14px] text-muted border-t border-rule bg-cream">
        {isLoggedIn
          ? 'Posting is for league members. Ask an admin for the invite link.'
          : <><Link to={`/login?next=/match/${matchId}`} className="underline underline-offset-2 text-ink">Log in</Link> to have your say.</>}
      </p>
    );
  }

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (busy || !body.trim()) return;
    setBusy(true);
    setError(null);
    try {
      const guestName = isMember ? undefined : name.trim();
      if (guestName) saveGuestName(guestName);
      await onSubmit(body.trim(), guestName);
      setBody('');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not post that');
    } finally {
      setBusy(false);
    }
  }

  const left = maxLength - body.length;

  return (
    <form onSubmit={submit} className="px-5 py-4 border-t border-rule bg-cream space-y-3">
      <textarea
        className="field-input resize-y min-h-[72px]"
        placeholder={placeholder}
        value={body}
        maxLength={maxLength}
        onChange={(e) => setBody(e.target.value)}
        aria-label={placeholder}
      />
      {extra}
      <div className="flex flex-wrap items-center gap-3">
        {isMember ? (
          <span className="font-scoreboard text-[13px] tracking-[0.15em] text-muted">
            As <span className="text-ink">{displayName}</span>
          </span>
        ) : (
          <input
            className="field-input max-w-[220px]"
            placeholder="Your name"
            aria-label="Your name"
            value={name}
            maxLength={60}
            onChange={(e) => setName(e.target.value)}
            required
          />
        )}
        <Button type="submit" variant="outline" disabled={busy || !body.trim() || (!isMember && !name.trim())}>
          {busy ? 'Posting…' : action}
        </Button>
        {left < 60 && (
          <span className={`font-scoreboard text-[13px] tabular-nums ${left < 10 ? 'text-ball' : 'text-muted'}`}>{left}</span>
        )}
      </div>
      {!isMember && (
        <p className="text-[12px] text-muted">
          Posting as a guest. This browser can remove it later.{' '}
          {!isLoggedIn && <Link to={`/login?next=/match/${matchId}`} className="underline underline-offset-2">Log in</Link>}
        </p>
      )}
      {error && <Notice kind="error">{error}</Notice>}
    </form>
  );
}
