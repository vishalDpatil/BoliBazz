import { type ReactNode } from 'react';
import { Modal } from '../../shared/ui/Modal';
import { CONTROL_LABEL, DISMISSAL_LABEL } from './shared';

export interface BallEntryModalProps {
  pendingControl: string;
  busy: boolean;
  isWicket: boolean;
  isRetiredHurt: boolean;
  isQuickRunControl: boolean;
  freeHitPending: boolean;
  extraWicket: 'NONE' | 'RUN_OUT' | 'STUMPED';
  setExtraWicket: (v: 'NONE' | 'RUN_OUT' | 'STUMPED') => void;
  dismissalType: string;
  setDismissalType: (v: string) => void;
  dismissedWho: 'striker' | 'nonStriker' | '';
  setDismissedWho: (v: 'striker' | 'nonStriker' | '') => void;
  fielder: string;
  setFielder: (v: string) => void;
  runs: string;
  setRuns: (v: string) => void;
  showCustomRuns: boolean;
  setShowCustomRuns: (updater: (v: boolean) => boolean) => void;
  effectiveStriker: string;
  effectiveNonStriker: string;
  playerName: (id: string) => string;
  fielderSelect: (includeBowler: boolean) => ReactNode;
  onSubmitBall: (control: string, runValue: number, dismissal?: string, who?: 'striker' | 'nonStriker', keepStrike?: boolean) => void;
  onConfirmBall: () => void;
  onClose: () => void;
}

/** Keyboard-accessible modal for recording runs, extras, wickets, and retired-hurt deliveries. */
export function BallEntryModal(props: BallEntryModalProps) {
  const {
    pendingControl,
    busy,
    isWicket,
    isRetiredHurt,
    isQuickRunControl,
    freeHitPending,
    extraWicket,
    setExtraWicket,
    dismissalType,
    setDismissalType,
    dismissedWho,
    setDismissedWho,
    fielder,
    setFielder,
    runs,
    setRuns,
    showCustomRuns,
    setShowCustomRuns,
    effectiveStriker,
    effectiveNonStriker,
    playerName,
    fielderSelect,
    onSubmitBall,
    onConfirmBall,
    onClose,
  } = props;

  return (
    <Modal title={CONTROL_LABEL[pendingControl]} busy={busy} onClose={onClose} className="app-modal-plain">
      <div className={`mc-modal-card${isWicket ? ' warn' : ''}`}>
        <div className="mc-modal-header">
          <div className="row" style={{ gap: '0.5rem' }}>
            <h3 style={{ margin: 0 }}>{CONTROL_LABEL[pendingControl]}</h3>
            <span className={`status-pill ${isRetiredHurt ? 'warn' : isWicket ? 'bad' : 'ok'}`}>
              {isRetiredHurt ? 'Not out · no legal ball' : isWicket ? 'Wicket' : 'One-tap to record'}
            </span>
          </div>
          <button type="button" autoFocus className="secondary sm" onClick={onClose} disabled={busy}>
            Cancel
          </button>
        </div>

        {pendingControl === 'NO_BALL' && (
          <>
            <p className="muted" style={{ margin: '0 0 0.55rem', fontSize: '0.84rem' }}>
              No-ball adds <strong>+1 extra</strong> (not a legal ball). Choose the outcome:
            </p>
            <div className="mc-quick-runs" style={{ gridTemplateColumns: 'repeat(2, minmax(0, 1fr))' }}>
              {[
                { key: 'nb-0', label: 'No run', sub: '1 extra total', runs: 0, keepStrike: true },
                { key: 'nb-1d', label: 'No + 1D', sub: '1 extra + 1 batter (no swap)', runs: 1, keepStrike: true },
                { key: 'nb-2d', label: 'No + 2D', sub: '1 extra + 2 batter (no swap)', runs: 2, keepStrike: true },
                { key: 'nb-4b', label: 'No + 4 boundary', sub: '1 extra + 4 batter (no swap)', runs: 4, keepStrike: true },
                { key: 'nb-1r', label: 'No + 1 run', sub: '1 extra + 1 run (swap strike)', runs: 1, keepStrike: false },
                { key: 'nb-2r', label: 'No + 2 runs', sub: '1 extra + 2 runs', runs: 2, keepStrike: false },
                { key: 'nb-3r', label: 'No + 3 runs', sub: '1 extra + 3 runs (swap strike)', runs: 3, keepStrike: false },
                { key: 'nb-4r', label: 'No + 4 runs', sub: '1 extra + 4 runs', runs: 4, keepStrike: false },
              ].map((opt) => (
                <button
                  key={opt.key}
                  type="button"
                  className="mc-quick-run-btn extra"
                  disabled={busy}
                  onClick={() => onSubmitBall('NO_BALL', opt.runs, undefined, undefined, opt.keepStrike)}
                >
                  <span>{opt.label}</span>
                  <small>{opt.sub}</small>
                </button>
              ))}
              <button
                type="button"
                className={`mc-quick-run-btn danger${extraWicket === 'RUN_OUT' ? ' selected' : ''}`}
                disabled={busy}
                onClick={() => {
                  const next = extraWicket === 'RUN_OUT' ? 'NONE' : 'RUN_OUT';
                  setExtraWicket(next);
                  setFielder('');
                  if (next === 'RUN_OUT') setDismissedWho(effectiveNonStriker ? '' : 'striker');
                }}
              >
                <span>No + Run Out</span>
                <small>Choose batter &amp; runs</small>
              </button>
              <button
                type="button"
                className={`mc-quick-run-btn danger${extraWicket === 'STUMPED' ? ' selected' : ''}`}
                disabled={busy}
                onClick={() => {
                  const next = extraWicket === 'STUMPED' ? 'NONE' : 'STUMPED';
                  setExtraWicket(next);
                  setDismissedWho('striker');
                  setRuns('0');
                }}
              >
                <span>No + Stumping</span>
                <small>Custom BoliBazz rule · 1 extra</small>
              </button>
            </div>

            {extraWicket === 'RUN_OUT' && (
              <div style={{ marginTop: '0.65rem', paddingTop: '0.6rem', borderTop: '1px solid var(--line, #2a3448)' }}>
                <p className="muted" style={{ margin: '0 0 0.35rem', fontSize: '0.82rem' }}>Who was run out? (required)</p>
                <div className="mc-chip-grid" style={{ marginTop: 0 }}>
                  <button type="button" className={`mc-pick-chip danger${dismissedWho === 'striker' ? ' selected' : ''}`} onClick={() => setDismissedWho('striker')}>
                    {playerName(effectiveStriker)} (striker)
                  </button>
                  {effectiveNonStriker && (
                    <button type="button" className={`mc-pick-chip danger${dismissedWho === 'nonStriker' ? ' selected' : ''}`} onClick={() => setDismissedWho('nonStriker')}>
                      {playerName(effectiveNonStriker)} (non-striker)
                    </button>
                  )}
                </div>
                <p className="muted" style={{ margin: '0.5rem 0 0.35rem', fontSize: '0.82rem' }}>Completed runs before run-out</p>
                <div className="mc-quick-runs">
                  {[0, 1, 2, 3, 4].map((r) => (
                    <button
                      key={r}
                      type="button"
                      className="mc-quick-run-btn extra"
                      disabled={busy || !dismissedWho}
                      onClick={() => onSubmitBall('NO_BALL', r, 'RUN_OUT', dismissedWho || 'striker')}
                    >
                      <span>{r === 0 ? 'NB + RO' : `NB +${r} + RO`}</span>
                      <small>{1 + r} total</small>
                    </button>
                  ))}
                </div>
              </div>
            )}

            {extraWicket === 'STUMPED' && (
              <div style={{ marginTop: '0.65rem', paddingTop: '0.6rem', borderTop: '1px solid var(--line, #2a3448)' }}>
                {fielderSelect(false)}
                <div className="row" style={{ marginTop: '0.55rem' }}>
                  <button
                    type="button"
                    disabled={busy || !fielder}
                    onClick={() => onSubmitBall('NO_BALL', 0, 'STUMPED', 'striker')}
                  >
                    Record No + Stumping ({playerName(effectiveStriker)} out · 1 run)
                  </button>
                </div>
              </div>
            )}

            <div className="row" style={{ marginTop: '0.65rem', justifyContent: 'flex-end' }}>
              <button className="secondary sm" onClick={onClose} disabled={busy}>Cancel</button>
            </div>
          </>
        )}

        {isQuickRunControl && pendingControl !== 'NO_BALL' && (
          <>
            {(pendingControl === 'WIDE' || pendingControl === 'NO_BALL') && (
              <div style={{ marginBottom: '0.65rem' }}>
                <div className="mc-chip-grid" style={{ marginTop: 0 }}>
                  <button
                    type="button"
                    className={`mc-pick-chip danger${extraWicket === 'RUN_OUT' ? ' selected' : ''}`}
                    onClick={() => {
                      const next = extraWicket === 'RUN_OUT' ? 'NONE' : 'RUN_OUT';
                      setExtraWicket(next);
                      if (next === 'RUN_OUT') setDismissedWho(effectiveNonStriker ? '' : 'striker');
                    }}
                  >
                    + Run out
                  </button>
                  {pendingControl === 'WIDE' && (
                    <button
                      type="button"
                      className={`mc-pick-chip danger${extraWicket === 'STUMPED' ? ' selected' : ''}`}
                      disabled={freeHitPending}
                      title={freeHitPending ? 'On a free hit, only Run out is allowed.' : undefined}
                      onClick={() => {
                        const next = extraWicket === 'STUMPED' ? 'NONE' : 'STUMPED';
                        setExtraWicket(next);
                        setDismissedWho('striker');
                      }}
                    >
                      + Stumped{freeHitPending ? ' (blocked on FH)' : ''}
                    </button>
                  )}
                </div>
                {extraWicket === 'STUMPED' && pendingControl === 'WIDE' && (
                  <div className="row" style={{ marginTop: '0.55rem' }}>
                    {fielderSelect(false)}
                    <button
                      type="button"
                      disabled={busy || !fielder}
                      onClick={() => onSubmitBall('WIDE', 0, 'STUMPED', 'striker')}
                    >
                      Record Wide + Stumped ({playerName(effectiveStriker)} out · 1 run)
                    </button>
                  </div>
                )}
                {extraWicket === 'RUN_OUT' && (
                  <div style={{ marginTop: '0.55rem' }}>
                    <p className="muted" style={{ margin: '0 0 0.35rem', fontSize: '0.82rem' }}>Who was run out? (required)</p>
                    <div className="mc-chip-grid" style={{ marginTop: 0 }}>
                      <button type="button" className={`mc-pick-chip danger${dismissedWho === 'striker' ? ' selected' : ''}`} onClick={() => setDismissedWho('striker')}>
                        {playerName(effectiveStriker)} (striker)
                      </button>
                      {effectiveNonStriker && (
                        <button type="button" className={`mc-pick-chip danger${dismissedWho === 'nonStriker' ? ' selected' : ''}`} onClick={() => setDismissedWho('nonStriker')}>
                          {playerName(effectiveNonStriker)} (non-striker)
                        </button>
                      )}
                    </div>
                  </div>
                )}
              </div>
            )}

            {!(extraWicket === 'STUMPED' && pendingControl === 'WIDE') && (
              <div className="mc-quick-runs">
                {(pendingControl === 'RUNS'
                  ? [1, 2, 3, 4]
                  : pendingControl === 'NO_BALL'
                    ? [0, 1, 2, 3, 4, 6]
                    : [0, 1, 2, 3]).map((r) => {
                  const tag = pendingControl === 'WIDE'
                    ? (r === 0 ? 'WD' : `WD +${r}`)
                    : pendingControl === 'NO_BALL'
                      ? (r === 0 ? 'NB' : `NB +${r}`)
                      : `${r}`;
                  const sub = pendingControl === 'WIDE'
                    ? (extraWicket === 'RUN_OUT' ? `${1 + r} total · Run out` : `${1 + r} total${r % 2 === 1 ? ' · swap' : ''}`)
                    : pendingControl === 'NO_BALL'
                      ? (extraWicket === 'RUN_OUT' ? `${1 + r} total · Run out` : `${1 + r} total${r % 2 === 1 ? ' · swap' : ''}`)
                      : (r === 4 ? 'running · no swap' : r % 2 === 1 ? 'swap strike' : 'keep strike');
                  const runOutNeedsBatter = extraWicket === 'RUN_OUT' && !dismissedWho;
                  return (
                    <button
                      key={r}
                      type="button"
                      className={`mc-quick-run-btn${pendingControl === 'RUNS' ? '' : ' extra'}`}
                      disabled={busy || runOutNeedsBatter}
                      onClick={() => {
                        const extraDismissal = (pendingControl === 'WIDE' || pendingControl === 'NO_BALL') && extraWicket !== 'NONE'
                          ? extraWicket : undefined;
                        onSubmitBall(pendingControl, r, extraDismissal, dismissedWho || 'striker');
                      }}
                    >
                      <span>{tag}</span>
                      <small>{sub}</small>
                    </button>
                  );
                })}
              </div>
            )}
            <div className="row spread" style={{ marginTop: '0.35rem', flexWrap: 'wrap', gap: '0.5rem' }}>
              {!(extraWicket === 'STUMPED' && pendingControl === 'WIDE') && (
                <button type="button" className="secondary sm" onClick={() => setShowCustomRuns((v) => !v)}>
                  {showCustomRuns ? 'Hide custom' : 'Custom runs'}
                </button>
              )}
              <button className="secondary sm" onClick={onClose} disabled={busy}>Cancel</button>
            </div>
            {showCustomRuns && !(extraWicket === 'STUMPED' && pendingControl === 'WIDE') && (
              <div className="row" style={{ marginTop: '0.65rem' }}>
                <input
                  id="runs"
                  type="number"
                  min={pendingControl === 'RUNS' ? 1 : 0}
                  value={runs}
                  onChange={(e) => setRuns(e.target.value)}
                  style={{ width: '5rem' }}
                  aria-label="Custom runs"
                />
                <button onClick={onConfirmBall} disabled={busy || (extraWicket === 'RUN_OUT' && !dismissedWho)}>Record ball</button>
              </div>
            )}
          </>
        )}

        {isRetiredHurt && (
          <>
            <p className="muted" style={{ margin: '0 0 0.5rem', fontSize: '0.84rem' }}>
              Tap the batter who retired hurt. Not counted as a wicket or legal ball — they can return later.
            </p>
            <div className="mc-chip-grid">
              <button type="button" className="mc-pick-chip" disabled={busy} onClick={() => onSubmitBall('RETIRED_HURT', 0, 'RETIRED_HURT', 'striker')}>
                {playerName(effectiveStriker)} (striker)
              </button>
              {effectiveNonStriker && (
                <button type="button" className="mc-pick-chip" disabled={busy} onClick={() => onSubmitBall('RETIRED_HURT', 0, 'RETIRED_HURT', 'nonStriker')}>
                  {playerName(effectiveNonStriker)} (non-striker)
                </button>
              )}
            </div>
            <div className="row" style={{ marginTop: '0.65rem' }}>
              <button className="secondary sm" onClick={onClose} disabled={busy}>Cancel</button>
            </div>
          </>
        )}

        {isWicket && (
          <>
            <div className="field">
              <label>
                Dismissal type
                {freeHitPending && <span className="muted"> (Free hit: only Run out allowed)</span>}
              </label>
              <div className="mc-chip-grid">
                {Object.entries(DISMISSAL_LABEL)
                  .filter(([k]) => k !== 'RETIRED_HURT')
                  .map(([k, v]) => {
                    const illegalOnFreeHit = freeHitPending && k !== 'RUN_OUT';
                    return (
                      <button
                        key={k}
                        type="button"
                        className={`mc-pick-chip danger${dismissalType === k ? ' selected' : ''}`}
                        disabled={pendingControl === 'BOX_OUT' || illegalOnFreeHit}
                        title={illegalOnFreeHit ? 'On a free hit, only Run out is allowed.' : undefined}
                        onClick={() => {
                          setDismissalType(k);
                          setFielder('');
                          if (k === 'RUN_OUT') {
                            setDismissedWho(effectiveNonStriker ? '' : 'striker');
                          } else {
                            setDismissedWho('striker');
                            setRuns('0');
                          }
                        }}
                      >
                        {v}
                      </button>
                    );
                  })}
              </div>
            </div>

            {(dismissalType === 'CAUGHT' || dismissalType === 'STUMPED') && fielderSelect(dismissalType === 'CAUGHT')}
            <div className="field" style={{ marginTop: '0.65rem' }}>
              <label>
                Who’s out?{' '}
                {dismissalType === 'RUN_OUT'
                  ? <span className="muted">(required)</span>
                  : <span className="muted">(striker only)</span>}
              </label>
              <div className="mc-chip-grid">
                <button
                  type="button"
                  className={`mc-pick-chip danger${dismissedWho === 'striker' ? ' selected' : ''}`}
                  onClick={() => setDismissedWho('striker')}
                >
                  {playerName(effectiveStriker)} (striker)
                </button>
                {dismissalType === 'RUN_OUT' && effectiveNonStriker && (
                  <button
                    type="button"
                    className={`mc-pick-chip danger${dismissedWho === 'nonStriker' ? ' selected' : ''}`}
                    onClick={() => setDismissedWho('nonStriker')}
                  >
                    {playerName(effectiveNonStriker)} (non-striker)
                  </button>
                )}
              </div>
            </div>

            {dismissalType === 'RUN_OUT' && (
              <div className="field" style={{ marginTop: '0.65rem' }}>
                <label>Completed runs before run-out</label>
                <div className="mc-quick-runs">
                  {[0, 1, 2, 3].map((r) => (
                    <button
                      key={r}
                      type="button"
                      className={`mc-pick-chip${runs === String(r) ? ' selected' : ''}`}
                      onClick={() => setRuns(String(r))}
                    >
                      {r}
                    </button>
                  ))}
                </div>
              </div>
            )}

            <div className="row" style={{ marginTop: '0.75rem' }}>
              <button
                onClick={onConfirmBall}
                disabled={busy || (dismissalType === 'RUN_OUT' && !dismissedWho)
                  || (['CAUGHT', 'STUMPED'].includes(dismissalType) && !fielder)}
              >
                Record wicket
              </button>
              <button className="secondary" onClick={onClose} disabled={busy}>Cancel</button>
            </div>
          </>
        )}
      </div>
    </Modal>
  );
}
