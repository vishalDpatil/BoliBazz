import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, it } from 'vitest';
import { LeaderboardsPanel } from './LeaderboardsPanel';

it('AC_LDR_07 displays official fielding totals separately from MVP', async () => {
  render(<LeaderboardsPanel data={{ mostRuns: [], mostWickets: [], mvp: [], fielding: [
    { playerName: 'Dev', teamName: 'Titans', catches: 2, caughtAndBowled: 1, stumpings: 1, dismissals: 3 },
  ] }} />);
  await userEvent.click(screen.getByRole('button', { name: 'Fielding' }));
  expect(screen.getByRole('row', { name: /Dev.*Titans 2 1 1 3/ })).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'MVP' }));
  expect(screen.queryByText('Fielding leaders')).toBeNull();
});

it('displays player photos across leaderboards with initials fallback', async () => {
  render(<LeaderboardsPanel data={{
    mostRuns: [
      { rank: 1, squadMemberId: 'p1', playerName: 'Virat Kohli', teamName: 'Kings', matches: 2, runs: 50, ballsFaced: 30, ones: 4, twos: 2, fours: 6, runningFours: 1, strikeRate: 166.7, matchLines: [], photoUrl: '/api/v1/viewer/abc/applicants/a1/photo' },
      { rank: 2, squadMemberId: 'p2', playerName: 'Rohit Sharma', teamName: 'Titans', matches: 2, runs: 40, ballsFaced: 25, ones: 2, twos: 1, fours: 4, runningFours: 0, strikeRate: 160.0, matchLines: [], photoUrl: null },
    ],
    mostWickets: [
      { rank: 1, squadMemberId: 'p3', playerName: 'Jasprit Bumrah', teamName: 'Titans', matches: 2, wickets: 4, legalBalls: 12, runsConceded: 8, dots: 6, wides: 0, noBalls: 0, economy: 4.0, matchLines: [], photoUrl: '/api/v1/viewer/abc/applicants/a3/photo' },
    ],
    mvp: [
      { rank: 1, squadMemberId: 'p1', playerName: 'Virat Kohli', teamName: 'Kings', matches: 2, mvpPoints: 60, runs: 50, wickets: 0, dots: 0, matchLines: [], photoUrl: '/api/v1/viewer/abc/applicants/a1/photo' },
    ],
    fielding: [
      { playerName: 'Ravindra Jadeja', teamName: 'Kings', catches: 3, caughtAndBowled: 0, stumpings: 0, dismissals: 3, photoUrl: '/api/v1/viewer/abc/applicants/a4/photo' },
    ],
  }} />);

  // Most runs: leader card + row show photo; player without photo shows initials
  const viratImgs = screen.getAllByRole('img', { name: 'Virat Kohli' });
  expect(viratImgs).toHaveLength(2);
  expect(viratImgs[0]).toHaveAttribute('src', '/api/v1/viewer/abc/applicants/a1/photo');
  expect(screen.getByText('RS')).toBeInTheDocument();

  // Most wickets
  await userEvent.click(screen.getByRole('button', { name: 'Most wickets' }));
  expect(screen.getAllByRole('img', { name: 'Jasprit Bumrah' })[0]).toHaveAttribute('src', '/api/v1/viewer/abc/applicants/a3/photo');

  // MVP
  await userEvent.click(screen.getByRole('button', { name: 'MVP' }));
  expect(screen.getAllByRole('img', { name: 'Virat Kohli' })[0]).toHaveAttribute('src', '/api/v1/viewer/abc/applicants/a1/photo');

  // Fielding
  await userEvent.click(screen.getByRole('button', { name: 'Fielding' }));
  expect(screen.getByRole('img', { name: 'Ravindra Jadeja' })).toHaveAttribute('src', '/api/v1/viewer/abc/applicants/a4/photo');
});
