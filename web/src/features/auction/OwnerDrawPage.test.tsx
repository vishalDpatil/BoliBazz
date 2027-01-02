import { fireEvent, screen } from '@testing-library/react';
import { Route, Routes } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
import { api } from '../../api';
import { renderWithProviders } from '../../test/testUtils';
import { OwnerDrawPage } from './OwnerDrawPage';

vi.mock('../../api', () => ({ api: vi.fn(), newKey: () => 'request-key' }));

it('AC_DRAW_03 confirms one owner selection and removes the invitation from the address', async () => {
  vi.mocked(api).mockResolvedValueOnce({ version: 2, owner: 'Arjun', stage: 'TEAM' })
    .mockResolvedValueOnce(undefined);
  window.history.replaceState(null, '', '/owner-draw/t#invite');
  try {
    renderWithProviders(<Routes><Route path="/owner-draw/:tid" element={<OwnerDrawPage />} /></Routes>,
      { route: '/owner-draw/t' });
    fireEvent.click(await screen.findByRole('button', { name: 'Draw team slip' }));
    expect(await screen.findByRole('status')).toHaveTextContent('Slip drawn');
    expect(api).toHaveBeenLastCalledWith('/api/v1/owner-draw/t', {
      method: 'POST', headers: { 'X-Draw-Invitation': 'invite', 'If-Match': '2', 'Idempotency-Key': 'request-key' },
    });
    expect(window.location.hash).toBe('');
  } finally {
    window.history.replaceState(null, '', '/');
  }
});

it('AC_DRAW_03 explains expired links and disables access to the draw', async () => {
  vi.mocked(api).mockReset().mockRejectedValueOnce(new Error('Expired'));
  window.history.replaceState(null, '', '/owner-draw/t#expired');
  try {
    renderWithProviders(<Routes><Route path="/owner-draw/:tid" element={<OwnerDrawPage />} /></Routes>,
      { route: '/owner-draw/t' });
    expect(await screen.findByRole('alert')).toHaveTextContent('Ask the organizer for a new link');
    expect(screen.queryByRole('button')).toBeNull();
  } finally {
    window.history.replaceState(null, '', '/');
  }
});

it('AC_DRAW_03 shows an error and allows a retry when saving the slip fails', async () => {
  vi.mocked(api).mockReset().mockResolvedValueOnce({ version: 3, owner: 'Arjun', stage: 'CAPTAIN' })
    .mockRejectedValueOnce(new Error('Connection interrupted'));
  window.history.replaceState(null, '', '/owner-draw/t#invite');
  try {
    renderWithProviders(<Routes><Route path="/owner-draw/:tid" element={<OwnerDrawPage />} /></Routes>,
      { route: '/owner-draw/t' });
    const button = await screen.findByRole('button', { name: 'Draw captain slip' });
    fireEvent.click(button);
    expect(await screen.findByRole('alert')).toHaveTextContent('Connection interrupted');
    expect(button).toBeEnabled();
  } finally {
    window.history.replaceState(null, '', '/');
  }
});
