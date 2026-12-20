import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router-dom';
import { api, ApiError, newKey, type TemplateSummary, type TournamentDetail, type TournamentSummary } from '../../api';
import { useMe } from '../auth/useMe';
import { BrandMark, SignOutButton } from '../../components';

type SourceType = 'DEFAULTS' | 'TOURNAMENT' | 'TEMPLATE';

export function TournamentsPage() {
  const me = useMe();
  const qc = useQueryClient();
  const navigate = useNavigate();
  const [archived, setArchived] = useState(false);
  const list = useQuery({
    queryKey: ['tournaments', archived],
    queryFn: () => api<TournamentSummary[]>(`/api/v1/tournaments?status=${archived ? 'ARCHIVED' : 'ACTIVE'}`),
  });
  const all = useQuery({ queryKey: ['tournaments'], queryFn: () => api<TournamentSummary[]>('/api/v1/tournaments') });
  const templates = useQuery({ queryKey: ['templates'], queryFn: () => api<TemplateSummary[]>('/api/v1/templates') });
  const [name, setName] = useState('');
  const [sourceType, setSourceType] = useState<SourceType>('DEFAULTS');
  const [sourceId, setSourceId] = useState('');
  const [includeTeams, setIncludeTeams] = useState(false);
  // One key per "Create" attempt: a double tap or a retried request creates only one tournament.
  const [key, setKey] = useState(newKey);
  const create = useMutation({
    mutationFn: () =>
      api<TournamentDetail>('/api/v1/tournaments', {
        method: 'POST',
        body: { name, source: { type: sourceType, id: sourceType === 'DEFAULTS' ? null : sourceId }, includeTeams },
        headers: { 'Idempotency-Key': key },
      }),
    onSuccess: (t) => {
      setKey(newKey());
      setName('');
      qc.invalidateQueries({ queryKey: ['tournaments'] });
      navigate(`/t/${t.id}/setup`);
    },
  });

  function submit(e: FormEvent) {
    e.preventDefault();
    create.mutate();
  }

  const options = sourceType === 'TOURNAMENT'
    ? (all.data ?? []).map((t) => ({ id: t.id, label: t.name }))
    : (templates.data ?? []).map((t) => ({ id: t.id, label: `${t.name} (${t.summary})` }));
  const isAdmin = me.data?.roles.includes('PLATFORM_ADMIN');

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <BrandMark />
          <div className="row">
            <Link className="button secondary sm" to="/templates">Templates</Link>
            {isAdmin && <Link className="button secondary sm" to="/admin">Admin</Link>}
            <SignOutButton />
          </div>
        </div>
      </header>

      <main className="page">
        <div className="page-header">
          <div>
            <div className="eyebrow">Organizer Console</div>
            <h1>{archived ? 'Archived tournaments' : 'My tournaments'}</h1>
          </div>
          <button className="secondary sm" onClick={() => setArchived(!archived)}>
            {archived ? 'Show active' : 'Show archived'}
          </button>
        </div>

        {list.isLoading && <p className="muted">Loading…</p>}
        {list.data && list.data.length === 0 && (
          <div className="empty-state">
            <strong>{archived ? 'No archived tournaments' : 'No tournaments yet'}</strong>
            <p className="muted" style={{ margin: 0 }}>
              {archived ? 'Archived tournaments will appear here.' : 'No tournaments yet. Create your first tournament.'}
            </p>
          </div>
        )}

        {list.data?.map((t) => (
          <div key={t.id} className="card">
            <div className="row spread" style={{ marginBottom: '0.35rem' }}>
              <Link to={`/t/${t.id}/setup`} style={{ fontSize: '1.15rem', fontWeight: 700, textDecoration: 'none' }}>
                <strong>{t.name}</strong>
              </Link>
              <span className={`status-pill ${t.status === 'ARCHIVED' ? '' : 'ok'}`}>
                {t.status === 'ARCHIVED' ? 'Archived' : t.stage === 'SETUP' ? 'Setting up' : t.stage}
              </span>
            </div>
            <div className="muted" style={{ fontSize: '0.92rem' }}>
              Next step: <Link to={t.nextStep.link}>{t.nextStep.label}</Link>
            </div>
          </div>
        ))}

        <h2>New tournament</h2>
        <form onSubmit={submit} className="card card-elevated">
          <div className="card-header">
            <div>
              <div className="eyebrow">Launch Event</div>
              <h3>Create a new tournament</h3>
            </div>
          </div>
          {create.error && (
            <div className="alert error" role="alert">
              {create.error instanceof ApiError ? create.error.message : 'Could not create the tournament.'}
            </div>
          )}
          <div className="field">
            <label htmlFor="tname">Tournament name</label>
            <input id="tname" value={name} onChange={(e) => setName(e.target.value)} placeholder="Diwali Cup" maxLength={60} required />
          </div>
          <div className="field">
            <label htmlFor="tsource">Start from</label>
            <select id="tsource" value={sourceType} onChange={(e) => { setSourceType(e.target.value as SourceType); setSourceId(''); }}>
              <option value="DEFAULTS">Defaults (6 teams of 8, purse 10,000, 5 overs)</option>
              <option value="TOURNAMENT" disabled={!all.data?.length}>Copy from an earlier tournament</option>
              <option value="TEMPLATE" disabled={!templates.data?.length}>A saved template</option>
            </select>
          </div>
          {sourceType !== 'DEFAULTS' && (
            <>
              <div className="field">
                <label htmlFor="tsid">{sourceType === 'TOURNAMENT' ? 'Tournament' : 'Template'}</label>
                <select id="tsid" value={sourceId} onChange={(e) => setSourceId(e.target.value)} required>
                  <option value="">Choose…</option>
                  {options.map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}
                </select>
              </div>
              <label className="row" style={{ fontWeight: 400, marginBottom: '0.4rem' }}>
                <input type="checkbox" style={{ width: 22, minHeight: 22 }} checked={includeTeams}
                       onChange={(e) => setIncludeTeams(e.target.checked)} />
                Also copy team names and logos
              </label>
              <p className="muted" style={{ fontSize: '0.88rem' }}>
                Settings and price groups are copied. Players, payments, scores, the viewer code and the scorer login never are.
              </p>
            </>
          )}
          <button type="submit" disabled={create.isPending || name.trim().length < 3 || (sourceType !== 'DEFAULTS' && !sourceId)}>
            {create.isPending ? 'Creating…' : 'Create tournament'}
          </button>
        </form>
      </main>
    </>
  );
}
