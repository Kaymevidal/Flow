import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { deferred, empty, json, page, task } from '../test/fakeFetch';
import { signedIn } from '../test/server';

const titles = (name = 'Tarefas pendentes') =>
  within(screen.getByRole('list', { name }))
    .getAllByRole('button', { name: /^(Concluir|Reabrir):/ })
    .map((b) => b.getAttribute('aria-label')?.replace(/^\w+: /, ''));

const many = (count: number) => Array.from({ length: count }, (_, i) => task(String(i + 1)));

describe('list', () => {
  it('keeps the server order and shows both counts', async () => {
    await signedIn([task('b'), task('a'), task('c', { status: 'COMPLETED' })]);
    expect(titles()).toEqual(['Task b', 'Task a']);
    expect(screen.getByRole('tab', { name: 'Pendentes 2' })).toBeTruthy();
    expect(screen.getByRole('tab', { name: 'Concluídas 1' })).toBeTruthy();
  });

  it('says when each tab is empty', async () => {
    const { user } = await signedIn();
    await screen.findByText('Nenhuma tarefa pendente.');
    await user.click(screen.getByRole('tab', { name: /Concluídas/ }));
    expect(screen.getByText('Nenhuma tarefa concluída ainda.')).toBeTruthy();
  });

  it('moves between tabs with the arrow keys', async () => {
    const { user } = await signedIn([task('1')]);
    screen.getByRole('tab', { name: /Pendentes/ }).focus();
    await user.keyboard('{ArrowRight}');
    const completed = screen.getByRole('tab', { name: /Concluídas/ });
    expect(completed.getAttribute('aria-selected')).toBe('true');
    expect(document.activeElement).toBe(completed);
  });

  it('shows loading until the answer arrives', async () => {
    const slow = deferred();
    await signedIn([], (c) => (c.path.includes('status=OPEN') ? slow.promise.then((r) => r.clone()) : undefined));
    expect(screen.getAllByRole('status').some((s) => s.textContent === 'Carregando…')).toBe(true);
    expect(screen.queryByText('Nenhuma tarefa pendente.')).toBeNull();
    slow.resolve(json(page([task('1')])));
    await screen.findByRole('list', { name: 'Tarefas pendentes' });
    expect(screen.queryByText('Carregando…')).toBeNull();
  });

  it('shows the error and loads on retry', async () => {
    let down = true;
    const { user } = await signedIn([], (c) =>
      c.path.includes('status=OPEN') ? (down ? empty(503) : json(page([task('1')]))) : undefined);
    expect((await screen.findByRole('alert')).textContent).toContain('Não foi possível falar');
    expect(screen.queryByText('Nenhuma tarefa pendente.')).toBeNull();
    down = false;
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    await screen.findByRole('button', { name: 'Concluir: Task 1' });
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('loads 50 at a time', async () => {
    const { api, user } = await signedIn(many(120));
    expect(titles()).toHaveLength(50);
    expect(screen.getByRole('tab', { name: 'Pendentes 120' })).toBeTruthy();
    await user.click(screen.getByRole('button', { name: 'Carregar mais' }));
    await waitFor(() => expect(titles()).toHaveLength(100));
    await user.click(screen.getByRole('button', { name: 'Carregar mais' }));
    await waitFor(() => expect(titles()).toHaveLength(120));
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();
    expect(api.sent('GET', '/tasks?status=OPEN&page=1&size=50')).toHaveLength(1);
  });

  it('shows no task twice and skips none when the page boundary moved', async () => {
    const { api, user } = await signedIn(many(60));
    api.state.tasks.unshift(task('fresh'));
    await user.click(screen.getByRole('button', { name: 'Carregar mais' }));
    await waitFor(() => expect(titles()).toHaveLength(61));
    expect(new Set(titles()).size).toBe(61);
    expect(titles()[0]).toBe('Task fresh');
  });

  it('keeps the list and offers again when loading more fails', async () => {
    const { user } = await signedIn(many(60), (c) => (c.path.includes('page=1') ? empty(500) : undefined));
    await user.click(screen.getByRole('button', { name: 'Carregar mais' }));
    expect((await screen.findByRole('alert')).textContent).toBe('Algo deu errado. Tente novamente.');
    expect(titles()).toHaveLength(50);
    expect(screen.getByRole('button', { name: 'Carregar mais' })).toBeTruthy();
  });

  it('ignores a list answer that arrives after a newer one', async () => {
    const stale = deferred();
    let openReads = 0;
    const { user } = await signedIn([task('1'), task('2')], (c) => {
      // Strict mode reads the first page twice; the third read is the reload after the first completion.
      if (c.path.startsWith('/tasks?status=OPEN') && ++openReads === 3) return stale.promise;
      return undefined;
    });
    await user.click(screen.getByRole('button', { name: 'Concluir: Task 1' }));
    await user.click(await screen.findByRole('button', { name: 'Concluir: Task 2' }));
    await screen.findByText('Nenhuma tarefa pendente.');
    stale.resolve(json(page([task('2')])));
    await new Promise((r) => setTimeout(r, 20));
    expect(screen.queryByRole('button', { name: 'Concluir: Task 2' })).toBeNull();
  });

  it('moves to the first and last tab with Home and End', async () => {
    const { user } = await signedIn([task('1')]);
    screen.getByRole('tab', { name: /Pendentes/ }).focus();
    await user.keyboard('{End}');
    expect(document.activeElement).toBe(screen.getByRole('tab', { name: /Concluídas/ }));
    await user.keyboard('{Home}');
    expect(document.activeElement).toBe(screen.getByRole('tab', { name: /Pendentes/ }));
  });

  it.each(['create', 'complete'])('offers no more pages while the list is read again after %s', async (action) => {
    let changed = false;
    const { user } = await signedIn([task('1')], (c) => {
      if (changed && c.method === 'GET' && c.path.startsWith('/tasks?')) return deferred().promise;
      if (c.method !== 'GET') changed = true;
      return undefined;
    });
    if (action === 'create') {
      await user.click(screen.getByRole('button', { name: 'Nova tarefa' }));
      await user.type(screen.getByLabelText('Título'), 'x');
      await user.click(screen.getByRole('button', { name: 'Criar tarefa' }));
      await screen.findByRole('tab', { name: 'Pendentes 2' });
    } else {
      await user.click(screen.getByRole('button', { name: 'Concluir: Task 1' }));
      await user.click(await screen.findByRole('tab', { name: 'Concluídas 1' }));
    }
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();
  });

  it('reads the pages again when the last one leaves tasks missing', async () => {
    let shifted = false;
    const { api, user } = await signedIn(many(60), (c) => {
      // Somewhere else one task left and another arrived: same total, and one slid under the boundary.
      if (!c.path.includes('page=1') || shifted) return undefined;
      shifted = true;
      return json(page(many(60).slice(51), 60, 1));
    });
    await user.click(screen.getByRole('button', { name: 'Carregar mais' }));
    await waitFor(() => expect(titles()).toHaveLength(60));
    expect(api.sent('GET', '/tasks?status=OPEN&page=1&size=50')).toHaveLength(2);
  });

  it('reads again only once when the server keeps answering a short page', async () => {
    const short = (c: { path: string }) => (c.path.includes('page=1') ? json(page([], 60, 1)) : undefined);
    const { api, user } = await signedIn(many(60), short);
    await user.click(screen.getByRole('button', { name: 'Carregar mais' }));
    await waitFor(() => expect(api.sent('GET', '/tasks?status=OPEN&page=1&size=50')).toHaveLength(2));
    await new Promise((r) => setTimeout(r, 50));
    expect(api.sent('GET', '/tasks?status=OPEN&page=1&size=50')).toHaveLength(2);
  });

  it('focuses the first task brought by the last page', async () => {
    const { user } = await signedIn(many(120));
    const more = screen.getByRole('button', { name: 'Carregar mais' });
    await user.click(more);
    await waitFor(() => expect(titles()).toHaveLength(100));
    expect(document.activeElement).toBe(more);
    await user.click(more);
    await waitFor(() => expect(titles()).toHaveLength(120));
    await waitFor(() => expect(document.activeElement).toBe(screen.getByRole('button', { name: /^Task 101 / })));
  });
});
