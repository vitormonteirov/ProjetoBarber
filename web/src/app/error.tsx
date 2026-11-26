'use client';

import React, { useEffect } from 'react';
import Link from 'next/link';
import { AlertTriangle, RefreshCw, Home } from 'lucide-react';
import { Button } from '@/components/ui/Button';

export default function GlobalError({
  error,
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  useEffect(() => {
    // Log discreto apenas em desenvolvimento para diagnóstico
    if (process.env.NODE_ENV === 'development') {
      console.error('[GlobalErrorBoundary]', error);
    }
  }, [error]);

  return (
    <div className="mx-auto flex min-h-[60vh] max-w-lg flex-col items-center justify-center px-4 py-12 text-center">
      <div className="w-full rounded-[18px] border border-slate-800 bg-[#0E131F] p-8 shadow-xl">
        <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full border border-amber-500/30 bg-amber-500/10 text-amber-400">
          <AlertTriangle className="h-6 w-6" aria-hidden="true" />
        </div>
        <h1 className="text-xl font-extrabold text-slate-50">Algo deu errado por aqui</h1>
        <p className="mt-2 text-sm leading-relaxed text-slate-300">
          Ocorreu um erro inesperado ao carregar esta página. Você pode tentar recarregar agora ou
          voltar para a página inicial.
        </p>
        {error?.digest && (
          <p className="mt-3 font-mono text-xs text-slate-500">Código: {error.digest}</p>
        )}
        <div className="mt-6 flex flex-col gap-3 sm:flex-row sm:justify-center">
          <Button type="button" onClick={() => reset()} className="gap-2">
            <RefreshCw className="h-4 w-4" aria-hidden="true" />
            Tentar novamente
          </Button>
          <Link
            href="/"
            className="inline-flex min-h-[44px] items-center justify-center gap-2 rounded-[10px] border border-slate-700 bg-[#141C2E] px-4 py-2.5 text-sm font-semibold text-slate-200 transition-colors hover:border-slate-500 hover:text-white"
          >
            <Home className="h-4 w-4" aria-hidden="true" />
            Página inicial
          </Link>
        </div>
      </div>
    </div>
  );
}
