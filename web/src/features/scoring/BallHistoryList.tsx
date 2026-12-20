import { useState } from 'react';
import type { DeliveryView } from '../../api';
import { CONTROL_LABEL, DISMISSAL_LABEL } from './shared';

export function BallHistoryList({
  deliveries,
  blocked,
  busy,
  onProposeCorrection,
}: {
  deliveries: DeliveryView[];
  blocked: boolean;
  busy: boolean;
  onProposeCorrection: (delivery: DeliveryView, correctedRuns: number, reason: string) => Promise<boolean>;
}) {
  const [correctingId, setCorrectingId] = useState<string | null>(null);
  const [correctedRuns, setCorrectedRuns] = useState('0');
  const [correctionReason, setCorrectionReason] = useState('');

  async function submit(delivery: DeliveryView) {
    const ok = await onProposeCorrection(delivery, Number(correctedRuns) || 0, correctionReason);
    if (ok) {
      setCorrectingId(null);
      setCorrectionReason('');
    }
  }

  function chipLabel(d: DeliveryView): string {
    if (d.dismissalType) return 'W';
    if (d.control === 'WIDE') return `WD${d.runsExtra > 1 ? d.runsExtra : ''}`;
    if (d.control === 'NO_BALL') return `NB${d.runsBatter > 0 ? `+${d.runsBatter}` : ''}`;
    return String(d.runsBatter + d.runsExtra);
  }

  function chipClass(d: DeliveryView): string {
    if (d.dismissalType) return 'ball-chip wicket';
    if (d.control === 'WIDE' || d.control === 'NO_BALL') return 'ball-chip extra';
    return 'ball-chip';
  }

  const recentActive = deliveries.filter((d) => !d.voided).slice(-12);

  return (
    <section className="card">
      <div className="row spread" style={{ marginBottom: '0.5rem' }}>
        <h3 style={{ margin: 0 }}>Ball history</h3>
        <span className="mc-meta-chip mc-mono">{deliveries.length} deliveries</span>
      </div>
      {recentActive.length > 0 && (
        <div className="ball-strip" style={{ justifyContent: 'flex-start', marginBottom: '0.85rem' }}>
          {recentActive.map((d) => (
            <span key={`chip-${d.id}`} className={chipClass(d)} title={`Over ${d.overNumber}.${d.ballInOver}`}>
              {chipLabel(d)}
            </span>
          ))}
        </div>
      )}
      <ul className="teamlist">
        {deliveries.slice().reverse().map((d) => (
          <li key={d.id} style={d.voided ? { opacity: 0.55 } : undefined}>
            <span className={chipClass(d)} style={{ minWidth: 34, height: 34, fontSize: '0.85rem' }}>
              {chipLabel(d)}
            </span>
            <span className="flex-1">
              <span className="mc-mono" style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>
                Inn {d.innings} · {d.overNumber}.{d.ballInOver}
              </span>{' '}
              <strong>{CONTROL_LABEL[d.control] ?? d.control}</strong>
              {' '}· {d.runsBatter + d.runsExtra} run{d.runsBatter + d.runsExtra === 1 ? '' : 's'}
              {d.dismissalType && ` · ${DISMISSAL_LABEL[d.dismissalType] ?? d.dismissalType}`}
              {d.enteredBy === 'ORGANIZER' && <span className="status-pill warn" style={{ marginLeft: '0.4rem' }}>Organizer-entered</span>}
              {d.voided && <span className="status-pill bad" style={{ marginLeft: '0.4rem' }}>VOIDED</span>}
            </span>
            {!blocked && !d.voided && (
              correctingId === d.id ? (
                <div className="row">
                  <input type="number" min={0} value={correctedRuns} onChange={(e) => setCorrectedRuns(e.target.value)}
                    style={{ width: '4rem' }} aria-label="Corrected runs" />
                  <input value={correctionReason} onChange={(e) => setCorrectionReason(e.target.value)}
                    placeholder="Reason (required)" aria-label="Correction reason" />
                  <button onClick={() => submit(d)} disabled={busy || !correctionReason}>Submit</button>
                  <button className="secondary" onClick={() => setCorrectingId(null)} disabled={busy}>Cancel</button>
                </div>
              ) : (
                <button className="secondary sm" onClick={() => { setCorrectingId(d.id); setCorrectedRuns(String(d.runsBatter)); }}>
                  Correct this ball
                </button>
              )
            )}
          </li>
        ))}
        {deliveries.length === 0 && <li className="muted">No balls recorded yet.</li>}
      </ul>
    </section>
  );
}
