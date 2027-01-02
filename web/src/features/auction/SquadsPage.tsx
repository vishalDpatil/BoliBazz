import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import {
  ApiError, api,
  type AuctionStateView, type SquadAlreadyRecorded, type SquadMemberView, type SquadPurseEntryView, type SquadView,
} from '../../api';
import { Modal } from '../../shared/ui/Modal';
import { QueryErrorNotice } from '../../shared/ui/components';
import { ROLE_LABEL } from './shared';
import { ReplacementDialog } from './ReplacementDialog';
import './auction.css';

/** S20: squads, organizer. Per-team cards, purse history drawer, withdraw / find replacement. LLD §B.6. */
export function SquadsPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const auction = useQuery({
    queryKey: ['auction', tid],
    queryFn: () => api<AuctionStateView>(`/api/v1/tournaments/${tid}/auction`),
  });
  const squads = useQuery({
    queryKey: ['squads', tid],
    queryFn: () => api<SquadView[]>(`/api/v1/tournaments/${tid}/squads`),
  });
  const [selectedTeam, setSelectedTeam] = useState<string>('ALL');
  const [purseTeam, setPurseTeam] = useState<{ id: string; name: string } | null>(null);
  const [replaceMember, setReplaceMember] = useState<{ id: string; price: number } | null>(null);
  const [withdrawMember, setWithdrawMember] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const finished = auction.data?.status === 'FINISHED';

  function refresh() {
    qc.invalidateQueries({ queryKey: ['squads', tid] });
  }

  async function withdraw(member: SquadMemberView, reason: string, refundAmount: string) {
    setError(null); setNotice(null);
    try {
      const r = await api<SquadAlreadyRecorded>(`/api/v1/tournaments/${tid}/squads/members/${member.memberId}/withdraw`, {
        method: 'POST', body: { reason: reason || null, refundAmount: refundAmount === '' ? null : Number(refundAmount) },
      });
      setNotice(r.alreadyRecorded ? 'Already withdrawn.' : `${member.name} withdrawn.`);
      setWithdrawMember(null);
      refresh();
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    }
  }

  if (!squads.data) {
    if (squads.error) return <QueryErrorNotice error={squads.error} fallback="Could not load squads." retry={squads.refetch} />;
    return <p className="muted">Loading squads…</p>;
  }

  return (
    <div className="auction-shell match-ops-screen squads-screen">
      {!finished && <div className="alert warn">Withdraw and Find replacement are enabled once the auction finishes.</div>}
      {notice && <p className="tick">✓ {notice}</p>}
      {error && <div className="alert error" role="alert">{error}</div>}

      {squads.data.length > 1 && (
        <div className="row" style={{ gap: '0.4rem', overflowX: 'auto', flexWrap: 'nowrap', scrollbarWidth: 'none', paddingBottom: '0.15rem' }}>
          <button type="button" className={selectedTeam === 'ALL' ? 'sm' : 'secondary sm'} style={{ flexShrink: 0 }} onClick={() => setSelectedTeam('ALL')}>
            All teams ({squads.data.length})
          </button>
          {squads.data.map((t) => (
            <button
              key={t.teamId}
              type="button"
              className={selectedTeam === t.teamId ? 'sm' : 'secondary sm'}
              style={{ flexShrink: 0 }}
              onClick={() => setSelectedTeam(t.teamId)}
            >
              {t.teamName} ({t.members.filter((m) => m.status === 'ACTIVE').length})
            </button>
          ))}
        </div>
      )}

      {squads.data
        .filter((s) => selectedTeam === 'ALL' || s.teamId === selectedTeam)
        .map((s) => {
        const totalAvailable = s.pointsStart + s.topups + s.refunded;
        const pursePct = totalAvailable > 0 ? Math.min(100, Math.round((s.pointsLeft / totalAvailable) * 100)) : 0;
        return (
          <div className="card" key={s.teamId}>
            <div className="squad-card-header">
              <div className="row" style={{ gap: '0.65rem' }}>
                <span className="badge sm" aria-hidden>{s.teamName.charAt(0).toUpperCase()}</span>
                <h2 style={{ margin: 0 }}>{s.teamName}</h2>
              </div>
              <div className="row">
                <a className="button secondary sm" href={`/api/v1/tournaments/${tid}/exports/cards/teams/${s.teamId}.png`}
                   download={`${s.teamName}-squad-card.png`}>Team card</a>
                <button className="secondary sm" onClick={() => setPurseTeam({ id: s.teamId, name: s.teamName })}>Purse history</button>
              </div>
            </div>

            <div className="purse-summary-pills">
              <span className="purse-stat-chip">Start <strong>{s.pointsStart}</strong></span>
              <span className="purse-stat-chip">Top-ups <strong>+{s.topups}</strong></span>
              <span className="purse-stat-chip">Spent <strong>{s.spent}</strong></span>
              <span className="purse-stat-chip">Refunded <strong>+{s.refunded}</strong></span>
              <span className="purse-stat-chip highlight">Left <strong>{s.pointsLeft}</strong></span>
            </div>

            <div className="purse-meter" style={{ marginBottom: '0.85rem' }} aria-hidden>
              <div className="purse-meter-fill" style={{ width: `${pursePct}%` }} />
            </div>

            <ul className="teamlist">
              {s.members.map((m) => (
                <li key={m.memberId}>
                  <div style={{ flex: '1 1 180px', minWidth: 0 }}>
                    <div className="row" style={{ gap: '0.45rem' }}>
                      <strong style={{ overflowWrap: 'anywhere' }}>{m.name}</strong>
                      <span className="role-pill" style={{ margin: 0, padding: '0.15rem 0.6rem', fontSize: '0.75rem' }}>
                        {ROLE_LABEL[m.role] ?? m.role}
                      </span>
                      {m.status === 'WITHDRAWN' && <span className="status-pill bad">Withdrawn</span>}
                    </div>
                    <p className="muted mono-num" style={{ margin: '0.2rem 0 0', fontSize: '0.84rem' }}>
                      {m.price} pts · {m.acquiredVia.toLowerCase()}
                      {m.round != null ? ` · round ${m.round}` : ''}
                    </p>
                  </div>
                  {m.status === 'ACTIVE' && (
                    <div className="row">
                      <a className="button secondary sm"
                         href={`/api/v1/tournaments/${tid}/exports/cards/players/${m.memberId}.png`}
                         download={`${m.name}-card.png`}>
                        Share card
                      </a>
                      <button className="secondary sm" disabled={!finished}
                              onClick={() => setWithdrawMember(withdrawMember === m.memberId ? null : m.memberId)}>
                        Withdraw
                      </button>
                    </div>
                  )}
                  {m.status === 'WITHDRAWN' && (
                    <button className="secondary sm" disabled={!finished} onClick={() => setReplaceMember({ id: m.memberId, price: m.price })}>
                      Find replacement
                    </button>
                  )}
                </li>
              ))}
              {s.members.filter((m) => m.memberId === withdrawMember).map((m) => (
                <WithdrawForm key={m.memberId} member={m} onConfirm={(reason, refund) => withdraw(m, reason, refund)}
                              onCancel={() => setWithdrawMember(null)} />
              ))}
            </ul>
          </div>
        );
      })}

      {purseTeam && <PurseHistoryDrawer tid={tid!} team={purseTeam} onClose={() => setPurseTeam(null)} />}
      {replaceMember && (
        <ReplacementDialog tid={tid!} memberId={replaceMember.id} refundAmount={replaceMember.price}
                           onDone={() => { setReplaceMember(null); refresh(); }} onCancel={() => setReplaceMember(null)} />
      )}
    </div>
  );
}

function WithdrawForm({ member, onConfirm, onCancel }: {
  member: SquadMemberView; onConfirm: (reason: string, refundAmount: string) => void; onCancel: () => void;
}) {
  const [reason, setReason] = useState('');
  const [refundAmount, setRefundAmount] = useState('');
  return (
    <li className="card" style={{ width: '100%', flexDirection: 'column', alignItems: 'stretch', background: 'var(--card-2, #131c31)' }}>
      <p className="muted" style={{ margin: '0 0 0.6rem' }}>Withdraw {member.name}. A different refund amount needs a reason (BR-FEE-02).</p>
      <div className="row">
        <div className="field" style={{ flex: 2, minWidth: 200 }}>
          <label htmlFor={`wd-reason-${member.memberId}`}>Reason</label>
          <input id={`wd-reason-${member.memberId}`} value={reason} onChange={(e) => setReason(e.target.value)}
                 placeholder="Optional unless overriding the refund" />
        </div>
        <div className="field" style={{ minWidth: 160 }}>
          <label htmlFor={`wd-refund-${member.memberId}`}>Refund override (pts)</label>
          <input id={`wd-refund-${member.memberId}`} type="number" min={0} value={refundAmount}
                 onChange={(e) => setRefundAmount(e.target.value)} placeholder="Default amount" />
        </div>
      </div>
      <div className="row">
        <button onClick={() => onConfirm(reason, refundAmount)}>Confirm withdrawal</button>
        <button className="secondary" onClick={onCancel}>Cancel</button>
      </div>
    </li>
  );
}

function PurseHistoryDrawer({ tid, team, onClose }: { tid: string; team: { id: string; name: string }; onClose: () => void }) {
  const q = useQuery({
    queryKey: ['purse-history', tid, team.id],
    queryFn: () => api<SquadPurseEntryView[]>(`/api/v1/tournaments/${tid}/squads/teams/${team.id}/purse-history`),
  });
  return (
    <Modal title={`${team.name} purse history`} onClose={onClose} className="app-modal-plain">
      <div className="card auction-dialog-card">
        <div className="squad-card-header">
          <h3 style={{ margin: 0 }}>{team.name}: purse history</h3>
          <button autoFocus className="secondary sm" onClick={onClose}>Close</button>
        </div>
        {q.error && <QueryErrorNotice error={q.error} fallback="Could not load purse history." retry={q.refetch} />}
        <div className="table-scroll">
          <table className="data-table">
            <thead>
              <tr>
                <th>Entry</th>
                <th className="num">Points</th>
                <th className="num">Time</th>
              </tr>
            </thead>
            <tbody>
              {(q.data ?? []).map((e, i) => (
                <tr key={i}>
                  <td>{e.kind}</td>
                  <td className="num mono-num" style={{ fontWeight: 700, color: e.points >= 0 ? 'var(--emerald, #10b981)' : 'var(--gold, #fbbf24)' }}>
                    {e.points > 0 ? '+' : ''}{e.points}
                  </td>
                  <td className="num muted" style={{ fontSize: '0.8rem', whiteSpace: 'nowrap' }}>
                    {new Date(e.at).toLocaleString('en-IN')}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </Modal>
  );
}
