'use client';

import React, { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarOff, CalendarRange, Trash2 } from 'lucide-react';
import type { ExpedienteDiaDTO, ExpedienteDiaResponseDTO, FeriadoResponseDTO } from '@shared/types/api';
import { formatDateBR, formatTimeBR, getTodayIsoLocal } from '@shared/utils/formatters';
import { gestorApi } from '@/lib/api/endpoints';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';

interface DiaForm {
  diaSemana: number;
  nomeDia: string;
  trabalha: boolean;
  horarioInicio: string;
  horarioFim: string;
  pausaInicio: string;
  pausaFim: string;
}

function toForm(dia: ExpedienteDiaResponseDTO): DiaForm {
  const hora = (v: string | null) => (v ? formatTimeBR(v) : '');
  return {
    diaSemana: dia.diaSemana,
    nomeDia: dia.nomeDia,
    trabalha: dia.trabalha,
    horarioInicio: hora(dia.horarioInicio) || '08:00',
    horarioFim: hora(dia.horarioFim) || '19:00',
    pausaInicio: hora(dia.pausaInicio),
    pausaFim: hora(dia.pausaFim),
  };
}

function toDTO(dia: DiaForm): ExpedienteDiaDTO {
  if (!dia.trabalha) return { diaSemana: dia.diaSemana, trabalha: false };
  return {
    diaSemana: dia.diaSemana,
    trabalha: true,
    horarioInicio: dia.horarioInicio,
    horarioFim: dia.horarioFim,
    pausaInicio: dia.pausaInicio || null,
    pausaFim: dia.pausaFim || null,
  };
}

/** Rótulos legíveis para leitores de tela (antes liam a chave JS crua, ex.: "horarioInicio"). */
const ROTULO_CAMPO_HORARIO = {
  horarioInicio: 'Início do expediente',
  horarioFim: 'Fim do expediente',
  pausaInicio: 'Início da pausa',
  pausaFim: 'Fim da pausa',
} as const;

const inputClass =
  'min-h-[40px] w-full rounded-[8px] border border-slate-700 bg-[#141C2E] px-2 py-1.5 text-sm text-slate-100 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400 disabled:opacity-40';

export function HorariosTab() {
  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
      <ExpedienteSemanalSection />
      <FeriadosSection />
    </div>
  );
}

function ExpedienteSemanalSection() {
  const queryClient = useQueryClient();
  const { showToast } = useToast();
  const [barbeiroId, setBarbeiroId] = useState<number | null>(null);
  const [dias, setDias] = useState<DiaForm[]>([]);

  const barbeirosQuery = useQuery({
    queryKey: ['gestor', 'barbeiros-todos'],
    queryFn: () => gestorApi.listarBarbeiros(false, 100),
  });

  useEffect(() => {
    if (barbeiroId === null && barbeirosQuery.data && barbeirosQuery.data.length > 0) {
      setBarbeiroId(barbeirosQuery.data[0].id);
    }
  }, [barbeiroId, barbeirosQuery.data]);

  const gradeQuery = useQuery({
    queryKey: ['gestor', 'expediente-semanal', barbeiroId],
    queryFn: () => gestorApi.obterExpedienteSemanal(barbeiroId as number),
    enabled: barbeiroId !== null,
  });

  useEffect(() => {
    if (gradeQuery.data) setDias(gradeQuery.data.map(toForm));
  }, [gradeQuery.data]);

  const salvarMutation = useMutation({
    mutationFn: () => {
      for (const d of dias) {
        if (!d.trabalha) continue;
        if (!d.horarioInicio || !d.horarioFim || d.horarioFim <= d.horarioInicio) {
          throw new Error(`${d.nomeDia}: o fim do expediente deve ser depois do início.`);
        }
        if (Boolean(d.pausaInicio) !== Boolean(d.pausaFim)) {
          throw new Error(`${d.nomeDia}: preencha início e fim da pausa, ou deixe ambos vazios.`);
        }
      }
      return gestorApi.salvarExpedienteSemanal(barbeiroId as number, { dias: dias.map(toDTO) });
    },
    onSuccess: (grade) => {
      showToast('Expediente semanal salvo! Agendamentos já marcados não foram alterados.');
      queryClient.setQueryData(['gestor', 'expediente-semanal', barbeiroId], grade);
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao salvar expediente.', 'error');
    },
  });

  function atualizarDia(diaSemana: number, campo: keyof DiaForm, valor: string | boolean) {
    setDias((prev) => prev.map((d) => (d.diaSemana === diaSemana ? { ...d, [campo]: valor } : d)));
  }

  const barbeiros = barbeirosQuery.data ?? [];

  return (
    <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5 lg:col-span-7">
      <h2 className="flex items-center gap-2 text-lg font-bold text-slate-50">
        <CalendarRange className="h-5 w-5 text-sky-400" aria-hidden="true" />
        Expediente por dia da semana
      </h2>
      <p className="mt-1 mb-4 text-xs text-slate-300">
        Desmarque os dias de folga fixa e ajuste horários diferentes por dia. Dias marcados como
        &quot;padrão&quot; usam o horário do cadastro do barbeiro (aba Equipe). Para uma folga pontual,
        use os bloqueios de agenda.
      </p>

      {barbeirosQuery.isLoading ? (
        <LoadingCards count={2} />
      ) : barbeirosQuery.isError ? (
        <ErrorState message="Não foi possível carregar a equipe." onRetry={() => barbeirosQuery.refetch()} />
      ) : barbeiros.length === 0 ? (
        <EmptyState title="Nenhum barbeiro cadastrado" description="Cadastre barbeiros na aba Equipe." />
      ) : (
        <>
          <label htmlFor="expediente-barbeiro" className="mb-1.5 block text-sm font-semibold text-slate-200">
            Barbeiro
          </label>
          <select
            id="expediente-barbeiro"
            value={barbeiroId ?? ''}
            onChange={(e) => setBarbeiroId(Number(e.target.value))}
            className="mb-4 min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
          >
            {barbeiros.map((b) => (
              <option key={b.id} value={b.id}>
                {b.nome}
                {b.ativo ? '' : ' (inativo)'}
              </option>
            ))}
          </select>

          {gradeQuery.isLoading ? (
            <LoadingCards count={3} />
          ) : gradeQuery.isError ? (
            <ErrorState message="Não foi possível carregar o expediente." onRetry={() => gradeQuery.refetch()} />
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="w-full min-w-[560px] text-left text-sm">
                  <caption className="sr-only">Expediente semanal do barbeiro selecionado</caption>
                  <thead className="text-xs uppercase text-slate-400">
                    <tr>
                      <th scope="col" className="py-2 pr-2">Dia</th>
                      <th scope="col" className="py-2 pr-2">Atende</th>
                      <th scope="col" className="py-2 pr-2">Início</th>
                      <th scope="col" className="py-2 pr-2">Fim</th>
                      <th scope="col" className="py-2 pr-2">Pausa início</th>
                      <th scope="col" className="py-2">Pausa fim</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-800">
                    {dias.map((d) => {
                      const personalizado = gradeQuery.data?.find((g) => g.diaSemana === d.diaSemana)?.personalizado;
                      return (
                        <tr key={d.diaSemana}>
                          <th scope="row" className="py-2 pr-2 font-semibold capitalize text-slate-100">
                            {d.nomeDia}
                            {!personalizado && (
                              <span className="ml-1 text-[11px] font-normal normal-case text-slate-400">(padrão)</span>
                            )}
                          </th>
                          <td className="py-2 pr-2">
                            <input
                              type="checkbox"
                              aria-label={`Atende ${d.nomeDia}`}
                              checked={d.trabalha}
                              onChange={(e) => atualizarDia(d.diaSemana, 'trabalha', e.target.checked)}
                              className="h-5 w-5 cursor-pointer accent-blue-600"
                            />
                          </td>
                          {(['horarioInicio', 'horarioFim', 'pausaInicio', 'pausaFim'] as const).map((campo) => (
                            <td key={campo} className="py-2 pr-2">
                              <input
                                type="time"
                                step={1800}
                                aria-label={`${ROTULO_CAMPO_HORARIO[campo]} de ${d.nomeDia}`}
                                disabled={!d.trabalha}
                                value={d[campo]}
                                onChange={(e) => atualizarDia(d.diaSemana, campo, e.target.value)}
                                className={inputClass}
                              />
                            </td>
                          ))}
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
              <div className="mt-4 flex justify-end">
                <Button onClick={() => salvarMutation.mutate()} loading={salvarMutation.isPending}>
                  Salvar expediente
                </Button>
              </div>
            </>
          )}
        </>
      )}
    </section>
  );
}

function FeriadosSection() {
  const queryClient = useQueryClient();
  const { showToast } = useToast();
  const [data, setData] = useState('');
  const [descricao, setDescricao] = useState('');
  const [removerAlvo, setRemoverAlvo] = useState<FeriadoResponseDTO | null>(null);

  const feriadosQuery = useQuery({
    queryKey: ['gestor', 'feriados'],
    queryFn: () => gestorApi.listarFeriados(),
  });

  const criarMutation = useMutation({
    mutationFn: () => {
      if (!data || !descricao.trim()) throw new Error('Informe a data e a descrição do feriado.');
      return gestorApi.criarFeriado({ data, descricao: descricao.trim() });
    },
    onSuccess: (feriado) => {
      const afetados = feriado.agendamentosAtivosNoDia ?? 0;
      showToast(
        afetados > 0
          ? `Feriado cadastrado. Atenção: ${afetados} agendamento(s) já marcado(s) em ${formatDateBR(feriado.data)} — avise ou remarque os clientes.`
          : 'Feriado cadastrado. Ninguém poderá agendar nesse dia.',
        afetados > 0 ? 'info' : 'success',
      );
      setData('');
      setDescricao('');
      queryClient.invalidateQueries({ queryKey: ['gestor', 'feriados'] });
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao cadastrar feriado.', 'error');
    },
  });

  const removerMutation = useMutation({
    mutationFn: (id: number) => gestorApi.removerFeriado(id),
    onSuccess: () => {
      showToast('Feriado removido. O dia voltou a aceitar agendamentos.');
      setRemoverAlvo(null);
      queryClient.invalidateQueries({ queryKey: ['gestor', 'feriados'] });
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao remover feriado.', 'error');
    },
  });

  const feriados = feriadosQuery.data ?? [];

  return (
    <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5 lg:col-span-5">
      <h2 className="flex items-center gap-2 text-lg font-bold text-slate-50">
        <CalendarOff className="h-5 w-5 text-sky-400" aria-hidden="true" />
        Feriados e dias fechados
      </h2>
      <p className="mt-1 mb-4 text-xs text-slate-300">
        Nesses dias a barbearia inteira fica fechada: nenhum horário é oferecido aos clientes.
      </p>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          criarMutation.mutate();
        }}
        className="mb-5 space-y-3"
      >
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <div>
            <label htmlFor="feriado-data" className="mb-1.5 block text-sm font-semibold text-slate-200">
              Data
            </label>
            <input
              id="feriado-data"
              type="date"
              required
              min={getTodayIsoLocal()}
              value={data}
              onChange={(e) => setData(e.target.value)}
              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
            />
          </div>
          <div>
            <label htmlFor="feriado-descricao" className="mb-1.5 block text-sm font-semibold text-slate-200">
              Descrição
            </label>
            <input
              id="feriado-descricao"
              type="text"
              required
              maxLength={120}
              value={descricao}
              onChange={(e) => setDescricao(e.target.value)}
              placeholder="Ex.: Natal"
              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
            />
          </div>
        </div>
        <Button type="submit" fullWidth loading={criarMutation.isPending}>
          Adicionar feriado
        </Button>
      </form>

      {feriadosQuery.isLoading ? (
        <LoadingCards count={2} />
      ) : feriadosQuery.isError ? (
        <ErrorState message="Não foi possível carregar os feriados." onRetry={() => feriadosQuery.refetch()} />
      ) : feriados.length === 0 ? (
        <EmptyState title="Nenhum feriado futuro" description="Cadastre os feriados em que a barbearia não abre." />
      ) : (
        <ul className="divide-y divide-slate-800">
          {feriados.map((f) => (
            <li key={f.id} className="flex items-center justify-between gap-3 py-2.5">
              <div>
                <p className="text-sm font-semibold text-slate-100">{formatDateBR(f.data)}</p>
                <p className="text-xs text-slate-300">{f.descricao}</p>
              </div>
              <Button variant="ghost" onClick={() => setRemoverAlvo(f)} aria-label={`Remover feriado ${f.descricao}`}>
                <Trash2 className="h-4 w-4" aria-hidden="true" />
              </Button>
            </li>
          ))}
        </ul>
      )}

      <Dialog
        open={removerAlvo !== null}
        onClose={() => setRemoverAlvo(null)}
        title="Remover feriado?"
        description={
          removerAlvo
            ? `${formatDateBR(removerAlvo.data)} (${removerAlvo.descricao}) voltará a aceitar agendamentos.`
            : undefined
        }
      >
        <div className="flex justify-end gap-2">
          <Button variant="ghost" onClick={() => setRemoverAlvo(null)}>
            Cancelar
          </Button>
          <Button
            variant="danger"
            loading={removerMutation.isPending}
            onClick={() => removerAlvo && removerMutation.mutate(removerAlvo.id)}
          >
            Remover
          </Button>
        </div>
      </Dialog>
    </section>
  );
}
