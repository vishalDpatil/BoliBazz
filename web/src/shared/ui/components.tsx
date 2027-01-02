import { useEffect, useRef, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { api, ApiError, type ActionLink, type Credentials } from '../../api';
import { copyText } from '../copyText';
import { Modal } from './Modal';

/** Stadium-broadcast brand crest + wordmark. */
export function BrandMark({ subtitle }: { subtitle?: string }) {
  return (
    <span className="brand-mark">
      <span className="brand-crest" aria-hidden>
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
          <path d="M12 2L4 6v6c0 5 3.4 9.3 8 10 4.6-.7 8-5 8-10V6l-8-4z" />
          <path d="M9 12l2 2 4-4" />
        </svg>
      </span>
      <span>
        <span className="brand-wordmark">Boli<span>Buzz</span></span>
        {subtitle && <span className="muted" style={{ display: 'block', fontSize: '0.72rem', lineHeight: 1.1 }}>{subtitle}</span>}
      </span>
    </span>
  );
}

/** Sign-out button shared between organizer shell and scorer home. */
export function SignOutButton() {
  const qc = useQueryClient();
  const navigate = useNavigate();
  return (
    <button
      className="secondary sm"
      onClick={async () => {
        try {
          await api('/api/v1/auth/logout', { method: 'POST' });
        } catch {
          // Always clear local state and return to sign-in even if the network call fails.
        } finally {
          qc.clear();
          navigate('/login');
        }
      }}
    >
      Sign out
    </button>
  );
}

/** A one-time password shown once, with Copy and WhatsApp share (LLD S3, S9). */
export function TempPassword({ creds, onDone }: { creds: Credentials; onDone: () => void }) {
  const [copied, setCopied] = useState(false);
  const share = `BoliBuzz sign-in\nUsername: ${creds.username}\nTemporary password: ${creds.temporaryPassword}\n${location.origin}/login`;
  return (
    <div className="card card-elevated" role="dialog" aria-label="Temporary password" style={{ borderColor: 'rgba(251, 191, 36, 0.45)' }}>
      <div className="card-header">
        <div>
          <div className="eyebrow" style={{ color: 'var(--gold)' }}>One-time credentials</div>
          <p style={{ margin: '0.2rem 0 0' }}>
            <strong>{creds.username}</strong>: temporary password (shown once)
          </p>
        </div>
        <span className="status-pill warn">Shown once</span>
      </div>
      <div style={{ marginBottom: '0.85rem' }}>
        <p className="code" style={{ margin: 0 }}>{creds.temporaryPassword}</p>
      </div>
      <div className="btn-row">
        <button
          onClick={async () => {
            const ok = await copyText(share);
            if (ok) {
              setCopied(true);
              setTimeout(() => setCopied(false), 2000);
            }
          }}
        >
          {copied ? 'Copied!' : 'Copy'}
        </button>
        <a className="button secondary" href={`https://wa.me/?text=${encodeURIComponent(share)}`} target="_blank" rel="noreferrer">
          Share on WhatsApp
        </a>
        <button className="secondary" onClick={onDone}>Done</button>
      </div>
    </div>
  );
}

/** A one-time setup or reset link shown once inside a non-dismissable modal, with Copy link, Copy message, and WhatsApp share. */
export function ActionLinkDialog({ link, onDone }: { link: ActionLink; onDone: () => void }) {
  const [copyState, setCopyState] = useState<'idle' | 'link' | 'message' | 'failedLink' | 'failedMessage'>('idle');
  const [shared, setShared] = useState(false);
  const timerRef = useRef<number | null>(null);

  const safePath = link.path.startsWith('/') ? link.path : `/${link.path}`;
  const fullUrl = `${window.location.origin}${safePath}`;
  const isSetup = link.purpose === 'SETUP';
  const share = isSetup
    ? `BoliBuzz organizer account ready\nUsername: ${link.username}\nSet your password here (valid 24h, one-time use):\n${fullUrl}`
    : `BoliBuzz password reset\nUsername: ${link.username}\nReset your password here (valid 24h, one-time use):\n${fullUrl}`;

  useEffect(() => () => {
    if (timerRef.current !== null) window.clearTimeout(timerRef.current);
  }, []);

  async function copy(text: string, kind: 'link' | 'message') {
    if (timerRef.current !== null) window.clearTimeout(timerRef.current);
    const ok = await copyText(text);
    if (ok) setShared(true);
    setCopyState(ok ? kind : kind === 'link' ? 'failedLink' : 'failedMessage');
    timerRef.current = window.setTimeout(() => setCopyState('idle'), 2500);
  }

  return (
    <Modal
      title={isSetup ? 'Setup link' : 'Reset link'}
      onClose={onDone}
      dismissable={false}
      className="app-modal-plain"
    >
      <div className="card card-elevated" style={{ width: 'min(520px, 100%)', margin: 0, borderColor: 'rgba(217, 155, 54, 0.55)' }}>
        <div className="card-header">
          <div>
            <div className="eyebrow" style={{ color: 'var(--gold)' }}>
              {isSetup ? 'One-time setup link' : 'One-time reset link'}
            </div>
            <p style={{ margin: '0.2rem 0 0' }}>
              <strong>@{link.username}</strong>: share this link (valid for 24 hours, shown once)
            </p>
          </div>
          <span className="status-pill warn">Shown once</span>
        </div>
        <div style={{ marginBottom: '0.85rem' }}>
          <input
            type="text"
            readOnly
            aria-label={isSetup ? 'One-time setup URL' : 'One-time reset URL'}
            className="code"
            value={fullUrl}
            onFocus={(e) => e.currentTarget.select()}
            style={{ width: '100%', margin: 0, fontSize: '0.85rem' }}
          />
        </div>
        {!shared && (
          <p className="muted" style={{ margin: '0 0 0.85rem', fontSize: '0.84rem' }}>
            Copy or share this link before closing — it will not be shown again.
          </p>
        )}
        <div className="btn-row">
          <button type="button" onClick={() => copy(fullUrl, 'link')}>
            {copyState === 'link' ? 'Link copied!' : copyState === 'failedLink' ? 'Copy failed — select manually' : 'Copy link'}
          </button>
          <button type="button" className="secondary" onClick={() => copy(share, 'message')}>
            {copyState === 'message' ? 'Message copied!' : copyState === 'failedMessage' ? 'Copy failed' : 'Copy message'}
          </button>
          <a
            className="button secondary"
            href={`https://wa.me/?text=${encodeURIComponent(share)}`}
            target="_blank"
            rel="noreferrer"
            onClick={() => setShared(true)}
          >
            Share on WhatsApp
          </a>
          <button type="button" className="secondary" onClick={onDone}>Done</button>
        </div>
      </div>
    </Modal>
  );
}

export function TeamBadge({ shortCode, logoUrl, size = 'md' }: { shortCode: string; logoUrl: string | null; size?: 'sm' | 'md' }) {
  const cls = size === 'sm' ? 'badge sm' : 'badge';
  const dim = size === 'sm' ? 32 : 44;
  return logoUrl
    ? <img className={cls} src={logoUrl} alt="" width={dim} height={dim} />
    : <span className={cls} aria-hidden>{shortCode}</span>;
}

export function QueryErrorNotice({ error, fallback, retry }: { error: Error; fallback: string; retry: () => void }) {
  return (
    <div className="alert error">
      <p role="alert">{error instanceof ApiError ? error.message : fallback}</p>
      <button type="button" className="secondary" onClick={retry}>Retry</button>
    </div>
  );
}
