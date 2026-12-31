import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { ApplicantsPage } from './ApplicantsPage';
import { RegistrationFormPage } from './RegistrationFormPage';
import { eligibleRoles } from './shared';

describe('applicants & registration', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    document.cookie = 'XSRF-TOKEN=t1; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('AC_REG_01 submits an assisted registration with skills and photo and reports partial imports', async () => {
    const root = '/api/v1/tournaments/t1/applicants';
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === root + '/pool') return Response.json({ approvedCount: 0, requiredPool: 48, byRole: {} });
      if (url === root && init?.method === 'POST') return Response.json({ id: 'p1', name: 'Dev' });
      if (url === root + '/import') return Response.json({
        importedCount: 1, skippedCount: 1, errors: [{ row: 3, name: 'Jay', message: 'Missing phone' }],
      });
      return Response.json([]);
    });
    renderWithProviders(
      <Routes><Route path="/t/:tid/applicants" element={<ApplicantsPage />} /></Routes>,
      { route: '/t/t1/applicants' },
    );
    const open = await screen.findByText('+ Register Player');
    fireEvent.click(open);
    fireEvent.click(screen.getByText('Cancel'));
    fireEvent.click(open);
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Dev' } });
    fireEvent.change(screen.getByLabelText('Phone'), { target: { value: '9876500000' } });
    fireEvent.change(screen.getByLabelText('Jersey size'), { target: { value: '40' } });
    fireEvent.click(screen.getByLabelText('Batting'));
    fireEvent.click(screen.getByLabelText('Bowling'));
    fireEvent.change(screen.getByLabelText('Photo (optional)'), {
      target: { files: [new File(['photo'], 'dev.png', { type: 'image/png' })] },
    });
    fireEvent.click(screen.getByText('Register Player'));
    expect(await screen.findByText(/Registered Dev\./)).toBeVisible();
    const call = fetchMock.mock.calls.find(([url, init]) => url === root && init?.method === 'POST');
    expect(JSON.parse(call![1].body)).toMatchObject({ declaredBatting: false, declaredBowling: true, jerseySize: '40' });
    expect(fetchMock).toHaveBeenCalledWith(root + '/p1/photo', expect.objectContaining({ body: expect.any(FormData) }));
    fireEvent.change(screen.getByLabelText('Upload Excel'), { target: { files: [new File(['sheet'], 'team.xlsx')] } });
    expect(await screen.findByText(/Row 3 .*Jay.*Missing phone/)).toBeVisible();
  });

  it('computes eligibleRoles accurately', () => {
    expect(eligibleRoles({ declaredBatting: true, declaredBowling: true })).toEqual(['BATSMAN', 'BOWLER', 'ALL_ROUNDER']);
    expect(eligibleRoles({ declaredBatting: true, declaredBowling: false })).toEqual(['BATSMAN']);
    expect(eligibleRoles({ declaredBatting: false, declaredBowling: true })).toEqual(['BOWLER']);
  });

  it('ApplicantsPage lists applicants, bulk approves, copies jersey CSV, and ApplicantRow handles lifecycle', async () => {
    vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn().mockResolvedValue(undefined) } });
    const applicants = [
      {
        id: 'a1', name: 'Virat', phone: '9999911111', declaredBatting: true, declaredBowling: false,
        status: 'SUBMITTED', approvedRole: null, priceGroupId: null, jerseySize: '40', photoUrl: null, version: 1, closedReason: null,
      },
      {
        id: 'a2', name: 'Bumrah', phone: '9999922222', declaredBatting: false, declaredBowling: true,
        status: 'PAYMENT_VERIFIED', approvedRole: null, priceGroupId: null, jerseySize: '42', photoUrl: '/b.png', version: 1, closedReason: null,
      },
      {
        id: 'a3', name: 'Jadeja', phone: '9999933333', declaredBatting: true, declaredBowling: true,
        status: 'APPROVED', approvedRole: 'ALL_ROUNDER', priceGroupId: 'pg1', jerseySize: '38', photoUrl: null, version: 2, closedReason: null,
      },
    ];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/applicants/pool') {
        return new Response(JSON.stringify({
          approvedCount: 1, requiredPool: 48,
          byRole: { BATSMAN: { approved: 0, min: 12, max: 24 }, BOWLER: { approved: 0, min: 12, max: 24 }, ALL_ROUNDER: { approved: 1, min: 0, max: 24 } },
        }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/price-groups' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify([{ id: 'pg1', name: 'Gold', price: 1000, version: 1 }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/applicants' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(applicants), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/applicants?status=APPROVED') {
        return new Response(JSON.stringify([applicants[2]]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/applicants/replacement-list') {
        return new Response(JSON.stringify([{ id: 'rc1', name: 'Extra Player', eligibleRoles: ['BATSMAN'] }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/applicants/refunds') {
        return new Response(JSON.stringify([{ id: 'rf1', applicantName: 'Old Player', reasonText: 'Withdrew', reasonCode: 'WITHDRAWN', recordedAmount: 100 }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/applicants/bulk-approve') {
        return new Response(JSON.stringify({ verifiedCount: 1, approvedCount: 2, skippedCount: 0 }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/applicants/a1/verify-payment') {
        return new Response(JSON.stringify({ alreadyRecorded: false }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/applicants/a2/approve') {
        return new Response(JSON.stringify({ ...applicants[1], status: 'APPROVED' }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/applicants/a3/price-group') {
        return new Response(JSON.stringify(applicants[2]), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/applicants" element={<ApplicantsPage />} />
      </Routes>,
      { route: '/t/t1/applicants' },
    );

    expect(await screen.findByText('Virat')).toBeInTheDocument();
    expect(await screen.findByText('Extra Player')).toBeInTheDocument();
    expect(await screen.findByText('Old Player')).toBeInTheDocument();

    // Copy Jersey CSV
    await userEvent.click(screen.getByRole('button', { name: 'Copy Jersey CSV' }));
    expect(await screen.findByRole('button', { name: /Copied Jersey CSV/i })).toBeInTheDocument();

    // Bulk approve
    await userEvent.click(screen.getByRole('button', { name: /Verify & Approve All \(2\)/i }));
    expect(await screen.findByText(/Verified 1, approved 2/i)).toBeInTheDocument();

    // Expand a1 (SUBMITTED), verify payment, and test reject on another or photo upload
    const toggles = screen.getAllByRole('button', { name: '+' });
    await userEvent.click(toggles[0]);
    await userEvent.click(screen.getByRole('button', { name: 'Mark payment verified' }));
    expect(await screen.findByText(/✓ Payment verified\./i)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Reject' }));

    // Expand a2 (PAYMENT_VERIFIED), add inline price group, and approve
    await userEvent.click(screen.getAllByRole('button', { name: '+' })[0]);
    await userEvent.click(screen.getByRole('button', { name: '+ New base price' }));
    await userEvent.type(screen.getByLabelText('Group name'), 'Marquee');
    await userEvent.type(screen.getByLabelText('Base price'), '1500');
    await userEvent.click(screen.getByRole('button', { name: 'Add & select' }));
    await userEvent.click(screen.getByRole('button', { name: 'Approve' }));
    expect(await screen.findByText(/✓ Approved\./i)).toBeInTheDocument();

    // Edit name & release
    await userEvent.type(screen.getByLabelText('Name'), ' X');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await userEvent.click(screen.getByRole('button', { name: 'Release (refund)' }));
    await userEvent.click(screen.getByRole('button', { name: 'Remove photo' }));

    // Expand a3 (APPROVED) -> inline price group, save price group & withdraw
    await userEvent.click(screen.getAllByRole('button', { name: '+' })[1]);
    await userEvent.click(screen.getByRole('button', { name: '+ New base price' }));
    await userEvent.type(screen.getByLabelText('Group name'), 'Elite');
    await userEvent.type(screen.getByLabelText('Base price'), '2000');
    await userEvent.click(screen.getByRole('button', { name: 'Add & select' }));
    await userEvent.click(screen.getByRole('button', { name: 'Save price group' }));
    await userEvent.click(screen.getByRole('button', { name: 'Withdraw (refund)' }));

    // Filter by Approved
    await userEvent.click(screen.getByRole('button', { name: 'Approved' }));
    await waitFor(() => expect(screen.queryByText('Virat')).not.toBeInTheDocument());
  });

  it('allows removing all players before auction starts via confirmation modal', async () => {
    const root = '/api/v1/tournaments/t1/applicants';
    let rows = [
      { id: 'a1', name: 'Virat', phone: '9000000001', declaredBatting: true, declaredBowling: false, submittedBy: 'SELF', status: 'APPROVED', approvedRole: 'BATSMAN', priceGroupId: null, jerseySize: '40', photoUrl: null, version: 1, closedReason: null, isCaptain: false },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1') {
        return new Response(JSON.stringify({ id: 't1', name: 'Cup', status: 'ACTIVE', stage: 'SETUP', milestones: { auctionStartedAt: null } }), { status: 200 });
      }
      if (url === `${root}/pool`) {
        return new Response(JSON.stringify({ approvedCount: rows.length, requiredPool: 8, byRole: {} }), { status: 200 });
      }
      if (url === `${root}/replacement-list` || url === `${root}/refunds`) {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/price-groups') {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      if (url === root && init?.method === 'DELETE') {
        rows = [];
        return new Response(JSON.stringify({ removedCount: 1 }), { status: 200 });
      }
      if (url.startsWith(root)) {
        return new Response(JSON.stringify(rows), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/applicants" element={<ApplicantsPage />} />
      </Routes>,
      { route: '/t/t1/applicants' },
    );

    expect(await screen.findByText('Virat')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Remove all players' }));
    const dialog = await screen.findByRole('dialog', { name: 'Remove all players?' });
    const confirmBtn = Array.from(dialog.querySelectorAll('button')).find((b) => b.textContent === 'Remove all players')!;
    await userEvent.click(confirmBtn);
    expect(await screen.findByText(/Removed 1 player\./i)).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledWith(root, expect.objectContaining({ method: 'DELETE' }));
  });

  it('RegistrationFormPage handles 404, validation, photo preview, and submission', async () => {
    vi.stubGlobal('URL', { createObjectURL: vi.fn(() => 'blob:preview') });

    // 404 link
    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ detail: 'Not found' }), { status: 404 }));
    renderWithProviders(
      <Routes>
        <Route path="/r/:token" element={<RegistrationFormPage />} />
      </Routes>,
      { route: '/r/bad' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent("isn't active");
    cleanup();

    // Valid link
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/register/good' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify({ tournamentName: 'Diwali Cup', registrationFeeInr: 200, photoRequired: true }), { status: 200 });
      }
      if (url === '/api/v1/register/good' && init?.method === 'POST') {
        return new Response(JSON.stringify({ message: 'Application received!' }), { status: 201 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/r/:token" element={<RegistrationFormPage />} />
      </Routes>,
      { route: '/r/good' },
    );

    expect(await screen.findByText('Diwali Cup')).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText("Player's name"), 'Rohit Sharma');
    await userEvent.type(screen.getByLabelText('Phone number'), '9876543210');

    // Missing skills validation
    const fileInput = screen.getByLabelText(/Photo/i);
    const photoFile = new File(['img'], 'rohit.png', { type: 'image/png' });

    // Photo required validation before upload
    await userEvent.click(screen.getByLabelText('Batting'));
    await userEvent.selectOptions(screen.getByLabelText('Who is filling this in?'), 'HELPER');
    await userEvent.selectOptions(screen.getByLabelText('Kit / Jersey size'), '40');
    fireEvent.submit(document.querySelector('form')!);
    expect(await screen.findByRole('alert')).toHaveTextContent('Add a photo to submit');

    await userEvent.upload(fileInput, photoFile);
    expect(screen.getByAltText('Player preview')).toBeInTheDocument();

    // Unchecking both Batting and Bowling previews and submits as Fielder (C-77)
    await userEvent.click(screen.getByLabelText('Batting'));
    expect(screen.getByText('Fielder')).toBeInTheDocument();
    fireEvent.submit(document.querySelector('form')!);
    expect(await screen.findByText(/Application received!/i)).toBeInTheDocument();
  });

  it('ApplicantRow creates inline price group, saves price group, and withdraws approved applicant', async () => {
    const applicants = [
      {
        id: 'a1', name: 'Virat', phone: '9999999999', status: 'PAYMENT_VERIFIED',
        declaredBatting: true, declaredBowling: false, approvedRole: null, jerseySize: 'L', priceGroupId: null, version: 1, closedReason: null, photoUrl: null,
      },
      {
        id: 'a2', name: 'Rohit', phone: '8888888888', status: 'APPROVED', approvedRole: 'BATSMAN',
        declaredBatting: true, declaredBowling: false, jerseySize: 'L', priceGroupId: null, version: 1, closedReason: null, photoUrl: null,
      },
    ];
    const groups = [{ id: 'pg1', name: 'Icon', price: 2000, version: 1 }];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/applicants') return new Response(JSON.stringify(applicants), { status: 200 });
      if (url === '/api/v1/tournaments/t1/applicants/pool') {
        return new Response(JSON.stringify({
          approvedCount: 1, requiredPool: 48,
          byRole: { BATSMAN: { approved: 1, min: 12, max: 24 } },
        }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/ledgers') return new Response(JSON.stringify({ fees: [], refunds: [], totalFeesInr: 0, totalRefundsInr: 0, netInr: 0 }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/price-groups' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(groups), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/price-groups' && init?.method === 'POST') {
        return new Response(JSON.stringify({ id: 'pg2', name: 'Marquee', price: 3000 }), { status: 201 });
      }
      if (url.endsWith('/price-group') && init?.method === 'POST') return new Response(JSON.stringify({}), { status: 200 });
      if (url.endsWith('/withdraw') && init?.method === 'POST') return new Response(JSON.stringify({}), { status: 200 });
      return new Response('[]', { status: 200 });
    });

    const { ApplicantsPage } = await import('./ApplicantsPage');
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/applicants" element={<ApplicantsPage />} />
      </Routes>,
      { route: '/t/t1/applicants' },
    );

    // Expand a1 (PAYMENT_VERIFIED) and create inline price group
    await screen.findByText('Virat');
    const toggles = screen.getAllByRole('button', { name: '+' });
    await userEvent.click(toggles[0]);
    await userEvent.click(screen.getAllByRole('button', { name: '+ New base price' })[0]);
    await userEvent.type(screen.getByLabelText('Group name'), 'Marquee');
    await userEvent.type(screen.getByLabelText('Base price'), '3000');
    await userEvent.click(screen.getByRole('button', { name: 'Add & select' }));

    // Expand a2 (APPROVED), save price group, then withdraw
    await userEvent.click(screen.getAllByRole('button', { name: '+' })[0]);
    await userEvent.click(screen.getByRole('button', { name: 'Save price group' }));
    await userEvent.type(screen.getByLabelText('Reason'), 'Injured');
    await userEvent.type(screen.getByLabelText(/Refund override/i), '150');
    await userEvent.click(screen.getByRole('button', { name: 'Withdraw (refund)' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/applicants/a2/withdraw', expect.anything()));
    cleanup();

    // RegistrationFormPage: photoRequired: false, registrationFeeInr: 0, bowling-only
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/register/free' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify({ tournamentName: 'Free Cup', registrationFeeInr: 0, photoRequired: false }), { status: 200 });
      }
      if (url === '/api/v1/register/free' && init?.method === 'POST') {
        return new Response(JSON.stringify({ detail: 'Registration closed' }), { status: 409 });
      }
      return new Response('{}', { status: 200 });
    });
    const { RegistrationFormPage } = await import('./RegistrationFormPage');
    renderWithProviders(
      <Routes>
        <Route path="/r/:token" element={<RegistrationFormPage />} />
      </Routes>,
      { route: '/r/free' },
    );
    expect(await screen.findByText('Free Cup')).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText("Player's name"), 'Bumrah');
    await userEvent.type(screen.getByLabelText('Phone number'), '9876543211');
    await userEvent.click(screen.getByLabelText('Bowling'));
    fireEvent.submit(document.querySelector('form')!);
    expect(await screen.findByRole('alert')).toHaveTextContent('Registration closed');
  });

  it('ApplicantsPage filters by role and status, shows empty view, and handles CSV copy failure', async () => {
    const applicants = [
      {
        id: 'a1', name: 'Virat', phone: '9999999999', status: 'SUBMITTED',
        declaredBatting: true, declaredBowling: true, approvedRole: null, jerseySize: 'XXL', priceGroupId: null, version: 1, closedReason: null, photoUrl: null,
      },
      {
        id: 'a2', name: 'Bumrah', phone: '8888888888', status: 'APPROVED', approvedRole: null,
        declaredBatting: false, declaredBowling: true, jerseySize: null, priceGroupId: null, version: 1, closedReason: null, photoUrl: null,
      },
    ];
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText: vi.fn().mockRejectedValue(new Error('denied')) },
    });
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/tournaments/t1/applicants') return new Response(JSON.stringify(applicants), { status: 200 });
      if (url === '/api/v1/tournaments/t1/applicants/pool') {
        return new Response(JSON.stringify({
          approvedCount: 1, requiredPool: 0,
          byRole: { CUSTOM: { approved: 1, min: 0, max: 5 } },
        }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/ledgers') return new Response(JSON.stringify({ fees: [], refunds: [], totalFeesInr: 0, totalRefundsInr: 0, netInr: 0 }), { status: 200 });
      return new Response('[]', { status: 200 });
    });

    const { ApplicantsPage } = await import('./ApplicantsPage');
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/applicants" element={<ApplicantsPage />} />
      </Routes>,
      { route: '/t/t1/applicants' },
    );

    expect(await screen.findByText('XXL: 1')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Batsman' }));
    expect(screen.getByText('No applicants in this view yet.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'All roles' }));
    expect(screen.getByText('Virat')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'All' }));
    await userEvent.click(screen.getByRole('button', { name: 'Copy Jersey CSV' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not copy jersey sizes to clipboard.');
  });

  it('ApplicantsPage searches players by name, phone, role, or jersey size and clears search', async () => {
    const applicants = [
      {
        id: 'a1', name: 'Virat Kohli', phone: '9999911111', status: 'SUBMITTED',
        declaredBatting: true, declaredBowling: false, approvedRole: null, jerseySize: '40', priceGroupId: null, version: 1, closedReason: null, photoUrl: null,
      },
      {
        id: 'a2', name: 'Jasprit Bumrah', phone: '8888822222', status: 'PAYMENT_VERIFIED', approvedRole: null,
        declaredBatting: false, declaredBowling: true, jerseySize: '42', priceGroupId: null, version: 1, closedReason: null, photoUrl: null,
      },
    ];
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/tournaments/t1/applicants') return new Response(JSON.stringify(applicants), { status: 200 });
      if (url === '/api/v1/tournaments/t1/applicants/pool') {
        return new Response(JSON.stringify({ approvedCount: 0, requiredPool: 16, byRole: {} }), { status: 200 });
      }
      return new Response('[]', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/applicants" element={<ApplicantsPage />} />
      </Routes>,
      { route: '/t/t1/applicants' },
    );

    expect(await screen.findByText('Virat Kohli')).toBeInTheDocument();
    expect(screen.getByText('Jasprit Bumrah')).toBeInTheDocument();

    const searchInput = screen.getByLabelText('Search players');
    await userEvent.type(searchInput, 'virat');
    expect(screen.getByText('Virat Kohli')).toBeInTheDocument();
    expect(screen.queryByText('Jasprit Bumrah')).not.toBeInTheDocument();
    expect(screen.getByText('Showing 1 of 2 players')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Clear' }));
    expect(screen.getByText('Jasprit Bumrah')).toBeInTheDocument();

    await userEvent.type(searchInput, '88888');
    expect(screen.queryByText('Virat Kohli')).not.toBeInTheDocument();
    expect(screen.getByText('Jasprit Bumrah')).toBeInTheDocument();

    await userEvent.clear(searchInput);
    await userEvent.type(searchInput, 'bowler');
    expect(screen.queryByText('Virat Kohli')).not.toBeInTheDocument();
    expect(screen.getByText('Jasprit Bumrah')).toBeInTheDocument();

    await userEvent.clear(searchInput);
    await userEvent.type(searchInput, '40');
    expect(screen.getByText('Virat Kohli')).toBeInTheDocument();
    expect(screen.queryByText('Jasprit Bumrah')).not.toBeInTheDocument();

    await userEvent.clear(searchInput);
    await userEvent.type(searchInput, 'nobody');
    expect(screen.getByText('No applicants match "nobody".')).toBeInTheDocument();
  });
});
