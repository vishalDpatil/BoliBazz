import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, type LeaderboardsView, type PublicFixturesView } from '../../api';
import { ChampionsWall } from '../fixtures/ChampionsWall';

export function PublicAwardsPage() {
  const { code } = useParams();
  const encoded = encodeURIComponent(code ?? '');
  const viewer = '/v/' + encoded;
  const apiRoot = '/api/v1/viewer/' + encoded;
  const fixtures = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(apiRoot + '/fixtures'),
  });
  const boards = useQuery({
    queryKey: ['public-leaderboards', code],
    queryFn: () => api<LeaderboardsView>(apiRoot + '/leaderboards'),
  });
  const final = fixtures.data?.matches.find(match =>
    match.slotLabel === 'Final' && match.status === 'OFFICIAL' && match.winnerTeam);
  const awards = [
    { label: 'Most runs', player: boards.data?.mostRuns[0], stat: boards.data?.mostRuns[0] ? `${boards.data.mostRuns[0].runs} runs` : undefined },
    { label: 'Most wickets', player: boards.data?.mostWickets[0], stat: boards.data?.mostWickets[0] ? `${boards.data.mostWickets[0].wickets} wkts` : undefined },
    { label: 'Most valuable player', player: boards.data?.mvp[0], stat: boards.data?.mvp[0] ? `${boards.data.mvp[0].mvpPoints} pts` : undefined },
    { label: 'Most fielding dismissals', player: boards.data?.fielding?.[0], stat: boards.data?.fielding?.[0] ? `${boards.data.fielding[0].dismissals} dismissals` : undefined },
  ];
  return <>
    <header className="mc-page-header viewer-detail-header">
      <Link to={viewer}>Tournament home</Link>
      <h1>Champion and awards</h1>
    </header>
    {fixtures.isError ? <p role="alert">Could not load the final result. <button onClick={() => fixtures.refetch()}>Retry</button></p>
      : fixtures.isPending ? <p role="status">Loading results…</p>
      : !final ? <p>The final result is pending.</p>
      : <>
        <ChampionsWall matches={fixtures.data.matches}
          finalLink={id => ({ to: viewer + '/matches/' + id, label: 'Final scorecard' })} />
        <section className="card">
          <h2>Tournament leaders</h2>
          {boards.isError ? <p role="alert">Could not load tournament leaders. <button onClick={() => boards.refetch()}>Retry</button></p>
            : boards.isPending ? <p role="status">Loading leaders…</p>
            : <dl className="stat-grid awards-stat-grid">{awards.map(({ label, player, stat }) => (
              <div className="stat-card" key={label}>
                <dt>{label}</dt>
                <dd>{player ? <><strong>{player.playerName}</strong><br />{player.teamName}{stat ? <> · {stat}</> : null}</> : 'No recorded leader'}</dd>
              </div>
            ))}</dl>}
          <Link to={viewer + '/leaderboards'}>Full leaderboards</Link>
        </section>
      </>}
  </>;
}
