import { useEffect, useState } from 'react';
import { localDate } from './dates';

/** Follows the local date, so that a page left open rolls over at midnight. */
export function useToday(): string {
  const [today, setToday] = useState(() => localDate(new Date()));

  useEffect(() => {
    const update = () => setToday(localDate(new Date()));
    const timer = window.setInterval(update, 30_000);
    document.addEventListener('visibilitychange', update);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', update);
    };
  }, []);

  return today;
}
