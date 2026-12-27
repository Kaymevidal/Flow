import { useRef, useState, type FormEvent } from 'react';
import { loginMessage } from './loginMessage';

interface Props {
  notice: string | undefined;
  onLogin: (email: string, password: string) => Promise<void>;
}

export function LoginScreen({ notice, onLogin }: Props) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [message, setMessage] = useState(notice);
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);
  const passwordField = useRef<HTMLInputElement>(null);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setMessage(undefined);
    try {
      await onLogin(email, password);
    } catch (failure) {
      setMessage(loginMessage(failure));
      setPassword('');
      passwordField.current?.focus();
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  return (
    <main className="screen">
      <h1 className="text-2xl font-semibold">Entrar no Flow</h1>
      {message && <div role="alert" className="notice">{message}</div>}
      {/* method="post" keeps the password out of the URL even if the handler fails. */}
      <form method="post" action="/session" className="flex w-full flex-col gap-4" onSubmit={(e) => void submit(e)}>
        <label className="field">
          E-mail
          <input
            className="input"
            type="email"
            name="email"
            autoComplete="username"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </label>
        <label className="field">
          Senha
          <input
            ref={passwordField}
            className="input"
            type="password"
            name="password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </label>
        <button type="submit" className="btn btn-primary" aria-disabled={busy}>Entrar</button>
      </form>
    </main>
  );
}
