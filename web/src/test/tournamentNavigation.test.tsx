import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Link, Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { SquadsPage } from '../features/auction/SquadsPage';
import { TournamentLayout } from '../features/tournaments/TournamentLayout';
import { PublicSquadsPage } from '../features/viewer/PublicSquadsPage';
import { ViewerLayout } from '../features/viewer/ViewerLayout';
import { createTestQueryClient, renderWithProviders } from './testUtils';

afterEach(() => vi.unstubAllGlobals());

function squad(teamId: string, teamName: string) {
  return { teamId, teamName, pointsStart: 1000, pointsLeft: 1000, spent: 0, refunded: 0, topups: 0, members: [] };
}

function deferredResponse() {
  let resolve!: (response: Response) => void;
  const promise = new Promise<Response>((complete) => { resolve = complete; });
  return { promise, resolve };
}

it('AC_ACC_01 clears the previous squad and its actions when the organizer switches tournaments', async () => {
  const secondSquad = deferredResponse();
  const tournaments = [{ id: 't1', name: 'First Cup' }, { id: 't2', name: 'Second Cup' }];
  vi.stubGlobal('fetch', vi.fn(async (url: string) => {
    if (url.endsWith('/t1/squads')) return Response.json([squad('first-team', 'First Team')]);
    if (url.endsWith('/t2/squads')) return secondSquad.promise;
    if (url.endsWith('/fixtures') || url.endsWith('/tournaments')) {
      return Response.json(url.endsWith('/tournaments') ? tournaments : []);
    }
    if (url.endsWith('/auction')) return Response.json({ status: 'FINISHED' });
    if (url.endsWith('/t1')) return Response.json(tournaments[0]);
    if (url.endsWith('/t2')) return Response.json(tournaments[1]);
    return Response.json({});
  }));

  renderWithProviders(
    <Routes>
      <Route path="/t/:tid" element={<TournamentLayout />}>
        <Route path="squads" element={<SquadsPage />} />
      </Route>
    </Routes>,
    { route: '/t/t1/squads' },
  );

  expect(await screen.findByRole('heading', { name: 'First Team' })).toBeVisible();
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Current tournament' }), 't2');
  expect(screen.getByText('Loading squads…')).toBeVisible();
  expect(screen.queryByRole('heading', { name: 'First Team' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Purse history' })).not.toBeInTheDocument();

  secondSquad.resolve(Response.json([squad('second-team', 'Second Team')]));
  expect(await screen.findByRole('heading', { name: 'Second Team' })).toBeVisible();
  expect(screen.getByRole('link', { name: 'Team card' })).toHaveAttribute(
    'href', '/api/v1/tournaments/t2/exports/cards/teams/second-team.png',
  );
});

it('AC_ACC_01 clears the previous viewer squad when the next tournament summary is already cached', async () => {
  const secondSquad = deferredResponse();
  const queryClient = createTestQueryClient();
  queryClient.setQueryData(['viewer', 'SECOND'], { tournamentName: 'Second Cup', format: 'LEAGUE' });
  vi.stubGlobal('fetch', vi.fn(async (url: string) => {
    if (url.endsWith('/FIRST/squads')) return Response.json([squad('first-team', 'First Team')]);
    if (url.endsWith('/SECOND/squads')) return secondSquad.promise;
    return Response.json({ tournamentName: 'First Cup', format: 'LEAGUE' });
  }));

  renderWithProviders(
    <>
      <Link to="/v/SECOND/squads">Open Second Cup</Link>
      <Routes>
        <Route path="/v/:code" element={<ViewerLayout />}>
          <Route path="squads" element={<PublicSquadsPage />} />
        </Route>
      </Routes>
    </>,
    { route: '/v/FIRST/squads', queryClient },
  );

  expect(await screen.findByRole('heading', { name: 'First Team' })).toBeVisible();
  await userEvent.click(screen.getByRole('link', { name: 'Open Second Cup' }));
  expect(screen.getByLabelText('Loading squads')).toHaveAttribute('aria-busy', 'true');
  expect(screen.queryByRole('heading', { name: 'First Team' })).not.toBeInTheDocument();

  secondSquad.resolve(Response.json([squad('second-team', 'Second Team')]));
  expect(await screen.findByRole('heading', { name: 'Second Team' })).toBeVisible();
});
