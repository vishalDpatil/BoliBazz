import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError, type PublicAuctionView, type PublicCaptainDraw, type PublicSquadView } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { isAuctionNotStarted, preAuctionView } from './shared';
import { PlayerHeroCard } from './PlayerHeroCard';
import './auction.css';

const SHORT_ROLE: Record<string, string> = { BATSMAN: 'Bat', BOWLER: 'Bowl', ALL_ROUNDER: 'AR', FIELDER: 'Fld' };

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
  });
  const squadsQ = useQuery({
    queryKey: ['public-squads', code],
    queryFn: () => api<PublicSquadView[]>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/squads`),
    refetchInterval: 15000,
    staleTime: 30_000,
  });
  const drawQ = useQuery({
    queryKey: ['public-captain-draw', code],
    queryFn: () => api<PublicCaptainDraw>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/captain-draw`),
    refetchInterval: 4000,
    staleTime: 2_000,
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
    const draw = drawQ.data;
    if (draw && (draw.stage !== 'SETUP' || draw.saved.length > 0)) {
      return (
        <div className="card lot-stage broadcast-stage">
          <span className="broadcast-pill gold" style={{ marginBottom: '0.6rem' }}>
            {draw.stage === 'COMPLETE' ? 'Teams & Captains Ready' : 'Chitthi Draw Live'}
          </span>
          <h1 style={{ margin: '0.2rem 0 0.75rem' }}>
            {draw.stage === 'COMPLETE' ? 'Team, Owner & Captain Registry' : `Selecting ${draw.stage.toLowerCase()}`}
          </h1>
          {draw.current && (
            <div className="draw-reveal" aria-live="polite" style={{ marginBottom: '0.9rem' }}>
              <div className="row" style={{ justifyContent: 'center', gap: '0.6rem', flexWrap: 'wrap' }}>
                {draw.current.ownerPhotoUrl && <img src={draw.current.ownerPhotoUrl} alt="" style={{ width: 52, height: 52, borderRadius: '50%', objectFit: 'cover' }} />}
                {draw.current.captainPhotoUrl && <img src={draw.current.captainPhotoUrl} alt="" style={{ width: 52, height: 52, borderRadius: '50%', objectFit: 'cover' }} />}
              </div>
              <strong>{draw.current.captainName ?? draw.current.teamName ?? draw.current.owner}</strong>
              <small>{[draw.current.teamName, draw.current.owner, draw.current.captainName].filter(Boolean).join(' · ')}</small>
            </div>
          )}
          {draw.saved.length > 0 && (
            <ul className="teamlist" style={{ width: '100%', textAlign: 'left', margin: 0 }}>
              {draw.saved.map((p, i) => (
                <li key={i} className="row" style={{ gap: '0.6rem', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap' }}>
                  <div className="row" style={{ gap: '0.5rem', alignItems: 'center' }}>
                    {p.ownerPhotoUrl && <img src={p.ownerPhotoUrl} alt="" style={{ width: 32, height: 32, borderRadius: '50%', objectFit: 'cover' }} />}
                    <strong>{p.teamName ?? 'Team'}</strong>
                  </div>
                  <span className="muted" style={{ fontSize: '0.9rem' }}>
                    Owner: {p.owner} · Capt: {p.captainName ?? '—'}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>
      );
    }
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
        <span className={`broadcast-pill${data.status === 'PAUSED' ? ' gold' : ''}`}>
          <span className="live-pulse" aria-hidden />
          {data.status === 'PAUSED' ? 'Auction Paused' : 'Live Auction'}{error && ` · ${error}`}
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
        <PlayerHeroCard
          name={lot.name}
          photoUrl={lot.photoUrl}
          role={lot.role}
          priceGroup={lot.priceGroup}
          openingPrice={lot.openingPrice}
          hideDetails
          highestBid={lot.highestBid ? {
            teamName: lot.highestBid.teamName,
            amount: lot.highestBid.amount,
            logoUrl: data.teams.find((t) => t.name === lot.highestBid?.teamName)?.logoUrl ?? null,
          } : null}
          bidHistory={data.lastBids.map((b, i) => ({
            key: `${b.teamName}-${b.amount}-${i}`,
            teamName: b.teamName,
            logoUrl: data.teams.find((t) => t.name === b.teamName)?.logoUrl ?? null,
            amount: b.amount,
          }))}
        />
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
                <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'flex-start', gap: '0.35rem' }}>
                  {t.logoUrl ? <img src={t.logoUrl} alt="" width={32} height={32} className="badge sm" />
                             : <span className="badge sm" aria-hidden>{t.name.charAt(0).toUpperCase()}</span>}
                  <div className="name">{t.name}</div>
                </div>
                <div className="pts">{t.pointsLeft.toLocaleString('en-IN')} pts</div>
                <div className="muted" style={{ fontSize: '0.8rem' }}>{t.filled}/{t.squadSize} players</div>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.2rem', marginTop: '0.25rem' }}>
                  {(['BATSMAN', 'BOWLER', 'ALL_ROUNDER', 'FIELDER'] as const).map((r) => {
                    const c = t.roleCounts[r] ?? 0;
                    const lim = t.roleLimits[r];
                    return (
                      <span key={r} className="muted" style={{ fontSize: '0.68rem', fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>
                        {SHORT_ROLE[r]} {lim && lim.min > 0 ? `${c}/${lim.min}` : c}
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
                    <li key={`${m.name}-${i}`} style={{ padding: '0.45rem 0.6rem', display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
                      {m.photoUrl ? (
                        <img
                          src={m.photoUrl}
                          alt={m.name}
                          width={34}
                          height={34}
                          style={{ width: 34, height: 34, borderRadius: '50%', objectFit: 'cover', flexShrink: 0, border: '1px solid var(--line)' }}
                        />
                      ) : (
                        <span
                          className="badge sm"
                          aria-hidden
                          style={{ width: 34, height: 34, borderRadius: '50%', flexShrink: 0 }}
                        >
                          {m.name.charAt(0).toUpperCase()}
                        </span>
                      )}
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
