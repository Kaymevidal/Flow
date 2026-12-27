export type Priority = 'LOW' | 'NORMAL' | 'HIGH';
export type TaskStatus = 'OPEN' | 'COMPLETED';

export interface Person {
  id: string;
  name: string;
  email: string;
}

export interface Task {
  id: string;
  title: string;
  description?: string | null;
  priority: Priority;
  dueDate?: string | null;
  status: TaskStatus;
  completedAt?: string | null;
  createdAt: string;
  updatedAt: string;
  version: number;
}

export interface TaskPage {
  items: Task[];
  page: number;
  size: number;
  totalItems: number;
}

export interface TaskInput {
  title: string;
  description?: string;
  priority: Priority;
  dueDate?: string;
}
