import type { DeliveryView } from '../../api';

export function fieldingFigures(deliveries: DeliveryView[]) {
  const figures = new Map<string, { catches: number; stumpings: number; caughtAndBowled: number }>();
  for (const d of deliveries) {
    const id = d.fielderSquadMemberId;
    if (d.voided || !id || (d.dismissalType !== 'CAUGHT' && d.dismissalType !== 'STUMPED')) continue;
    const row = figures.get(id) ?? { catches: 0, stumpings: 0, caughtAndBowled: 0 };
    if (d.dismissalType === 'STUMPED') row.stumpings++;
    else {
      row.catches++;
      if (id === d.bowlerSquadMemberId) row.caughtAndBowled++;
    }
    figures.set(id, row);
  }
  return Array.from(figures, ([id, row]) => ({ id, ...row, total: row.catches + row.stumpings }))
    .sort((a, b) => b.total - a.total);
}

export function FieldingCard({ deliveries, name }: {
  deliveries: DeliveryView[];
  name: (id: string) => string;
}) {
  const rows = fieldingFigures(deliveries);
  return (
    <section className="card" aria-label="Fielding">
      <h3>Fielding</h3>
      {rows.length === 0 ? <p className="muted">No catches or stumpings credited yet.</p> :
        <table style={{ width: '100%' }}>
          <thead><tr><th>Fielder</th><th>Ct</th><th>C &amp; B</th><th>St</th><th>Total</th></tr></thead>
          <tbody>{rows.map(row => <tr key={row.id}>
            <th scope="row">{name(row.id)}</th><td>{row.catches}</td><td>{row.caughtAndBowled}</td>
            <td>{row.stumpings}</td><td>{row.total}</td>
          </tr>)}</tbody>
          <caption style={{ captionSide: 'bottom' }}>Catches include caught and bowled. Total counts catches and stumpings.</caption>
        </table>}
    </section>
  );
}
