import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { flushSync } from 'react-dom';
import { describe, expect, it, vi } from 'vitest';
import { deferred, empty, json, task } from '../test/fakeFetch';
import { App } from '../App';
import { server, signedIn } from '../test/server';

type User = Awaited<ReturnType<typeof signedIn>>['user'];

const dialog = () => screen.getByRole('dialog');
const field = <T extends HTMLElement = HTMLInputElement>(label: string) => within(dialog()).getByLabelText<T>(label);
const button = (name: string | RegExp) => screen.getByRole('button', { name });
const announced = (text: string) => waitFor(() => expect(screen.getByText(text).closest('[role="status"]')).toBeTruthy());
const open = (user: User, title = 'Task 1') => user.click(button(new RegExp(`^${title} `)));

describe('create', () => {
  it('sends only what was filled in and shows the task', async () => {
    const { api, user } = await signedIn();
    await user.click(button('Nova tarefa'));
    await user.type(field('Título'), 'Buy bread');
    await user.click(button('Criar tarefa'));
    await screen.findByRole('button', { name: 'Concluir: Buy bread' });
    await announced('Tarefa criada.');
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.getByRole('tab', { name: 'Pendentes 1' })).toBeTruthy();
    expect(api.sent('POST', '/tasks')[0]?.body).toEqual({ title: 'Buy bread', priority: 'NORMAL' });
  });

  it('accepts the longest text the server does, counted in code points', async () => {
    const { api, user } = await signedIn();
    await user.click(button('Nova tarefa'));
    await user.click(field('Título'));
    await user.paste('😀'.repeat(200));
    await user.click(field('Descrição'));
    await user.paste('😀'.repeat(10_000));
    await user.click(button('Criar tarefa'));
    await announced('Tarefa criada.');
    const sent = api.sent('POST', '/tasks')[0]?.body as { title: string; description: string };
    expect([[...sent.title].length, [...sent.description].length]).toEqual([200, 10_000]);
  });

  it('creates once on a double click', async () => {
    const slow = deferred();
    const { api, user } = await signedIn([], (c) => (c.method === 'POST' ? slow.promise : undefined));
    await user.click(button('Nova tarefa'));
    await user.type(field('Título'), 'Once');
    await user.dblClick(button('Criar tarefa'));
    await user.type(field('Título'), '{Enter}');
    expect(api.sent('POST', '/tasks')).toHaveLength(1);
  });

  it('keeps the form and explains a 400 without server text', async () => {
    const { user } = await signedIn([], (c) => (c.method === 'POST' ? json({ detail: 'title is required' }, 400) : undefined));
    await user.click(button('Nova tarefa'));
    await user.type(field('Título'), '   ');
    await user.click(button('Criar tarefa'));
    expect((await within(dialog()).findByRole('alert')).textContent).toMatch(/^O servidor não aceitou/);
    expect(field('Título').value).toBe('   ');
    expect(dialog().textContent).not.toContain('title is required');
  });
});

describe('edit', () => {
  const full = task('1', { description: 'Old', dueDate: '2030-05-01', priority: 'HIGH', version: 4 });

  it('sends the loaded version and removes a cleared date and description', async () => {
    const { api, user } = await signedIn([full]);
    await open(user);
    expect(field('Prazo').value).toBe('2030-05-01');
    expect(dialog().textContent).toContain('Criada em');
    await user.clear(field('Prazo'));
    await user.clear(field('Descrição'));
    await user.click(button('Salvar'));
    await announced('Tarefa salva.');
    expect(api.sent('PUT', '/tasks/1')[0]?.body).toEqual({ title: 'Task 1', priority: 'HIGH', version: 4 });
    expect(screen.queryByText(/Prazo:/)).toBeNull();
  });

  it('keeps the typed text on a conflict until asked to load the current version', async () => {
    const { api, user } = await signedIn([full]);
    await open(user);
    api.state.tasks[0] = { ...full, title: 'Changed elsewhere', version: 5 };
    await user.clear(field('Título'));
    await user.type(field('Título'), 'My text');
    await user.click(button('Salvar'));
    expect((await within(dialog()).findByRole('alert')).textContent).toBe('Esta tarefa foi alterada em outro lugar.');
    expect(field('Título').value).toBe('My text');
    await user.click(button('Carregar versão atual'));
    await waitFor(() => expect(field('Título').value).toBe('Changed elsewhere'));
    expect(document.activeElement).toBe(field('Título'));
    await user.click(button('Salvar'));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.sent('PUT', '/tasks/1')[1]?.body).toMatchObject({ version: 5 });
  });

  it('says that the task is gone and keeps the text', async () => {
    const { api, user } = await signedIn([full]);
    await open(user);
    api.state.tasks = [];
    await user.type(field('Título'), ' more');
    await user.click(button('Salvar'));
    expect((await within(dialog()).findByRole('alert')).textContent).toBe('Esta tarefa não existe mais.');
    expect(field('Título').value).toBe('Task 1 more');
  });

  it('refuses to close while saving and keeps what was typed meanwhile', async () => {
    const slow = deferred();
    const { user } = await signedIn([full], (c) => (c.method === 'PUT' ? slow.promise : undefined));
    await open(user);
    await user.click(button('Salvar'));
    await user.keyboard('{Escape}');
    expect(dialog()).toBeTruthy();
    await user.type(field('Título'), ' typed while saving');
    slow.resolve(json({ ...full, version: 5 }));
    await announced('Tarefa salva.');
    expect(field('Título').value).toBe('Task 1 typed while saving');
  });
});

describe('complete and reopen', () => {
  it('moves a task between the tabs', async () => {
    const { api, user } = await signedIn([task('1'), task('2')]);
    await user.click(button('Concluir: Task 1'));
    await announced('Tarefa concluída.');
    expect(screen.queryByRole('button', { name: 'Concluir: Task 1' })).toBeNull();
    expect(screen.getByRole('tab', { name: 'Concluídas 1' })).toBeTruthy();
    await waitFor(() => expect(document.activeElement).toBe(button('Concluir: Task 2')));
    await user.click(screen.getByRole('tab', { name: /Concluídas/ }));
    await user.click(await screen.findByRole('button', { name: 'Reabrir: Task 1' }));
    await announced('Tarefa reaberta.');
    expect(api.sent('DELETE', '/tasks/1/completion')).toHaveLength(1);
    await screen.findByText('Nenhuma tarefa concluída ainda.');
    expect(document.activeElement).toBe(screen.getByRole('tab', { name: /Concluídas/ }));
  });

  it('completes once on a double click', async () => {
    const slow = deferred();
    const { api, user } = await signedIn([task('1')], (c) => (c.method === 'POST' ? slow.promise : undefined));
    await user.dblClick(button('Concluir: Task 1'));
    expect(api.sent('POST', '/tasks/1/completion')).toHaveLength(1);
  });

  it('keeps the task and explains a failure', async () => {
    const { user } = await signedIn([task('1')], (c) => (c.method === 'POST' ? empty(502) : undefined));
    await user.click(button('Concluir: Task 1'));
    expect((await screen.findByRole('alert')).textContent).toContain('Não foi possível falar');
    expect(button('Concluir: Task 1')).toBeTruthy();
  });

  it('closes the panel after completing from it', async () => {
    const { user } = await signedIn([task('1')]);
    await open(user);
    await user.click(button('Concluir tarefa'));
    await announced('Tarefa concluída.');
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(document.activeElement).toBe(button('Nova tarefa'));
  });

  it('keeps unsaved text when completing from the panel and saves it on the new version', async () => {
    const { api, user } = await signedIn([task('1')]);
    await open(user);
    await user.type(field('Título'), ' draft');
    await user.click(button('Concluir tarefa'));
    await screen.findByRole('button', { name: 'Reabrir tarefa' });
    expect(field('Título').value).toBe('Task 1 draft');
    await user.click(button('Salvar'));
    await announced('Tarefa salva.');
    expect(api.sent('PUT', '/tasks/1')[0]?.body).toMatchObject({ title: 'Task 1 draft', version: 1 });
  });

  it('shows one alert when completing from the panel fails', async () => {
    const { user } = await signedIn([task('1')], (c) => (c.method === 'POST' ? empty(404) : undefined));
    await open(user);
    await user.click(button('Concluir tarefa'));
    await within(dialog()).findByRole('alert');
    expect(document.querySelectorAll('[role="alert"]')).toHaveLength(1);
  });
});

describe('expired session', () => {
  const expired = async () => {
    await screen.findByRole('heading', { name: 'Entrar no Flow' });
    expect(screen.getByRole('alert').textContent).toBe('Sua sessão expirou. Entre novamente.');
    expect(screen.queryByText(/Task \d/)).toBeNull();
    expect(screen.queryByRole('dialog')).toBeNull();
  };
  const tasks = Array.from({ length: 60 }, (_, i) => task(String(i + 1)));

  it.each<[string, (user: User) => Promise<void>]>([
    ['load more', (user) => user.click(button('Carregar mais'))],
    ['complete', (user) => user.click(button('Concluir: Task 1'))],
    ['create', async (user) => {
      await user.click(button('Nova tarefa'));
      await user.type(field('Título'), 'x');
      await user.click(button('Criar tarefa'));
    }],
    ['edit', async (user) => {
      await open(user);
      await user.click(button('Salvar'));
    }],
    ['load current version', async (user) => {
      await open(user, 'Task 2');
      await user.click(button('Salvar'));
      await user.click(await screen.findByRole('button', { name: 'Carregar versão atual' }));
    }],
  ])('returns to the login during %s', async (name, act) => {
    const { api, user } = await signedIn(tasks, (c) => {
      if (name !== 'load current version') return undefined;
      if (c.method === 'PUT') return empty(409);
      return c.path === '/tasks/2' ? empty(401) : undefined;
    });
    if (name !== 'load current version') api.state.signedIn = false;
    await act(user);
    await expired();
  });

  it('returns to the login when the first list is refused', async () => {
    server(tasks, (c) => (c.path.startsWith('/tasks') ? empty(401) : undefined));
    render(<App />);
    await expired();
  });

  it('ignores an answer of the old session after signing in again', async () => {
    const slow = deferred();
    let held = false;
    const { api, user } = await signedIn(tasks.slice(0, 2), (c) => {
      if (c.method === 'POST' && c.path === '/tasks/1/completion' && !held) {
        held = true;
        return slow.promise;
      }
      return undefined;
    });
    await user.click(button('Concluir: Task 1'));
    api.state.signedIn = false;
    await user.click(button('Concluir: Task 2'));
    await expired();
    await user.type(screen.getByLabelText('E-mail'), 'ana@example.com');
    await user.type(screen.getByLabelText('Senha'), 'secret');
    await user.click(button('Entrar'));
    await screen.findByRole('button', { name: 'Concluir: Task 1' });
    slow.resolve(empty(401));
    await new Promise((r) => setTimeout(r, 20));
    expect(screen.queryByRole('heading', { name: 'Entrar no Flow' })).toBeNull();
  });
});

describe('panel', () => {
  it('moves focus in, traps it and returns it to the opener', async () => {
    const { user } = await signedIn([task('1')]);
    await user.click(button('Nova tarefa'));
    expect(dialog().getAttribute('aria-modal')).toBe('true');
    expect(document.activeElement).toBe(field('Título'));
    await user.tab({ shift: true });
    expect(document.activeElement).toBe(button('Criar tarefa'));
    await user.tab();
    expect(document.activeElement).toBe(field('Título'));
    expect(button('Sair').closest('[inert]')).toBeTruthy();
    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(button('Nova tarefa'));
  });

  it('asks inside the panel before dropping unsaved text', async () => {
    const confirm = vi.fn();
    vi.stubGlobal('confirm', confirm);
    const { api, user } = await signedIn([task('1')]);
    await open(user);
    await user.type(field('Título'), ' draft');
    await user.keyboard('{Escape}');
    expect(within(dialog()).getByText('Descartar alterações?')).toBeTruthy();
    await user.click(button('Continuar editando'));
    expect(field('Título').value).toBe('Task 1 draft');
    await user.click(button('Cancelar'));
    await user.click(button('Descartar'));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(button(/^Task 1 /));
    expect(api.sent('PUT', /./)).toHaveLength(0);
    expect(confirm).not.toHaveBeenCalled();
  });

  it('warns before leaving the page only with unsaved text', async () => {
    const { user } = await signedIn();
    const leave = () => !window.dispatchEvent(new Event('beforeunload', { cancelable: true }));
    await user.click(button('Nova tarefa'));
    expect(leave()).toBe(false);
    await user.type(field('Título'), 'x');
    expect(leave()).toBe(true);
  });

  it('ignores Escape while text is being composed', async () => {
    const { user } = await signedIn();
    await user.click(button('Nova tarefa'));
    fireEvent.keyDown(field('Título'), { key: 'Escape', isComposing: true });
    expect(screen.queryByRole('dialog')).toBeTruthy();
    fireEvent.keyDown(field('Título'), { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('does not save while asking about discarding', async () => {
    const { api, user } = await signedIn([task('1')]);
    await open(user);
    await user.type(field('Título'), ' draft');
    await user.keyboard('{Escape}');
    // Enter cannot reach a form without a submit button; anything else that submits it must be refused too.
    const form = field('Título').closest('form');
    if (form) fireEvent.submit(form);
    expect(api.sent('PUT', '/tasks/1')).toHaveLength(0);
    expect(within(dialog()).getByText('Descartar alterações?')).toBeTruthy();
  });

  it('keeps offering the current version after failing to read it', async () => {
    let down = true;
    const { user } = await signedIn([task('1')], (c) => {
      if (c.method === 'PUT') return empty(409);
      return c.path === '/tasks/1' && down ? empty(502) : undefined;
    });
    await open(user);
    await user.click(button('Salvar'));
    await user.click(await screen.findByRole('button', { name: 'Carregar versão atual' }));
    await waitFor(() => expect(within(dialog()).getByRole('alert').textContent).toContain('Não foi possível falar'));
    down = false;
    await user.click(button('Carregar versão atual'));
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Carregar versão atual' })).toBeNull());
  });

  it('shows completion as busy while the list is already doing it', async () => {
    const { api, user } = await signedIn([task('1')], (c) => (c.method === 'POST' ? deferred().promise : undefined));
    await user.click(button('Concluir: Task 1'));
    await open(user);
    expect(button('Concluir tarefa').getAttribute('aria-disabled')).toBe('true');
    await user.click(button('Concluir tarefa'));
    expect(api.sent('POST', '/tasks/1/completion')).toHaveLength(1);
  });

  // A browser renders between React's listener and the click's default action (a microtask after a real
  // click). jsdom cannot, so a later listener flushes React there; act() would postpone it again.
  async function clickAsBrowser(element: HTMLElement) {
    const environment = globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean };
    const before = environment.IS_REACT_ACT_ENVIRONMENT;
    environment.IS_REACT_ACT_ENVIRONMENT = false;
    document.addEventListener('click', () => flushSync(() => {}), { once: true });
    element.click();
    await new Promise((r) => setTimeout(r, 20));
    environment.IS_REACT_ACT_ENVIRONMENT = before;
  }

  // Enter or Space on a focused button reaches the page as this same click.
  it.each<[string, string | RegExp]>([['creating', 'Nova tarefa'], ['editing', /^Task 1 /]])(
    'sends nothing when choosing to keep editing while %s',
    async (_, opener) => {
      const { api, user } = await signedIn([task('1')]);
      await user.click(button(opener));
      await user.type(field('Título'), 'draft');
      const typed = field('Título').value;
      await user.keyboard('{Escape}');
      expect(document.activeElement).toBe(button('Continuar editando'));
      await clickAsBrowser(button('Continuar editando'));
      expect(api.calls.filter((c) => c.method !== 'GET')).toHaveLength(0);
      expect(field('Título').value).toBe(typed);
    },
  );
});
