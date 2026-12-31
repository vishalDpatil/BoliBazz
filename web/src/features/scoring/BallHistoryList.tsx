import { useEffect, useState } from 'react';
import type { DeliveryView } from '../../api';
import { CONTROLS, CONTROL_LABEL, DISMISSAL_LABEL, inningsLabel } from './shared';
import { deliveryChipLabel, deliveryChipTone, deliveryCommentary } from './cricbuzzStats';

export interface ProposedDeliveryCorrection {
  control: string;
  runs: number;
  dismissal: string | null;
  void?: boolean;
}

const QUICK_REASONS = ['Missed stumping', 'Run-out added', 'Wrong call', 'Runs miscounted'];

function validDismissalsFor(control: string): { value: string; label: string }[] {
  switch (control) {
    case 'WIDE':
      return [
        { value: '', label: 'None (not out)' },
        { value: 'STUMPED', label: 'Stumped' },
        { value: 'RUN_OUT', label: 'Run out' },
      ];
    case 'NO_BALL':
      return [
        { value: '', label: 'None (not out)' },
        { value: 'RUN_OUT', label: 'Run out' },
        { value: 'STUMPED', label: 'Stumped' },
      ];
    case 'WICKET':
      return [
        { value: 'BOWLED', label: 'Bowled' },
        { value: 'STUMPED', label: 'Stumped' },
        { value: 'RUN_OUT', label: 'Run out' },
        { value: 'BOX_OUT', label: 'Box out' },
      ];
    case 'BOX_OUT':
      return [
        { value: 'BOX_OUT', label: 'Box out' },
        { value: '', label: 'None (not out on free hit)' },
      ];
    case 'RETIRED_HURT':
      return [{ value: 'RETIRED_HURT', label: 'Retired hurt (not out)' }];
    default:
      return [];
  }
}

export function dismissalCredit(d: DeliveryView, name?: (id: string) => string) {
  if (!name || !d.bowlerSquadMemberId) return '';
  const bowler = name(d.bowlerSquadMemberId);
  if (d.dismissalType === 'BOWLED') return ' · b ' + bowler;
  if (!d.fielderSquadMemberId) return '';
  if (d.dismissalType === 'CAUGHT' && d.fielderSquadMemberId === d.bowlerSquadMemberId) return ' · c & b ' + bowler;
  const prefix = d.dismissalType === 'CAUGHT' ? 'c ' : 'st ';
  return ' · ' + prefix + name(d.fielderSquadMemberId) + ' b ' + bowler;
}

export function BallHistoryList({
  playerName,
  deliveries,
  currentInnings,
  blocked,
  busy,
  onProposeCorrection,
}: {
  playerName?: (id: string) => string;
  deliveries: DeliveryView[];
  currentInnings?: string | null;
  blocked: boolean;
  busy: boolean;
  onProposeCorrection: (delivery: DeliveryView, change: ProposedDeliveryCorrection, reason: string) => Promise<boolean>;
}) {
  const [selectedInnings, setSelectedInnings] = useState<string>(currentInnings ?? 'all');
  const [correctingId, setCorrectingId] = useState<string | null>(null);

  useEffect(() => {
    if (currentInnings) {
      setSelectedInnings(currentInnings);
    }
  }, [currentInnings]);
  const [correctedControl, setCorrectedControl] = useState('DOT');
  const [correctedRuns, setCorrectedRuns] = useState('0');
  const [correctedDismissal, setCorrectedDismissal] = useState<string>('');
  const [correctionReason, setCorrectionReason] = useState('');
  const [confirmingId, setConfirmingId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [deleteReason, setDeleteReason] = useState('');

  function openCorrection(d: DeliveryView) {
    setCorrectingId(d.id);
    setDeletingId(null);
    setConfirmingId(null);
    setCorrectedControl(d.control);
    const initialRuns = d.control === 'WIDE' ? Math.max(0, d.runsExtra - 1) : d.runsBatter;
    setCorrectedRuns(String(initialRuns));
    setCorrectedDismissal(d.dismissalType ?? '');
    setCorrectionReason('');
  }

  function openDelete(d: DeliveryView) {
    setDeletingId(d.id);
    setCorrectingId(null);
    setConfirmingId(null);
    setDeleteReason('');
  }

  async function submitDelete(delivery: DeliveryView) {
    const runs = delivery.control === 'WIDE' ? Math.max(0, delivery.runsExtra - 1) : delivery.runsBatter;
    const ok = await onProposeCorrection(
      delivery,
      {
        control: delivery.control,
        runs,
        dismissal: delivery.dismissalType ?? null,
        void: true,
      },
      deleteReason,
    );
    if (ok) {
      setDeletingId(null);
      setDeleteReason('');
    }
  }

  async function submit(delivery: DeliveryView) {
    const ok = await onProposeCorrection(
      delivery,
      {
        control: correctedControl,
        runs: Number(correctedRuns) || 0,
        dismissal: correctedDismissal || null,
      },
      correctionReason,
    );
    if (ok) {
      setCorrectingId(null);
      setConfirmingId(null);
      setCorrectionReason('');
    }
  }

  function chipLabel(d: DeliveryView): string {
    return deliveryChipLabel(d);
  }

  function chipClass(d: DeliveryView): string {
    const tone = deliveryChipTone(d);
    return tone ? `ball-chip ${tone}` : 'ball-chip';
  }

  function deliverySummary(d: DeliveryView): string {
    return deliveryCommentary(d);
  }

  const inningsOptions = [...new Set([
    ...deliveries.map((d) => d.innings),
    ...(currentInnings ? [currentInnings] : []),
  ])];
  const visibleDeliveries = selectedInnings === 'all'
    ? deliveries
    : deliveries.filter((d) => d.innings === selectedInnings);
  const recentActive = visibleDeliveries.filter((d) => !d.voided).slice(-5);
  const allActive = deliveries.filter((d) => !d.voided);
  const editableIds = new Set(allActive.slice(-5).map((d) => d.id));
  const hasMixedEnteredBy = new Set(deliveries.map((d) => d.enteredBy).filter(Boolean)).size > 1;
  const canHaveDismissal = correctedControl === 'WIDE' || correctedControl === 'NO_BALL'
    || correctedControl === 'WICKET' || correctedControl === 'BOX_OUT' || correctedControl === 'RETIRED_HURT';

  return (
    <section className="card">
      <div className="row spread" style={{ marginBottom: '0.5rem', flexWrap: 'wrap', gap: '0.45rem' }}>
        <h3 style={{ margin: 0 }}>Scorer log</h3>
        <span className="mc-meta-chip mc-mono">{visibleDeliveries.length} event{visibleDeliveries.length === 1 ? '' : 's'}</span>
      </div>
      {inningsOptions.length > 1 && (
        <div className="mc-tab-bar" role="tablist" aria-label="Innings log filter" style={{ marginBottom: '0.65rem' }}>
          {inningsOptions.map((inn) => (
            <button
              key={inn}
              type="button"
              role="tab"
              aria-selected={selectedInnings === inn}
              className={`mc-tab-btn${selectedInnings === inn ? ' active' : ''}`}
              onClick={() => setSelectedInnings(inn)}
            >
              {inningsLabel(inn) ?? `Innings ${inn}`}
            </button>
          ))}
          <button
            type="button"
            role="tab"
            aria-selected={selectedInnings === 'all'}
            className={`mc-tab-btn${selectedInnings === 'all' ? ' active' : ''}`}
            onClick={() => setSelectedInnings('all')}
          >
            All
          </button>
        </div>
      )}
      {recentActive.length > 0 && (
        <div className="ball-strip" style={{ justifyContent: 'flex-start', marginBottom: '0.85rem' }} aria-label="Recent five deliveries">
          {recentActive.map((d, idx) => {
            const isLatest = idx === recentActive.length - 1;
            return (
              <span
                key={`chip-${d.id}`}
                className={chipClass(d)}
                title={`Over ${d.overNumber}.${d.ballInOver}${isLatest ? ' (latest)' : ''}`}
                style={isLatest ? { outline: '2px solid var(--gold, #fbbf24)', outlineOffset: '2px', fontWeight: 800 } : undefined}
              >
                {chipLabel(d)}
              </span>
            );
          })}
        </div>
      )}
      <ul className="teamlist">
        {visibleDeliveries.slice().reverse().map((d) => (
          <li key={d.id} style={{ flexWrap: 'wrap', gap: '0.5rem', ...(d.voided ? { opacity: 0.55 } : {}) }}>
            <span className={chipClass(d)} style={{ minWidth: 34, height: 34, fontSize: '0.85rem' }}>
              {chipLabel(d)}
            </span>
            <span className="flex-1" style={{ minWidth: '180px' }}>
              <span className="mc-mono" style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>
                Inn {d.innings} · {d.overNumber}.{d.ballInOver}
              </span>{' '}
              <strong>{CONTROL_LABEL[d.control] ?? d.control}</strong>
              {' '}· {deliverySummary(d)}
              {d.dismissalType && d.control !== 'RETIRED_HURT' && ` · ${DISMISSAL_LABEL[d.dismissalType] ?? d.dismissalType}`}
              {dismissalCredit(d, playerName)}
              {hasMixedEnteredBy && d.enteredBy === 'ORGANIZER' && <span className="status-pill warn" style={{ marginLeft: '0.4rem' }}>Organizer-entered</span>}
              {d.voided && <span className="status-pill bad" style={{ marginLeft: '0.4rem' }}>VOIDED</span>}
            </span>
            {!blocked && !d.voided && correctingId !== d.id && deletingId !== d.id && editableIds.has(d.id) && (
              <div className="row" style={{ gap: '0.35rem' }}>
                <button className="secondary sm" onClick={() => openCorrection(d)}>
                  Correct
                </button>
                <button className="secondary sm danger" onClick={() => openDelete(d)}>
                  Delete
                </button>
              </div>
            )}
            {!blocked && !d.voided && deletingId === d.id && (
              <div className="mc-ball-drawer" style={{ width: '100%', marginTop: '0.35rem' }}>
                <div className="field">
                  <label htmlFor={`del-reason-${d.id}`}>Reason for deleting {d.overNumber}.{d.ballInOver} (required)</label>
                  <input
                    id={`del-reason-${d.id}`}
                    value={deleteReason}
                    onChange={(e) => setDeleteReason(e.target.value)}
                    placeholder="e.g. Accidental duplicate tap"
                    aria-label="Delete reason"
                  />
                </div>
                <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem', marginTop: '0.45rem' }}>
                  <button className="danger" onClick={() => submitDelete(d)} disabled={busy || !deleteReason.trim()}>
                    Confirm delete
                  </button>
                  <button className="secondary" onClick={() => setDeletingId(null)} disabled={busy}>
                    Cancel
                  </button>
                </div>
              </div>
            )}
            {!blocked && !d.voided && !editableIds.has(d.id) && (
              <span className="mc-meta-chip" style={{ opacity: 0.6 }} title="Only the latest 5 deliveries can be corrected here.">
                Locked
              </span>
            )}
            {!blocked && !d.voided && correctingId === d.id && (
              <div className="mc-ball-drawer" style={{ width: '100%', marginTop: '0.35rem' }}>
                <div className="grid2">
                  <div className="field">
                    <label htmlFor={`corr-ctrl-${d.id}`}>Outcome</label>
                    <select
                      id={`corr-ctrl-${d.id}`}
                      value={correctedControl}
                      onChange={(e) => {
                        const next = e.target.value;
                        setCorrectedControl(next);
                        const allowed = validDismissalsFor(next);
                        if (allowed.length === 0) {
                          setCorrectedDismissal('');
                        } else if (!allowed.some((a) => a.value === correctedDismissal)) {
                          setCorrectedDismissal(allowed[0].value);
                        }
                        if (next === 'DOT' || next === 'BOX_OUT' || next === 'RETIRED_HURT') setCorrectedRuns('0');
                        else if (next === 'ONE') setCorrectedRuns('1');
                        else if (next === 'TWO') setCorrectedRuns('2');
                      }}
                    >
                      {CONTROLS.map((c) => <option key={c} value={c}>{CONTROL_LABEL[c]}</option>)}
                    </select>
                  </div>
                  {(correctedControl === 'RUNS' || correctedControl === 'WIDE' || correctedControl === 'NO_BALL'
                    || (correctedControl === 'WICKET' && correctedDismissal === 'RUN_OUT')) && (
                    <div className="field">
                      <label htmlFor={`corr-runs-${d.id}`}>Completed runs</label>
                      <input
                        id={`corr-runs-${d.id}`}
                        type="number"
                        min={correctedControl === 'RUNS' ? 1 : 0}
                        value={correctedRuns}
                        onChange={(e) => setCorrectedRuns(e.target.value)}
                        aria-label="Corrected runs"
                      />
                    </div>
                  )}
                  {canHaveDismissal && (
                    <div className="field">
                      <label htmlFor={`corr-dis-${d.id}`}>Dismissal</label>
                      <select
                        id={`corr-dis-${d.id}`}
                        value={correctedDismissal}
                        onChange={(e) => {
                          setCorrectedDismissal(e.target.value);
                          if (correctedControl === 'WICKET' && e.target.value !== 'RUN_OUT') {
                            setCorrectedRuns('0');
                          }
                        }}
                      >
                        {validDismissalsFor(correctedControl).map((opt) => (
                          <option key={opt.value || 'none'} value={opt.value}>{opt.label}</option>
                        ))}
                      </select>
                    </div>
                  )}
                  <div className="field">
                    <label htmlFor={`corr-reason-${d.id}`}>Reason (required)</label>
                    <input
                      id={`corr-reason-${d.id}`}
                      value={correctionReason}
                      onChange={(e) => setCorrectionReason(e.target.value)}
                      placeholder="e.g. Missed stumping on wide"
                      aria-label="Correction reason"
                    />
                  </div>
                </div>
                <div className="mc-chip-grid" style={{ marginTop: '0.4rem', marginBottom: '0.6rem' }}>
                  {QUICK_REASONS.map((r) => (
                    <button
                      key={r}
                      type="button"
                      className={`mc-pick-chip${correctionReason === r ? ' selected' : ''}`}
                      style={{ minHeight: 34, padding: '0.2rem 0.65rem', fontSize: '0.78rem' }}
                      onClick={() => setCorrectionReason(r)}
                    >
                      {r}
                    </button>
                  ))}
                </div>
                <div className="row" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
                  {confirmingId === d.id ? (
                    <>
                      <span className="muted" style={{ fontSize: '0.82rem' }}>
                        Apply this correction to {d.overNumber}.{d.ballInOver}?
                      </span>
                      <button onClick={() => submit(d)} disabled={busy || !correctionReason.trim()}>Confirm correction</button>
                      <button className="secondary" onClick={() => setConfirmingId(null)} disabled={busy}>Back</button>
                    </>
                  ) : (
                    <>
                      <button onClick={() => setConfirmingId(d.id)} disabled={busy || !correctionReason.trim()}>Submit correction</button>
                      <button className="secondary" onClick={() => setCorrectingId(null)} disabled={busy}>Cancel</button>
                    </>
                  )}
                </div>
              </div>
            )}
          </li>
        ))}
        {visibleDeliveries.length === 0 && <li className="muted">No balls recorded in this innings yet.</li>}
      </ul>
    </section>
  );
}
