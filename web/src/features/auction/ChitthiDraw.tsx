import { QRCodeSVG } from 'qrcode.react';
import { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { api, newKey, type SquadView } from '../../api';
import { downloadDrawPoster } from './drawPoster';
import './chitthi.css';

type Player = { id: string; name: string; approvedRole: string | null; isCaptain?: boolean };
type Pick = { owner: string; team: string | null; captain: string | null };
type ManualRow = { teamId: string; owner: string; captainId: string };
type Draw = {
  version: number;
  stage: 'SETUP' | 'OWNER' | 'TEAM' | 'CAPTAIN' | 'REVEAL' | 'COMPLETE';
  manual: boolean;
  owners: string[];
  teams: string[];
  captains: string[];
  current: Pick | null;
  saved: Pick[];
};

export function ChitthiDraw({ tid, teams, players, savedOwnerNames, registeredOwners }: {
  tid: string; teams: SquadView[]; players: Player[]; savedOwnerNames?: string[];
  registeredOwners?: { id: string; name: string; photoUrl: string | null }[];
}) {
  const [open, setOpen] = useState(false);
  const [names, setNames] = useState('');
  const [manual, setManual] = useState(false);
  const [captains, setCaptains] = useState<string[]>([]);
  const [manualRows, setManualRows] = useState<ManualRow[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [invitation, setInvitation] = useState<{ url: string; version: number }>();
  const [motion, setMotion] = useState(true);
  const [ownersDirty, setOwnersDirty] = useState(false);
  const stage = useRef<HTMLDivElement>(null);
  const qc = useQueryClient();
  const path = `/api/v1/tournaments/${tid}/captain-draw`;
  const query = useQuery({ queryKey: ['draw', tid], queryFn: () => api<Draw>(path), enabled: open, refetchInterval: invitation ? 2500 : false });
  const draw = query.data;
  const ownerList = registeredOwners ?? [];
  const hasRegisteredOwners = ownerList.length > 0;
  const owners = hasRegisteredOwners && !ownersDirty
    ? ownerList.map(o => o.name.trim()).filter(Boolean)
    : names.split('\n').map(n => n.trim()).filter(Boolean);
  const active = teams.flatMap(t => t.members.filter(m => m.status === 'ACTIVE'));
  const sides = teams.filter(t => !t.members.some(m => m.status === 'ACTIVE'));
  const allApproved = players.filter(p => p.approvedRole && !active.some(m => m.applicantId === p.id));
  const captainOnly = allApproved.filter(p => p.isCaptain);
  const hasCaptains = captainOnly.length > 0;
  const pool = hasCaptains ? captainOnly : allApproved;
  const selectedValidCaptains = captains.filter(id => allApproved.some(p => p.id === id));
  const uniqueOwners = new Set(owners.map(n => n.toLowerCase())).size === owners.length;
  const valid = sides.length > 0 && owners.length === sides.length && selectedValidCaptains.length === sides.length
    && uniqueOwners;
  const ownerPhoto = (ownerName: string) => ownerList.find(o => o.name.trim().toLowerCase() === ownerName.trim().toLowerCase())?.photoUrl ?? null;

  useEffect(() => {
    if (!open || ownersDirty || !draw || draw.stage !== 'SETUP') return;
    if (hasRegisteredOwners) {
      setNames(ownerList.map(o => o.name.trim()).filter(Boolean).join('\n'));
      return;
    }
    const savedNames = (savedOwnerNames ?? []).map(n => n.trim()).filter(Boolean);
    if (savedNames.length > 0) {
      setNames(savedNames.join('\n'));
    }
  }, [open, ownersDirty, draw, hasRegisteredOwners, ownerList, savedOwnerNames]);

  useEffect(() => {
    if (!open || !manual || !draw || draw.stage !== 'SETUP') return;
    if (manualRows.length !== sides.length && sides.length > 0) {
      setManualRows(sides.map((t, i) => ({
        teamId: t.teamId,
        owner: ownerList[i]?.name ?? owners[i] ?? '',
        captainId: pool[i]?.id ?? '',
      })));
    }
  }, [open, manual, draw, sides.length, manualRows.length]);

  useEffect(() => {
    if (hasRegisteredOwners && sides.length > 0 && ownerList.length >= sides.length && !open) {
      setOpen(true);
    }
  }, [hasRegisteredOwners, ownerList.length, sides.length]);

  const manualValid = manualRows.length === sides.length && sides.length > 0
    && manualRows.every(r => r.teamId && r.owner.trim() && r.captainId)
    && new Set(manualRows.map(r => r.teamId)).size === sides.length
    && new Set(manualRows.map(r => r.owner.trim().toLowerCase())).size === sides.length
    && new Set(manualRows.map(r => r.captainId)).size === sides.length;

  async function saveManualRegistry() {
    if (!draw || busy || !manualValid) return;
    setBusy(true);
    setError('');
    try {
      const next = await api<Draw>(path + '/manual-registry', {
        method: 'POST',
        headers: { 'If-Match': String(draw.version), 'Idempotency-Key': newKey() },
        body: { entries: manualRows.map(r => ({ teamId: r.teamId, owner: r.owner.trim(), captainId: r.captainId })) },
      });
      qc.setQueryData(['draw', tid], next);
      await qc.invalidateQueries({ queryKey: ['squads', tid] });
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not save the manual draw registry.');
      await query.refetch();
    } finally {
      setBusy(false);
    }
  }

  useEffect(() => {
    if (!open || !draw || draw.stage !== 'SETUP') return;
    if (hasCaptains && selectedValidCaptains.length === 0 && captainOnly.length === sides.length && sides.length > 0) {
      setCaptains(captainOnly.map(p => p.id));
    }
  }, [open, draw, hasCaptains, captainOnly, sides.length, selectedValidCaptains.length]);
  const side = (id: string) => teams.find(t => t.teamId === id)?.teamName ?? 'Team unavailable';
  const player = (id: string) => players.find(p => p.id === id)?.name ?? 'Player unavailable';
  const current = draw?.current;
  const label = draw?.stage === 'OWNER' ? 'owner' : draw?.stage === 'TEAM' ? 'team' : 'captain';
  const choices = draw?.stage === 'OWNER' ? draw.owners : draw?.stage === 'TEAM' ? draw.teams : draw?.captains ?? [];

  async function invite() {
    if (!draw || busy) return;
    setError('');
    setBusy(true);
    try {
      const result = await api<{ token: string }>(path + '/invitations', {
        method: 'POST', headers: { 'If-Match': String(draw.version), 'Idempotency-Key': newKey() },
      });
      const url = new URL('/owner-draw/' + encodeURIComponent(tid), window.location.origin);
      url.hash = result.token;
      setInvitation({ url: url.href, version: draw.version });
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Could not create the invitation.');
    } finally {
      setBusy(false);
    }
  }

  async function send(action: string, choice?: string) {
    if (!draw || busy) return;
    setInvitation(undefined);
    setBusy(true);
    setError('');
    try {
      const next = await api<Draw>(path, {
        method: 'POST',
        headers: { 'If-Match': String(draw.version), 'Idempotency-Key': newKey() },
        body: action === 'START' ? { action, owners, captains: selectedValidCaptains, manual } : { action, choice },
      });
      qc.setQueryData(['draw', tid], next);
      if (action === 'CLOSE') { setCaptains([]); setNames(''); setOwnersDirty(false); }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Check the latest draw before retrying.');
      await query.refetch();
    } finally {
      if (action === 'REVEAL') await qc.invalidateQueries({ queryKey: ['squads', tid] });
      setBusy(false);
    }
  }

  return <details className="card" open={open} onToggle={e => setOpen(e.currentTarget.open)}>
    <summary>Chitthi draw · <span lang="mr">चिठ्ठी सोडत</span></summary>
    {error && <p role="alert">{error}</p>}
    {query.isError && <button onClick={() => query.refetch()}>Reload draw</button>}
    {query.isLoading && <p>Loading draw…</p>}
    {draw?.stage === 'SETUP' && <>
      <h3>Prepare the three bowls</h3>
      {draw.saved?.length > 0 && <p>Already assigned owners · {draw.saved.map(p => p.owner).join(', ')}</p>}
      <p>{sides.length} available teams · {sides.map(t => t.teamName).join(', ')}</p>
      <label>Draw mode
        <select value={manual ? 'manual' : 'digital'} onChange={e => setManual(e.target.value === 'manual')}>
          <option value="digital">Digital draw</option><option value="manual">Record physical slips</option>
        </select>
      </label>
      {manual && hasRegisteredOwners && sides.length > 0 ? (
        <div style={{ marginTop: '0.75rem' }}>
          <p className="muted" style={{ fontSize: '0.88rem', marginTop: 0 }}>
            Select each physical slip mapping (Team → Owner → Captain) and save the full registry at once.
          </p>
          {pool.length === 0 ? (
            <p className="muted" style={{ fontSize: '0.88rem' }}>
              No approved players available. Approve your players/captains in Applicants first.
            </p>
          ) : (
            <div style={{ display: 'grid', gap: '0.6rem', marginBottom: '0.85rem' }}>
              {manualRows.map((row, idx) => {
                const pic = row.owner ? ownerPhoto(row.owner) : null;
                return (
                  <div key={idx} className="row" style={{ gap: '0.6rem', flexWrap: 'wrap', alignItems: 'center', padding: '0.55rem 0.7rem', border: '1px solid var(--line)', borderRadius: '0.65rem' }}>
                    <span className="status-pill" style={{ minWidth: 32, textAlign: 'center' }}>#{idx + 1}</span>
                    <label style={{ flex: 1, minWidth: 140, margin: 0, fontSize: '0.8rem' }}>
                      Team name
                      <select
                        aria-label={`Draw ${idx + 1} team`}
                        value={row.teamId}
                        onChange={e => setManualRows(prev => prev.map((r, i) => i === idx ? { ...r, teamId: e.target.value } : r))}
                      >
                        <option value="">Select team…</option>
                        {sides.map(t => (
                          <option key={t.teamId} value={t.teamId}>{t.teamName}</option>
                        ))}
                      </select>
                    </label>
                    <div className="row" style={{ flex: 1, minWidth: 160, gap: '0.45rem', flexWrap: 'nowrap', alignItems: 'flex-end' }}>
                      {pic && <img src={pic} alt="" style={{ width: 32, height: 32, borderRadius: '50%', objectFit: 'cover', border: '1px solid var(--line)' }} />}
                      <label style={{ flex: 1, margin: 0, fontSize: '0.8rem' }}>
                        Owner name
                        <select
                          aria-label={`Draw ${idx + 1} owner`}
                          value={row.owner}
                          onChange={e => setManualRows(prev => prev.map((r, i) => i === idx ? { ...r, owner: e.target.value } : r))}
                        >
                          <option value="">Select owner…</option>
                          {ownerList.map(o => (
                            <option key={o.id} value={o.name}>{o.name}</option>
                          ))}
                        </select>
                      </label>
                    </div>
                    <label style={{ flex: 1, minWidth: 150, margin: 0, fontSize: '0.8rem' }}>
                      Captain name
                      <select
                        aria-label={`Draw ${idx + 1} captain`}
                        value={row.captainId}
                        onChange={e => setManualRows(prev => prev.map((r, i) => i === idx ? { ...r, captainId: e.target.value } : r))}
                      >
                        <option value="">Select captain…</option>
                        {pool.map(p => (
                          <option key={p.id} value={p.id}>{p.name} · {p.isCaptain ? 'Captain' : p.approvedRole}</option>
                        ))}
                      </select>
                    </label>
                  </div>
                );
              })}
            </div>
          )}
          {!manualValid && sides.length > 0 && (
            <p className="muted" role="status" style={{ fontSize: '0.85rem' }}>
              Select a unique team, owner, and captain for all {sides.length} rows.
            </p>
          )}
          <button disabled={!manualValid || busy} onClick={saveManualRegistry}>
            {busy ? 'Saving…' : 'Register all & save mapping'}
          </button>
        </div>
      ) : <>
      <label>Owner names (one unique name per line)
        <textarea rows={4} value={names} onChange={e => { setNames(e.target.value); setOwnersDirty(true); }} />
      </label>
      <fieldset className="draw-pool">
        <legend>Choose captains · {selectedValidCaptains.length}/{sides.length}</legend>
        {hasCaptains && (
          <p className="muted" style={{ margin: '0.25rem 0 0.5rem', fontSize: '0.85rem' }}>
            Showing captains uploaded from Excel — other players are not required here.
          </p>
        )}
        {pool.length === 0 ? (
          <p className="muted" style={{ margin: '0.25rem 0', fontSize: '0.88rem' }}>
            No approved players available. Approve your players/captains in Applicants first.
          </p>
        ) : pool.map(p => <label key={p.id}>
          <input type="checkbox" checked={selectedValidCaptains.includes(p.id)}
            disabled={!selectedValidCaptains.includes(p.id) && selectedValidCaptains.length >= sides.length}
            onChange={e => setCaptains(e.target.checked
              ? [...selectedValidCaptains, p.id]
              : selectedValidCaptains.filter(c => c !== p.id))} />
          {p.name} · {p.isCaptain ? 'Captain' : p.approvedRole}
        </label>)}
      </fieldset>
      <p>Choose one owner and one approved captain per team. Captains assigned here are added to their teams at base price and will not appear in the auction bidding.</p>
      {!valid && sides.length > 0 && (
        <p className="muted" role="status" style={{ fontSize: '0.85rem' }}>
          {owners.length !== sides.length
            ? `Enter ${sides.length} owner name${sides.length === 1 ? '' : 's'} (currently ${owners.length}).`
            : !uniqueOwners
              ? 'Each owner name must be unique.'
              : `Select ${sides.length} captain${sides.length === 1 ? '' : 's'} (currently ${selectedValidCaptains.length}).`}
        </p>
      )}
      <button disabled={!valid || busy} onClick={() => send('START')}>Lock participants and start</button>
      </>}
    </>}
    {draw && draw.stage !== 'SETUP' && <div ref={stage} className={'chitthi' + (motion ? ' animate' : '')}>
      <div className="btn-row">
        {document.fullscreenEnabled && <button className="secondary" onClick={() =>
          document.fullscreenElement ? document.exitFullscreen() : stage.current?.requestFullscreen()}>Toggle full screen</button>}
        <button className="secondary" aria-pressed={!motion} onClick={() => setMotion(!motion)}>Skip animations</button>
      </div>
      <div aria-live="polite">
        <h2>{draw.stage === 'COMPLETE' ? 'Allocation complete' : draw.stage === 'REVEAL' ? 'Team reveal' : 'Select ' + label}</h2>
        {current?.team && (
          <div className="draw-reveal">
            <span>{current.captain ? 'Captain selected' : 'Team selected'}</span>
            <strong>{current.captain ? player(current.captain) : side(current.team)}</strong>
            <small>{current.captain ? side(current.team) : current.owner}</small>
          </div>
        )}
        <div className="bowls">
          {[current?.owner, current?.team && side(current.team), current?.captain && player(current.captain)].map((name, i) =>
            <div key={i}><strong key={name}>{name ?? ['Owner', 'Team', 'Captain'][i]}</strong></div>)}
        </div>
      </div>
      {draw.stage === 'REVEAL' ? <>
        <p>Saving fills one squad place, counts the captain’s role and deducts the base price.</p>
        <button disabled={busy} onClick={() => send('REVEAL')}>Save allocation</button>
      </> : draw.stage !== 'COMPLETE' && <div className="btn-row">
        {draw.manual ? choices.map(id =>
          <button key={id} disabled={busy} onClick={() => send(draw.stage, id)}>
            {draw.stage === 'OWNER' ? id : draw.stage === 'TEAM' ? side(id) : player(id)}
          </button>) : <button disabled={busy} onClick={() => send(draw.stage)}>Draw {label}</button>}
      </div>}
      {!draw.manual && (draw.stage === 'TEAM' || draw.stage === 'CAPTAIN') && (
        <div className="card">
          <button className="secondary" disabled={busy} onClick={invite}>Invite {current?.owner} to draw</button>
          {invitation?.version === draw.version && <>
            <p>Scan or share this single-use link with {current?.owner}. It expires in five minutes.</p>
            <QRCodeSVG value={invitation.url} marginSize={4} title="Owner draw invitation" />
            <input aria-label="Owner invitation link" readOnly value={invitation.url}
              onFocus={event => event.target.select()} />
          </>}
        </div>
      )}
      <ol>{draw.saved.map(p => (
        <li key={p.team ?? p.owner} style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
          {ownerPhoto(p.owner) && <img src={ownerPhoto(p.owner)!} alt="" style={{ width: 28, height: 28, borderRadius: '50%', objectFit: 'cover' }} />}
          <span>{p.owner} → {p.team && side(p.team)} · {p.captain && player(p.captain)}</span>
        </li>
      ))}</ol>
      {draw.stage === 'COMPLETE' && (
        <p className="muted" style={{ fontSize: '0.88rem' }}>
          Assigned captains are now in their team squads at base price and will not appear in auction bidding.
        </p>
      )}
      {draw.saved.length > 0 && (
        <button
          type="button"
          className="secondary"
          onClick={() => downloadDrawPoster(
            'Chitthi Draw Reveal',
            draw.saved.map(p => ({
              owner: p.owner,
              teamName: p.team ? side(p.team) : 'Team',
              captainName: p.captain ? player(p.captain) : 'Captain',
            })),
          )}
        >
          Download poster
        </button>
      )}
      {draw.stage !== 'COMPLETE' && <button className="secondary" disabled={busy} onClick={() => {
        if (window.confirm('Close the draw and discard unfinished selections? Saved captains stay assigned.')) send('CLOSE');
      }}>Close draw</button>}
    </div>}
  </details>;
}
