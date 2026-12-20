import { describe, expect, it } from 'vitest';
import { inningsLabel, oversDisplay } from './shared';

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
    expect(inningsLabel(null)).toBeNull();
  });
});
