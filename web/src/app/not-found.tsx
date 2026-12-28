import React from 'react';
import Image from 'next/image';
import Link from 'next/link';
import { Calendar, Home } from 'lucide-react';

export default function NotFoundPage() {
  return (
    <div className="mx-auto flex min-h-[60vh] max-w-lg flex-col items-center justify-center px-4 py-12 text-center">
      <div className="w-full rounded-[18px] border border-slate-800 bg-[#0E131F] p-8 shadow-xl">
        <div className="mx-auto mb-4 flex justify-center">
          <Image
            src="/logo-tenorios.webp"
            alt="Tenório's Barbearia"
            width={148}
            height={68}
            className="h-12 w-auto rounded-lg border border-slate-800/80 bg-[#050A14] object-contain"
          />
        </div>
        <p className="text-xs font-bold uppercase tracking-widest text-sky-400">Erro 404</p>
        <h1 className="mt-1 text-2xl font-extrabold text-slate-50">Página não encontrada</h1>
        <p className="mt-2 text-sm leading-relaxed text-slate-300">
          O endereço que você acessou não existe ou foi movido. Use os atalhos abaixo para continuar
          na Tenório&apos;s Barbearia.
        </p>
        <div className="mt-6 flex flex-col gap-3 sm:flex-row sm:justify-center">
          <Link
            href="/agendar"
            className="inline-flex min-h-[44px] items-center justify-center gap-2 rounded-[10px] bg-blue-600 px-5 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-blue-700"
          >
            <Calendar className="h-4 w-4" aria-hidden="true" />
            Agendar horário
          </Link>
          <Link
            href="/"
            className="inline-flex min-h-[44px] items-center justify-center gap-2 rounded-[10px] border border-slate-700 bg-[#141C2E] px-5 py-2.5 text-sm font-semibold text-slate-200 transition-colors hover:border-slate-500 hover:text-white"
          >
            <Home className="h-4 w-4" aria-hidden="true" />
            Voltar ao início
          </Link>
        </div>
      </div>
    </div>
  );
}
