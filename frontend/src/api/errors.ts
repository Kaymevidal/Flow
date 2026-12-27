export type ApiErrorKind =
  | 'unauthorized'
  | 'forbidden'
  | 'invalid'
  | 'notFound'
  | 'conflict'
  | 'rateLimited'
  | 'unavailable'
  | 'unknown';

export class ApiError extends Error {
  readonly kind: ApiErrorKind;
  readonly retryAfter: number | undefined;

  constructor(kind: ApiErrorKind, retryAfter?: number) {
    super(kind);
    this.name = 'ApiError';
    this.kind = kind;
    this.retryAfter = retryAfter;
  }
}

export function kindOf(error: unknown): ApiErrorKind {
  return error instanceof ApiError ? error.kind : 'unknown';
}

export const UNAVAILABLE_MESSAGE = 'Não foi possível falar com o servidor. Verifique se ele está em execução.';

/** Text for the person. Server bodies are never shown. */
export function errorMessage(error: unknown): string {
  switch (kindOf(error)) {
    case 'unavailable':
      return UNAVAILABLE_MESSAGE;
    case 'notFound':
      return 'Esta tarefa não existe mais.';
    case 'conflict':
      return 'Esta tarefa foi alterada em outro lugar.';
    case 'invalid':
      return 'O servidor não aceitou os dados. Confira o título, a descrição e o prazo.';
    default:
      return 'Algo deu errado. Tente novamente.';
  }
}
