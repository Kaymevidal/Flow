import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { App } from '../App';
import { deferred, empty, json, task, type Call } from '../test/fakeFetch';
import { person, server, signedIn } from '../test/server';

const EXPIRED = 'Sua sessão expirou. Entre novamente.';
const settle = () => act(() => new Promise<void>((r) => setTimeout(r, 30)));

async function atLogin(override?: (call: Call) => Response | undefined) {
  document.cookie = 'XSRF-TOKEN=token-1; path=/';
  const api = server([task('1')], override);
  api.state.signedIn = false;
  const user = userEvent.setup();
  render(<App />);
  await screen.findByRole('heading', { name: 'Entrar no Flow' });
  return { api, user };
}

async function submit(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText('E-mail'), 'ana@example.com');
  await user.type(screen.getByLabelText('Senha'), 'secret');
  await user.click(screen.getByRole('button', { name: 'Entrar' }));
}

describe('without a session', () => {
  it('shows only the login and asks for no task', async () => {
    const { api } = await atLogin();
    expect(screen.queryByRole('button', { name: 'Nova tarefa' })).toBeNull();
    expect(screen.queryByRole('tablist')).toBeNull();
    expect(api.sent('GET', /^\/tasks/)).toHaveLength(0);
  });

  it('keeps the password out of any URL', async () => {
    await atLogin();
    const form = screen.getByLabelText('Senha').closest('form');
    expect(form?.getAttribute('method')).toBe('post');
    expect(screen.getByLabelText('Senha').getAttribute('type')).toBe('password');
  });

  it('shows a retry when the server cannot be reached at start', async () => {
    let down = true;
    server([], () => (down ? empty(502) : undefined));
    const user = userEvent.setup();
    render(<App />);
    expect((await screen.findByRole('alert')).textContent).toContain('Não foi possível falar com o servidor');
    down = false;
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    await screen.findByRole('button', { name: 'Nova tarefa' });
  });
});

describe('login', () => {
  it('opens the tasks of the person', async () => {
    const { api, user } = await atLogin();
    await submit(user);
    await screen.findByRole('button', { name: 'Concluir: Task 1' });
    expect(screen.getByText(person.name)).toBeTruthy();
    expect(api.sent('POST', '/session')[0]?.body).toEqual({ email: 'ana@example.com', password: 'secret' });
  });

  it.each([
    [empty(401), 'E-mail ou senha incorretos.'],
    [empty(429, { 'Retry-After': '45' }), 'Muitas tentativas. Tente novamente em 45 segundos.'],
    [empty(429, { 'Retry-After': '61' }), 'Muitas tentativas. Tente novamente em 2 minutos.'],
    [empty(429, { 'Retry-After': '60' }), 'Muitas tentativas. Tente novamente em 1 minuto.'],
    [empty(400), 'Confira o e-mail e a senha.'],
    [empty(503), 'Não foi possível falar com o servidor. Verifique se ele está em execução.'],
    [json({ detail: 'raw server text' }, 500), 'Algo deu errado. Tente novamente.'],
  ])('explains failure %# and clears the password', async (response, message) => {
    const { user } = await atLogin((c) => (c.method === 'POST' ? response.clone() : undefined));
    await submit(user);
    expect((await screen.findByRole('alert')).textContent).toBe(message);
    expect(screen.getByLabelText<HTMLInputElement>('Senha').value).toBe('');
    expect(screen.getByLabelText<HTMLInputElement>('E-mail').value).toBe('ana@example.com');
  });

  it('sends a double click only once', async () => {
    const { api, user } = await atLogin((c) => (c.method === 'POST' ? (new Promise(() => {}) as never) : undefined));
    await submit(user);
    await user.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(api.sent('POST', '/session')).toHaveLength(1);
  });
});

describe('logout', () => {
  it('returns to the login and drops the tasks', async () => {
    const { api, user } = await signedIn([task('1')]);
    await user.click(screen.getByRole('button', { name: 'Sair' }));
    await screen.findByRole('heading', { name: 'Entrar no Flow' });
    expect(screen.queryByText('Task 1')).toBeNull();
    expect(screen.queryByRole('alert')).toBeNull();
    expect(api.sent('DELETE', '/session')).toHaveLength(1);
  });

  it.each([502, 500])('stays signed in and says so when it fails with %i', async (status) => {
    const { user } = await signedIn([task('1')], (c) => (c.method === 'DELETE' ? empty(status) : undefined));
    await user.click(screen.getByRole('button', { name: 'Sair' }));
    expect((await screen.findByRole('alert')).textContent).toContain('sua sessão continua aberta');
    expect(screen.getByRole('button', { name: 'Concluir: Task 1' })).toBeTruthy();
    expect(screen.queryByRole('heading', { name: 'Entrar no Flow' })).toBeNull();
  });

  it('treats a session already gone as left', async () => {
    const { user } = await signedIn([task('1')], (c) => (c.method === 'DELETE' ? empty(401) : undefined));
    await user.click(screen.getByRole('button', { name: 'Sair' }));
    await screen.findByRole('heading', { name: 'Entrar no Flow' });
  });
});

describe('login accepted but the session cannot be read', () => {
  it.each([502, 401, 500])('offers a retry instead of blaming the credentials (%i)', async (status) => {
    let failing = false;
    const { user } = await atLogin((c) => {
      if (c.method === 'POST') failing = true;
      return failing && c.method === 'GET' ? empty(status) : undefined;
    });
    await submit(user);
    await screen.findByRole('button', { name: 'Tentar novamente' });
    expect(screen.getByRole('alert').textContent).not.toMatch(/senha/i);
    failing = false;
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    await screen.findByRole('button', { name: 'Nova tarefa' });
  });
});

describe('late answers', () => {
  it('ignores the first start-up answer of strict mode when it arrives last', async () => {
    const first = deferred();
    let reads = 0;
    server([], (c) => (c.path === '/session' && ++reads === 1 ? first.promise : undefined));
    render(<App />);
    await screen.findByRole('button', { name: 'Nova tarefa' });
    first.resolve(empty(401));
    await settle();
    expect(screen.getByRole('button', { name: 'Nova tarefa' })).toBeTruthy();
  });

  it.each([204, 502])('handles a background 401 during a logout that answers %i', async (status) => {
    const leaving = deferred();
    const { api, user } = await signedIn([task('1')], (c) => (c.method === 'DELETE' && c.path === '/session' ? leaving.promise : undefined));
    await user.click(screen.getByRole('button', { name: 'Sair' }));
    api.state.signedIn = false;
    await user.click(screen.getByRole('button', { name: 'Concluir: Task 1' }));
    await settle();
    expect(screen.queryByRole('alert')).toBeNull();
    leaving.resolve(empty(status));
    await screen.findByRole('heading', { name: 'Entrar no Flow' });
    // A failed logout with the session already gone is an expired session.
    expect(screen.queryByRole('alert')?.textContent).toBe(status === 204 ? undefined : EXPIRED);
  });
});

describe('returning to the page', () => {
  const show = () => document.dispatchEvent(new Event('visibilitychange'));
  const restore = (persisted: boolean) => window.dispatchEvent(Object.assign(new Event('pageshow'), { persisted }));
  const other = { id: 'p2', name: 'Bruno Lima', email: 'bruno@example.com' };
  const checks = (api: ReturnType<typeof server>) => api.sent('GET', '/session').length;

  async function watched(answer: () => Response | Promise<Response> | undefined) {
    let armed = false;
    const session = await signedIn([task('1')], (c) => (armed && c.path === '/session' && c.method === 'GET' ? answer() : undefined));
    armed = true;
    return session;
  }

  it.each([['becoming visible', show], ['being restored', () => restore(true)]])('ends an expired session on %s', async (_, back) => {
    const { api } = await watched(() => undefined);
    api.state.signedIn = false;
    back();
    await screen.findByRole('heading', { name: 'Entrar no Flow' });
    expect(screen.getByRole('alert').textContent).toBe(EXPIRED);
    expect(screen.queryByText('Task 1')).toBeNull();
  });

  it('starts over as the other person, with none of the old data', async () => {
    const slow = deferred();
    let switched = false;
    const { api, user } = await signedIn([task('1')], (c) => {
      if (!switched) return undefined;
      if (c.path === '/session') return json(other);
      return c.path.startsWith('/tasks?') ? slow.promise : undefined;
    });
    await user.click(screen.getByRole('button', { name: /^Task 1 / }));
    switched = true;
    show();
    await screen.findByText(other.name);
    expect(screen.queryByText(person.name)).toBeNull();
    expect(screen.queryByText('Task 1')).toBeNull();
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(api.sent('GET', /^\/tasks\?/).length).toBeGreaterThan(2);
  });

  it.each([['the same person', () => undefined], ['a network failure', () => empty(502)]])('changes nothing for %s', async (_, answer) => {
    const { api, user } = await watched(answer);
    await user.click(screen.getByRole('button', { name: /^Task 1 / }));
    const title = within(screen.getByRole('dialog')).getByLabelText<HTMLInputElement>('Título');
    await user.type(title, ' draft');
    const before = api.calls.length;
    show();
    restore(true);
    await settle();
    expect(api.calls.slice(before).map((c) => c.path)).toEqual(['/session']);
    expect(title.isConnected).toBe(true);
    expect(title.value).toBe('Task 1 draft');
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('checks again later, one at a time, and not for a page that was never stored', async () => {
    const slow = deferred();
    let held = true;
    const { api } = await watched(() => (held ? slow.promise : undefined));
    const before = checks(api);
    restore(false);
    expect(checks(api)).toBe(before);
    show();
    show();
    expect(checks(api)).toBe(before + 1);
    held = false;
    slow.resolve(json(person));
    await settle();
    show();
    expect(checks(api)).toBe(before + 2);
  });

  it('ignores an answer that arrives after a logout and a new login', async () => {
    const slow = deferred();
    let held = false;
    const { user } = await signedIn([task('1')], (c) => {
      if (!held || c.path !== '/session' || c.method !== 'GET') return undefined;
      held = false;
      return slow.promise;
    });
    held = true;
    show();
    await user.click(screen.getByRole('button', { name: 'Sair' }));
    await user.type(await screen.findByLabelText('E-mail'), 'ana@example.com');
    await user.type(screen.getByLabelText('Senha'), 'secret');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));
    await screen.findByRole('button', { name: 'Nova tarefa' });
    slow.resolve(empty(401));
    await settle();
    await waitFor(() => expect(screen.getByRole('button', { name: 'Nova tarefa' })).toBeTruthy());
    expect(screen.queryByRole('heading', { name: 'Entrar no Flow' })).toBeNull();
  });

  it('does not check without a session', async () => {
    const { api } = await atLogin();
    const before = checks(api);
    show();
    restore(true);
    expect(checks(api)).toBe(before);
  });
});
