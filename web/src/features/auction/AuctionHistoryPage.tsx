import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { api, type AuctionEventView } from '../../api';
import { EVENT_LABEL } from './shared';
import './auction.css';

const PAGE_SIZE = 500;

function eventTone(type: string): string {
  if (type === 'SOLD' || type === 'AUTOMATIC_SALE' || type === 'AUCTION_FINISHED') return 'ok';
  if (type === 'BID_BLOCKED' || type === 'PLAYER_WITHDRAWN' || type === 'UNSOLD') return 'bad';
  if (type === 'BID_UNDONE' || type === 'TOPUP' || type === 'REPLACEMENT') return 'warn';
  return '';
}

/** S19: auction history, organizer. Filterable by type, team, amount, actor, time (AC-RND-06). LLD §B.6.
 * Pages through `afterSeq` (same cursor the viewer screens use) so a large tournament's full history loads,
 * instead of silently stopping at the first page. */
export function AuctionHistoryPage() {
  const { tid } = useParams();
  const [events, setEvents] = useState<AuctionEventView[]>([]);
  const [loading, setLoading] = useState(false);
  const [hasMore, setHasMore] = useState(true);
  const seqRef = useRef(0);

  const loadMore = useCallback(async () => {
    if (!tid) return;
    setLoading(true);
    try {
      const page = await api<AuctionEventView[]>(`/api/v1/tournaments/${tid}/auction/history?afterSeq=${seqRef.current}&limit=${PAGE_SIZE}`);
      if (page.length > 0) seqRef.current = page[page.length - 1].seq;
      setEvents((prev) => [...prev, ...page]);
      setHasMore(page.length === PAGE_SIZE);
    } finally {
      setLoading(false);
    }
  }, [tid]);

  useEffect(() => {
    seqRef.current = 0;
    setEvents([]);
    setHasMore(true);
    loadMore();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tid]);

  const [type, setType] = useState('');
  const [team, setTeam] = useState('');
  const [actor, setActor] = useState('');
  const [minAmount, setMinAmount] = useState('');

  const types = useMemo(() => [...new Set(events.map((e) => e.type))].sort(), [events]);
  const teams = useMemo(() => [...new Set(events.map((e) => e.teamName).filter(Boolean))].sort(), [events]);
  const actors = useMemo(() => [...new Set(events.map((e) => e.actorType))].sort(), [events]);

  const filtered = events.filter((e) =>
    (!type || e.type === type) &&
    (!team || e.teamName === team) &&
    (!actor || e.actorType === actor) &&
    (!minAmount || (e.amount ?? 0) >= Number(minAmount)));

  return (
    <div className="auction-shell match-ops-screen auction-history-screen">
      <div className="card">
        <div className="row spread" style={{ marginBottom: '0.8rem' }}>
          <h2 style={{ margin: 0 }}>Auction Event Log</h2>
          <span className="broadcast-pill neutral">{filtered.length} events</span>
        </div>
        <div className="filter-bar" style={{ marginBottom: 0 }}>
          <div className="field" style={{ margin: 0 }}>
            <label htmlFor="f-type">Type</label>
            <select id="f-type" value={type} onChange={(e) => setType(e.target.value)}>
              <option value="">All</option>
              {types.map((t) => <option key={t} value={t}>{EVENT_LABEL[t] ?? t}</option>)}
            </select>
          </div>
          <div className="field" style={{ margin: 0 }}>
            <label htmlFor="f-team">Team</label>
            <select id="f-team" value={team} onChange={(e) => setTeam(e.target.value)}>
              <option value="">All</option>
              {teams.map((t) => <option key={t} value={t}>{t}</option>)}
            </select>
          </div>
          <div className="field" style={{ margin: 0 }}>
            <label htmlFor="f-actor">Actor</label>
            <select id="f-actor" value={actor} onChange={(e) => setActor(e.target.value)}>
              <option value="">All</option>
              {actors.map((a) => <option key={a} value={a}>{a}</option>)}
            </select>
          </div>
          <div className="field" style={{ margin: 0 }}>
            <label htmlFor="f-amount">Min amount</label>
            <input id="f-amount" type="number" value={minAmount} onChange={(e) => setMinAmount(e.target.value)} />
          </div>
        </div>
      </div>

      {filtered.length === 0 ? (
        <div className="card">
          <p className="muted" style={{ margin: 0 }}>No events match this filter.</p>
        </div>
      ) : (
        <div className="card" style={{ padding: '0.5rem 1rem' }}>
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Event</th>
                  <th>Details</th>
                  <th className="num">Amount</th>
                  <th className="num">Time</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((e) => {
                  const tone = eventTone(e.type);
                  const details = [e.applicantName, e.teamName, e.message].filter(Boolean).join(' · ');
                  return (
                    <tr key={e.seq}>
                      <td>
                        <span className={`status-pill${tone ? ` ${tone}` : ''}`}>
                          {EVENT_LABEL[e.type] ?? e.type}
                        </span>
                      </td>
                      <td>{details || <span className="muted">—</span>}</td>
                      <td className="num mono-num">
                        {e.amount != null ? `${e.amount.toLocaleString('en-IN')} pts` : <span className="muted">—</span>}
                      </td>
                      <td className="num muted" style={{ fontSize: '0.8rem', whiteSpace: 'nowrap' }}>
                        {new Date(e.at).toLocaleString('en-IN')}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {hasMore && (
        <div>
          <button type="button" onClick={loadMore} disabled={loading}>
            {loading ? 'Loading…' : 'Load more'}
          </button>
        </div>
      )}
    </div>
  );
}
