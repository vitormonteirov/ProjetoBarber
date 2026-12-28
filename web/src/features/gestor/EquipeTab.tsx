'use client';

import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Pencil, UserCog, UserMinus, UserPlus } from 'lucide-react';
import type { BarbeiroResponseDTO, DesativacaoResultadoDTO } from '@shared/types/api';
import { formatPhoneBR, formatTimeBR } from '@shared/utils/formatters';
import { AvisoCancelamentosDialog } from './AvisoCancelamentosDialog';
import { gestorApi } from '@/lib/api/endpoints';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';

export function EquipeTab() {
  const queryClient = useQueryClient();
  const { showToast } = useToast();

  const [editingId, setEditingId] = useState<number | null>(null);
  const [nome, setNome] = useState('');
  const [email, setEmail] = useState('');
  const [telefone, setTelefone] = useState('');
  const [senha, setSenha] = useState('');
  const [percentualComissao, setPercentualComissao] = useState('50');
  const [expIni, setExpIni] = useState('08:00');
  const [expFim, setExpFim] = useState('19:00');
  const [pausaIni, setPausaIni] = useState('12:00');
  const [pausaFim, setPausaFim] = useState('13:00');

  const [desativarTarget, setDesativarTarget] = useState<BarbeiroResponseDTO | null>(null);
  // Resultado da desativação: agendamentos futuros cancelados em cascata (clientes a avisar).
  const [resultadoDesativacao, setResultadoDesativacao] = useState<{
    barbeiroNome: string;
    resultado: DesativacaoResultadoDTO;
  } | null>(null);

  const barbeirosQuery = useQuery({
    queryKey: ['gestor', 'barbeiros-todos'],
    queryFn: () => gestorApi.listarBarbeiros(false, 100),
  });

  function resetForm() {
    setEditingId(null);
    setNome('');
    setEmail('');
    setTelefone('');
    setSenha('');
    setPercentualComissao('50');
    setExpIni('08:00');
    setExpFim('19:00');
    setPausaIni('12:00');
    setPausaFim('13:00');
  }

  function startEdit(b: BarbeiroResponseDTO) {
    setEditingId(b.id);
    setNome(b.nome || '');
    setEmail(b.email || '');
    setTelefone(b.telefone || '');
    setSenha('');
    setPercentualComissao(String(b.percentualComissao ?? 50));
    setExpIni(b.horarioInicioExpediente ? formatTimeBR(b.horarioInicioExpediente) : '08:00');
    setExpFim(b.horarioFimExpediente ? formatTimeBR(b.horarioFimExpediente) : '19:00');
    setPausaIni(b.horarioInicioPausa ? formatTimeBR(b.horarioInicioPausa) : '');
    setPausaFim(b.horarioFimPausa ? formatTimeBR(b.horarioFimPausa) : '');
  }

  function invalidateEquipe() {
    queryClient.invalidateQueries({ queryKey: ['gestor'] });
    queryClient.invalidateQueries({ queryKey: ['catalogo'] });
  }

  const salvarMutation = useMutation({
    mutationFn: async () => {
      const telLimpo = telefone.replace(/\D/g, '');
      if (!nome.trim() || !email.trim()) {
        throw new Error('Nome e e-mail são obrigatórios.');
      }
      if (telLimpo.length < 10 || telLimpo.length > 15) {
        throw new Error('Informe um telefone válido com DDD (10 a 15 dígitos).');
      }

      const payloadBase = {
        nome: nome.trim(),
        email: email.trim(),
        telefone: telLimpo,
        horarioInicioExpediente: expIni || '08:00',
        horarioFimExpediente: expFim || '19:00',
        horarioInicioPausa: pausaIni || null,
        horarioFimPausa: pausaFim || null,
      };

      if (editingId !== null) {
        await gestorApi.atualizarBarbeiro(editingId, payloadBase);
        if (percentualComissao !== '') {
          await gestorApi.atualizarComissaoBarbeiro(editingId, Number(percentualComissao));
        }
        return 'updated' as const;
      }

      if (!senha || senha.length < 8) {
        throw new Error('Informe uma senha inicial com pelo menos 8 caracteres.');
      }

      await gestorApi.cadastrarBarbeiro({
        ...payloadBase,
        senha,
        percentualComissao: percentualComissao !== '' ? Number(percentualComissao) : 50,
      });
      return 'created' as const;
    },
    onSuccess: (action) => {
      showToast(
        action === 'updated'
          ? 'Dados e expediente do barbeiro atualizados!'
          : 'Novo barbeiro cadastrado! Ele já pode entrar com o e-mail e a senha informados.',
      );
      resetForm();
      invalidateEquipe();
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao salvar barbeiro.', 'error');
    },
  });

  const desativarMutation = useMutation({
    mutationFn: (id: number) => gestorApi.desativarBarbeiro(id),
    onSuccess: (resultado) => {
      const barbeiroNome = desativarTarget?.nome ?? 'Barbeiro';
      setDesativarTarget(null);
      invalidateEquipe();
      // A agenda, a disponibilidade e o catálogo público precisam refletir os cancelados e o barbeiro inativo.
      for (const prefixo of ['operacional', 'disponibilidade', 'catalogo', 'agenda']) {
        void queryClient.invalidateQueries({ queryKey: [prefixo] });
      }
      const cancelados = resultado?.agendamentosCancelados ?? 0;
      if (cancelados > 0 && resultado) {
        // Mantém a lista visível (um toast some em segundos e o Gestor precisa ligar para cada cliente).
        setResultadoDesativacao({ barbeiroNome, resultado });
      } else {
        showToast('Barbeiro desativado. O histórico financeiro foi preservado.');
      }
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao desativar barbeiro.', 'error');
    },
  });

  const barbeiros = barbeirosQuery.data ?? [];

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
      {/* Formulário */}
      <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5 lg:col-span-5">
        <h2 className="flex items-center gap-2 text-lg font-bold text-slate-50">
          {editingId !== null ? (
            <UserCog className="h-5 w-5 text-sky-400" aria-hidden="true" />
          ) : (
            <UserPlus className="h-5 w-5 text-sky-400" aria-hidden="true" />
          )}
          {editingId !== null ? `Editar Barbeiro #${editingId}` : 'Cadastrar Novo Barbeiro'}
        </h2>
        <p className="mt-1 mb-4 text-xs text-slate-300">
          Configure dados de acesso, comissão padrão e janela de expediente/pausa.
        </p>

        <form
          onSubmit={(e) => {
            e.preventDefault();
            salvarMutation.mutate();
          }}
          className="space-y-3.5"
        >
          <div>
            <label htmlFor="eq-nome" className="mb-1 block text-sm font-semibold text-slate-200">
              Nome completo *
            </label>
            <input
              id="eq-nome"
              type="text"
              required
              value={nome}
              onChange={(e) => setNome(e.target.value)}
              placeholder="Ex: Lucas Ferreira"
              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
            />
          </div>

          <div>
            <label htmlFor="eq-email" className="mb-1 block text-sm font-semibold text-slate-200">
              E-mail de acesso *
            </label>
            <input
              id="eq-email"
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="barbeiro@tenorios.com"
              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
            />
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label htmlFor="eq-tel" className="mb-1 block text-sm font-semibold text-slate-200">
                WhatsApp / Telefone *
              </label>
              <input
                id="eq-tel"
                type="tel"
                inputMode="tel"
                required
                value={telefone}
                onChange={(e) => setTelefone(e.target.value)}
                placeholder="(11) 99999-9999"
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>

            <div>
              <label htmlFor="eq-comissao" className="mb-1 block text-sm font-semibold text-slate-200">
                Comissão (%)
              </label>
              <input
                id="eq-comissao"
                type="number"
                min="0"
                max="100"
                step="0.5"
                value={percentualComissao}
                onChange={(e) => setPercentualComissao(e.target.value)}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
          </div>

          {editingId === null && (
            <div>
              <label htmlFor="eq-senha" className="mb-1 block text-sm font-semibold text-slate-200">
                Senha inicial (mín. 8 caracteres) *
              </label>
              <input
                id="eq-senha"
                type="password"
                required
                minLength={8}
                value={senha}
                onChange={(e) => setSenha(e.target.value)}
                placeholder="••••••"
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
          )}

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="eq-exp-ini" className="mb-1 block text-xs font-semibold text-slate-300">
                Início expediente
              </label>
              <input
                id="eq-exp-ini"
                type="time"
                value={expIni}
                onChange={(e) => setExpIni(e.target.value)}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
            <div>
              <label htmlFor="eq-exp-fim" className="mb-1 block text-xs font-semibold text-slate-300">
                Fim expediente
              </label>
              <input
                id="eq-exp-fim"
                type="time"
                value={expFim}
                onChange={(e) => setExpFim(e.target.value)}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="eq-pausa-ini" className="mb-1 block text-xs font-semibold text-slate-300">
                Início pausa (opcional)
              </label>
              <input
                id="eq-pausa-ini"
                type="time"
                value={pausaIni}
                onChange={(e) => setPausaIni(e.target.value)}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
            <div>
              <label htmlFor="eq-pausa-fim" className="mb-1 block text-xs font-semibold text-slate-300">
                Fim pausa (opcional)
              </label>
              <input
                id="eq-pausa-fim"
                type="time"
                value={pausaFim}
                onChange={(e) => setPausaFim(e.target.value)}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
          </div>

          <div className="flex flex-wrap gap-2 pt-2">
            <Button type="submit" fullWidth={editingId === null} loading={salvarMutation.isPending}>
              {editingId !== null ? 'Salvar Alterações' : 'Cadastrar Barbeiro'}
            </Button>
            {editingId !== null && (
              <Button variant="ghost" onClick={resetForm}>
                Cancelar Edição
              </Button>
            )}
          </div>
        </form>
      </section>

      {/* Lista de equipe */}
      <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5 lg:col-span-7">
        <h2 className="mb-4 text-lg font-bold text-slate-50">
          Profissionais Cadastrados ({barbeiros.length})
        </h2>

        {barbeirosQuery.isLoading && <LoadingCards count={3} />}
        {barbeirosQuery.isError && (
          <ErrorState
            message={
              barbeirosQuery.error instanceof Error
                ? barbeirosQuery.error.message
                : 'Erro ao listar barbeiros.'
            }
            onRetry={() => barbeirosQuery.refetch()}
          />
        )}
        {barbeirosQuery.isSuccess && barbeiros.length === 0 && (
          <EmptyState
            title="Nenhum barbeiro cadastrado"
            description="Use o formulário ao lado para incluir o primeiro barbeiro da equipe."
          />
        )}

        {barbeirosQuery.isSuccess && barbeiros.length > 0 && (
          <div className="space-y-3">
            {barbeiros.map((b) => {
              const expIniTxt = b.horarioInicioExpediente
                ? formatTimeBR(b.horarioInicioExpediente)
                : '08:00';
              const expFimTxt = b.horarioFimExpediente
                ? formatTimeBR(b.horarioFimExpediente)
                : '19:00';
              const temPausa = Boolean(b.horarioInicioPausa && b.horarioFimPausa);

              return (
                <article
                  key={b.id}
                  className={[
                    'flex flex-col justify-between gap-3 rounded-[12px] border p-4 sm:flex-row sm:items-center',
                    b.ativo
                      ? 'border-slate-800 bg-[#141C2E]'
                      : 'border-slate-800/60 bg-[#141C2E]/50 opacity-75',
                  ].join(' ')}
                >
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <h3 className="text-base font-bold text-slate-50">{b.nome}</h3>
                      <span
                        className={[
                          'rounded-full px-2.5 py-0.5 text-xs font-semibold',
                          b.ativo
                            ? 'bg-emerald-500/15 text-emerald-300'
                            : 'bg-amber-500/15 text-amber-300',
                        ].join(' ')}
                      >
                        {b.ativo ? 'Ativo' : 'Inativo'}
                      </span>
                      <span className="rounded-full bg-blue-500/15 px-2.5 py-0.5 text-xs font-semibold text-sky-300">
                        Comissão: {b.percentualComissao ?? 50}%
                      </span>
                    </div>

                    <p className="text-xs text-slate-300">
                      {b.email} • {formatPhoneBR(b.telefone)}
                    </p>

                    <p className="text-xs text-slate-300">
                      Expediente: <strong className="text-slate-100">{expIniTxt} às {expFimTxt}</strong>
                      {temPausa
                        ? ` • Pausa: ${formatTimeBR(b.horarioInicioPausa)} às ${formatTimeBR(b.horarioFimPausa)}`
                        : ' • Sem pausa fixa'}
                    </p>
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <Button variant="secondary" onClick={() => startEdit(b)}>
                      <Pencil className="h-4 w-4" aria-hidden="true" />
                      Editar
                    </Button>
                    {b.ativo && (
                      <Button
                        variant="ghost"
                        className="border-red-500/40 text-red-300 hover:bg-red-500/10"
                        onClick={() => setDesativarTarget(b)}
                      >
                        <UserMinus className="h-4 w-4" aria-hidden="true" />
                        Desativar
                      </Button>
                    )}
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </section>

      <Dialog
        open={desativarTarget !== null}
        onClose={() => setDesativarTarget(null)}
        title="Desativar Barbeiro"
        description={
          desativarTarget
            ? `Deseja desativar ${desativarTarget.nome}? Ele deixará de aparecer para novos agendamentos, mas o histórico financeiro permanecerá intacto.`
            : undefined
        }
      >
        <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          <Button variant="ghost" onClick={() => setDesativarTarget(null)}>
            Voltar
          </Button>
          <Button
            variant="danger"
            loading={desativarMutation.isPending}
            onClick={() => desativarTarget && desativarMutation.mutate(desativarTarget.id)}
          >
            Sim, Desativar
          </Button>
        </div>
      </Dialog>

      <AvisoCancelamentosDialog
        aberto={resultadoDesativacao !== null}
        resultado={resultadoDesativacao?.resultado ?? null}
        onClose={() => setResultadoDesativacao(null)}
        descricao={
          resultadoDesativacao
            ? `${resultadoDesativacao.barbeiroNome} foi desativado e ${resultadoDesativacao.resultado.agendamentosCancelados} agendamento(s) futuro(s) foram cancelados. A barbearia não envia aviso automático: entre em contato com cada cliente para remarcar.`
            : ''
        }
      />
    </div>
  );
}
