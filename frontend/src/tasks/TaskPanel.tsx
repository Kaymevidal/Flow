import { useEffect, useRef, useState, type FormEvent, type RefObject } from 'react';
import { errorMessage, kindOf } from '../api/errors';
import type { Task, TaskInput } from '../api/types';
import { formatInstant } from './dates';
import { TaskFields } from './TaskFields';
import { formValues, sameValues, toInput, type FormValues } from './taskForm';
import { useModal } from './useModal';

interface Props {
  /** Absent when creating. */
  task: Task | undefined;
  /** Ids of tasks with a completion or reopening in flight. */
  pending: ReadonlySet<string>;
  opener: HTMLElement;
  fallbackFocus: RefObject<HTMLElement | null>;
  onClose: () => void;
  onCreate: (input: TaskInput) => Promise<Task>;
  onSave: (id: string, input: TaskInput, version: number) => Promise<Task>;
  onFetch: (id: string) => Promise<Task>;
  onToggle: (task: Task) => Promise<Task | undefined>;
}

export function TaskPanel({ task, pending, opener, fallbackFocus, onClose, onCreate, onSave, onFetch, onToggle }: Props) {
  // The task as read when the panel opened: its version is what an edit is based on.
  const [base, setBase] = useState(task);
  const [values, setValues] = useState<FormValues>(() => formValues(task));
  const latest = useRef(values);
  const [error, setError] = useState<string>();
  // A conflict lasts until the current version is read, even if reading it fails.
  const [stale, setStale] = useState(false);
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);
  const [confirming, setConfirming] = useState(false);
  const alive = useRef(true);
  const dialog = useRef<HTMLDivElement>(null);
  const keep = useRef<HTMLButtonElement>(null);
  const dirty = !sameValues(values, formValues(base));

  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);

  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  useEffect(() => {
    if (confirming) keep.current?.focus();
  }, [confirming]);

  function change(patch: Partial<FormValues>) {
    latest.current = { ...latest.current, ...patch };
    setValues(latest.current);
  }

  const focusTitle = () => dialog.current?.querySelector<HTMLElement>('input')?.focus();

  function resumeEditing() {
    setConfirming(false);
    focusTitle();
  }

  function requestClose() {
    // While a request is in flight the text may be saved any moment: asking to discard it would mislead.
    if (inFlight.current) return;
    if (confirming) resumeEditing();
    else if (dirty) setConfirming(true);
    else onClose();
  }

  useModal(dialog, requestClose, opener, fallbackFocus);

  /** One request at a time; answers for a panel that is gone are ignored. */
  async function run(action: () => Promise<void>) {
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setError(undefined);
    try {
      await action();
    } catch (failure) {
      if (!alive.current) return;
      setError(errorMessage(failure));
      if (kindOf(failure) === 'conflict') setStale(true);
    } finally {
      inFlight.current = false;
      if (alive.current) setBusy(false);
    }
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    // Enter in a field must not save what the person is being asked about discarding.
    if (confirming) return;
    void run(async () => {
      const sent = latest.current;
      const saved = base ? await onSave(base.id, toInput(sent), base.version) : await onCreate(toInput(sent));
      if (!alive.current) return;
      if (latest.current === sent) return onClose();
      // Something was typed while saving: stay open, now editing the saved task.
      setBase(saved);
      setStale(false);
    });
  }

  function reloadCurrent(id: string) {
    void run(async () => {
      const current = await onFetch(id);
      if (!alive.current) return;
      setBase(current);
      setStale(false);
      latest.current = formValues(current);
      setValues(latest.current);
      // The button that was pressed goes away with the error.
      focusTitle();
    });
  }

  function toggle(current: Task) {
    void run(async () => {
      const result = await onToggle(current);
      if (!alive.current || !result) return;
      if (sameValues(latest.current, formValues(current))) return onClose();
      // Unsaved text stays. The new version is adopted only if nobody else changed the content.
      if (sameValues(formValues(current), formValues(result))) {
        setBase(result);
        setStale(false);
      } else setBase({ ...current, status: result.status, completedAt: result.completedAt ?? null });
    });
  }

  const name = base ? 'Editar tarefa' : 'Nova tarefa';

  return (
    <div className="fixed inset-0 z-10 flex justify-end">
      <div className="absolute inset-0 bg-black/40" onClick={requestClose} />
      <div ref={dialog} role="dialog" aria-modal="true" aria-label={name} tabIndex={-1} className="panel">
        <h2 className="text-xl font-semibold">{name}</h2>
        <form className="flex flex-col gap-4" onSubmit={submit}>
          <TaskFields values={values} onChange={change} />
          {(error || stale) && (
            <div className="notice flex flex-col items-start gap-2">
              {error && <span role="alert">{error}</span>}
              {stale && base && (
                <button type="button" className="btn" aria-disabled={busy} onClick={() => reloadCurrent(base.id)}>
                  Carregar versão atual
                </button>
              )}
            </div>
          )}
          {/* Distinct keys: a reused button would turn into "submit" while its own click is still being handled. */}
          {confirming ? (
            <div key="confirm" role="group" aria-label="Descartar alterações?" className="notice flex flex-wrap items-center gap-2">
              <p className="w-full font-semibold">Descartar alterações?</p>
              <button type="button" className="btn" onClick={onClose}>Descartar</button>
              <button ref={keep} type="button" className="btn btn-primary" onClick={resumeEditing}>Continuar editando</button>
            </div>
          ) : (
            <div key="actions" className="flex flex-wrap justify-end gap-2">
              {base && (
                <button
                  type="button"
                  className="btn mr-auto max-sm:w-full"
                  aria-disabled={busy || pending.has(base.id)}
                  onClick={() => toggle(base)}
                >
                  {base.status === 'OPEN' ? 'Concluir tarefa' : 'Reabrir tarefa'}
                </button>
              )}
              <button type="button" className="btn" aria-disabled={busy} onClick={requestClose}>Cancelar</button>
              <button type="submit" className="btn btn-primary" aria-disabled={busy}>
                {base ? 'Salvar' : 'Criar tarefa'}
              </button>
            </div>
          )}
        </form>
        {base && (
          <dl className="border-t border-line pt-3 text-sm text-muted">
            <div className="flex gap-2"><dt>Criada em</dt><dd>{formatInstant(base.createdAt)}</dd></div>
            {base.completedAt && (
              <div className="flex gap-2"><dt>Concluída em</dt><dd>{formatInstant(base.completedAt)}</dd></div>
            )}
          </dl>
        )}
      </div>
    </div>
  );
}
