import { expect, it } from 'vitest';
import type { DeliveryView } from '../../api';
import { fieldingFigures } from './FieldingCard';
import { buildInningsSeries } from './ScorecardPanels';

it('counts only valid run outs and stumpings for the selected innings', () => {
  const ball = (dismissalType: string, innings = '1', voided = false) =>
    ({ dismissalType, innings, voided, runsBatter: 0, runsExtra: 0, isLegal: true } as DeliveryView);
  const deliveries = [
    ball('RUN_OUT'), ball('STUMPED'), ball('BOWLED'), ball('RUN_OUT', '1', true), ball('STUMPED', '2'),
  ];
  expect(buildInningsSeries(deliveries, '1')).toMatchObject({ runOuts: 1, stumpings: 1, wickets: 3 });
  expect(buildInningsSeries(deliveries, '2')).toMatchObject({ runOuts: 0, stumpings: 1, wickets: 1 });
});

it('AC_SCO_19 counts a caught and bowled once, dropping voided and unattributed contributions', () => {
  const ball = (dismissalType: string, fielderSquadMemberId: string | null, voided = false) =>
    ({ dismissalType, bowlerSquadMemberId: 'a', fielderSquadMemberId, voided } as DeliveryView);
  expect(fieldingFigures([
    ball('CAUGHT', 'a'), ball('STUMPED', 'b'), ball('CAUGHT', 'b'),
    ball('CAUGHT', 'a', true), ball('STUMPED', null), ball('BOWLED', null),
  ])).toEqual([
    { id: 'b', total: 2, catches: 1, caughtAndBowled: 0, stumpings: 1 },
    { id: 'a', total: 1, catches: 1, caughtAndBowled: 1, stumpings: 0 },
  ]);
});
