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
