import type { Task } from '../api/types';

export interface ListState {
  items: Task[];
  /** Undefined until the first answer. */
  total: number | undefined;
  pages: number;
  /** Set only from server answers: local adjustments of the total must not offer more pages. */
  hasMore: boolean;
  loading: boolean;
  loadingMore: boolean;
  error: string | undefined;
  moreError: string | undefined;
}

export const EMPTY_LIST: ListState = {
  items: [],
  total: undefined,
  pages: 1,
  hasMore: false,
  loading: true,
  loadingMore: false,
  error: undefined,
  moreError: undefined,
};

/** Keeps the server's order; a task seen twice stays where it first appeared. */
export function mergeById(first: Task[], second: Task[]): Task[] {
  const seen = new Set<string>();
  return [...first, ...second].filter((task) => {
    if (seen.has(task.id)) return false;
    seen.add(task.id);
    return true;
  });
}
