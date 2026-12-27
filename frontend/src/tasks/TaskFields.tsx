import type { Priority } from '../api/types';
import type { FormValues } from './taskForm';
import { PRIORITY_LABELS } from './TaskItem';

const PRIORITIES: Priority[] = ['LOW', 'NORMAL', 'HIGH'];

// maxlength counts UTF-16 units and the server counts code points (200 and 10000): twice the
// server's limit is the smallest value that never refuses a valid text.
const TITLE_MAX_UNITS = 400;
const DESCRIPTION_MAX_UNITS = 20_000;

interface Props {
  values: FormValues;
  onChange: (change: Partial<FormValues>) => void;
}

export function TaskFields({ values, onChange }: Props) {
  return (
    <>
      <label className="field">
        Título
        <input
          className="input"
          type="text"
          required
          maxLength={TITLE_MAX_UNITS}
          autoComplete="off"
          value={values.title}
          onChange={(e) => onChange({ title: e.target.value })}
        />
      </label>
      <label className="field">
        Descrição
        <textarea
          className="input min-h-32 resize-y"
          rows={5}
          maxLength={DESCRIPTION_MAX_UNITS}
          value={values.description}
          onChange={(e) => onChange({ description: e.target.value })}
        />
      </label>
      <div className="flex flex-wrap gap-4">
        <label className="field min-w-40 flex-1">
          Prazo
          <input className="input" type="date" value={values.dueDate} onChange={(e) => onChange({ dueDate: e.target.value })} />
        </label>
        <label className="field min-w-40 flex-1">
          Prioridade
          <select
            className="input"
            value={values.priority}
            onChange={(e) => onChange({ priority: PRIORITIES.find((p) => p === e.target.value) ?? 'NORMAL' })}
          >
            {PRIORITIES.map((priority) => (
              <option key={priority} value={priority}>{PRIORITY_LABELS[priority]}</option>
            ))}
          </select>
        </label>
      </div>
    </>
  );
}
