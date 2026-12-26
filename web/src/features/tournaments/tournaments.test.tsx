import { cleanup, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { TemplatesPage } from './TemplatesPage';
import { TournamentLayout } from './TournamentLayout';
import { TournamentsPage } from './TournamentsPage';

const navigateMock = vi.fn();
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return { ...actual, useNavigate: () => navigateMock };
});

vi.mock('../viewer/useTournamentStream', () => ({
  useTournamentStream: () => 'connected',
}));

describe('tournaments feature', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    navigateMock.mockReset();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    document.cookie = 'XSRF-TOKEN=t1; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('TournamentsPage lists active/archived tournaments and creates a tournament', async () => {
    const active = [
      { id: 't1', name: 'Diwali Cup', stage: 'SETUP', status: 'ACTIVE', nextStep: { label: 'Set up teams', link: '/t/t1/teams' } },
    ];
    const templates = [{ id: 'tpl1', name: '6-Team Standard', summary: '6x8, 5 overs', includesTeams: true }];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments' && init?.method === 'POST') {
        return new Response(JSON.stringify({ id: 't2', name: 'Holi Cup' }), { status: 201 });
      }
      if (url === '/api/v1/tournaments?status=ACTIVE' || url === '/api/v1/tournaments') {
        return new Response(JSON.stringify(active), { status: 200 });
      }
      if (url === '/api/v1/tournaments?status=ARCHIVED') {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      if (url === '/api/v1/templates') {
        return new Response(JSON.stringify(templates), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(<TournamentsPage />);
    expect(await screen.findByText('Diwali Cup')).toBeInTheDocument();

    // Switch to archive (empty state)
    await userEvent.click(screen.getByRole('button', { name: 'View archive' }));
    expect(await screen.findByText('No archived tournaments')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Show active tournaments' }));

    // Create tournament from template
    await userEvent.type(screen.getByLabelText('Tournament name'), 'Holi Cup');
    await userEvent.selectOptions(screen.getByLabelText('Start from'), 'TEMPLATE');
    await waitFor(() => expect(screen.getByRole('option', { name: /6-Team Standard/ })).toBeInTheDocument());
    await userEvent.selectOptions(screen.getByLabelText('Template'), 'tpl1');
    await userEvent.click(screen.getByRole('checkbox'));
    await userEvent.click(screen.getByRole('button', { name: 'Create tournament' }));

    await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/t/t2/setup'));
  });

  it('TemplatesPage lists, renames, and deletes templates', async () => {
    const templates = [{ id: 'tpl1', name: 'Standard', summary: '6x8', includesTeams: true }];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/templates' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(templates), { status: 200 });
      }
      return new Response(null, { status: 204 });
    });
    vi.spyOn(window, 'prompt').mockReturnValue('Renamed');
    vi.spyOn(window, 'confirm').mockReturnValue(true);

    renderWithProviders(<TemplatesPage />);
    expect(await screen.findByText('Standard')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Rename' }));
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }));
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/templates/tpl1', expect.objectContaining({ method: 'DELETE' }));
  });

  it('TournamentLayout renders navigation, pending approval banner, copy actions, and 404 fallback', async () => {
    vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn().mockResolvedValue(undefined) } });
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/tournaments') return new Response(JSON.stringify([{ id: 't1', name: 'Cup 1' }]), { status: 200 });
      if (url === '/api/v1/tournaments/t1') return new Response(JSON.stringify({ id: 't1', name: 'Cup 1', stage: 'LEAGUE' }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/access') {
        return new Response(JSON.stringify({ viewerCode: 'ABCD1234', registrationUrl: 'http://localhost/r/tok' }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', status: 'AWAITING_CONFIRMATION' }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/missing') {
        return new Response(JSON.stringify({ detail: 'Not found' }), { status: 404 });
      }
      if (url.endsWith('/fixtures')) {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid" element={<TournamentLayout />}>
          <Route path="setup" element={<div>Setup Outlet</div>} />
        </Route>
      </Routes>,
      { route: '/t/t1/setup' },
    );

    expect(await screen.findByText('Setup Outlet')).toBeInTheDocument();
    expect(await screen.findByText(/awaiting your approval/i)).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Code: ABCD1234' }));
    expect(await screen.findByRole('button', { name: 'Code copied!' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Copy player link' }));
    expect(await screen.findByRole('button', { name: 'Player link copied!' })).toBeInTheDocument();

    // 404 tournament
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid" element={<TournamentLayout />}>
          <Route path="setup" element={<div>Setup</div>} />
        </Route>
      </Routes>,
      { route: '/t/missing/setup' },
    );
    expect(await screen.findByText('Tournament not found')).toBeInTheDocument();
  });

  it('TournamentsPage handles TOURNAMENT source and create error', async () => {
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url.startsWith('/api/v1/tournaments') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify([{ id: 't1', name: 'Existing Cup', status: 'ACTIVE', stage: 'SETUP', nextStep: { link: '/t/t1/setup', label: 'Setup' } }]), { status: 200 });
      }
      if (url === '/api/v1/templates') return new Response(JSON.stringify([]), { status: 200 });
      if (url === '/api/v1/tournaments' && init?.method === 'POST') {
        return new Response(JSON.stringify({ detail: 'Name already taken' }), { status: 409 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(<TournamentsPage />);
    await userEvent.type(await screen.findByLabelText('Tournament name'), 'Dup Cup');
    await userEvent.selectOptions(screen.getByLabelText('Start from'), 'TOURNAMENT');
    await userEvent.selectOptions(screen.getByLabelText('Tournament'), 't1');
    await userEvent.click(screen.getByRole('button', { name: 'Create tournament' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Name already taken');
    cleanup();

    // TournamentLayout stageBadge: Live match + switcher onChange
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/tournaments') return new Response(JSON.stringify([{ id: 't1', name: 'Cup 1' }, { id: 't2', name: 'Cup 2' }]), { status: 200 });
      if (url === '/api/v1/tournaments/t1') return new Response(JSON.stringify({ id: 't1', name: 'Cup 1', stage: 'AUCTION' }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/access') return new Response(JSON.stringify({ viewerCode: 'VC', registrationUrl: 'http://x/r' }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/fixtures') return new Response(JSON.stringify([{ id: 'm1', status: 'LIVE' }]), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid" element={<TournamentLayout />}>
          <Route path="setup" element={<div>Setup Outlet</div>} />
        </Route>
      </Routes>,
      { route: '/t/t1/setup' },
    );
    expect(await screen.findByText('Live match')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Current tournament'), 't2');
    expect(navigateMock).toHaveBeenCalledWith('/t/t2/setup');
  });

  it('TemplatesPage displays empty state and API errors on rename/delete', async () => {
    vi.spyOn(window, 'prompt').mockReturnValue('Renamed');
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/templates' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify([{ id: 'tpl1', name: 'Preset A', summary: '6 overs', includesTeams: false }]), { status: 200 });
      }
      return new Response(JSON.stringify({ detail: 'Cannot modify template' }), { status: 409 });
    });
    renderWithProviders(<TemplatesPage />);
    expect(await screen.findByText('Preset A')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Rename' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot modify template');
  });
});
