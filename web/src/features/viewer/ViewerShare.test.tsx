import { cleanup, fireEvent, screen, within } from '@testing-library/react';
import { Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { ViewerLayout } from './ViewerLayout';
import { ViewerEntryPage } from './ViewerEntryPage';
import { ViewerShare } from './ViewerShare';

afterEach(() => {
  sessionStorage.clear();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

it('AC_VIEW_01 viewer dock links and recent tournament are scoped to the resolved code', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json({ tournamentName: 'Village Cup', format: 'LEAGUE' })));
  renderWithProviders(<Routes><Route path="/v/:code" element={<ViewerLayout />} /></Routes>, { route: '/v/CUP23456' });
  const nav = await screen.findByRole('navigation', { name: 'Quick viewer navigation' });
  expect(within(nav).getAllByRole('link').map(a => a.textContent)).toEqual(['Home', 'Matches', 'Teams', 'Points', 'Stats']);
  expect(within(nav).getByText('Stats').closest('a')).toHaveAttribute('href', '/v/CUP23456/leaderboards');
  cleanup();
  renderWithProviders(<ViewerEntryPage />);
  expect(screen.getByText(/Return to Village Cup/)).toHaveAttribute('href', '/v/CUP23456');
  cleanup();
  sessionStorage.setItem('recentViewer', '{');
  renderWithProviders(<ViewerEntryPage />);
  expect(screen.queryByText(/Return to/)).toBeNull();
});

it('AC_VIEW_02 QR, copy and native share use only the public tournament URL', async () => {
  const share = vi.fn().mockRejectedValueOnce(new Error()).mockRejectedValueOnce(new DOMException('Cancel', 'AbortError')).mockResolvedValueOnce(undefined);
  const writeText = vi.fn().mockResolvedValueOnce(undefined).mockRejectedValueOnce(new Error());
  vi.stubGlobal('navigator', { share, clipboard: { writeText } });
  renderWithProviders(<ViewerShare code="CUP23456" name="Village Cup" />);
  const dialog = document.querySelector('dialog')!;
  dialog.showModal = () => dialog.setAttribute('open', '');
  fireEvent.click(screen.getByText('Share'));
  expect(screen.getByRole('dialog')).toBeVisible();
  expect(screen.getByTitle('Scan to watch').closest('svg')).toBeTruthy();
  const url = location.origin + '/v/CUP23456';
  const link = screen.getByLabelText('Viewer link');
  fireEvent.focus(link);
  expect(link).toHaveValue(url);
  fireEvent.click(screen.getByText('Copy link'));
  expect(await screen.findByText('Link copied.')).toBeVisible();
  expect(writeText).toHaveBeenCalledWith(url);
  fireEvent.click(screen.getByText('Copy link'));
  expect(await screen.findByText(/Select and copy/)).toBeVisible();
  fireEvent.click(screen.getByText('Share link'));
  expect(await screen.findByText(/Could not share/)).toBeVisible();
  expect(share).toHaveBeenCalledWith(expect.objectContaining({ url }));
  fireEvent.click(screen.getByText('Share link'));
  fireEvent.click(screen.getByText('Share link'));
  expect(share).toHaveBeenCalledTimes(3);
});
