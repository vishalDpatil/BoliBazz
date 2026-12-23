import type { RuleValue, Rules } from '../../api';

export type RuleKey = keyof Rules;

export type FieldDef =
  | { key: RuleKey; label: string; kind: 'int'; min?: number; max?: number; hint?: string }
  | { key: RuleKey; label: string; kind: 'select'; options: [string, string][] }
  | { key: RuleKey; label: string; kind: 'bool' }
  | { key: RuleKey; label: string; kind: 'pattern' };

export interface Section {
  title: string;
  fields: FieldDef[];
  show?: (r: Rules) => boolean;
}

export function getRuleValue(rules: Rules, key: RuleKey): RuleValue {
  return rules[key] as RuleValue;
}

export const SECTIONS: Section[] = [
  {
    title: 'Format',
    fields: [
      { key: 'format', label: 'Format', kind: 'select', options: [['LEAGUE', 'League'], ['KNOCKOUT', 'Knockout'], ['LEAGUE_PLAYOFFS', 'League plus playoffs']] },
      { key: 'roundRobin', label: 'League rounds', kind: 'select', options: [['SINGLE', 'Single round-robin'], ['DOUBLE', 'Double round-robin']] },
      { key: 'playoffFormat', label: 'Playoffs', kind: 'select', options: [['TOP4', 'Top-4 semi-finals'], ['IPL', 'IPL style (4 matches)'], ['TOP2', 'Top-2 final']] },
    ],
  },
  {
    title: 'Teams and squads',
    fields: [
      { key: 'teamCount', label: 'Number of teams', kind: 'int', min: 2, max: 32 },
      { key: 'squadSize', label: 'Players per squad', kind: 'int', min: 2, max: 25 },
      { key: 'playingSide', label: 'Players per side in a match', kind: 'int', min: 2, max: 25 },
      { key: 'batMin', label: 'Batsmen: minimum', kind: 'int', min: 0 },
      { key: 'batMax', label: 'Batsmen: maximum', kind: 'int', min: 0 },
      { key: 'bowlMin', label: 'Bowlers: minimum', kind: 'int', min: 0 },
      { key: 'bowlMax', label: 'Bowlers: maximum', kind: 'int', min: 0 },
      { key: 'arMin', label: 'All-rounders: minimum', kind: 'int', min: 0 },
      { key: 'arMax', label: 'All-rounders: maximum', kind: 'int', min: 0 },
    ],
  },
  {
    title: 'Auction (virtual points)',
    fields: [
      { key: 'purse', label: 'Starting purse per team', kind: 'int', min: 1 },
      { key: 'basePrice', label: 'Base price per player', kind: 'int', min: 1 },
      { key: 'minIncrement', label: 'Minimum bid increment', kind: 'int', min: 1 },
    ],
  },
  {
    title: 'Paid purse top-ups',
    fields: [
      { key: 'topupMax', label: 'Maximum activations (0 = off)', kind: 'int', min: 0, max: 100 },
      { key: 'topupPoints', label: 'Points added to every team', kind: 'int', min: 0 },
      { key: 'topupFeeInr', label: 'Cash fee per activation (₹)', kind: 'int', min: 0 },
    ],
  },
  {
    title: 'Match rules',
    fields: [
      { key: 'oversPerSide', label: 'Overs per side', kind: 'int', min: 1, max: 50 },
      { key: 'bowlingPatternType', label: 'Bowling', kind: 'select', options: [['FRESH_EVERY_OVER', 'Fresh bowler every over'], ['CUSTOM', 'Custom pattern']] },
      { key: 'bowlingPattern', label: 'Custom pattern (overs per bowler, e.g. 2-1-1)', kind: 'pattern' },
      { key: 'lastBatterPlaysAlone', label: 'Last batter plays alone', kind: 'bool' },
      { key: 'soloRunCounting', label: 'Solo batter runs', kind: 'select', options: [['ALL', 'Count every completed run'], ['PAIRS_ONLY', 'Completed pairs only']] },
      { key: 'freeHit', label: 'Free hit after a no-ball', kind: 'bool' },
      { key: 'tiePolicy', label: 'Ties', kind: 'select', options: [['LEAGUE_POINT_KNOCKOUT_SUPER_OVER', 'League: 1 point each; knockout: Super Over'], ['SUPER_OVER_ALWAYS', 'Super Over for every tie']] },
      { key: 'requireOrganizerResultApproval', label: 'Require organizer approval before result is Official', kind: 'bool' },
    ],
  },
  {
    title: 'League points',
    show: (r) => r.format !== 'KNOCKOUT',
    fields: [
      { key: 'pointsWin', label: 'Win', kind: 'int', min: 0, max: 10 },
      { key: 'pointsTie', label: 'Tie', kind: 'int', min: 0, max: 10 },
      { key: 'pointsNoResult', label: 'No result', kind: 'int', min: 0, max: 10 },
      { key: 'pointsLoss', label: 'Loss', kind: 'int', min: 0, max: 10 },
    ],
  },
  {
    title: 'Registration (private)',
    fields: [
      { key: 'registrationFeeInr', label: 'Registration fee (₹)', kind: 'int', min: 0 },
      { key: 'photoRequired', label: 'Require a photo to submit', kind: 'bool' },
      { key: 'refundBeforeAuction', label: 'Refund when an approved player withdraws before the auction', kind: 'select', options: [['FULL', 'Full refund'], ['NONE', 'No refund']] },
      { key: 'refundReleasedUnapproved', label: 'Refund when releasing a paid-but-unapproved player', kind: 'select', options: [['FULL', 'Full refund'], ['NONE', 'No refund']] },
      { key: 'refundAfterAuctionStart', label: 'Refund for a replacement leaving after the auction starts (module 3)', kind: 'select', options: [['FULL', 'Full refund'], ['NONE', 'No refund']] },
    ],
  },
];
