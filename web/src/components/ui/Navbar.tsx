'use client';

import React, { useState } from 'react';
import Image from 'next/image';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import { useQuery } from '@tanstack/react-query';
import { Calendar, LogIn, LogOut, Menu, Scissors, ShieldCheck, User, X } from 'lucide-react';
import { catalogoApi } from '@/lib/api/endpoints';
import { getRoleLabel, useAuth } from '@/features/auth/auth-context';

export function Navbar() {
  const pathname = usePathname();
  const router = useRouter();
  const { user, logout } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);

  const { data: apiOnline } = useQuery({
    queryKey: ['api-health'],
    queryFn: catalogoApi.verificarConexao,
    refetchInterval: 30000,
    retry: false,
  });

  const navItems = [
    { href: '/', label: 'Início', show: true },
    { href: '/agendar', label: 'Agendar Horário', show: true },
    {
      href: '/meus-agendamentos',
      label: 'Meus Horários',
      show: user?.role === 'ROLE_CLIENTE',
    },
    {
      href: '/barbeiro',
      label: 'Minha Agenda',
      show: user?.role === 'ROLE_BARBEIRO' || user?.role === 'ROLE_GESTOR',
    },
    {
      href: '/gestor',
      label: 'Painel do Gestor',
      show: user?.role === 'ROLE_GESTOR',
    },
  ].filter((item) => item.show);

  function handleLogout() {
    logout();
    setMobileOpen(false);
    router.push('/');
  }

  return (
    <header className="sticky top-0 z-40 border-b border-slate-800 bg-[#0E131F]/90 backdrop-blur-md">
      <div className="mx-auto flex max-w-[1200px] items-center justify-between gap-4 px-4 py-2.5 sm:px-6">
        <Link
          href="/"
          className="flex min-h-[44px] items-center gap-2.5 rounded-lg pr-2"
          aria-label="Tenório's Barbearia — Página inicial"
        >
          <Image
            src="/logo-tenorios.webp"
            alt="Logo Tenório's Barbearia"
            width={120}
            height={55}
            priority
            className="h-10 w-auto rounded-md border border-slate-800/80 bg-[#050A14] object-contain"
          />
          <span className="hidden text-base font-extrabold tracking-tight text-slate-100 sm:inline">
            Tenório&apos;s <span className="text-sky-400">Barber</span>
          </span>
        </Link>

        {/* Navegação Desktop */}
        <nav aria-label="Navegação principal" className="hidden items-center gap-1 md:flex">
          {navItems.map((item) => {
            const active = pathname === item.href;
            return (
              <Link
                key={item.href}
                href={item.href}
                aria-current={active ? 'page' : undefined}
                className={[
                  'inline-flex min-h-[44px] items-center rounded-full px-4 text-sm font-semibold transition-colors',
                  active
                    ? 'bg-blue-600/20 text-sky-300 border border-sky-400/40'
                    : 'text-slate-300 hover:bg-white/5 hover:text-white',
                ].join(' ')}
              >
                {item.label}
              </Link>
            );
          })}
        </nav>

        {/* Ações direita */}
        <div className="flex items-center gap-2">
          <div
            className="hidden items-center gap-2 rounded-full border border-slate-800 bg-[#080A0F] px-3 py-1.5 text-xs font-semibold text-slate-300 sm:flex"
            title="Status da conexão com o servidor Spring Boot"
          >
            <span
              className={[
                'h-2 w-2 rounded-full',
                apiOnline === undefined
                  ? 'bg-slate-500'
                  : apiOnline
                    ? 'bg-emerald-400'
                    : 'bg-red-400',
              ].join(' ')}
              aria-hidden="true"
            />
            <span>
              {apiOnline === undefined
                ? 'Conectando...'
                : apiOnline
                  ? 'Sistema Online'
                  : 'Servidor Offline'}
            </span>
          </div>

          {user ? (
            <div className="hidden items-center gap-2 rounded-full border border-slate-800 bg-[#141C2E] py-1 pl-3 pr-1.5 md:flex">
              <div className="flex flex-col leading-tight">
                <span className="max-w-[110px] truncate text-xs font-bold text-slate-100">
                  {user.nome.split(' ')[0]}
                </span>
                <span className="text-[11px] font-medium text-sky-300">
                  {getRoleLabel(user.role)}
                </span>
              </div>
              <button
                type="button"
                onClick={handleLogout}
                aria-label="Sair da conta"
                title="Sair da conta"
                className="inline-flex h-10 w-10 items-center justify-center rounded-full text-slate-300 hover:bg-red-500/15 hover:text-red-300 cursor-pointer"
              >
                <LogOut className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          ) : (
            <Link
              href="/login"
              className="hidden min-h-[44px] items-center gap-2 rounded-full border border-slate-700 bg-[#141C2E] px-4 text-sm font-semibold text-slate-100 hover:border-sky-400 md:inline-flex"
            >
              <LogIn className="h-4 w-4" aria-hidden="true" />
              <span>Entrar</span>
            </Link>
          )}

          {/* Botão menu mobile (>= 44px) */}
          <button
            type="button"
            aria-expanded={mobileOpen}
            aria-controls="mobile-nav-drawer"
            aria-label={mobileOpen ? 'Fechar menu' : 'Abrir menu'}
            onClick={() => setMobileOpen((prev) => !prev)}
            className="inline-flex h-11 w-11 items-center justify-center rounded-[10px] border border-slate-800 bg-[#141C2E] text-slate-100 md:hidden cursor-pointer"
          >
            {mobileOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </div>

      {/* Menu Mobile */}
      {mobileOpen && (
        <div
          id="mobile-nav-drawer"
          className="border-t border-slate-800 bg-[#0E131F] px-4 py-4 md:hidden"
        >
          <nav aria-label="Navegação mobile" className="flex flex-col gap-1.5">
            {navItems.map((item) => {
              const active = pathname === item.href;
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  onClick={() => setMobileOpen(false)}
                  className={[
                    'flex min-h-[44px] items-center gap-3 rounded-[10px] px-3.5 text-sm font-semibold',
                    active
                      ? 'bg-blue-600/20 text-sky-300 border border-sky-400/40'
                      : 'text-slate-200 hover:bg-white/5',
                  ].join(' ')}
                >
                  {item.href === '/agendar' && <Calendar className="h-4 w-4" aria-hidden="true" />}
                  {item.href === '/barbeiro' && <Scissors className="h-4 w-4" aria-hidden="true" />}
                  {item.href === '/gestor' && <ShieldCheck className="h-4 w-4" aria-hidden="true" />}
                  {item.href === '/meus-agendamentos' && <User className="h-4 w-4" aria-hidden="true" />}
                  <span>{item.label}</span>
                </Link>
              );
            })}

            <div className="mt-2 border-t border-slate-800 pt-3">
              {user ? (
                <div className="flex items-center justify-between gap-3 px-1">
                  <div>
                    <p className="text-sm font-bold text-slate-100">{user.nome}</p>
                    <p className="text-xs text-sky-300">{getRoleLabel(user.role)}</p>
                  </div>
                  <button
                    type="button"
                    onClick={handleLogout}
                    className="inline-flex min-h-[44px] items-center gap-2 rounded-[10px] border border-red-500/40 bg-red-500/10 px-4 text-sm font-semibold text-red-200 cursor-pointer"
                  >
                    <LogOut className="h-4 w-4" aria-hidden="true" />
                    Sair
                  </button>
                </div>
              ) : (
                <Link
                  href="/login"
                  onClick={() => setMobileOpen(false)}
                  className="flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] bg-blue-600 text-sm font-semibold text-white"
                >
                  <LogIn className="h-4 w-4" aria-hidden="true" />
                  Entrar ou Criar Conta
                </Link>
              )}
            </div>
          </nav>
        </div>
      )}
    </header>
  );
}
