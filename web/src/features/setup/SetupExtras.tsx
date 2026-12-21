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
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editingPrice, setEditingPrice] = useState('');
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

  function startEditing(g: PriceGroup) {
    setEditingId(g.id);
    setEditingPrice(String(g.price));
    setError(null);
  }

  async function savePrice(g: PriceGroup) {
    if (!editingPrice) return;
    if (await act(() => api(`/api/v1/tournaments/${tid}/price-groups/${g.id}`, {
      method: 'PATCH', body: { name: g.name, price: Number(editingPrice) }, headers: { 'If-Match': String(g.version) },
    }))) {
      setEditingId(null);
      setEditingPrice('');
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
          <li key={g.id} className="price-group-row" style={{ padding: '0.7rem 0.2rem' }}>
            {editingId === g.id ? (
              <div className="row spread" style={{ gap: '0.6rem', width: '100%', flexWrap: 'wrap' }}>
                <strong>{g.name}</strong>
                <div className="row" style={{ gap: '0.45rem' }}>
                  <input aria-label={`Price for ${g.name}`} inputMode="numeric" value={editingPrice}
                         onChange={(e) => setEditingPrice(e.target.value.replace(/\D/g, ''))}
                         style={{ width: 120 }} />
                  <button type="button" className="sm" disabled={!!locked || !editingPrice} onClick={() => savePrice(g)}>Save</button>
                  <button type="button" className="secondary sm" onClick={() => setEditingId(null)}>Cancel</button>
                </div>
              </div>
            ) : <>
              <span className="row" style={{ gap: '0.6rem' }}>
                <strong>{g.name}</strong>
                <span className="status-pill warn" style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontVariantNumeric: 'tabular-nums' }}>
                  {g.price.toLocaleString('en-IN')} pts
                </span>
              </span>
              <span className="row">
                <button type="button" className="secondary sm" disabled={!!locked} onClick={() => startEditing(g)}>Change price</button>
                <button type="button" className="secondary sm" disabled={!!locked} onClick={() => window.confirm(`Remove ${g.name}?`)
                && act(() => api(`/api/v1/tournaments/${tid}/price-groups/${g.id}`, { method: 'DELETE' }))}>Remove</button>
              </span>
            </>}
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
