'use client';

import React, { useEffect, useState } from 'react';
import Image from 'next/image';
import Link from 'next/link';
import { CheckCircle2, Lock } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { authApi } from '@/lib/api/endpoints';

/**
 * O token chega no fragmento da URL (#token=...): o navegador não envia o fragmento ao servidor,
 * então ele não aparece em logs nem no cabeçalho Referer. Assim que é lido, ele é removido da barra
 * de endereço e do histórico.
 */
function lerTokenDoFragmento(): string | null {
  if (typeof window === 'undefined') return null;
  const params = new URLSearchParams(window.location.hash.replace(/^#/, ''));
  const token = params.get('token');
  return token && token.trim() ? token.trim() : null;
}

export default function RedefinirSenhaPage() {
  const [token, setToken] = useState<string | null>(null);
  const [tokenLido, setTokenLido] = useState(false);
  const [novaSenha, setNovaSenha] = useState('');
  const [confirmacao, setConfirmacao] = useState('');
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [concluido, setConcluido] = useState(false);

  useEffect(() => {
    setToken(lerTokenDoFragmento());
    setTokenLido(true);
    if (window.location.hash) {
      window.history.replaceState(null, '', window.location.pathname);
    }
  }, []);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setErrorMsg(null);
    if (!token) return;
    if (novaSenha.length < 8) {
      setErrorMsg('A nova senha deve ter pelo menos 8 caracteres.');
      return;
    }
    if (novaSenha !== confirmacao) {
      setErrorMsg('As senhas digitadas não são iguais.');
      return;
    }
    setSubmitting(true);
    try {
      await authApi.redefinirSenha({ token, novaSenha });
      setConcluido(true);
      setNovaSenha('');
      setConfirmacao('');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Não foi possível redefinir a senha.');
    } finally {
      setSubmitting(false);
    }
  }

  const inputClass =
    'min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] py-2.5 pl-10 pr-4 text-base text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400';

  return (
    <div className="mx-auto flex max-w-md flex-col px-4 py-10 sm:py-14">
      <div className="rounded-[18px] border border-slate-800 bg-[#0E131F] p-6 shadow-xl sm:p-8">
        {concluido ? (
          <div className="text-center" role="status">
            <CheckCircle2 className="mx-auto h-10 w-10 text-emerald-400" aria-hidden="true" />
            <h1 className="mt-4 text-2xl font-extrabold text-slate-50">Senha alterada</h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-300">
              Sua nova senha já está valendo. Por segurança, encerramos as sessões abertas em outros aparelhos.
            </p>
            <div className="mt-6">
              <Link
                href="/login"
                className="inline-flex min-h-[44px] items-center justify-center rounded-[10px] bg-blue-600 px-6 text-sm font-semibold text-white hover:bg-blue-700"
              >
                Entrar com a nova senha
              </Link>
            </div>
          </div>
        ) : tokenLido && !token ? (
          <div className="text-center" role="alert">
            <h1 className="text-2xl font-extrabold text-slate-50">Link inválido</h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-300">
              Este link de redefinição está incompleto ou já foi usado. Peça um novo link.
            </p>
            <div className="mt-6">
              <Link href="/esqueci-senha" className="text-sm font-semibold text-sky-400 hover:underline">
                Pedir novo link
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
              <h1 className="text-2xl font-extrabold text-slate-50">Criar nova senha</h1>
              <p className="mt-1.5 text-sm text-slate-300">Escolha uma senha com pelo menos 8 caracteres.</p>
            </div>

            {errorMsg && (
              <div
                role="alert"
                className="mb-5 rounded-[10px] border border-red-500/40 bg-red-500/10 px-4 py-3 text-sm font-medium text-red-200"
              >
                {errorMsg}{' '}
                {errorMsg.includes('expirou') && (
                  <Link href="/esqueci-senha" className="font-semibold underline">
                    Pedir novo link
                  </Link>
                )}
              </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label htmlFor="nova-senha" className="mb-1.5 block text-sm font-semibold text-slate-200">
                  Nova senha
                </label>
                <div className="relative">
                  <Lock
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    id="nova-senha"
                    type="password"
                    required
                    minLength={8}
                    maxLength={72}
                    autoComplete="new-password"
                    value={novaSenha}
                    onChange={(e) => setNovaSenha(e.target.value)}
                    placeholder="Mínimo 8 caracteres"
                    className={inputClass}
                  />
                </div>
              </div>

              <div>
                <label htmlFor="confirmar-senha" className="mb-1.5 block text-sm font-semibold text-slate-200">
                  Confirmar nova senha
                </label>
                <div className="relative">
                  <Lock
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    id="confirmar-senha"
                    type="password"
                    required
                    minLength={8}
                    maxLength={72}
                    autoComplete="new-password"
                    value={confirmacao}
                    onChange={(e) => setConfirmacao(e.target.value)}
                    placeholder="Repita a nova senha"
                    className={inputClass}
                  />
                </div>
              </div>

              <Button type="submit" fullWidth size="lg" loading={submitting} disabled={!token}>
                Salvar nova senha
              </Button>
            </form>
          </>
        )}
      </div>
    </div>
  );
}
