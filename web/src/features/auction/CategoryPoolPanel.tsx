import { useMemo, useState } from 'react';
import type { SquadView } from '../../api';
import { ROLE_LABEL } from './shared';

export interface PoolApplicant {
  id: string;
  name: string;
  approvedRole: string | null;
  priceGroupId?: string | null;
  photoUrl?: string | null;
}

export interface PoolPriceGroup {
  id: string;
  name: string;
  price: number;
}

export interface SelectedPoolGroup {
  role: string;
  basePrice: number;
  label: string;
}

interface CategoryGroup {
  key: string;
  role: string;
  roleLabel: string;
  basePrice: number;
  players: Array<{
    id: string;
    name: string;
    photoUrl?: string | null;
    soldTo: string | null;
    soldPrice: number | null;
    isUnsold: boolean;
    isLive: boolean;
  }>;
  soldCount: number;
  unsoldCount: number;
}

const ROLE_ORDER: Record<string, number> = { BATSMAN: 0, BOWLER: 1, ALL_ROUNDER: 2, FIELDER: 3 };

/**
 * Tabbed "Players by Category & Base Price" panel (with dedicated Unsold tab) paired with "Important Rules".
 */
export function CategoryPoolPanel({
  applicants,
  priceGroups,
  defaultBasePrice,
  squads,
  unsoldApplicantIds = [],
  liveApplicantId,
  selectedPoolGroup,
  onSelectPoolGroup,
  canDrawNext = false,
  onDrawNext,
}: {
  applicants: PoolApplicant[];
  priceGroups: PoolPriceGroup[];
  defaultBasePrice: number;
  squads: SquadView[];
  unsoldApplicantIds?: string[];
  liveApplicantId?: string | null;
  selectedPoolGroup?: SelectedPoolGroup | null;
  onSelectPoolGroup?: (group: SelectedPoolGroup | null) => void;
  canDrawNext?: boolean;
  onDrawNext?: (group: SelectedPoolGroup) => void;
}) {
  const [selectedKey, setSelectedKey] = useState<string | null>(null);

  const unsoldSet = useMemo(() => new Set(unsoldApplicantIds), [unsoldApplicantIds]);

  const { groups, unsoldPlayers } = useMemo(() => {
    const groupPriceById = new Map<string, number>();
    for (const g of priceGroups) {
      groupPriceById.set(g.id, g.price);
    }

    const soldByApplicant = new Map<string, { teamName: string; price: number }>();
    for (const s of squads) {
      for (const m of s.members) {
        if (m.status === 'ACTIVE') {
          soldByApplicant.set(m.applicantId, { teamName: s.teamName, price: m.price });
        }
      }
    }

    const map = new Map<string, CategoryGroup>();
    const unsoldList: Array<CategoryGroup['players'][number] & { basePrice: number; roleLabel: string }> = [];
    for (const a of applicants) {
      const role = a.approvedRole ?? 'BATSMAN';
      const basePrice = (a.priceGroupId ? groupPriceById.get(a.priceGroupId) : undefined) ?? defaultBasePrice;
      const key = `${role}#${basePrice}`;
      let entry = map.get(key);
      if (!entry) {
        entry = {
          key,
          role,
          roleLabel: ROLE_LABEL[role] ?? role,
          basePrice,
          players: [],
          soldCount: 0,
          unsoldCount: 0,
        };
        map.set(key, entry);
      }
      const sold = soldByApplicant.get(a.id);
      const isUnsold = !sold && unsoldSet.has(a.id);
      if (sold) entry.soldCount += 1;
      if (isUnsold) entry.unsoldCount += 1;
      const playerObj = {
        id: a.id,
        name: a.name,
        photoUrl: a.photoUrl,
        soldTo: sold?.teamName ?? null,
        soldPrice: sold?.price ?? null,
        isUnsold,
        isLive: liveApplicantId === a.id,
      };
      entry.players.push(playerObj);
      if (isUnsold) {
        unsoldList.push({ ...playerObj, basePrice, roleLabel: entry.roleLabel });
      }
    }

    const sortedGroups = Array.from(map.values()).sort((a, b) => {
      const ro = (ROLE_ORDER[a.role] ?? 9) - (ROLE_ORDER[b.role] ?? 9);
      return ro !== 0 ? ro : a.basePrice - b.basePrice;
    });
    return { groups: sortedGroups, unsoldPlayers: unsoldList };
  }, [applicants, priceGroups, defaultBasePrice, squads, unsoldSet, liveApplicantId]);

  if (groups.length === 0) return null;

  const showUnsoldTab = selectedKey === '__UNSOLD__';
  const activeGroup = showUnsoldTab
    ? null
    : (groups.find((g) => g.key === selectedKey)
      ?? (selectedPoolGroup ? groups.find((g) => g.role === selectedPoolGroup.role && g.basePrice === selectedPoolGroup.basePrice) : undefined)
      ?? groups[0]);
  const remainingCount = activeGroup ? Math.max(0, activeGroup.players.length - activeGroup.soldCount - activeGroup.unsoldCount) : 0;
  const activeUnsoldCount = activeGroup ? activeGroup.unsoldCount : 0;
  const drawableCount = remainingCount + activeUnsoldCount;
  const activeLabel = activeGroup ? `${activeGroup.roleLabel} (${activeGroup.basePrice.toLocaleString('en-IN')}\u00A0pts)` : '';
  const activeSelection: SelectedPoolGroup | null = activeGroup
    ? { role: activeGroup.role, basePrice: activeGroup.basePrice, label: `${activeGroup.roleLabel} (${activeGroup.basePrice.toLocaleString('en-IN')} pts)` }
    : null;
  const isDrawingFromActive = !!selectedPoolGroup && !!activeGroup
    && selectedPoolGroup.role === activeGroup.role
    && selectedPoolGroup.basePrice === activeGroup.basePrice;

  return (
    <div className="category-pool-layout">
      <section className="category-pool-card">
        <div className="category-pool-header">
          <div style={{ display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
            <h2>Players by Category &amp; Base Price</h2>
            {isDrawingFromActive && (
              <span className="status-pill ok" style={{ fontSize: '0.72rem' }}>Draw filter active</span>
            )}
          </div>
          <div style={{ display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
            <span className={`status-pill ${showUnsoldTab ? 'bad' : 'ok'}`}>
              {showUnsoldTab
                ? `${unsoldPlayers.length} unsold`
                : activeGroup!.unsoldCount > 0
                  ? `${activeGroup!.soldCount} sold · ${activeGroup!.unsoldCount} unsold · ${remainingCount} left · ${activeGroup!.players.length} total`
                  : `${activeGroup!.soldCount} sold · ${remainingCount} left · ${activeGroup!.players.length} total`}
            </span>
            {canDrawNext && !showUnsoldTab && activeSelection && drawableCount > 0 && onDrawNext && (
              <button
                type="button"
                className="sm"
                onClick={() => onDrawNext(activeSelection)}
              >
                {remainingCount > 0 ? `Draw from ${activeLabel}` : `Restart unsold in ${activeLabel}`}
              </button>
            )}
          </div>
        </div>

        <div className="category-pool-tabs" role="tablist" aria-label="Player category and base price groups">
          {groups.map((g) => {
            const active = !showUnsoldTab && g.key === activeGroup!.key;
            return (
              <button
                key={g.key}
                type="button"
                role="tab"
                aria-selected={active}
                className={`category-pool-tab${active ? ' active' : ''}`}
                onClick={() => {
                  setSelectedKey(g.key);
                  onSelectPoolGroup?.({
                    role: g.role,
                    basePrice: g.basePrice,
                    label: `${g.roleLabel} (${g.basePrice.toLocaleString('en-IN')} pts)`,
                  });
                }}
              >
                <span>{g.roleLabel} ({g.basePrice.toLocaleString('en-IN')}&nbsp;pts)</span>
                <span className="mono-num" style={{ opacity: 0.85, fontSize: '0.75rem' }}>
                  {g.soldCount}/{g.players.length}
                </span>
              </button>
            );
          })}
          <button
            type="button"
            role="tab"
            aria-selected={showUnsoldTab}
            className={`category-pool-tab${showUnsoldTab ? ' active' : ''}`}
            onClick={() => setSelectedKey('__UNSOLD__')}
            style={unsoldPlayers.length > 0 && !showUnsoldTab ? { borderColor: 'rgba(251, 191, 36, 0.5)', color: '#fde68a' } : undefined}
          >
            <span>Unsold</span>
            <span className="mono-num" style={{ opacity: 0.9, fontSize: '0.75rem' }}>
              {unsoldPlayers.length}
            </span>
          </button>
        </div>

        {showUnsoldTab ? (
          unsoldPlayers.length === 0 ? (
            <p className="muted" style={{ margin: '0.5rem 0 0', fontSize: '0.9rem' }}>No unsold players yet.</p>
          ) : (
            <div className="category-pool-grid">
              {unsoldPlayers.map((p) => (
                <div key={p.id} className="category-player-tile live">
                  <span className="category-player-check" style={{ background: '#f59e0b' }} title="Unsold">!</span>
                  {p.photoUrl ? (
                    <img src={p.photoUrl} alt={p.name} className="category-player-thumb" />
                  ) : (
                    <div className="category-player-thumb placeholder" aria-hidden>{p.name.charAt(0).toUpperCase()}</div>
                  )}
                  <span className="category-player-name">{p.name}</span>
                  <span className="category-player-sub">
                    {p.roleLabel} · {p.basePrice.toLocaleString('en-IN')}&nbsp;pts
                  </span>
                </div>
              ))}
            </div>
          )
        ) : (
          <div className="category-pool-grid">
            {activeGroup!.players.map((p) => (
              <div
                key={p.id}
                className={`category-player-tile${p.soldTo ? ' sold' : p.isLive ? ' live' : p.isUnsold ? ' live' : ''}`}
              >
                {p.soldTo && <span className="category-player-check" title={`Sold to ${p.soldTo}`}>✓</span>}
                {!p.soldTo && p.isUnsold && (
                  <span className="category-player-check" style={{ background: '#f59e0b' }} title="Unsold">!</span>
                )}
                {p.photoUrl ? (
                  <img src={p.photoUrl} alt={p.name} className="category-player-thumb" />
                ) : (
                  <div className="category-player-thumb placeholder" aria-hidden>{p.name.charAt(0).toUpperCase()}</div>
                )}
                <span className="category-player-name">{p.name}</span>
                <span className="category-player-sub">
                  {p.soldTo
                    ? <>{p.soldTo} · <span style={{ whiteSpace: 'nowrap' }}>{(p.soldPrice ?? activeGroup!.basePrice).toLocaleString('en-IN')}&nbsp;pts</span></>
                    : p.isLive
                      ? 'On the block'
                      : p.isUnsold
                        ? 'Unsold (Round 2)'
                        : `${activeGroup!.basePrice.toLocaleString('en-IN')}\u00A0pts`}
                </span>
              </div>
            ))}
          </div>
        )}
      </section>

      <details className="important-rules-card">
        <summary>Important Rules</summary>
        <ul>
          <li>Each team can buy only <strong>1 player</strong> from each category and base price combination.</li>
          <li>Once a player is marked as <strong>Unsold</strong>, you can proceed to the next player.</li>
          <li>Unsold players from Round 1 return in Round 2; any remaining players go to the final valid allocation.</li>
        </ul>
      </details>
    </div>
  );
}
