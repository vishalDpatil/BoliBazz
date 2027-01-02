import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api, type PublicSquadView } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { TeamBadge } from '../../shared/ui/components';
import './auction.css';

/** BR-DSP-04: after the auction finishes, cycle each team's squad every 10 s. */
export function FinishedSquadCycle({ code, reconnecting }: { code: string; reconnecting: boolean }) {
  const q = useQuery({
    queryKey: ['public-squads', code],
    queryFn: () => api<PublicSquadView[]>(`/api/v1/viewer/${encodeURIComponent(code)}/squads`),
  });
  const [index, setIndex] = useState(0);

  useEffect(() => {
    const id = setInterval(() => setIndex((i) => i + 1), 10_000);
    return () => clearInterval(id);
  }, []);

  if (!q.data || q.data.length === 0) {
    return (
      <main className="page" style={{ maxWidth: 'none', padding: '1.5rem 2rem' }}>
        <div className="card lot-stage broadcast-stage big-screen">
          <h1 className="lot-name">Auction finished</h1>
        </div>
      </main>
    );
  }
  const team = q.data[index % q.data.length];
  const activeCount = team.members.filter((m) => m.status !== 'WITHDRAWN').length;

  return (
    <main className="page auction-shell" style={{ maxWidth: 'none', padding: '1.5rem 2rem', fontSize: '1.25rem' }}>
      {reconnecting && <div className="alert warn" style={{ textAlign: 'center' }}>Reconnecting…</div>}
      <div className="broadcast-kicker">
        <span className="broadcast-pill gold">Final Squad Showcase</span>
        <span className="muted" style={{ fontWeight: 600 }}>
          Team {(index % q.data.length) + 1} of {q.data.length}
        </span>
        <span className="broadcast-pill neutral">{activeCount} Active</span>
      </div>

      <div className="card lot-stage broadcast-stage" style={{ textAlign: 'left', padding: '1.8rem 2rem' }}>
        <div className="row spread" style={{ marginBottom: '1rem' }}>
          <div className="row" style={{ alignItems: 'center', gap: '0.85rem' }}>
            <TeamBadge
              shortCode={team.teamName.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 2).toUpperCase()}
              logoUrl={team.logoUrl ?? null}
              size="md"
            />
            <h1 className="lot-name" style={{ margin: 0 }}>{team.teamName}</h1>
          </div>
          <span className="broadcast-pill">{team.members.length} Players</span>
        </div>
        <ul className="teamlist">
          {team.members.map((m, i) => (
            <li key={i} className="row" style={{ padding: '0.75rem 0', alignItems: 'center', gap: '0.85rem' }}>
              {m.photoUrl ? (
                <img
                  src={m.photoUrl}
                  alt={m.name}
                  width={48}
                  height={48}
                  style={{ width: 48, height: 48, borderRadius: '50%', objectFit: 'cover', border: '2px solid rgba(148,163,184,0.45)', flexShrink: 0 }}
                />
              ) : (
                <span
                  aria-hidden
                  style={{
                    width: 48, height: 48, borderRadius: '50%', flexShrink: 0,
                    display: 'inline-flex', alignItems: 'center', justifyContent: 'center',
                    fontWeight: 800, fontSize: '0.95rem',
                    border: '2px solid rgba(148,163,184,0.45)', background: 'rgba(15,23,42,0.7)', color: '#e2e8f0',
                  }}
                >
                  {m.name.split(/\s+/).filter(Boolean).map((w) => w[0]).join('').slice(0, 2).toUpperCase()}
                </span>
              )}
              <div className="flex-1">
                <strong>{m.name}</strong> {m.status === 'WITHDRAWN' && <span className="muted">(withdrawn)</span>}
                <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.95rem' }}>
                  <span className="role-pill" style={{ marginLeft: 0 }}>{ROLE_LABEL[m.role] ?? m.role}</span>
                  <span> · {m.acquiredVia.toLowerCase()}</span>
                </p>
              </div>
              <span className="mono-num" style={{ fontWeight: 700, color: 'var(--gold, #fbbf24)', fontSize: '1.2rem' }}>{m.price} pts</span>
            </li>
          ))}
        </ul>
      </div>
    </main>
  );
}
