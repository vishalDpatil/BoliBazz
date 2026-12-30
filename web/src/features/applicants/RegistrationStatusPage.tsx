import { useState, type FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, type RegistrationStatus } from '../../api';

function roleText(bat: boolean, bowl: boolean): string {
  if (bat && bowl) return 'All-Rounder';
  if (bat) return 'Batsman';
  if (bowl) return 'Bowler';
  return 'Player';
}

function statusPillClass(status: string): string {
  if (status === 'APPROVED' || status === 'PAYMENT_VERIFIED') return 'status-pill live';
  if (status === 'REJECTED' || status === 'RELEASED' || status === 'WITHDRAWN') return 'status-pill';
  return 'status-pill';
}

/** Private returning payment-status lookup for one applicant (token sent via header, never in URL path/query). */
export function RegistrationStatusPage() {
  const { token } = useParams();
  const initialReceipt = typeof window !== 'undefined' ? window.location.hash.replace(/^#/, '').trim() : '';
  const [receipt, setReceipt] = useState(initialReceipt);
  const [activeReceipt, setActiveReceipt] = useState(initialReceipt);

  const query = useQuery({
    queryKey: ['registration-status', token, activeReceipt],
    queryFn: () =>
      api<RegistrationStatus>(`/api/v1/register/${encodeURIComponent(token ?? '')}/status`, {
        headers: { 'X-Status-Token': activeReceipt },
      }),
    enabled: Boolean(token && activeReceipt),
    retry: false,
  });

  function lookup(e: FormEvent) {
    e.preventDefault();
    const cleaned = receipt.trim();
    if (!cleaned) return;
    if (typeof window !== 'undefined') {
      window.location.hash = cleaned;
    }
    setActiveReceipt(cleaned);
  }

  return (
    <main className="page narrow public-form-screen registration-screen">
      <div className="hero-banner" style={{ marginBottom: '1rem' }}>
        <div className="eyebrow">Private Registration Receipt</div>
        <h1 style={{ margin: '0.15rem 0 0' }}>Payment &amp; approval status</h1>
      </div>

      {!activeReceipt ? (
        <form className="card card-elevated" onSubmit={lookup}>
          <div className="field">
            <label htmlFor="status-receipt">Receipt code</label>
            <input
              id="status-receipt"
              value={receipt}
              onChange={(e) => setReceipt(e.target.value)}
              placeholder="Paste the private receipt code from your confirmation screen"
              required
            />
          </div>
          <button type="submit" style={{ width: '100%' }}>Check status</button>
          <p className="muted" style={{ margin: '0.75rem 0 0', fontSize: '0.85rem' }}>
            New player? <Link to={`/r/${encodeURIComponent(token ?? '')}`}>Go to registration form</Link>
          </p>
        </form>
      ) : query.isLoading ? (
        <section className="card card-elevated"><p role="status" className="muted">Checking status…</p></section>
      ) : query.error ? (
        <section className="card card-elevated">
          <div className="alert error" role="alert">
            {query.error instanceof ApiError
              ? query.error.message
              : 'Could not check your registration status right now.'}
          </div>
          <button type="button" className="secondary" onClick={() => setActiveReceipt('')}>Try another code</button>
        </section>
      ) : query.data ? (
        <section className="card card-elevated">
          <div className="row spread" style={{ marginBottom: '0.6rem', gap: '0.5rem' }}>
            <h2 style={{ margin: 0 }}>{query.data.playerName}</h2>
            <span className={statusPillClass(query.data.status)}>{query.data.statusLabel}</span>
          </div>
          <p style={{ marginTop: 0 }}>{query.data.message}</p>
          <dl className="grid2" style={{ margin: '0.75rem 0 0' }}>
            <div>
              <dt className="muted">Declared role</dt>
              <dd style={{ margin: 0 }}>{roleText(query.data.declaredBatting, query.data.declaredBowling)}</dd>
            </div>
            <div>
              <dt className="muted">Jersey size</dt>
              <dd style={{ margin: 0 }}>{query.data.jerseySize}</dd>
            </div>
            {query.data.registrationFeeInr > 0 && (
              <div>
                <dt className="muted">Registration fee</dt>
                <dd style={{ margin: 0 }}>₹{query.data.registrationFeeInr.toLocaleString('en-IN')} cash</dd>
              </div>
            )}
            <div>
              <dt className="muted">Submitted</dt>
              <dd style={{ margin: 0 }}>{new Date(query.data.submittedAt).toLocaleDateString('en-IN')}</dd>
            </div>
            {query.data.paymentVerifiedAt && (
              <div>
                <dt className="muted">Payment confirmed</dt>
                <dd style={{ margin: 0 }}>{new Date(query.data.paymentVerifiedAt).toLocaleDateString('en-IN')}</dd>
              </div>
            )}
            {query.data.approvedAt && (
              <div>
                <dt className="muted">Approved</dt>
                <dd style={{ margin: 0 }}>{new Date(query.data.approvedAt).toLocaleDateString('en-IN')}</dd>
              </div>
            )}
          </dl>
          <div className="btn-row" style={{ marginTop: '1rem' }}>
            <button type="button" className="secondary" onClick={() => query.refetch()}>Refresh status</button>
          </div>
        </section>
      ) : null}
    </main>
  );
}
