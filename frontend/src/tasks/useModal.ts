import { useEffect, useRef, type RefObject } from 'react';

const FOCUSABLE = 'button, input, textarea, select, [href], [tabindex]:not([tabindex="-1"])';

/** Keeps focus and keyboard inside the dialog, and gives focus back when it closes. */
export function useModal(
  dialog: RefObject<HTMLElement | null>,
  onEscape: () => void,
  opener: HTMLElement,
  fallback: RefObject<HTMLElement | null>,
) {
  const escape = useRef(onEscape);
  useEffect(() => {
    escape.current = onEscape;
  });

  useEffect(() => {
    dialog.current?.querySelector<HTMLElement>('input, textarea')?.focus();

    function onKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        // While composing text, Escape cancels the composition, not the dialog.
        if (event.isComposing) return;
        event.preventDefault();
        escape.current();
        return;
      }
      if (event.key !== 'Tab' || !dialog.current) return;
      const all = Array.from(dialog.current.querySelectorAll<HTMLElement>(FOCUSABLE));
      const first = all[0];
      const last = all.at(-1);
      const active = document.activeElement;
      const outside = !dialog.current.contains(active);
      if (event.shiftKey && (outside || active === first || active === dialog.current)) {
        event.preventDefault();
        last?.focus();
      } else if (!event.shiftKey && (outside || active === last)) {
        event.preventDefault();
        first?.focus();
      }
    }

    const fallbackElement = fallback.current;
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      (opener.isConnected ? opener : fallbackElement)?.focus();
    };
  }, [dialog, opener, fallback]);
}
