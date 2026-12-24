/** Copy text to clipboard with a textarea fallback for plain HTTP / restricted contexts. */
export async function copyText(text: string): Promise<boolean> {
  if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // Fall through to execCommand fallback.
    }
  }
  try {
    const el = document.createElement('textarea');
    el.value = text;
    el.setAttribute('readonly', '');
    el.style.position = 'fixed';
    el.style.top = '-9999px';
    el.style.left = '-9999px';
    el.style.opacity = '0';
    document.body.appendChild(el);
    try {
      el.focus();
      el.select();
      el.setSelectionRange(0, text.length);
      return document.execCommand('copy');
    } finally {
      el.remove();
    }
  } catch {
    return false;
  }
}
