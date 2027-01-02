import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, type LeaderboardsView, type PublicSquadView } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { QueryErrorNotice } from '../../shared/ui/components';

function formatOvers(legalBalls: number): string {
  return `${Math.floor(legalBalls / 6)}.${legalBalls % 6}`;
}

export function PublicSquadDetailPage() {
  const { code, teamName, memberCard } = useParams();
  const root = '/v/' + encodeURIComponent(code ?? '');
  const squads = useQuery({
    queryKey: ['public-squads', code],
    queryFn: () => api<PublicSquadView[]>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/squads`),
  });
  const leaderboards = useQuery({
    queryKey: ['public-leaderboards', code],
    queryFn: () => api<LeaderboardsView>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/leaderboards`),
    enabled: Boolean(memberCard),
  });
  if (squads.error) return <QueryErrorNotice error={squads.error} fallback="Could not load the squad." retry={squads.refetch} />;
  if (!squads.data) return <p role="status">Loading squad…</p>;
  const team = squads.data.find(squad => squad.teamName === teamName);
  const member = memberCard ? team?.members.find(player =>
    player.status === 'ACTIVE' && player.shareCardPath?.split('/').pop() === memberCard) : undefined;
  const teamUrl = root + '/squads/' + encodeURIComponent(teamName ?? '');
  if (!team || (memberCard && !member)) return <section className="card">
    <h1>{memberCard ? 'Player' : 'Squad'} unavailable</h1>
    <Link to={root + '/squads'}>Browse squads</Link>
  </section>;

  const memberId = member?.shareCardPath?.split('/').pop()?.replace(/\.png$/i, '') ?? '';
  const batting = member ? leaderboards.data?.mostRuns.find(r =>
    (memberId && r.squadMemberId === memberId) || (r.playerName === member.name && r.teamName === team.teamName)) : undefined;
  const bowling = member ? leaderboards.data?.mostWickets.find(r =>
    (memberId && r.squadMemberId === memberId) || (r.playerName === member.name && r.teamName === team.teamName)) : undefined;
  const mvp = member ? leaderboards.data?.mvp.find(r =>
    (memberId && r.squadMemberId === memberId) || (r.playerName === member.name && r.teamName === team.teamName)) : undefined;
  const fielding = member ? leaderboards.data?.fielding?.find(r =>
    r.playerName === member.name && r.teamName === team.teamName) : undefined;
  const hasStats = Boolean(batting || bowling || mvp || fielding);
  const matchLines = batting?.matchLines ?? bowling?.matchLines ?? mvp?.matchLines ?? [];

  return <>
    <header className="mc-page-header viewer-detail-header">
      <Link to={member ? teamUrl : root + '/squads'}>{member ? 'Back to squad' : 'All squads'}</Link>
      <h1>{member ? member.name : team.teamName}</h1>
      {member && <p>{team.teamName} · {ROLE_LABEL[member.role] ?? member.role}</p>}
    </header>
    {member ? <>
      <section className="card">
        <h2>Squad details</h2>
        <p>{member.acquiredVia === 'CAPTAIN' ? 'Captain' : 'Player'} · {member.price.toLocaleString('en-IN')} pts</p>
        {member.shareCardPath && <a className="button secondary" href={member.shareCardPath} download>Download player card</a>}
      </section>
      <section className="card">
        <h2>Personal statistics</h2>
        {leaderboards.isLoading && <p role="status" className="muted">Loading statistics…</p>}
        {leaderboards.error && <p className="muted">Official statistics are unavailable right now.</p>}
        {leaderboards.data && !hasStats && <p className="muted">No official match statistics yet.</p>}
        {hasStats && (
          <div className="grid2">
            {batting && (
              <div>
                <h3>Batting · #{batting.rank}</h3>
                <p><strong>{batting.runs}</strong> runs ({batting.ballsFaced} balls) · SR {batting.strikeRate.toFixed(1)}</p>
                <p className="muted">{batting.matches} matches · {batting.ones} 1s · {batting.twos} 2s</p>
              </div>
            )}
            {bowling && (
              <div>
                <h3>Bowling · #{bowling.rank}</h3>
                <p><strong>{bowling.wickets}</strong> wkts ({formatOvers(bowling.legalBalls)} ov) · Econ {bowling.economy.toFixed(2)}</p>
                <p className="muted">{bowling.runsConceded} runs · {bowling.dots} dots · {bowling.wides} wd · {bowling.noBalls} nb</p>
              </div>
            )}
            {fielding && (
              <div>
                <h3>Fielding</h3>
                <p><strong>{fielding.dismissals}</strong> dismissals</p>
                <p className="muted">{fielding.catches} catches · {fielding.stumpings} stumpings · {fielding.caughtAndBowled} c&amp;b</p>
              </div>
            )}
            {mvp && (
              <div>
                <h3>MVP · #{mvp.rank}</h3>
                <p><strong>{mvp.mvpPoints}</strong> pts</p>
                <p className="muted">{mvp.matches} matches · {mvp.runs} runs · {mvp.wickets} wkts · {mvp.dots} dots</p>
              </div>
            )}
          </div>
        )}
        {matchLines.length > 0 && (
          <div style={{ marginTop: '0.85rem' }}>
            <h3>Match breakdown</h3>
            <ul className="teamlist">
              {matchLines.map((line, i) => (
                <li key={line.matchId ?? i}>
                  <span className="flex-1">{line.matchLabel}</span>
                  <span>{line.runs} ({line.ballsFaced}) · {line.wickets} wkt</span>
                </li>
              ))}
            </ul>
          </div>
        )}
      </section>
    </> : <section className="card">
      <h2>Active roster</h2>
      <ul className="teamlist">{team.members.filter(player => player.status === 'ACTIVE').map((player, index) => (
        <li key={player.shareCardPath ?? index}>
          <span className="flex-1">
            {player.shareCardPath ? <Link to={teamUrl + '/players/' + encodeURIComponent(player.shareCardPath.split('/').pop() ?? '')}>{player.name}</Link> : player.name}
          </span>
          <span>{player.acquiredVia === 'CAPTAIN' ? 'Captain · ' : ''}{ROLE_LABEL[player.role] ?? player.role}</span>
        </li>
      ))}</ul>
    </section>}
  </>;
}
