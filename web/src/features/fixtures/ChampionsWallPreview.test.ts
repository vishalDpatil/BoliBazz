import { describe, expect, it } from 'vitest';
import { championsWallPreviewMatch } from './ChampionsWallPreviewData';

describe('Champions Wall preview', () => {
  it('shows an official final with a winner', () => {
    expect(championsWallPreviewMatch.slotLabel).toBe('Final');
    expect(championsWallPreviewMatch.status).toBe('OFFICIAL');
    expect(championsWallPreviewMatch.winnerTeam?.name).toBe('Rising Stars');
  });
});
