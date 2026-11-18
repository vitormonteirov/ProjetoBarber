'use client';

import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Pencil, PlusCircle, Scissors, Trash2 } from 'lucide-react';
import type { ServicoResponseDTO } from '@shared/types/api';
import { formatCurrencyBRL } from '@shared/utils/formatters';
import { catalogoApi, gestorApi } from '@/lib/api/endpoints';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';

export function ServicosTab() {
  const queryClient = useQueryClient();
  const { showToast } = useToast();

  const [editingId, setEditingId] = useState<number | null>(null);
  const [nome, setNome] = useState('');
  const [preco, setPreco] = useState('');
  const [duracaoMinutos, setDuracaoMinutos] = useState('30');
  const [descricao, setDescricao] = useState('');
  const [desativarTarget, setDesativarTarget] = useState<ServicoResponseDTO | null>(null);

  const servicosQuery = useQuery({
    queryKey: ['gestor', 'servicos-todos'],
    queryFn: () => catalogoApi.listarServicos(false, 100),
  });

  function resetForm() {
    setEditingId(null);
    setNome('');
    setPreco('');
    setDuracaoMinutos('30');
    setDescricao('');
  }

  function startEdit(s: ServicoResponseDTO) {
    setEditingId(s.id);
    setNome(s.nome || '');
    setPreco(s.preco !== undefined && s.preco !== null ? String(s.preco) : '');
    setDuracaoMinutos(String(s.duracaoMinutos ?? 30));
    setDescricao(s.descricao || '');
  }

  function invalidateServicos() {
    queryClient.invalidateQueries({ queryKey: ['gestor'] });
    queryClient.invalidateQueries({ queryKey: ['catalogo'] });
  }

  const salvarMutation = useMutation({
    mutationFn: async () => {
      const precoNum = Number(preco);
      const duracaoNum = Number(duracaoMinutos);
      if (!nome.trim()) throw new Error('Informe o nome do serviço.');
      if (Number.isNaN(precoNum) || precoNum <= 0) {
        throw new Error('O preço deve ser maior que zero.');
      }
      if (Number.isNaN(duracaoNum) || duracaoNum < 5) {
        throw new Error('A duração mínima deve ser de 5 minutos.');
      }

      const payload = {
        nome: nome.trim(),
        descricao: descricao.trim(),
        preco: precoNum,
        duracaoMinutos: duracaoNum,
      };

      if (editingId !== null) {
        await gestorApi.atualizarServico(editingId, payload);
        return 'updated' as const;
      }

      await gestorApi.criarServico(payload);
      return 'created' as const;
    },
    onSuccess: (action) => {
      showToast(
        action === 'updated'
          ? 'Serviço atualizado com sucesso!'
          : 'Novo serviço incluído no catálogo!',
      );
      resetForm();
      invalidateServicos();
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao salvar serviço.', 'error');
    },
  });

  const desativarMutation = useMutation({
    mutationFn: (id: number) => gestorApi.desativarServico(id),
    onSuccess: () => {
      showToast('Serviço desativado. O histórico financeiro permanece intacto.');
      setDesativarTarget(null);
      invalidateServicos();
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao desativar serviço.', 'error');
    },
  });

  const servicos = servicosQuery.data ?? [];

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
      <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5 lg:col-span-5">
        <h2 className="flex items-center gap-2 text-lg font-bold text-slate-50">
          {editingId !== null ? (
            <Scissors className="h-5 w-5 text-sky-400" aria-hidden="true" />
          ) : (
            <PlusCircle className="h-5 w-5 text-sky-400" aria-hidden="true" />
          )}
          {editingId !== null ? `Editar Serviço #${editingId}` : 'Incluir Novo Serviço'}
        </h2>
        <p className="mt-1 mb-4 text-xs text-slate-300">
          Defina valor, duração em minutos e descrição visível para os clientes.
        </p>

        <form
          onSubmit={(e) => {
            e.preventDefault();
            salvarMutation.mutate();
          }}
          className="space-y-3.5"
        >
          <div>
            <label htmlFor="srv-nome" className="mb-1 block text-sm font-semibold text-slate-200">
              Nome do serviço *
            </label>
            <input
              id="srv-nome"
              type="text"
              required
              value={nome}
              onChange={(e) => setNome(e.target.value)}
              placeholder="Ex: Corte Degradê Navalhado"
              className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
            />
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="srv-preco" className="mb-1 block text-sm font-semibold text-slate-200">
                Preço (R$) *
              </label>
              <input
                id="srv-preco"
                type="number"
                inputMode="decimal"
                min="1"
                step="0.01"
                required
                value={preco}
                onChange={(e) => setPreco(e.target.value)}
                placeholder="45.00"
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>

            <div>
              <label htmlFor="srv-duracao" className="mb-1 block text-sm font-semibold text-slate-200">
                Duração (min) *
              </label>
              <input
                id="srv-duracao"
                type="number"
                inputMode="numeric"
                min="5"
                step="5"
                required
                value={duracaoMinutos}
                onChange={(e) => setDuracaoMinutos(e.target.value)}
                className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100"
              />
            </div>
          </div>

          <div>
            <label htmlFor="srv-desc" className="mb-1 block text-sm font-semibold text-slate-200">
              Descrição (opcional)
            </label>
            <textarea
              id="srv-desc"
              rows={3}
              value={descricao}
              onChange={(e) => setDescricao(e.target.value)}
              placeholder="Detalhes do corte, acabamento ou produtos inclusos..."
              className="w-full rounded-[10px] border border-slate-700 bg-[#141C2E] p-3 text-sm text-slate-100"
            />
          </div>

          <div className="flex flex-wrap gap-2 pt-2">
            <Button type="submit" fullWidth={editingId === null} loading={salvarMutation.isPending}>
              {editingId !== null ? 'Salvar Alterações' : 'Cadastrar Serviço'}
            </Button>
            {editingId !== null && (
              <Button variant="ghost" onClick={resetForm}>
                Cancelar Edição
              </Button>
            )}
          </div>
        </form>
      </section>

      <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5 lg:col-span-7">
        <h2 className="mb-4 text-lg font-bold text-slate-50">
          Catálogo de Serviços ({servicos.length})
        </h2>

        {servicosQuery.isLoading && <LoadingCards count={3} />}
        {servicosQuery.isError && (
          <ErrorState
            message={
              servicosQuery.error instanceof Error
                ? servicosQuery.error.message
                : 'Erro ao listar serviços.'
            }
            onRetry={() => servicosQuery.refetch()}
          />
        )}
        {servicosQuery.isSuccess && servicos.length === 0 && (
          <EmptyState
            title="Nenhum serviço cadastrado"
            description="Inclua o primeiro serviço usando o formulário ao lado."
          />
        )}

        {servicosQuery.isSuccess && servicos.length > 0 && (
          <div className="space-y-3">
            {servicos.map((s) => (
              <article
                key={s.id}
                className={[
                  'flex flex-col justify-between gap-3 rounded-[12px] border p-4 sm:flex-row sm:items-center',
                  s.ativo
                    ? 'border-slate-800 bg-[#141C2E]'
                    : 'border-slate-800/60 bg-[#141C2E]/50 opacity-75',
                ].join(' ')}
              >
                <div className="space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="text-base font-bold text-slate-50">{s.nome}</h3>
                    <span
                      className={[
                        'rounded-full px-2.5 py-0.5 text-xs font-semibold',
                        s.ativo
                          ? 'bg-emerald-500/15 text-emerald-300'
                          : 'bg-amber-500/15 text-amber-300',
                      ].join(' ')}
                    >
                      {s.ativo ? 'Ativo' : 'Inativo'}
                    </span>
                  </div>
                  <p className="text-sm font-semibold text-sky-300">
                    {formatCurrencyBRL(s.preco)} • {s.duracaoMinutos} min
                  </p>
                  <p className="text-xs text-slate-300">
                    {s.descricao || 'Sem descrição detalhada'}
                  </p>
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  <Button variant="secondary" onClick={() => startEdit(s)}>
                    <Pencil className="h-4 w-4" aria-hidden="true" />
                    Editar
                  </Button>
                  {s.ativo && (
                    <Button
                      variant="ghost"
                      className="border-red-500/40 text-red-300 hover:bg-red-500/10"
                      onClick={() => setDesativarTarget(s)}
                    >
                      <Trash2 className="h-4 w-4" aria-hidden="true" />
                      Desativar
                    </Button>
                  )}
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      <Dialog
        open={desativarTarget !== null}
        onClose={() => setDesativarTarget(null)}
        title="Desativar Serviço"
        description={
          desativarTarget
            ? `Deseja desativar "${desativarTarget.nome}"? Ele sairá da vitrine de agendamentos, mantendo o histórico financeiro intacto.`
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
    </div>
  );
}
