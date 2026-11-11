import { useEffect, useState } from 'react';
import type { Player, Post } from '../types';
import { canRemoveAsGuest, createPost, deletePost, fetchPosts } from '../api';
import { useAuth } from '../auth/useAuth';
import PlayerCombobox from './PlayerCombobox';
import PostComposer from './PostComposer';
import { Button, EmptyState, Notice, Panel, Tag } from './ui';

/**
 * Memorable moments as entries on the honours board: an italic line under a gold rule,
 * with the player it's about and who recorded it.
 */
export default function MomentsBoard({
  matchId,
  players,
  onChange,
}: {
  matchId: number;
  players: Player[];
  onChange?: (moments: Post[]) => void;
}) {
  const { isOrganizer } = useAuth();
  const [moments, setMoments] = useState<Post[] | null>(null);
  const [playerId, setPlayerId] = useState(0);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchPosts(matchId, 'moments')
      .then((list) => { setMoments(list); onChange?.(list); })
      .catch((e) => setError(e instanceof Error ? e.message : 'Failed to load moments'));
    // onChange is a callback from the parent; reloading only on match change is intended.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [matchId]);

  function update(next: Post[]) {
    setMoments(next);
    onChange?.(next);
  }

  async function add(body: string, guestName: string | undefined) {
    const post = await createPost(matchId, 'moments', { body, authorName: guestName, playerId: playerId || null });
    update([...(moments ?? []), post]);
    setPlayerId(0);
  }

  async function remove(p: Post) {
    if (!window.confirm('Remove this moment?')) return;
    try {
      await deletePost(matchId, 'moments', p.id);
      update((moments ?? []).filter((m) => m.id !== p.id));
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not remove it');
    }
  }

  return (
    <Panel title="Memorable Moments" badge={moments && moments.length > 0 && <Tag tone="gold">{moments.length}</Tag>}>
      {moments && moments.length === 0 && <EmptyState>Nothing on the honours board yet. Who did something worth remembering?</EmptyState>}
      {moments && moments.length > 0 && (
        <ol className="stagger-children px-5 py-2">
          {moments.map((m) => (
            <li key={m.id} className="py-3 border-b border-rule last:border-b-0">
              <div className="border-l-[3px] border-gold pl-4">
                <p className="font-display italic text-[19px] leading-snug text-ink whitespace-pre-line break-words">{m.body}</p>
                <div className="flex flex-wrap items-center gap-2 mt-2">
                  {m.player && <Tag tone="gold">{m.player.name}</Tag>}
                  <span className="font-scoreboard text-[12px] tracking-[0.15em] text-muted">
                    Recorded by {m.authorName}{m.guest ? ' · guest' : ''}
                  </span>
                  {(m.mine || canRemoveAsGuest('moments', m.id) || isOrganizer) && (
                    <Button variant="text-danger" className="ml-auto" onClick={() => remove(m)}>Remove</Button>
                  )}
                </div>
              </div>
            </li>
          ))}
        </ol>
      )}
      {error && <Notice kind="error" className="m-4">{error}</Notice>}
      <PostComposer
        matchId={matchId}
        maxLength={280}
        placeholder="One line for the board: what happened?"
        action="Add moment"
        onSubmit={add}
        extra={
          <div className="max-w-[260px]">
            <label className="field-label">Who was it? (optional)</label>
            <PlayerCombobox players={players} value={playerId} onChange={setPlayerId} allowCreate={false} />
          </div>
        }
      />
    </Panel>
  );
}
