import type { Priority, Task, TaskInput } from '../api/types';

export interface FormValues {
  title: string;
  description: string;
  dueDate: string;
  priority: Priority;
}

export function formValues(task: Task | undefined): FormValues {
  return {
    title: task?.title ?? '',
    description: task?.description ?? '',
    dueDate: task?.dueDate ?? '',
    priority: task?.priority ?? 'NORMAL',
  };
}

export function sameValues(a: FormValues, b: FormValues): boolean {
  return a.title === b.title && a.description === b.description && a.dueDate === b.dueDate && a.priority === b.priority;
}

/** Empty optional fields are omitted: on an edit that is what removes them. */
export function toInput({ title, description, dueDate, priority }: FormValues): TaskInput {
  return { title, priority, ...(description && { description }), ...(dueDate && { dueDate }) };
}
