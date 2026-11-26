'use client';

import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarPlus, Check, Clock, UserCheck, UserPlus } from 'lucide-react';
import {
  formatCurrencyBRL,
  formatTimeBR,
  generateIdempotencyKey,
  getTodayIsoLocal,
} from '@shared/utils/formatters';
import { agendamentoApi, catalogoApi, gestorApi } from '@/lib/api/endpoints';
import { Button } from '@/components/ui/Button';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';

type TipoClienteBalcao = 'nao-usuario' | 'cadastrado';

export function BalcaoTab({ onBooked }: { onBooked?: () => void }) {
  const queryClient = useQueryClient();
  const { showToast } = useToast();

  const [tipoCliente, setTipoCliente] = useState<TipoClienteBalcao>('nao-usuario');
  const [nomeAvulso, setNomeAvulso] = useState('');
  const [telefoneAvulso, setTelefoneAvulso] = useState('');
  const [clienteId, setClienteId] = useState('');

  const [barbeiroId, setBarbeiroId] = useState('');
  const [selectedServiceIds, setSelectedServiceIds] = useState<number[]>([]);
  const [dataIso, setDataIso] = useState(() => getTodayIsoLocal());
  const [horario, setHorario] = useState('');

  const barbeirosQuery = useQuery({
    queryKey: ['catalogo', 'barbeiros'],
    queryFn: () => catalogoApi.listarBarbeiros(true, 50),
  });

  const servicosQuery = useQuery({
    queryKey: ['catalogo', 'servicos'],
    queryFn: () => catalogoApi.listarServicos(true, 50),
  });

  // Busca no servidor (nome, e-mail ou telefone) com debounce: antes o select listava só os 100
  // primeiros clientes e o balcão não encontrava o restante da base.
  const [buscaCliente, setBuscaCliente] = useState('');
  const [buscaDebounced, setBuscaDebounced] = useState('');
  const [clienteSelecionadoLabel, setClienteSelecionadoLabel] = useState('');
  useEffect(() => {
    const timer = setTimeout(() => setBuscaDebounced(buscaCliente.trim()), 300);
    return () => clearTimeout(timer);
  }, [buscaCliente]);

  const clientesQuery = useQuery({
    queryKey: ['gestor', 'clientes-busca', buscaDebounced],
    queryFn: () => gestorApi.buscarClientes(buscaDebounced, 20),
    enabled: tipoCliente === 'cadastrado' && buscaDebounced.length >= 2,
  });
  const clientesEncontrados = clientesQuery.data?.content ?? [];
  const totalClientesEncontrados = clientesQuery.data?.page?.totalElements ?? 0;

  const servicosSelecionados = useMemo(
    () => (servicosQuery.data ?? []).filter((s) => selectedServiceIds.includes(s.id)),
    [servicosQuery.data, selectedServiceIds],
  );

  const resumo = useMemo(() => {
    const duracao = servicosSelecionados.reduce((acc, s) => acc + (s.duracaoMinutos || 30), 0);
    const preco = servicosSelecionados.reduce((acc, s) => acc + Number(s.preco || 0), 0);
    return { duracao, preco };
  }, [servicosSelecionados]);

  const slotsQuery = useQuery({
    queryKey: ['disponibilidade', 'balcao', barbeiroId, selectedServiceIds, dataIso],
    queryFn: () =>
      agendamentoApi.consultarDisponibilidade(
        Number(barbeiroId),
        selectedServiceIds,
        dataIso,
      ),
    enabled: Boolean(barbeiroId && dataIso && selectedServiceIds.length > 0),
  });

  const intentFingerprint = `${tipoCliente}|${clienteId}|${nomeAvulso.trim()}|${telefoneAvulso.replace(/\D/g, '')}|${barbeiroId}|${selectedServiceIds.join(',')}|${dataIso}|${horario}`;
  const idempotencyRef = useRef<{ fingerprint: string; key: string }>({
    fingerprint: '',
    key: '',
  });
  const getOrCreateIdempotencyKey = () => {
    if (idempotencyRef.current.fingerprint !== intentFingerprint || !idempotencyRef.current.key) {
      idempotencyRef.current = {
        fingerprint: intentFingerprint,
        key: generateIdempotencyKey(),
      };
    }
    return idempotencyRef.current.key;
  };

  function toggleServico(id: number) {
    setSelectedServiceIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    );
    setHorario('');
  }

  const reservarMutation = useMutation({
    mutationFn: () => {
      if (!barbeiroId || selectedServiceIds.length === 0 || !dataIso || !horario) {
        throw new Error('Selecione barbeiro, pelo menos um serviço, data e horário livre.');
      }

      const horaFormatada = horario.length === 5 ? `${horario}:00` : horario;
      const idempotencyKey = getOrCreateIdempotencyKey();

      if (tipoCliente === 'cadastrado') {
        if (!clienteId) {
          throw new Error('Selecione o cliente cadastrado.');
        }
        return agendamentoApi.criar(
          {
            clienteId: Number(clienteId),
            barbeiroId: Number(barbeiroId),
            servicoId: selectedServiceIds[0],
            servicoIds: selectedServiceIds,
            dataHora: `${dataIso}T${horaFormatada}`,
          },
          idempotencyKey,
        );
      }

      if (!nomeAvulso.trim()) {
        throw new Error('Informe o nome do cliente para reservar o horário.');
      }

      const telefoneDigitos = telefoneAvulso.replace(/\D/g, '');

      return agendamentoApi.criar(
        {
          barbeiroId: Number(barbeiroId),
          servicoId: selectedServiceIds[0],
          servicoIds: selectedServiceIds,
          dataHora: `${dataIso}T${horaFormatada}`,
          nomeNaoUsuario: nomeAvulso.trim(),
          telefoneNaoUsuario: telefoneDigitos || null,
        },
        idempotencyKey,
      );
    },
    onSuccess: (criado) => {
      idempotencyRef.current = { fingerprint: '', key: '' };
      showToast(`Reserva #${criado.id} registrada com sucesso!`);
      setNomeAvulso('');
      setTelefoneAvulso('');
      setHorario('');
      queryClient.invalidateQueries({ queryKey: ['operacional'] });
      queryClient.invalidateQueries({ queryKey: ['disponibilidade'] });
      queryClient.invalidateQueries({ queryKey: ['gestor'] });
      onBooked?.();
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao registrar reserva.', 'error');
    },
  });

  const isLoadingCatalogo = barbeirosQuery.isLoading || servicosQuery.isLoading;

  return (
    <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5 sm:p-6">
      <div className="mb-5">
        <h2 className="flex items-center gap-2 text-lg font-bold text-slate-50">
          <CalendarPlus className="h-5 w-5 text-sky-400" aria-hidden="true" />
          Reserva Rápida de Balcão / WhatsApp
        </h2>
        <p className="mt-1 text-sm text-slate-300">
          Agende para quem ligou, mandou mensagem ou chegou direto na barbearia, sem exigir cadastro prévio.
        </p>
      </div>

      {isLoadingCatalogo && <LoadingCards count={2} />}

      {(barbeirosQuery.isError || servicosQuery.isError) && (
        <ErrorState
          message="Não foi possível carregar barbeiros ou serviços ativos."
          onRetry={() => {
            barbeirosQuery.refetch();
            servicosQuery.refetch();
          }}
        />
      )}

      {!isLoadingCatalogo && !barbeirosQuery.isError && !servicosQuery.isError && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            reservarMutation.mutate();
          }}
          className="space-y-6"
        >
          {/* Tipo de cliente */}
          <div>
            <span className="mb-2 block text-sm font-semibold text-slate-200">
              Tipo de Cliente
            </span>
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2" role="radiogroup" aria-label="Tipo de cliente">
              <button
                type="button"
                role="radio"
                aria-checked={tipoCliente === 'nao-usuario'}
                onClick={() => setTipoCliente('nao-usuario')}
                className={[
                  'flex min-h-[48px] items-center justify-center gap-2 rounded-[10px] border px-4 text-sm font-semibold cursor-pointer',
                  tipoCliente === 'nao-usuario'
                    ? 'border-sky-400 bg-blue-600 text-white'
                    : 'border-slate-700 bg-[#141C2E] text-slate-200 hover:border-slate-500',
                ].join(' ')}
              >
                <UserPlus className="h-4 w-4" aria-hidden="true" />
                Avulso / WhatsApp (Sem Conta)
              </button>

              <button
                type="button"
                role="radio"
                aria-checked={tipoCliente === 'cadastrado'}
                onClick={() => setTipoCliente('cadastrado')}
                className={[
                  'flex min-h-[48px] items-center justify-center gap-2 rounded-[10px] border px-4 text-sm font-semibold cursor-pointer',
                  tipoCliente === 'cadastrado'
                    ? 'border-sky-400 bg-blue-600 text-white'
                    : 'border-slate-700 bg-[#141C2E] text-slate-200 hover:border-slate-500',
                ].join(' ')}
              >
                <UserCheck className="h-4 w-4" aria-hidden="true" />
                Cliente já Cadastrado
              </button>
            </div>
          </div>

          {tipoCliente === 'nao-usuario' ? (
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <label htmlFor="balcao-nome" className="mb-1.5 block text-sm font-semibold text-slate-200">
                  Nome do cliente *
                </label>
                <input
                  id="balcao-nome"
                  type="text"
                  required
                  value={nomeAvulso}
                  onChange={(e) => setNomeAvulso(e.target.value)}
                  placeholder="Ex: Marcos Silva"
                  className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                />
              </div>
              <div>
                <label htmlFor="balcao-tel" className="mb-1.5 block text-sm font-semibold text-slate-200">
                  WhatsApp / Telefone (opcional)
                </label>
                <input
                  id="balcao-tel"
                  type="tel"
                  inputMode="tel"
                  value={telefoneAvulso}
                  onChange={(e) => setTelefoneAvulso(e.target.value)}
                  placeholder="(11) 99999-9999"
                  className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                />
              </div>
            </div>
          ) : (
            <div className="space-y-2">
              <label htmlFor="balcao-cliente-busca" className="block text-sm font-semibold text-slate-200">
                Buscar cliente cadastrado *
              </label>
              <input
                id="balcao-cliente-busca"
                type="search"
                autoComplete="off"
                value={buscaCliente}
                onChange={(e) => setBuscaCliente(e.target.value)}
                placeholder="Nome, e-mail ou telefone (mín. 2 caracteres)"
                aria-describedby="balcao-cliente-status"
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
              />
              <p id="balcao-cliente-status" className="text-xs text-slate-400" aria-live="polite">
                {clienteId && clienteSelecionadoLabel
                  ? `Selecionado: ${clienteSelecionadoLabel}`
                  : buscaDebounced.length < 2
                    ? 'Digite para buscar entre todos os clientes ativos.'
                    : clientesQuery.isFetching
                      ? 'Buscando...'
                      : clientesQuery.isError
                        ? 'Falha ao buscar clientes. Tente novamente.'
                        : totalClientesEncontrados === 0
                          ? 'Nenhum cliente encontrado.'
                          : totalClientesEncontrados > clientesEncontrados.length
                            ? `Mostrando ${clientesEncontrados.length} de ${totalClientesEncontrados}. Refine a busca.`
                            : `${totalClientesEncontrados} cliente(s) encontrado(s).`}
              </p>
              {clientesEncontrados.length > 0 && (
                <select
                  id="balcao-cliente-sel"
                  aria-label="Resultados da busca de clientes"
                  required
                  value={clienteId}
                  onChange={(e) => {
                    const id = e.target.value;
                    setClienteId(id);
                    const c = clientesEncontrados.find((x) => String(x.id) === id);
                    setClienteSelecionadoLabel(c ? `${c.nome} (${c.email})` : '');
                  }}
                  className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
                >
                  <option value="">Escolha o cliente...</option>
                  {clienteId && !clientesEncontrados.some((c) => String(c.id) === clienteId) && (
                    <option value={clienteId}>{clienteSelecionadoLabel}</option>
                  )}
                  {clientesEncontrados.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.nome} ({c.email})
                    </option>
                  ))}
                </select>
              )}
            </div>
          )}

          {/* Serviços (multi-select simples) */}
          <div>
            <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
              <span className="text-sm font-semibold text-slate-200">
                Serviços *
              </span>
              {selectedServiceIds.length > 0 && (
                <span className="text-xs font-semibold text-sky-300">
                  {selectedServiceIds.length} selecionado(s) • {resumo.duracao} min • {formatCurrencyBRL(resumo.preco)}
                </span>
              )}
            </div>

            {(servicosQuery.data ?? []).length === 0 ? (
              <EmptyState
                title="Nenhum serviço ativo"
                description="Cadastre um serviço ativo na aba Serviços antes de reservar."
              />
            ) : (
              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
                {(servicosQuery.data ?? []).map((s) => {
                  const active = selectedServiceIds.includes(s.id);
                  return (
                    <button
                      key={s.id}
                      type="button"
                      aria-pressed={active}
                      onClick={() => toggleServico(s.id)}
                      className={[
                        'flex min-h-[52px] items-center justify-between gap-2 rounded-[10px] border px-3.5 py-2 text-left text-sm transition-colors cursor-pointer',
                        active
                          ? 'border-sky-400 bg-blue-600/20 text-white'
                          : 'border-slate-700 bg-[#141C2E] text-slate-200 hover:border-slate-500',
                      ].join(' ')}
                    >
                      <div className="min-w-0">
                        <p className="truncate font-semibold">{s.nome}</p>
                        <p className="text-xs text-slate-300">
                          {formatCurrencyBRL(s.preco)} • {s.duracaoMinutos} min
                        </p>
                      </div>
                      {active && <Check className="h-4 w-4 shrink-0 text-sky-400" aria-hidden="true" />}
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          {/* Barbeiro e Data */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="balcao-barbeiro" className="mb-1.5 block text-sm font-semibold text-slate-200">
                Barbeiro *
              </label>
              <select
                id="balcao-barbeiro"
                required
                value={barbeiroId}
                onChange={(e) => {
                  setBarbeiroId(e.target.value);
                  setHorario('');
                }}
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

            <div>
              <label htmlFor="balcao-data" className="mb-1.5 block text-sm font-semibold text-slate-200">
                Data *
              </label>
              <input
                id="balcao-data"
                type="date"
                required
                min={getTodayIsoLocal()}
                value={dataIso}
                onChange={(e) => {
                  setDataIso(e.target.value);
                  setHorario('');
                }}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
          </div>

          {/* Horários livres */}
          <div>
            <span className="mb-2 flex items-center gap-1.5 text-sm font-semibold text-slate-200">
              <Clock className="h-4 w-4 text-sky-400" aria-hidden="true" />
              Horários Disponíveis *
            </span>

            {(!barbeiroId || selectedServiceIds.length === 0 || !dataIso) && (
              <p className="rounded-[10px] border border-dashed border-slate-800 bg-[#141C2E]/60 px-4 py-3 text-sm text-slate-300">
                Selecione ao menos 1 serviço, o barbeiro e a data para visualizar os horários livres.
              </p>
            )}

            {barbeiroId && selectedServiceIds.length > 0 && dataIso && slotsQuery.isLoading && (
              <p className="text-sm text-slate-300">Buscando horários livres...</p>
            )}

            {barbeiroId && selectedServiceIds.length > 0 && dataIso && slotsQuery.isError && (
              <ErrorState
                message={
                  slotsQuery.error instanceof Error
                    ? slotsQuery.error.message
                    : 'Erro ao consultar horários.'
                }
                onRetry={() => slotsQuery.refetch()}
              />
            )}

            {barbeiroId &&
              selectedServiceIds.length > 0 &&
              dataIso &&
              slotsQuery.isSuccess &&
              slotsQuery.data.length === 0 && (
                <EmptyState
                  title="Sem horários disponíveis"
                  description="Este barbeiro não possui janelas livres compatíveis com a duração selecionada nesta data."
                />
              )}

            {slotsQuery.isSuccess && slotsQuery.data.length > 0 && (
              <div className="grid grid-cols-3 gap-2 sm:grid-cols-6 md:grid-cols-8">
                {slotsQuery.data.map((slot) => {
                  const hora = formatTimeBR(slot);
                  const active = horario === hora;
                  return (
                    <button
                      key={slot}
                      type="button"
                      aria-pressed={active}
                      onClick={() => setHorario(hora)}
                      className={[
                        'min-h-[44px] rounded-[10px] border px-2 text-sm font-bold cursor-pointer',
                        active
                          ? 'border-sky-400 bg-blue-600 text-white'
                          : 'border-slate-700 bg-[#141C2E] text-slate-100 hover:border-sky-400/60',
                      ].join(' ')}
                    >
                      {hora}h
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          <div className="flex justify-end">
            <Button
              type="submit"
              size="lg"
              loading={reservarMutation.isPending}
              disabled={!horario}
            >
              Confirmar Reserva de Balcão
            </Button>
          </div>
        </form>
      )}
    </section>
  );
}
