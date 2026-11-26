'use client';

import React, { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Search, UserCheck, UserMinus } from 'lucide-react';
import type { ClienteResponseDTO, DesativacaoResultadoDTO } from '@shared/types/api';
import { formatPhoneBR } from '@shared/utils/formatters';
import { gestorApi } from '@/lib/api/endpoints';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';
import { useToast } from '@/components/ui/Toast';
import { AvisoCancelamentosDialog } from './AvisoCancelamentosDialog';

const PAGE_SIZE = 20;

/**
 * Cadastro excluído pelo próprio titular (autoexclusão LGPD): o backend anonimiza e apaga o e-mail,
 * que é obrigatório em qualquer cadastro normal. Esses não podem ser reativados (o backend recusa com 409).
 */
function excluidoPeloTitular(c: ClienteResponseDTO): boolean {
  return !c.email;
}

/**
 * Aba "Clientes" do Gestor: busca paginada (nome, e-mail ou telefone) e desativação de clientes.
 * Desativar bloqueia o login do cliente, revoga as sessões abertas e cancela os agendamentos futuros;
 * a lista de cancelados é exibida para o Gestor avisar o cliente. O histórico financeiro é preservado.
 */
export function ClientesTab() {
  const queryClient = useQueryClient();
  const { showToast } = useToast();

  const [busca, setBusca] = useState('');
  const [buscaDebounced, setBuscaDebounced] = useState('');
  const [incluirInativos, setIncluirInativos] = useState(false);
  const [pagina, setPagina] = useState(0);
  const [desativarTarget, setDesativarTarget] = useState<ClienteResponseDTO | null>(null);
  const [reativarTarget, setReativarTarget] = useState<ClienteResponseDTO | null>(null);
  const [resultadoDesativacao, setResultadoDesativacao] = useState<{
    clienteNome: string;
    resultado: DesativacaoResultadoDTO;
  } | null>(null);

  useEffect(() => {
    const timer = setTimeout(() => setBuscaDebounced(busca.trim()), 300);
    return () => clearTimeout(timer);
  }, [busca]);

  // Qualquer mudança de filtro volta para a primeira página.
  useEffect(() => {
    setPagina(0);
  }, [buscaDebounced, incluirInativos]);

  const termoValido = buscaDebounced.length >= 2 ? buscaDebounced : '';

  const clientesQuery = useQuery({
    queryKey: ['gestor', 'clientes', termoValido, incluirInativos, pagina],
    queryFn: () =>
      gestorApi.listarClientesPagina({
        termo: termoValido,
        apenasAtivos: !incluirInativos,
        page: pagina,
        size: PAGE_SIZE,
      }),
    placeholderData: (anterior) => anterior,
  });

  const desativarMutation = useMutation({
    mutationFn: (id: number) => gestorApi.desativarCliente(id),
    onSuccess: (resultado) => {
      const clienteNome = desativarTarget?.nome ?? 'Cliente';
      setDesativarTarget(null);
      for (const prefixo of ['gestor', 'operacional', 'disponibilidade', 'agenda']) {
        void queryClient.invalidateQueries({ queryKey: [prefixo] });
      }
      if (resultado && resultado.agendamentosCancelados > 0) {
        setResultadoDesativacao({ clienteNome, resultado });
      } else {
        showToast(`${clienteNome} foi desativado. Não havia agendamentos futuros.`);
      }
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Erro ao desativar cliente.', 'error');
    },
  });

  const reativarMutation = useMutation({
    mutationFn: (id: number) => gestorApi.reativarCliente(id),
    onSuccess: (cliente) => {
      setReativarTarget(null);
      void queryClient.invalidateQueries({ queryKey: ['gestor'] });
      showToast(`${cliente?.nome ?? 'Cliente'} foi reativado. Ele já pode entrar novamente.`);
    },
    onError: (err) => {
      setReativarTarget(null);
      showToast(err instanceof Error ? err.message : 'Erro ao reativar cliente.', 'error');
    },
  });

  const clientes = clientesQuery.data?.content ?? [];
  const meta = clientesQuery.data?.page;
  const totalPaginas = meta?.totalPages ?? 1;
  const totalRegistros = meta?.totalElements ?? clientes.length;

  return (
    <section className="rounded-[16px] border border-slate-800 bg-[#0E131F] p-5">
      <h2 className="text-lg font-bold text-slate-50">Clientes</h2>
      <p className="mt-1 text-sm text-slate-300">
        Busque um cliente para consultar o cadastro ou desativá-lo. Desativar bloqueia o login, encerra as sessões
        abertas e cancela os agendamentos futuros. O histórico financeiro é mantido.
      </p>

      <div className="mt-4 flex flex-col gap-3 sm:flex-row sm:items-center">
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
          <input
            type="search"
            aria-label="Buscar clientes por nome, e-mail ou telefone"
            placeholder="Nome, e-mail ou telefone (mín. 2 caracteres)"
            value={busca}
            onChange={(e) => setBusca(e.target.value)}
            className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] py-2.5 pl-9 pr-3 text-sm text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
          />
        </div>
        <label className="inline-flex min-h-[44px] cursor-pointer items-center gap-2 text-sm text-slate-200">
          <input
            type="checkbox"
            checked={incluirInativos}
            onChange={(e) => setIncluirInativos(e.target.checked)}
            className="h-5 w-5 cursor-pointer accent-blue-600"
          />
          Incluir desativados
        </label>
      </div>

      <div className="mt-5">
        {clientesQuery.isLoading && <LoadingCards count={3} />}

        {clientesQuery.isError && (
          <ErrorState
            message={clientesQuery.error instanceof Error ? clientesQuery.error.message : 'Falha ao carregar clientes.'}
            onRetry={() => clientesQuery.refetch()}
          />
        )}

        {clientesQuery.isSuccess && clientes.length === 0 && (
          <EmptyState
            title="Nenhum cliente encontrado"
            description={termoValido ? 'Tente outro nome, e-mail ou telefone.' : 'Ainda não há clientes cadastrados.'}
          />
        )}

        {clientesQuery.isSuccess && clientes.length > 0 && (
          <>
            <ul className="space-y-2" aria-label="Lista de clientes">
              {clientes.map((c) => (
                <li
                  key={c.id}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-[12px] border border-slate-800 bg-[#141C2E] p-3.5"
                >
                  <div className="min-w-0">
                    <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-100">
                      {c.nome}
                      {!c.ativo && excluidoPeloTitular(c) && (
                        <span className="rounded-full bg-slate-500/20 px-2 py-0.5 text-xs font-semibold text-slate-300">
                          Excluído pelo cliente (LGPD)
                        </span>
                      )}
                      {!c.ativo && !excluidoPeloTitular(c) && (
                        <span className="rounded-full bg-amber-500/15 px-2 py-0.5 text-xs font-semibold text-amber-300">
                          Desativado
                        </span>
                      )}
                    </p>
                    <p className="mt-0.5 break-all text-xs text-slate-300">
                      {c.email || 'sem e-mail'}
                      {c.telefone ? ` • ${formatPhoneBR(c.telefone)}` : ''}
                    </p>
                  </div>
                  {c.ativo && (
                    <Button
                      variant="ghost"
                      onClick={() => setDesativarTarget(c)}
                      aria-label={`Desativar cliente ${c.nome}`}
                      className="gap-2"
                    >
                      <UserMinus className="h-4 w-4" aria-hidden="true" />
                      Desativar
                    </Button>
                  )}
                  {!c.ativo && !excluidoPeloTitular(c) && (
                    <Button
                      variant="secondary"
                      onClick={() => setReativarTarget(c)}
                      aria-label={`Reativar cliente ${c.nome}`}
                      className="gap-2"
                    >
                      <UserCheck className="h-4 w-4" aria-hidden="true" />
                      Reativar
                    </Button>
                  )}
                </li>
              ))}
            </ul>

            {totalPaginas > 1 ? (
              <nav aria-label="Paginação de clientes" className="mt-4 flex flex-wrap items-center justify-between gap-3">
                <p className="text-xs text-slate-300" aria-live="polite">
                  Página <strong>{pagina + 1}</strong> de <strong>{totalPaginas}</strong> • {totalRegistros} cliente(s)
                </p>
                <div className="flex gap-2">
                  <Button
                    variant="secondary"
                    disabled={pagina === 0 || clientesQuery.isFetching}
                    onClick={() => setPagina((p) => Math.max(0, p - 1))}
                  >
                    Anterior
                  </Button>
                  <Button
                    variant="secondary"
                    disabled={pagina + 1 >= totalPaginas || clientesQuery.isFetching}
                    onClick={() => setPagina((p) => p + 1)}
                  >
                    Próxima
                  </Button>
                </div>
              </nav>
            ) : (
              <p className="mt-3 text-xs text-slate-400">{totalRegistros} cliente(s).</p>
            )}
          </>
        )}
      </div>

      <Dialog
        open={desativarTarget !== null}
        onClose={() => setDesativarTarget(null)}
        title="Desativar cliente"
        description={
          desativarTarget
            ? `Deseja desativar ${desativarTarget.nome}? O cliente não conseguirá mais entrar, as sessões abertas serão encerradas e os agendamentos futuros serão cancelados. Você pode reativá-lo depois nesta aba, mas os agendamentos cancelados não voltam. O histórico financeiro permanece intacto.`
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

      <Dialog
        open={reativarTarget !== null}
        onClose={() => setReativarTarget(null)}
        title="Reativar cliente"
        description={
          reativarTarget
            ? `Reativar ${reativarTarget.nome}? O cliente volta a poder entrar e agendar (precisará fazer login de novo). Os agendamentos cancelados na desativação não são restaurados.`
            : undefined
        }
      >
        <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          <Button variant="ghost" onClick={() => setReativarTarget(null)}>
            Voltar
          </Button>
          <Button
            loading={reativarMutation.isPending}
            onClick={() => reativarTarget && reativarMutation.mutate(reativarTarget.id)}
          >
            Sim, Reativar
          </Button>
        </div>
      </Dialog>

      <AvisoCancelamentosDialog
        aberto={resultadoDesativacao !== null}
        resultado={resultadoDesativacao?.resultado ?? null}
        onClose={() => setResultadoDesativacao(null)}
        descricao={
          resultadoDesativacao
            ? `${resultadoDesativacao.clienteNome} foi desativado e ${resultadoDesativacao.resultado.agendamentosCancelados} agendamento(s) futuro(s) foram cancelados. Avise o cliente: a barbearia não envia aviso automático.`
            : ''
        }
      />
    </section>
  );
}
