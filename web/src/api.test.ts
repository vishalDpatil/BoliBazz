import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, ApiError, newKey, submitMultipart, upload } from './api';

describe('api client', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('performs GET requests and parses JSON', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ id: 't1', name: 'Cup' }), { status: 200 }),
    );
    const res = await api<{ id: string; name: string }>('/api/v1/tournaments/t1');
    expect(res).toEqual({ id: 't1', name: 'Cup' });
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1', expect.objectContaining({
      method: 'GET',
      credentials: 'same-origin',
    }));
  });

  it('returns undefined on 204 No Content', async () => {
    document.cookie = 'XSRF-TOKEN=abc; path=/';
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    const res = await api<void>('/api/v1/tournaments/t1', { method: 'DELETE' });
    expect(res).toBeUndefined();
  });

  it('fetches CSRF token via /api/v1/auth/me before mutating when cookie is missing', async () => {
    fetchMock
      .mockImplementationOnce(async () => {
        document.cookie = 'XSRF-TOKEN=token%20123; path=/';
        return new Response('{}', { status: 200 });
      })
      .mockResolvedValueOnce(new Response(JSON.stringify({ ok: true }), { status: 200 }));

    const res = await api<{ ok: boolean }>('/api/v1/tournaments', {
      method: 'POST',
      body: { name: 'BoliBazz' },
    });
    expect(res).toEqual({ ok: true });
    expect(fetchMock).toHaveBeenNthCalledWith(1, '/api/v1/auth/me', { credentials: 'same-origin' });
    const [, init] = fetchMock.mock.calls[1];
    expect(init.headers['X-XSRF-TOKEN']).toBe('token 123');
    expect(init.headers['Content-Type']).toBe('application/json');
    expect(init.body).toBe(JSON.stringify({ name: 'BoliBazz' }));
  });

  it('redirects to /login on 401 for non-auth, non-viewer endpoints and throws ApiError', async () => {
    const assignMock = vi.fn();
    vi.stubGlobal('location', { ...window.location, assign: assignMock });
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ code: 'UNAUTHENTICATED', detail: 'Session expired' }), { status: 401 }),
    );

    await expect(api('/api/v1/tournaments')).rejects.toMatchObject({
      status: 401,
      code: 'UNAUTHENTICATED',
      message: 'Session expired',
    });
    expect(assignMock).toHaveBeenCalledWith('/login');
  });

  it('does not redirect to /login on 401 for auth or viewer endpoints', async () => {
    const assignMock = vi.fn();
    vi.stubGlobal('location', { ...window.location, assign: assignMock });
    fetchMock.mockResolvedValueOnce(
      new Response('not-json', { status: 401 }),
    );

    await expect(api('/api/v1/auth/me')).rejects.toBeInstanceOf(ApiError);
    expect(assignMock).not.toHaveBeenCalled();
  });

  it('parses violations and fallback error messages', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          code: 'VALIDATION',
          detail: 'Invalid rules',
          violations: [{ field: 'teams', message: 'Need at least 2 teams' }],
        }),
        { status: 422 },
      ),
    );
    await expect(api('/api/v1/tournaments/1/rules')).rejects.toMatchObject({
      status: 422,
      code: 'VALIDATION',
      message: 'Invalid rules',
      violations: [{ field: 'teams', message: 'Need at least 2 teams' }],
    });

    fetchMock.mockResolvedValueOnce(new Response('', { status: 500 }));
    await expect(api('/api/v1/tournaments/1/rules')).rejects.toMatchObject({
      status: 500,
      code: 'ERROR',
      message: 'Something went wrong. Please try again.',
    });
  });

  it('generates UUID keys with newKey()', () => {
    const k = newKey();
    expect(k).toMatch(/^[0-9a-f-]{36}$/i);

    const origCrypto = globalThis.crypto;
    // Insecure HTTP LAN contexts (e.g. phone on same Wi-Fi) lack crypto.randomUUID.
    vi.stubGlobal('crypto', { getRandomValues: origCrypto.getRandomValues.bind(origCrypto) });
    expect(newKey()).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i);

    vi.stubGlobal('crypto', undefined);
    expect(newKey()).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i);
  });

  it('uploads files via PUT multipart with CSRF token and handles 204, 401, and errors', async () => {
    const file = new File(['hello'], 'logo.png', { type: 'image/png' });
    const assignMock = vi.fn();
    vi.stubGlobal('location', { ...window.location, assign: assignMock });

    fetchMock
      .mockImplementationOnce(async () => {
        document.cookie = 'XSRF-TOKEN=up-token; path=/';
        return new Response('{}', { status: 200 });
      })
      .mockResolvedValueOnce(new Response(JSON.stringify({ logoUrl: '/logo.png' }), { status: 200 }));

    const uploaded = await upload<{ logoUrl: string }>('/api/v1/teams/1/logo', file);
    expect(uploaded).toEqual({ logoUrl: '/logo.png' });

    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    expect(await upload('/api/v1/teams/1/logo', file)).toBeUndefined();

    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ detail: 'Denied' }), { status: 401 }));
    await expect(upload('/api/v1/teams/1/logo', file)).rejects.toMatchObject({ status: 401, message: 'Denied' });
    expect(assignMock).toHaveBeenCalledWith('/login');
  });

  it('submits public multipart forms with and without photo', async () => {
    const file = new File(['img'], 'photo.jpg', { type: 'image/jpeg' });
    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ id: 'a1' }), { status: 201 }));
    const ok = await submitMultipart<{ id: string }>('/api/v1/public/register/tok', { name: 'Virat' }, file);
    expect(ok).toEqual({ id: 'a1' });

    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ code: 'DUP', detail: 'Already registered' }), { status: 409 }));
    await expect(submitMultipart('/api/v1/public/register/tok', { name: 'Virat' }, null)).rejects.toMatchObject({
      status: 409,
      code: 'DUP',
      message: 'Already registered',
    });
  });
});
