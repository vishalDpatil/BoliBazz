// @vitest-environment node
import { afterEach, beforeEach, expect, it, vi } from 'vitest';

type WorkerRequest = Pick<Request, 'url' | 'method' | 'mode'>;
type WorkerEvent = {
  request: WorkerRequest;
  respondWith(response: Promise<Response>): void;
  waitUntil(work: Promise<unknown>): void;
};

const origin = 'https://bolibazz.test';
const cacheName = 'bolibazz-v1';
const handle = new Map<string, (event: WorkerEvent) => void>();
const cache = { addAll: vi.fn(), match: vi.fn(), put: vi.fn() };
const cacheStorage = { open: vi.fn(), keys: vi.fn(), delete: vi.fn() };
const fetchResource = vi.fn();
const skipWaiting = vi.fn();
const claim = vi.fn();

beforeEach(async () => {
  vi.resetModules();
  vi.resetAllMocks();
  handle.clear();
  cacheStorage.open.mockResolvedValue(cache);
  vi.stubGlobal('caches', cacheStorage);
  vi.stubGlobal('fetch', fetchResource);
  vi.stubGlobal('self', {
    location: { origin },
    skipWaiting,
    clients: { claim },
    addEventListener: (name: string, listener: (event: WorkerEvent) => void) => { handle.set(name, listener); },
  });
  await import('../../public/sw.js');
});

afterEach(() => vi.unstubAllGlobals());

function eventFor(path: string, request: Partial<WorkerRequest> = {}) {
  const work: Promise<unknown>[] = [];
  return {
    work,
    request: { url: new URL(path, origin).href, method: 'GET', mode: 'same-origin', ...request } as WorkerRequest,
    respondWith: vi.fn<(response: Promise<Response>) => void>(),
    waitUntil(result: Promise<unknown>) { work.push(result); },
  };
}

it('installs the shell and activates by clearing only old BoliBazz caches', async () => {
  const install = eventFor('/');
  handle.get('install')!(install);
  await Promise.all(install.work);
  expect(cacheStorage.open).toHaveBeenCalledWith(cacheName);
  expect(cache.addAll).toHaveBeenCalledWith(['/', '/manifest.json', '/icons/icon-192.png']);
  expect(skipWaiting).toHaveBeenCalledOnce();

  cacheStorage.keys.mockResolvedValue(['bolibazz-v0', cacheName, 'another-application']);
  const activate = eventFor('/');
  handle.get('activate')!(activate);
  await Promise.all(activate.work);
  expect(cacheStorage.delete.mock.calls).toEqual([['bolibazz-v0']]);
  expect(claim).toHaveBeenCalledOnce();
});

it.each([
  { url: '/api', method: 'GET' },
  { url: '/api/v1/tournaments', method: 'GET' },
  { url: '/api/v1/viewer/PUBLIC/stream', method: 'GET' },
  { url: '/v3/api-docs', method: 'GET' },
  { url: '/swagger-ui/index.html', method: 'GET' },
  { url: '/r/token', method: 'POST' },
  { url: 'https://other.test/assets/logo.png', method: 'GET' },
  { url: '/manifest.json', method: 'GET' },
])('leaves $method $url to the browser without caching', ({ url, method }) => {
  const event = eventFor(url, { method });
  handle.get('fetch')!(event);
  expect(event.respondWith).not.toHaveBeenCalled();
  expect(cacheStorage.open).not.toHaveBeenCalled();
});

it('uses the network for navigation and records only a successful shell for offline access', async () => {
  const fresh = new Response('fresh shell', { headers: { 'Content-Type': 'text/html; charset=utf-8' } });
  const outage = new Response('bad gateway', { status: 502 });
  const manifest = Response.json({ name: 'BoliBazz' });
  fetchResource.mockResolvedValueOnce(fresh).mockResolvedValueOnce(outage).mockResolvedValueOnce(manifest).mockRejectedValue(new TypeError('offline'));

  const requestPage = (path = '/v/PUBLIC') => {
    const event = eventFor(path, { mode: 'navigate' });
    handle.get('fetch')!(event);
    return { event, response: event.respondWith.mock.calls[0][0] };
  };

  const online = requestPage();
  expect(await online.response).toBe(fresh);
  await Promise.all(online.event.work);
  expect(cache.put).toHaveBeenCalledOnce();
  const [key, cached] = cache.put.mock.calls[0] as [string, Response];
  expect(key).toBe('/');
  expect(await cached.text()).toBe('fresh shell');

  expect(await requestPage().response).toBe(outage);
  expect(await requestPage('/manifest.json').response).toBe(manifest);
  expect(cache.put).toHaveBeenCalledOnce();
  cache.match.mockResolvedValueOnce(new Response('cached shell')).mockResolvedValueOnce(undefined);
  expect(await (await requestPage().response).text()).toBe('cached shell');
  expect((await requestPage().response).type).toBe('error');
});

it('serves a cached asset and stores only successful downloads from the same origin', async () => {
  cache.match.mockResolvedValueOnce(new Response('cached JS')).mockResolvedValue(undefined);
  fetchResource.mockResolvedValueOnce(new Response('new icon')).mockResolvedValueOnce(new Response('not found', { status: 404 }));
  const requestAsset = (path: string) => {
    const event = eventFor(path);
    handle.get('fetch')!(event);
    return event.respondWith.mock.calls[0][0];
  };

  expect(await (await requestAsset('/assets/main.sha.js')).text()).toBe('cached JS');
  expect(fetchResource).not.toHaveBeenCalled();
  expect(await (await requestAsset('/icons/icon-192.png')).text()).toBe('new icon');
  expect((await requestAsset('/assets/missing.js')).status).toBe(404);
  expect(cache.put).toHaveBeenCalledOnce();
});
