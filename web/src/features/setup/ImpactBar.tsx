import type { Impact, Preview } from '../../api';

const fmt = (n: number | null | undefined) => (n == null ? '–' : n.toLocaleString('en-IN'));

function ImpactValue({ k, value, changes }: { k: string; value: number | null; changes: Preview['changes'] }) {
  const c = changes[k];
  return (
    <strong
      className={c ? 'changed' : undefined}
      style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontVariantNumeric: 'tabular-nums' }}
    >
      {c ? `${fmt(c[0] as number | null)} → ${fmt(c[1] as number | null)}` : fmt(value)}
    </strong>
  );
}

function ImpactRow({ label, k, value, changes }: { label: string; k: string; value: number | null; changes: Preview['changes'] }) {
  return (
    <>
      <dt>{label}</dt>
      <dd><ImpactValue k={k} value={value} changes={changes} /></dd>
    </>
  );
}

export function ImpactBar({
  impact,
  changes,
  blockingCount,
  archived,
  busy = false,
  onSave,
  statusMessage,
}: {
  impact: Impact;
  changes: Preview['changes'];
  blockingCount: number;
  archived: boolean;
  busy?: boolean;
  onSave: () => void;
  statusMessage?: { kind: 'ok' | 'error' | 'warn'; text: string } | null;
}) {
  const hasChanges = Object.keys(changes).length > 0;
  return (
    <aside
      className="impact"
      aria-label="Impact"
      style={{
        background: 'linear-gradient(180deg, var(--card-elevated, var(--card-2)) 0%, var(--card) 100%)',
        borderTop: hasChanges ? '2px solid var(--green-2)' : '1px solid var(--line)',
        padding: '0.75rem 1rem',
      }}
    >
      {/* A small bar on phones so the form stays visible; tap to see every number. */}
      <details>
        <summary aria-live="polite" style={{ gap: '0.5rem 0.9rem' }}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
            <span className="muted" style={{ fontSize: '0.82rem', textTransform: 'uppercase', letterSpacing: '0.05em' }}>Players</span>
            <ImpactValue k="requiredPool" value={impact.requiredPool} changes={changes} />
          </span>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
            <span className="muted" style={{ fontSize: '0.82rem', textTransform: 'uppercase', letterSpacing: '0.05em' }}>Matches</span>
            <ImpactValue k="totalMatches" value={impact.totalMatches} changes={changes} />
          </span>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}>
            <span className="muted" style={{ fontSize: '0.82rem', textTransform: 'uppercase', letterSpacing: '0.05em' }}>Purse</span>
            <ImpactValue k="auctionPoints" value={impact.auctionPoints} changes={changes} />
          </span>
          <span className="muted" style={{ fontSize: '0.85rem', fontWeight: 600 }}>Details</span>
        </summary>
        <dl style={{ borderTop: '1px solid var(--line)', paddingTop: '0.6rem', marginTop: '0.5rem', rowGap: '0.35rem' }}>
          <ImpactRow label="Players needed in the auction" k="requiredPool" value={impact.requiredPool} changes={changes} />
          {impact.rolePool && (
            <>
              <dt>Batsmen / Bowlers / All-rounders</dt>
              <dd style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", fontVariantNumeric: 'tabular-nums' }}>
                {impact.rolePool.batsman.min}–{impact.rolePool.batsman.max} / {impact.rolePool.bowler.min}–{impact.rolePool.bowler.max} / {impact.rolePool.allRounder.min}–{impact.rolePool.allRounder.max}
              </dd>
            </>
          )}
          {impact.leagueMatches != null && <ImpactRow label="League matches" k="leagueMatches" value={impact.leagueMatches} changes={changes} />}
          {impact.playoffMatches != null && <ImpactRow label="Playoff matches" k="playoffMatches" value={impact.playoffMatches} changes={changes} />}
          {impact.knockoutMatches != null && <ImpactRow label="Knockout matches" k="knockoutMatches" value={impact.knockoutMatches} changes={changes} />}
          <ImpactRow label="Total matches" k="totalMatches" value={impact.totalMatches} changes={changes} />
          <ImpactRow label="Points in the auction" k="auctionPoints" value={impact.auctionPoints} changes={changes} />
          <ImpactRow label="Minimum spend at cheapest price" k="minimumSpend" value={impact.minimumSpend} changes={changes} />
          <ImpactRow label="Bowlers needed per innings" k="bowlersNeeded" value={impact.bowlersNeeded} changes={changes} />
        </dl>
      </details>
      <div className="row spread" style={{ marginTop: '0.65rem' }}>
        <div className="row">
          <button
            onClick={onSave}
            disabled={blockingCount > 0 || archived || busy}
            aria-describedby={blockingCount > 0 ? 'why-disabled' : undefined}
          >
            Save settings
          </button>
          {statusMessage && (
            <span className={`status-pill ${statusMessage.kind === 'ok' ? 'ok' : statusMessage.kind === 'error' ? 'bad' : 'warn'}`} role="status">
              {statusMessage.kind === 'ok' ? '✓ ' : ''}{statusMessage.text}
            </span>
          )}
          {blockingCount > 0 && (
            <span id="why-disabled" className="status-pill bad">
              Fix {blockingCount} problem(s) above to save.
            </span>
          )}
        </div>
        {hasChanges && blockingCount === 0 && !archived && (
          <span className="status-pill ok">Preview updated</span>
        )}
      </div>
    </aside>
  );
}
