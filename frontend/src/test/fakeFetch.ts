import { vi } from 'vitest';
import type { Task, TaskPage } from '../api/types';

export interface Call {
  method: string;
  path: string;
  headers: Record<string, string>;
  body: unknown;
}

export type Reply = Response | Promise<Response>;

export function json(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json', ...headers } });
}

export function empty(status = 204, headers: Record<string, string> = {}): Response {
  return new Response(null, { status, headers });
}

export function deferred() {
  let resolve!: (response: Response) => void;
  const promise = new Promise<Response>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}

export function task(id: string, change: Partial<Task> = {}): Task {
  return {
    id,
    title: `Task ${id}`,
    priority: 'NORMAL',
    status: 'OPEN',
    createdAt: '2026-01-10T12:00:00Z',
    updatedAt: '2026-01-10T12:00:00Z',
    version: 0,
    ...change,
  };
}

export function page(items: Task[], totalItems = items.length, number = 0): TaskPage {
  return { items, page: number, size: 50, totalItems };
}

/** Replaces fetch. `handler` sees every request; all of them are recorded. */
export function fakeFetch(handler: (call: Call) => Reply) {
  const calls: Call[] = [];
  vi.stubGlobal('fetch', (path: string, init: RequestInit) => {
    const call: Call = {
      method: init.method ?? 'GET',
      path,
      headers: { ...(init.headers as Record<string, string>) },
      body: typeof init.body === 'string' ? (JSON.parse(init.body) as unknown) : undefined,
    };
    calls.push(call);
    return Promise.resolve(handler(call));
  });
  return {
    calls,
    sent: (method: string, path: string | RegExp) =>
      calls.filter((c) => c.method === method && (typeof path === 'string' ? c.path === path : path.test(c.path))),
  };
}
