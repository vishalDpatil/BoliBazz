import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { api, type Credentials } from '../../api';
import { copyText } from '../copyText';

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
        <span className="brand-wordmark">Boli<span>Bazz</span></span>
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
        await api('/api/v1/auth/logout', { method: 'POST' });
        qc.clear();
        navigate('/login');
      }}
    >
      Sign out
    </button>
  );
}

/** A one-time password shown once, with Copy and WhatsApp share (LLD S3, S9). */
export function TempPassword({ creds, onDone }: { creds: Credentials; onDone: () => void }) {
  const [copied, setCopied] = useState(false);
  const share = `BoliBazz sign-in\nUsername: ${creds.username}\nTemporary password: ${creds.temporaryPassword}\n${location.origin}/login`;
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

export function TeamBadge({ shortCode, logoUrl, size = 'md' }: { shortCode: string; logoUrl: string | null; size?: 'sm' | 'md' }) {
  const cls = size === 'sm' ? 'badge sm' : 'badge';
  const dim = size === 'sm' ? 32 : 44;
  return logoUrl
    ? <img className={cls} src={logoUrl} alt="" width={dim} height={dim} />
    : <span className={cls} aria-hidden>{shortCode}</span>;
}
