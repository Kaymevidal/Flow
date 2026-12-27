import { useCallback, useEffect, useRef, useState } from 'react';
import { errorMessage, kindOf } from '../api/errors';
import { completeTask, createTask, getTask, listTasks, PAGE_SIZE, reopenTask, updateTask } from '../api/tasks';
import type { Task, TaskInput, TaskStatus } from '../api/types';
import { EMPTY_LIST, mergeById, type ListState } from './listState';

const STATUSES: TaskStatus[] = ['OPEN', 'COMPLETED'];

export type Lists = Record<TaskStatus, ListState>;

/** All task data of one session. It lives and dies with the component that calls it. */
export function useTasks(onExpired: () => void) {
  const [lists, setLists] = useState<Lists>({ OPEN: EMPTY_LIST, COMPLETED: EMPTY_LIST });
  const listsRef = useRef(lists);
  const [pending, setPending] = useState<ReadonlySet<string>>(new Set());
  const pendingRef = useRef(new Set<string>());
  const [announcement, setAnnouncement] = useState({ text: '', count: 0 });
  const sequence = useRef<Record<TaskStatus, number>>({ OPEN: 0, COMPLETED: 0 });
  const alive = useRef(true);

  const patch = useCallback((status: TaskStatus, change: (list: ListState) => Partial<ListState>) => {
    const current = listsRef.current;
    listsRef.current = { ...current, [status]: { ...current[status], ...change(current[status]) } };
    setLists(listsRef.current);
  }, []);

  /** Runs a call of this session: ends the session on 401 and drops answers that arrive after it. */
  const guard = useCallback(
    async <T,>(call: Promise<T>): Promise<T> => {
      const gone = () => new Promise<never>(() => {});
      try {
        const result = await call;
        return alive.current ? result : await gone();
      } catch (error) {
        if (!alive.current) return gone();
        if (kindOf(error) === 'unauthorized') {
          alive.current = false;
          onExpired();
          return gone();
        }
        throw error;
      }
    },
    [onExpired],
  );

  /** Reads again every page already shown, without hiding what is on screen. */
  const reload = useCallback(
    async (status: TaskStatus) => {
      const seq = ++sequence.current[status];
      patch(status, () => ({ loading: true, loadingMore: false, error: undefined, moreError: undefined }));
      const pages = listsRef.current[status].pages;
      try {
        const answers = await guard(Promise.all(Array.from({ length: pages }, (_, page) => listTasks(status, page))));
        if (seq !== sequence.current[status]) return;
        const items = answers.reduce<Task[]>((all, answer) => mergeById(all, answer.items), []);
        const total = answers.at(-1)?.totalItems ?? 0;
        patch(status, () => ({ items, total, hasMore: items.length < total, loading: false }));
      } catch (error) {
        if (seq !== sequence.current[status]) return;
        patch(status, () => ({ loading: false, error: errorMessage(error) }));
      }
    },
    [guard, patch],
  );

  const loadMore = useCallback(
    async (status: TaskStatus) => {
      const before = listsRef.current[status];
      if (before.loading || before.loadingMore) return;
      const seq = ++sequence.current[status];
      patch(status, () => ({ loadingMore: true, moreError: undefined }));
      try {
        const answer = await guard(listTasks(status, before.pages));
        if (seq !== sequence.current[status]) return;
        const items = mergeById(before.items, answer.items);
        const total = answer.totalItems;
        const hasMore = items.length < total;
        patch(status, () => ({ items, total, hasMore, pages: before.pages + 1, loadingMore: false }));
        // A changed total, a repeated task or a last page that leaves some missing: the page boundary moved and
        // something may have been skipped. reload never calls back here, so this cannot loop.
        const moved =
          total !== before.total ||
          items.length < before.items.length + answer.items.length ||
          (hasMore && answer.items.length < PAGE_SIZE);
        if (moved) await reload(status);
      } catch (error) {
        if (seq !== sequence.current[status]) return;
        patch(status, () => ({ loadingMore: false, moreError: errorMessage(error) }));
      }
    },
    [guard, patch, reload],
  );

  useEffect(() => {
    alive.current = true;
    STATUSES.forEach((status) => void reload(status));
    return () => {
      alive.current = false;
    };
  }, [reload]);

  const announce = useCallback((text: string) => {
    setAnnouncement((previous) => ({ text, count: previous.count + 1 }));
  }, []);

  // The region stays; only its text goes, so that the toast does not cover the page forever.
  useEffect(() => {
    if (!announcement.text) return;
    const timer = window.setTimeout(() => setAnnouncement((shown) => ({ ...shown, text: '' })), 5000);
    return () => window.clearTimeout(timer);
  }, [announcement]);

  const replace = useCallback(
    (task: Task) => {
      patch(task.status, (list) => ({ items: list.items.map((item) => (item.id === task.id ? task : item)) }));
    },
    [patch],
  );

  /** Moves a completed or reopened task out of its old list, then asks the server for the order. */
  const moved = useCallback(
    (task: Task) => {
      const source: TaskStatus = task.status === 'OPEN' ? 'COMPLETED' : 'OPEN';
      if (listsRef.current[source].items.some((item) => item.id === task.id)) {
        patch(source, (list) => ({
          items: list.items.filter((item) => item.id !== task.id),
          total: list.total === undefined ? undefined : list.total - 1,
        }));
        patch(task.status, (list) => ({ total: list.total === undefined ? undefined : list.total + 1 }));
      }
      announce(task.status === 'OPEN' ? 'Tarefa reaberta.' : 'Tarefa concluída.');
      STATUSES.forEach((status) => void reload(status));
    },
    [announce, patch, reload],
  );

  const create = useCallback(
    async (input: TaskInput) => {
      const task = await guard(createTask(input));
      patch('OPEN', (list) => ({ total: list.total === undefined ? undefined : list.total + 1 }));
      announce('Tarefa criada.');
      void reload('OPEN');
      return task;
    },
    [announce, guard, patch, reload],
  );

  const save = useCallback(
    async (id: string, input: TaskInput, version: number) => {
      try {
        const task = await guard(updateTask(id, input, version));
        replace(task);
        announce('Tarefa salva.');
        // Also supersedes a reload that was asked before the change and would bring the old text.
        void reload(task.status);
        return task;
      } catch (error) {
        const kind = kindOf(error);
        if (kind === 'conflict' || kind === 'notFound') STATUSES.forEach((status) => void reload(status));
        throw error;
      }
    },
    [announce, guard, reload, replace],
  );

  const fetchTask = useCallback((id: string) => guard(getTask(id)), [guard]);

  /** Completes or reopens. Resolves to undefined when the same task already has a change in flight. */
  const toggle = useCallback(
    async (task: Task): Promise<Task | undefined> => {
      if (pendingRef.current.has(task.id)) return undefined;
      pendingRef.current.add(task.id);
      setPending(new Set(pendingRef.current));
      try {
        const result = await guard(task.status === 'OPEN' ? completeTask(task.id) : reopenTask(task.id));
        moved(result);
        return result;
      } catch (error) {
        if (kindOf(error) === 'notFound') STATUSES.forEach((status) => void reload(status));
        throw error;
      } finally {
        pendingRef.current.delete(task.id);
        setPending(new Set(pendingRef.current));
      }
    },
    [guard, moved, reload],
  );

  return { lists, pending, announcement, reload, loadMore, create, save, fetchTask, toggle };
}
