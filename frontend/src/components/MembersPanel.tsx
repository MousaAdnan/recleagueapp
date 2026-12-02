import { useEffect, useState } from 'react';
import {
  changeMemberRole, fetchInviteCode, fetchMembers, inviteLink, removeMember, rotateInviteCode,
  type Member,
} from '../api';
import { copyText } from '../share';
import { formatDate } from '../utils';
import { Button, EmptyState, Notice, Panel, Tag } from './ui';

/** The club register: who has joined, their role, and the invite link. Admins only. */
export default function MembersPanel() {
  const [members, setMembers] = useState<Member[] | null>(null);
  const [code, setCode] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [rotating, setRotating] = useState(false);
  const [copied, setCopied] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([fetchMembers(), fetchInviteCode()])
      .then(([m, c]) => { setMembers(m); setCode(c); })
      .catch((e) => setError(e instanceof Error ? e.message : 'Failed to load members'));
  }, []);

  const adminCount = members?.filter((m) => m.role === 'ADMIN').length ?? 0;

  async function act(id: number, fn: () => Promise<void>) {
    setBusyId(id);
    setError(null);
    try {
      await fn();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'That did not work');
    } finally {
      setBusyId(null);
    }
  }

  function setRole(m: Member, role: Member['role']) {
    act(m.id, async () => {
      const updated = await changeMemberRole(m.id, role);
      setMembers((list) => list?.map((x) => (x.id === m.id ? updated : x)) ?? null);
    });
  }

  function remove(m: Member) {
    if (!window.confirm(`Take ${m.displayName} off the register? They can rejoin with the invite link.`)) return;
    act(m.id, async () => {
      await removeMember(m.id);
      setMembers((list) => list?.filter((x) => x.id !== m.id) ?? null);
    });
  }

  async function rotate() {
    if (!window.confirm('Make a new invite link? The old one stops working straight away.')) return;
    setRotating(true);
    setError(null);
    try {
      setCode(await rotateInviteCode());
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not make a new link');
    } finally {
      setRotating(false);
    }
  }

  async function copy() {
    if (code && (await copyText(inviteLink(code)))) {
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    }
  }

  return (
    <Panel title="Members" className="mt-12" badge={members && <Tag tone="muted">{members.length} on the books</Tag>}>
      {/* Invite link */}
      <div className="px-5 py-4 bg-cream border-b border-rule">
        <p className="field-label">Invite link</p>
        <div className="flex flex-col sm:flex-row sm:items-center gap-3">
          <code className="flex-1 min-w-0 truncate text-[13px] text-ink-soft bg-white border border-rule px-3 py-2">
            {code ? inviteLink(code) : '…'}
          </code>
          <div className="flex items-center gap-4 shrink-0">
            <Button variant="outline" onClick={copy} disabled={!code}>{copied ? '✓ Copied' : 'Copy link'}</Button>
            <Button variant="text-danger" onClick={rotate} disabled={rotating || !code}>
              {rotating ? 'Rotating…' : 'New link'}
            </Button>
          </div>
        </div>
        <p className="text-[12px] text-muted mt-2">
          Post it in the WhatsApp group. Anyone with it can join as a member; only an admin can make someone an admin.
        </p>
      </div>

      {error && <Notice kind="error" className="m-4">{error}</Notice>}

      {members && members.length === 0 && (
        <EmptyState>Nobody has signed the register yet.</EmptyState>
      )}

      {members && members.length > 0 && (
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-cream-3">
                <th className="px-5 py-2.5 text-left font-scoreboard text-[11px] tracking-[0.2em] text-muted">Name</th>
                <th className="px-3 py-2.5 text-left font-scoreboard text-[11px] tracking-[0.2em] text-muted">Role</th>
                <th className="px-3 py-2.5 text-right font-scoreboard text-[11px] tracking-[0.2em] text-muted whitespace-nowrap">Joined</th>
                <th className="px-5 py-2.5"><span className="sr-only">Actions</span></th>
              </tr>
            </thead>
            <tbody className="stagger-children">
              {members.map((m) => {
                const lastAdmin = m.role === 'ADMIN' && adminCount <= 1;
                const busy = busyId === m.id;
                return (
                  <tr key={m.id} className="border-b border-rule last:border-b-0 align-top">
                    <td className="px-5 py-3">
                      <p className="font-semibold text-ink">{m.displayName}</p>
                      {m.email && <p className="text-[12px] text-muted truncate max-w-[220px]" title={m.email}>{m.email}</p>}
                    </td>
                    <td className="px-3 py-3">
                      <Tag tone={m.role === 'ADMIN' ? 'gold' : 'muted'}>{m.role === 'ADMIN' ? 'Admin' : 'Member'}</Tag>
                    </td>
                    <td className="px-3 py-3 text-right font-scoreboard text-[14px] text-muted tabular-nums whitespace-nowrap">
                      {formatDate(m.joinedAt)}
                    </td>
                    <td className="px-5 py-2">
                      <div className="flex justify-end gap-4 whitespace-nowrap">
                        {m.role === 'MEMBER' ? (
                          <Button variant="text" onClick={() => setRole(m, 'ADMIN')} disabled={busy}>Make admin</Button>
                        ) : (
                          <Button variant="text" onClick={() => setRole(m, 'MEMBER')} disabled={busy || lastAdmin}
                            title={lastAdmin ? 'The league needs at least one admin' : undefined}>
                            Make member
                          </Button>
                        )}
                        <Button variant="text-danger" onClick={() => remove(m)} disabled={busy || lastAdmin}
                          title={lastAdmin ? 'The league needs at least one admin' : undefined}>
                          Remove
                        </Button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </Panel>
  );
}
