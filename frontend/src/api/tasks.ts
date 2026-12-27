import { request } from './client';
import type { Task, TaskInput, TaskPage, TaskStatus } from './types';

export const PAGE_SIZE = 50;

const taskPath = (id: string) => `/tasks/${encodeURIComponent(id)}`;

export function listTasks(status: TaskStatus, page: number): Promise<TaskPage> {
  return request('GET', `/tasks?status=${status}&page=${page}&size=${PAGE_SIZE}`);
}

export function getTask(id: string): Promise<Task> {
  return request('GET', taskPath(id));
}

export function createTask(input: TaskInput): Promise<Task> {
  return request('POST', '/tasks', input);
}

export function updateTask(id: string, input: TaskInput, version: number): Promise<Task> {
  return request('PUT', taskPath(id), { ...input, version });
}

export function completeTask(id: string): Promise<Task> {
  return request('POST', `${taskPath(id)}/completion`);
}

export function reopenTask(id: string): Promise<Task> {
  return request('DELETE', `${taskPath(id)}/completion`);
}
