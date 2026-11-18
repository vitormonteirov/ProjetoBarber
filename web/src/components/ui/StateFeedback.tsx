import React from 'react';
import Link from 'next/link';
import { AlertTriangle, Inbox, RefreshCw, ShieldAlert } from 'lucide-react';
import { Button } from './Button';

export function LoadingCards({ count = 3 }: { count?: number }) {
  return (
    <div
      className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3"
      aria-busy="true"
      aria-label="Carregando conteúdo"
    >
      {Array.from({ length: count }).map((_, idx) => (
        <div
          key={idx}
          className="h-48 animate-pulse rounded-[14px] border border-slate-800 bg-[#0E131F] p-5"
        >
          <div className="mb-4 flex justify-between">
            <div className="h-6 w-20 rounded-full bg-slate-800" />
            <div className="h-6 w-16 rounded bg-slate-800" />
          </div>
          <div className="mb-2 h-6 w-3/4 rounded bg-slate-800" />
          <div className="h-4 w-full rounded bg-slate-800/70" />
          <div className="mt-2 h-4 w-2/3 rounded bg-slate-800/70" />
        </div>
      ))}
    </div>
  );
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="flex flex-col items-center justify-center rounded-[14px] border border-dashed border-slate-800 bg-[#0E131F] px-6 py-10 text-center">
      <Inbox className="mb-3 h-10 w-10 text-slate-400" aria-hidden="true" />
      <h3 className="text-base font-bold text-slate-100">{title}</h3>
      <p className="mt-1 max-w-md text-sm text-slate-300">{description}</p>
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

export function ErrorState({
  title = 'Não foi possível carregar os dados',
  message,
  onRetry,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div
      role="alert"
      className="flex flex-col items-center justify-center rounded-[14px] border border-red-500/30 bg-red-500/10 px-6 py-8 text-center"
    >
      <AlertTriangle className="mb-3 h-9 w-9 text-red-400" aria-hidden="true" />
      <h3 className="text-base font-bold text-slate-100">{title}</h3>
      <p className="mt-1 max-w-md text-sm text-red-200">{message}</p>
      {onRetry && (
        <Button variant="secondary" onClick={onRetry} className="mt-4">
          <RefreshCw className="h-4 w-4" aria-hidden="true" />
          Tentar novamente
        </Button>
      )}
    </div>
  );
}

export function ForbiddenState({
  message = 'Sua conta atual não tem permissão para acessar esta área.',
}: {
  message?: string;
}) {
  return (
    <div
      role="alert"
      className="mx-auto my-12 flex max-w-lg flex-col items-center rounded-[14px] border border-amber-500/30 bg-amber-500/10 px-6 py-10 text-center"
    >
      <ShieldAlert className="mb-3 h-10 w-10 text-amber-400" aria-hidden="true" />
      <h2 className="text-lg font-bold text-slate-100">Acesso restrito</h2>
      <p className="mt-2 text-sm text-slate-200">{message}</p>
      <Link
        href="/"
        className="mt-5 inline-flex min-h-[44px] items-center justify-center rounded-[10px] border border-slate-700 bg-[#141C2E] px-5 py-2.5 text-sm font-semibold text-slate-100 hover:border-sky-400"
      >
        Voltar para o início
      </Link>
    </div>
  );
}
