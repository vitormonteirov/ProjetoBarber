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

  verificarConexao: async (): Promise<boolean> => {
    try {
      await apiRequest<PageResponse<ServicoResponseDTO>>('/servicos?size=1', { timeoutMs: 2500 });
      return true;
    } catch {
      return false;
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

  desativarBarbeiro: (id: number) =>
    apiRequest<void>(`/barbeiros/${id}`, {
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
};
