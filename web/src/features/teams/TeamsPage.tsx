import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError, upload, type Team } from '../../api';
import { QueryErrorNotice, TeamBadge } from '../../shared/ui/components';

const marathiNames = ['सह्याद्री शिलेदार', 'कोकण वाघ', 'पुणेरी मावळे', 'विदर्भ वीर', 'मराठवाडा योद्धे', 'मुंबई झंझावात'];

export function TeamsPage() {
  const { tid } = useParams();
  const teams = useQuery({ queryKey: ['teams', tid], queryFn: () => api<Team[]>(`/api/v1/tournaments/${tid}/teams`) });
  if (!teams.data) {
    if (teams.error) return <QueryErrorNotice error={teams.error} fallback="Could not load teams." retry={teams.refetch} />;
    return <p className="muted">Loading teams…</p>;
  }
  const logoCount = teams.data.filter((t) => !!t.logoUrl).length;
  const ownerCount = teams.data.filter((t) => !!t.ownerName).length;
  return (
    <div className="screen teams-screen">
      <section className="screen-hero hero-banner" style={{ marginBottom: '1rem' }}>
        <div className="eyebrow">Franchise Roster</div>
        <h1 style={{ margin: '0.15rem 0 0.3rem' }}>Teams</h1>
        <p className="muted" style={{ margin: 0 }}>
          The number of teams is set in Setup. Logos and owner pics: JPEG, PNG or WebP up to 5 MB, cropped to a square.
        </p>
        <div className="stat-grid" style={{ marginTop: '0.85rem' }}>
          <div className="stat-card">
            <span className="muted">Franchises</span>
            <span className="kpi-value">{teams.data.length}</span>
          </div>
          <div className="stat-card">
            <span className="muted">Logos uploaded</span>
            <span className="kpi-value">{logoCount}/{teams.data.length}</span>
          </div>
          <div className="stat-card">
            <span className="muted">Owners added</span>
            <span className="kpi-value">{ownerCount}/{teams.data.length}</span>
          </div>
        </div>
      </section>

      <div className="screen-section-heading">
        <div><span className="eyebrow">Team directory</span><h2>Give every team a clear identity</h2></div>
        <span className="muted">Names and short codes are used across fixtures and scorecards.</span>
      </div>
      <datalist id="marathi-teams" lang="mr">
        {marathiNames.map(name => <option key={name} value={name} />)}
      </datalist>
      <p className="muted">Clear a team name for Marathi suggestions · <span lang="mr">संघांची नावे</span></p>
      <ul className="teamlist team-directory">
        {teams.data.map((t) => <TeamRow key={t.id} tid={tid!} team={t} />)}
      </ul>

      <div className="card next-step-card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.8rem', flexWrap: 'wrap' }}>
        <div>
          <strong>Done naming your teams?</strong>
          <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.9rem' }}>
            Next, grab your Player Registration Link &amp; Tournament Code or review registered players.
          </p>
        </div>
        <div className="btn-row">
          <Link className="button sm" to={`/t/${tid}/access`}>Share &amp; Access (Links &amp; Code) →</Link>
          <Link className="button secondary sm" to={`/t/${tid}/applicants`}>Applicants →</Link>
        </div>
      </div>
    </div>
  );
}

function TeamRow({ tid, team }: { tid: string; team: Team }) {
  const qc = useQueryClient();
  const [name, setName] = useState(team.name);
  const [code, setCode] = useState(team.shortCode);
  const [ownerName, setOwnerName] = useState(team.ownerName ?? '');
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const dirty = name !== team.name || code !== team.shortCode || ownerName !== (team.ownerName ?? '');

  async function save() {
    setError(null);
    try {
      await api<Team>(`/api/v1/tournaments/${tid}/teams/${team.id}`, {
        method: 'PATCH',
        body: { name, shortCode: code, ownerName },
        headers: { 'If-Match': String(team.version) },
      });
      setSaved(true);
      qc.invalidateQueries({ queryKey: ['teams', tid] });
      qc.invalidateQueries({ queryKey: ['tournaments'] });
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not save.');
    }
  }

  return (
    <li
      className="card team-row-card"
      style={{
        flexWrap: 'wrap',
        alignItems: 'flex-end',
        gap: '0.75rem',
        padding: '1rem 1.1rem',
        marginBottom: '0.75rem',
      }}
    >
      <div className="row team-row-id" style={{ alignItems: 'center', gap: '0.65rem', alignSelf: 'center' }}>
        <span className="status-pill" style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>
          #{team.position}
        </span>
        <TeamBadge shortCode={code || '?'} logoUrl={team.logoUrl} />
      </div>

      <div className="team-row-name" style={{ flex: 1, minWidth: 140 }}>
        <label htmlFor={`n-${team.id}`} className="muted" style={{ fontWeight: 500, fontSize: '0.82rem' }}>
          Team {team.position} name
        </label>
        <input list="marathi-teams" id={`n-${team.id}`} value={name} maxLength={30} onChange={(e) => { setName(e.target.value); setSaved(false); }} />
      </div>

      <div className="team-row-code" style={{ width: 92 }}>
        <label htmlFor={`c-${team.id}`} className="muted" style={{ fontWeight: 500, fontSize: '0.82rem' }}>
          Code
        </label>
        <input
          id={`c-${team.id}`}
          value={code}
          maxLength={4}
          style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontWeight: 700, letterSpacing: '0.08em', textAlign: 'center' }}
          onChange={(e) => { setCode(e.target.value.toUpperCase().replace(/[^A-Z]/g, '')); setSaved(false); }}
        />
      </div>

      <div className="team-row-owner" style={{ flex: 1, minWidth: 140 }}>
        <label htmlFor={`o-${team.id}`} className="muted" style={{ fontWeight: 500, fontSize: '0.82rem' }}>
          Owner name
        </label>
        <input
          id={`o-${team.id}`}
          value={ownerName}
          maxLength={80}
          placeholder="Optional"
          onChange={(e) => { setOwnerName(e.target.value); setSaved(false); }}
        />
      </div>

      {team.ownerPhotoUrl && (
        <img
          src={team.ownerPhotoUrl}
          alt={`${ownerName || team.name} owner`}
          style={{ width: 38, height: 38, borderRadius: '50%', objectFit: 'cover', border: '1px solid var(--line)', alignSelf: 'center' }}
        />
      )}

      <div className="btn-row" style={{ alignItems: 'center' }}>
        <button onClick={save} disabled={!dirty}>Save</button>
        <label className="button secondary" style={{ margin: 0, fontWeight: 500 }}>
          {team.logoUrl ? 'Change logo' : 'Add logo'}
          <input type="file" accept="image/jpeg,image/png,image/webp" style={{ position: 'absolute', left: -9999 }}
                 onChange={async (e) => {
                   const file = e.target.files?.[0];
                   e.target.value = '';
                   if (!file) return;
                   if (file.size > 5 * 1024 * 1024) {
                     setError('The image is bigger than 5 MB. Choose a smaller one.');
                     return;
                   }
                   setError(null);
                   try {
                     await upload<Team>(`/api/v1/tournaments/${tid}/teams/${team.id}/logo`, file);
                     qc.invalidateQueries({ queryKey: ['teams', tid] });
                   } catch (err) {
                     setError(err instanceof ApiError ? err.message : 'Upload failed.');
                   }
                 }} />
        </label>
        {team.logoUrl && (
          <button className="secondary" onClick={async () => {
            setError(null);
            try {
              await api(`/api/v1/tournaments/${tid}/teams/${team.id}/logo`, { method: 'DELETE' });
              qc.invalidateQueries({ queryKey: ['teams', tid] });
            } catch (err) {
              setError(err instanceof ApiError ? err.message : 'Could not remove logo.');
            }
          }}>Remove logo</button>
        )}
        <label className="button secondary" style={{ margin: 0, fontWeight: 500 }}>
          {team.ownerPhotoUrl ? 'Change owner pic' : 'Add owner pic'}
          <input type="file" accept="image/jpeg,image/png,image/webp" style={{ position: 'absolute', left: -9999 }}
                 onChange={async (e) => {
                   const file = e.target.files?.[0];
                   e.target.value = '';
                   if (!file) return;
                   if (file.size > 5 * 1024 * 1024) {
                     setError('The image is bigger than 5 MB. Choose a smaller one.');
                     return;
                   }
                   setError(null);
                   try {
                     await upload<Team>(`/api/v1/tournaments/${tid}/teams/${team.id}/owner-photo`, file);
                     qc.invalidateQueries({ queryKey: ['teams', tid] });
                   } catch (err) {
                     setError(err instanceof ApiError ? err.message : 'Upload failed.');
                   }
                 }} />
        </label>
        {team.ownerPhotoUrl && (
          <button className="secondary" onClick={async () => {
            setError(null);
            try {
              await api(`/api/v1/tournaments/${tid}/teams/${team.id}/owner-photo`, { method: 'DELETE' });
              qc.invalidateQueries({ queryKey: ['teams', tid] });
            } catch (err) {
              setError(err instanceof ApiError ? err.message : 'Could not remove owner pic.');
            }
          }}>Remove owner pic</button>
        )}
        {saved && !dirty && <span className="tick">✓ Saved</span>}
      </div>

      {error && <div className="alert error" role="alert" style={{ width: '100%', marginBottom: 0 }}>{error}</div>}
    </li>
  );
}
