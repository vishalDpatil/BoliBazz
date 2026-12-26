import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError, type PublicAuctionView, type PublicSquadView } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { isAuctionNotStarted, preAuctionView } from './shared';
import './auction.css';

const SHORT_ROLE: Record<string, string> = { BATSMAN: 'Bat', BOWLER: 'Bowl', ALL_ROUNDER: 'AR' };

/** S22: viewer auction, phone, public/no-auth. Live-updated via ViewerLayout SSE stream (`public-auction`). */
export function ViewerAuctionPage() {
  const { code } = useParams();
  const query = useQuery({
    queryKey: ['public-auction', code],
    queryFn: async () => {
      try {
        return await api<PublicAuctionView>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/auction?afterSeq=0`);
      } catch (e) {
        if (isAuctionNotStarted(e)) return preAuctionView();
        throw e;
      }
    },
    refetchInterval: 15000,
    staleTime: 10_000,
    placeholderData: keepPreviousData,
  });
  const squadsQ = useQuery({
    queryKey: ['public-squads', code],
    queryFn: () => api<PublicSquadView[]>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/squads`),
    refetchInterval: 15000,
    staleTime: 30_000,
    placeholderData: keepPreviousData,
  });
  const [selectedTeam, setSelectedTeam] = useState<string | null>(null);
  const data = query.data;
  const error = query.error
    ? (query.error instanceof ApiError ? query.error.message : 'Lost connection to the server. Retrying…')
    : null;

  const enc = encodeURIComponent(code ?? '');
  if (!data && error) {
    return (
      <div className="alert error" role="alert">{error}</div>
    );
  }
  if (!data) return <p className="muted">Loading auction…</p>;
  if (data.status === 'NOT_STARTED') {
    return (
      <div className="card lot-stage broadcast-stage">
        <span className="broadcast-pill neutral" style={{ marginBottom: '0.6rem' }}>Standby</span>
        <h1 style={{ margin: '0.2rem 0' }}>Auction has not started</h1>
        <p className="muted" style={{ margin: 0 }}>The organizer will open the auction once the player pool is ready.</p>
      </div>
    );
  }
  if (data.status === 'FINISHED') {
    return (
      <div className="card lot-stage broadcast-stage">
        <span className="broadcast-pill gold" style={{ marginBottom: '0.6rem' }}>Complete</span>
        <h1 style={{ margin: '0.2rem 0' }}>Auction finished</h1>
        <p className="muted" style={{ margin: '0 0 1rem' }}>All teams have completed their squads.</p>
        <Link className="button" to={`/v/${enc}/squads`}>View final squads →</Link>
      </div>
    );
  }
  const lot = data.lot;
  const setProgress = data.setProgress;
  const pct = setProgress && setProgress.total > 0
    ? Math.round(((setProgress.total - setProgress.left) / setProgress.total) * 100)
    : 0;
  const leadingTeamName = lot?.highestBid?.teamName ?? null;

  return (
    <div className="auction-shell">
      <div className="broadcast-kicker">
        <span className="broadcast-pill">
          <span className="live-pulse" aria-hidden />
          Live Auction{error && ` · ${error}`}
        </span>
        <span className="muted" style={{ fontSize: '0.9rem', fontWeight: 600 }}>
          Round {data.round}{setProgress && ` · ${setProgress.left} of ${setProgress.total} left`}
        </span>
      </div>

      {setProgress && (
        <div className="progress-track" aria-hidden>
          <div className="progress-fill" style={{ width: `${pct}%` }} />
        </div>
      )}

      {lot ? (
        <div className="card lot-stage broadcast-stage">
          {lot.photoUrl
            ? <img src={lot.photoUrl} alt="" className="lot-photo sm" />
            : <div className="lot-photo placeholder sm" aria-hidden>{lot.name.charAt(0).toUpperCase()}</div>}
          <h2 className="lot-name" style={{ fontSize: '1.7rem', margin: '0.25rem 0 0.5rem' }}>{lot.name}</h2>
          <div className="lot-pills">
            <span className="role-pill">{ROLE_LABEL[lot.role] ?? lot.role}</span>
            {lot.priceGroup && <span className="role-pill">{lot.priceGroup}</span>}
            <span className="role-pill opening">Opening {lot.openingPrice}</span>
          </div>

          <div className={`bid-ticker${lot.highestBid ? '' : ' empty'}`}>
            <div className="bid-ticker-label">{lot.highestBid ? 'Current Highest Bid' : 'Awaiting Opening Bid'}</div>
            {lot.highestBid ? (
              <>
                <p className="bid-amount" style={{ fontSize: '2.3rem' }}>{lot.highestBid.amount}<span className="unit">pts</span></p>
                <p className="bid-team">{lot.highestBid.teamName}</p>
              </>
            ) : (
              <p className="bid-amount no-bid">No bid yet</p>
            )}
          </div>

          {data.lastBids.length > 0 && (
            <div className="bid-feed">
              <div className="bid-feed-title">Recent Bids</div>
              <ul className="teamlist">
                {data.lastBids.map((b, i) => (
                  <li key={i}>
                    <span className="flex-1">{b.teamName}</span>
                    <span className="bid-feed-pts">{b.amount} pts</span>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      ) : (
        <div className="card lot-stage broadcast-stage">
          <span className="broadcast-pill neutral" style={{ marginBottom: '0.5rem' }}>Standby</span>
          <p className="muted" style={{ margin: 0 }}>Between players.</p>
        </div>
      )}

      <div>
        <h2 style={{ marginTop: '0.4rem' }}>Teams &amp; purchased players</h2>
        <p className="muted" style={{ marginTop: 0, fontSize: '0.85rem' }}>Tap any team card to see its purchased players and buy prices.</p>
        <div className="purse-strip broadcast-strip">
          {data.teams.map((t) => {
            const isLeading = leadingTeamName === t.name;
            const isSelected = (selectedTeam ?? data.teams[0]?.name) === t.name;
            const fillPct = t.squadSize > 0 ? Math.min(100, Math.round((t.filled / t.squadSize) * 100)) : 0;
            return (
              <button
                key={t.name}
                type="button"
                aria-pressed={isSelected}
                onClick={() => setSelectedTeam(t.name)}
                className={`purse-card broadcast-purse${isLeading ? ' leading' : ''}`}
                style={{
                  textAlign: 'left',
                  cursor: 'pointer',
                  outline: isSelected ? '2px solid var(--emerald, #10b981)' : undefined,
                }}
              >
                <div className="row" style={{ gap: '0.5rem' }}>
                  {t.logoUrl ? <img src={t.logoUrl} alt="" width={32} height={32} className="badge sm" />
                             : <span className="badge sm" aria-hidden>{t.name.charAt(0).toUpperCase()}</span>}
                  <div className="name">{t.name}</div>
                </div>
                <div className="pts">{t.pointsLeft.toLocaleString('en-IN')} pts</div>
                <div className="muted" style={{ fontSize: '0.8rem' }}>{t.filled}/{t.squadSize} players</div>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.2rem', marginTop: '0.25rem' }}>
                  {(['BATSMAN', 'BOWLER', 'ALL_ROUNDER'] as const).map((r) => {
                    const c = t.roleCounts[r] ?? 0;
                    const lim = t.roleLimits[r];
                    return (
                      <span key={r} className="muted" style={{ fontSize: '0.68rem', fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>
                        {SHORT_ROLE[r]} {c}/{lim ? lim.min : '–'}
                      </span>
                    );
                  })}
                </div>
                <div className="purse-meter" aria-hidden>
                  <div className="purse-meter-fill" style={{ width: `${fillPct}%` }} />
                </div>
              </button>
            );
          })}
        </div>

        {(() => {
          const teamName = selectedTeam ?? data.teams[0]?.name;
          const sq = (squadsQ.data ?? []).find((s) => s.teamName === teamName);
          const activeMembers = (sq?.members ?? []).filter((m) => m.status === 'ACTIVE');
          if (!teamName) return null;
          return (
            <div className="card" style={{ marginTop: '0.75rem' }}>
              <div className="row spread" style={{ marginBottom: '0.5rem' }}>
                <strong>{teamName} — Purchased players</strong>
                <span className="status-pill ok">{activeMembers.length} bought</span>
              </div>
              {activeMembers.length === 0 ? (
                <p className="muted" style={{ margin: 0, fontSize: '0.9rem' }}>No players purchased yet.</p>
              ) : (
                <ul className="teamlist">
                  {activeMembers.map((m, i) => (
                    <li key={`${m.name}-${i}`} style={{ padding: '0.45rem 0.6rem' }}>
                      <span className="flex-1" style={{ fontWeight: 600 }}>{m.name}</span>
                      <span className="role-pill" style={{ marginRight: '0.4rem' }}>{ROLE_LABEL[m.role] ?? m.role}</span>
                      <span className="mono-num" style={{ color: 'var(--emerald, #10b981)', fontWeight: 700 }}>
                        {m.price.toLocaleString('en-IN')} pts
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          );
        })()}
      </div>
    </div>
  );
}
