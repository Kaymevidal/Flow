import type { KeyboardEvent, Ref } from 'react';
import type { TaskStatus } from '../api/types';

const TABS: { status: TaskStatus; label: string }[] = [
  { status: 'OPEN', label: 'Pendentes' },
  { status: 'COMPLETED', label: 'Concluídas' },
];

interface Props {
  selected: TaskStatus;
  counts: Record<TaskStatus, number | undefined>;
  selectedRef: Ref<HTMLButtonElement>;
  onSelect: (status: TaskStatus) => void;
}

export function Tabs({ selected, counts, selectedRef, onSelect }: Props) {
  function onKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    const index = TABS.findIndex((tab) => tab.status === selected);
    const target = {
      ArrowLeft: (index - 1 + TABS.length) % TABS.length,
      ArrowRight: (index + 1) % TABS.length,
      Home: 0,
      End: TABS.length - 1,
    }[event.key];
    const next = target === undefined ? undefined : TABS[target];
    if (!next) return;
    event.preventDefault();
    onSelect(next.status);
    event.currentTarget.querySelector<HTMLElement>(`#tab-${next.status}`)?.focus();
  }

  return (
    <div role="tablist" aria-label="Situação das tarefas" className="flex gap-1 border-b border-line" onKeyDown={onKeyDown}>
      {TABS.map(({ status, label }) => (
        <button
          key={status}
          ref={status === selected ? selectedRef : undefined}
          id={`tab-${status}`}
          type="button"
          role="tab"
          aria-selected={status === selected}
          aria-controls="task-panel"
          tabIndex={status === selected ? 0 : -1}
          className="tab"
          onClick={() => onSelect(status)}
        >
          {label}
          {counts[status] !== undefined && <> <span className="count">{counts[status]}</span></>}
        </button>
      ))}
    </div>
  );
}
