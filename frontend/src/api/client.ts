import { ApiError, type ApiErrorKind } from './errors';

type Method = 'GET' | 'POST' | 'PUT' | 'DELETE';

/** A request that never answers would otherwise leave the panel saving forever. */
const TIMEOUT_MS = 30_000;

const KINDS: Record<number, ApiErrorKind> = {
  400: 'invalid',
  401: 'unauthorized',
  403: 'forbidden',
  404: 'notFound',
  409: 'conflict',
  429: 'rateLimited',
  502: 'unavailable',
  503: 'unavailable',
  504: 'unavailable',
};

function csrfToken(): string | undefined {
  const match = /(?:^|;\s*)XSRF-TOKEN=([^;]*)/.exec(document.cookie);
  if (!match?.[1]) return undefined;
  try {
    return decodeURIComponent(match[1]);
  } catch {
    // A malformed cookie is as good as none: GET /session hands out another.
    return undefined;
  }
}

async function send(method: Method, path: string, body?: unknown): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (method !== 'GET') {
    const token = csrfToken();
    if (token) headers['X-XSRF-TOKEN'] = token;
  }
  try {
    return await fetch(path, {
      method,
      headers,
      credentials: 'same-origin',
      body: body === undefined ? null : JSON.stringify(body),
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
  } catch {
    throw new ApiError('unavailable');
  }
}

/** GET /session hands out the token cookie even when it answers 401. */
async function refreshToken(): Promise<void> {
  const response = await send('GET', '/session');
  if (!response.ok && response.status !== 401) throw toError(response);
}

function toError(response: Response): ApiError {
  const retryAfter = Number(response.headers.get('Retry-After') ?? NaN);
  return new ApiError(KINDS[response.status] ?? 'unknown', Number.isFinite(retryAfter) ? retryAfter : undefined);
}

export async function request<T>(method: Method, path: string, body?: unknown): Promise<T> {
  const mutation = method !== 'GET';
  if (mutation && !csrfToken()) await refreshToken();
  let response = await send(method, path, body);
  // A 403 is a CSRF refusal that changed nothing, so repeating once is safe.
  if (mutation && response.status === 403) {
    await refreshToken();
    response = await send(method, path, body);
  }
  if (!response.ok) throw toError(response);
  if (response.status === 204) return undefined as T;
  try {
    return (await response.json()) as T;
  } catch {
    throw new ApiError('unknown');
  }
}
