import { useEffect, useMemo, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError, type Access, type Impact, type Rules, type RuleValue, type RulesView, type TournamentDetail, type Violation } from '../../api';
import { QueryErrorNotice } from '../../shared/ui/components';
import { ImpactBar } from './ImpactBar';
import { RuleField } from './RuleField';
import { SECTIONS, getRuleValue, type RuleKey } from './rulesSchema';
import { ManageCard, PriceGroupsCard } from './SetupExtras';
import { useRulesPreview } from './useRulesPreview';

type Progress = { nextStep: { label: string; link: string } };

const PRIMARY_SECTIONS = new Set(['Format', 'Teams and squads', 'Auction (virtual points)']);
const QUICK_FIELDS = new Set<RuleKey>([
  'format', 'teamCount', 'squadSize', 'playingSide', 'oversPerSide',
  'purse', 'basePrice', 'minIncrement',
]);

type SetupTemplate = 'QUICK' | 'LEAGUE' | 'CUSTOM';

const TEMPLATE_PATCHES: Record<Exclude<SetupTemplate, 'CUSTOM'>, Partial<Rules>> = {
  QUICK: {
    format: 'LEAGUE', roundRobin: 'SINGLE', teamCount: 6, squadSize: 8,
    playingSide: 8, oversPerSide: 5, bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: undefined,
  },
  LEAGUE: {
    format: 'LEAGUE', roundRobin: 'DOUBLE', teamCount: 8, squadSize: 12,
    playingSide: 12, oversPerSide: 10, bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: undefined,
  },
};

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
  const [template, setTemplate] = useState<SetupTemplate>('CUSTOM');
  const previewState = useRulesPreview(tid, draft);
  const preview = previewState.preview;
  const [saving, setSaving] = useState(false);
  const saveInFlight = useRef(false);
  const [message, setMessage] = useState<{ kind: 'error' | 'ok'; text: string } | null>(null);
  const [saveErrors, setSaveErrors] = useState<Violation[]>([]);
  const summaryRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (saved.data) {
      setDraft(saved.data.rules);
      setPatternText(((saved.data.rules.bowlingPattern as number[] | null) ?? []).join('-'));
    }
  }, [saved.data]);

  const violations = useMemo(() => [...(preview?.violations ?? []), ...saveErrors], [preview, saveErrors]);
  const errorFor = (key: string) => violations.find((v) => v.field === key);

  if (!saved.data || !draft) {
    if (saved.error) return <QueryErrorNotice error={saved.error} fallback="Could not load settings." retry={saved.refetch} />;
    return <p className="muted">Loading settings…</p>;
  }
  const locks = saved.data.locks;

  function set(key: RuleKey, value: RuleValue) {
    setSaveErrors([]);
    setMessage(null);
    setDraft((d) => ({ ...(d as Rules), [key]: value }) as Rules);
  }

  function applyTemplate(next: SetupTemplate) {
    setTemplate(next);
    if (next === 'CUSTOM') return;
    setPatternText('');
    setSaveErrors([]);
    setMessage(null);
    setDraft((d) => ({ ...(d as Rules), ...TEMPLATE_PATCHES[next] }) as Rules);
  }

  async function save(confirmTeamRemoval = false) {
    if (!draft || !saved.data || saveInFlight.current) return;
    saveInFlight.current = true;
    setSaving(true);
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
        if (window.confirm(e.message)) {
          saveInFlight.current = false;
          await save(true);
        }
        return;
      }
      if (e instanceof ApiError && e.status === 409) {
        setMessage({ kind: 'error', text: e.message });
        return;
      }
      setSaveErrors(e instanceof ApiError ? e.violations : []);
      setMessage({ kind: 'error', text: e instanceof ApiError ? e.message : 'Could not save.' });
      summaryRef.current?.focus();
    } finally {
      saveInFlight.current = false;
      setSaving(false);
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
        {previewState.error && <QueryErrorNotice error={previewState.error} fallback="Could not preview settings. Retry before saving." retry={previewState.retry} />}
        {JSON.stringify(draft) !== JSON.stringify(saved.data.rules) && <p role="status">Unsaved changes{previewState.pending ? ' — checking settings…' : ''}</p>}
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

      <section className="setup-quick-start card">
        <div className="setup-quick-heading">
          <div>
            <span className="eyebrow">Start with a shape</span>
            <h2>Choose how you want to run it</h2>
            <p className="muted">We’ll fill the common settings for you. You can fine-tune anything later.</p>
          </div>
          <span className="status-pill ok">{template === 'CUSTOM' ? 'Custom setup' : 'Quick setup'}</span>
        </div>
        <div className="setup-template-grid">
          <button type="button" className={`setup-template${template === 'QUICK' ? ' selected' : ''}`} onClick={() => applyTemplate('QUICK')}>
            <span className="setup-template-icon">✦</span>
            <span><strong>Quick tournament</strong><small>6 teams · single league · 5 overs</small></span>
            <span className="setup-template-badge">Recommended</span>
          </button>
          <button type="button" className={`setup-template${template === 'LEAGUE' ? ' selected' : ''}`} onClick={() => applyTemplate('LEAGUE')}>
            <span className="setup-template-icon">◎</span>
            <span><strong>League tournament</strong><small>8 teams · double league · 10 overs</small></span>
          </button>
          <button type="button" className={`setup-template${template === 'CUSTOM' ? ' selected' : ''}`} onClick={() => applyTemplate('CUSTOM')}>
            <span className="setup-template-icon">☷</span>
            <span><strong>Custom setup</strong><small>Choose every rule yourself</small></span>
          </button>
        </div>
      </section>

      {SECTIONS.filter((s) => !s.show || s.show(draft)).map((s) => {
        const visibleFields = s.fields
          .filter((f) => f.key !== 'bowlingPattern' || draft.bowlingPatternType === 'CUSTOM')
          .filter((f) => f.key !== 'roundRobin' || draft.format !== 'KNOCKOUT')
          .filter((f) => f.key !== 'playoffFormat' || draft.format === 'LEAGUE_PLAYOFFS')
          .filter((f) => f.key !== 'soloRunCounting' || draft.lastBatterPlaysAlone === true);
        const quickFields = visibleFields.filter((f) => QUICK_FIELDS.has(f.key));
        const detailFields = visibleFields.filter((f) => !QUICK_FIELDS.has(f.key));
        const sectionErrorCount = visibleFields.filter((f) => !!errorFor(f.key)).length;
        const sectionLocked = visibleFields.some((f) => !!(locks[f.key]?.reason ?? archived));
        const isAdvanced = !PRIMARY_SECTIONS.has(s.title);
        const grid = (fields = visibleFields) => (
          <div className="grid2">
            {fields.map((f) => (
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
        return (
          <details key={s.title} className="card" open={sectionErrorCount > 0}>
            <summary className="row spread" style={{ cursor: 'pointer', listStyle: 'none', fontWeight: 700, rowGap: '0.35rem' }}>
              <span style={{ fontSize: '1.05rem', minWidth: 0 }}>
                {s.title}{' '}
                <span className="muted" style={{ fontSize: '0.82rem', fontWeight: 400 }}>
                  ({isAdvanced ? 'Optional · ' : ''}click to expand)
                </span>
              </span>
              <span className="row" style={{ gap: '0.4rem' }}>
                {sectionErrorCount > 0 && <span className="status-pill bad">{sectionErrorCount} issue(s)</span>}
                {sectionLocked && <span className="status-pill warn">Partial lock</span>}
              </span>
            </summary>
            <div style={{ marginTop: '0.85rem', paddingTop: '0.6rem', borderTop: '1px solid var(--line)' }}>
              {isAdvanced ? grid(visibleFields) : (
                <>
                  {grid(quickFields)}
                  {detailFields.length > 0 && (
                    <details className="setup-inline-advanced" open={detailFields.some((f) => !!errorFor(f.key))}>
                      <summary>More {s.title.toLowerCase()} settings <span>{detailFields.length} available</span></summary>
                      {grid(detailFields)}
                    </details>
                  )}
                </>
              )}
            </div>
          </details>
        );
      })}

      <details className="card">
        <summary className="row spread" style={{ cursor: 'pointer', listStyle: 'none', fontWeight: 700 }}>
          <span style={{ fontSize: '1.1rem' }}>
            Price groups <span className="muted" style={{ fontSize: '0.85rem', fontWeight: 400 }}>(click to expand)</span>
          </span>
        </summary>
        <div style={{ marginTop: '0.85rem', paddingTop: '0.6rem', borderTop: '1px solid var(--line)' }}>
          <PriceGroupsCard tid={tid!} locked={locks.purse?.reason ?? (archived ? 'Archived' : undefined)} />
        </div>
      </details>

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
          More tournament options <span className="muted" style={{ fontSize: '0.85rem', fontWeight: 400 }}>(templates, archive and delete)</span>
        </summary>
        <div style={{ marginTop: '0.85rem' }}><ManageCard tid={tid!} /></div>
      </details>

      <ImpactBar
        impact={impact}
        changes={changes}
        blockingCount={blocking.length}
        archived={archived}
        busy={saving || previewState.pending || Boolean(previewState.error)}
        onSave={() => save()}
        statusMessage={message}
      />
    </div>
  );
}
