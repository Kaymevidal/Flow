import { ApiError, errorMessage, kindOf } from '../api/errors';

function waitText(seconds: number | undefined): string {
  if (seconds === undefined) return 'alguns instantes';
  if (seconds >= 60) {
    const minutes = Math.ceil(seconds / 60);
    return minutes === 1 ? '1 minuto' : `${minutes} minutos`;
  }
  return seconds === 1 ? '1 segundo' : `${seconds} segundos`;
}

export function loginMessage(error: unknown): string {
  switch (kindOf(error)) {
    case 'unauthorized':
      return 'E-mail ou senha incorretos.';
    case 'rateLimited':
      return `Muitas tentativas. Tente novamente em ${waitText(error instanceof ApiError ? error.retryAfter : undefined)}.`;
    case 'invalid':
      return 'Confira o e-mail e a senha.';
    default:
      return errorMessage(error);
  }
}
