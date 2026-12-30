import { useState, type FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, api, submitMultipart, type RegisterResult, type RegistrationInfo } from '../../api';

import { QueryErrorNotice } from '../../shared/ui/components';

const JERSEY_SIZES = Array.from({ length: 18 }, (_, i) => String(24 + i * 2));

/** S11/S12: the public registration form (BR-REG-01, 02, 06). No sign-in; the link token is the only key. */
export function RegistrationFormPage() {
  const { token } = useParams();
  const info = useQuery({
    queryKey: ['registration', token],
    queryFn: () => api<RegistrationInfo>(`/api/v1/register/${encodeURIComponent(token ?? '')}`),
    retry: false,
  });
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [declaredBatting, setDeclaredBatting] = useState(false);
  const [declaredBowling, setDeclaredBowling] = useState(false);
  const [submittedBy, setSubmittedBy] = useState<'SELF' | 'HELPER'>('SELF');
  const [photo, setPhoto] = useState<File | null>(null);
  const [photoPreview, setPhotoPreview] = useState<string | null>(null);
  const [jerseySize, setJerseySize] = useState('38');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<RegisterResult | null>(null);
  const [copied, setCopied] = useState(false);

  if (info.error instanceof ApiError && info.error.status === 404) {
    return (
      <main className="page narrow public-form-screen registration-screen">
        <h1>Registration</h1>
        <div className="alert error" role="alert">This registration link isn't active. Check it with the organizer.</div>
      </main>
    );
  }
  if (!info.data && info.error) return <main className="page narrow"><QueryErrorNotice error={info.error}
    fallback="Could not load registration. Check your connection and try again." retry={info.refetch} /></main>;
  if (!info.data) return <p className="page muted">Loading…</p>;

  if (result) {
    const statusUrl = result.statusToken
      ? `/r/${encodeURIComponent(token ?? '')}/status#${result.statusToken}`
      : null;
    const fullStatusUrl = statusUrl && typeof window !== 'undefined'
      ? `${window.location.origin}${statusUrl}`
      : statusUrl;
    return (
      <main className="page narrow public-form-screen registration-screen">
        <div className="hero-banner" style={{ marginBottom: '1rem' }}>
          <div className="eyebrow">Player Registration</div>
          <h1 style={{ margin: '0.15rem 0 0' }}>{info.data.tournamentName}</h1>
        </div>
        <div className="card card-elevated">
          <h2>Registration status</h2>
          <p className="tick" style={{ fontSize: '1.1rem', marginTop: 0 }}>✓ {result.message}</p>
          {info.data.registrationFeeInr > 0 && (
            <p><strong>Payment verification pending.</strong> Pay the organizer ₹{info.data.registrationFeeInr.toLocaleString('en-IN')} in cash.</p>
          )}
          <p className="muted" style={{ marginBottom: statusUrl ? '0.85rem' : 0 }}>
            The organizer will confirm your payment and let you know once you're approved.
          </p>
          {statusUrl && (
            <div style={{ borderTop: '1px solid var(--line)', paddingTop: '0.85rem' }}>
              <p style={{ margin: '0 0 0.5rem', fontSize: '0.9rem' }}>
                <strong>Save your private status link</strong> to check payment confirmation and approval anytime:
              </p>
              <div className="btn-row">
                <Link className="button" to={statusUrl}>Check payment status</Link>
                {fullStatusUrl && (
                  <button
                    type="button"
                    className="secondary"
                    onClick={() => {
                      navigator.clipboard?.writeText(fullStatusUrl).then(() => setCopied(true)).catch(() => {});
                    }}
                  >
                    {copied ? 'Link copied' : 'Copy private link'}
                  </button>
                )}
              </div>
            </div>
          )}
        </div>
      </main>
    );
  }

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (!declaredBatting && !declaredBowling) {
      setError('Declare batting, bowling, or both.');
      return;
    }
    if (info.data!.photoRequired && !photo) {
      setError('Add a photo to submit your application.');
      return;
    }
    setSubmitting(true);
    try {
      const r = await submitMultipart<RegisterResult>(`/api/v1/register/${encodeURIComponent(token ?? '')}`, {
        name, phone, declaredBatting: String(declaredBatting), declaredBowling: String(declaredBowling), submittedBy, jerseySize,
      }, photo);
      setResult(r);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not submit. Please try again.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="page narrow public-form-screen registration-screen">
      <div className="hero-banner" style={{ marginBottom: '1rem' }}>
        <div className="row spread" style={{ marginBottom: '0.25rem' }}>
          <div className="eyebrow">Player Registration · Active Pool</div>
          <span className="status-pill live"><span className="live-dot" aria-hidden /> Open</span>
        </div>
        <h1 style={{ margin: '0.15rem 0 0.4rem' }}>{info.data.tournamentName}</h1>
        <p className="muted" style={{ margin: 0 }}>
          Registration fee: <strong style={{ color: 'var(--gold, var(--amber))' }}>₹{info.data.registrationFeeInr.toLocaleString('en-IN')}</strong> in cash, paid to the organizer after you submit.
        </p>
      </div>
      {error && <div className="alert error" role="alert">{error}</div>}
      <form className="card card-elevated" onSubmit={submit}>
        <div className="field">
          <label htmlFor="reg-name">Player's name</label>
          <input id="reg-name" value={name} onChange={(e) => setName(e.target.value)} required minLength={2} maxLength={60} placeholder="Full name" />
        </div>
        <div className="field">
          <label htmlFor="reg-phone">Phone number</label>
          <input id="reg-phone" type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} required
                 inputMode="numeric" autoComplete="tel" placeholder="10-digit mobile number" />
        </div>
        <fieldset className="field" style={{ border: '1px solid var(--line-strong)', borderRadius: 12, padding: '0.85rem 0.95rem', background: 'rgba(19, 28, 49, 0.45)' }}>
          <legend style={{ fontWeight: 700, padding: '0 0.4rem', fontSize: '0.88rem', color: 'var(--cyan)' }}>Playing Role &amp; Skills (choose at least one)</legend>
          <div className="row" style={{ gap: '0.75rem' }}>
            <label className="row" style={{
              flex: 1, fontWeight: 600, marginBottom: 0, padding: '0.55rem 0.75rem', borderRadius: 10, cursor: 'pointer',
              border: declaredBatting ? '1px solid var(--green-2)' : '1px solid var(--line)',
              background: declaredBatting ? 'var(--green-bg)' : 'var(--card-2)',
            }}>
              <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={declaredBatting}
                     onChange={(e) => setDeclaredBatting(e.target.checked)} /> Batting
            </label>
            <label className="row" style={{
              flex: 1, fontWeight: 600, marginBottom: 0, padding: '0.55rem 0.75rem', borderRadius: 10, cursor: 'pointer',
              border: declaredBowling ? '1px solid var(--cyan)' : '1px solid var(--line)',
              background: declaredBowling ? 'var(--cyan-bg)' : 'var(--card-2)',
            }}>
              <input type="checkbox" style={{ width: 'auto', minHeight: 'auto' }} checked={declaredBowling}
                     onChange={(e) => setDeclaredBowling(e.target.checked)} /> Bowling
            </label>
          </div>
          <p className="muted" style={{ fontSize: '0.8rem', margin: '0.45rem 0 0' }}>
            Role preview: <strong style={{ color: 'var(--ink)' }}>
              {declaredBatting && declaredBowling ? 'All-Rounder' : declaredBatting ? 'Batsman' : declaredBowling ? 'Bowler' : 'Select skill(s)'}
            </strong>
          </p>
        </fieldset>
        <div className="grid2">
          <div className="field">
            <label htmlFor="reg-size">Kit / Jersey size</label>
            <select id="reg-size" value={jerseySize} onChange={(e) => setJerseySize(e.target.value)}>
              {JERSEY_SIZES.map((sz) => (
                <option key={sz} value={sz}>{sz}</option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="reg-who">Who is filling this in?</label>
            <select id="reg-who" value={submittedBy} onChange={(e) => setSubmittedBy(e.target.value as 'SELF' | 'HELPER')}>
              <option value="SELF">The player</option>
              <option value="HELPER">A helper, on the player's behalf</option>
            </select>
          </div>
        </div>
        <div className="field">
          <label htmlFor="reg-photo">Photo{info.data.photoRequired ? '' : ' (optional)'}</label>
          <input id="reg-photo" type="file" accept="image/jpeg,image/png,image/webp" capture="environment"
                 onChange={(e) => {
                   const f = e.target.files?.[0] ?? null;
                   setPhoto(f);
                   setPhotoPreview(f ? URL.createObjectURL(f) : null);
                 }} required={info.data.photoRequired} />
          {photoPreview && (
            <div style={{ marginTop: '0.6rem', display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
              <img src={photoPreview} alt="Player preview" style={{ width: 56, height: 56, borderRadius: 12, objectFit: 'cover', border: '2px solid var(--cyan)' }} />
              <span className="muted" style={{ fontSize: '0.82rem' }}>Photo ready for auction card</span>
            </div>
          )}
          <p className="muted" style={{ fontSize: '0.85rem', marginBottom: 0 }}>
            Your photo will be visible to viewers once you're approved. It stays private until then.
          </p>
        </div>
        <button type="submit" disabled={submitting} style={{ width: '100%' }}>
          {submitting ? 'Submitting…' : 'Submit application'}
        </button>
        <p className="muted" style={{ fontSize: '0.85rem', margin: '0.75rem 0 0', textAlign: 'center' }}>
          Already registered? <Link to={`/r/${encodeURIComponent(token ?? '')}/status`}>Check payment status</Link>
        </p>
      </form>
    </main>
  );
}
