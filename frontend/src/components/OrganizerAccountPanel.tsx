import { useState } from 'react';
import { changePassword, createOrganizer } from '../api';

function Feedback({ ok, error }: { ok: string | null; error: string | null }) {
  if (error) return <p className="text-[12px] mt-2" style={{ color: '#EF4444' }}>{error}</p>;
  if (ok) return <p className="text-[12px] mt-2 font-semibold" style={{ color: '#1B5E3B' }}>{ok}</p>;
  return null;
}

/** Change your own password, or add another organiser. */
export default function OrganizerAccountPanel() {
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [pwOk, setPwOk] = useState<string | null>(null);
  const [pwErr, setPwErr] = useState<string | null>(null);

  const [newUser, setNewUser] = useState('');
  const [newPass, setNewPass] = useState('');
  const [addOk, setAddOk] = useState<string | null>(null);
  const [addErr, setAddErr] = useState<string | null>(null);

  async function submitPassword(e: React.FormEvent) {
    e.preventDefault();
    setPwOk(null);
    setPwErr(null);
    try {
      await changePassword(current, next);
      setCurrent('');
      setNext('');
      setPwOk('Password changed.');
    } catch (err: unknown) {
      setPwErr(err instanceof Error ? err.message : 'Could not change password');
    }
  }

  async function submitOrganizer(e: React.FormEvent) {
    e.preventDefault();
    setAddOk(null);
    setAddErr(null);
    try {
      await createOrganizer(newUser, newPass);
      setAddOk(`${newUser} can now log in as an organiser.`);
      setNewUser('');
      setNewPass('');
    } catch (err: unknown) {
      setAddErr(err instanceof Error ? err.message : 'Could not add organiser');
    }
  }

  return (
    <section className="mt-12 grid sm:grid-cols-2 gap-6">
      <form onSubmit={submitPassword} className="p-5 space-y-3" style={{ border: '1px solid #E8DFD0', background: 'white' }}>
        <p className="font-scoreboard text-[13px] tracking-[0.2em]" style={{ color: '#1a1208' }}>Change password</p>
        <input type="password" className="field-input" placeholder="Current password" autoComplete="current-password"
          value={current} onChange={(e) => setCurrent(e.target.value)} required />
        <input type="password" className="field-input" placeholder="New password (10+ characters)" autoComplete="new-password"
          minLength={10} value={next} onChange={(e) => setNext(e.target.value)} required />
        <button type="submit" className="btn-outline">Update</button>
        <Feedback ok={pwOk} error={pwErr} />
      </form>

      <form onSubmit={submitOrganizer} className="p-5 space-y-3" style={{ border: '1px solid #E8DFD0', background: 'white' }}>
        <p className="font-scoreboard text-[13px] tracking-[0.2em]" style={{ color: '#1a1208' }}>Add an organiser</p>
        <input className="field-input" placeholder="Username" autoComplete="off"
          value={newUser} onChange={(e) => setNewUser(e.target.value)} required />
        <input type="password" className="field-input" placeholder="Password (10+ characters)" autoComplete="new-password"
          minLength={10} value={newPass} onChange={(e) => setNewPass(e.target.value)} required />
        <button type="submit" className="btn-outline">Add</button>
        <Feedback ok={addOk} error={addErr} />
      </form>
    </section>
  );
}
