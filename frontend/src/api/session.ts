import { request } from './client';
import { kindOf } from './errors';
import type { Person } from './types';

/** Null when nobody is signed in. */
export async function currentPerson(): Promise<Person | null> {
  try {
    return await request<Person>('GET', '/session');
  } catch (error) {
    if (kindOf(error) === 'unauthorized') return null;
    throw error;
  }
}

export function signIn(email: string, password: string): Promise<void> {
  return request('POST', '/session', { email, password });
}

export function signOut(): Promise<void> {
  return request('DELETE', '/session');
}
