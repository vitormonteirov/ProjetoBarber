'use client';

import React, { Suspense, useEffect, useState } from 'react';
import Image from 'next/image';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { Lock, Mail, Phone, User } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { getDefaultRouteForRole, useAuth } from '@/features/auth/auth-context';
import { ApiError } from '@/lib/api/client';
import { resolverDestinoInterno } from '@/lib/safe-redirect';
import type { Role } from '@shared/types/api';
import {
  FALHAS_PARA_SUGERIR_RECUPERACAO,
  formatarContagem,
  obterEsperaLoginSegundos,
} from '@shared/utils/login';

type AuthMode = 'login' | 'register';

function resolveSafeNextRoute(nextParam: string | null, role: Role): string {
  const origin = typeof window !== 'undefined' ? window.location.origin : 'http://localhost';
  return resolverDestinoInterno(nextParam, origin) ?? getDefaultRouteForRole(role);
}

export default function LoginPage() {
  return (
    <Suspense
      fallback={
        <div className="mx-auto flex max-w-md flex-col px-4 py-10 sm:py-14">
          <div className="h-[420px] animate-pulse rounded-[18px] border border-slate-800 bg-[#0E131F]" />
        </div>
      }
    >
      <LoginPageContent />
    </Suspense>
  );
}

function LoginPageContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const nextParam = searchParams.get('next');
  const { user, isHydrated, login, registrar } = useAuth();

  const [mode, setMode] = useState<AuthMode>('login');
  const [nome, setNome] = useState('');
  const [telefone, setTelefone] = useState('');
  const [email, setEmail] = useState('');
  const [senha, setSenha] = useState('');
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [falhas, setFalhas] = useState({ email: '', total: 0 });
  const [espera, setEspera] = useState<{ email: string; ate: number } | null>(null);
  const [agora, setAgora] = useState(() => Date.now());

  const emailAtual = email.trim().toLowerCase();
  // A espera vale só para o e-mail que errou; outra pessoa no mesmo aparelho pode entrar normalmente.
  const segundosRestantes =
    mode === 'login' && espera?.email === emailAtual
      ? Math.max(0, Math.ceil((espera.ate - agora) / 1000))
      : 0;
  const emEspera = segundosRestantes > 0;
  const sugerirRecuperacao =
    mode === 'login' &&
    (emEspera || (falhas.email === emailAtual && falhas.total >= FALHAS_PARA_SUGERIR_RECUPERACAO));

  useEffect(() => {
    if (!espera) return;
    const timer = window.setInterval(() => {
      const instante = Date.now();
      setAgora(instante);
      if (instante >= espera.ate) setEspera(null);
    }, 1000);
    return () => window.clearInterval(timer);
  }, [espera]);

  useEffect(() => {
    if (isHydrated && user) {
      router.replace(resolveSafeNextRoute(nextParam, user.role));
    }
  }, [isHydrated, user, router, nextParam]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (emEspera) return;
    setErrorMsg(null);

    const telefoneDigitos = telefone.replace(/\D/g, '');
    if (mode === 'register' && telefoneDigitos.length < 10) {
      setErrorMsg('Informe um telefone/WhatsApp válido com DDD (ex.: 11 99999-8888).');
      return;
    }

    setSubmitting(true);

    try {
      const loggedUser =
        mode === 'login'
          ? await login({ email: email.trim(), senha })
          : await registrar({
              nome: nome.trim(),
              email: email.trim(),
              senha,
              telefone: telefoneDigitos,
            });

      router.replace(resolveSafeNextRoute(nextParam, loggedUser.role));
    } catch (err) {
      const esperaSegundos = err instanceof ApiError ? obterEsperaLoginSegundos(err.problem) : null;
      if (mode === 'login' && esperaSegundos !== null) {
        const instante = Date.now();
        setAgora(instante);
        setEspera({ email: emailAtual, ate: instante + esperaSegundos * 1000 });
        return;
      }
      if (mode === 'login' && err instanceof ApiError && err.status === 401) {
        setFalhas((prev) => ({
          email: emailAtual,
          total: prev.email === emailAtual ? prev.total + 1 : 1,
        }));
      }
      setErrorMsg(err instanceof Error ? err.message : 'Erro ao autenticar.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto flex max-w-md flex-col px-4 py-10 sm:py-14">
      <div className="rounded-[18px] border border-slate-800 bg-[#0E131F] p-6 shadow-xl sm:p-8">
        <div className="mb-6 text-center">
          <div className="mx-auto mb-4 flex justify-center">
            <Image
              src="/logo-tenorios.webp"
              alt="Tenório's Barbearia"
              width={160}
              height={74}
              className="h-14 w-auto rounded-lg border border-slate-800/80 bg-[#050A14] object-contain"
            />
          </div>
          <h1 className="text-2xl font-extrabold text-slate-50">
            {mode === 'login' ? 'Acessar Conta' : 'Criar Conta'}
          </h1>
          <p className="mt-1.5 text-sm text-slate-300">
            {mode === 'login'
              ? 'Entre como cliente, barbeiro ou gestor.'
              : 'Cadastro rápido para agendar seus horários.'}
          </p>
        </div>

        {/* Alternância acessível Login / Cadastro */}
        <div
          role="tablist"
          aria-label="Modo de autenticação"
          className="mb-6 grid grid-cols-2 gap-1 rounded-[10px] border border-slate-800 bg-[#080A0F] p-1"
        >
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'login'}
            onClick={() => {
              setMode('login');
              setErrorMsg(null);
            }}
            className={[
              'min-h-[44px] rounded-[8px] text-sm font-semibold transition-colors cursor-pointer',
              mode === 'login'
                ? 'bg-blue-600 text-white'
                : 'text-slate-300 hover:text-white',
            ].join(' ')}
          >
            Já tenho conta
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'register'}
            onClick={() => {
              setMode('register');
              setErrorMsg(null);
            }}
            className={[
              'min-h-[44px] rounded-[8px] text-sm font-semibold transition-colors cursor-pointer',
              mode === 'register'
                ? 'bg-blue-600 text-white'
                : 'text-slate-300 hover:text-white',
            ].join(' ')}
          >
            Criar conta
          </button>
        </div>

        {errorMsg && (
          <div
            role="alert"
            className="mb-5 rounded-[10px] border border-red-500/40 bg-red-500/10 px-4 py-3 text-sm font-medium text-red-200"
          >
            {errorMsg}
          </div>
        )}

        {sugerirRecuperacao && (
          <div
            role="status"
            className="mb-5 rounded-[10px] border border-sky-400/40 bg-sky-400/10 px-4 py-3 text-sm text-slate-200"
          >
            <p>
              {emEspera
                ? 'Foram muitas tentativas sem sucesso. Você pode aguardar para tentar de novo ou criar uma nova senha agora.'
                : 'Não lembra a senha? Você pode criar uma nova pelo seu e-mail.'}
            </p>
            <Link
              href="/esqueci-senha"
              className="mt-1 inline-flex min-h-[44px] items-center font-semibold text-sky-400 hover:underline"
            >
              Criar uma nova senha
            </Link>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          {mode === 'register' && (
            <>
              <div>
                <label
                  htmlFor="auth-nome"
                  className="mb-1.5 block text-sm font-semibold text-slate-200"
                >
                  Nome completo
                </label>
                <div className="relative">
                  <User
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    id="auth-nome"
                    type="text"
                    required
                    autoComplete="name"
                    value={nome}
                    onChange={(e) => setNome(e.target.value)}
                    placeholder="Ex: Lucas Silva"
                    className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] py-2.5 pl-10 pr-4 text-base text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="auth-telefone"
                  className="mb-1.5 block text-sm font-semibold text-slate-200"
                >
                  WhatsApp / Telefone
                </label>
                <div className="relative">
                  <Phone
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    id="auth-telefone"
                    type="tel"
                    inputMode="tel"
                    required
                    autoComplete="tel"
                    value={telefone}
                    onChange={(e) => setTelefone(e.target.value)}
                    placeholder="(11) 99999-8888"
                    className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] py-2.5 pl-10 pr-4 text-base text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                  />
                </div>
              </div>
            </>
          )}

          <div>
            <label
              htmlFor="auth-email"
              className="mb-1.5 block text-sm font-semibold text-slate-200"
            >
              E-mail
            </label>
            <div className="relative">
              <Mail
                className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                aria-hidden="true"
              />
              <input
                id="auth-email"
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

          <div>
            <label
              htmlFor="auth-senha"
              className="mb-1.5 block text-sm font-semibold text-slate-200"
            >
              Senha
            </label>
            <div className="relative">
              <Lock
                className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                aria-hidden="true"
              />
              <input
                id="auth-senha"
                type="password"
                required
                minLength={8}
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                value={senha}
                onChange={(e) => setSenha(e.target.value)}
                placeholder="Mínimo 8 caracteres"
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] py-2.5 pl-10 pr-4 text-base text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
              />
            </div>
            {mode === 'login' && (
              <div className="mt-2 text-right">
                <Link
                  href="/esqueci-senha"
                  className="text-sm font-semibold text-sky-400 hover:underline"
                >
                  Esqueci minha senha
                </Link>
              </div>
            )}
          </div>

          {mode === 'register' && (
            <p className="text-xs leading-relaxed text-slate-400">
              Usamos seu nome, e-mail e telefone para gerenciar sua conta e seus agendamentos. Saiba
              mais na nossa{' '}
              <Link href="/privacidade" className="font-semibold text-sky-400 hover:underline">
                Política de Privacidade
              </Link>
              .
            </p>
          )}

          <Button type="submit" fullWidth size="lg" loading={submitting} disabled={emEspera}>
            {emEspera
              ? `Tente de novo em ${formatarContagem(segundosRestantes)}`
              : mode === 'login'
                ? 'Entrar'
                : 'Criar conta e continuar'}
          </Button>
        </form>
      </div>
    </div>
  );
}
