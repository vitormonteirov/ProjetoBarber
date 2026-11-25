import type {
  AgendamentoDTO,
  AgendamentoResponseDTO,
  AlterarHorarioDTO,
  AtendimentoHistoricoResponseDTO,
  BarbeiroPublicoResponseDTO,
  BloqueioAgendaDTO,
  BloqueioAgendaResponseDTO,
  CancelarAgendamentoBarbeiroDTO,
  ConcluirAtendimentoDTO,
  FidelidadeClienteDTO,
  LoginDTO,
  LoginResponseDTO,
  PageResponse,
  RegistroDTO,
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

  logout: () =>
    apiRequest<void>('/auth/logout', {
      method: 'POST',
      timeoutMs: 4000,
    }),

  /** Sempre responde 202 (não revela se a conta existe); o link chega por e-mail e abre no site. */
  esqueciSenha: (email: string) =>
    apiRequest<void>('/auth/esqueci-senha', {
      method: 'POST',
      body: { email },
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
  // Filtro de período/status aplicado no backend antes da paginação (ver buildAgendaOperacionalQuery)
  minhaAgenda: async (page = 0, size = 100): Promise<AgendamentoResponseDTO[]> => {
    const res = await apiRequest<PageResponse<AgendamentoResponseDTO>>(
      `/barbeiro/minha-agenda?${buildAgendaOperacionalQuery(page, size)}`,
    );
    return res.content ?? [];
  },

  listarAgendaGestor: async (status = 'AGENDADO', page = 0, size = 100): Promise<AgendamentoResponseDTO[]> => {
    const res = await apiRequest<PageResponse<AgendamentoResponseDTO>>(
      `/agendamentos?${buildAgendaOperacionalQuery(page, size, status || null)}`,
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
