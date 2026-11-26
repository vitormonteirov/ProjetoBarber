'use client';

import React, { useState } from 'react';
import {
  BarChart3,
  CalendarCheck,
  CalendarClock,
  KeyRound,
  CalendarPlus,
  Scissors,
  UserRound,
  Users,
} from 'lucide-react';
import { RoleGuard } from '@/features/auth/RoleGuard';
import { useAuth } from '@/features/auth/auth-context';
import { BarberAgendaPanel } from '@/features/operacional/BarberAgendaPanel';
import { FinanceiroTab } from '@/features/gestor/FinanceiroTab';
import { BalcaoTab } from '@/features/gestor/BalcaoTab';
import { EquipeTab } from '@/features/gestor/EquipeTab';
import { ServicosTab } from '@/features/gestor/ServicosTab';
import { HorariosTab } from '@/features/gestor/HorariosTab';
import { AcessosTab } from '@/features/gestor/AcessosTab';
import { ClientesTab } from '@/features/gestor/ClientesTab';

type GestorTabId =
  | 'financeiro'
  | 'agenda'
  | 'balcao'
  | 'clientes'
  | 'equipe'
  | 'horarios'
  | 'servicos'
  | 'acessos';

const TABS: Array<{
  id: GestorTabId;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}> = [
  { id: 'financeiro', label: 'Financeiro', icon: BarChart3 },
  { id: 'agenda', label: 'Agenda Geral', icon: CalendarCheck },
  { id: 'balcao', label: 'Balcão', icon: CalendarPlus },
  { id: 'clientes', label: 'Clientes', icon: UserRound },
  { id: 'equipe', label: 'Equipe', icon: Users },
  { id: 'horarios', label: 'Horários e Feriados', icon: CalendarClock },
  { id: 'servicos', label: 'Serviços', icon: Scissors },
  { id: 'acessos', label: 'Acessos', icon: KeyRound },
];

export default function GestorPainelPage() {
  const { user } = useAuth();
  const [activeTab, setActiveTab] = useState<GestorTabId>('financeiro');

  return (
    <RoleGuard allowedRoles={['ROLE_GESTOR']}>
      <div className="mx-auto max-w-[1200px] px-4 py-8 sm:px-6 sm:py-10">
        <header className="mb-6">
          <h1 className="text-2xl font-extrabold text-slate-50 sm:text-3xl">
            Central do <span className="text-sky-400">Gestor</span>
          </h1>
          <p className="mt-1 text-sm text-slate-300">
            Olá, {user?.nome}. Acompanhe o caixa do período, comissões, histórico imutável, agenda geral e cadastros.
          </p>
        </header>

        {/* Tabs responsivas com scroll horizontal suave no mobile e alvos >= 44px */}
        <nav aria-label="Áreas de gestão" className="mb-6 overflow-x-auto pb-1">
          <div
            role="tablist"
            className="inline-flex min-w-full gap-1.5 rounded-[14px] border border-slate-800 bg-[#0E131F] p-1.5 sm:min-w-0"
          >
            {TABS.map((tab) => {
              const Icon = tab.icon;
              const active = activeTab === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => setActiveTab(tab.id)}
                  className={[
                    'inline-flex min-h-[44px] shrink-0 items-center gap-2 rounded-[10px] px-4 text-sm font-semibold transition-colors cursor-pointer',
                    active
                      ? 'bg-blue-600 text-white shadow-sm'
                      : 'text-slate-300 hover:bg-white/5 hover:text-white',
                  ].join(' ')}
                >
                  <Icon className="h-4 w-4" aria-hidden="true" />
                  <span>{tab.label}</span>
                </button>
              );
            })}
          </div>
        </nav>

        {activeTab === 'financeiro' && <FinanceiroTab />}
        {activeTab === 'agenda' && <BarberAgendaPanel mode="gestor" />}
        {activeTab === 'balcao' && (
          <BalcaoTab onBooked={() => setActiveTab('agenda')} />
        )}
        {activeTab === 'clientes' && <ClientesTab />}
        {activeTab === 'equipe' && <EquipeTab />}
        {activeTab === 'horarios' && <HorariosTab />}
        {activeTab === 'servicos' && <ServicosTab />}
        {activeTab === 'acessos' && <AcessosTab />}
      </div>
    </RoleGuard>
  );
}
