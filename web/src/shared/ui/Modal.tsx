import { useEffect, useRef, type ReactNode } from 'react';

/** Native modal supplies focus containment and makes the rest of the page inert. */
export function Modal({
  title,
  children,
  onClose,
  busy = false,
  dismissable = true,
  className = '',
}: {
  title: string;
  children: ReactNode;
  onClose: () => void;
  busy?: boolean;
  dismissable?: boolean;
  className?: string;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const dialog = ref.current!;
    const previous = document.activeElement as HTMLElement | null;
    if (!dialog.open) dialog.showModal();
    return () => {
      if (dialog.open) dialog.close();
      previous?.focus();
    };
  }, []);
  return (
    <dialog
      ref={ref}
      className={className ? `app-modal ${className}` : 'app-modal'}
      aria-label={title}
      onCancel={(event) => {
        event.preventDefault();
        if (dismissable && !busy) onClose();
      }}
      onClick={(event) => {
        if (dismissable && !busy && event.target === event.currentTarget) onClose();
      }}
    >
      {children}
    </dialog>
  );
}
