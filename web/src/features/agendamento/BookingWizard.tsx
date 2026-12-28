'use client';

import React, { useEffect, useMemo, useRef, useState } from 'react';
import Link from 'next/link';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Calendar,
  Check,
  CheckCircle2,
  Clock,
  Lock,
  Mail,
  Phone,
  Scissors,
  ShieldCheck,
  User,
} from 'lucide-react';
import type { AgendamentoResponseDTO, BarbeiroPublicoResponseDTO, ServicoResponseDTO } from '@shared/types/api';
import {
  formatCurrencyBRL,
  formatDateBR,
  formatDateTimeBR,
  formatTimeBR,
  generateIdempotencyKey,
  getTodayIsoLocal,
  getTomorrowIsoLocal,
  getIsoLocalDaysAhead,
  JANELA_MAXIMA_AGENDAMENTO_DIAS,
} from '@shared/utils/formatters';
import { agendamentoApi, catalogoApi } from '@/lib/api/endpoints';
import { useAuth } from '@/features/auth/auth-context';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';

type Step = 1 | 2 | 3 | 4;
type AuthMode = 'register' | 'login';

interface BookingWizardProps {
  initialServicoId?: number | null;
  initialBarbeiroId?: number | null;
}

export function BookingWizard({
  initialServicoId = null,
  initialBarbeiroId = null,
}: BookingWizardProps) {
  const queryClient = useQueryClient();
  const { user, login, registrar, logout } = useAuth();
  const { showToast } = useToast();

  const [step, setStep] = useState<Step>(1);
  const [selectedServicos, setSelectedServicos] = useState<ServicoResponseDTO[]>([]);
  const [selectedBarbeiro, setSelectedBarbeiro] = useState<BarbeiroPublicoResponseDTO | null>(null);
  const [selectedDateIso, setSelectedDateIso] = useState<string>(() => getTodayIsoLocal());
  const [selectedTime, setSelectedTime] = useState<string>('');
  const [preselectionApplied, setPreselectionApplied] = useState(false);

  // Auth inline no passo 4
  const [authMode, setAuthMode] = useState<AuthMode>('register');
  const [nome, setNome] = useState('');
  const [telefone, setTelefone] = useState('');
  const [email, setEmail] = useState('');
  const [senha, setSenha] = useState('');
  const [submitError, setSubmitError] = useState<string | null>(null);

  // Ticket de sucesso
  const [ticket, setTicket] = useState<AgendamentoResponseDTO | null>(null);

  const servicosQuery = useQuery({
    queryKey: ['catalogo', 'servicos'],
    queryFn: () => catalogoApi.listarServicos(true, 50),
  });

  const barbeirosQuery = useQuery({
    queryKey: ['catalogo', 'barbeiros'],
    queryFn: () => catalogoApi.listarBarbeiros(true, 50),
  });

  // Aplica pré-seleção vinda da vitrine (/agendar?servicoId=...&barbeiroId=...)
  useEffect(() => {
    if (preselectionApplied) return;
    if (!servicosQuery.isSuccess || !barbeirosQuery.isSuccess) return;

    let applied = false;
    if (initialServicoId) {
      const found = servicosQuery.data.find((s) => s.id === initialServicoId);
      if (found) {
        setSelectedServicos([found]);
        applied = true;
      }
    }
    if (initialBarbeiroId) {
      const foundBarber = barbeirosQuery.data.find((b) => b.id === initialBarbeiroId);
      if (foundBarber) {
        setSelectedBarbeiro(foundBarber);
        if (applied) {
          setStep(3);
        } else if (!initialServicoId) {
          setStep(1);
        }
      }
    } else if (applied) {
      setStep(2);
    }
    setPreselectionApplied(true);
  }, [
    preselectionApplied,
    servicosQuery.isSuccess,
    servicosQuery.data,
    barbeirosQuery.isSuccess,
    barbeirosQuery.data,
    initialServicoId,
    initialBarbeiroId,
  ]);

  const servicoIds = useMemo(() => selectedServicos.map((s) => s.id), [selectedServicos]);
  const totalDuracao = useMemo(
    () => selectedServicos.reduce((acc, s) => acc + (s.duracaoMinutos || 30), 0),
    [selectedServicos],
  );
  const totalPreco = useMemo(
    () => selectedServicos.reduce((acc, s) => acc + Number(s.preco || 0), 0),
    [selectedServicos],
  );
  const servicosLabel = useMemo(
    () => selectedServicos.map((s) => s.nome).join(' + '),
    [selectedServicos],
  );

  // Chave de idempotência estável por intenção de reserva (resetada ao alterar seleção ou concluir)
  const intentFingerprint = `${selectedBarbeiro?.id ?? ''}|${servicoIds.join(',')}|${selectedDateIso}|${selectedTime}`;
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

  const slotsQuery = useQuery({
    queryKey: ['disponibilidade', selectedBarbeiro?.id, servicoIds, selectedDateIso],
    queryFn: () =>
      agendamentoApi.consultarDisponibilidade(
        selectedBarbeiro!.id,
        servicoIds,
        selectedDateIso,
      ),
    enabled: Boolean(selectedBarbeiro?.id && servicoIds.length > 0 && selectedDateIso),
  });

  const agendarMutation = useMutation({
    mutationFn: async () => {
      if (!selectedServicos.length || !selectedBarbeiro || !selectedTime) {
        throw new Error('Selecione serviço, barbeiro e horário antes de confirmar.');
      }

      let activeUser = user;
      if (!activeUser) {
        if (authMode === 'register') {
          if (!nome.trim() || !telefone.trim() || !email.trim() || senha.length < 8) {
            throw new Error('Preencha nome, WhatsApp, e-mail e senha (mín. 8 caracteres).');
          }
          activeUser = await registrar({
            nome: nome.trim(),
            email: email.trim(),
            senha,
            telefone: telefone.replace(/\D/g, ''),
          });
        } else {
          if (!email.trim() || !senha) {
            throw new Error('Informe seu e-mail e senha para entrar.');
          }
          activeUser = await login({ email: email.trim(), senha });
        }
      }

      if (activeUser.role === 'ROLE_BARBEIRO') {
        throw new Error(
          'Contas de barbeiro não podem agendar como cliente. Clique em "Trocar conta" ou acesse sua agenda.',
        );
      }

      const horaIso = selectedTime.length === 5 ? `${selectedTime}:00` : selectedTime;
      const idempotencyKey = getOrCreateIdempotencyKey();
      return agendamentoApi.criar(
        {
          barbeiroId: selectedBarbeiro.id,
          servicoId: servicoIds[0],
          servicoIds,
          dataHora: `${selectedDateIso}T${horaIso}`,
          ...(activeUser.role === 'ROLE_GESTOR' ? { nomeNaoUsuario: activeUser.nome } : {}),
        },
        idempotencyKey,
      );
    },
    onSuccess: (created) => {
      idempotencyRef.current = { fingerprint: '', key: '' };
      setSubmitError(null);
      setTicket(created);
      showToast('Agendamento confirmado com sucesso!');
      queryClient.invalidateQueries({ queryKey: ['disponibilidade'] });
      queryClient.invalidateQueries({ queryKey: ['meus-agendamentos'] });
      setSelectedTime('');
      setSelectedServicos([]);
      setStep(1);
    },
    onError: (err) => {
      const msg = err instanceof Error ? err.message : 'Não foi possível concluir o agendamento.';
      setSubmitError(msg);
      showToast(msg, 'error');
    },
  });

  function toggleServico(servico: ServicoResponseDTO) {
    setSelectedTime('');
    setSelectedServicos((prev) => {
      const exists = prev.some((s) => s.id === servico.id);
      return exists ? prev.filter((s) => s.id !== servico.id) : [...prev, servico];
    });
  }

  function handleSelectBarbeiro(barbeiro: BarbeiroPublicoResponseDTO) {
    setSelectedBarbeiro(barbeiro);
    setSelectedTime('');
  }

  function handleChangeDate(iso: string) {
    setSelectedDateIso(iso);
    setSelectedTime('');
  }

  const todayIso = getTodayIsoLocal();
  const tomorrowIso = getTomorrowIsoLocal();
  const maxDateIso = getIsoLocalDaysAhead(JANELA_MAXIMA_AGENDAMENTO_DIAS);

  const canGoStep2 = selectedServicos.length > 0;
  const canGoStep3 = canGoStep2 && Boolean(selectedBarbeiro);
  const canGoStep4 = canGoStep3 && Boolean(selectedTime);

  const stepsMeta: Array<{ num: Step; label: string; enabled: boolean }> = [
    { num: 1, label: 'Serviços', enabled: true },
    { num: 2, label: 'Barbeiro', enabled: canGoStep2 },
    { num: 3, label: 'Data & Hora', enabled: canGoStep3 },
    { num: 4, label: 'Confirmar', enabled: canGoStep4 },
  ];

  return (
    <div className="mx-auto max-w-[1200px] px-4 py-8 sm:px-6 sm:py-10">
      <div className="mb-6">
        <p className="text-xs font-bold uppercase tracking-widest text-sky-400">
          Reserva Online
        </p>
        <h1 className="mt-1 text-2xl font-extrabold text-slate-50 sm:text-3xl">
          Agende seu Horário
        </h1>
        <p className="mt-1 text-sm text-slate-300">
          Você escolhe no seu ritmo — nada avança sozinho antes de você confirmar.
        </p>
      </div>

      {/* Stepper acessível */}
      <div
        role="tablist"
        aria-label="Etapas do agendamento"
        className="mb-6 grid grid-cols-4 gap-2 rounded-[14px] border border-slate-800 bg-[#0E131F] p-2"
      >
        {stepsMeta.map((s) => {
          const isActive = step === s.num;
          const isCompleted = step > s.num;
          return (
            <button
              key={s.num}
              type="button"
              role="tab"
              aria-selected={isActive}
              disabled={!s.enabled}
              onClick={() => setStep(s.num)}
              className={[
                'flex min-h-[44px] flex-col items-center justify-center gap-1 rounded-[10px] px-2 py-2 text-xs font-semibold transition-colors sm:flex-row sm:gap-2 sm:text-sm',
                'disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer',
                isActive
                  ? 'bg-blue-600 text-white'
                  : isCompleted
                    ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                    : 'text-slate-300 hover:bg-white/5',
              ].join(' ')}
            >
              <span
                className={[
                  'inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-bold',
                  isActive
                    ? 'bg-white text-blue-700'
                    : isCompleted
                      ? 'bg-emerald-500 text-slate-950'
                      : 'bg-slate-800 text-slate-200',
                ].join(' ')}
              >
                {isCompleted ? <Check className="h-3.5 w-3.5" aria-hidden="true" /> : s.num}
              </span>
              <span className="truncate">{s.label}</span>
            </button>
          );
        })}
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-[1fr_340px] lg:items-start">
        {/* PAINEL DO PASSO ATUAL */}
        <section
          aria-label={`Etapa ${step}`}
          className="rounded-[18px] border border-slate-800 bg-[#0E131F] p-5 sm:p-7"
        >
          {/* PASSO 1: SERVIÇOS */}
          {step === 1 && (
            <div>
              <h2 className="text-lg font-bold text-slate-50 sm:text-xl">
                1. Quais serviços você deseja hoje?
              </h2>
              <p className="mt-1 mb-5 text-sm text-slate-300">
                Toque para marcar um ou mais serviços (ex.: Corte + Barba). O tempo e o valor são somados automaticamente.
              </p>

              {servicosQuery.isLoading && <LoadingCards count={3} />}
              {servicosQuery.isError && (
                <ErrorState
                  message={
                    servicosQuery.error instanceof Error
                      ? servicosQuery.error.message
                      : 'Falha ao carregar serviços.'
                  }
                  onRetry={() => servicosQuery.refetch()}
                />
              )}
              {servicosQuery.isSuccess && servicosQuery.data.length === 0 && (
                <EmptyState
                  title="Nenhum serviço disponível"
                  description="Não há serviços ativos para agendamento no momento."
                />
              )}
              {servicosQuery.isSuccess && servicosQuery.data.length > 0 && (
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  {servicosQuery.data.map((servico) => {
                    const selected = selectedServicos.some((s) => s.id === servico.id);
                    return (
                      <button
                        key={servico.id}
                        type="button"
                        role="checkbox"
                        aria-checked={selected}
                        onClick={() => toggleServico(servico)}
                        className={[
                          'flex min-h-[110px] flex-col justify-between rounded-[14px] border p-4 text-left transition-colors cursor-pointer',
                          selected
                            ? 'border-sky-400 bg-blue-600/15'
                            : 'border-slate-800 bg-[#141C2E] hover:border-slate-600',
                        ].join(' ')}
                      >
                        <div className="flex w-full items-start justify-between gap-2">
                          <span className="text-base font-bold text-slate-100">
                            {servico.nome}
                          </span>
                          <span
                            className={[
                              'inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full border',
                              selected
                                ? 'border-sky-400 bg-sky-400 text-slate-950'
                                : 'border-slate-600 bg-transparent',
                            ].join(' ')}
                            aria-hidden="true"
                          >
                            {selected && <Check className="h-4 w-4 stroke-[3]" />}
                          </span>
                        </div>
                        <div className="mt-3 flex w-full items-center justify-between text-sm">
                          <span className="inline-flex items-center gap-1 text-slate-300">
                            <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                            {servico.duracaoMinutos} min
                          </span>
                          <span className="text-base font-extrabold text-sky-400">
                            {formatCurrencyBRL(servico.preco)}
                          </span>
                        </div>
                      </button>
                    );
                  })}
                </div>
              )}

              <div className="mt-6 flex justify-end border-t border-slate-800 pt-5">
                <Button
                  size="lg"
                  disabled={!canGoStep2}
                  onClick={() => setStep(2)}
                >
                  {selectedServicos.length > 0
                    ? `Continuar (${selectedServicos.length} selecionado${selectedServicos.length > 1 ? 's' : ''}) →`
                    : 'Selecione pelo menos 1 serviço'}
                </Button>
              </div>
            </div>
          )}

          {/* PASSO 2: BARBEIRO */}
          {step === 2 && (
            <div>
              <h2 className="text-lg font-bold text-slate-50 sm:text-xl">
                2. Escolha o profissional
              </h2>
              <p className="mt-1 mb-5 text-sm text-slate-300">
                Selecione o barbeiro de sua preferência e toque em Continuar.
              </p>

              {barbeirosQuery.isLoading && <LoadingCards count={3} />}
              {barbeirosQuery.isError && (
                <ErrorState
                  message={
                    barbeirosQuery.error instanceof Error
                      ? barbeirosQuery.error.message
                      : 'Falha ao carregar barbeiros.'
                  }
                  onRetry={() => barbeirosQuery.refetch()}
                />
              )}
              {barbeirosQuery.isSuccess && barbeirosQuery.data.length === 0 && (
                <EmptyState
                  title="Nenhum profissional disponível"
                  description="Não há barbeiros ativos no momento."
                />
              )}
              {barbeirosQuery.isSuccess && barbeirosQuery.data.length > 0 && (
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2" role="radiogroup" aria-label="Escolha o profissional">
                  {barbeirosQuery.data.map((barbeiro) => {
                    const selected = selectedBarbeiro?.id === barbeiro.id;
                    return (
                      <button
                        key={barbeiro.id}
                        type="button"
                        role="radio"
                        aria-checked={selected}
                        onClick={() => handleSelectBarbeiro(barbeiro)}
                        className={[
                          'flex min-h-[88px] items-center justify-between gap-3 rounded-[14px] border p-4 text-left transition-colors cursor-pointer',
                          selected
                            ? 'border-sky-400 bg-blue-600/15'
                            : 'border-slate-800 bg-[#141C2E] hover:border-slate-600',
                        ].join(' ')}
                      >
                        <div className="flex items-center gap-3">
                          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full border border-sky-400/50 bg-blue-600/20 font-bold text-sky-200">
                            <Scissors className="h-5 w-5" aria-hidden="true" />
                          </div>
                          <div>
                            <div className="text-base font-bold text-slate-100">
                              {barbeiro.nome}
                            </div>
                            <div className="text-xs font-medium text-emerald-400">
                              ● Atendendo
                            </div>
                          </div>
                        </div>

                        <span
                          className={[
                            'inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full border',
                            selected
                              ? 'border-sky-400 bg-sky-400 text-slate-950'
                              : 'border-slate-600',
                          ].join(' ')}
                          aria-hidden="true"
                        >
                          {selected && <Check className="h-4 w-4 stroke-[3]" />}
                        </span>
                      </button>
                    );
                  })}
                </div>
              )}

              <div className="mt-6 flex flex-wrap justify-between gap-3 border-t border-slate-800 pt-5">
                <Button variant="ghost" onClick={() => setStep(1)}>
                  ← Voltar aos serviços
                </Button>
                <Button
                  size="lg"
                  disabled={!canGoStep3}
                  onClick={() => setStep(3)}
                >
                  Escolher data e horário →
                </Button>
              </div>
            </div>
          )}

          {/* PASSO 3: DATA E HORÁRIO */}
          {step === 3 && (
            <div>
              <h2 className="text-lg font-bold text-slate-50 sm:text-xl">
                3. Escolha o dia e o horário
              </h2>
              <p className="mt-1 mb-5 text-sm text-slate-300">
                Horários calculados em tempo real para <strong>{selectedBarbeiro?.nome}</strong> ({totalDuracao} min).
              </p>

              <div className="mb-6">
                <label
                  htmlFor="booking-date"
                  className="mb-2 block text-sm font-semibold text-slate-200"
                >
                  Data do atendimento
                </label>
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={() => handleChangeDate(todayIso)}
                    className={[
                      'min-h-[44px] rounded-[10px] border px-4 text-sm font-semibold cursor-pointer',
                      selectedDateIso === todayIso
                        ? 'border-sky-400 bg-blue-600 text-white'
                        : 'border-slate-700 bg-[#141C2E] text-slate-200 hover:border-slate-500',
                    ].join(' ')}
                  >
                    Hoje ({formatDateBR(todayIso).slice(0, 5)})
                  </button>
                  <button
                    type="button"
                    onClick={() => handleChangeDate(tomorrowIso)}
                    className={[
                      'min-h-[44px] rounded-[10px] border px-4 text-sm font-semibold cursor-pointer',
                      selectedDateIso === tomorrowIso
                        ? 'border-sky-400 bg-blue-600 text-white'
                        : 'border-slate-700 bg-[#141C2E] text-slate-200 hover:border-slate-500',
                    ].join(' ')}
                  >
                    Amanhã ({formatDateBR(tomorrowIso).slice(0, 5)})
                  </button>
                  <input
                    id="booking-date"
                    type="date"
                    min={todayIso}
                    max={maxDateIso}
                    value={selectedDateIso}
                    onChange={(e) => e.target.value && handleChangeDate(e.target.value)}
                    className="min-h-[44px] rounded-[10px] border border-slate-700 bg-[#141C2E] px-3.5 text-sm text-slate-100 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                  />
                </div>
              </div>

              <div>
                <div className="mb-3 flex items-center justify-between">
                  <span className="text-sm font-semibold text-slate-200">
                    Horários disponíveis
                  </span>
                  {slotsQuery.isSuccess && (
                    <span className="rounded-full bg-blue-600/20 px-3 py-0.5 text-xs font-bold text-sky-300">
                      {slotsQuery.data.length} livre{slotsQuery.data.length === 1 ? '' : 's'}
                    </span>
                  )}
                </div>

                {slotsQuery.isLoading && (
                  <div className="grid grid-cols-3 gap-2.5 sm:grid-cols-5">
                    {Array.from({ length: 8 }).map((_, i) => (
                      <div
                        key={i}
                        className="h-12 animate-pulse rounded-[10px] bg-[#141C2E]"
                      />
                    ))}
                  </div>
                )}

                {slotsQuery.isError && (
                  <ErrorState
                    message={
                      slotsQuery.error instanceof Error
                        ? slotsQuery.error.message
                        : 'Não foi possível consultar a agenda.'
                    }
                    onRetry={() => slotsQuery.refetch()}
                  />
                )}

                {slotsQuery.isSuccess && slotsQuery.data.length === 0 && (
                  <EmptyState
                    title="Sem horários livres nesta data"
                    description="Tente selecionar outro dia ou escolher outro barbeiro."
                  />
                )}

                {slotsQuery.isSuccess && slotsQuery.data.length > 0 && (
                  <div
                    role="radiogroup"
                    aria-label="Horários disponíveis"
                    className="grid grid-cols-3 gap-2.5 sm:grid-cols-5"
                  >
                    {slotsQuery.data.map((slot) => {
                      const hhmm = formatTimeBR(slot);
                      const isSelected = selectedTime === hhmm;
                      return (
                        <button
                          key={hhmm}
                          type="button"
                          role="radio"
                          aria-checked={isSelected}
                          onClick={() => setSelectedTime(hhmm)}
                          className={[
                            'min-h-[48px] rounded-[10px] border text-base font-bold transition-colors cursor-pointer',
                            isSelected
                              ? 'border-sky-400 bg-blue-600 text-white shadow-md shadow-blue-950/60'
                              : 'border-slate-700 bg-[#141C2E] text-slate-100 hover:border-sky-400/60',
                          ].join(' ')}
                        >
                          {hhmm}
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>

              <div className="mt-6 flex flex-wrap justify-between gap-3 border-t border-slate-800 pt-5">
                <Button variant="ghost" onClick={() => setStep(2)}>
                  ← Voltar ao barbeiro
                </Button>
                <Button
                  size="lg"
                  disabled={!canGoStep4}
                  onClick={() => {
                    setSubmitError(null);
                    setStep(4);
                  }}
                >
                  Revisar e confirmar →
                </Button>
              </div>
            </div>
          )}

          {/* PASSO 4: IDENTIFICAÇÃO & CONFIRMAÇÃO */}
          {step === 4 && (
            <div>
              <h2 className="text-lg font-bold text-slate-50 sm:text-xl">
                4. Confirme seus dados
              </h2>
              <p className="mt-1 mb-5 text-sm text-slate-300">
                Revise o resumo e finalize para garantir o horário.
              </p>

              {submitError && (
                <div
                  role="alert"
                  className="mb-5 rounded-[10px] border border-red-500/40 bg-red-500/10 px-4 py-3 text-sm font-medium text-red-200"
                >
                  {submitError}
                </div>
              )}

              {user ? (
                user.role === 'ROLE_BARBEIRO' ? (
                  <div className="rounded-[14px] border border-amber-500/40 bg-amber-500/10 p-4">
                    <div className="flex items-start gap-3">
                      <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-400" aria-hidden="true" />
                      <div>
                        <p className="text-sm font-bold text-slate-100">
                          Você está logado como Barbeiro ({user.nome})
                        </p>
                        <p className="mt-1 text-sm text-slate-200">
                          Para agendar um corte pessoal como cliente, saia desta conta ou entre com sua conta de cliente.
                        </p>
                        <div className="mt-3 flex flex-wrap gap-2">
                          <Button variant="secondary" onClick={logout}>
                            Trocar para conta de cliente
                          </Button>
                          <Link
                            href="/barbeiro"
                            className="inline-flex min-h-[44px] items-center rounded-[10px] border border-slate-700 bg-[#141C2E] px-4 text-sm font-semibold text-slate-100"
                          >
                            Ir para Minha Agenda
                          </Link>
                        </div>
                      </div>
                    </div>
                  </div>
                ) : (
                  <div className="flex flex-wrap items-center justify-between gap-4 rounded-[14px] border border-sky-400/40 bg-[#141C2E] p-4">
                    <div className="flex items-center gap-3">
                      <div className="flex h-11 w-11 items-center justify-center rounded-full bg-blue-600 text-base font-extrabold text-white">
                        {user.nome.charAt(0).toUpperCase()}
                      </div>
                      <div>
                        <p className="text-xs font-bold uppercase tracking-wider text-sky-300">
                          Agendando como
                        </p>
                        <p className="text-base font-bold text-slate-100">{user.nome}</p>
                        <p className="text-xs text-slate-300">{user.email}</p>
                      </div>
                    </div>
                    <Button variant="ghost" onClick={logout}>
                      Trocar conta
                    </Button>
                  </div>
                )
              ) : (
                <div>
                  <div
                    role="tablist"
                    className="mb-5 grid grid-cols-2 gap-1 rounded-[10px] border border-slate-800 bg-[#080A0F] p-1"
                  >
                    <button
                      type="button"
                      role="tab"
                      aria-selected={authMode === 'register'}
                      onClick={() => setAuthMode('register')}
                      className={[
                        'min-h-[44px] rounded-[8px] text-sm font-semibold cursor-pointer',
                        authMode === 'register'
                          ? 'bg-blue-600 text-white'
                          : 'text-slate-300 hover:text-white',
                      ].join(' ')}
                    >
                      Criar conta rápida
                    </button>
                    <button
                      type="button"
                      role="tab"
                      aria-selected={authMode === 'login'}
                      onClick={() => setAuthMode('login')}
                      className={[
                        'min-h-[44px] rounded-[8px] text-sm font-semibold cursor-pointer',
                        authMode === 'login'
                          ? 'bg-blue-600 text-white'
                          : 'text-slate-300 hover:text-white',
                      ].join(' ')}
                    >
                      Já tenho conta
                    </button>
                  </div>

                  <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                    {authMode === 'register' && (
                      <>
                        <div>
                          <label htmlFor="wiz-nome" className="mb-1.5 block text-sm font-semibold text-slate-200">
                            Nome completo *
                          </label>
                          <div className="relative">
                            <User className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
                            <input
                              id="wiz-nome"
                              type="text"
                              autoComplete="name"
                              value={nome}
                              onChange={(e) => setNome(e.target.value)}
                              placeholder="Ex: Lucas Silva"
                              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] pl-9 pr-3 text-base text-slate-100 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                            />
                          </div>
                        </div>
                        <div>
                          <label htmlFor="wiz-tel" className="mb-1.5 block text-sm font-semibold text-slate-200">
                            WhatsApp / Telefone *
                          </label>
                          <div className="relative">
                            <Phone className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
                            <input
                              id="wiz-tel"
                              type="tel"
                              inputMode="tel"
                              autoComplete="tel"
                              value={telefone}
                              onChange={(e) => setTelefone(e.target.value)}
                              placeholder="(11) 99999-8888"
                              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] pl-9 pr-3 text-base text-slate-100 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                            />
                          </div>
                        </div>
                      </>
                    )}

                    <div>
                      <label htmlFor="wiz-email" className="mb-1.5 block text-sm font-semibold text-slate-200">
                        E-mail *
                      </label>
                      <div className="relative">
                        <Mail className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
                        <input
                          id="wiz-email"
                          type="email"
                          inputMode="email"
                          autoComplete="email"
                          value={email}
                          onChange={(e) => setEmail(e.target.value)}
                          placeholder="seu@email.com"
                          className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] pl-9 pr-3 text-base text-slate-100 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                        />
                      </div>
                    </div>

                    <div>
                      <label htmlFor="wiz-senha" className="mb-1.5 block text-sm font-semibold text-slate-200">
                        Senha *
                      </label>
                      <div className="relative">
                        <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
                        <input
                          id="wiz-senha"
                          type="password"
                          minLength={8}
                          autoComplete={authMode === 'login' ? 'current-password' : 'new-password'}
                          value={senha}
                          onChange={(e) => setSenha(e.target.value)}
                          placeholder="Mínimo 8 caracteres"
                          className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] pl-9 pr-3 text-base text-slate-100 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                        />
                      </div>
                      {authMode === 'login' && (
                        <div className="mt-2 text-right">
                          <Link
                            href="/esqueci-senha"
                            target="_blank"
                            className="text-sm font-semibold text-sky-400 hover:underline"
                          >
                            Esqueci minha senha
                          </Link>
                        </div>
                      )}
                    </div>
                  </div>
                  <p className="mt-3 text-xs leading-relaxed text-slate-400">
                    Seus dados são usados apenas para gerenciar sua conta e seus agendamentos. Veja a{' '}
                    <Link href="/privacidade" target="_blank" className="font-semibold text-sky-400 hover:underline">
                      Política de Privacidade
                    </Link>
                    .
                  </p>
                </div>
              )}

              <div className="mt-6 flex flex-wrap justify-between gap-3 border-t border-slate-800 pt-5">
                <Button variant="ghost" onClick={() => setStep(3)}>
                  ← Voltar aos horários
                </Button>
                <Button
                  size="lg"
                  loading={agendarMutation.isPending}
                  disabled={user?.role === 'ROLE_BARBEIRO'}
                  onClick={() => agendarMutation.mutate()}
                >
                  Confirmar Agendamento
                </Button>
              </div>
            </div>
          )}
        </section>

        {/* RESUMO STICKY */}
        <aside
          aria-label="Resumo do agendamento"
          className="rounded-[18px] border border-slate-800 bg-[#0E131F] p-5 lg:sticky lg:top-20"
        >
          <div className="mb-4 flex items-center gap-2 border-b border-slate-800 pb-3">
            <Calendar className="h-5 w-5 text-sky-400" aria-hidden="true" />
            <h2 className="text-base font-bold text-slate-50">Resumo</h2>
          </div>

          <dl className="space-y-3 text-sm">
            <div className="flex justify-between gap-3">
              <dt className="text-slate-300">Serviço(s)</dt>
              <dd className="text-right font-semibold text-slate-100">
                {servicosLabel || 'A escolher'}
              </dd>
            </div>
            <div className="flex justify-between gap-3">
              <dt className="text-slate-300">Duração</dt>
              <dd className="font-semibold text-slate-100">
                {totalDuracao ? `${totalDuracao} min` : '--'}
              </dd>
            </div>
            <div className="flex justify-between gap-3">
              <dt className="text-slate-300">Barbeiro</dt>
              <dd className="text-right font-semibold text-slate-100">
                {selectedBarbeiro?.nome || 'A escolher'}
              </dd>
            </div>
            <div className="flex justify-between gap-3">
              <dt className="text-slate-300">Data</dt>
              <dd className="font-semibold text-slate-100">{formatDateBR(selectedDateIso)}</dd>
            </div>
            <div className="flex justify-between gap-3">
              <dt className="text-slate-300">Horário</dt>
              <dd className="font-bold text-sky-400">
                {selectedTime ? `${selectedTime}h` : 'A escolher'}
              </dd>
            </div>
          </dl>

          <div className="mt-4 flex items-baseline justify-between border-t border-dashed border-slate-700 pt-4">
            <span className="text-sm font-bold text-slate-200">Total estimado</span>
            <span className="text-2xl font-extrabold text-sky-400">
              {formatCurrencyBRL(totalPreco)}
            </span>
          </div>

          <p className="mt-3 flex items-center gap-2 text-xs text-slate-300">
            <ShieldCheck className="h-4 w-4 shrink-0 text-emerald-400" aria-hidden="true" />
            <span>Pagamento realizado no local após o atendimento (Pix, dinheiro ou cartão).</span>
          </p>
        </aside>
      </div>

      {/* MODAL TICKET DE CONFIRMAÇÃO */}
      <Dialog
        open={Boolean(ticket)}
        onClose={() => setTicket(null)}
        title="Horário Reservado!"
        description="Seu agendamento foi confirmado na Tenório's Barbearia."
      >
        {ticket && (
          <div>
            <div className="mb-4 flex justify-center">
              <div className="flex h-14 w-14 items-center justify-center rounded-full bg-emerald-500/20 text-emerald-400">
                <CheckCircle2 className="h-8 w-8" aria-hidden="true" />
              </div>
            </div>

            <dl className="space-y-2.5 rounded-[12px] border border-slate-800 bg-[#141C2E] p-4 text-sm">
              <div className="flex justify-between">
                <dt className="text-slate-300">Protocolo</dt>
                <dd className="font-bold text-slate-100">#{ticket.id}</dd>
              </div>
              <div className="flex justify-between gap-3">
                <dt className="text-slate-300">Serviço</dt>
                <dd className="text-right font-semibold text-slate-100">
                  {ticket.servicoNome || '--'}
                </dd>
              </div>
              <div className="flex justify-between gap-3">
                <dt className="text-slate-300">Barbeiro</dt>
                <dd className="font-semibold text-slate-100">{ticket.barbeiroNome}</dd>
              </div>
              <div className="flex justify-between gap-3">
                <dt className="text-slate-300">Data e Hora</dt>
                <dd className="font-bold text-sky-400">{formatDateTimeBR(ticket.dataHora)}h</dd>
              </div>
              <div className="flex justify-between border-t border-dashed border-slate-700 pt-2.5">
                <dt className="font-bold text-slate-200">Valor</dt>
                <dd className="text-base font-extrabold text-sky-400">
                  {formatCurrencyBRL(ticket.preco)}
                </dd>
              </div>
            </dl>

            <p className="mt-3 text-center text-xs text-slate-300">
              Chegue com 5 minutos de antecedência. Cancelamentos são permitidos com até 1h de antecedência.
            </p>

            <div className="mt-5 flex flex-col gap-2 sm:flex-row">
              {user?.role === 'ROLE_CLIENTE' && (
                <Link
                  href="/meus-agendamentos"
                  onClick={() => setTicket(null)}
                  className="inline-flex min-h-[44px] flex-1 items-center justify-center rounded-[10px] bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-700"
                >
                  Ver meus horários
                </Link>
              )}
              <Button variant="secondary" fullWidth onClick={() => setTicket(null)}>
                Fechar
              </Button>
            </div>
          </div>
        )}
      </Dialog>
    </div>
  );
}
