import { useCallback, useRef, useState } from 'react';
import { errorMessage } from '../api/errors';
import type { Person, Task, TaskStatus } from '../api/types';
import { Tabs } from './Tabs';
import { TaskList } from './TaskList';
import { TaskPanel } from './TaskPanel';
import { useTasks } from './useTasks';
import { useToday } from './useToday';

interface Props {
  person: Person;
  onLogout: () => Promise<void>;
  onExpired: () => void;
}

export function TasksPage({ person, onLogout, onExpired }: Props) {
  const tasks = useTasks(onExpired);
  const today = useToday();
  const [status, setStatus] = useState<TaskStatus>('OPEN');
  const [panel, setPanel] = useState<{ task: Task | undefined; opener: HTMLElement; key: number }>();
  const panels = useRef(0);
  const [logoutError, setLogoutError] = useState<string>();
  const [toggleError, setToggleError] = useState<string>();
  const leaving = useRef(false);
  const newTask = useRef<HTMLButtonElement>(null);
  const selectedTab = useRef<HTMLButtonElement>(null);
  const focusTab = useCallback(() => selectedTab.current?.focus(), []);

  const open = (task: Task | undefined, opener: HTMLElement) => {
    setToggleError(undefined);
    setPanel({ task, opener, key: ++panels.current });
  };

  function toggle(task: Task) {
    setToggleError(undefined);
    tasks.toggle(task).catch((error: unknown) => setToggleError(errorMessage(error)));
  }

  async function logout() {
    if (leaving.current) return;
    leaving.current = true;
    setLogoutError(undefined);
    try {
      await onLogout();
    } catch (error) {
      setLogoutError(`Não foi possível sair: sua sessão continua aberta. ${errorMessage(error)}`);
    } finally {
      leaving.current = false;
    }
  }

  const list = tasks.lists[status];

  return (
    <>
      <div inert={panel !== undefined} className="mx-auto flex w-full max-w-180 flex-col gap-4 px-4 pb-20">
        <header className="flex items-center justify-between gap-3 border-b border-line py-3">
          <span className="text-lg font-bold text-accent">Flow</span>
          <span className="ml-auto min-w-0 text-right text-sm wrap-anywhere text-muted">{person.name}</span>
          <button type="button" className="btn" onClick={() => void logout()}>Sair</button>
        </header>
        {logoutError && <div role="alert" className="notice">{logoutError}</div>}
        <main className="flex flex-col gap-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h1 className="text-2xl font-semibold">Tarefas</h1>
            <button ref={newTask} type="button" className="btn btn-primary" onClick={(e) => open(undefined, e.currentTarget)}>
              Nova tarefa
            </button>
          </div>
          {toggleError && <div role="alert" className="notice">{toggleError}</div>}
          <Tabs
            selected={status}
            counts={{ OPEN: tasks.lists.OPEN.total, COMPLETED: tasks.lists.COMPLETED.total }}
            selectedRef={selectedTab}
            onSelect={setStatus}
          />
          <div id="task-panel" role="tabpanel" aria-labelledby={`tab-${status}`} className="flex flex-col gap-3">
            <TaskList
              key={status}
              status={status}
              list={list}
              today={today}
              pending={tasks.pending}
              onToggle={toggle}
              onOpen={open}
              onRetry={() => void tasks.reload(status)}
              onLoadMore={() => void tasks.loadMore(status)}
              onFocusLost={focusTab}
            />
          </div>
        </main>
      </div>
      <p role="status" className="toast">
        {tasks.announcement.text && <span key={tasks.announcement.count}>{tasks.announcement.text}</span>}
      </p>
      {panel && (
        <TaskPanel
          key={panel.key}
          task={panel.task}
          pending={tasks.pending}
          opener={panel.opener}
          fallbackFocus={newTask}
          onClose={() => setPanel(undefined)}
          onCreate={tasks.create}
          onSave={tasks.save}
          onFetch={tasks.fetchTask}
          onToggle={tasks.toggle}
        />
      )}
    </>
  );
}
