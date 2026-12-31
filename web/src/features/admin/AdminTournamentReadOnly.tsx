import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api, type Rules } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { QueryErrorNotice } from '../../shared/ui/components';
import { SECTIONS, type FieldDef } from '../setup/rulesSchema';

type Row = Record<string, unknown>;

const endpoints: Record<string, { title: string; subtitle: string; endpoint: string }> = {
  setup: {
    title: 'Tournament settings',
    subtitle: 'Read-only summary of the rules configured by the organizer.',
    endpoint: 'rules',
  },
  teams: {
    title: 'Teams',
    subtitle: 'Registered teams and their short codes.',
    endpoint: 'teams',
  },
  applicants: {
    title: 'Applicants',
    subtitle: 'Player registrations and approval status.',
    endpoint: 'applicants',
  },
  auction: {
    title: 'Auction',
    subtitle: 'Current auction status and round.',
    endpoint: 'auction',
  },
  squads: {
    title: 'Squads',
    subtitle: 'Team rosters and remaining purse balances.',
    endpoint: 'squads',
  },
  fixtures: {
    title: 'Fixtures',
    subtitle: 'Scheduled matches, courts, and current status.',
    endpoint: 'fixtures',
  },
};

const humanLabel = (key: string) =>
  key
    .replace(/([A-Z])/g, ' $1')
    .replaceAll('_', ' ')
    .replace(/^./, (c) => c.toUpperCase());

const humanEnum = (value: string) =>
  value
    .toLowerCase()
    .replaceAll('_', ' ')
    .replace(/^./, (c) => c.toUpperCase());

function statusTone(status: string): 'ok' | 'warn' | 'bad' | 'live' | '' {
  const s = status.toUpperCase();
  if (s === 'LIVE' || s === 'SUPER_OVER') return 'live';
  if (s === 'APPROVED' || s === 'OFFICIAL' || s === 'COMPLETED' || s === 'ACTIVE' || s === 'SOLD' || s === 'CONFIRMED') return 'ok';
  if (s === 'AWAITING_CONFIRMATION' || s === 'PENDING' || s === 'APPLIED' || s === 'PAYMENT_SUBMITTED' || s === 'PAUSED' || s === 'SUSPENDED' || s === 'INNINGS2_SUSPENDED' || s === 'UNDER_CORRECTION') return 'warn';
  if (s === 'REJECTED' || s === 'WITHDRAWN' || s === 'UNSOLD' || s === 'RETURNED' || s === 'CANCELLED' || s === 'RELEASED') return 'bad';
  return '';
}

function formatRuleValue(def: FieldDef, value: unknown): string {
  if (value == null || value === '') return '—';
  if (def.kind === 'bool') return value ? 'Yes' : 'No';
  if (def.kind === 'select') {
    const match = def.options.find(([code]) => code === String(value));
    return match ? match[1] : humanEnum(String(value));
  }
  if (def.kind === 'pattern' && Array.isArray(value)) {
    return value.length > 0 ? value.join('-') : '—';
  }
  return String(value);
}

function display(value: unknown): string {
  if (value == null || value === '') return '—';
  if (typeof value === 'boolean') return value ? 'Yes' : 'No';
  if (Array.isArray(value)) return value.length > 0 ? value.map(display).join(', ') : '—';
  if (typeof value === 'object') {
    const item = value as Row;
    return String(item.name ?? item.playerName ?? item.teamName ?? '—');
  }
  return String(value).replaceAll('_', ' ');
}

function StatusBadge({ value }: { value: unknown }) {
  if (value == null || value === '') return <>—</>;
  const text = String(value);
  return <span className={`status-pill ${statusTone(text)}`}>{humanEnum(text)}</span>;
}

function Header({ title, subtitle }: { title: string; subtitle: string }) {
  return (
    <div className="admin-ro-header">
      <div>
        <h2>{title}</h2>
        <p className="muted">{subtitle}</p>
      </div>
      <span className="status-pill warn">Read-only</span>
    </div>
  );
}

function SetupRulesView({ rules, viewer }: { rules: Row; viewer?: string }) {
  const draft = rules as unknown as Rules;
  const knownKeys = new Set<string>();
  const groups = SECTIONS
    .filter((s) => !s.show || s.show(draft))
    .map((s) => {
      s.fields.forEach((f) => knownKeys.add(f.key));
      const fields = s.fields
        .filter((f) => f.key in rules)
        .filter((f) => f.key !== 'bowlingPattern' || draft.bowlingPatternType === 'CUSTOM')
        .filter((f) => f.key !== 'roundRobin' || draft.format !== 'KNOCKOUT')
        .filter((f) => f.key !== 'playoffFormat' || draft.format === 'LEAGUE_PLAYOFFS')
        .filter((f) => f.key !== 'soloRunCounting' || draft.lastBatterPlaysAlone === true);
      return { title: s.title, fields };
    })
    .filter((g) => g.fields.length > 0);

  const extraEntries = Object.entries(rules).filter(([key]) => !knownKeys.has(key));

  return (
    <div className="admin-ro-stack">
      <section className="card">
        <Header title={endpoints.setup.title} subtitle={endpoints.setup.subtitle} />
        {viewer && (
          <div className="btn-row" style={{ marginTop: '0.25rem' }}>
            <a className="button secondary sm" href={viewer} target="_blank" rel="noreferrer">Open live viewer</a>
          </div>
        )}
      </section>

      <div className="admin-ro-sections">
        {groups.map((group) => (
          <section key={group.title} className="card admin-ro-group">
            <h3>{group.title}</h3>
            <dl className="admin-ro-dl">
              {group.fields.map((f) => (
                <div key={f.key} className="admin-ro-item">
                  <dt>{f.label}</dt>
                  <dd>{formatRuleValue(f, rules[f.key])}</dd>
                </div>
              ))}
            </dl>
          </section>
        ))}

        {extraEntries.length > 0 && (
          <section className="card admin-ro-group">
            <h3>Other details</h3>
            <dl className="admin-ro-dl">
              {extraEntries.map(([key, value]) => (
                <div key={key} className="admin-ro-item">
                  <dt>{humanLabel(key)}</dt>
                  <dd>{display(value)}</dd>
                </div>
              ))}
            </dl>
          </section>
        )}
      </div>
    </div>
  );
}

/** Admin inspections never mount organizer forms or their mutation handlers. */
export function AdminTournamentReadOnly({ tid, section, viewerCode }: {
  tid: string; section: string; viewerCode?: string;
}) {
  const config = endpoints[section];
  const [search, setSearch] = useState('');
  const query = useQuery({
    queryKey: ['admin-inspect', tid, section],
    queryFn: () => api<unknown>(`/api/v1/tournaments/${tid}/${config!.endpoint}`),
    enabled: Boolean(config),
  });
  const viewer = viewerCode ? `/v/${encodeURIComponent(viewerCode)}` : undefined;
  const q = search.trim().toLowerCase();

  if (!config) {
    return (
      <section className="card">
        <h2>Read-only tournament access</h2>
        <p className="muted">
          Only the organizer can change tournament settings, access credentials, lineups, scoring, or results.
        </p>
        <div className="btn-row">
          {viewer && <a className="button" href={viewer}>View tournament and scorecards</a>}
          <Link className="button secondary" to={`/t/${tid}/setup`}>Back to settings</Link>
        </div>
      </section>
    );
  }

  if (query.error) {
    return <QueryErrorNotice error={query.error} fallback="Could not load tournament details." retry={query.refetch} />;
  }
  if (!query.data) {
    return <p role="status" className="muted">Loading tournament details…</p>;
  }

  if (section === 'setup') {
    const rules = (query.data as { rules: Row }).rules ?? {};
    return <SetupRulesView rules={rules} viewer={viewer} />;
  }

  if (section === 'auction') {
    const state = query.data as Row;
    return (
      <section className="card">
        <Header title={config.title} subtitle={config.subtitle} />
        <div className="stat-grid" style={{ marginTop: '0.5rem' }}>
          <div className="stat-card">
            <div className="muted" style={{ fontSize: '0.78rem', marginBottom: '0.25rem' }}>Status</div>
            <StatusBadge value={state.status} />
          </div>
          <div className="stat-card">
            <div className="muted" style={{ fontSize: '0.78rem', marginBottom: '0.25rem' }}>Round</div>
            <div style={{ fontWeight: 700, fontSize: '1.15rem' }}>{display(state.round)}</div>
          </div>
        </div>
        {viewer && (
          <div className="btn-row" style={{ marginTop: '1rem' }}>
            <a className="button secondary sm" href={viewer} target="_blank" rel="noreferrer">View live tournament</a>
          </div>
        )}
      </section>
    );
  }

  const rows = (Array.isArray(query.data) ? query.data : [query.data]) as Row[];

  if (section === 'teams') {
    const filtered = rows.filter((row) =>
      !q
      || display(row.name).toLowerCase().includes(q)
      || display(row.shortCode).toLowerCase().includes(q));
    return (
      <section className="card">
        <Header title={config.title} subtitle={config.subtitle} />
        <div className="field">
          <label htmlFor="admin-filter-teams">Filter teams</label>
          <input
            id="admin-filter-teams"
            type="search"
            placeholder="Search teams…"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>
        <div className="table-scroll">
          <table className="data-table">
            <thead>
              <tr>
                <th>#</th>
                <th>Team</th>
                <th>Code</th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((row, index) => (
                <tr key={String(row.id ?? index)}>
                  <td className="muted">{display(row.position)}</td>
                  <td><strong>{display(row.name)}</strong></td>
                  <td><span className="mono">{display(row.shortCode)}</span></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {filtered.length === 0 && <p className="muted" style={{ marginBottom: 0 }}>No matching records.</p>}
      </section>
    );
  }

  if (section === 'applicants') {
    const statusCounts = rows.reduce<Record<string, number>>((acc, row) => {
      const key = String(row.status ?? 'UNKNOWN').toUpperCase();
      acc[key] = (acc[key] ?? 0) + 1;
      return acc;
    }, {});
    const filtered = rows.filter((row) =>
      !q
      || display(row.name).toLowerCase().includes(q)
      || display(row.status).toLowerCase().includes(q)
      || display(row.approvedRole).toLowerCase().includes(q));
    return (
      <section className="card">
        <Header title={config.title} subtitle={config.subtitle} />
        {rows.length > 0 && (
          <div className="admin-ro-summary" aria-label="Applicant status summary">
            <span className="status-pill">{rows.length} total</span>
            {Object.entries(statusCounts).map(([status, count]) => (
              <span key={status} className={`status-pill ${statusTone(status)}`}>
                {count} {humanEnum(status).toLowerCase()}
              </span>
            ))}
          </div>
        )}
        <div className="field">
          <label htmlFor="admin-filter-applicants">Filter applicants</label>
          <input
            id="admin-filter-applicants"
            type="search"
            placeholder="Search by name, status, or role…"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>
        <div className="table-scroll">
          <table className="data-table">
            <thead>
              <tr>
                <th>Player</th>
                <th>Status</th>
                <th>Role</th>
                <th>Jersey</th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((row, index) => {
                const roleKey = String(row.approvedRole ?? '');
                return (
                  <tr key={String(row.id ?? index)}>
                    <td><strong>{display(row.name)}</strong></td>
                    <td><StatusBadge value={row.status} /></td>
                    <td>{ROLE_LABEL[roleKey] ?? display(row.approvedRole)}</td>
                    <td>{display(row.jerseySize)}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
        {filtered.length === 0 && <p className="muted" style={{ marginBottom: 0 }}>No matching records.</p>}
      </section>
    );
  }

  if (section === 'squads') {
    const filtered = rows.filter((row) =>
      !q
      || display(row.teamName).toLowerCase().includes(q)
      || display(row.members).toLowerCase().includes(q));
    return (
      <section className="card">
        <Header title={config.title} subtitle={config.subtitle} />
        <div className="field">
          <label htmlFor="admin-filter-squads">Filter squads</label>
          <input
            id="admin-filter-squads"
            type="search"
            placeholder="Search team or player…"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        </div>
        <div className="admin-ro-squads">
          {filtered.map((row, index) => {
            const members = Array.isArray(row.members) ? row.members : [];
            return (
              <article key={String(row.id ?? row.teamId ?? index)} className="admin-ro-squad-card">
                <div className="admin-ro-squad-head">
                  <strong>{display(row.teamName)}</strong>
                  <span className="muted">
                    {members.length} {members.length === 1 ? 'player' : 'players'} · Purse left: <strong>{display(row.purseRemaining)}</strong>
                  </span>
                </div>
                {members.length === 0 ? (
                  <p className="muted" style={{ margin: 0 }}>No players assigned yet.</p>
                ) : (
                  <ul className="admin-ro-member-list">
                    {members.map((member, mIndex) => (
                      <li key={mIndex}>{display(member)}</li>
                    ))}
                  </ul>
                )}
              </article>
            );
          })}
        </div>
        {filtered.length === 0 && <p className="muted" style={{ marginBottom: 0 }}>No matching records.</p>}
      </section>
    );
  }

  // fixtures
  const filtered = rows.filter((row) =>
    !q
    || display(row.slotLabel).toLowerCase().includes(q)
    || display(row.homeTeam).toLowerCase().includes(q)
    || display(row.awayTeam).toLowerCase().includes(q)
    || display(row.status).toLowerCase().includes(q)
    || display(row.court).toLowerCase().includes(q));
  return (
    <section className="card">
      <Header title={config.title} subtitle={config.subtitle} />
      <div className="field">
        <label htmlFor="admin-filter-fixtures">Filter fixtures</label>
        <input
          id="admin-filter-fixtures"
          type="search"
          placeholder="Search team, status, or court…"
          value={search}
          onChange={(event) => setSearch(event.target.value)}
        />
      </div>
      <div className="table-scroll">
        <table className="data-table">
          <thead>
            <tr>
              <th>Match</th>
              <th>Teams</th>
              <th>Status</th>
              <th>When</th>
              <th>Court</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((row, index) => {
              const when = [row.date, row.time].filter(Boolean).map(display).join(' · ') || '—';
              return (
                <tr key={String(row.id ?? index)}>
                  <td className="muted">{display(row.slotLabel)}</td>
                  <td><strong>{display(row.homeTeam)}</strong> vs <strong>{display(row.awayTeam)}</strong></td>
                  <td><StatusBadge value={row.status} /></td>
                  <td>{when}</td>
                  <td>{display(row.court)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      {filtered.length === 0 && <p className="muted" style={{ marginBottom: 0 }}>No matching records.</p>}
      {viewer && (
        <div className="btn-row" style={{ marginTop: '0.9rem' }}>
          <a className="button secondary sm" href={viewer} target="_blank" rel="noreferrer">View live tournament</a>
        </div>
      )}
    </section>
  );
}
