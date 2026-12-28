'use client';

import React, { useState } from 'react';
import Image from 'next/image';
import Link from 'next/link';
import { Mail, MailCheck } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { authApi } from '@/lib/api/endpoints';

export default function EsqueciSenhaPage() {
  const [email, setEmail] = useState('');
  const [enviado, setEnviado] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setErrorMsg(null);
    setSubmitting(true);
    try {
      await authApi.esqueciSenha(email.trim());
      setEnviado(true);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Não foi possível enviar o pedido. Tente novamente.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto flex max-w-md flex-col px-4 py-10 sm:py-14">
      <div className="rounded-[18px] border border-slate-800 bg-[#0E131F] p-6 shadow-xl sm:p-8">
        {enviado ? (
          <div className="text-center" role="status">
            <MailCheck className="mx-auto h-10 w-10 text-sky-400" aria-hidden="true" />
            <h1 className="mt-4 text-2xl font-extrabold text-slate-50">Verifique seu e-mail</h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-300">
              Se existir uma conta com <strong className="text-slate-100">{email.trim()}</strong>, enviamos um
              link para criar uma nova senha. Ele vale por 30 minutos e só pode ser usado uma vez.
            </p>
            <p className="mt-3 text-sm leading-relaxed text-slate-400">
              Não chegou? Confira a caixa de spam ou peça ajuda na barbearia: a equipe pode gerar um link
              para você pelo WhatsApp.
            </p>
            <div className="mt-6">
              <Link href="/login" className="text-sm font-semibold text-sky-400 hover:underline">
                Voltar para o login
              </Link>
            </div>
          </div>
        ) : (
          <>
            <div className="mb-6 text-center">
              <div className="mx-auto mb-4 flex justify-center">
                <Image
                  src="/logo-tenorios.webp"
                  alt="Tenório's Barbearia"
                  width={148}
                  height={68}
                  className="h-12 w-auto rounded-lg border border-slate-800/80 bg-[#050A14] object-contain"
                />
              </div>
              <h1 className="text-2xl font-extrabold text-slate-50">Esqueci minha senha</h1>
              <p className="mt-1.5 text-sm text-slate-300">
                Informe o e-mail da sua conta e enviaremos um link para criar uma nova senha.
              </p>
            </div>

            {errorMsg && (
              <div
                role="alert"
                className="mb-5 rounded-[10px] border border-red-500/40 bg-red-500/10 px-4 py-3 text-sm font-medium text-red-200"
              >
                {errorMsg}
              </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label htmlFor="esqueci-email" className="mb-1.5 block text-sm font-semibold text-slate-200">
                  E-mail
                </label>
                <div className="relative">
                  <Mail
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    id="esqueci-email"
                    type="email"
                    inputMode="email"
                    required
                    autoComplete="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="seu@email.com"
                    className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] py-2.5 pl-10 pr-4 text-base text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                  />
                </div>
              </div>

              <Button type="submit" fullWidth size="lg" loading={submitting}>
                Enviar link
              </Button>
            </form>

            <div className="mt-5 text-center">
              <Link href="/login" className="text-sm font-semibold text-sky-400 hover:underline">
                Voltar para o login
              </Link>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
