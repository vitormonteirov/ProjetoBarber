'use client';

import React, { useEffect, useId, useRef } from 'react';
import { X } from 'lucide-react';

interface DialogProps {
  open: boolean;
  onClose: () => void;
  title: string;
  description?: string;
  children: React.ReactNode;
  maxWidthClass?: string;
}

const FOCUSABLE_SELECTOR = [
  'a[href]',
  'button:not([disabled])',
  'input:not([disabled]):not([type="hidden"])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  '[tabindex]:not([tabindex="-1"])',
].join(', ');

const INITIAL_FOCUS_SELECTOR =
  'input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), button:not([data-close-dialog]):not([disabled]), [tabindex]:not([tabindex="-1"])';

export function Dialog({
  open,
  onClose,
  title,
  description,
  children,
  maxWidthClass = 'max-w-lg',
}: DialogProps) {
  const titleId = useId();
  const descId = useId();
  const panelRef = useRef<HTMLDivElement>(null);
  const previousFocusRef = useRef<HTMLElement | null>(null);

  // Guarda o onClose mais recente sem reiniciar o efeito de foco: os chamadores
  // costumam passar funções inline, e reexecutar o efeito a cada render (cada
  // tecla digitada) devolvia o foco ao primeiro campo do modal.
  const onCloseRef = useRef(onClose);
  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (!open) return;
    previousFocusRef.current = document.activeElement as HTMLElement | null;

    const getFocusable = (): HTMLElement[] =>
      Array.from(panelRef.current?.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR) ?? []).filter(
        (el) => !el.closest('[hidden], [aria-hidden="true"], [inert]'),
      );

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.stopPropagation();
        onCloseRef.current();
        return;
      }
      // Focus trap (WCAG 2.4.3): Tab/Shift+Tab circulam apenas dentro do modal.
      if (e.key === 'Tab') {
        const panel = panelRef.current;
        if (!panel) return;
        const focusable = getFocusable();
        if (focusable.length === 0) {
          e.preventDefault();
          panel.focus();
          return;
        }
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        const active = document.activeElement as HTMLElement | null;
        const insidePanel = active ? panel.contains(active) : false;
        if (e.shiftKey && (active === first || !insidePanel || active === panel)) {
          e.preventDefault();
          last.focus();
        } else if (!e.shiftKey && (active === last || !insidePanel)) {
          e.preventDefault();
          first.focus();
        }
      }
    };

    // Trava o scroll do fundo enquanto o modal estiver aberto.
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    document.addEventListener('keydown', handleKeyDown);
    const focusTimer = setTimeout(() => {
      const firstFocusable = panelRef.current?.querySelector<HTMLElement>(INITIAL_FOCUS_SELECTOR);
      (firstFocusable ?? panelRef.current)?.focus();
    }, 10);

    return () => {
      clearTimeout(focusTimer);
      document.removeEventListener('keydown', handleKeyDown);
      document.body.style.overflow = previousOverflow;
      previousFocusRef.current?.focus?.();
    };
  }, [open]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-black/75 p-0 backdrop-blur-sm sm:items-center sm:p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      aria-describedby={description ? descId : undefined}
      onClick={(e) => {
        if (e.target === e.currentTarget) onCloseRef.current();
      }}
    >
      <div
        ref={panelRef}
        tabIndex={-1}
        className={[
          'relative max-h-[90vh] w-full overflow-y-auto rounded-t-[20px] border border-slate-800 bg-[#0E131F] p-5 shadow-2xl sm:rounded-[18px] sm:p-6',
          maxWidthClass,
        ].join(' ')}
      >
        <div className="mb-4 flex items-start justify-between gap-3">
          <div>
            <h2 id={titleId} className="text-lg font-extrabold text-slate-50 sm:text-xl">
              {title}
            </h2>
            {description && (
              <p id={descId} className="mt-1 text-sm text-slate-300">
                {description}
              </p>
            )}
          </div>

          <button
            type="button"
            data-close-dialog
            onClick={() => onCloseRef.current()}
            aria-label="Fechar janela"
            className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-full border border-slate-800 bg-[#141C2E] text-slate-300 hover:border-slate-600 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 cursor-pointer"
          >
            <X className="h-5 w-5" aria-hidden="true" />
          </button>
        </div>

        {children}
      </div>
    </div>
  );
}
