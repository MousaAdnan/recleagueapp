import { useState } from 'react';
import { supabase } from '../lib/supabase';

/** Change your own password (email accounts). New admins are promoted from the Members list. */
export default function OrganizerAccountPanel() {
  const [next, setNext] = useState('');
  const [confirm, setConfirm] = useState('');
  const [ok, setOk] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setOk(null);
    setError(null);
    if (next !== confirm) { setError("Passwords don't match."); return; }
    if (!supabase) { setError('Organiser login is not set up.'); return; }
    const { error: err } = await supabase.auth.updateUser({ password: next });
    if (err) { setError(err.message); return; }
    setNext('');
    setConfirm('');
    setOk('Password changed.');
  }

  return (
    <section className="mt-12 grid sm:grid-cols-2 gap-6">
      <form onSubmit={submit} className="p-5 space-y-3" style={{ border: '1px solid var(--border)', background: 'white' }}>
        <p className="font-scoreboard text-[13px] tracking-[0.2em]" style={{ color: 'var(--text-dark)' }}>Change password</p>
        <input type="password" className="field-input" placeholder="New password" autoComplete="new-password"
          minLength={12} value={next} onChange={(e) => setNext(e.target.value)} required />
        <input type="password" className="field-input" placeholder="Repeat new password" autoComplete="new-password"
          minLength={12} value={confirm} onChange={(e) => setConfirm(e.target.value)} required />
        <button type="submit" className="btn-outline">Update</button>
        {error && <p className="text-[12px]" style={{ color: 'var(--ball-red)' }}>{error}</p>}
        {ok && <p className="text-[12px] font-semibold" style={{ color: 'var(--pitch-mid)' }}>{ok}</p>}
      </form>

      <div className="p-5 text-sm space-y-2 bg-white border border-rule text-muted">
        <p className="font-scoreboard text-[13px] tracking-[0.2em] text-ink">Adding an admin</p>
        <p>
          Send them the invite link from Members. Once they have joined, choose <strong>Make admin</strong> next
          to their name. Admins can do everything you can, including making more admins.
        </p>
      </div>
    </section>
  );
}
