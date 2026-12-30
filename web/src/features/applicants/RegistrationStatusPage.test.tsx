import { cleanup, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { RegistrationStatusPage } from './RegistrationStatusPage';

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  window.location.hash = '';
});

it('shows payment status from the private hash receipt token', async () => {
  window.location.hash = '#11111111-1111-1111-1111-111111111111';
  const fetchMock = vi.fn().mockResolvedValue(Response.json({
    playerName: 'Meera Patil',
    status: 'SUBMITTED',
    statusLabel: 'Payment verification pending',
    message: 'Pay the organizer ₹100 in cash.',
    registrationFeeInr: 100,
    declaredBatting: true,
    declaredBowling: true,
    jerseySize: '40',
    submittedAt: '2026-01-01T10:00:00Z',
    paymentVerifiedAt: '2026-01-02T10:00:00Z',
    approvedAt: '2026-01-03T10:00:00Z',
  }));
  vi.stubGlobal('fetch', fetchMock);

  renderWithProviders(
    <Routes>
      <Route path="/r/:token/status" element={<RegistrationStatusPage />} />
    </Routes>,
    { route: '/r/tok123/status' },
  );

  expect(await screen.findByRole('heading', { name: 'Meera Patil' })).toBeVisible();
  expect(screen.getByText('Payment verification pending')).toBeVisible();
  expect(screen.getByText('All-Rounder')).toBeVisible();
  expect(screen.getByText('Payment confirmed')).toBeVisible();
  expect(screen.getByText('Approved')).toBeVisible();
  expect(fetchMock).toHaveBeenCalledWith(
    '/api/v1/register/tok123/status',
    expect.objectContaining({ headers: expect.objectContaining({ 'X-Status-Token': '11111111-1111-1111-1111-111111111111' }) }),
  );
  await userEvent.click(screen.getByRole('button', { name: 'Refresh status' }));
  expect(fetchMock).toHaveBeenCalledTimes(2);
});

it('lets a returning player paste a receipt code and handles missing/invalid status', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(
    JSON.stringify({ code: 'STATUS_TOKEN_INVALID', detail: "This payment status link isn't active." }),
    { status: 404, headers: { 'Content-Type': 'application/json' } },
  )));

  renderWithProviders(
    <Routes>
      <Route path="/r/:token/status" element={<RegistrationStatusPage />} />
    </Routes>,
    { route: '/r/tok123/status' },
  );

  await userEvent.type(screen.getByLabelText('Receipt code'), 'bad-token');
  await userEvent.click(screen.getByRole('button', { name: 'Check status' }));
  expect(await screen.findByRole('alert')).toHaveTextContent("This payment status link isn't active.");
  await userEvent.click(screen.getByRole('button', { name: 'Try another code' }));
  expect(screen.getByLabelText('Receipt code')).toBeVisible();
});
