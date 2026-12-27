import { act, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { task } from '../test/fakeFetch';
import { signedIn } from '../test/server';
import { formatDueDate, isOverdue, localDate } from './dates';

declare const process: { env: Record<string, string | undefined> };
const zone = process.env.TZ;

afterEach(() => {
  process.env.TZ = zone;
});

describe.each(['America/Sao_Paulo', 'Pacific/Pago_Pago', 'UTC', 'Pacific/Kiritimati', 'Asia/Kolkata'])('in %s', (tz) => {
  it('reads today from the local clock just before and after midnight', () => {
    process.env.TZ = tz;
    expect(localDate(new Date(2026, 0, 31, 23, 59, 59))).toBe('2026-01-31');
    expect(localDate(new Date(2026, 1, 1, 0, 0, 0))).toBe('2026-02-01');
  });

  it('names dates around today without shifting them', () => {
    process.env.TZ = tz;
    expect(formatDueDate('2026-03-01', '2026-03-01')).toBe('Hoje');
    expect(formatDueDate('2026-03-01', '2026-02-28')).toBe('Amanhã');
    expect(formatDueDate('2025-12-31', '2026-01-01')).toBe('Ontem');
    expect(formatDueDate('2026-01-31', '2026-03-01')).toBe('31 de jan.');
    expect(formatDueDate('2025-01-31', '2026-03-01')).toBe('31 de jan. de 2025');
    expect(isOverdue('2026-02-28', '2026-03-01')).toBe(true);
    expect(isOverdue('2026-03-01', '2026-03-01')).toBe(false);
  });
});

describe('due dates on screen', () => {
  it('rolls over at midnight and marks only open past tasks as overdue', async () => {
    vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] });
    vi.setSystemTime(new Date(2026, 4, 10, 23, 59, 50));
    const { user } = await signedIn([
      task('1', { dueDate: '2026-05-10' }),
      task('2', { dueDate: '2026-05-10', status: 'COMPLETED' }),
    ]);
    expect(screen.getByText('Hoje')).toBeTruthy();
    expect(screen.queryByText(/Venceu/)).toBeNull();
    act(() => {
      vi.advanceTimersByTime(30_000);
    });
    expect(screen.getByText('Venceu ontem')).toBeTruthy();
    await user.click(screen.getByRole('tab', { name: /Concluídas/ }));
    expect(screen.queryByText(/Venceu/)).toBeNull();
    expect(screen.getByText('Ontem')).toBeTruthy();
  });
});
