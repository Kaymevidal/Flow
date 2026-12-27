import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiError, errorMessage, kindOf } from '../api/errors';
import { currentPerson, signIn, signOut } from '../api/session';
import type { Person } from '../api/types';

export const EXPIRED_MESSAGE = 'Sua sessão expirou. Entre novamente.';

export type SessionState =
  | { phase: 'loading' }
  | { phase: 'error'; message: string }
  | { phase: 'anonymous'; notice?: string | undefined }
  | { phase: 'authenticated'; person: Person; epoch: number };

export function useSession() {
  const [state, setState] = useState<SessionState>({ phase: 'loading' });
  const epoch = useRef(0);
  /** Changes with every change of session, so that answers asked before it can be told apart. */
  const generation = useRef(0);
  const leaving = useRef(false);
  const expiredWhileLeaving = useRef(false);

  const move = useCallback((next: SessionState) => {
    generation.current += 1;
    setState(next);
  }, []);

  const enter = useCallback(
    (person: Person) => {
      epoch.current += 1;
      move({ phase: 'authenticated', person, epoch: epoch.current });
    },
    [move],
  );

  const load = useCallback(async () => {
    move({ phase: 'loading' });
    const asked = generation.current;
    try {
      const person = await currentPerson();
      if (asked !== generation.current) return;
      if (person) enter(person);
      else move({ phase: 'anonymous' });
    } catch (error) {
      if (asked === generation.current) move({ phase: 'error', message: errorMessage(error) });
    }
  }, [enter, move]);

  useEffect(() => {
    void load();
  }, [load]);

  const login = useCallback(
    async (email: string, password: string) => {
      await signIn(email, password);
      // The credentials were accepted: a failure from here on is not about them.
      try {
        const person = await currentPerson();
        if (!person) throw new ApiError('unknown');
        enter(person);
      } catch (error) {
        move({ phase: 'error', message: errorMessage(error) });
      }
    },
    [enter, move],
  );

  const expire = useCallback(() => {
    // A deliberate logout ends the session too; its own answer decides what is said.
    if (leaving.current) expiredWhileLeaving.current = true;
    else move({ phase: 'anonymous', notice: EXPIRED_MESSAGE });
  }, [move]);

  /** Rejects when the session may still be open, so the person is not told they left. */
  const logout = useCallback(async () => {
    leaving.current = true;
    expiredWhileLeaving.current = false;
    try {
      await signOut();
    } catch (error) {
      if (kindOf(error) !== 'unauthorized') {
        leaving.current = false;
        if (expiredWhileLeaving.current) return expire();
        throw error;
      }
    }
    leaving.current = false;
    move({ phase: 'anonymous' });
  }, [expire, move]);

  const personId = state.phase === 'authenticated' ? state.person.id : undefined;

  // Another tab may have signed out, or in as somebody else, while this one was not being looked at.
  useEffect(() => {
    if (personId === undefined) return;
    let checking: number | undefined;

    async function check() {
      const asked = generation.current;
      if (checking === asked || leaving.current) return;
      checking = asked;
      try {
        const person = await currentPerson();
        if (asked !== generation.current || leaving.current) return;
        if (!person) expire();
        else if (person.id !== personId) enter(person);
      } catch {
        // Nothing is known, so nothing changes.
      } finally {
        if (checking === asked) checking = undefined;
      }
    }

    const onVisibility = () => {
      if (document.visibilityState === 'visible') void check();
    };
    const onPageShow = (event: PageTransitionEvent) => {
      if (event.persisted) void check();
    };
    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('pageshow', onPageShow);
    return () => {
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('pageshow', onPageShow);
    };
  }, [personId, enter, expire]);

  return { state, retry: load, login, logout, expire };
}
