# Frontend source: web/src/features/setup

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/setup/ImpactBar.tsx` | 107 |
| `web/src/features/setup/RuleField.tsx` | 77 |
| `web/src/features/setup/SetupExtras.tsx` | 158 |
| `web/src/features/setup/SetupPage.tsx` | 258 |
| `web/src/features/setup/rulesSchema.ts` | 92 |

<!-- FILE: web/src/features/setup/ImpactBar.tsx -->
### `web/src/features/setup/ImpactBar.tsx`
```tsx
import type { Impact, Preview } from '../../api';

const fmt = (n: number | null | undefined) => (n == null ? '–' : n.toLocaleString('en-IN'));

function ImpactValue({ k, value, changes }: { k: string; value: number | null; changes: Preview['changes'] }) {
  const c = changes[k];
  return (
    <strong
      className={c ? 'changed' : undefined}
      style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontVariantNumeric: 'tabular-nums' }}
    >
      {c ? `${fmt(c[0] as number | null)} → ${fmt(c[1] as number | null)}` : fmt(value)}
    </strong>
  );
}

function ImpactRow({ label, k, value, changes }: { label: string; k: string; value: number | null; changes: Preview['changes'] }) {
  return (
    <>
      <dt>{label}</dt>
      <dd><ImpactValue k={k} value={value} changes={changes} /></dd>
    </>
  );
}

export function ImpactBar({
  impact,
  changes,
  blockingCount,
  archived,
  onSave,
}: {
  impact: Impact;
  changes: Preview['changes'];
  blockingCount: number;
  archived: boolean;
  onSave: () => void;
}) {
  const hasChanges = Object.keys(changes).length > 0;
  return (
    <aside
      className="impact"
      aria-label="Impact"
      style={{
        background: 'linear-gradient(180deg, var(--card-elevated, var(--card-2)) 0%, var(--card) 100%)',
        borderTop: hasChanges ? '2px solid var(--green-2)' : '1px solid var(--line)',
        padding: '0.75rem 1rem',
      }}
    >
      {/* A small bar on phones so the form stays visible; tap to see every number. */}
      <details>
        <summary aria-live="polite" style={{ gap: '0.9rem' }}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
            <span className="muted" style={{ fontSize: '0.82rem', textTransform: 'uppercase', letterSpacing: '0.05em' }}>Players</span>
            <ImpactValue k="requiredPool" value={impact.requiredPool} changes={changes} />
          </span>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
            <span className="muted" style={{ fontSize: '0.82rem', textTransform: 'uppercase', letterSpacing: '0.05em' }}>Matches</span>
            <ImpactValue k="totalMatches" value={impact.totalMatches} changes={changes} />
          </span>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
            <span className="muted" style={{ fontSize: '0.82rem', textTransform: 'uppercase', letterSpacing: '0.05em' }}>Purse</span>
            <ImpactValue k="auctionPoints" value={impact.auctionPoints} changes={changes} />
          </span>
          <span className="muted" style={{ fontSize: '0.85rem', fontWeight: 600 }}>Details</span>
        </summary>
        <dl style={{ borderTop: '1px solid var(--line)', paddingTop: '0.6rem', marginTop: '0.5rem', rowGap: '0.35rem' }}>
          <ImpactRow label="Players needed in the auction" k="requiredPool" value={impact.requiredPool} changes={changes} />
          {impact.rolePool && (
            <>
              <dt>Batsmen / Bowlers / All-rounders</dt>
              <dd style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontVariantNumeric: 'tabular-nums' }}>
                {impact.rolePool.batsman.min}–{impact.rolePool.batsman.max} / {impact.rolePool.bowler.min}–{impact.rolePool.bowler.max} / {impact.rolePool.allRounder.min}–{impact.rolePool.allRounder.max}
              </dd>
            </>
          )}
          {impact.leagueMatches != null && <ImpactRow label="League matches" k="leagueMatches" value={impact.leagueMatches} changes={changes} />}
          {impact.playoffMatches != null && <ImpactRow label="Playoff matches" k="playoffMatches" value={impact.playoffMatches} changes={changes} />}
          {impact.knockoutMatches != null && <ImpactRow label="Knockout matches" k="knockoutMatches" value={impact.knockoutMatches} changes={changes} />}
          <ImpactRow label="Total matches" k="totalMatches" value={impact.totalMatches} changes={changes} />
          <ImpactRow label="Points in the auction" k="auctionPoints" value={impact.auctionPoints} changes={changes} />
          <ImpactRow label="Minimum spend at base price" k="minimumSpend" value={impact.minimumSpend} changes={changes} />
          <ImpactRow label="Bowlers needed per innings" k="bowlersNeeded" value={impact.bowlersNeeded} changes={changes} />
        </dl>
      </details>
      <div className="row spread" style={{ marginTop: '0.65rem' }}>
        <div className="row">
          <button
            onClick={onSave}
            disabled={blockingCount > 0 || archived}
            aria-describedby={blockingCount > 0 ? 'why-disabled' : undefined}
          >
            Save settings
          </button>
          {blockingCount > 0 && (
            <span id="why-disabled" className="status-pill bad">
              Fix {blockingCount} problem(s) above to save.
            </span>
          )}
        </div>
        {hasChanges && blockingCount === 0 && !archived && (
          <span className="status-pill ok">Preview updated</span>
        )}
      </div>
    </aside>
  );
}
```

<!-- FILE: web/src/features/setup/RuleField.tsx -->
### `web/src/features/setup/RuleField.tsx`
```tsx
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
```

<!-- FILE: web/src/features/setup/SetupExtras.tsx -->
### `web/src/features/setup/SetupExtras.tsx`
```tsx
import { useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { api, ApiError, type PriceGroup, type TournamentDetail } from '../../api';

const errText = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong.');

/** Optional price groups (BR-SET-04): a group price replaces the base price for its players. */
export function PriceGroupsCard({ tid, locked }: { tid: string; locked?: string }) {
  const qc = useQueryClient();
  const groups = useQuery({ queryKey: ['price-groups', tid], queryFn: () => api<PriceGroup[]>(`/api/v1/tournaments/${tid}/price-groups`) });
  const [name, setName] = useState('');
  const [price, setPrice] = useState('');
  const [error, setError] = useState<string | null>(null);

  async function act(fn: () => Promise<unknown>) {
    setError(null);
    try {
      await fn();
      qc.invalidateQueries({ queryKey: ['price-groups', tid] });
      qc.invalidateQueries({ queryKey: ['rules', tid] });
      return true;
    } catch (e) {
      setError(errText(e));
      return false;
    }
  }

  async function add(e: FormEvent) {
    e.preventDefault();
    if (await act(() => api(`/api/v1/tournaments/${tid}/price-groups`, { method: 'POST', body: { name, price: Number(price) } }))) {
      setName('');
      setPrice('');
    }
  }

  return (
    <section className="card">
      <div className="row spread" style={{ marginBottom: '0.6rem', paddingBottom: '0.6rem', borderBottom: '1px solid var(--line)' }}>
        <h2 style={{ margin: 0 }}>Price groups (optional)</h2>
        <span className="status-pill">{groups.data?.length ?? 0} configured</span>
      </div>
      <p className="muted" style={{ marginTop: 0 }}>
        Players in a group open at the group price instead of the base price, e.g. Platinum at 1,000.
      </p>
      {locked && <p className="lock">🔒 {locked}</p>}
      {error && <div className="alert error" role="alert">{error}</div>}
      {groups.data?.length === 0 && (
        <p className="muted" style={{ background: 'var(--card-2)', padding: '0.75rem', borderRadius: 10, border: '1px dashed var(--line)' }}>
          No price groups. Everyone uses the base price.
        </p>
      )}
      <ul className="teamlist">
        {groups.data?.map((g) => (
          <li key={g.id} className="row spread" style={{ padding: '0.7rem 0.2rem' }}>
            <span className="row" style={{ gap: '0.6rem' }}>
              <strong>{g.name}</strong>
              <span
                className="status-pill warn"
                style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontVariantNumeric: 'tabular-nums' }}
              >
                {g.price.toLocaleString('en-IN')} pts
              </span>
            </span>
            <span className="row">
              <button className="secondary sm" disabled={!!locked} onClick={() => {
                const p = window.prompt(`New price for ${g.name}`, String(g.price));
                if (p) act(() => api(`/api/v1/tournaments/${tid}/price-groups/${g.id}`, {
                  method: 'PATCH', body: { name: g.name, price: Number(p) }, headers: { 'If-Match': String(g.version) },
                }));
              }}>Change price</button>
              <button className="secondary sm" disabled={!!locked} onClick={() => window.confirm(`Remove ${g.name}?`)
                && act(() => api(`/api/v1/tournaments/${tid}/price-groups/${g.id}`, { method: 'DELETE' }))}>Remove</button>
            </span>
          </li>
        ))}
      </ul>
      <form onSubmit={add} className="grid2" style={{ marginTop: '0.9rem', paddingTop: '0.8rem', borderTop: '1px solid var(--line)' }}>
        <div className="field">
          <label htmlFor="pgn">Group name</label>
          <input id="pgn" value={name} onChange={(e) => setName(e.target.value)} maxLength={30} disabled={!!locked} placeholder="e.g. Platinum" required />
        </div>
        <div className="field">
          <label htmlFor="pgp">Price (points)</label>
          <input id="pgp" inputMode="numeric" value={price} onChange={(e) => setPrice(e.target.value.replace(/\D/g, ''))}
                 placeholder="e.g. 1000" disabled={!!locked} required />
        </div>
        <button type="submit" disabled={!!locked || !name.trim() || !price}>Add price group</button>
      </form>
    </section>
  );
}

/** Rename, save as template, archive or delete (C-59, C-64). */
export function ManageCard({ tid }: { tid: string }) {
  const qc = useQueryClient();
  const navigate = useNavigate();
  const t = useQuery({ queryKey: ['tournament', tid], queryFn: () => api<TournamentDetail>(`/api/v1/tournaments/${tid}`) });
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null);

  async function act(fn: () => Promise<unknown>, ok: string) {
    setMessage(null);
    try {
      await fn();
      qc.invalidateQueries({ queryKey: ['tournament', tid] });
      qc.invalidateQueries({ queryKey: ['tournaments'] });
      qc.invalidateQueries({ queryKey: ['templates'] });
      setMessage({ ok: true, text: ok });
    } catch (e) {
      setMessage({ ok: false, text: errText(e) });
    }
  }

  if (!t.data) return null;
  const archived = t.data.status === 'ARCHIVED';
  return (
    <section className="card">
      <div className="row spread" style={{ marginBottom: '0.8rem', paddingBottom: '0.6rem', borderBottom: '1px solid var(--line)' }}>
        <h2 style={{ margin: 0 }}>Tournament</h2>
        <span className={`status-pill ${archived ? 'warn' : 'ok'}`}>{archived ? 'Archived' : 'Active'}</span>
      </div>
      {message && <div className={`alert ${message.ok ? 'warn' : 'error'}`} role="status">{message.text}</div>}
      <div className="row">
        <button className="secondary" disabled={archived} onClick={() => {
          const name = window.prompt('Tournament name', t.data!.name);
          if (name) act(() => api(`/api/v1/tournaments/${tid}`, { method: 'PATCH', body: { name } }), 'Renamed.');
        }}>Rename</button>
        <button className="secondary" onClick={() => {
          const name = window.prompt('Template name', `${t.data!.name} settings`);
          if (!name) return;
          const includeTeams = window.confirm('Also save team names and logos in the template?');
          act(() => api(`/api/v1/tournaments/${tid}/save-as-template`, { method: 'POST', body: { name, includeTeams } }),
            `Saved as template "${name}".`);
        }}>Save settings as template</button>
        <button className="secondary" onClick={() => act(() => api(`/api/v1/tournaments/${tid}/${archived ? 'unarchive' : 'archive'}`,
          { method: 'POST' }), archived ? 'Unarchived: you can edit again.' : 'Archived: read-only. Viewers can still look.')}>
          {archived ? 'Unarchive' : 'Archive'}
        </button>
        <button
          className="secondary"
          style={{ borderColor: 'rgba(239, 68, 68, 0.45)', color: '#fca5a5' }}
          onClick={async () => {
            if (!window.confirm(`Delete "${t.data!.name}" permanently? This can't be undone.`)) return;
            try {
              await api(`/api/v1/tournaments/${tid}`, { method: 'DELETE' });
              qc.invalidateQueries({ queryKey: ['tournaments'] });
              navigate('/');
            } catch (e) {
              setMessage({ ok: false, text: errText(e) });
            }
          }}
        >
          Delete
        </button>
      </div>
    </section>
  );
}
```

<!-- FILE: web/src/features/setup/SetupPage.tsx -->
### `web/src/features/setup/SetupPage.tsx`
```tsx
import { useEffect, useMemo, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError, type Access, type Impact, type Preview, type Rules, type RuleValue, type RulesView, type TournamentDetail, type Violation } from '../../api';
import { ImpactBar } from './ImpactBar';
import { RuleField } from './RuleField';
import { SECTIONS, getRuleValue, type RuleKey } from './rulesSchema';
import { ManageCard, PriceGroupsCard } from './SetupExtras';

type Progress = { nextStep: { label: string; link: string } };

const ADVANCED_SECTIONS = new Set(['Paid purse top-ups', 'League points']);

export function SetupPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const saved = useQuery({ queryKey: ['rules', tid], queryFn: () => api<RulesView>(`/api/v1/tournaments/${tid}/rules`) });
  const tournament = useQuery({ queryKey: ['tournament', tid], queryFn: () => api<TournamentDetail>(`/api/v1/tournaments/${tid}`) });
  const progress = useQuery({ queryKey: ['progress', tid], queryFn: () => api<Progress>(`/api/v1/tournaments/${tid}/progress`) });
  const access = useQuery({ queryKey: ['access', tid], queryFn: () => api<Access>(`/api/v1/tournaments/${tid}/access`) });
  const archived = tournament.data?.status === 'ARCHIVED';
  const [draft, setDraft] = useState<Rules | null>(null);
  const [patternText, setPatternText] = useState('');
  const [preview, setPreview] = useState<Preview | null>(null);
  const [message, setMessage] = useState<{ kind: 'error' | 'ok'; text: string } | null>(null);
  const [saveErrors, setSaveErrors] = useState<Violation[]>([]);
  const summaryRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (saved.data) {
      setDraft(saved.data.rules);
      setPatternText(((saved.data.rules.bowlingPattern as number[] | null) ?? []).join('-'));
      setPreview(null);
    }
  }, [saved.data]);

  // Instant impact: ask the server ~300 ms after the last change. Saves nothing.
  useEffect(() => {
    if (!draft || !saved.data) return;
    const t = setTimeout(() => {
      api<Preview>(`/api/v1/tournaments/${tid}/rules/preview`, { method: 'POST', body: draft })
        .then(setPreview)
        .catch(() => undefined);
    }, 300);
    return () => clearTimeout(t);
  }, [draft, tid, saved.data]);

  const violations = useMemo(() => [...(preview?.violations ?? []), ...saveErrors], [preview, saveErrors]);
  const errorFor = (key: string) => violations.find((v) => v.field === key);

  if (!saved.data || !draft) return <p className="muted">Loading settings…</p>;
  const locks = saved.data.locks;

  function set(key: RuleKey, value: RuleValue) {
    setSaveErrors([]);
    setMessage(null);
    setDraft((d) => ({ ...(d as Rules), [key]: value }) as Rules);
  }

  async function save(confirmTeamRemoval = false) {
    if (!draft || !saved.data) return;
    try {
      const view = await api<RulesView>(
        `/api/v1/tournaments/${tid}/rules${confirmTeamRemoval ? '?confirmTeamRemoval=true' : ''}`,
        { method: 'PUT', body: draft, headers: { 'If-Match': String(saved.data.version) } },
      );
      qc.setQueryData(['rules', tid], view);
      qc.invalidateQueries({ queryKey: ['tournaments'] });
      qc.invalidateQueries({ queryKey: ['teams', tid] });
      qc.invalidateQueries({ queryKey: ['progress', tid] });
      setMessage({ kind: 'ok', text: "Settings saved. What's next?" });
    } catch (e) {
      if (e instanceof ApiError && e.code === 'TEAM_REMOVAL_NEEDS_CONFIRMATION') {
        if (window.confirm(e.message)) await save(true);
        return;
      }
      if (e instanceof ApiError && e.status === 409) {
        setMessage({ kind: 'error', text: e.message });
        return;
      }
      setSaveErrors(e instanceof ApiError ? e.violations : []);
      setMessage({ kind: 'error', text: e instanceof ApiError ? e.message : 'Could not save.' });
      summaryRef.current?.focus();
    }
  }

  const blocking = preview?.violations ?? [];
  const warnings = [...(preview?.warnings ?? saved.data.warnings)];
  const impact: Impact = preview?.impact ?? saved.data.impact;
  const changes = preview?.changes ?? {};

  return (
    <div>
      <div
        className="card"
        style={{
          background: 'radial-gradient(120% 140% at 10% -20%, rgba(22, 163, 74, 0.14) 0%, var(--card) 60%)',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: '0.8rem',
          flexWrap: 'wrap',
        }}
      >
        <div>
          <div className="muted" style={{ fontSize: '0.75rem', textTransform: 'uppercase', letterSpacing: '0.08em', fontWeight: 700 }}>
            Tournament Configuration
          </div>
          <h1 style={{ margin: '0.15rem 0 0.2rem' }}>{tournament.data?.name ?? 'Setup'}</h1>
          <p className="muted" style={{ margin: 0, fontSize: '0.9rem' }}>
            Configure teams, auction purse, match rules, and registration policies. Changes preview live below.
          </p>
        </div>
        <span className={`status-pill ${archived ? 'warn' : 'ok'}`}>
          {archived ? 'Archived · Read-only' : 'Editable'}
        </span>
      </div>

      {archived && <div className="alert warn">This tournament is archived and read-only. Unarchive it below to edit.</div>}
      {progress.data && (
        <div className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.8rem', flexWrap: 'wrap', padding: '0.85rem 1rem' }}>
          <div>
            <div className="muted" style={{ fontSize: '0.78rem', textTransform: 'uppercase', letterSpacing: '0.06em', fontWeight: 700 }}>
              Quick Start Guide
            </div>
            <div style={{ fontSize: '0.95rem', marginTop: '0.15rem' }}>
              <strong>1. Save Setup</strong> → <strong>2. Name Teams</strong> → <strong>3. Share &amp; Access</strong> (Player Link, Tournament Code &amp; Scorer Login) → <strong>4. Applicants</strong>
            </div>
          </div>
          <Link className="button secondary sm" to={progress.data.nextStep.link}>
            Next: {progress.data.nextStep.label} →
          </Link>
        </div>
      )}
      <div ref={summaryRef} tabIndex={-1}>
        {message && (
          <div className={`alert ${message.kind}`} role="status">
            <div>{message.text}</div>
            {message.kind === 'ok' && (
              <div className="btn-row" style={{ marginTop: '0.6rem' }}>
                <Link className="button sm" to={`/t/${tid}/teams`}>1. Name your Teams →</Link>
                <Link className="button secondary sm" to={`/t/${tid}/access`}>2. Get Player Link &amp; Tournament Code →</Link>
                <Link className="button secondary sm" to={`/t/${tid}/applicants`}>3. Review Applicants →</Link>
              </div>
            )}
            {message.kind === 'error' && message.text.includes('Reload') && (
              <> <button className="secondary sm" onClick={() => saved.refetch()}>Reload</button></>
            )}
          </div>
        )}
        {blocking.length > 0 && (
          <div className="alert error" role="alert">
            <strong>Can't save yet:</strong>
            <ul>{blocking.map((v, i) => <li key={i}><a href={`#f-${v.field}`}>{v.message}</a></li>)}</ul>
          </div>
        )}
        {warnings.length > 0 && (
          <div className="alert warn">
            <ul>{warnings.map((v, i) => <li key={i}>{v.message}</li>)}</ul>
          </div>
        )}
      </div>

      {SECTIONS.filter((s) => !s.show || s.show(draft)).map((s) => {
        const visibleFields = s.fields
          .filter((f) => f.key !== 'bowlingPattern' || draft.bowlingPatternType === 'CUSTOM')
          .filter((f) => f.key !== 'roundRobin' || draft.format !== 'KNOCKOUT')
          .filter((f) => f.key !== 'playoffFormat' || draft.format === 'LEAGUE_PLAYOFFS')
          .filter((f) => f.key !== 'soloRunCounting' || draft.lastBatterPlaysAlone === true);
        const sectionErrorCount = visibleFields.filter((f) => !!errorFor(f.key)).length;
        const sectionLocked = visibleFields.some((f) => !!(locks[f.key]?.reason ?? archived));
        const isAdvanced = ADVANCED_SECTIONS.has(s.title);
        const grid = (
          <div className="grid2">
            {visibleFields.map((f) => (
              <RuleField
                key={f.key}
                def={f}
                value={getRuleValue(draft, f.key)}
                patternText={patternText}
                error={errorFor(f.key)?.message}
                lock={locks[f.key]?.reason ?? (archived ? 'Archived' : undefined)}
                onChange={(v) => set(f.key, v)}
                onPattern={(text) => {
                  setPatternText(text);
                  const parts = text.split(/[^0-9]+/).filter(Boolean).map(Number);
                  set('bowlingPattern', parts);
                }}
              />
            ))}
          </div>
        );
        if (isAdvanced) {
          return (
            <details key={s.title} className="card" open={sectionErrorCount > 0}>
              <summary className="row spread" style={{ cursor: 'pointer', listStyle: 'none', fontWeight: 700 }}>
                <span style={{ fontSize: '1.1rem' }}>{s.title} <span className="muted" style={{ fontSize: '0.85rem', fontWeight: 400 }}>(Optional · click to expand)</span></span>
                <span className="row" style={{ gap: '0.4rem' }}>
                  {sectionErrorCount > 0 && <span className="status-pill bad">{sectionErrorCount} issue(s)</span>}
                  {sectionLocked && <span className="status-pill warn">Partial lock</span>}
                </span>
              </summary>
              <div style={{ marginTop: '0.85rem', paddingTop: '0.6rem', borderTop: '1px solid var(--line)' }}>
                {grid}
              </div>
            </details>
          );
        }
        return (
          <section key={s.title} className="card">
            <div className="row spread" style={{ marginBottom: '0.85rem', paddingBottom: '0.6rem', borderBottom: '1px solid var(--line)' }}>
              <h2 style={{ margin: 0 }}>{s.title}</h2>
              <div className="row" style={{ gap: '0.4rem' }}>
                {sectionErrorCount > 0 && <span className="status-pill bad">{sectionErrorCount} issue(s)</span>}
                {sectionLocked && <span className="status-pill warn">Partial lock</span>}
              </div>
            </div>
            {grid}
          </section>
        );
      })}

      <section className="card">
        <div className="row spread" style={{ gap: '0.8rem', flexWrap: 'wrap' }}>
          <div>
            <h2 style={{ margin: '0 0 0.25rem' }}>Scorer login &amp; Match-day access</h2>
            <p className="muted" style={{ margin: 0, fontSize: '0.9rem' }}>
              {access.data?.scorer
                ? <>Scorer account <strong>{access.data.scorer.username}</strong> ({access.data.scorer.status === 'ACTIVE' ? 'Active' : 'Disabled'}). Manage password or status in Share &amp; Access.</>
                : 'No scorer login yet. Create one in Share & Access before match day so a scorer can sign in and score matches.'}
            </p>
          </div>
          <Link className="button secondary sm" to={`/t/${tid}/access`}>
            {access.data?.scorer ? 'Manage scorer login →' : 'Create scorer login →'}
          </Link>
        </div>
      </section>

      <details className="card">
        <summary style={{ cursor: 'pointer', fontWeight: 700, fontSize: '1.05rem' }}>
          Advanced: Price groups, Save as template, Archive &amp; Delete <span className="muted" style={{ fontSize: '0.85rem', fontWeight: 400 }}>(click to expand)</span>
        </summary>
        <div style={{ marginTop: '0.85rem' }}>
          <PriceGroupsCard tid={tid!} locked={locks.purse?.reason ?? (archived ? 'Archived' : undefined)} />
          <ManageCard tid={tid!} />
        </div>
      </details>

      <ImpactBar
        impact={impact}
        changes={changes}
        blockingCount={blocking.length}
        archived={archived}
        onSave={() => save()}
      />
    </div>
  );
}
```

<!-- FILE: web/src/features/setup/rulesSchema.ts -->
### `web/src/features/setup/rulesSchema.ts`
```ts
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
```
