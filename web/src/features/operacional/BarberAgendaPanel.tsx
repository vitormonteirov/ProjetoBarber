'use client';

import React, { useMemo, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  Lock,
  MessageCircle,
  MoreHorizontal,
  RefreshCw,
  Trash2,
  XCircle,
} from 'lucide-react';
import type { AgendamentoResponseDTO, FormaPagamento } from '@shared/types/api';
import {
  buildWhatsAppReminderUrl,
  FORMA_PAGAMENTO_LABEL,
  formatCurrencyBRL,
  formatDateBR,
  formatDateTimeBR,
  formatTimeBR,
  getTodayIsoLocal,
} from '@shared/utils/formatters';
import { barbeiroApi, catalogoApi, gestorApi } from '@/lib/api/endpoints';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';

type SubTab = 'agenda' | 'bloqueios';
type ActionKind = 'opcoes' | 'concluir' | 'reagendar' | 'noshow' | 'cancelar';

const FORMAS_PAGAMENTO: FormaPagamento[] = [
  'PIX',
  'DINHEIRO',
  'CARTAO_DEBITO',
  'CARTAO_CREDITO',
];

export function BarberAgendaPanel({
  mode,
  onBookedOrChanged,
}: {
  mode: 'barbeiro' | 'gestor';
  onBookedOrChanged?: () => void;
}) {
  const queryClient = useQueryClient();
  const { showToast } = useToast();

  const [subTab, setSubTab] = useState<SubTab>('agenda');
  const [selectedItem, setSelectedItem] = useState<AgendamentoResponseDTO | null>(null);
  const [actionKind, setActionKind] = useState<ActionKind | null>(null);

  // Form Concluir
  const [valorPago, setValorPago] = useState('');
  const [formaPagamento, setFormaPagamento] = useState<FormaPagamento>('PIX');
  const [aplicarDescontoFidelidade, setAplicarDescontoFidelidade] = useState(false);

  // Form Reagendar
  const [novaData, setNovaData] = useState('');
  const [novaHora, setNovaHora] = useState('');
  const [notaAlteracao, setNotaAlteracao] = useState('');

  // Form Cancelar / No-Show
  const [motivoTexto, setMotivoTexto] = useState('');

  // Form Bloqueio
  const [bloqueioBarbeiroId, setBloqueioBarbeiroId] = useState('');
  const [bloqueioData, setBloqueioData] = useState(() => getTodayIsoLocal());
  const [bloqueioHoraIni, setBloqueioHoraIni] = useState('12:00');
  const [bloqueioHoraFim, setBloqueioHoraFim] = useState('14:00');
  const [bloqueioMotivo, setBloqueioMotivo] = useState('');
  const [removerBloqueioId, setRemoverBloqueioId] = useState<number | null>(null);

  const agendaQuery = useQuery({
    queryKey: ['operacional', 'agenda', mode],
    queryFn: () =>
      mode === 'gestor'
        ? gestorApi.listarAgendamentos('AGENDADO', 0, 100)
        : barbeiroApi.minhaAgenda(0, 100),
  });

  const bloqueiosQuery = useQuery({
    queryKey: ['operacional', 'bloqueios'],
    queryFn: () => barbeiroApi.listarBloqueios(0, 50),
  });

  const barbeirosQuery = useQuery({
    queryKey: ['catalogo', 'barbeiros'],
    queryFn: () => catalogoApi.listarBarbeiros(true, 50),
    enabled: mode === 'gestor',
  });

  const pendentes = useMemo(
    () => (agendaQuery.data ?? []).filter((a) => a.status === 'AGENDADO'),
    [agendaQuery.data],
  );

  function closeModal() {
    setSelectedItem(null);
    setActionKind(null);
  }

  function openConcluir(item: AgendamentoResponseDTO) {
    setSelectedItem(item);
    setValorPago(item.preco !== null && item.preco !== undefined ? Number(item.preco).toFixed(2) : '');
    setFormaPagamento('PIX');
    setAplicarDescontoFidelidade(Boolean(item.clienteElegivelDescontoFidelidade));
    setActionKind('concluir');
  }

  function openReagendar(item: AgendamentoResponseDTO) {
    setSelectedItem(item);
    const [datePart, timePart] = item.dataHora.split('T');
    setNovaData(datePart ?? getTodayIsoLocal());
    setNovaHora((timePart ?? '09:00').slice(0, 5));
    setNotaAlteracao('');
    setActionKind('reagendar');
  }

  function openNoShow(item: AgendamentoResponseDTO) {
    setSelectedItem(item);
    setMotivoTexto('Cliente não compareceu no horário agendado');
    setActionKind('noshow');
  }

  function openCancelar(item: AgendamentoResponseDTO) {
    setSelectedItem(item);
    setMotivoTexto('Solicitado pelo cliente / imprevisto na agenda');
    setActionKind('cancelar');
  }

  function invalidateAll() {
    queryClient.invalidateQueries({ queryKey: ['operacional'] });
    queryClient.invalidateQueries({ queryKey: ['gestor'] });
    queryClient.invalidateQueries({ queryKey: ['disponibilidade'] });
    onBookedOrChanged?.();
  }

  const concluirMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem) throw new Error('Agendamento inválido.');
      const parsedVal = valorPago.trim() !== '' ? Number(valorPago) : null;
      return barbeiroApi.concluirAtendimento(selectedItem.id, {
        valorPago: parsedVal,
        formaPagamento,
        descontoFidelidadeAplicado: selectedItem.clienteElegivelDescontoFidelidade
          ? aplicarDescontoFidelidade
          : false,
      });
    },
    onSuccess: () => {
      showToast('Atendimento concluído e registrado no caixa!');
      closeModal();
      invalidateAll();
    },
    onError: (err) => showToast(err instanceof Error ? err.message : 'Erro ao concluir.', 'error'),
  });

  const reagendarMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem) throw new Error('Agendamento inválido.');
      if (!novaData || !novaHora || !notaAlteracao.trim()) {
        throw new Error('Preencha nova data, horário e justificativa.');
      }
      const horaFull = novaHora.length === 5 ? `${novaHora}:00` : novaHora;
      return barbeiroApi.alterarHorario(selectedItem.id, {
        novaDataHora: `${novaData}T${horaFull}`,
        notaAlteracao: notaAlteracao.trim(),
      });
    },
    onSuccess: () => {
      showToast('Horário alterado com sucesso!');
      closeModal();
      invalidateAll();
    },
    onError: (err) => showToast(err instanceof Error ? err.message : 'Erro ao alterar horário.', 'error'),
  });

  const noShowMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem) throw new Error('Agendamento inválido.');
      return barbeiroApi.marcarNaoCompareceu(selectedItem.id, motivoTexto.trim());
    },
    onSuccess: () => {
      showToast('Ausência (No-Show) registrada.', 'info');
      closeModal();
      invalidateAll();
    },
    onError: (err) => showToast(err instanceof Error ? err.message : 'Erro ao registrar falta.', 'error'),
  });

  const cancelarMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem) throw new Error('Agendamento inválido.');
      if (!motivoTexto.trim()) throw new Error('Informe o motivo do cancelamento.');
      return barbeiroApi.cancelarOperacional(selectedItem.id, {
        motivo: motivoTexto.trim(),
      });
    },
    onSuccess: () => {
      showToast('Agendamento cancelado com sucesso.');
      closeModal();
      invalidateAll();
    },
    onError: (err) => showToast(err instanceof Error ? err.message : 'Erro ao cancelar.', 'error'),
  });

  const criarBloqueioMutation = useMutation({
    mutationFn: () => {
      if (mode === 'gestor' && !bloqueioBarbeiroId) {
        throw new Error('Selecione o barbeiro para o bloqueio.');
      }
      if (!bloqueioData || !bloqueioHoraIni || !bloqueioHoraFim || !bloqueioMotivo.trim()) {
        throw new Error('Preencha data, início, fim e motivo do bloqueio.');
      }
      return barbeiroApi.criarBloqueio({
        barbeiroId: mode === 'gestor' ? Number(bloqueioBarbeiroId) : undefined,
        dataHoraInicio: `${bloqueioData}T${bloqueioHoraIni}:00`,
        dataHoraFim: `${bloqueioData}T${bloqueioHoraFim}:00`,
        motivo: bloqueioMotivo.trim(),
      });
    },
    onSuccess: () => {
      showToast('Bloqueio registrado na agenda!');
      setBloqueioMotivo('');
      invalidateAll();
    },
    onError: (err) => showToast(err instanceof Error ? err.message : 'Erro ao criar bloqueio.', 'error'),
  });

  const removerBloqueioMutation = useMutation({
    mutationFn: (id: number) => barbeiroApi.removerBloqueio(id),
    onSuccess: () => {
      showToast('Bloqueio removido e horários liberados.');
      setRemoverBloqueioId(null);
      invalidateAll();
    },
    onError: (err) => showToast(err instanceof Error ? err.message : 'Erro ao remover bloqueio.', 'error'),
  });

  return (
    <div>
      {/* Navegação interna mobile-first */}
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div
          role="tablist"
          aria-label="Visões da agenda"
          className="inline-flex rounded-[12px] border border-slate-800 bg-[#0E131F] p-1"
        >
          <button
            type="button"
            role="tab"
            aria-selected={subTab === 'agenda'}
            onClick={() => setSubTab('agenda')}
            className={[
              'min-h-[44px] rounded-[8px] px-4 text-sm font-semibold cursor-pointer',
              subTab === 'agenda'
                ? 'bg-blue-600 text-white'
                : 'text-slate-300 hover:text-white',
            ].join(' ')}
          >
            Atendimentos ({pendentes.length})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={subTab === 'bloqueios'}
            onClick={() => setSubTab('bloqueios')}
            className={[
              'min-h-[44px] rounded-[8px] px-4 text-sm font-semibold cursor-pointer',
              subTab === 'bloqueios'
                ? 'bg-blue-600 text-white'
                : 'text-slate-300 hover:text-white',
            ].join(' ')}
          >
            Folgas e Bloqueios ({bloqueiosQuery.data?.length ?? 0})
          </button>
        </div>

        <Button
          variant="secondary"
          onClick={() => {
            agendaQuery.refetch();
            bloqueiosQuery.refetch();
          }}
        >
          <RefreshCw className="h-4 w-4" aria-hidden="true" />
          Atualizar
        </Button>
      </div>

      {/* ABA AGENDA */}
      {subTab === 'agenda' && (
        <div>
          {agendaQuery.isLoading && <LoadingCards count={3} />}
          {agendaQuery.isError && (
            <ErrorState
              message={
                agendaQuery.error instanceof Error
                  ? agendaQuery.error.message
                  : 'Erro ao carregar agenda.'
              }
              onRetry={() => agendaQuery.refetch()}
            />
          )}
          {agendaQuery.isSuccess && pendentes.length === 0 && (
            <EmptyState
              title="Nenhum atendimento pendente"
              description="Todos os agendamentos ativos desta lista já foram concluídos ou não há horários futuros."
            />
          )}

          {agendaQuery.isSuccess && pendentes.length > 0 && (
            <div className="space-y-3">
              {pendentes.map((item) => {
                const clienteNome = item.clienteNome || item.nomeNaoUsuario || 'Cliente';
                const telefone = item.clienteTelefone || item.telefoneNaoUsuario || '';
                const waUrl = telefone
                  ? buildWhatsAppReminderUrl({
                      telefone,
                      clienteNome,
                      servicoNome: item.servicoNome || 'Atendimento',
                      barbeiroNome: item.barbeiroNome,
                      dataHora: item.dataHora,
                    })
                  : null;
                const faltas = Number(item.clienteFaltasCount || 0);
                const concluidos = Number(item.clienteTotalConcluidos || 0);

                return (
                  <article
                    key={item.id}
                    className="flex flex-col justify-between gap-4 rounded-[14px] border border-slate-800 bg-[#0E131F] p-4 sm:flex-row sm:items-center sm:p-5"
                  >
                    <div className="space-y-1.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="rounded-lg bg-blue-600/20 px-2.5 py-1 text-sm font-extrabold text-sky-300">
                          {formatTimeBR(item.dataHora)}h
                        </span>
                        <span className="text-xs font-semibold text-slate-300">
                          {formatDateBR(item.dataHora)}
                        </span>
                        <h3 className="text-base font-bold text-slate-50">{clienteNome}</h3>
                        {item.isNaoUsuario && (
                          <span className="rounded-full bg-slate-800 px-2.5 py-0.5 text-xs font-semibold text-slate-200">
                            Balcão
                          </span>
                        )}
                      </div>

                      <p className="text-sm text-slate-300">
                        <strong className="text-slate-100">{item.servicoNome || 'Serviço'}</strong>
                        {mode === 'gestor' && (
                          <> • Barbeiro: <strong className="text-slate-100">{item.barbeiroNome}</strong></>
                        )}
                        {' '}• {item.duracaoTotalMinutos || 30} min •{' '}
                        <strong className="text-sky-400">{formatCurrencyBRL(item.preco)}</strong>
                      </p>

                      {(faltas > 0 || item.clienteElegivelDescontoFidelidade || concluidos > 0) && (
                        <div className="flex flex-wrap gap-2 pt-1">
                          {faltas > 0 && (
                            <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/15 px-2.5 py-0.5 text-xs font-semibold text-amber-300">
                              <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
                              {faltas} falta(s) anterior(es)
                            </span>
                          )}
                          {item.clienteElegivelDescontoFidelidade ? (
                            <span className="inline-flex items-center gap-1 rounded-full bg-emerald-500/15 px-2.5 py-0.5 text-xs font-semibold text-emerald-300">
                              🎁 Prêmio fidelidade ({concluidos} cortes)
                            </span>
                          ) : concluidos > 0 ? (
                            <span className="inline-flex items-center gap-1 rounded-full bg-blue-500/15 px-2.5 py-0.5 text-xs font-semibold text-sky-300">
                              ⭐ {concluidos} visita(s)
                            </span>
                          ) : null}
                        </div>
                      )}
                    </div>

                    {/* Hierarquia limpa: 1 ação primária + WhatsApp + menu "Opções" */}
                    <div className="flex flex-wrap items-center gap-2">
                      <Button onClick={() => openConcluir(item)} className="flex-1 sm:flex-initial">
                        <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                        Concluir
                      </Button>

                      {waUrl && (
                        <a
                          href={waUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="inline-flex min-h-[44px] items-center justify-center gap-1.5 rounded-[10px] border border-emerald-500/40 bg-emerald-500/10 px-3.5 text-sm font-semibold text-emerald-300 hover:bg-emerald-500/20"
                        >
                          <MessageCircle className="h-4 w-4" aria-hidden="true" />
                          <span>WhatsApp</span>
                        </a>
                      )}

                      <Button
                        variant="secondary"
                        aria-label={`Mais opções para agendamento de ${clienteNome}`}
                        onClick={() => {
                          setSelectedItem(item);
                          setActionKind('opcoes');
                        }}
                      >
                        <MoreHorizontal className="h-4 w-4" aria-hidden="true" />
                        <span>Opções</span>
                      </Button>
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* ABA BLOQUEIOS */}
      {subTab === 'bloqueios' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5">
            <h2 className="flex items-center gap-2 text-lg font-bold text-slate-50">
              <Lock className="h-5 w-5 text-sky-400" aria-hidden="true" />
              Bloquear Horário / Folga
            </h2>
            <p className="mt-1 mb-4 text-sm text-slate-300">
              Intervalos bloqueados ficam indisponíveis para agendamento pelos clientes.
            </p>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                criarBloqueioMutation.mutate();
              }}
              className="space-y-4"
            >
              {mode === 'gestor' && (
                <div>
                  <label htmlFor="bloq-barbeiro" className="mb-1.5 block text-sm font-semibold text-slate-200">
                    Barbeiro *
                  </label>
                  <select
                    id="bloq-barbeiro"
                    required
                    value={bloqueioBarbeiroId}
                    onChange={(e) => setBloqueioBarbeiroId(e.target.value)}
                    className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                  >
                    <option value="">Selecione o barbeiro...</option>
                    {(barbeirosQuery.data ?? []).map((b) => (
                      <option key={b.id} value={b.id}>
                        {b.nome}
                      </option>
                    ))}
                  </select>
                </div>
              )}

              <div>
                <label htmlFor="bloq-data" className="mb-1.5 block text-sm font-semibold text-slate-200">
                  Data *
                </label>
                <input
                  id="bloq-data"
                  type="date"
                  required
                  value={bloqueioData}
                  onChange={(e) => setBloqueioData(e.target.value)}
                  className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label htmlFor="bloq-ini" className="mb-1.5 block text-sm font-semibold text-slate-200">
                    Início *
                  </label>
                  <input
                    id="bloq-ini"
                    type="time"
                    required
                    value={bloqueioHoraIni}
                    onChange={(e) => setBloqueioHoraIni(e.target.value)}
                    className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                  />
                </div>
                <div>
                  <label htmlFor="bloq-fim" className="mb-1.5 block text-sm font-semibold text-slate-200">
                    Fim *
                  </label>
                  <input
                    id="bloq-fim"
                    type="time"
                    required
                    value={bloqueioHoraFim}
                    onChange={(e) => setBloqueioHoraFim(e.target.value)}
                    className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                  />
                </div>
              </div>

              <div>
                <label htmlFor="bloq-motivo" className="mb-1.5 block text-sm font-semibold text-slate-200">
                  Motivo *
                </label>
                <input
                  id="bloq-motivo"
                  type="text"
                  required
                  value={bloqueioMotivo}
                  onChange={(e) => setBloqueioMotivo(e.target.value)}
                  placeholder="Ex: Consulta médica / Folga à tarde"
                  className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                />
              </div>

              <Button type="submit" fullWidth loading={criarBloqueioMutation.isPending}>
                Registrar Bloqueio
              </Button>
            </form>
          </section>

          <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5">
            <h2 className="mb-4 text-lg font-bold text-slate-50">Bloqueios Cadastrados</h2>
            {bloqueiosQuery.isLoading && <LoadingCards count={2} />}
            {bloqueiosQuery.isError && (
              <ErrorState
                message={
                  bloqueiosQuery.error instanceof Error
                    ? bloqueiosQuery.error.message
                    : 'Erro ao listar bloqueios.'
                }
                onRetry={() => bloqueiosQuery.refetch()}
              />
            )}
            {bloqueiosQuery.isSuccess && bloqueiosQuery.data.length === 0 && (
              <EmptyState
                title="Nenhum bloqueio ativo"
                description="Sua agenda está seguindo o expediente padrão."
              />
            )}
            {bloqueiosQuery.isSuccess && bloqueiosQuery.data.length > 0 && (
              <div className="space-y-3">
                {bloqueiosQuery.data.map((b) => (
                  <div
                    key={b.id}
                    className="flex flex-wrap items-center justify-between gap-3 rounded-[12px] border border-slate-800 bg-[#141C2E] p-3.5"
                  >
                    <div>
                      <p className="text-sm font-bold text-slate-100">
                        {b.barbeiroNome} — <span className="font-normal text-slate-300">{b.motivo}</span>
                      </p>
                      <p className="mt-0.5 text-xs text-sky-300">
                        {formatDateTimeBR(b.dataHoraInicio)}h até {formatDateTimeBR(b.dataHoraFim)}h
                      </p>
                    </div>
                    <Button
                      variant="ghost"
                      className="border-red-500/40 text-red-300 hover:bg-red-500/10"
                      onClick={() => setRemoverBloqueioId(b.id)}
                    >
                      <Trash2 className="h-4 w-4" aria-hidden="true" />
                      Remover
                    </Button>
                  </div>
                ))}
              </div>
            )}
          </section>
        </div>
      )}

      {/* DIALOG MENU DE OPÇÕES SEGURAS */}
      <Dialog
        open={Boolean(selectedItem && actionKind === 'opcoes')}
        onClose={closeModal}
        title="Opções do Agendamento"
        description={
          selectedItem
            ? `#${selectedItem.id} • ${selectedItem.clienteNome || selectedItem.nomeNaoUsuario} às ${formatTimeBR(selectedItem.dataHora)}h`
            : undefined
        }
      >
        {selectedItem && (
          <div className="flex flex-col gap-2.5">
            <Button
              variant="secondary"
              fullWidth
              onClick={() => openReagendar(selectedItem)}
              className="justify-start"
            >
              <CalendarClock className="h-4 w-4 text-sky-400" aria-hidden="true" />
              Alterar Horário / Reagendar
            </Button>
            <Button
              variant="secondary"
              fullWidth
              onClick={() => openNoShow(selectedItem)}
              className="justify-start border-amber-500/40 text-amber-200"
            >
              <AlertTriangle className="h-4 w-4 text-amber-400" aria-hidden="true" />
              Registrar Falta (No-Show)
            </Button>
            <Button
              variant="secondary"
              fullWidth
              onClick={() => openCancelar(selectedItem)}
              className="justify-start border-red-500/40 text-red-200"
            >
              <XCircle className="h-4 w-4 text-red-400" aria-hidden="true" />
              Cancelar Agendamento
            </Button>
          </div>
        )}
      </Dialog>

      {/* DIALOG CONCLUIR ATENDIMENTO */}
      <Dialog
        open={Boolean(selectedItem && actionKind === 'concluir')}
        onClose={closeModal}
        title="Concluir Atendimento"
        description={
          selectedItem
            ? `${selectedItem.servicoNome || 'Atendimento'} • ${selectedItem.clienteNome || selectedItem.nomeNaoUsuario}`
            : undefined
        }
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            concluirMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label htmlFor="concluir-valor" className="mb-1.5 block text-sm font-semibold text-slate-200">
              Valor Pago (R$)
            </label>
            <input
              id="concluir-valor"
              type="number"
              inputMode="decimal"
              min="0"
              step="0.01"
              required
              value={valorPago}
              onChange={(e) => setValorPago(e.target.value)}
              className="min-h-[48px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3.5 text-lg font-bold text-slate-100"
            />
          </div>

          <div>
            <span className="mb-2 block text-sm font-semibold text-slate-200">
              Forma de Pagamento
            </span>
            <div className="grid grid-cols-2 gap-2" role="radiogroup" aria-label="Forma de pagamento">
              {FORMAS_PAGAMENTO.map((fp) => {
                const active = formaPagamento === fp;
                return (
                  <button
                    key={fp}
                    type="button"
                    role="radio"
                    aria-checked={active}
                    onClick={() => setFormaPagamento(fp)}
                    className={[
                      'min-h-[48px] rounded-[10px] border px-3 text-sm font-bold cursor-pointer',
                      active
                        ? 'border-sky-400 bg-blue-600 text-white'
                        : 'border-slate-700 bg-[#141C2E] text-slate-200 hover:border-slate-500',
                    ].join(' ')}
                  >
                    {FORMA_PAGAMENTO_LABEL[fp]}
                  </button>
                );
              })}
            </div>
          </div>

          {selectedItem?.clienteElegivelDescontoFidelidade && (
            <label
              htmlFor="concluir-fidelidade"
              className="flex cursor-pointer items-start gap-3 rounded-[10px] border border-emerald-500/40 bg-emerald-500/10 p-3.5 text-sm text-emerald-100"
            >
              <input
                id="concluir-fidelidade"
                type="checkbox"
                checked={aplicarDescontoFidelidade}
                onChange={(e) => setAplicarDescontoFidelidade(e.target.checked)}
                className="mt-0.5 h-5 w-5 shrink-0 accent-emerald-500"
              />
              <span>
                <strong className="block font-bold text-emerald-200">
                  Aplicar benefício de fidelidade (10ª visita)
                </strong>
                <span className="text-xs text-emerald-100/80">
                  Registra no histórico/caixa que este atendimento recebeu a recompensa do cartão
                  fidelidade.
                </span>
              </span>
            </label>
          )}

          <div className="flex flex-col-reverse gap-2 pt-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={closeModal}>
              Voltar
            </Button>
            <Button type="submit" size="lg" loading={concluirMutation.isPending}>
              Confirmar e Dar Baixa
            </Button>
          </div>
        </form>
      </Dialog>

      {/* DIALOG REAGENDAR */}
      <Dialog
        open={Boolean(selectedItem && actionKind === 'reagendar')}
        onClose={closeModal}
        title="Alterar Horário"
        description="Defina a nova data/hora e o motivo para rastreabilidade."
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            reagendarMutation.mutate();
          }}
          className="space-y-4"
        >
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="reag-data" className="mb-1.5 block text-sm font-semibold text-slate-200">
                Nova Data *
              </label>
              <input
                id="reag-data"
                type="date"
                required
                value={novaData}
                onChange={(e) => setNovaData(e.target.value)}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
            <div>
              <label htmlFor="reag-hora" className="mb-1.5 block text-sm font-semibold text-slate-200">
                Novo Horário *
              </label>
              <input
                id="reag-hora"
                type="time"
                required
                value={novaHora}
                onChange={(e) => setNovaHora(e.target.value)}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
          </div>

          <div>
            <label htmlFor="reag-nota" className="mb-1.5 block text-sm font-semibold text-slate-200">
              Justificativa *
            </label>
            <input
              id="reag-nota"
              type="text"
              required
              value={notaAlteracao}
              onChange={(e) => setNotaAlteracao(e.target.value)}
              placeholder="Ex: Cliente pediu ajuste pelo WhatsApp"
              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
            />
          </div>

          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={closeModal}>
              Voltar
            </Button>
            <Button type="submit" loading={reagendarMutation.isPending}>
              Salvar Novo Horário
            </Button>
          </div>
        </form>
      </Dialog>

      {/* DIALOG NO-SHOW OU CANCELAR */}
      <Dialog
        open={Boolean(selectedItem && (actionKind === 'noshow' || actionKind === 'cancelar'))}
        onClose={closeModal}
        title={actionKind === 'noshow' ? 'Registrar Falta (No-Show)' : 'Cancelar Agendamento'}
        description={
          actionKind === 'noshow'
            ? 'Encerra o horário sem cobrança e registra a falta no histórico do cliente.'
            : 'Informe o motivo do cancelamento para registro.'
        }
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (actionKind === 'noshow') noShowMutation.mutate();
            else cancelarMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label htmlFor="motivo-op" className="mb-1.5 block text-sm font-semibold text-slate-200">
              {actionKind === 'noshow' ? 'Observação (opcional)' : 'Motivo do cancelamento *'}
            </label>
            <input
              id="motivo-op"
              type="text"
              required={actionKind === 'cancelar'}
              value={motivoTexto}
              onChange={(e) => setMotivoTexto(e.target.value)}
              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
            />
          </div>

          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button variant="ghost" onClick={closeModal}>
              Voltar
            </Button>
            <Button
              type="submit"
              variant="danger"
              loading={noShowMutation.isPending || cancelarMutation.isPending}
            >
              {actionKind === 'noshow' ? 'Confirmar Falta' : 'Confirmar Cancelamento'}
            </Button>
          </div>
        </form>
      </Dialog>

      {/* DIALOG CONFIRMAR REMOÇÃO DE BLOQUEIO */}
      <Dialog
        open={removerBloqueioId !== null}
        onClose={() => setRemoverBloqueioId(null)}
        title="Remover Bloqueio"
        description="Deseja remover este bloqueio e liberar os horários na agenda novamente?"
      >
        <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          <Button variant="ghost" onClick={() => setRemoverBloqueioId(null)}>
            Voltar
          </Button>
          <Button
            variant="danger"
            loading={removerBloqueioMutation.isPending}
            onClick={() => removerBloqueioId !== null && removerBloqueioMutation.mutate(removerBloqueioId)}
          >
            Sim, Remover Bloqueio
          </Button>
        </div>
      </Dialog>
    </div>
  );
}
