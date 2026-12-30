import { QRCodeSVG } from 'qrcode.react';
import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { api, newKey, type SquadView } from '../../api';
import { downloadDrawPoster } from './drawPoster';
import './chitthi.css';

type Player = { id: string; name: string; approvedRole: string | null };
type Pick = { owner: string; team: string | null; captain: string | null };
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

export function ChitthiDraw({ tid, teams, players }: { tid: string; teams: SquadView[]; players: Player[] }) {
  const [open, setOpen] = useState(false);
  const [names, setNames] = useState('');
  const [manual, setManual] = useState(false);
  const [captains, setCaptains] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [invitation, setInvitation] = useState<{ url: string; version: number }>();
  const [motion, setMotion] = useState(true);
  const stage = useRef<HTMLDivElement>(null);
  const qc = useQueryClient();
  const path = `/api/v1/tournaments/${tid}/captain-draw`;
  const query = useQuery({ queryKey: ['draw', tid], queryFn: () => api<Draw>(path), enabled: open, refetchInterval: invitation ? 2500 : false });
  const draw = query.data;
  const owners = names.split('\n').map(n => n.trim()).filter(Boolean);
  const active = teams.flatMap(t => t.members.filter(m => m.status === 'ACTIVE'));
  const sides = teams.filter(t => !t.members.some(m => m.status === 'ACTIVE'));
  const pool = players.filter(p => p.approvedRole && !active.some(m => m.applicantId === p.id));
  const valid = sides.length > 0 && owners.length === sides.length && captains.length === sides.length
    && new Set(owners.map(n => n.toLowerCase())).size === owners.length
    && captains.every(id => pool.some(p => p.id === id));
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
        body: action === 'START' ? { action, owners, captains, manual } : { action, choice },
      });
      qc.setQueryData(['draw', tid], next);
      if (action === 'CLOSE') { setCaptains([]); setNames(''); }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Check the latest draw before retrying.');
      await query.refetch();
    } finally {
      if (action === 'REVEAL') await qc.invalidateQueries({ queryKey: ['squads', tid] });
      setBusy(false);
    }
  }

  return <details className="card" onToggle={e => setOpen(e.currentTarget.open)}>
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
      <label>Owner names (one unique name per line)
        <textarea rows={4} value={names} onChange={e => setNames(e.target.value)} />
      </label>
      <fieldset className="draw-pool">
        <legend>Choose captains · {captains.length}/{sides.length}</legend>
        {pool.map(p => <label key={p.id}>
          <input type="checkbox" checked={captains.includes(p.id)}
            disabled={!captains.includes(p.id) && captains.length >= sides.length}
            onChange={e => setCaptains(e.target.checked ? [...captains, p.id] : captains.filter(c => c !== p.id))} />
          {p.name} · {p.approvedRole}
        </label>)}
      </fieldset>
      <p>Choose one owner and one approved captain per team. An owner can also be a captain.</p>
      <button disabled={!valid || busy} onClick={() => send('START')}>Lock participants and start</button>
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
      <ol>{draw.saved.map(p => <li key={p.team}>{p.owner} → {p.team && side(p.team)} · {p.captain && player(p.captain)}</li>)}</ol>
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
