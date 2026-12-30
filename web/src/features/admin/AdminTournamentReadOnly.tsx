import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api';
import { QueryErrorNotice } from '../../shared/ui/components';

type Row = Record<string, unknown>;
const sections: Record<string, { title: string; endpoint: string; fields: string[] }> = {
  setup: { title: 'Tournament settings', endpoint: 'rules', fields: [] },
  teams: { title: 'Teams', endpoint: 'teams', fields: ['position', 'name', 'shortCode'] },
  applicants: { title: 'Applicants', endpoint: 'applicants', fields: ['name', 'status', 'approvedRole', 'jerseySize'] },
  auction: { title: 'Auction', endpoint: 'auction', fields: ['status', 'round', 'version'] },
  squads: { title: 'Squads', endpoint: 'squads', fields: ['teamName', 'purseRemaining', 'members'] },
  fixtures: { title: 'Fixtures', endpoint: 'fixtures', fields: ['slotLabel', 'homeTeam', 'awayTeam', 'status', 'date', 'time', 'court'] },
};
const label = (key: string) => key.replace(/([A-Z])/g, ' $1').replace(/^./, c => c.toUpperCase());
function display(value: unknown): string {
  if (value == null) return '—';
  if (typeof value === 'boolean') return value ? 'Yes' : 'No';
  if (Array.isArray(value)) return value.map(display).join(', ');
  if (typeof value === 'object') {
    const item = value as Row;
    return String(item.name ?? item.playerName ?? item.teamName ?? '—');
  }
  return String(value).replaceAll('_', ' ');
}

/** Admin inspections never mount organizer forms or their mutation handlers. */
export function AdminTournamentReadOnly({ tid, section, viewerCode }: {
  tid: string; section: string; viewerCode?: string;
}) {
  const config = sections[section];
  const [search, setSearch] = useState('');
  const query = useQuery({
    queryKey: ['admin-inspect', tid, section],
    queryFn: () => api<unknown>(`/api/v1/tournaments/${tid}/${config!.endpoint}`),
    enabled: Boolean(config),
  });
  const viewer = viewerCode ? `/v/${encodeURIComponent(viewerCode)}` : undefined;
  if (!config) return <section className="card">
    <h2>Read-only tournament access</h2>
    <p>Only the organizer can change tournament settings, access credentials, lineups, scoring, or results.</p>
    {viewer && <a className="button" href={viewer}>View tournament and scorecards</a>}
  </section>;
  if (query.error) return <QueryErrorNotice error={query.error} fallback="Could not load tournament details." retry={query.refetch} />;
  if (!query.data) return <p role="status">Loading tournament details…</p>;
  if (section === 'setup') {
    const rules = (query.data as { rules: Row }).rules;
    return <section className="card"><h2>{config.title}</h2><p>Read-only. Settings are managed by the organizer.</p>
      <dl className="stat-grid">{Object.entries(rules).map(([key, value]) => <div key={key}>
        <dt>{label(key)}</dt><dd>{display(value)}</dd>
      </div>)}</dl></section>;
  }
  const rows = (Array.isArray(query.data) ? query.data : [query.data]) as Row[];
  const filtered = rows.filter(row => config.fields.some(key => display(row[key]).toLowerCase().includes(search.toLowerCase())));
  return <section className="card"><h2>{config.title}</h2>
    <p>Read-only. Tournament changes are reserved for the organizer.</p>
    <label>Filter {config.title.toLowerCase()}<input type="search" value={search} onChange={event => setSearch(event.target.value)} /></label>
    <div className="table-scroll"><table className="data-table">
      <thead><tr>{config.fields.map(key => <th key={key}>{label(key)}</th>)}</tr></thead>
      <tbody>{filtered.map((row, index) => <tr key={String(row.id ?? index)}>{config.fields.map(key => <td key={key}>{display(row[key])}</td>)}</tr>)}</tbody>
    </table></div>
    {filtered.length === 0 && <p>No matching records.</p>}
    {viewer && <a className="button secondary" href={viewer}>View live tournament</a>}
  </section>;
}
