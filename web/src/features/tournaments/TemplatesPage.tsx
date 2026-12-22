import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api, ApiError, type TemplateSummary } from '../../api';
import { BrandMark, SignOutButton } from '../../shared/ui/components';

export function TemplatesPage() {
  const qc = useQueryClient();
  const list = useQuery({ queryKey: ['templates'], queryFn: () => api<TemplateSummary[]>('/api/v1/templates') });
  const [error, setError] = useState<string | null>(null);

  async function act(fn: () => Promise<unknown>) {
    setError(null);
    try {
      await fn();
      qc.invalidateQueries({ queryKey: ['templates'] });
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong.');
    }
  }

  return (
    <>
      <header className="topbar">
        <div className="inner">
          <Link to="/" aria-label="BoliBazz home">
            <BrandMark />
          </Link>
          <div className="row">
            <Link className="button secondary sm" to="/">← My tournaments</Link>
            <SignOutButton />
          </div>
        </div>
      </header>
      <main className="page utility-screen templates-screen">
        <div className="page-header">
          <div>
            <div className="eyebrow">Reusable Presets</div>
            <h1>Settings templates</h1>
          </div>
        </div>

        {error && <div className="alert error" role="alert">{error}</div>}
        {list.data?.length === 0 && (
          <div className="empty-state">
            <strong>No templates yet</strong>
            <p className="muted" style={{ margin: 0 }}>Save one from any tournament's setup.</p>
          </div>
        )}
        {list.data?.map((t) => (
          <div key={t.id} className="card row spread">
            <div>
              <strong style={{ fontSize: '1.05rem' }}>{t.name}</strong>
              <div className="muted" style={{ fontSize: '0.9rem' }}>
                {t.summary}{t.includesTeams ? ' · with teams' : ''}
              </div>
            </div>
            <div className="row">
              <button className="secondary sm" onClick={() => {
                const name = window.prompt('New name', t.name);
                if (name) act(() => api(`/api/v1/templates/${t.id}`, { method: 'PATCH', body: { name } }));
              }}>Rename</button>
              <button className="danger sm" onClick={() => window.confirm(`Delete the template "${t.name}"? Tournaments made from it don't change.`)
                && act(() => api(`/api/v1/templates/${t.id}`, { method: 'DELETE' }))}>Delete</button>
            </div>
          </div>
        ))}
      </main>
    </>
  );
}
