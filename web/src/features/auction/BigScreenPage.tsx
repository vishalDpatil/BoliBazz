import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useParams, useSearchParams } from 'react-router-dom';
import { api, type PublicAuctionView, type PublicCaptainDraw, type PublicFixturesView } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { TeamBadge } from '../../shared/ui/components';
import { useTournamentStream } from '../viewer/useTournamentStream';
import { BigScreenMatchView } from './BigScreenMatchView';
import { FinishedSquadCycle } from './FinishedSquadCycle';
import { downloadDrawPoster } from './drawPoster';
import { BANNER_TYPES, bannerText, preAuctionView, setProgressText, usePolling } from './shared';
import './auction.css';

/**
 * S23 (enhanced for Module 6): big screen `/v/{code}/big-screen`.
 * Read-only, zero controls (AC-DSP-03), Wake Lock when supported, "Reconnecting..." banner on SSE drop (E-46).
 */
export function BigScreenPage() {
  const { code } = useParams();
  const [search] = useSearchParams();
  const explicitMatchId = search.get('matchId');
  const streamStatus = useTournamentStream(code);

  const [isFullscreen, setIsFullscreen] = useState(() => Boolean(typeof document !== 'undefined' && document.fullscreenElement));

  const toggleFullscreen = () => {
    if (document.fullscreenElement) {
      document.exitFullscreen?.().catch(() => {});
    } else {
      document.documentElement.requestFullscreen?.().catch(() => {});
    }
  };

  // Keep TV/projector screen awake while Big Screen is open (PRD §6) + keyboard 'F' fullscreen shortcut.
  useEffect(() => {
    let lock: { release: () => Promise<void> } | null = null;
    const nav = navigator as Navigator & { wakeLock?: { request: (t: 'screen') => Promise<{ release: () => Promise<void> }> } };
    nav.wakeLock?.request('screen').then((s) => { lock = s; }).catch(() => {});
    const onFs = () => setIsFullscreen(Boolean(document.fullscreenElement));
    const onKey = (e: KeyboardEvent) => {
      if (e.key.toLowerCase() === 'f' && !e.metaKey && !e.ctrlKey && !e.altKey) toggleFullscreen();
    };
    document.addEventListener('fullscreenchange', onFs);
    window.addEventListener('keydown', onKey);
    return () => {
      lock?.release().catch(() => {});
      document.removeEventListener('fullscreenchange', onFs);
      window.removeEventListener('keydown', onKey);
    };
  }, []);

  const fsButton = (
    <button
      type="button"
      className="secondary sm bigscreen-fs-btn"
      onClick={toggleFullscreen}
      title="Toggle fullscreen (F)"
      aria-label={isFullscreen ? 'Exit fullscreen' : 'Enter fullscreen'}
    >
      {isFullscreen ? 'Exit fullscreen' : 'Fullscreen'}
    </button>
  );

  if (explicitMatchId) {
    return (
      <>
        {fsButton}
        <BigScreenMatchView code={code ?? ''} matchId={explicitMatchId} reconnecting={streamStatus === 'reconnecting'} />
      </>
    );
  }

  return (
    <>
      {fsButton}
      <BigScreenAutoView code={code ?? ''} reconnecting={streamStatus === 'reconnecting'} />
    </>
  );
}

function BigScreenAutoView({ code, reconnecting }: { code: string; reconnecting: boolean }) {
  const { data, newEvents, error } = usePolling<PublicAuctionView, PublicAuctionView['events'][number]>((afterSeq) =>
    api<PublicAuctionView>(`/api/v1/viewer/${encodeURIComponent(code)}/auction?afterSeq=${afterSeq}`), 2000, preAuctionView);
  const fixtures = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${encodeURIComponent(code)}/fixtures`),
    enabled: data?.status === 'FINISHED',
    refetchInterval: reconnecting ? 10_000 : 30_000,
  });
  const drawQuery = useQuery({
    queryKey: ['public-captain-draw', code],
    queryFn: () => api<PublicCaptainDraw>(`/api/v1/viewer/${encodeURIComponent(code)}/captain-draw`),
    enabled: data?.status === 'NOT_STARTED',
    refetchInterval: 2000,
  });

  const [queue, setQueue] = useState<string[]>([]);
  const [banner, setBanner] = useState<string | null>(null);

  useEffect(() => {
    const matches = newEvents.filter((ev) => BANNER_TYPES.has(ev.type))
      .map(bannerText);
    if (matches.length > 0) setQueue((q) => [...q, ...matches]);
  }, [newEvents]);

  useEffect(() => {
    if (banner !== null || queue.length === 0) return;
    setBanner(queue[0]);
    setQueue((q) => q.slice(1));
  }, [queue, banner]);

  useEffect(() => {
    if (banner === null) return;
    const t = setTimeout(() => setBanner(null), 3000);
    return () => clearTimeout(t);
  }, [banner]);

  const auctionBanner = banner && <div className="auction-banner broadcast-banner" role="status">{banner}</div>;
  const connectionLost = reconnecting || Boolean(error);

  if (!data) {
    return (
      <main className="page auction-shell big-screen-page">
        {connectionLost && <div className="alert warn" role="status">Reconnecting…</div>}
        <div className="card lot-stage broadcast-stage big-screen">
          <p className="muted" style={{ fontSize: '1.2rem', margin: 0 }}>Loading…</p>
        </div>
      </main>
    );
  }

  if (data.status === 'FINISHED') {
    const liveMatch = fixtures.data?.matches.find(
      (m) => m.id && (m.status === 'LIVE' || m.status === 'SUPER_OVER' || m.status === 'AWAITING_CONFIRMATION' || m.status === 'SUSPENDED' || m.status === 'INNINGS2_SUSPENDED'),
    );
    return (
      <>
        {auctionBanner}
        {liveMatch?.id
          ? <BigScreenMatchView code={code} matchId={liveMatch.id} reconnecting={connectionLost} />
          : <FinishedSquadCycle code={code} reconnecting={connectionLost} />}
      </>
    );
  }

  if (data.status === 'NOT_STARTED') {
    const draw = drawQuery.data;
    const showDraw = draw && (draw.stage !== 'SETUP' || draw.saved.length > 0);
    if (showDraw) {
      const current = draw.current;
      const allocations = draw.saved
        .filter((p) => p.teamName && p.captainName)
        .map((p) => ({ owner: p.owner, teamName: p.teamName ?? '', captainName: p.captainName ?? '' }));
      const headline = draw.stage === 'COMPLETE'
        ? 'Team & Captain Allocation'
        : draw.stage === 'REVEAL'
          ? 'Team Reveal'
          : `Selecting ${draw.stage.toLowerCase()}`;
      return (
        <main className="page auction-shell big-screen-page">
          {connectionLost && <div className="alert warn" role="status">Reconnecting…</div>}
          <div className="card lot-stage broadcast-stage big-screen">
            <span className="broadcast-pill gold" style={{ marginBottom: '0.6rem' }}>
              {draw.stage === 'COMPLETE' ? 'Draw Complete' : 'Live Reveal'}
            </span>
            <h1 className="lot-name">{headline}</h1>
            {current && (
              <div className="draw-reveal" aria-live="polite" style={{ margin: '0.75rem 0' }}>
                <div className="row" style={{ justifyContent: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
                  {current.logoUrl && <TeamBadge shortCode={current.shortCode ?? current.teamName?.slice(0, 3).toUpperCase() ?? 'TM'} logoUrl={current.logoUrl} size="md" />}
                  {current.captainPhotoUrl && <img src={current.captainPhotoUrl} alt="" className="lot-photo" style={{ width: 72, height: 72 }} />}
                </div>
                <strong>{current.captainName ?? current.teamName ?? current.owner}</strong>
                <small>
                  {[current.owner, current.teamName, current.captainName].filter(Boolean).join(' · ')}
                </small>
              </div>
            )}
            {allocations.length > 0 && (
              <div style={{ width: '100%', maxWidth: 680, margin: '0.75rem auto 0' }}>
                <ul className="teamlist">
                  {allocations.map((a, i) => (
                    <li key={i}>
                      <strong className="flex-1">{a.teamName}</strong>
                      <span>{a.owner} · Capt: {a.captainName}</span>
                    </li>
                  ))}
                </ul>
                <div className="btn-row" style={{ justifyContent: 'center', marginTop: '0.85rem' }}>
                  <button
                    type="button"
                    className="secondary"
                    onClick={() => downloadDrawPoster(`Tournament ${code}`, allocations)}
                  >
                    Download poster
                  </button>
                </div>
              </div>
            )}
          </div>
        </main>
      );
    }
    return (
      <main className="page auction-shell big-screen-page">
        {connectionLost && <div className="alert warn" role="status">Reconnecting…</div>}
        <div className="card lot-stage broadcast-stage big-screen">
          <span className="broadcast-pill neutral" style={{ marginBottom: '0.8rem' }}>Standby</span>
          <h1 className="lot-name">Auction has not started</h1>
          <p className="muted" style={{ fontSize: '1.2rem' }}>The organizer will open the auction once the player pool is ready.</p>
        </div>
      </main>
    );
  }

  const lot = data.lot;
  const setProgress = data.setProgress;
  const pct = setProgress && setProgress.total > 0
    ? Math.round(((setProgress.total - setProgress.left) / setProgress.total) * 100)
    : 0;
  const leadingTeamName = lot?.highestBid?.teamName ?? null;

  return (
    <main className="page auction-shell big-screen-page">
      {connectionLost && <div className="alert warn" role="status" style={{ textAlign: 'center', fontSize: '1.1rem' }}>Reconnecting…</div>}
      {auctionBanner}

      <div className="broadcast-kicker">
        <span className="broadcast-pill">
          <span className="live-pulse" aria-hidden />
          Live Auction
        </span>
        <p className="muted" style={{ margin: 0, fontSize: '1.1rem', fontWeight: 600 }}>
          {setProgressText(data.round, setProgress)}
        </p>
        <span className="broadcast-pill gold">Round {data.round}</span>
      </div>

      {setProgress && (
        <div className="progress-track" aria-hidden>
          <div className="progress-fill" style={{ width: `${pct}%` }} />
        </div>
      )}

      {lot ? (
        <div className="card lot-stage broadcast-stage big-screen">
          {lot.photoUrl
            ? <img src={lot.photoUrl} alt="" className="lot-photo" />
            : <div className="lot-photo placeholder" aria-hidden>{lot.name.charAt(0).toUpperCase()}</div>}
          <h1 className="lot-name">{lot.name}</h1>
          <div className="lot-pills">
            <span className="role-pill">{ROLE_LABEL[lot.role] ?? lot.role}</span>
            {lot.priceGroup && <span className="role-pill">{lot.priceGroup}</span>}
            <span className="role-pill opening">Opening {lot.openingPrice.toLocaleString('en-IN')}</span>
          </div>

          <div className={`bid-ticker${lot.highestBid ? '' : ' empty'}`}>
            <div className="bid-ticker-label">{lot.highestBid ? 'Current Highest Bid' : 'Awaiting Opening Bid'}</div>
            {lot.highestBid ? (
              <>
                <p className="bid-amount">{lot.highestBid.amount.toLocaleString('en-IN')}<span className="unit">pts</span></p>
                <p className="bid-team">{lot.highestBid.teamName}</p>
              </>
            ) : (
              <p className="bid-amount no-bid">Opening at {lot.openingPrice.toLocaleString('en-IN')}</p>
            )}
          </div>
          {data.lastBids.length > 0 && (
            <p className="muted" style={{ fontSize: '1.1rem', margin: '0.8rem 0 0' }}>
              Last bids: {data.lastBids.map((b) => `${b.teamName} ${b.amount.toLocaleString('en-IN')}`).join(' · ')}
            </p>
          )}
        </div>
      ) : (
        <div className="card lot-stage broadcast-stage big-screen">
          <span className="broadcast-pill neutral" style={{ marginBottom: '0.8rem' }}>Standby</span>
          <h1 className="lot-name">Next up</h1>
          <p className="muted" style={{ fontSize: '1.2rem' }}>All teams</p>
        </div>
      )}

      <div className="purse-strip broadcast-strip">
        {data.teams.map((t) => {
          const isLeading = leadingTeamName === t.name;
          const fillPct = t.squadSize > 0 ? Math.min(100, Math.round((t.filled / t.squadSize) * 100)) : 0;
          return (
            <div key={t.name} className={`purse-card broadcast-purse${isLeading ? ' leading' : ''}`}>
              <div className="row spread" style={{ gap: '0.4rem' }}>
                <div className="row" style={{ gap: '0.45rem', flexWrap: 'nowrap', minWidth: 0 }}>
                  <TeamBadge shortCode={t.name.slice(0, 3).toUpperCase()} logoUrl={t.logoUrl ?? null} size="sm" />
                  <div className="name" style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{t.name}</div>
                </div>
                {isLeading && <span className="broadcast-pill gold" style={{ padding: '0.1rem 0.45rem', fontSize: '0.65rem' }}>Leading</span>}
              </div>
              <div className="pts">{t.pointsLeft.toLocaleString('en-IN')} pts</div>
              <div className="muted" style={{ fontSize: '0.82rem' }}>{t.filled}/{t.squadSize} players</div>
              <div className="muted mono-num" style={{ fontSize: '0.78rem' }}>
                {(['BATSMAN', 'BOWLER', 'ALL_ROUNDER'] as const).map((r) =>
                  `${ROLE_LABEL[r].slice(0, 3)} ${t.roleCounts[r] ?? 0}/${t.roleLimits[r]?.min ?? '–'}–${t.roleLimits[r]?.max ?? '–'}`).join(' · ')}
              </div>
              <div className="purse-meter" aria-hidden>
                <div className="purse-meter-fill" style={{ width: `${fillPct}%` }} />
              </div>
            </div>
          );
        })}
      </div>
    </main>
  );
}
