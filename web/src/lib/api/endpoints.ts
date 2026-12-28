import type {
  AgendamentoDTO,
  AgendamentoResponseDTO,
  AlterarHorarioDTO,
  AtendimentoHistoricoResponseDTO,
  BarbeiroDTO,
  BarbeiroPublicoResponseDTO,
  BarbeiroResponseDTO,
  BloqueioAgendaDTO,
  BloqueioAgendaResponseDTO,
  CalculoComissaoBarbeiroDTO,
  CancelarAgendamentoBarbeiroDTO,
  ClienteResponseDTO,
  ConcluirAtendimentoDTO,
  CriarBarbeiroUserDTO,
  DadosTitularLgpdDTO,
  DesativacaoResultadoDTO,
  ExpedienteDiaResponseDTO,
  ExpedienteSemanalDTO,
  FeriadoDTO,
  FeriadoResponseDTO,
  FidelidadeClienteDTO,
  LinkRedefinicaoResponseDTO,
  LoginDTO,
  LoginResponseDTO,
  PageResponse,
  RedefinirSenhaDTO,
  RegistroDTO,
  RelatorioPeriodoDTO,
  ServicoDTO,
  ServicoResponseDTO,
} from '@shared/types/api';
import { buildAgendaOperacionalQuery } from '@shared/utils/formatters';
import { apiRequest } from './client';

export const authApi = {
  login: (dto: LoginDTO) =>
    apiRequest<LoginResponseDTO>('/auth/login', {
      method: 'POST',
      body: dto,
    }),

  registrar: (dto: RegistroDTO) =>
    apiRequest<LoginResponseDTO>('/auth/registrar', {
      method: 'POST',
      body: dto,
    }),

  refresh: () =>
    apiRequest<LoginResponseDTO>('/auth/refresh', {
      method: 'POST',
    }),

  logout: () =>
    apiRequest<void>('/auth/logout', {
      method: 'POST',
      timeoutMs: 4000,
    }),

  esqueciSenha: (email: string) =>
    apiRequest<void>('/auth/esqueci-senha', {
      method: 'POST',
      body: { email },
    }),

  redefinirSenha: (dto: RedefinirSenhaDTO) =>
    apiRequest<void>('/auth/redefinir-senha', {
      method: 'POST',
      body: dto,
    }),

  excluirConta: (senha: string) =>
    apiRequest<void>('/auth/excluir-conta', {
      method: 'POST',
      body: { senha },
    }),
};

export const catalogoApi = {
  listarServicos: async (apenasAtivos = true, size = 50): Promise<ServicoResponseDTO[]> => {
    const params = new URLSearchParams({
      apenasAtivos: String(apenasAtivos),
      size: String(Math.min(100, size)),
    });
    const page = await apiRequest<PageResponse<ServicoResponseDTO>>(`/servicos?${params.toString()}`);
    return page.content ?? [];
  },

  listarBarbeiros: async (apenasAtivos = true, size = 50): Promise<BarbeiroPublicoResponseDTO[]> => {
    const params = new URLSearchParams({
      apenasAtivos: String(apenasAtivos),
      size: String(Math.min(100, size)),
    });
    const page = await apiRequest<PageResponse<BarbeiroPublicoResponseDTO>>(`/barbeiros?${params.toString()}`);
    return page.content ?? [];
  },

  /**
   * Status exibido na Navbar. Usa o readiness (backend + PostgreSQL), senão o site mostraria "Online"
   * sem conseguir agendar. O polling não pesa no banco: a rota guarda o resultado por 10s e junta
   * chamadas simultâneas, então a carga não cresce com o número de abas abertas.
   */
  verificarConexao: async (): Promise<boolean> => {
    if (typeof navigator !== 'undefined' && navigator.onLine === false) {
      return false;
    }
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 5000);
    try {
      const response = await fetch('/api/health/ready', { cache: 'no-store', signal: controller.signal });
      return response.ok;
    } catch {
      return false;
    } finally {
      clearTimeout(timer);
    }
  },
};

export const agendamentoApi = {
  consultarDisponibilidade: (barbeiroId: number, servicoIds: number[], dataIso: string) => {
    const params = new URLSearchParams({
      barbeiroId: String(barbeiroId),
      data: dataIso,
    });
    servicoIds.forEach((id) => params.append('servicoIds', String(id)));
    return apiRequest<string[]>(`/agendamentos/disponibilidade?${params.toString()}`);
  },

  criar: (dto: AgendamentoDTO, idempotencyKey?: string) =>
    apiRequest<AgendamentoResponseDTO>('/agendamentos', {
      method: 'POST',
      body: dto,
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
    }),

  meusAgendamentos: async (page = 0, size = 30): Promise<AgendamentoResponseDTO[]> => {
    const res = await apiRequest<PageResponse<AgendamentoResponseDTO>>(
      `/agendamentos/meus-agendamentos?page=${page}&size=${size}`,
    );
    return res.content ?? [];
  },

  cancelar: (id: number) =>
    apiRequest<AgendamentoResponseDTO>(`/agendamentos/${id}/cancelar`, {
      method: 'PATCH',
    }),

  minhaFidelidade: () => apiRequest<FidelidadeClienteDTO>('/clientes/me/fidelidade'),

  meuPerfil: () => apiRequest<ClienteResponseDTO>('/clientes/me'),

  exportarMeusDados: () => apiRequest<DadosTitularLgpdDTO>('/clientes/me/exportar'),
};

export const barbeiroApi = {
  minhaAgenda: async (page = 0, size = 100): Promise<AgendamentoResponseDTO[]> => {
    const res = await apiRequest<PageResponse<AgendamentoResponseDTO>>(
      `/barbeiro/minha-agenda?${buildAgendaOperacionalQuery(page, size)}`,
    );
    return res.content ?? [];
  },

  concluirAtendimento: (id: number, dto: ConcluirAtendimentoDTO) =>
    apiRequest<AtendimentoHistoricoResponseDTO>(`/barbeiro/agendamentos/${id}/concluir`, {
      method: 'PATCH',
      body: dto,
    }),

  alterarHorario: (id: number, dto: AlterarHorarioDTO) =>
    apiRequest<AgendamentoResponseDTO>(`/barbeiro/agendamentos/${id}/alterar-horario`, {
      method: 'PATCH',
      body: dto,
    }),

  cancelarOperacional: (id: number, dto: CancelarAgendamentoBarbeiroDTO) =>
    apiRequest<AgendamentoResponseDTO>(`/barbeiro/agendamentos/${id}/cancelar`, {
      method: 'PATCH',
      body: dto,
    }),

  marcarNaoCompareceu: (id: number, observacao?: string) =>
    apiRequest<AgendamentoResponseDTO>(`/barbeiro/agendamentos/${id}/nao-compareceu`, {
      method: 'PATCH',
      body: { observacao: observacao || '' },
    }),

  listarBloqueios: async (page = 0, size = 50): Promise<BloqueioAgendaResponseDTO[]> => {
    const res = await apiRequest<PageResponse<BloqueioAgendaResponseDTO>>(
      `/barbeiro/bloqueios?page=${page}&size=${size}`,
    );
    return res.content ?? [];
  },

  criarBloqueio: (dto: BloqueioAgendaDTO) =>
    apiRequest<BloqueioAgendaResponseDTO>('/barbeiro/bloqueios', {
      method: 'POST',
      body: dto,
    }),

  removerBloqueio: (id: number) =>
    apiRequest<void>(`/barbeiro/bloqueios/${id}`, {
      method: 'DELETE',
    }),
};

export const gestorApi = {
  listarAgendamentos: async (status = 'AGENDADO', page = 0, size = 100): Promise<AgendamentoResponseDTO[]> => {
    const res = await apiRequest<PageResponse<AgendamentoResponseDTO>>(
      `/agendamentos?${buildAgendaOperacionalQuery(page, size, status || null)}`,
    );
    return res.content ?? [];
  },

  obterExpedienteSemanal: (barbeiroId: number) =>
    apiRequest<ExpedienteDiaResponseDTO[]>(`/gestor/barbeiros/${barbeiroId}/expediente-semanal`),

  salvarExpedienteSemanal: (barbeiroId: number, dto: ExpedienteSemanalDTO) =>
    apiRequest<ExpedienteDiaResponseDTO[]>(`/gestor/barbeiros/${barbeiroId}/expediente-semanal`, {
      method: 'PUT',
      body: dto,
    }),

  listarFeriados: () => apiRequest<FeriadoResponseDTO[]>('/gestor/feriados'),

  criarFeriado: (dto: FeriadoDTO) =>
    apiRequest<FeriadoResponseDTO>('/gestor/feriados', {
      method: 'POST',
      body: dto,
    }),

  removerFeriado: (id: number) =>
    apiRequest<void>(`/gestor/feriados/${id}`, {
      method: 'DELETE',
    }),

  gerarLinkRedefinicaoSenha: (email: string) =>
    apiRequest<LinkRedefinicaoResponseDTO>('/gestor/usuarios/link-redefinicao-senha', {
      method: 'POST',
      body: { email },
    }),

  obterRelatorio: (dataInicio?: string, dataFim?: string) => {
    const params = new URLSearchParams();
    if (dataInicio) params.set('dataInicio', dataInicio);
    if (dataFim) params.set('dataFim', dataFim);
    return apiRequest<RelatorioPeriodoDTO>(`/gestor/relatorio?${params.toString()}`);
  },

  listarHistorico: (filtros: {
    dataInicio?: string;
    dataFim?: string;
    barbeiroId?: number | null;
    servicoId?: number | null;
    page?: number;
    size?: number;
  }) => {
    const params = new URLSearchParams({
      page: String(filtros.page ?? 0),
      size: String(filtros.size ?? 100),
    });
    if (filtros.dataInicio) params.set('dataInicio', filtros.dataInicio);
    if (filtros.dataFim) params.set('dataFim', filtros.dataFim);
    if (filtros.barbeiroId) params.set('barbeiroId', String(filtros.barbeiroId));
    if (filtros.servicoId) params.set('servicoId', String(filtros.servicoId));
    return apiRequest<PageResponse<AtendimentoHistoricoResponseDTO>>(
      `/gestor/historico?${params.toString()}`,
    );
  },

  calcularComissao: (
    barbeiroId: number,
    filtros: { dataInicio?: string; dataFim?: string; percentual?: number },
  ) => {
    const params = new URLSearchParams();
    if (filtros.dataInicio) params.set('dataInicio', filtros.dataInicio);
    if (filtros.dataFim) params.set('dataFim', filtros.dataFim);
    if (filtros.percentual !== undefined && !Number.isNaN(filtros.percentual)) {
      params.set('percentual', String(filtros.percentual));
    }
    return apiRequest<CalculoComissaoBarbeiroDTO>(
      `/gestor/comissoes/${barbeiroId}?${params.toString()}`,
    );
  },

  atualizarComissaoBarbeiro: (barbeiroId: number, percentualComissao: number) =>
    apiRequest<BarbeiroResponseDTO>(`/gestor/barbeiros/${barbeiroId}/comissao`, {
      method: 'PATCH',
      body: { percentualComissao },
    }),

  listarBarbeiros: async (apenasAtivos = false, size = 100): Promise<BarbeiroResponseDTO[]> => {
    const params = new URLSearchParams({
      apenasAtivos: String(apenasAtivos),
      size: String(Math.min(100, size)),
    });
    const page = await apiRequest<PageResponse<BarbeiroResponseDTO>>(`/gestor/barbeiros?${params.toString()}`);
    return page.content ?? [];
  },

  cadastrarBarbeiro: (dto: CriarBarbeiroUserDTO) =>
    apiRequest<BarbeiroResponseDTO>('/gestor/barbeiros', {
      method: 'POST',
      body: dto,
    }),

  atualizarBarbeiro: (id: number, dto: BarbeiroDTO) =>
    apiRequest<BarbeiroResponseDTO>(`/barbeiros/${id}`, {
      method: 'PUT',
      body: dto,
    }),

  /** Retorna os agendamentos futuros cancelados em cascata, para o Gestor avisar os clientes. */
  desativarBarbeiro: (id: number) =>
    apiRequest<DesativacaoResultadoDTO>(`/barbeiros/${id}`, {
      method: 'DELETE',
    }),

  criarServico: (dto: ServicoDTO) =>
    apiRequest<ServicoResponseDTO>('/servicos', {
      method: 'POST',
      body: dto,
    }),

  atualizarServico: (id: number, dto: ServicoDTO) =>
    apiRequest<ServicoResponseDTO>(`/servicos/${id}`, {
      method: 'PUT',
      body: dto,
    }),

  desativarServico: (id: number) =>
    apiRequest<void>(`/servicos/${id}`, {
      method: 'DELETE',
    }),

  listarClientes: async (apenasAtivos = true, size = 100): Promise<ClienteResponseDTO[]> => {
    const params = new URLSearchParams({
      apenasAtivos: String(apenasAtivos),
      size: String(Math.min(100, size)),
    });
    const res = await apiRequest<PageResponse<ClienteResponseDTO>>(`/clientes?${params.toString()}`);
    return res.content ?? [];
  },

  /** Busca clientes ativos por nome, e-mail ou telefone (mín. 2 caracteres), sem o teto dos 100 primeiros. */
  buscarClientes: async (termo: string, size = 20): Promise<PageResponse<ClienteResponseDTO>> => {
    const params = new URLSearchParams({
      apenasAtivos: 'true',
      busca: termo.trim(),
      size: String(Math.min(50, size)),
      sort: 'nome,asc',
    });
    return apiRequest<PageResponse<ClienteResponseDTO>>(`/clientes?${params.toString()}`);
  },

  /**
   * Lista paginada de clientes (aba Clientes do Gestor), ordenada por nome. Com `termo` (mín. 2
   * caracteres) busca por nome, e-mail ou telefone; `apenasAtivos=false` inclui desativados.
   */
  listarClientesPagina: (filtros: { termo?: string; apenasAtivos: boolean; page: number; size?: number }) => {
    const params = new URLSearchParams({
      apenasAtivos: String(filtros.apenasAtivos),
      page: String(Math.max(0, filtros.page)),
      size: String(Math.min(50, filtros.size ?? 20)),
      sort: 'nome,asc',
    });
    const termo = filtros.termo?.trim();
    if (termo && termo.length >= 2) params.set('busca', termo);
    return apiRequest<PageResponse<ClienteResponseDTO>>(`/clientes?${params.toString()}`);
  },

  /**
   * Reativa cliente desativado pelo Gestor (409 se já ativo ou se foi excluído pelo titular via LGPD).
   * Não restaura agendamentos cancelados; o cliente precisa entrar de novo.
   */
  reativarCliente: (id: number) =>
    apiRequest<ClienteResponseDTO>(`/clientes/${id}/reativar`, {
      method: 'PATCH',
    }),

  /** Desativa o cliente e sua conta; retorna os agendamentos futuros cancelados para o Gestor avisar. */
  desativarCliente: (id: number) =>
    apiRequest<DesativacaoResultadoDTO>(`/clientes/${id}`, {
      method: 'DELETE',
    }),
};

/** Teto de segurança para exportações que percorrem todas as páginas (100 itens x 100 páginas). */
const MAX_PAGINAS_EXPORTACAO = 100;

/**
 * Percorre TODAS as páginas do histórico com os mesmos filtros (o CSV antes exportava só a página 0,
 * no máximo 100 registros, sem avisar). Retorna também se o teto de segurança foi atingido.
 */
export async function listarHistoricoCompleto(filtros: {
  dataInicio?: string;
  dataFim?: string;
  barbeiroId?: number | null;
  servicoId?: number | null;
}): Promise<{ itens: AtendimentoHistoricoResponseDTO[]; truncado: boolean }> {
  const itens: AtendimentoHistoricoResponseDTO[] = [];
  let page = 0;
  let totalPages = 1;
  while (page < totalPages && page < MAX_PAGINAS_EXPORTACAO) {
    const res = await gestorApi.listarHistorico({ ...filtros, page, size: 100 });
    itens.push(...(res.content ?? []));
    totalPages = res.page?.totalPages ?? 1;
    page += 1;
  }
  return { itens, truncado: page < totalPages };
}
