import { beforeEach, describe, expect, it, vi } from 'vitest';
import { empty, fakeFetch, json } from '../test/fakeFetch';
import { request } from './client';
import { ApiError } from './errors';

const failure = async (call: Promise<unknown>) => {
  const error = await call.then(() => undefined, (e: unknown) => e);
  expect(error).toBeInstanceOf(ApiError);
  return error as ApiError;
};

describe('request', () => {
  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=first; path=/';
  });

  it('reads the CSRF cookie again on every mutation and not on reads', async () => {
    const api = fakeFetch(() => empty());
    await request('POST', '/a');
    document.cookie = 'XSRF-TOKEN=second; path=/';
    await request('PUT', '/b', {});
    await request('DELETE', '/c');
    await request('GET', '/d');
    expect(api.calls.map((c) => c.headers['X-XSRF-TOKEN'])).toEqual(['first', 'second', 'second', undefined]);
  });

  it('asks for a token with GET /session when there is no cookie', async () => {
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
    const api = fakeFetch((c) => {
      if (c.method === 'GET') {
        document.cookie = 'XSRF-TOKEN=fresh; path=/';
        return empty(401);
      }
      return empty();
    });
    await request('POST', '/session', {});
    expect(api.calls.map((c) => [c.method, c.path, c.headers['X-XSRF-TOKEN']])).toEqual([
      ['GET', '/session', undefined],
      ['POST', '/session', 'fresh'],
    ]);
  });

  it('treats a malformed cookie as absent', async () => {
    document.cookie = 'XSRF-TOKEN=%E0%A4%A; path=/';
    const api = fakeFetch((c) => {
      if (c.method === 'GET') {
        document.cookie = 'XSRF-TOKEN=fresh; path=/';
        return empty(401);
      }
      return empty();
    });
    await request('POST', '/tasks', {});
    expect(api.calls.map((c) => [c.method, c.headers['X-XSRF-TOKEN']])).toEqual([['GET', undefined], ['POST', 'fresh']]);
  });

  it('refreshes the token and retries once after a 403', async () => {
    let posts = 0;
    const api = fakeFetch((c) => {
      if (c.method === 'GET') {
        document.cookie = 'XSRF-TOKEN=fresh; path=/';
        return json({});
      }
      return ++posts === 1 ? empty(403) : json({ ok: true });
    });
    await expect(request('POST', '/tasks', {})).resolves.toEqual({ ok: true });
    expect(api.calls.map((c) => c.method)).toEqual(['POST', 'GET', 'POST']);
    expect(api.calls[2]?.headers['X-XSRF-TOKEN']).toBe('fresh');
  });

  it('gives up after a second 403', async () => {
    const api = fakeFetch((c) => (c.method === 'GET' ? json({}) : empty(403)));
    expect((await failure(request('POST', '/tasks', {}))).kind).toBe('forbidden');
    expect(api.sent('POST', '/tasks')).toHaveLength(2);
  });

  it('does not retry a 403 on a read', async () => {
    const api = fakeFetch(() => empty(403));
    await failure(request('GET', '/tasks'));
    expect(api.calls).toHaveLength(1);
  });

  it('carries Retry-After', async () => {
    fakeFetch(() => empty(429, { 'Retry-After': '90' }));
    const error = await failure(request('POST', '/session', {}));
    expect([error.kind, error.retryAfter]).toEqual(['rateLimited', 90]);
  });

  it.each([[400, 'invalid'], [401, 'unauthorized'], [404, 'notFound'], [409, 'conflict'], [500, 'unknown'],
    [502, 'unavailable'], [503, 'unavailable'], [504, 'unavailable']])('maps %i to %s', async (status, kind) => {
    fakeFetch(() => empty(status));
    expect((await failure(request('GET', '/x'))).kind).toBe(kind);
  });

  it('reports a network failure as unavailable', async () => {
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('failed')));
    expect((await failure(request('GET', '/x'))).kind).toBe('unavailable');
  });

  it('returns nothing for 204 and refuses a body that is not JSON', async () => {
    fakeFetch((c) => (c.path === '/none' ? empty() : new Response('<html>')));
    await expect(request('GET', '/none')).resolves.toBeUndefined();
    expect((await failure(request('GET', '/html'))).kind).toBe('unknown');
  });
});
