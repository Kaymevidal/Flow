import { useEffect, useRef } from 'react';
import type { Task, TaskStatus } from '../api/types';
import type { ListState } from './listState';
import { TaskItem } from './TaskItem';

interface Props {
  status: TaskStatus;
  list: ListState;
  today: string;
  pending: ReadonlySet<string>;
  onToggle: (task: Task) => void;
  onOpen: (task: Task, opener: HTMLElement) => void;
  onRetry: () => void;
  onLoadMore: () => void;
  /** Where focus goes when the list empties under it. */
  onFocusLost: () => void;
}

export function TaskList({ status, list, today, pending, onToggle, onOpen, onRetry, onLoadMore, onFocusLost }: Props) {
  const ul = useRef<HTMLUListElement>(null);
  const toggled = useRef<{ id: string; index: number } | undefined>(undefined);

  // A completed task leaves the list together with the focused button; focus moves to its neighbour.
  useEffect(() => {
    const last = toggled.current;
    if (!last || list.items.some((task) => task.id === last.id)) return;
    toggled.current = undefined;
    const focused = document.activeElement;
    if (focused && focused !== document.body) return;
    const buttons = ul.current?.querySelectorAll<HTMLElement>('[data-toggle]');
    const next = buttons?.[Math.min(last.index, buttons.length - 1)];
    if (next) next.focus();
    else onFocusLost();
  }, [list.items, onFocusLost]);

  /** Ids on screen when more were asked for. */
  const beforeMore = useRef<Set<string> | undefined>(undefined);

  // With the last page the focused "Carregar mais" goes away; focus moves to the first task it brought.
  useEffect(() => {
    const before = beforeMore.current;
    if (!before || list.loading || list.loadingMore) return;
    beforeMore.current = undefined;
    if (list.hasMore || list.moreError) return;
    const focused = document.activeElement;
    if (focused && focused !== document.body) return;
    const index = list.items.findIndex((task) => !before.has(task.id));
    ul.current?.querySelectorAll<HTMLElement>('[data-open]')[index]?.focus();
  }, [list]);

  function loadMore() {
    if (list.loading || list.loadingMore) return;
    beforeMore.current = new Set(list.items.map((task) => task.id));
    onLoadMore();
  }

  const known = list.total !== undefined;

  return (
    <>
      {list.error && (
        <div className="notice flex flex-wrap items-center justify-between gap-2">
          <span role="alert">{list.error}</span>
          <button type="button" className="btn" onClick={onRetry}>Tentar novamente</button>
        </div>
      )}
      {!known && list.loading && <p role="status" className="py-6 text-center text-muted">Carregando…</p>}
      {known && list.items.length === 0 && !list.hasMore && !list.loading && !list.error && (
        <p className="py-10 text-center text-muted">
          {status === 'OPEN' ? 'Nenhuma tarefa pendente.' : 'Nenhuma tarefa concluída ainda.'}
        </p>
      )}
      {list.items.length > 0 && (
        <ul
          ref={ul}
          role="list"
          aria-label={status === 'OPEN' ? 'Tarefas pendentes' : 'Tarefas concluídas'}
          className="overflow-hidden rounded-lg border border-line bg-surface"
        >
          {list.items.map((task, index) => (
            <TaskItem
              key={task.id}
              task={task}
              today={today}
              busy={pending.has(task.id)}
              onToggle={(chosen) => {
                toggled.current = { id: chosen.id, index };
                onToggle(chosen);
              }}
              onOpen={onOpen}
            />
          ))}
        </ul>
      )}
      {list.moreError && <div role="alert" className="notice">{list.moreError}</div>}
      {list.hasMore && (
        <button type="button" className="btn self-center" aria-disabled={list.loading || list.loadingMore} onClick={loadMore}>
          Carregar mais
        </button>
      )}
    </>
  );
}
