import { useRef, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { copyText } from '../../shared/copyText';

export function ViewerShare({ code, name }: { code: string; name: string }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [notice, setNotice] = useState('');
  const url = new URL('/v/' + encodeURIComponent(code), location.origin).href;
  const message = name + ' · Watch live on BoliBuzz';

  async function share() {
    try {
      await navigator.share({ title: name, text: message, url });
    } catch (error) {
      if (!(error instanceof DOMException && error.name === 'AbortError')) {
        setNotice('Could not share. Copy the link instead.');
      }
    }
  }

  return (
    <>
      <button className="secondary sm" type="button" onClick={() => { setNotice(''); dialog.current?.showModal(); }}>
        <svg width="18" height="18" viewBox="0 0 24 24" stroke="currentColor" strokeWidth="2" fill="none" aria-hidden>
          <circle cx="5" cy="12" r="3"/><circle cx="18" cy="5" r="3"/><circle cx="18" cy="19" r="3"/>
          <path d="M8 11l7-5M8 13l7 5"/>
        </svg>
        Share
      </button>
      <dialog ref={dialog} className="viewer-share" aria-label="Share tournament">
        <form method="dialog" className="row spread"><strong>Share tournament</strong><button className="secondary">Close</button></form>
        <h2>{name}</h2>
        <QRCodeSVG value={url} title="Scan to watch" size={200} marginSize={4} fgColor="#101B38" />
        <p>Scan to watch or enter <strong>{code}</strong></p>
        <input readOnly aria-label="Viewer link" value={url} onFocus={e => e.target.select()} />
        <div className="btn-row">
          {typeof navigator.share === 'function' && <button type="button" onClick={share}>Share link</button>}
          <button type="button" onClick={async () => setNotice(await copyText(url) ? 'Link copied.' : 'Select and copy the viewer link above.')}>Copy link</button>
          <a className="button secondary" href={'https://wa.me/?text=' + encodeURIComponent(message + ' ' + url)} target="_blank" rel="noreferrer">WhatsApp</a>
        </div>
        <p role="status">{notice}</p>
      </dialog>
    </>
  );
}
