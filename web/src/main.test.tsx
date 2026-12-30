import { act, screen } from '@testing-library/react';
import type { Root } from 'react-dom/client';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';

let root: Root | undefined;
vi.mock('react-dom/client', async (importOriginal) => {
  const client = await importOriginal<typeof import('react-dom/client')>();
  return {
    ...client,
    createRoot(...args: Parameters<typeof client.createRoot>) {
      root = client.createRoot(...args);
      return root;
    },
  };
});

const originalPath = window.location.pathname;
const workerDescriptor = Object.getOwnPropertyDescriptor(navigator, 'serviceWorker');

beforeEach(() => {
  vi.resetModules();
  window.history.replaceState(null, '', '/v');
  const container = document.createElement('div');
  container.id = 'root';
  document.body.append(container);
});

afterEach(async () => {
  await act(async () => root?.unmount());
  document.getElementById('root')?.remove();
  window.history.replaceState(null, '', originalPath);
  if (workerDescriptor) Object.defineProperty(navigator, 'serviceWorker', workerDescriptor);
  else Reflect.deleteProperty(navigator, 'serviceWorker');
  vi.unstubAllEnvs();
  vi.restoreAllMocks();
});

it.each([
  { production: true, supportsWorker: true, expectedRegistrations: 1 },
  { production: false, supportsWorker: true, expectedRegistrations: 0 },
  { production: true, supportsWorker: false, expectedRegistrations: 0 },
])('loads the viewer app in production=$production with service worker support=$supportsWorker', async ({ production, supportsWorker, expectedRegistrations }) => {
  vi.stubEnv('PROD', production);
  const register = vi.fn().mockResolvedValue({});
  if (supportsWorker) Object.defineProperty(navigator, 'serviceWorker', { configurable: true, value: { register } });

  await act(async () => { await import('./main'); });
  expect(await screen.findByRole('heading', { name: 'Watch a tournament' })).toBeVisible();
  expect(register).not.toHaveBeenCalled();

  window.dispatchEvent(new Event('load'));
  window.dispatchEvent(new Event('load'));
  expect(register).toHaveBeenCalledTimes(expectedRegistrations);
  if (expectedRegistrations) expect(register).toHaveBeenCalledWith('/sw.js');
});

it('keeps the viewer usable when browser policy rejects service worker registration', async () => {
  vi.stubEnv('PROD', true);
  const error = new Error('Service worker registration denied');
  const register = vi.fn().mockRejectedValue(error);
  Object.defineProperty(navigator, 'serviceWorker', { configurable: true, value: { register } });
  const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});

  await act(async () => { await import('./main'); });
  expect(await screen.findByRole('heading', { name: 'Watch a tournament' })).toBeVisible();
  await act(async () => { window.dispatchEvent(new Event('load')); });
  expect(warn).toHaveBeenCalledWith('Could not register the BoliBazz service worker.', error);
  expect(screen.getByRole('textbox', { name: 'Viewer code' })).toBeEnabled();
});
