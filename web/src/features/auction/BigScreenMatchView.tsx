import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api, type PublicMatchScoringView } from '../../api';
import { inningsLabel, MATCH_STATUS_LABEL, oversDisplay } from '../scoring/shared';
import { OfficialWinner } from '../scoring/OfficialWinner';
import { ManOfTheMatchModal, isMomPopupDismissed, markMomPopupDismissed } from '../scoring/ManOfTheMatchModal';
import './auction.css';

/** P-15 / BR-DSP-05: 1080p-readable match scoreboard Big Screen mode with zero controls. */
export function BigScreenMatchView({ code, matchId, reconnecting }: { code: string; matchId: string; reconnecting: boolean }) {
  const base = `/api/v1/viewer/${encodeURIComponent(code)}/matches/${matchId}/scoring`;
  const q = useQuery({
    queryKey: ['public-scoring', base],
    queryFn: () => api<PublicMatchScoringView>(base),
    refetchInterval: reconnecting ? 3_000 : 30_000,
  });
  const [momPopupOpen, setMomPopupOpen] = useState(false);

  useEffect(() => {
    const m = q.data;
    if (m?.status === 'OFFICIAL' && m.topPerformer && !isMomPopupDismissed(matchId)) {
      setMomPopupOpen(true);
    }
  }, [q.data?.status, q.data?.topPerformer, matchId]);

  if (!q.data) {
    return (
      <main className="page auction-shell">
        {reconnecting && <div className="alert warn">Reconnecting…</div>}
        <div className="card lot-stage broadcast-stage big-screen">
          <p className="muted" style={{ fontSize: '1.2rem', margin: 0 }}>{q.isError ? 'Could not load the scoreboard. Retrying…' : 'Loading match scoreboard…'}</p>
        </div>
      </main>
    );
  }

  const m = q.data;
  const score = m.score;
  const live = m.status === 'LIVE' || m.status === 'SUPER_OVER';
  const maxBalls = m.currentInnings?.startsWith('SO') ? 6 : Math.max(0, m.oversLimit * 6);
  const runsNeeded = m.target != null && score ? Math.max(0, m.target - score.runs) : null;
  const ballsLeft = maxBalls > 0 && score ? Math.max(0, maxBalls - score.legalBalls) : null;
  const batterStats = (id: string | undefined) =>
    id ? m.battingCard.find((b) => b.squadMemberId === id) : undefined;
  const bowlerStats = m.bowler ? m.bowlingCard.find((b) => b.squadMemberId === m.bowler) : undefined;
  const strikerCard = batterStats(m.striker);
  const nonStrikerCard = batterStats(m.nonStriker);

  return (
    <main className="page auction-shell">
      {reconnecting && <div className="alert warn" style={{ fontSize: '1.2rem', textAlign: 'center' }}>Reconnecting…</div>}
      {q.isError && <div className="alert warn" role="status">Score updates interrupted. Retrying…</div>}
      {m.statusMessage && <div className="auction-banner broadcast-banner amber">{m.statusMessage}</div>}
      {live && m.freeHitPending && <div className="auction-banner broadcast-banner">FREE HIT</div>}

      <div className="broadcast-kicker">
        <span className="broadcast-pill">
          {live && <span className="live-pulse" aria-hidden />}
          {MATCH_STATUS_LABEL[m.status] ?? m.status}
        </span>
        <p className="muted" style={{ fontSize: '1.15rem', fontWeight: 700, margin: 0 }}>
          {m.homeTeamName} v {m.awayTeamName}
        </p>
        {inningsLabel(m.currentInnings)
          ? <span className="broadcast-pill gold">{inningsLabel(m.currentInnings)}</span>
          : <span className="broadcast-pill neutral">{m.oversLimit} Overs</span>}
      </div>

      <div className="card lot-stage broadcast-stage big-screen">
        {m.battingTeamName && (
          <h1 className="lot-name" style={{ fontSize: '2.4rem', margin: '0 0 0.3rem' }}>{m.battingTeamName}</h1>
        )}
        <p className="bid-amount match-score-hero">
          {score ? `${score.runs}/${score.wickets}` : '—'}
          <span className="unit">
            {score ? ` (${oversDisplay(score.legalBalls)} / ${m.oversLimit} ov)` : ''}
          </span>
        </p>
        {m.status === 'OFFICIAL' && <OfficialWinner code={code} matchId={matchId} />}
        {live && runsNeeded != null && (runsNeeded === 0 || ballsLeft !== 0) && (
          <div className="match-chase-bar">
            <span>Target {m.target}</span>
            <span>·</span>
            {runsNeeded === 0 ? (
              <span>Target reached!</span>
            ) : (
              <span>
                Need {runsNeeded} run{runsNeeded === 1 ? '' : 's'}
                {ballsLeft != null ? ` off ${ballsLeft} ball${ballsLeft === 1 ? '' : 's'}` : ''}
              </span>
            )}
          </div>
        )}
        {m.lastSixBalls.length > 0 && (
          <div className="ball-strip" style={{ marginTop: '1.6rem' }}>
            {m.lastSixBalls.map((b, i) => (
              <span
                key={i}
                className={`ball-chip${b === 'W' ? ' wicket' : (b.startsWith('NB') || b.startsWith('WD') ? ' extra' : '')}`}
                style={{ minWidth: 56, height: 56, fontSize: '1.35rem' }}
              >
                {b}
              </span>
            ))}
          </div>
        )}
      </div>

      <div className="grid2" style={{ gap: '1rem', fontSize: '1.35rem' }}>
        <section className="card match-player-card">
          <div className="match-player-label">BATTERS</div>
          {m.strikerName ? (
            <div className="row spread" style={{ margin: '0.4rem 0' }}>
              <strong>* {m.strikerName}</strong>
              {strikerCard && <span className="mono-num" style={{ color: 'var(--gold, #fbbf24)', fontWeight: 700 }}>{strikerCard.runs} ({strikerCard.ballsFaced})</span>}
            </div>
          ) : <p className="muted">—</p>}
          {m.nonStrikerName && (
            <div className="row spread" style={{ margin: '0.5rem 0 0' }}>
              <span>{m.nonStrikerName}</span>
              {nonStrikerCard && <span className="mono-num muted">{nonStrikerCard.runs} ({nonStrikerCard.ballsFaced})</span>}
            </div>
          )}
        </section>

        <section className="card match-player-card">
          <div className="match-player-label">BOWLER ({m.bowlingTeamName ?? 'Bowling'})</div>
          {m.bowlerName ? (
            <div className="row spread" style={{ margin: '0.4rem 0' }}>
              <strong>{m.bowlerName}</strong>
              {bowlerStats && (
                <span className="mono-num" style={{ color: 'var(--emerald, #10b981)', fontWeight: 700 }}>
                  {oversDisplay(bowlerStats.legalBalls)}-{bowlerStats.runsConceded}-{bowlerStats.wickets}
                </span>
              )}
            </div>
          ) : <p className="muted">—</p>}
        </section>
      </div>

      {m.status === 'OFFICIAL' && m.topPerformer && (
        <section
          className="card match-player-card"
          style={{ marginTop: '1rem', borderColor: 'var(--gold, #fbbf24)', cursor: 'pointer' }}
          aria-label="Man of the Match"
          onClick={() => setMomPopupOpen(true)}
        >
          <div className="row spread" style={{ alignItems: 'center', gap: '1rem' }}>
            <div className="row" style={{ alignItems: 'center', gap: '1.25rem' }}>
              {m.topPerformer.photoUrl ? (
                <img
                  src={m.topPerformer.photoUrl}
                  alt={m.topPerformer.playerName}
                  width={96}
                  height={96}
                  style={{ width: 96, height: 96, borderRadius: '50%', objectFit: 'cover', border: '3px solid var(--gold, #fbbf24)', flexShrink: 0 }}
                />
              ) : (
                <span
                  aria-hidden
                  style={{
                    width: 96, height: 96, borderRadius: '50%', flexShrink: 0,
                    display: 'inline-flex', alignItems: 'center', justifyContent: 'center',
                    fontWeight: 800, fontSize: '2rem',
                    border: '3px solid var(--gold, #fbbf24)', background: 'rgba(15,23,42,0.7)', color: 'var(--gold, #fbbf24)',
                  }}
                >
                  {m.topPerformer.playerName.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 2).toUpperCase()}
                </span>
              )}
              <div>
                <div className="match-player-label" style={{ color: 'var(--gold, #fbbf24)' }}>
                  MAN OF THE MATCH{m.topPerformer.manual ? ' · ORGANIZER PICK' : ''}
                </div>
                <div style={{ fontSize: '2rem', fontWeight: 800, marginTop: '0.2rem' }}>
                  {m.topPerformer.playerName}
                  <span className="muted" style={{ fontSize: '1.25rem', fontWeight: 600, marginLeft: '0.6rem' }}>
                    {m.topPerformer.teamName}
                  </span>
                </div>
                <div className="muted" style={{ fontSize: '1.15rem', marginTop: '0.2rem' }}>
                  {m.topPerformer.runs} runs · {m.topPerformer.wickets} wkts · {m.topPerformer.dots} dots
                </div>
              </div>
            </div>
            <div className="mono-num" style={{ fontSize: '2rem', fontWeight: 800, color: 'var(--gold, #fbbf24)' }}>
              {m.topPerformer.mvpPoints} <span style={{ fontSize: '1rem', color: 'var(--muted)' }}>MVP pts</span>
            </div>
          </div>
        </section>
      )}
      {momPopupOpen && m.status === 'OFFICIAL' && m.topPerformer && (
        <ManOfTheMatchModal
          mom={m.topPerformer}
          matchTitle={m.homeTeamName && m.awayTeamName ? `${m.homeTeamName} v ${m.awayTeamName}` : null}
          posterUrl={`/api/v1/viewer/${encodeURIComponent(code)}/exports/cards/matches/${matchId}/mom.png`}
          onClose={() => {
            markMomPopupDismissed(matchId);
            setMomPopupOpen(false);
          }}
        />
      )}
    </main>
  );
}
