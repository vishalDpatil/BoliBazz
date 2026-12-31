import type { Applicant } from '../../api';

export const STATUSES = ['SUBMITTED', 'PAYMENT_VERIFIED', 'APPROVED', 'REJECTED', 'RELEASED', 'WITHDRAWN'] as const;

export const STATUS_LABEL: Record<string, string> = {
  SUBMITTED: 'Submitted',
  PAYMENT_VERIFIED: 'Payment verified',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  RELEASED: 'Released',
  WITHDRAWN: 'Withdrawn',
};

export function eligibleRoles(a: Pick<Applicant, 'declaredBatting' | 'declaredBowling'>): string[] {
  if (a.declaredBatting && a.declaredBowling) return ['BATSMAN', 'BOWLER', 'ALL_ROUNDER'];
  if (a.declaredBatting) return ['BATSMAN'];
  if (a.declaredBowling) return ['BOWLER'];
  return ['FIELDER'];
}
