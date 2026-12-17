import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { Button } from '../Button';
import { Icon } from '../Icon';

function isClosedDetailsDescendant(element: HTMLElement, boundary: HTMLElement): boolean {
  let node: HTMLElement | null = element;
  while (node && node !== boundary) {
    const parent: HTMLElement | null = node.parentElement;
    if (parent instanceof HTMLDetailsElement && !parent.open) {
      const isDirectSummary =
        node.tagName === 'SUMMARY' && parent.querySelector(':scope > summary') === node;
      if (!isDirectSummary) return true;
    }
    node = parent;
  }
  return false;
}

export function Dialog({
  title,
  children,
  onClose,
  drawer = false,
  initialFocus = drawer ? 'heading' : 'safe-action',
  busy = false,
  surfaceId,
  learner = false,
  presentation = 'default',
  headingIcon,
}: {
  title: string;
  children: ReactNode;
  onClose: () => void;
  drawer?: boolean;
  initialFocus?: 'heading' | 'safe-action';
  busy?: boolean;
  surfaceId?: string;
  learner?: boolean;
  presentation?: 'default' | 'learning-pause';
  headingIcon?: ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const closeRef = useRef(onClose);
  closeRef.current = onClose;
  useEffect(() => {
    const returnTo = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const dialog = ref.current!;
    for (const popover of document.querySelectorAll<HTMLDetailsElement>(
      'details.popover-host[open]',
    ))
      popover.open = false;
    dialog.showModal();
    return () => {
      dialog.close();
      if (returnTo?.isConnected) returnTo.focus();
      else document.querySelector<HTMLElement>('main h1')?.focus();
    };
  }, []);
  useEffect(() => {
    // Moving between a form and its confirmation keeps the native dialog open.
    // Transfer focus only for an explicit policy or surface transition.
    const selector = initialFocus === 'heading' ? 'h2' : '[data-safe]';
    ref.current?.querySelector<HTMLElement>(selector)?.focus();
  }, [initialFocus, surfaceId]);
  return (
    <dialog
      ref={ref}
      className={[drawer && 'drawer', presentation === 'learning-pause' && 'dialog-learning-pause']
        .filter(Boolean)
        .join(' ')}
      aria-labelledby={titleId}
      data-surface={surfaceId}
      // Repeated native close requests can make cancel non-cancelable. Keep
      // unresolved saves under explicit control instead of hiding their retry.
      closedby={busy ? 'none' : undefined}
      onKeyDown={(event) => {
        if (event.key !== 'Tab') return;
        const dialogElement = event.currentTarget;
        const controls = [
          ...dialogElement.querySelectorAll<HTMLElement>(
            'button:not(:disabled),a[href],input:not(:disabled),select:not(:disabled),textarea:not(:disabled),summary,[tabindex="0"]',
          ),
        ].filter(
          (element) =>
            element.getClientRects().length > 0 &&
            !element.closest('[hidden],[inert]') &&
            !isClosedDetailsDescendant(element, dialogElement),
        );
        const first = controls[0];
        const last = controls.at(-1);
        if (!first || !last) return;
        if (
          event.shiftKey &&
          (document.activeElement === first || document.activeElement === dialogElement)
        ) {
          event.preventDefault();
          last.focus();
        }
        if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault();
          first.focus();
        }
      }}
      onCancel={(e) => {
        e.preventDefault();
        if (!busy) closeRef.current();
      }}
    >
      <div className="dialog-heading">
        {headingIcon ? (
          <div className="dialog-title">
            {headingIcon}
            <h2 id={titleId} tabIndex={initialFocus === 'heading' ? -1 : undefined}>
              {title}
            </h2>
          </div>
        ) : (
          <h2 id={titleId} tabIndex={initialFocus === 'heading' ? -1 : undefined}>
            {title}
          </h2>
        )}
        <Button
          learner={learner}
          variant="quiet"
          aria-label="Close"
          onClick={onClose}
          disabled={busy}
        >
          <Icon name="close" />
        </Button>
      </div>
      {children}
    </dialog>
  );
}
export function Popover({
  label,
  ariaLabel,
  children,
  surfaceId,
  icon,
  showLabel = false,
}: {
  label: string;
  ariaLabel?: string;
  children: ReactNode;
  surfaceId?: string;
  icon?: string;
  showLabel?: boolean;
}) {
  const ref = useRef<HTMLDetailsElement>(null);
  const pointerInside = useRef(false);
  useEffect(() => {
    const host = ref.current!;
    const content = host.querySelector<HTMLElement>('.popover-content')!;
    const position = () => {
      if (!host.open || !host.isConnected) return;
      const anchor = host.querySelector('summary')!.getBoundingClientRect();
      content.style.position = 'fixed';
      content.style.width = Math.min(400, innerWidth - 32) + 'px';
      content.style.margin = '0';
      content.style.right = 'auto';
      content.style.left =
        Math.max(
          16,
          Math.min(anchor.right - content.offsetWidth, innerWidth - content.offsetWidth - 16),
        ) + 'px';
      content.style.top =
        Math.max(16, Math.min(anchor.bottom + 12, innerHeight - content.offsetHeight - 16)) + 'px';
    };
    const observer = new ResizeObserver(() => requestAnimationFrame(position));
    observer.observe(content);
    host.addEventListener('toggle', position);
    addEventListener('resize', position);
    document.addEventListener('scroll', position, true);
    const outside = (event: PointerEvent) => {
      if (ref.current?.open && !ref.current.contains(event.target as Node))
        ref.current.open = false;
    };
    document.addEventListener('pointerdown', outside);
    return () => {
      document.removeEventListener('pointerdown', outside);
      document.removeEventListener('scroll', position, true);
      removeEventListener('resize', position);
      host.removeEventListener('toggle', position);
      observer.disconnect();
    };
  }, []);
  return (
    <details
      className="popover-host"
      ref={ref}
      data-surface={surfaceId}
      onToggle={(event) => {
        if (!event.currentTarget.open) return;
        for (const other of document.querySelectorAll<HTMLDetailsElement>(
          'details.popover-host[open]',
        ))
          if (other !== event.currentTarget) other.open = false;
      }}
      onPointerDown={() => {
        pointerInside.current = true;
        requestAnimationFrame(() => {
          pointerInside.current = false;
        });
      }}
      onBlur={(e) => {
        if (
          ref.current?.open &&
          !pointerInside.current &&
          !ref.current.contains(e.relatedTarget as Node | null)
        )
          ref.current.open = false;
      }}
      onKeyDown={(e) => {
        if (e.key === 'Escape') {
          ref.current!.open = false;
          ref.current!.querySelector('summary')?.focus();
        }
      }}
    >
      <summary className="button secondary" aria-label={ariaLabel ?? (icon ? label : undefined)}>
        {icon ? <Icon name={icon} /> : label}
        {icon && showLabel && <span>{label}</span>}
      </summary>
      <div className="popover-content">
        {children}
        <Button
          variant="quiet"
          onClick={() => {
            ref.current!.open = false;
            ref.current!.querySelector('summary')?.focus();
          }}
        >
          Close
        </Button>
      </div>
    </details>
  );
}
/** Wide-screen nonmodal editor; narrow screens use the same draft in a native modal. */
export function AdaptivePopover({
  title,
  children,
  onClose,
  surfaceId,
}: {
  title: string;
  children: ReactNode;
  onClose: () => void;
  surfaceId: string;
}) {
  const [compact, setCompact] = useState(() => matchMedia('(max-width: 600px)').matches);
  useEffect(() => {
    const query = matchMedia('(max-width: 600px)');
    const change = () => setCompact(query.matches);
    query.addEventListener('change', change);
    return () => query.removeEventListener('change', change);
  }, []);
  return compact ? (
    <Dialog title={title} initialFocus="heading" surfaceId={surfaceId} onClose={onClose}>
      {children}
    </Dialog>
  ) : (
    <FloatingEditor title={title} surfaceId={surfaceId} onClose={onClose}>
      {children}
    </FloatingEditor>
  );
}
function FloatingEditor({
  title,
  children,
  onClose,
  surfaceId,
}: {
  title: string;
  children: ReactNode;
  onClose: () => void;
  surfaceId: string;
}) {
  const ref = useRef<HTMLDivElement>(null);
  const close = useRef(onClose);
  close.current = onClose;
  const titleId = useId();
  useEffect(() => {
    const element = ref.current!;
    const trigger = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const position = () => {
      const anchor = trigger?.getBoundingClientRect();
      element.style.left =
        Math.max(
          16,
          Math.min(
            (anchor?.right ?? innerWidth - 16) - element.offsetWidth,
            innerWidth - element.offsetWidth - 16,
          ),
        ) + 'px';
      element.style.top =
        Math.max(
          16,
          Math.min((anchor?.bottom ?? 80) + 12, innerHeight - element.offsetHeight - 16),
        ) + 'px';
    };
    element.showPopover();
    position();
    // Draft fields and validation can change the editor height after it opens.
    const sizeObserver = new ResizeObserver(position);
    sizeObserver.observe(element);
    const bodyControl = element.querySelector<HTMLElement>(
      ':scope > :not(.dialog-heading) input:not(:disabled), :scope > :not(.dialog-heading) select:not(:disabled), :scope > :not(.dialog-heading) textarea:not(:disabled), :scope > :not(.dialog-heading) button:not(:disabled)',
    );
    (bodyControl ?? element.querySelector<HTMLElement>('h2'))?.focus();
    const outside = (event: PointerEvent) => {
      if (!element.contains(event.target as Node) && !trigger?.contains(event.target as Node))
        close.current();
    };
    const escape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        close.current();
      }
    };
    document.addEventListener('pointerdown', outside);
    document.addEventListener('keydown', escape);
    addEventListener('resize', position);
    return () => {
      document.removeEventListener('pointerdown', outside);
      document.removeEventListener('keydown', escape);
      removeEventListener('resize', position);
      sizeObserver.disconnect();
      element.hidePopover();
      if (trigger?.isConnected) trigger.focus();
    };
  }, []);
  return (
    <div
      ref={ref}
      popover="manual"
      className="floating-editor"
      role="dialog"
      aria-modal="false"
      aria-labelledby={titleId}
      data-surface={surfaceId}
    >
      <div className="dialog-heading">
        <h2 id={titleId} tabIndex={-1}>
          {title}
        </h2>
        <Button variant="quiet" aria-label="Close" onClick={onClose}>
          <Icon name="close" />
        </Button>
      </div>
      {children}
    </div>
  );
}
