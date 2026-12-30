import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { ApiError, api, type PublicSquadView } from '../../api';
import '../scoring/match-center.css';

/** S37: public viewer exports (`/v/{code}/exports`): squads PDF + PNG share cards only (P-16, no Excel). */
export function PublicExportsPage() {
  const { code } = useParams();
  const enc = encodeURIComponent(code ?? '');
  const squads = useQuery({
    queryKey: ['public-squads', code],
    queryFn: () => api<PublicSquadView[]>(`/api/v1/viewer/${enc}/squads`),
  });

  return (
    <div className="viewer-screen public-exports-screen">
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Downloads &amp; Share Cards</h1>
        </div>
      </div>
      <section className="card">
        <div className="mc-export-card">
          <div>
            <span className="mc-format-badge">PDF</span>
            <h2 className="mc-display" style={{ margin: '0.5rem 0 0.25rem' }}>Tournament Squads</h2>
            <p className="muted" style={{ margin: 0 }}>
              Team-wise squads PDF and shareable PNG cards.
            </p>
          </div>
          <a className="button" href={`/api/v1/viewer/${enc}/exports/squads.pdf`} download="squads.pdf">
            Download squads PDF
          </a>
        </div>
      </section>

      <section className="card">
        <div className="row spread" style={{ marginBottom: '0.6rem' }}>
          <h2 className="mc-display" style={{ margin: 0 }}>Share cards (PNG)</h2>
          <span className="mc-format-badge">PNG</span>
        </div>
        {squads.isError ? (
          <div className="alert error" role="alert">
            {squads.error instanceof ApiError ? squads.error.message : 'Could not load squads.'}
          </div>
        ) : !squads.data ? (
          <p className="muted">Loading squads…</p>
        ) : squads.data.length === 0 ? (
          <p className="muted" style={{ margin: 0 }}>No squads available yet.</p>
        ) : (
          squads.data.map((team) => {
            const activeMembers = team.members.filter((m) => m.status === 'ACTIVE');
            return (
              <div key={team.teamName} style={{ marginBottom: '1.1rem', paddingBottom: '0.8rem', borderBottom: '1px solid var(--line)' }}>
                <div className="row spread">
                  <strong>{team.teamName}</strong>
                  {team.teamCardPath && (
                    <a className="button secondary" href={team.teamCardPath} download={`${team.teamName}-squad-card.png`}>
                      Team card PNG
                    </a>
                  )}
                </div>
                {activeMembers.length === 0 ? (
                  <p className="muted" style={{ margin: '0.4rem 0 0', fontSize: '0.88rem' }}>No players assigned yet.</p>
                ) : (
                  <ul className="teamlist" style={{ marginTop: '0.4rem' }}>
                    {activeMembers.map((m, idx) => (
                      <li key={`${m.name}-${idx}`}>
                        <span className="flex-1">
                          {m.name} <span className="muted">· {m.price} pts</span>
                        </span>
                        {m.shareCardPath && (
                          <a className="button secondary sm"
                             href={m.shareCardPath} download={`${m.name}-card.png`}>
                            Share card
                          </a>
                        )}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            );
          })
        )}
      </section>
    </div>
  );
}
