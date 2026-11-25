'use client';

import React, { useMemo, useState } from 'react';
import Link from 'next/link';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Award,
  CalendarPlus,
  CheckCircle2,
  Clock,
  Info,
  XCircle,
} from 'lucide-react';
import type { AgendamentoResponseDTO, StatusAgendamento } from '@shared/types/api';
import {
  formatCurrencyBRL,
  formatDateTimeBR,
  STATUS_AGENDAMENTO_LABEL,
} from '@shared/utils/formatters';
import { agendamentoApi } from '@/lib/api/endpoints';
import { RoleGuard } from '@/features/auth/RoleGuard';
import { ExcluirContaSection } from '@/features/auth/ExcluirContaSection';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';

function StatusBadge({ status }: { status: StatusAgendamento }) {
  if (status === 'CONCLUIDO') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/15 px-3 py-1 text-xs font-bold text-emerald-300">
        <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
        {STATUS_AGENDAMENTO_LABEL[status]}
      </span>
    );
  }
  if (status === 'CANCELADO') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full bg-red-500/15 px-3 py-1 text-xs font-bold text-red-300">
        <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
        {STATUS_AGENDAMENTO_LABEL[status]}
      </span>
    );
  }
  if (status === 'NAO_COMPARECEU') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-500/15 px-3 py-1 text-xs font-bold text-amber-300">
        <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
        {STATUS_AGENDAMENTO_LABEL[status]}
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1.5 rounded-full bg-blue-500/15 px-3 py-1 text-xs font-bold text-sky-300">
      <Clock className="h-3.5 w-3.5" aria-hidden="true" />
      {STATUS_AGENDAMENTO_LABEL[status]}
    </span>
  );
}

export default function MeusAgendamentosPage() {
  const queryClient = useQueryClient();
  const { showToast } = useToast();
  const [filter, setFilter] = useState<'ativos' | 'todos'>('ativos');
  const [cancelTarget, setCancelTarget] = useState<AgendamentoResponseDTO | null>(null);

  const agendamentosQuery = useQuery({
    queryKey: ['meus-agendamentos'],
    queryFn: () => agendamentoApi.meusAgendamentos(0, 30),
  });

  const fidelidadeQuery = useQuery({
    queryKey: ['minha-fidelidade'],
    queryFn: agendamentoApi.minhaFidelidade,
  });

  const cancelarMutation = useMutation({
    mutationFn: (id: number) => agendamentoApi.cancelar(id),
    onSuccess: () => {
      showToast('Agendamento cancelado com sucesso.');
      setCancelTarget(null);
      queryClient.invalidateQueries({ queryKey: ['meus-agendamentos'] });
      queryClient.invalidateQueries({ queryKey: ['disponibilidade'] });
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao cancelar.', 'error');
    },
  });

  const filteredList = useMemo(() => {
    const items = agendamentosQuery.data ?? [];
    if (filter === 'ativos') {
      return items.filter((a) => a.status === 'AGENDADO');
    }
    return items;
  }, [agendamentosQuery.data, filter]);

  const fid = fidelidadeQuery.data;
  const metaSelos = fid?.metaSelos || 10;
  const selosAtuais = fid?.selosNoCicloAtual ?? 0;

  return (
    <RoleGuard allowedRoles={['ROLE_CLIENTE']}>
      <div className="mx-auto max-w-[1000px] px-4 py-8 sm:px-6 sm:py-10">
        <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-extrabold text-slate-50 sm:text-3xl">
              Meus Agendamentos
            </h1>
            <p className="mt-1 text-sm text-slate-300">
              Acompanhe seus horários marcados e seu Cartão Fidelidade.
            </p>
          </div>
          <Link
            href="/agendar"
            className="inline-flex min-h-[44px] items-center gap-2 rounded-[10px] bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-500"
          >
            <CalendarPlus className="h-4 w-4" aria-hidden="true" />
            Novo Agendamento
          </Link>
        </div>

        {/* CARTÃO FIDELIDADE DIGITAL (CONTRATO CORRIGIDO) */}
        {fid && (
          <section
            aria-label="Cartão Fidelidade Digital"
            className="mb-7 rounded-[16px] border border-sky-400/40 bg-[#0E131F] p-5"
          >
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <Award className="h-6 w-6 text-sky-400" aria-hidden="true" />
                <div>
                  <h2 className="text-base font-bold text-slate-50">
                    Cartão Fidelidade Digital
                  </h2>
                  <p className="text-xs text-slate-300">
                    Visitas concluídas: <strong>{fid.totalAtendimentosConcluidos}</strong>
                    {fid.recompensasAcumuladas > 0 && (
                      <> • Prêmios conquistados: <strong>{fid.recompensasAcumuladas}</strong></>
                    )}
                  </p>
                </div>
              </div>

              <span className="rounded-full bg-blue-600/20 px-3 py-1 text-xs font-bold text-sky-300">
                {fid.proximaVisitaComRecompensa
                  ? '🎁 Próxima visita premiada!'
                  : `${selosAtuais}/${metaSelos} selos`}
              </span>
            </div>

            <div className="mt-4 flex flex-wrap gap-2" aria-label="Selos de fidelidade">
              {Array.from({ length: metaSelos }).map((_, idx) => {
                const stampNum = idx + 1;
                const filled = fid.proximaVisitaComRecompensa || stampNum <= selosAtuais;
                return (
                  <span
                    key={stampNum}
                    className={[
                      'inline-flex h-9 w-9 items-center justify-center rounded-full border text-xs font-bold',
                      filled
                        ? 'border-sky-400 bg-sky-400 text-slate-950'
                        : 'border-slate-700 bg-[#141C2E] text-slate-300',
                    ].join(' ')}
                  >
                    {filled ? '★' : stampNum}
                  </span>
                );
              })}
            </div>

            <p className="mt-3 text-sm text-slate-200">
              {fid.proximaVisitaComRecompensa ? (
                <span className="font-semibold text-emerald-300">
                  Parabéns! Você completou o ciclo e tem direito ao benefício fidelidade na próxima visita.
                </span>
              ) : (
                <>
                  Faltam <strong>{fid.faltamParaRecompensa}</strong> atendimento(s) concluído(s) para completar o cartão.
                </>
              )}
            </p>
          </section>
        )}

        {/* FILTROS */}
        <div className="mb-4 flex gap-2">
          <button
            type="button"
            onClick={() => setFilter('ativos')}
            className={[
              'min-h-[44px] rounded-[10px] border px-4 text-sm font-semibold cursor-pointer',
              filter === 'ativos'
                ? 'border-sky-400 bg-blue-600 text-white'
                : 'border-slate-800 bg-[#0E131F] text-slate-300 hover:text-white',
            ].join(' ')}
          >
            Próximos / Ativos
          </button>
          <button
            type="button"
            onClick={() => setFilter('todos')}
            className={[
              'min-h-[44px] rounded-[10px] border px-4 text-sm font-semibold cursor-pointer',
              filter === 'todos'
                ? 'border-sky-400 bg-blue-600 text-white'
                : 'border-slate-800 bg-[#0E131F] text-slate-300 hover:text-white',
            ].join(' ')}
          >
            Histórico Completo
          </button>
        </div>

        {/* LISTAGEM */}
        {agendamentosQuery.isLoading && <LoadingCards count={3} />}

        {agendamentosQuery.isError && (
          <ErrorState
            message={
              agendamentosQuery.error instanceof Error
                ? agendamentosQuery.error.message
                : 'Erro ao carregar seus agendamentos.'
            }
            onRetry={() => agendamentosQuery.refetch()}
          />
        )}

        {agendamentosQuery.isSuccess && filteredList.length === 0 && (
          <EmptyState
            title={
              filter === 'ativos'
                ? 'Nenhum agendamento ativo'
                : 'Você ainda não possui agendamentos'
            }
            description="Quando marcar seu próximo horário, ele aparecerá aqui."
            action={
              <Link
                href="/agendar"
                className="inline-flex min-h-[44px] items-center rounded-[10px] bg-blue-600 px-5 text-sm font-semibold text-white hover:bg-blue-500"
              >
                Agendar agora
              </Link>
            }
          />
        )}

        {agendamentosQuery.isSuccess && filteredList.length > 0 && (
          <div className="space-y-3">
            {filteredList.map((item) => (
              <article
                key={item.id}
                className="flex flex-col justify-between gap-4 rounded-[14px] border border-slate-800 bg-[#0E131F] p-4 sm:flex-row sm:items-center"
              >
                <div className="space-y-1.5">
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="text-base font-bold text-slate-100">
                      {item.servicoNome || 'Atendimento'}
                    </h3>
                    <StatusBadge status={item.status} />
                  </div>
                  <p className="text-sm text-slate-300">
                    Barbeiro: <strong className="text-slate-100">{item.barbeiroNome}</strong> •{' '}
                    <span>{formatDateTimeBR(item.dataHora)}h</span>
                    {item.preco !== null && (
                      <>
                        {' '}• <strong className="text-sky-400">{formatCurrencyBRL(item.preco)}</strong>
                      </>
                    )}
                  </p>
                  {item.notaAlteracao && (
                    <p className="inline-flex items-center gap-1.5 rounded-lg bg-slate-800/70 px-2.5 py-1 text-xs text-slate-200">
                      <Info className="h-3.5 w-3.5 text-sky-400" aria-hidden="true" />
                      {item.notaAlteracao}
                    </p>
                  )}
                </div>

                {item.status === 'AGENDADO' && (
                  <Button
                    variant="ghost"
                    className="border-red-500/40 text-red-300 hover:bg-red-500/10"
                    onClick={() => setCancelTarget(item)}
                  >
                    Cancelar
                  </Button>
                )}
              </article>
            ))}
          </div>
        )}

        {/* MODAL DE CONFIRMAÇÃO DE CANCELAMENTO */}
        <Dialog
          open={Boolean(cancelTarget)}
          onClose={() => setCancelTarget(null)}
          title="Cancelar Agendamento"
          description="Cancelamentos devem respeitar a antecedência mínima de 1 hora."
        >
          {cancelTarget && (
            <div>
              <p className="rounded-[10px] border border-slate-800 bg-[#141C2E] p-3.5 text-sm text-slate-200">
                <strong>{cancelTarget.servicoNome || 'Atendimento'}</strong> com{' '}
                <strong>{cancelTarget.barbeiroNome}</strong> em{' '}
                <strong>{formatDateTimeBR(cancelTarget.dataHora)}h</strong>.
              </p>

              <div className="mt-5 flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
                <Button variant="ghost" onClick={() => setCancelTarget(null)}>
                  Voltar
                </Button>
                <Button
                  variant="danger"
                  loading={cancelarMutation.isPending}
                  onClick={() => cancelarMutation.mutate(cancelTarget.id)}
                >
                  Confirmar Cancelamento
                </Button>
              </div>
            </div>
          )}
        </Dialog>

        <ExcluirContaSection />
      </div>
    </RoleGuard>
  );
}
