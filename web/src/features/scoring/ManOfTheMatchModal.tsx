import { useState } from 'react';
import { Modal } from '../../shared/ui/Modal';

export type MomDisplayData = {
  playerName: string;
  teamName: string;
  mvpPoints: number;
  runs: number;
  wickets: number;
  dots: number;
  manual?: boolean;
  photoUrl?: string | null;
};

function dismissedKey(matchId: string): string {
  return `bolibazz:mom-dismissed:${matchId}`;
}

export function isMomPopupDismissed(matchId: string): boolean {
  try {
    return window.sessionStorage.getItem(dismissedKey(matchId)) === '1';
  } catch {
    return false;
  }
}

export function markMomPopupDismissed(matchId: string): void {
  try {
    window.sessionStorage.setItem(dismissedKey(matchId), '1');
  } catch {
    // Ignore storage errors (private mode / blocked storage).
  }
}

function safeSlug(value: string): string {
  return value.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || 'match';
}

export function momDownloadFilename(playerName: string, matchTitle?: string | null): string {
  const player = safeSlug(playerName);
  const match = matchTitle ? `-${safeSlug(matchTitle)}` : '';
  return `man-of-the-match-${player}${match}.png`;
}

/** Displays only the generated Instagram-ready Man of the Match PNG card with Download and Close actions. */
export function ManOfTheMatchModal({
  mom,
  matchTitle,
  posterUrl,
  onClose,
}: {
  mom: MomDisplayData;
  matchTitle?: string | null;
  winnerName?: string | null;
  posterUrl?: string | null;
  onClose: () => void;
}) {
  const [imageError, setImageError] = useState(false);
  const [retryCount, setRetryCount] = useState(0);
  const filename = momDownloadFilename(mom.playerName, matchTitle);
  const imageSrc = posterUrl
    ? (retryCount > 0 ? `${posterUrl}${posterUrl.includes('?') ? '&' : '?'}retry=${retryCount}` : posterUrl)
    : null;

  return (
    <Modal title="Man of the Match" onClose={onClose} className="app-modal-plain">
      <div
        className="card"
        style={{
          margin: 0,
          width: 'min(92vw, 480px)',
          padding: '0.85rem',
          border: '1px solid var(--gold, #fbbf24)',
          background: 'rgba(10, 15, 28, 0.96)',
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          gap: '0.85rem',
        }}
      >
        {imageSrc && !imageError ? (
          <img
            src={imageSrc}
            alt={`Man of the Match: ${mom.playerName}`}
            onError={() => setImageError(true)}
            style={{
              display: 'block',
              width: '100%',
              height: 'auto',
              maxHeight: '72vh',
              objectFit: 'contain',
              borderRadius: '10px',
            }}
          />
        ) : (
          <div className="muted" role="status" style={{ padding: '2rem 1rem', textAlign: 'center' }}>
            <p style={{ margin: '0 0 0.75rem' }}>Man of the Match poster is not available right now.</p>
            {posterUrl && (
              <button
                type="button"
                className="secondary sm"
                onClick={() => { setImageError(false); setRetryCount((n) => n + 1); }}
              >
                Retry
              </button>
            )}
          </div>
        )}

        <div className="row" style={{ width: '100%', justifyContent: 'center', gap: '0.6rem', flexWrap: 'wrap' }}>
          {imageSrc && !imageError && (
            <a className="button" href={imageSrc} download={filename}>
              Download PNG
            </a>
          )}
          <button type="button" className="secondary" onClick={onClose}>
            Close
          </button>
        </div>
      </div>
    </Modal>
  );
}
