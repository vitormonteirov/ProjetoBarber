'use client';

import React from 'react';
import { RoleGuard } from '@/features/auth/RoleGuard';
import { useAuth } from '@/features/auth/auth-context';
import { BarberAgendaPanel } from '@/features/operacional/BarberAgendaPanel';

export default function BarbeiroAgendaPage() {
  const { user } = useAuth();

  return (
    <RoleGuard allowedRoles={['ROLE_BARBEIRO', 'ROLE_GESTOR']}>
      <div className="mx-auto max-w-[1200px] px-4 py-8 sm:px-6">
        <div className="mb-6">
          <p className="text-xs font-bold uppercase tracking-widest text-sky-400">
            Operação Diária
          </p>
          <h1 className="mt-1 text-2xl font-extrabold text-slate-50 sm:text-3xl">
            Agenda do Barbeiro
          </h1>
          <p className="mt-1 text-sm text-slate-300">
            Profissional: <strong className="text-slate-100">{user?.nome}</strong> • Conclua atendimentos, envie lembrete no WhatsApp ou bloqueie folgas.
          </p>
        </div>

        <BarberAgendaPanel mode={user?.role === 'ROLE_GESTOR' ? 'gestor' : 'barbeiro'} />
      </div>
    </RoleGuard>
  );
}
