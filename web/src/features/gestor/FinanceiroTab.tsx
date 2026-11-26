'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Calculator,
  Download,
  DollarSign,
  Percent,
  RefreshCw,
  Scissors,
  TrendingUp,
  Users,
} from 'lucide-react';
import type { CalculoComissaoBarbeiroDTO } from '@shared/types/api';
import {
  FORMA_PAGAMENTO_LABEL,
  formatCurrencyBRL,
  formatDateTimeBR,
  getTodayIsoLocal,
} from '@shared/utils/formatters';
import { catalogoApi, gestorApi, listarHistoricoCompleto } from '@/lib/api/endpoints';
import { Button } from '@/components/ui/Button';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';

type PresetPeriodo = 'hoje' | '7dias' | 'mes' | '12meses' | 'custom';

function getFirstDayOfMonthIso(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  return `${y}-${m}-01`;
}

function getDaysAgoIso(daysAgo: number): string {
  const d = new Date();
  d.setDate(d.getDate() - daysAgo);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

function formatPaymentLabel(fp: string): string {
  return FORMA_PAGAMENTO_LABEL[fp as keyof typeof FORMA_PAGAMENTO_LABEL] ?? fp;
}

const HISTORICO_PAGE_SIZE = 50;

/** Decimal no padrão pt-BR (vírgula) para o CSV separado por ";" abrir somável no Excel brasileiro. */
function decimalPtBr(valor: unknown): string {
  return Number(valor || 0).toFixed(2).replace(".", ",");
}

export function FinanceiroTab() {
  const queryClient = useQueryClient();
  const { showToast } = useToast();

  const [preset, setPreset] = useState<PresetPeriodo>('mes');
  const [dataInicio, setDataInicio] = useState(() => getFirstDayOfMonthIso());
  const [dataFim, setDataFim] = useState(() => getTodayIsoLocal());

  // Filtros do histórico
  const [filtroBarbeiroId, setFiltroBarbeiroId] = useState<string>('');
  const [filtroServicoId, setFiltroServicoId] = useState<string>('');

  // Calculadora de comissão
  const [calcBarbeiroId, setCalcBarbeiroId] = useState<string>('');
  const [calcPercentual, setCalcPercentual] = useState<string>('50');
  const [calcResultado, setCalcResultado] = useState<CalculoComissaoBarbeiroDTO | null>(null);

  const relatorioQuery = useQuery({
    queryKey: ['gestor', 'relatorio', dataInicio, dataFim],
    queryFn: () => gestorApi.obterRelatorio(dataInicio, dataFim),
  });

  // Histórico paginado de verdade (antes só a página 0, até 100 registros, era exibida sem aviso).
  const [historicoPagina, setHistoricoPagina] = useState(0);
  const [exportandoCsv, setExportandoCsv] = useState(false);
  useEffect(() => {
    setHistoricoPagina(0);
  }, [dataInicio, dataFim, filtroBarbeiroId, filtroServicoId]);

  const filtrosHistorico = {
    dataInicio,
    dataFim,
    barbeiroId: filtroBarbeiroId ? Number(filtroBarbeiroId) : null,
    servicoId: filtroServicoId ? Number(filtroServicoId) : null,
  };

  const historicoQuery = useQuery({
    queryKey: ['gestor', 'historico', dataInicio, dataFim, filtroBarbeiroId, filtroServicoId, historicoPagina],
    queryFn: () => gestorApi.listarHistorico({ ...filtrosHistorico, page: historicoPagina, size: HISTORICO_PAGE_SIZE }),
    placeholderData: (anterior) => anterior,
  });

  const barbeirosQuery = useQuery({
    queryKey: ['gestor', 'barbeiros-todos'],
    queryFn: () => gestorApi.listarBarbeiros(false, 100),
  });

  const servicosQuery = useQuery({
    queryKey: ['gestor', 'servicos-todos'],
    queryFn: () => catalogoApi.listarServicos(false, 100),
  });

  // Combina barbeiros cadastrados + barbeiros presentes apenas no histórico
  const barbeirosOpcoes = useMemo(() => {
    const mapa = new Map<
      number,
      { id: number; nome: string; percentualComissao: number; ativo: boolean }
    >();

    for (const b of barbeirosQuery.data ?? []) {
      mapa.set(b.id, {
        id: b.id,
        nome: b.nome,
        percentualComissao: b.percentualComissao ?? 50,
        ativo: b.ativo,
      });
    }

    for (const b of relatorioQuery.data?.porBarbeiro ?? []) {
      if (!mapa.has(b.barbeiroId)) {
        mapa.set(b.barbeiroId, {
          id: b.barbeiroId,
          nome: `${b.barbeiroNome} (Histórico)`,
          percentualComissao: b.percentualComissaoAtual ?? 50,
          ativo: false,
        });
      }
    }

    return Array.from(mapa.values());
  }, [barbeirosQuery.data, relatorioQuery.data?.porBarbeiro]);

  const servicosOpcoes = useMemo(() => {
    const mapa = new Map<number, string>();
    for (const s of servicosQuery.data ?? []) {
      mapa.set(s.id, s.nome);
    }
    for (const s of relatorioQuery.data?.porServico ?? []) {
      if (s.servicoId && !mapa.has(s.servicoId)) {
        mapa.set(s.servicoId, `${s.servicoNome} (Histórico)`);
      }
    }
    return Array.from(mapa.entries()).map(([id, nome]) => ({ id, nome }));
  }, [servicosQuery.data, relatorioQuery.data?.porServico]);

  const simularMutation = useMutation({
    mutationFn: () => {
      if (!calcBarbeiroId) {
        throw new Error('Selecione um barbeiro para calcular a comissão.');
      }
      const pctNum = calcPercentual !== '' ? Number(calcPercentual) : undefined;
      return gestorApi.calcularComissao(Number(calcBarbeiroId), {
        dataInicio,
        dataFim,
        percentual: pctNum,
      });
    },
    onSuccess: (res) => {
      setCalcResultado(res);
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao simular comissão.', 'error');
    },
  });

  const salvarComissaoMutation = useMutation({
    mutationFn: () => {
      if (!calcBarbeiroId || calcPercentual === '') {
        throw new Error('Selecione o barbeiro e informe a porcentagem.');
      }
      const pctNum = Number(calcPercentual);
      if (Number.isNaN(pctNum) || pctNum < 0 || pctNum > 100) {
        throw new Error('Informe um percentual válido entre 0% e 100%.');
      }
      return gestorApi.atualizarComissaoBarbeiro(Number(calcBarbeiroId), pctNum);
    },
    onSuccess: () => {
      showToast(`Percentual fixo do barbeiro atualizado para ${calcPercentual}%!`);
      queryClient.invalidateQueries({ queryKey: ['gestor'] });
      queryClient.invalidateQueries({ queryKey: ['catalogo'] });
      simularMutation.mutate();
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao atualizar comissão.', 'error');
    },
  });

  function aplicarPreset(novoPreset: Exclude<PresetPeriodo, 'custom'>) {
    const hoje = getTodayIsoLocal();
    setPreset(novoPreset);
    if (novoPreset === 'hoje') {
      setDataInicio(hoje);
      setDataFim(hoje);
    } else if (novoPreset === '7dias') {
      setDataInicio(getDaysAgoIso(6));
      setDataFim(hoje);
    } else if (novoPreset === '12meses') {
      // O backend limita relatórios a 366 dias (GestorDashboardService.MAX_DIAS_RELATORIO);
      // "desde 2020" passou a responder 400. 365 dias atrás até hoje = 366 dias inclusivos.
      setDataInicio(getDaysAgoIso(365));
      setDataFim(hoje);
    } else {
      setDataInicio(getFirstDayOfMonthIso());
      setDataFim(hoje);
    }
  }

  async function handleExportarCsv() {
    if (exportandoCsv) return;
    setExportandoCsv(true);
    let itens: Awaited<ReturnType<typeof listarHistoricoCompleto>>['itens'];
    let truncado = false;
    try {
      // Exporta TODAS as páginas do filtro atual, não só a página exibida na tela.
      const resultado = await listarHistoricoCompleto(filtrosHistorico);
      itens = resultado.itens;
      truncado = resultado.truncado;
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Falha ao gerar o CSV.', 'error');
      return;
    } finally {
      setExportandoCsv(false);
    }
    if (itens.length === 0) {
      showToast('Não há registros no histórico atual para exportar.', 'info');
      return;
    }

    const cabecalho = [
      'ID',
      'Data/Hora Atendimento',
      'Cliente',
      'Tipo Cliente',
      'Barbeiro',
      'Servico',
      'Forma Pagamento',
      'Valor Pago (R$)',
      'Percentual Comissao (%)',
      'Valor Comissao (R$)',
    ];

    const escaparCsv = (val: unknown) => {
      const raw = String(val ?? '').replace(/\r?\n/g, ' ');
      const safe = /^[\s]*[=+\-@\t\r]/.test(raw) ? `'${raw}` : raw;
      return `"${safe.replace(/"/g, '""')}"`;
    };

    const linhas = itens.map((h) =>
      [
        h.id,
        h.dataHoraAtendimento,
        h.clienteNome || 'Cliente Avulso',
        h.clienteNaoUsuario ? 'Nao-Usuario' : 'Cadastrado',
        h.barbeiroNome,
        h.servicoNome,
        h.formaPagamento,
        decimalPtBr(h.valorPago),
        decimalPtBr(h.percentualComissao),
        decimalPtBr(h.valorComissao),
      ]
        .map(escaparCsv)
        .join(';'),
    );

    const conteudoCsv =
      '\uFEFF' + [cabecalho.map(escaparCsv).join(';'), ...linhas].join('\r\n');
    const blob = new Blob([conteudoCsv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `relatorio-atendimentos-${dataInicio || 'inicio'}-a-${dataFim || 'fim'}.csv`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
    if (truncado) {
      showToast(
        `CSV exportado com os primeiros ${itens.length} registros (limite de segurança). Reduza o período para exportar o restante.`,
        'info',
      );
    } else {
      showToast(`Relatório CSV exportado com ${itens.length} registro(s).`);
    }
  }

  const rel = relatorioQuery.data;
  const historicoItens = historicoQuery.data?.content ?? [];

  return (
    <div className="space-y-6">
      {/* Filtro de período */}
      <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-end lg:justify-between">
          <div>
            <h2 className="text-base font-bold text-slate-50">Período do Relatório</h2>
            <div className="mt-2.5 flex flex-wrap gap-2" role="group" aria-label="Atalhos de período">
              {(
                [
                  { id: 'hoje', label: 'Hoje' },
                  { id: '7dias', label: 'Últimos 7 dias' },
                  { id: 'mes', label: 'Este Mês' },
                  { id: '12meses', label: 'Últimos 12 meses' },
                ] as const
              ).map((p) => {
                const active = preset === p.id;
                return (
                  <button
                    key={p.id}
                    type="button"
                    onClick={() => aplicarPreset(p.id)}
                    aria-pressed={active}
                    className={[
                      'min-h-[44px] rounded-full border px-4 text-sm font-semibold transition-colors cursor-pointer',
                      active
                        ? 'border-sky-400 bg-blue-600 text-white'
                        : 'border-slate-700 bg-[#141C2E] text-slate-200 hover:border-slate-500',
                    ].join(' ')}
                  >
                    {p.label}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3 sm:items-end">
            <div>
              <label
                htmlFor="fin-data-ini"
                className="mb-1 block text-xs font-semibold text-slate-300"
              >
                Data inicial
              </label>
              <input
                id="fin-data-ini"
                type="date"
                value={dataInicio}
                onChange={(e) => {
                  setPreset('custom');
                  setDataInicio(e.target.value);
                }}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
            <div>
              <label
                htmlFor="fin-data-fim"
                className="mb-1 block text-xs font-semibold text-slate-300"
              >
                Data final
              </label>
              <input
                id="fin-data-fim"
                type="date"
                value={dataFim}
                onChange={(e) => {
                  setPreset('custom');
                  setDataFim(e.target.value);
                }}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
            <Button
              variant="secondary"
              onClick={() => {
                relatorioQuery.refetch();
                historicoQuery.refetch();
              }}
            >
              <RefreshCw className="h-4 w-4" aria-hidden="true" />
              Atualizar
            </Button>
          </div>
        </div>
      </section>

      {/* KPIs */}
      {relatorioQuery.isLoading && <LoadingCards count={3} />}
      {relatorioQuery.isError && (
        <ErrorState
          message={
            relatorioQuery.error instanceof Error
              ? relatorioQuery.error.message
              : 'Erro ao carregar o resumo financeiro.'
          }
          onRetry={() => relatorioQuery.refetch()}
        />
      )}

      {rel && (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <article className="rounded-[14px] border border-slate-800 bg-[#0E131F] p-5">
              <div className="flex items-center justify-between text-slate-300">
                <span className="text-xs font-semibold uppercase tracking-wide">Caixa Bruto</span>
                <DollarSign className="h-4 w-4 text-sky-400" aria-hidden="true" />
              </div>
              <p className="mt-2 text-2xl font-extrabold text-slate-50">
                {formatCurrencyBRL(rel.caixaTotal)}
              </p>
              <p className="mt-1 text-xs text-slate-300">
                Ticket médio: <strong className="text-sky-300">{formatCurrencyBRL(rel.ticketMedio)}</strong>
              </p>
            </article>

            <article className="rounded-[14px] border border-slate-800 bg-[#0E131F] p-5">
              <div className="flex items-center justify-between text-slate-300">
                <span className="text-xs font-semibold uppercase tracking-wide">Atendimentos</span>
                <Scissors className="h-4 w-4 text-sky-400" aria-hidden="true" />
              </div>
              <p className="mt-2 text-2xl font-extrabold text-slate-50">
                {rel.totalAtendimentosRealizados}
              </p>
              <p className="mt-1 text-xs text-slate-300">
                {rel.agendamentosPendentesNoPeriodo} agendados •{' '}
                {rel.agendamentosCanceladosNoPeriodo} cancelados •{' '}
                {rel.agendamentosNaoCompareceuNoPeriodo} faltas
              </p>
            </article>

            <article className="rounded-[14px] border border-slate-800 bg-[#0E131F] p-5">
              <div className="flex items-center justify-between text-slate-300">
                <span className="text-xs font-semibold uppercase tracking-wide">Comissões</span>
                <Percent className="h-4 w-4 text-amber-400" aria-hidden="true" />
              </div>
              <p className="mt-2 text-2xl font-extrabold text-amber-300">
                {formatCurrencyBRL(rel.comissaoTotal)}
              </p>
              <p className="mt-1 text-xs text-slate-300">
                Total repassado aos barbeiros
              </p>
            </article>

            <article className="rounded-[14px] border border-emerald-500/30 bg-[#0E131F] p-5">
              <div className="flex items-center justify-between text-slate-300">
                <span className="text-xs font-semibold uppercase tracking-wide">Lucro Líquido</span>
                <TrendingUp className="h-4 w-4 text-emerald-400" aria-hidden="true" />
              </div>
              <p className="mt-2 text-2xl font-extrabold text-emerald-300">
                {formatCurrencyBRL(rel.lucroLiquido)}
              </p>
              <p className="mt-1 text-xs text-slate-300">
                Caixa descontando comissões
              </p>
            </article>
          </div>

          {/* Desempenho por Barbeiro + Calculadora de Comissão */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5">
              <h2 className="mb-4 flex items-center gap-2 text-lg font-bold text-slate-50">
                <Users className="h-5 w-5 text-sky-400" aria-hidden="true" />
                Desempenho por Barbeiro
              </h2>

              {rel.porBarbeiro.length === 0 ? (
                <EmptyState
                  title="Sem atendimentos concluídos"
                  description="Nenhum atendimento foi concluído no período selecionado."
                />
              ) : (
                <div className="space-y-3">
                  {rel.porBarbeiro.map((b) => (
                    <div
                      key={b.barbeiroId}
                      className="rounded-[12px] border border-slate-800 bg-[#141C2E] p-4"
                    >
                      <div className="flex flex-wrap items-start justify-between gap-2">
                        <div>
                          <h3 className="text-sm font-bold text-slate-50">{b.barbeiroNome}</h3>
                          {b.barbeiroAtivo ? (
                            <span className="mt-1 inline-block rounded-full bg-blue-500/15 px-2.5 py-0.5 text-xs font-semibold text-sky-300">
                              Comissão padrão: {b.percentualComissaoAtual}%
                            </span>
                          ) : (
                            <span className="mt-1 inline-block rounded-full bg-amber-500/15 px-2.5 py-0.5 text-xs font-semibold text-amber-300">
                              Histórico (Inativo)
                            </span>
                          )}
                        </div>

                        <div className="text-right text-xs text-slate-300">
                          <p>
                            <strong className="text-slate-100">{b.totalAtendimentos}</strong> atend. • Caixa:{' '}
                            <strong className="text-sky-300">{formatCurrencyBRL(b.totalPago)}</strong>
                          </p>
                          <p className="mt-0.5">
                            Comissão:{' '}
                            <strong className="text-amber-300">{formatCurrencyBRL(b.totalComissao)}</strong>
                          </p>
                        </div>
                      </div>

                      {b.servicos && b.servicos.length > 0 && (
                        <div className="mt-3 flex flex-wrap gap-1.5">
                          {/* Valores agrupados por combo/serviço principal: "Corte + Barba" aparece como uma linha própria com o total do combo. */}
                          {b.servicos.map((s) => (
                            <span
                              key={`${s.servicoId ?? "avulso"}-${s.servicoNome}`}
                              className="rounded-md border border-slate-700 bg-[#0E131F] px-2 py-0.5 text-xs text-slate-200"
                            >
                              {s.servicoNome}: <strong>{s.quantidade}x</strong> ({formatCurrencyBRL(s.totalPago)})
                            </span>
                          ))}
                        </div>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </section>

            {/* Calculadora e ajuste de comissão */}
            <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5">
              <h2 className="flex items-center gap-2 text-lg font-bold text-slate-50">
                <Calculator className="h-5 w-5 text-sky-400" aria-hidden="true" />
                Calculadora &amp; Ajuste de Comissão
              </h2>
              <p className="mt-1 mb-4 text-sm text-slate-300">
                Simule repasses no período ou atualize a porcentagem fixa de um profissional.
              </p>

              <div className="space-y-4">
                <div>
                  <label htmlFor="calc-barbeiro" className="mb-1.5 block text-sm font-semibold text-slate-200">
                    Barbeiro
                  </label>
                  <select
                    id="calc-barbeiro"
                    value={calcBarbeiroId}
                    onChange={(e) => {
                      const id = e.target.value;
                      setCalcBarbeiroId(id);
                      const found = barbeirosOpcoes.find((b) => String(b.id) === id);
                      if (found) {
                        setCalcPercentual(String(found.percentualComissao));
                      }
                      setCalcResultado(null);
                    }}
                    className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                  >
                    <option value="">Selecione um barbeiro...</option>
                    {barbeirosOpcoes.map((b) => (
                      <option key={b.id} value={b.id}>
                        {b.nome} ({b.percentualComissao}%)
                      </option>
                    ))}
                  </select>
                </div>

                <div>
                  <label htmlFor="calc-pct" className="mb-1.5 block text-sm font-semibold text-slate-200">
                    Porcentagem (%)
                  </label>
                  <input
                    id="calc-pct"
                    type="number"
                    min="0"
                    max="100"
                    step="0.5"
                    value={calcPercentual}
                    onChange={(e) => setCalcPercentual(e.target.value)}
                    className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                  />
                </div>

                <div className="flex flex-wrap gap-2">
                  <Button
                    variant="secondary"
                    onClick={() => simularMutation.mutate()}
                    loading={simularMutation.isPending}
                    className="flex-1"
                  >
                    Simular Período
                  </Button>
                  <Button
                    onClick={() => salvarComissaoMutation.mutate()}
                    loading={salvarComissaoMutation.isPending}
                    className="flex-1"
                  >
                    Salvar % Fixo
                  </Button>
                </div>

                {calcResultado && (
                  <div className="rounded-[12px] border border-sky-500/30 bg-[#141C2E] p-4 text-sm">
                    <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                      <p className="text-slate-300">
                        Profissional: <strong className="text-slate-50">{calcResultado.barbeiroNome}</strong>
                      </p>
                      <p className="text-slate-300">
                        Atendimentos: <strong className="text-slate-50">{calcResultado.totalAtendimentos}</strong>
                      </p>
                      <p className="text-slate-300">
                        Faturado: <strong className="text-sky-300">{formatCurrencyBRL(calcResultado.totalFaturado)}</strong>
                      </p>
                      <p className="text-slate-300">
                        Aplicado: <strong className="text-slate-50">{calcResultado.percentualAplicado}%</strong> (atual: {calcResultado.percentualCadastradoAtual}%)
                      </p>
                      <p className="text-slate-300">
                        Comissão simulada:{' '}
                        <strong className="text-amber-300">{formatCurrencyBRL(calcResultado.comissaoCalculada)}</strong>
                      </p>
                      <p className="text-slate-300">
                        Líquido barbearia:{' '}
                        <strong className="text-emerald-300">{formatCurrencyBRL(calcResultado.liquidoBarbearia)}</strong>
                      </p>
                    </div>
                    <p className="mt-2 text-xs text-slate-300">
                      Comissão já gravada no histórico: <strong>{formatCurrencyBRL(calcResultado.comissaoRegistradaNoHistorico)}</strong>
                    </p>
                  </div>
                )}
              </div>
            </section>
          </div>
        </>
      )}

      {/* Histórico imutável */}
      <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5">
        <div className="mb-4 flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <h2 className="text-lg font-bold text-slate-50">Histórico Imutável de Atendimentos</h2>
            <p className="text-xs text-slate-300">
              Registros financeiros gravados no momento da conclusão de cada atendimento.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <select
              aria-label="Filtrar histórico por barbeiro"
              value={filtroBarbeiroId}
              onChange={(e) => setFiltroBarbeiroId(e.target.value)}
              className="min-h-[44px] rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
            >
              <option value="">Todos os barbeiros</option>
              {barbeirosOpcoes.map((b) => (
                <option key={b.id} value={b.id}>
                  {b.nome}
                </option>
              ))}
            </select>

            <select
              aria-label="Filtrar histórico por serviço principal (combos entram pelo primeiro serviço)"
              title="Combos (ex.: Corte + Barba) são registrados pelo serviço principal com o valor total do combo."
              value={filtroServicoId}
              onChange={(e) => setFiltroServicoId(e.target.value)}
              className="min-h-[44px] rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
            >
              <option value="">Todos os serviços (combos pelo serviço principal)</option>
              {servicosOpcoes.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.nome}
                </option>
              ))}
            </select>

            <Button variant="secondary" onClick={handleExportarCsv} loading={exportandoCsv}>
              <Download className="h-4 w-4" aria-hidden="true" />
              Exportar CSV
            </Button>
          </div>
        </div>

        {historicoQuery.isLoading && <LoadingCards count={3} />}
        {historicoQuery.isError && (
          <ErrorState
            message={
              historicoQuery.error instanceof Error
                ? historicoQuery.error.message
                : 'Erro ao carregar histórico.'
            }
            onRetry={() => historicoQuery.refetch()}
          />
        )}
        {historicoQuery.isSuccess && historicoItens.length === 0 && (
          <EmptyState
            title="Nenhum atendimento registrado"
            description="Ajuste o período ou os filtros acima para consultar registros anteriores."
          />
        )}

        {historicoQuery.isSuccess && historicoItens.length > 0 && (
          <>
            {/* Versão mobile em cards */}
            <div className="space-y-3 md:hidden">
              {historicoItens.map((h) => (
                <article
                  key={h.id}
                  className="rounded-[12px] border border-slate-800 bg-[#141C2E] p-4 text-sm"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="font-bold text-slate-100">
                        {h.clienteNome || 'Cliente Avulso'}
                        {h.clienteNaoUsuario && (
                          <span className="ml-1.5 rounded bg-slate-800 px-1.5 py-0.5 text-xs text-slate-300">
                            Avulso
                          </span>
                        )}
                      </p>
                      <p className="text-xs text-slate-300">
                        {formatDateTimeBR(h.dataHoraAtendimento)}h
                      </p>
                    </div>
                    <strong className="text-sky-300">{formatCurrencyBRL(h.valorPago)}</strong>
                  </div>
                  <p className="mt-2 text-xs text-slate-300">
                    {h.servicoNome} • Barbeiro: <strong className="text-slate-100">{h.barbeiroNome}</strong>
                  </p>
                  <div className="mt-2 flex items-center justify-between text-xs text-slate-300">
                    <span>{formatPaymentLabel(String(h.formaPagamento))}</span>
                    <span className="text-amber-300">
                      Comissão ({h.percentualComissao}%): {formatCurrencyBRL(h.valorComissao)}
                    </span>
                  </div>
                </article>
              ))}
            </div>

            {/* Tabela desktop */}
            <div className="hidden overflow-x-auto md:block">
              <table className="w-full border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-slate-800 text-xs uppercase text-slate-300">
                    <th scope="col" className="px-3 py-3 font-semibold">Data / Hora</th>
                    <th scope="col" className="px-3 py-3 font-semibold">Cliente</th>
                    <th scope="col" className="px-3 py-3 font-semibold">Barbeiro</th>
                    <th scope="col" className="px-3 py-3 font-semibold">Serviço</th>
                    <th scope="col" className="px-3 py-3 font-semibold">Pagamento</th>
                    <th scope="col" className="px-3 py-3 font-semibold">Pago</th>
                    <th scope="col" className="px-3 py-3 font-semibold">%</th>
                    <th scope="col" className="px-3 py-3 font-semibold">Comissão</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {historicoItens.map((h) => (
                    <tr key={h.id} className="hover:bg-white/[0.02]">
                      <td className="whitespace-nowrap px-3 py-3 text-slate-200">
                        {formatDateTimeBR(h.dataHoraAtendimento)}h
                      </td>
                      <td className="px-3 py-3 text-slate-100">
                        {h.clienteNome || 'Cliente Avulso'}
                        {h.clienteNaoUsuario && (
                          <span className="ml-1.5 rounded bg-slate-800 px-1.5 py-0.5 text-xs text-slate-300">
                            Avulso
                          </span>
                        )}
                      </td>
                      <td className="px-3 py-3 font-semibold text-slate-100">{h.barbeiroNome}</td>
                      <td className="px-3 py-3 text-slate-200">{h.servicoNome}</td>
                      <td className="px-3 py-3">
                        <span className="rounded-md border border-slate-700 bg-[#141C2E] px-2 py-0.5 text-xs font-semibold text-slate-200">
                          {formatPaymentLabel(String(h.formaPagamento))}
                        </span>
                      </td>
                      <td className="whitespace-nowrap px-3 py-3 font-bold text-sky-300">
                        {formatCurrencyBRL(h.valorPago)}
                      </td>
                      <td className="px-3 py-3 text-slate-300">{h.percentualComissao}%</td>
                      <td className="whitespace-nowrap px-3 py-3 font-bold text-amber-300">
                        {formatCurrencyBRL(h.valorComissao)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {(() => {
              const meta = historicoQuery.data?.page;
              const totalPaginas = meta?.totalPages ?? 1;
              const totalRegistros = meta?.totalElements ?? historicoItens.length;
              if (totalPaginas <= 1) {
                return (
                  <p className="mt-3 text-xs text-slate-400">{totalRegistros} registro(s) no período.</p>
                );
              }
              return (
                <nav
                  aria-label="Paginação do histórico"
                  className="mt-4 flex flex-wrap items-center justify-between gap-3"
                >
                  <p className="text-xs text-slate-300" aria-live="polite">
                    Página <strong>{historicoPagina + 1}</strong> de <strong>{totalPaginas}</strong> •{' '}
                    {totalRegistros} registro(s)
                  </p>
                  <div className="flex gap-2">
                    <Button
                      variant="secondary"
                      disabled={historicoPagina === 0 || historicoQuery.isFetching}
                      onClick={() => setHistoricoPagina((p) => Math.max(0, p - 1))}
                    >
                      Anterior
                    </Button>
                    <Button
                      variant="secondary"
                      disabled={historicoPagina + 1 >= totalPaginas || historicoQuery.isFetching}
                      onClick={() => setHistoricoPagina((p) => p + 1)}
                    >
                      Próxima
                    </Button>
                  </div>
                </nav>
              );
            })()}
          </>
        )}
      </section>
    </div>
  );
}
