# Frontend source: web/src/features/exports

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/exports/ExportsPage.tsx` | 100 |
| `web/src/features/exports/PublicExportsPage.tsx` | 77 |

<!-- FILE: web/src/features/exports/ExportsPage.tsx -->
### `web/src/features/exports/ExportsPage.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type SquadView } from '../../api';
import '../scoring/match-center.css';

/** S33: organizer exports (Squads PDF, organizer-only Excel workbook, team & player share cards). */
export function ExportsPage() {
  const { tid } = useParams();
  const squads = useQuery({
    queryKey: ['squads', tid],
    queryFn: () => api<SquadView[]>(`/api/v1/tournaments/${tid}/squads`),
  });

  return (
    <div>
      <section className="card">
        <p className="mc-eyebrow">Match Center · Exports</p>
        <h2 className="mc-display" style={{ marginTop: 0 }}>Tournament downloads</h2>
        <p className="muted" style={{ marginTop: 0 }}>
          All exports exclude phone numbers, registration fees, refunds, pending applicants, and top-up cash records.
        </p>
        <div className="mc-export-grid">
          <div className="mc-export-card">
            <div>
              <span className="mc-format-badge">PDF</span>
              <h3 style={{ margin: '0.5rem 0 0.25rem' }}>Squads Roster</h3>
              <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>Printable tournament squad sheet for all teams.</p>
            </div>
            <a className="button" href={`/api/v1/tournaments/${tid}/exports/squads.pdf`} download="squads.pdf">
              Download squads PDF
            </a>
          </div>
          <div className="mc-export-card">
            <div>
              <span className="mc-format-badge xlsx">XLSX</span>
              <h3 style={{ margin: '0.5rem 0 0.25rem' }}>Auction Workbook</h3>
              <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>Organizer spreadsheet with squads and auction prices.</p>
            </div>
            <a className="button secondary" href={`/api/v1/tournaments/${tid}/exports/workbook.xlsx`} download="auction-workbook.xlsx">
              Download Excel workbook (.xlsx)
            </a>
          </div>
          <div className="mc-export-card">
            <div>
              <span className="mc-format-badge xlsx">XLSX</span>
              <h3 style={{ margin: '0.5rem 0 0.25rem' }}>Jersey Orders</h3>
              <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>
                3-tab Excel: all players, team-wise size summary matrix, and printable team jersey lists.
              </p>
            </div>
            <a className="button secondary" href={`/api/v1/tournaments/${tid}/exports/jersey-orders.xlsx`} download="jersey-orders.xlsx">
              Download jersey orders (.xlsx)
            </a>
          </div>
        </div>
      </section>

      <section className="card">
        <div className="row spread" style={{ marginBottom: '0.6rem' }}>
          <h2 className="mc-display" style={{ margin: 0 }}>Team &amp; player share cards (PNG)</h2>
          <span className="mc-format-badge">PNG</span>
        </div>
        {!squads.data ? (
          <p className="muted">Loading squads…</p>
        ) : squads.data.length === 0 ? (
          <p className="muted">No teams available yet.</p>
        ) : (
          squads.data.map((team) => (
            <div key={team.teamId} style={{ marginBottom: '1.1rem', paddingBottom: '0.8rem', borderBottom: '1px solid var(--line)' }}>
              <div className="row spread">
                <strong>{team.teamName}</strong>
                <a className="button secondary" href={`/api/v1/tournaments/${tid}/exports/cards/teams/${team.teamId}.png`}
                   download={`${team.teamName}-squad-card.png`}>
                  Team card PNG
                </a>
              </div>
              <ul className="teamlist" style={{ marginTop: '0.4rem' }}>
                {team.members.filter((m) => m.status === 'ACTIVE').map((m) => (
                  <li key={m.memberId}>
                    <span style={{ flex: 1 }}>
                      {m.name} <span className="muted">· {m.price} pts ({m.acquiredVia.toLowerCase()})</span>
                    </span>
                    <a className="button secondary" style={{ minHeight: 36, fontSize: '0.85rem' }}
                       href={`/api/v1/tournaments/${tid}/exports/cards/players/${m.memberId}.png`}
                       download={`${m.name}-card.png`}>
                      Share card
                    </a>
                  </li>
                ))}
                {team.members.filter((m) => m.status === 'ACTIVE').length === 0 && (
                  <li className="muted">No active players yet.</li>
                )}
              </ul>
            </div>
          ))
        )}
      </section>
    </div>
  );
}
```

<!-- FILE: web/src/features/exports/PublicExportsPage.tsx -->
### `web/src/features/exports/PublicExportsPage.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, type PublicSquadView } from '../../api';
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
    <>
      <div className="mc-page-header">
        <div>
          <p className="mc-eyebrow">Match Center · Viewing (read-only)</p>
          <h1 className="mc-display" style={{ margin: 0 }}>Downloads &amp; Share Cards</h1>
        </div>
      </div>
      <section className="card">
        <div className="mc-export-card">
          <div>
            <span className="mc-format-badge">PDF</span>
            <h2 className="mc-display" style={{ margin: '0.5rem 0 0.25rem' }}>Public Squads</h2>
            <p className="muted" style={{ margin: 0 }}>
              Public squads PDF and shareable PNG cards.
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
        {!squads.data ? (
          <p className="muted">Loading squads…</p>
        ) : (
          squads.data.map((team) => (
            <div key={team.teamName} style={{ marginBottom: '1.1rem', paddingBottom: '0.8rem', borderBottom: '1px solid var(--line)' }}>
              <div className="row spread">
                <strong>{team.teamName}</strong>
                {team.teamCardPath && (
                  <a className="button secondary" href={team.teamCardPath} download={`${team.teamName}-squad-card.png`}>
                    Team card PNG
                  </a>
                )}
              </div>
              <ul className="teamlist" style={{ marginTop: '0.4rem' }}>
                {team.members.filter((m) => m.status === 'ACTIVE').map((m, idx) => (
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
            </div>
          ))
        )}
      </section>
    </>
  );
}
```
