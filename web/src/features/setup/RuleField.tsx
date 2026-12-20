import type { RuleValue } from '../../api';
import type { FieldDef } from './rulesSchema';

export function RuleField({ def, value, patternText, error, lock, onChange, onPattern }: {
  def: FieldDef;
  value: RuleValue;
  patternText: string;
  error?: string;
  lock?: string;
  onChange: (v: RuleValue) => void;
  onPattern: (text: string) => void;
}) {
  const id = `f-${def.key}`;
  const describedBy = [error ? `${id}-err` : '', lock ? `${id}-lock` : ''].filter(Boolean).join(' ') || undefined;
  const common = { id, disabled: !!lock, 'aria-invalid': !!error, 'aria-describedby': describedBy };
  let control;
  if (def.kind === 'int') {
    const n = typeof value === 'number' ? value : null;
    control = (
      <div className="stepper">
        <button type="button" className="secondary" aria-label={`Decrease ${def.label}`} disabled={!!lock}
                onClick={() => onChange(Math.max(def.min ?? 0, (n ?? 0) - 1))}>−</button>
        <input {...common} inputMode="numeric" value={n ?? ''}
               style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontWeight: 700, fontVariantNumeric: 'tabular-nums' }}
               onChange={(e) => onChange(e.target.value === '' ? null : Number(e.target.value.replace(/\D/g, '')))} />
        <button type="button" className="secondary" aria-label={`Increase ${def.label}`} disabled={!!lock}
                onClick={() => onChange(Math.min(def.max ?? Number.MAX_SAFE_INTEGER, (n ?? 0) + 1))}>+</button>
      </div>
    );
  } else if (def.kind === 'select') {
    control = (
      <select {...common} value={String(value ?? '')} onChange={(e) => onChange(e.target.value)}>
        {def.options.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
      </select>
    );
  } else if (def.kind === 'bool') {
    control = (
      <select {...common} value={value ? 'yes' : 'no'} onChange={(e) => onChange(e.target.value === 'yes')}>
        <option value="no">No</option>
        <option value="yes">Yes</option>
      </select>
    );
  } else {
    control = (
      <input
        {...common}
        value={patternText}
        placeholder="2-1-1"
        style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}
        onChange={(e) => onPattern(e.target.value)}
      />
    );
  }
  return (
    <div
      className={`field${error ? ' invalid' : ''}`}
      style={{
        background: 'var(--card-2)',
        border: '1px solid var(--line)',
        borderRadius: 10,
        padding: '0.75rem 0.85rem',
        marginBottom: '0.75rem',
        opacity: lock ? 0.82 : 1,
      }}
    >
      <div className="row spread" style={{ marginBottom: '0.35rem', alignItems: 'baseline' }}>
        <label htmlFor={id} style={{ marginBottom: 0, fontSize: '0.9rem' }}>
          {def.label}{lock ? ' 🔒' : ''}
        </label>
        {lock && <span className="status-pill warn" style={{ fontSize: '0.7rem', padding: '0.1rem 0.45rem' }}>Locked</span>}
      </div>
      {control}
      {error && <div className="error" id={`${id}-err`}>{error}</div>}
      {lock && <div className="lock" id={`${id}-lock`}>{lock}</div>}
    </div>
  );
}
