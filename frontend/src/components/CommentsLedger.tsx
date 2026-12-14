import { useEffect, useState } from 'react';
import type { Post } from '../types';
import { canRemoveAsGuest, createPost, deletePost, fetchPosts } from '../api';
import { useAuth } from '../auth/useAuth';
import { formatDateline } from '../utils';
import PostComposer from './PostComposer';
import { Button, EmptyState, LedgerRow, Notice, Panel, Tag } from './ui';

/** "From the boundary": the match's comments as a ruled ledger, oldest first. */
export default function CommentsLedger({ matchId }: { matchId: number }) {
  const { isOrganizer } = useAuth();
  const [comments, setComments] = useState<Post[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchPosts(matchId, 'comments')
      .then(setComments)
      .catch((e) => setError(e instanceof Error ? e.message : 'Failed to load comments'));
  }, [matchId]);

  async function add(body: string, guestName: string | undefined) {
    const post = await createPost(matchId, 'comments', { body, authorName: guestName });
    setComments((c) => [...(c ?? []), post]);
  }

  async function remove(p: Post) {
    if (!window.confirm('Remove this comment?')) return;
    try {
      await deletePost(matchId, 'comments', p.id);
      setComments((c) => (c ?? []).filter((x) => x.id !== p.id));
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not remove it');
    }
  }

  return (
    <Panel title="From the Boundary" badge={comments && comments.length > 0 && <Tag tone="muted">{comments.length}</Tag>}>
      {comments && comments.length === 0 && <EmptyState>Quiet on the boundary. Say something.</EmptyState>}
      {comments && comments.length > 0 && (
        <ul className="stagger-children">
          {comments.map((c) => (
            <LedgerRow
              key={c.id}
              actions={(c.mine || canRemoveAsGuest('comments', c.id) || isOrganizer) && (
                <Button variant="text-danger" onClick={() => remove(c)}>Remove</Button>
              )}
            >
              <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1 mb-1">
                <span className="font-scoreboard text-[16px] tracking-[0.08em] text-ink">{c.authorName}</span>
                <Tag tone={c.guest ? 'muted' : 'pitch'}>{c.guest ? 'Guest' : 'Member'}</Tag>
                <span className="font-scoreboard text-[12px] tracking-[0.15em] text-muted">{formatDateline(c.createdAt)}</span>
              </div>
              <p className="text-[15px] leading-relaxed text-ink-soft whitespace-pre-line break-words">{c.body}</p>
            </LedgerRow>
          ))}
        </ul>
      )}
      {error && <Notice kind="error" className="m-4">{error}</Notice>}
      <PostComposer matchId={matchId} maxLength={1000} placeholder="Add to the thread" action="Post" onSubmit={add} />
    </Panel>
  );
}
