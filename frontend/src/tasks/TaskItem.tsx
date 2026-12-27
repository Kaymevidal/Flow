import type { Priority, Task } from '../api/types';
import { formatDueDate, isOverdue } from './dates';

export const PRIORITY_LABELS: Record<Priority, string> = { LOW: 'Baixa', NORMAL: 'Normal', HIGH: 'Alta' };

interface Props {
  task: Task;
  today: string;
  busy: boolean;
  onToggle: (task: Task) => void;
  onOpen: (task: Task, opener: HTMLElement) => void;
}

export function TaskItem({ task, today, busy, onToggle, onOpen }: Props) {
  const done = task.status === 'COMPLETED';
  const overdue = !done && !!task.dueDate && isOverdue(task.dueDate, today);
  const due = task.dueDate ? formatDueDate(task.dueDate, today) : undefined;

  return (
    <li className="flex items-start gap-1 border-b border-line last:border-b-0">
      <button
        type="button"
        className="toggle"
        data-toggle
        aria-label={`${done ? 'Reabrir' : 'Concluir'}: ${task.title}`}
        aria-disabled={busy}
        onClick={() => onToggle(task)}
      >
        <span aria-hidden="true" className={done ? 'check check-done' : 'check'}>{done ? '✓' : ''}</span>
      </button>
      <button type="button" className="open-task" data-open onClick={(e) => onOpen(task, e.currentTarget)}>
        <span className={done ? 'text-muted line-through' : ''}>{task.title}</span>{' '}
        <span className="flex flex-wrap gap-x-3 text-sm text-muted">
          <span className={task.priority === 'HIGH' ? 'font-semibold text-high' : ''}>
            {task.priority === 'HIGH' && <span aria-hidden="true">▲ </span>}
            Prioridade <span>{PRIORITY_LABELS[task.priority]}</span>
          </span>{' '}
          {due &&
            (overdue ? (
              <span className="font-semibold text-danger">Venceu {due === 'Ontem' ? 'ontem' : `em ${due}`}</span>
            ) : (
              <span>Prazo: <span>{due}</span></span>
            ))}
        </span>
      </button>
    </li>
  );
}
