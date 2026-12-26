import { describe, expect, it } from 'vitest';
import { bannerText, isAuctionNotStarted, preAuctionView, setProgressText } from './shared';
import { ApiError } from '../../api';

describe('big screen text', () => {
  it('BUG_VIEW_001_preAuction404BecomesStandbyView', () => {
    const view = preAuctionView();
    expect(view.status).toBe('NOT_STARTED');
    expect(view.teams).toEqual([]);
    expect(isAuctionNotStarted(new ApiError(404, 'AUCTION_NOT_FOUND', "The auction hasn't started yet."))).toBe(true);
  });
  it('AC_DSP_01_setProgressText', () => {
    expect(setProgressText(1, { role: 'BOWLER', left: 9, total: 16 })).toBe('Round 1 · Bowlers · 9 of 16 left');
  });
  it('AC_DSP_02_soldAndUndoBanners', () => {
    expect(bannerText({ type: 'SOLD', teamName: 'Kings', amount: 950 })).toBe('Sold – Kings – 950');
    expect(bannerText({ type: 'BID_UNDONE', teamName: 'Kings', amount: 950 })).toBe('Bid undone');
  });
  it('AC_DSP_04_automaticSaleBanner', () => {
    expect(bannerText({ type: 'AUTOMATIC_SALE', teamName: 'Titans', amount: 500 })).toBe('Automatic sale – Titans – 500');
  });
  it('covers remaining setProgressText and bannerText variants', () => {
    expect(setProgressText(2, null)).toBe('Round 2');
    expect(setProgressText(1, { role: null, left: 2, total: 4 })).toBe('Round 1 · Set · 2 of 4 left');
    expect(setProgressText(1, { role: 'CUSTOM', left: 1, total: 3 })).toBe('Round 1 · CUSTOM · 1 of 3 left');
    expect(bannerText({ type: 'UNSOLD', applicantName: 'Smith' })).toBe('Unsold – Smith');
    expect(bannerText({ type: 'TOPUP', teamName: 'Kings' })).toBe('Top-up activated – Kings');
    expect(bannerText({ type: 'AUCTION_STARTED' })).toBe('Auction started');
    expect(bannerText({ type: 'OTHER' })).toBe('OTHER');
  });
});
