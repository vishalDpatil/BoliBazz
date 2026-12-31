import type { ReactNode } from 'react';
import { TeamBadge } from '../../shared/ui/components';
import { ROLE_LABEL } from './shared';

export interface HeroBidEntry {
  key: string;
  teamName: string;
  logoUrl?: string | null;
  amount: number;
  createdAt?: string | null;
}

export interface PlayerHeroCardProps {
  name: string;
  photoUrl?: string | null;
  role: string;
  priceGroup?: string | null;
  openingPrice: number;
  highestBid?: { teamName: string; amount: number; logoUrl?: string | null } | null;
  nextValidBid?: number | null;
  bidHistory?: HeroBidEntry[];
  bigScreen?: boolean;
  /** Hide the redundant Player Details sidebar card (e.g. on public viewer screen). */
  hideDetails?: boolean;
  /** Optional sidebar action card (e.g. Unsold Player callout on organizer screen). */
  sidebarSlot?: ReactNode;
}

function formatBidTime(iso?: string | null): string | null {
  if (!iso) return null;
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return null;
  return d.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' });
}

/**
 * Shared prominent player auction hero card (aligned to C-78 mock):
 * - Left: Current Player pill, role badge, large player name, base price.
 * - Right of hero: large prominent player photo (240x260, 300x320 on Big Screen).
 * - Below hero: dark Current Bid bar and Bid History list.
 * - Sidebar: Player Details (real stored fields only) + optional action slot.
 */
export function PlayerHeroCard({
  name,
  photoUrl,
  role,
  priceGroup,
  openingPrice,
  highestBid,
  nextValidBid,
  bidHistory = [],
  bigScreen = false,
  hideDetails = false,
  sidebarSlot,
}: PlayerHeroCardProps) {
  const roleLabel = ROLE_LABEL[role] ?? role;
  const showSidebar = !hideDetails || Boolean(sidebarSlot);

  return (
    <div className="auction-shell">
      <div
        className={`auction-hero-layout${bigScreen ? ' big-screen-hero' : ''}`}
        style={showSidebar ? undefined : { gridTemplateColumns: '1fr' }}
      >
        <div className="auction-hero-main">
          <div className="player-hero-card">
            <div className="player-hero-info">
              <span className="player-hero-tag">Current Player</span>
              <div className="player-hero-pills">
                <span className="role-pill">{roleLabel}</span>
                {priceGroup && <span className="role-pill">{priceGroup}</span>}
              </div>
              {bigScreen
                ? <h1 className="player-hero-name">{name}</h1>
                : <h2 className="player-hero-name">{name}</h2>}
              <div className="player-hero-base">
                <span className="player-hero-base-label">Base Price</span>
                <span className="player-hero-base-amount">{openingPrice.toLocaleString('en-IN')} <span style={{ fontSize: '0.5em' }}>pts</span></span>
              </div>
            </div>
            <div className="player-hero-photo-wrap">
              {photoUrl ? (
                <img src={photoUrl} alt={name} className="player-hero-photo" />
              ) : (
                <div className="player-hero-photo placeholder" aria-hidden>
                  {name.charAt(0).toUpperCase()}
                </div>
              )}
            </div>
          </div>

          <div className={`current-bid-bar${highestBid ? '' : ' empty'}`}>
            <div className="current-bid-left">
              <span className="current-bid-label">{highestBid ? 'Current Bid' : 'Awaiting Opening Bid'}</span>
              {highestBid ? (
                <span className="current-bid-amount">
                  {highestBid.amount.toLocaleString('en-IN')}<span className="unit" style={{ fontSize: '0.45em', marginLeft: '0.2rem' }}>pts</span>
                </span>
              ) : (
                <span className="current-bid-amount no-bid">
                  {bigScreen ? `Opening at ${openingPrice.toLocaleString('en-IN')}` : 'No bid yet'}
                </span>
              )}
            </div>
            {highestBid && (
              <>
                <span className="current-bid-divider" aria-hidden />
                <div className="current-bid-right">
                  <span className="current-bid-by">By</span>
                  <TeamBadge
                    shortCode={highestBid.teamName.slice(0, 3).toUpperCase()}
                    logoUrl={highestBid.logoUrl ?? null}
                    size="sm"
                  />
                  <span className="current-bid-team">{highestBid.teamName}</span>
                </div>
                <span className="highest-bid-pill">▲ Highest Bid</span>
              </>
            )}
          </div>

          {bidHistory.length > 0 && (
            <div className="bid-history-card">
              <div className="bid-history-title">Bid History</div>
              <ul className="bid-history-list">
                {bidHistory.map((b, i) => {
                  const timeStr = formatBidTime(b.createdAt);
                  return (
                    <li key={b.key} className={`bid-history-row${i === 0 ? ' top' : ''}`}>
                      <span className="bid-history-pts">{b.amount.toLocaleString('en-IN')} pts</span>
                      <TeamBadge
                        shortCode={b.teamName.slice(0, 3).toUpperCase()}
                        logoUrl={b.logoUrl ?? null}
                        size="sm"
                      />
                      <span className="bid-history-team">{b.teamName}</span>
                      {timeStr && <span className="bid-history-time">{timeStr}</span>}
                    </li>
                  );
                })}
              </ul>
            </div>
          )}
        </div>

        {showSidebar && (
          <aside className="auction-hero-side">
            {!hideDetails && (
              <div className="player-details-card">
                <h3>Player Details</h3>
                <dl className="player-details-list">
                  <div className="player-details-row">
                    <dt>Category</dt>
                    <dd>{roleLabel}</dd>
                  </div>
                  <div className="player-details-row">
                    <dt>Base Price</dt>
                    <dd className="mono-num">{openingPrice.toLocaleString('en-IN')} pts</dd>
                  </div>
                  {priceGroup && (
                    <div className="player-details-row">
                      <dt>Price Group</dt>
                      <dd>{priceGroup}</dd>
                    </div>
                  )}
                  {nextValidBid != null && (
                    <div className="player-details-row">
                      <dt>Next Bid</dt>
                      <dd className="mono-num" style={{ color: 'var(--gold, #fbbf24)' }}>
                        {nextValidBid.toLocaleString('en-IN')} pts
                      </dd>
                    </div>
                  )}
                </dl>
              </div>
            )}

            {sidebarSlot}
          </aside>
        )}
      </div>

      <div className="category-rule-tip" role="note">
        Each team can buy only 1 player from each category and base price combination.
      </div>
    </div>
  );
}
