import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createElement } from 'react';
import { App } from '../App';
import type { Task, TaskInput } from '../api/types';
import { type Call, empty, fakeFetch, json, page, type Reply } from './fakeFetch';

export const person = { id: 'p1', name: 'Ana Souza', email: 'ana@example.com' };

/** A stateful stand-in for the API. `override` answers first when it returns something. */
export function server(initial: Task[] = [], override: (call: Call) => Reply | undefined = () => undefined) {
  const state = { tasks: [...initial], signedIn: true };
  const net = fakeFetch((call) => {
    const forced = override(call);
    if (forced) return forced;
    const { method, path } = call;
    if (path === '/session') {
      if (method === 'GET') return state.signedIn ? json(person) : empty(401);
      state.signedIn = method === 'POST';
      return empty(204);
    }
    if (!state.signedIn) return empty(401);
    const [url, query] = path.split('?');
    const [, , id, completion] = (url ?? '').split('/');
    if (method === 'GET' && !id) {
      const params = new URLSearchParams(query);
      const number = Number(params.get('page'));
      const size = Number(params.get('size'));
      const all = state.tasks.filter((t) => t.status === params.get('status'));
      return json(page(all.slice(number * size, (number + 1) * size), all.length, number));
    }
    if (method === 'POST' && !id) {
      const created: Task = { ...(call.body as TaskInput), id: `new${state.tasks.length}`, status: 'OPEN',
        createdAt: '2026-02-01T10:00:00Z', updatedAt: '2026-02-01T10:00:00Z', version: 0 };
      state.tasks.unshift(created);
      return json(created, 201);
    }
    const index = state.tasks.findIndex((t) => t.id === id);
    const current = state.tasks[index];
    if (!current) return empty(404);
    let next = current;
    if (completion) {
      next = method === 'POST'
        ? { ...current, status: 'COMPLETED', completedAt: '2026-02-01T11:00:00Z', version: current.version + 1 }
        : { ...current, status: 'OPEN', completedAt: null, version: current.version + 1 };
    } else if (method === 'PUT') {
      const { version, ...input } = call.body as TaskInput & { version: number };
      if (version !== current.version) return empty(409);
      next = { id: current.id, status: current.status, completedAt: current.completedAt ?? null,
        createdAt: current.createdAt, updatedAt: current.updatedAt, ...input, version: version + 1 };
    }
    state.tasks[index] = next;
    return json(next);
  });
  return { ...net, state };
}

/** Renders the whole application signed in and waits for the first list. */
export async function signedIn(initial: Task[] = [], override?: (call: Call) => Reply | undefined) {
  document.cookie = 'XSRF-TOKEN=token-1; path=/';
  const api = server(initial, override);
  const user = userEvent.setup();
  render(createElement(App));
  await screen.findByRole('button', { name: 'Nova tarefa' });
  if (initial.some((t) => t.status === 'OPEN')) await screen.findByRole('list', { name: 'Tarefas pendentes' });
  return { api, user };
}
