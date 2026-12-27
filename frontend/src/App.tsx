import { LoginScreen } from './session/LoginScreen';
import { useSession } from './session/useSession';
import { TasksPage } from './tasks/TasksPage';

export function App() {
  const { state, retry, login, logout, expire } = useSession();

  switch (state.phase) {
    case 'loading':
      return (
        <main className="screen">
          <p role="status" className="muted">Carregando…</p>
        </main>
      );
    case 'error':
      return (
        <main className="screen">
          <div role="alert" className="notice">{state.message}</div>
          <button type="button" className="btn" onClick={retry}>Tentar novamente</button>
        </main>
      );
    case 'anonymous':
      return <LoginScreen notice={state.notice} onLogin={login} />;
    case 'authenticated':
      // Unmounting on any other phase is what drops every task from memory.
      return <TasksPage key={state.epoch} person={state.person} onLogout={logout} onExpired={expire} />;
  }
}
