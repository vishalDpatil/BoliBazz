import { useEffect, useRef, useState } from 'react';
import { ApiError, type PublicAuctionView } from '../../api';

/** Shared bits for the module-3 screens (S18-S23), LLD §B.6. */

export const ROLE_LABEL: Record<string, string> = { BATSMAN: 'Batsman', BOWLER: 'Bowler', ALL_ROUNDER: 'All-rounder', FIELDER: 'Fielder' };

export const EVENT_LABEL: Record<string, string> = {
  AUCTION_STARTED: 'Auction started', SET_DRAWN: 'Set drawn', PLAYER_DRAWN: 'Player drawn', BID: 'Bid',
  BID_BLOCKED: 'Bid blocked', BID_UNDONE: 'Bid undone', SOLD: 'Sold', UNSOLD: 'Unsold', PENDING: 'Pending',
  AUTOMATIC_SALE: 'Automatic sale', RANDOM_DRAW: 'Random draw', TOPUP: 'Top-up', ROUND_2_STARTED: 'Round 2 started',
  AUCTION_FINISHED: 'Auction finished', AUCTION_PAUSED: 'Auction paused', AUCTION_RESUMED: 'Auction resumed',
  AUCTION_RESET: 'Auction reset', PLAYER_WITHDRAWN: 'Player withdrawn', REPLACEMENT: 'Replacement',
};

/** Banner-worthy public event types for the big screen (BR-DSP-02). */
export const BANNER_TYPES = new Set(['SOLD', 'UNSOLD', 'AUTOMATIC_SALE', 'BID_UNDONE', 'TOPUP']);

/**
 * The API deliberately returns 404 before an auction has been started. Public screens still need a
 * useful, non-loading state for that normal tournament lifecycle stage.
 */
export function preAuctionView(): PublicAuctionView {
  return {
    status: 'NOT_STARTED',
    round: 0,
    // The generated OpenAPI type currently models these as required even though the live API uses
    // null before a lot/set exists. They are never rendered while status is NOT_STARTED.
    setProgress: { role: '', left: 0, total: 0 },
    lot: { name: '', photoUrl: '', role: '', priceGroup: '', openingPrice: 0, highestBid: { teamName: '', amount: 0 } },
    lastBids: [],
    teams: [],
    events: [],
    latestSeq: 0,
  };
}

export function isAuctionNotStarted(error: unknown): boolean {
  return error instanceof ApiError && error.status === 404 && error.code === 'AUCTION_NOT_FOUND';
}

/** Short tile reason for `AuctionTeamView.blockedCode` (BR-AUC-04/AC-AUC-05), for the "tap a team" screen. */
export const BLOCKED_LABEL: Record<string, string> = {
  TEAM_FULL: 'Squad full',
  ROLE_MAXIMUM: 'Role limit reached',
  CATEGORY_PRICE_TAKEN: 'Category & base price taken',
  PURSE_EXCEEDED: 'Insufficient purse',
};

/**
 * Polls a GET endpoint every `intervalMs` using `afterSeq` for incremental fetches (LLD §B.5, P-41: polling
 * now, upgrade to SSE later). `data` is the latest snapshot; `newEvents` is only the events that arrived on
 * the most recent tick (seq > the previous afterSeq), for one-shot banners. Used by the public/viewer screens
 * only (S22, S23); organizer screens refresh on action instead.
 */
export function usePolling<T extends { latestSeq: number; events?: E[] }, E>(
  fetcher: (afterSeq: number) => Promise<T>, intervalMs = 2000, fallback?: () => T,
) {
  const [data, setData] = useState<T | null>(null);
  const [newEvents, setNewEvents] = useState<E[]>([]);
  const [error, setError] = useState<string | null>(null);
  const seqRef = useRef<number | null>(null);

  useEffect(() => {
    let cancelled = false;
    let fetching = false;
    async function tick() {
      if (fetching) return;
      fetching = true;
      try {
        const previousSeq = seqRef.current;
        const r = await fetcher(previousSeq ?? 0);
        if (cancelled) return;
        seqRef.current = r.latestSeq;
        setError(null);
        setData(r);
        setNewEvents(previousSeq === null ? [] : (r.events ?? []));
      } catch (e) {
        if (!cancelled && fallback && isAuctionNotStarted(e)) {
          seqRef.current = 0;
          setError(null);
          setData(fallback());
          setNewEvents([]);
        } else if (!cancelled) {
          setError('Lost connection to the server. Retrying…');
        }
      } finally {
        fetching = false;
      }
    }
    tick();
    const id = setInterval(tick, intervalMs);
    return () => { cancelled = true; clearInterval(id); };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return { data, newEvents, error };
}

const ROLE_PLURAL: Record<string, string> = { BATSMAN: 'Batsmen', BOWLER: 'Bowlers', ALL_ROUNDER: 'All-rounders', FIELDER: 'Fielders' };

/** AC-DSP-01: "Round 1 · Bowlers · 9 of 16 left". */
export function setProgressText(round: number, sp?: { role?: string | null; left: number; total: number } | null): string {
  if (!sp) return `Round ${round}`;
  return `Round ${round} · ${sp.role ? (ROLE_PLURAL[sp.role] ?? sp.role) : 'Set'} · ${sp.left} of ${sp.total} left`;
}

/** AC-DSP-02/04: banner text, e.g. "Sold – Kings – 950", "Automatic sale – Titans – 500", "Bid undone". */
export function bannerText(e: { type: string; teamName?: string | null; applicantName?: string | null; amount?: number | null }): string {
  const parts = (label: string, ...rest: (string | number | null | undefined)[]) =>
    [label, ...rest.filter((x) => x !== null && x !== undefined && x !== '')].join(' – ');
  switch (e.type) {
    case 'SOLD': return parts('Sold', e.teamName, e.amount);
    case 'AUTOMATIC_SALE': return parts('Automatic sale', e.teamName, e.amount);
    case 'BID_UNDONE': return 'Bid undone';
    case 'UNSOLD': return parts('Unsold', e.applicantName);
    case 'TOPUP': return parts('Top-up activated', e.teamName);
    default: return EVENT_LABEL[e.type] ?? e.type;
  }
}
