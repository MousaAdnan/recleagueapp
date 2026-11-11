import { useEffect, useState } from 'react';
import type { Player } from '../types';
import { deletePlayer, fetchPlayers, renamePlayer } from '../api';
import { Button, EmptyState, Notice, Panel, Tag } from './ui';

/**
 * The roster, kept like the front page of the book: names in a ruled list, corrected in
 * place. Players with history can be renamed but not deleted (the server says why).
 */
export default function RosterPanel() {
  const [players, setPlayers] = useState<Player[] | null>(null);
  const [editing, setEditing] = useState<number | null>(null);
  const [name, setName] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchPlayers()
      .then((list) => setPlayers([...list].sort((a, b) => a.name.localeCompare(b.name))))
      .catch((e) => setError(e instanceof Error ? e.message : 'Failed to load the roster'));
  }, []);

  async function save(p: Player) {
    setBusy(true);
    setError(null);
    try {
      const updated = await renamePlayer(p.id, name.trim());
      setPlayers((list) => list?.map((x) => (x.id === p.id ? updated : x)) ?? null);
      setEditing(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not rename');
    } finally {
      setBusy(false);
    }
  }

  async function remove(p: Player) {
    if (!window.confirm(`Delete ${p.name} from the roster? Their signups for upcoming matches are withdrawn.`)) return;
    setBusy(true);
    setError(null);
    try {
      await deletePlayer(p.id);
      setPlayers((list) => list?.filter((x) => x.id !== p.id) ?? null);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not delete');
    } finally {
      setBusy(false);
    }
  }

  return (
    <Panel title="Roster" className="mt-12" badge={players && <Tag tone="muted">{players.length} players</Tag>}>
      {error && <Notice kind="error" className="m-4">{error}</Notice>}
      {players && players.length === 0 && <EmptyState>No names in the book yet. They're added when someone signs up.</EmptyState>}
      {players && players.length > 0 && (
        <ul className="sm:columns-2 sm:gap-0">
          {players.map((p) => {
            const open = editing === p.id;
            return (
              <li key={p.id} className="break-inside-avoid flex items-center gap-3 px-5 py-2 min-h-[48px] border-b border-rule">
                {open ? (
                  <form className="flex-1 flex items-center gap-3" onSubmit={(e) => { e.preventDefault(); save(p); }}>
                    <input
                      className="field-input py-1"
                      value={name}
                      maxLength={100}
                      autoFocus
                      aria-label={`New name for ${p.name}`}
                      onChange={(e) => setName(e.target.value)}
                      onKeyDown={(e) => { if (e.key === 'Escape') setEditing(null); }}
                    />
                    <Button type="submit" variant="text" disabled={busy || !name.trim()}>Save</Button>
                    <Button variant="text" onClick={() => setEditing(null)} disabled={busy}>Cancel</Button>
                  </form>
                ) : (
                  <>
                    <span className="flex-1 min-w-0 truncate font-semibold text-ink">{p.name}</span>
                    <Button variant="text" onClick={() => { setEditing(p.id); setName(p.name); setError(null); }} disabled={busy}>
                      Rename
                    </Button>
                    <Button variant="text-danger" onClick={() => remove(p)} disabled={busy}>Delete</Button>
                  </>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </Panel>
  );
}
