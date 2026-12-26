import { describe, expect, it } from 'vitest';
import { chaseSummary, inningsLabel, nextOverNumber, oversDisplay } from './shared';

describe('scoring shared helpers', () => {
  it('formats legal balls as cricket overs', () => {
    expect(oversDisplay(0)).toBe('0.0');
    expect(oversDisplay(5)).toBe('0.5');
    expect(oversDisplay(6)).toBe('1.0');
    expect(oversDisplay(14)).toBe('2.2');
  });

  it('formats innings labels including Super Overs', () => {
    expect(inningsLabel('1')).toBe('Innings 1');
    expect(inningsLabel('2')).toBe('Innings 2');
    expect(inningsLabel('SO2')).toBe('Super Over 2 (1st)');
    expect(inningsLabel('SO2B')).toBe('Super Over 2 (2nd)');
    expect(inningsLabel('3')).toBe('Innings 3');
    expect(inningsLabel(null)).toBeNull();
  });

  it('computes nextOverNumber and chaseSummary branches', () => {
    expect(nextOverNumber([])).toBe(1);
    expect(nextOverNumber([{ overNumber: 1, ballInOver: 6, isLegal: true }])).toBe(2);
    expect(nextOverNumber([{ overNumber: 1, ballInOver: 5, isLegal: true }])).toBe(1);
    expect(chaseSummary(null, { runs: 0, legalBalls: 0 }, 5)).toBeNull();
    expect(chaseSummary(10, { runs: 10, legalBalls: 5 }, 5)?.reached).toBe(true);
    expect(chaseSummary(10, { runs: 9, legalBalls: 29 }, 5)?.text).toContain('Need 1 run in 1 ball');
    expect(chaseSummary(10, { runs: 5, legalBalls: 6 }, 1, 'SO1B')?.ballsRemaining).toBe(0);
  });
});
