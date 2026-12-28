/**
 * Contratos tipados da API Spring Boot (ProjetoBarber)
 * Compartilhados entre `web/` (Next.js) e `mobile/` (React Native / Expo).
 * Espelham os DTOs Java em `backend/src/main/java/...`.
 */

export type Role = 'ROLE_GESTOR' | 'ROLE_BARBEIRO' | 'ROLE_CLIENTE';

export type StatusAgendamento =
  | 'AGENDADO'
  | 'CANCELADO'
  | 'CONCLUIDO'
  | 'NAO_COMPARECEU';

export type FormaPagamento =
  | 'DINHEIRO'
  | 'PIX'
  | 'CARTAO_DEBITO'
  | 'CARTAO_CREDITO';

export interface PageMetadata {
  size: number;
  number: number;
  totalElements: number;
  totalPages: number;
}

export interface PageResponse<T> {
  content: T[];
  page: PageMetadata;
}

export interface ApiProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  message?: string;
  mensagem?: string;
  timestamp?: string;
  correlationId?: string;
  errors?: Record<string, string>;
  /** Presente em respostas 429: segundos até a próxima tentativa. */
  retryAfterSeconds?: number;
}

// --- Auth ---

export interface LoginDTO {
  email: string;
  senha: string;
}

export interface RegistroDTO {
  nome: string;
  email: string;
  senha: string;
  telefone?: string;
}

export interface AlterarSenhaDTO {
  senhaAtual: string;
  novaSenha: string;
}

export interface LoginResponseDTO {
  token: string;
  tipo: string;
  id: number;
  nome: string;
  email: string;
  role: Role;
}

export interface SessionUser {
  id: number;
  nome: string;
  email: string;
  role: Role;
}

// --- Serviços ---

export interface ServicoResponseDTO {
  id: number;
  nome: string;
  descricao: string | null;
  preco: number;
  duracaoMinutos: number;
  ativo: boolean;
}

export interface ServicoDTO {
  nome: string;
  descricao?: string;
  preco: number;
  duracaoMinutos: number;
}

// --- Barbeiros ---

export interface BarbeiroPublicoResponseDTO {
  id: number;
  nome: string;
  ativo: boolean;
  horarioInicioExpediente: string | null;
  horarioFimExpediente: string | null;
  horarioInicioPausa: string | null;
  horarioFimPausa: string | null;
}

export interface BarbeiroResponseDTO extends BarbeiroPublicoResponseDTO {
  email: string;
  telefone: string;
  percentualComissao: number;
}

export interface BarbeiroDTO {
  nome: string;
  email: string;
  telefone: string;
  horarioInicioExpediente?: string | null;
  horarioFimExpediente?: string | null;
  horarioInicioPausa?: string | null;
  horarioFimPausa?: string | null;
}

export interface CriarBarbeiroUserDTO extends BarbeiroDTO {
  senha: string;
  percentualComissao?: number | null;
}

// --- Clientes & Fidelidade ---

export interface ClienteResponseDTO {
  id: number;
  nome: string;
  telefone: string;
  email: string;
  ativo: boolean;
}

export interface FidelidadeClienteDTO {
  clienteId: number;
  clienteNome: string;
  totalAtendimentosConcluidos: number;
  metaSelos: number;
  selosNoCicloAtual: number;
  faltamParaRecompensa: number;
  recompensasAcumuladas: number;
  proximaVisitaComRecompensa: boolean;
  totalFaltasNoShow: number;
}

// --- Agendamentos & Operação ---

export interface AgendamentoDTO {
  clienteId?: number | null;
  barbeiroId: number;
  servicoId?: number | null;
  servicoIds?: number[] | null;
  dataHora: string; // ISO LocalDateTime: YYYY-MM-DDTHH:mm:ss
  nomeNaoUsuario?: string | null;
  telefoneNaoUsuario?: string | null;
}

export interface AgendamentoResponseDTO {
  id: number;
  clienteId: number | null;
  clienteNome: string | null;
  clienteTelefone: string | null;
  barbeiroId: number;
  barbeiroNome: string;
  servicoId: number | null;
  servicoNome: string | null;
  duracaoTotalMinutos: number | null;
  dataHora: string;
  dataHoraFim: string | null;
  preco: number | null;
  status: StatusAgendamento;
  notaAlteracao: string | null;
  isNaoUsuario: boolean | null;
  nomeNaoUsuario: string | null;
  telefoneNaoUsuario: string | null;
  clienteTotalConcluidos: number | null;
  clienteFaltasCount: number | null;
  clienteElegivelDescontoFidelidade: boolean | null;
}

export interface ConcluirAtendimentoDTO {
  valorPago?: number | null;
  formaPagamento: FormaPagamento;
  descontoFidelidadeAplicado?: boolean | null;
}

export interface AlterarHorarioDTO {
  novaDataHora: string;
  notaAlteracao: string;
}

export interface CancelarAgendamentoBarbeiroDTO {
  motivo: string;
}

export interface NaoCompareceuDTO {
  observacao?: string;
}

// --- Bloqueios de Agenda ---

export interface BloqueioAgendaDTO {
  barbeiroId?: number | null;
  dataHoraInicio: string;
  dataHoraFim: string;
  motivo: string;
}

export interface BloqueioAgendaResponseDTO {
  id: number;
  barbeiroId: number;
  barbeiroNome: string;
  dataHoraInicio: string;
  dataHoraFim: string;
  motivo: string;
  criadoPor: string;
}

// --- Gestor / Caixa / Histórico / Comissões ---

export interface AtendimentoHistoricoResponseDTO {
  id: number;
  agendamentoId: number;
  barbeiroId: number;
  barbeiroNome: string;
  servicoId: number;
  servicoNome: string;
  clienteId: number | null;
  clienteNome: string | null;
  clienteNaoUsuario: boolean;
  dataHoraAtendimento: string;
  dataHoraConclusao: string;
  valorTabela: number;
  valorPago: number;
  formaPagamento: FormaPagamento | string;
  percentualComissao: number;
  valorComissao: number;
  descontoFidelidadeAplicado: boolean;
  concluidoPor: string;
}

export interface CaixaPorFormaPagamentoDTO {
  formaPagamento: string;
  quantidade: number;
  totalPago: number;
  totalComissao: number;
}

export interface CaixaDiarioDTO {
  data: string;
  quantidade: number;
  totalPago: number;
}

export interface ResumoServicoPeriodoDTO {
  servicoId: number;
  servicoNome: string;
  quantidade: number;
  totalPago: number;
}

export interface ResumoBarbeiroPeriodoDTO {
  barbeiroId: number;
  barbeiroNome: string;
  barbeiroAtivo: boolean;
  percentualComissaoAtual: number;
  totalAtendimentos: number;
  totalPago: number;
  totalComissao: number;
  servicos: ResumoServicoPeriodoDTO[];
}

export interface RelatorioPeriodoDTO {
  dataInicio: string;
  dataFim: string;
  totalAtendimentosRealizados: number;
  agendamentosPendentesNoPeriodo: number;
  agendamentosCanceladosNoPeriodo: number;
  agendamentosNaoCompareceuNoPeriodo: number;
  caixaTotal: number;
  ticketMedio: number;
  comissaoTotal: number;
  lucroLiquido: number;
  porFormaPagamento: CaixaPorFormaPagamentoDTO[];
  porDia: CaixaDiarioDTO[];
  porBarbeiro: ResumoBarbeiroPeriodoDTO[];
  porServico: ResumoServicoPeriodoDTO[];
}

export interface CalculoComissaoBarbeiroDTO {
  barbeiroId: number;
  barbeiroNome: string;
  barbeiroAtivo: boolean;
  dataInicio: string;
  dataFim: string;
  totalAtendimentos: number;
  totalFaturado: number;
  percentualCadastradoAtual: number;
  comissaoRegistradaNoHistorico: number;
  percentualAplicado: number;
  comissaoCalculada: number;
  liquidoBarbearia: number;
  porServico: Array<{
    servicoId: number;
    servicoNome: string;
    quantidade: number;
    totalPago: number;
    comissaoRegistrada: number;
    comissaoCalculada: number;
  }>;
}

// ---------------------------------------------------------------------------
// Expediente semanal e feriados (Gestor)
// ---------------------------------------------------------------------------

/** 1 = segunda-feira ... 7 = domingo (ISO-8601). Horários no formato "HH:mm" ou "HH:mm:ss". */
export interface ExpedienteDiaDTO {
  diaSemana: number;
  trabalha: boolean;
  horarioInicio?: string | null;
  horarioFim?: string | null;
  pausaInicio?: string | null;
  pausaFim?: string | null;
}

export interface ExpedienteSemanalDTO {
  dias: ExpedienteDiaDTO[];
}

export interface ExpedienteDiaResponseDTO {
  diaSemana: number;
  nomeDia: string;
  trabalha: boolean;
  horarioInicio: string | null;
  horarioFim: string | null;
  pausaInicio: string | null;
  pausaFim: string | null;
  /** false quando o dia ainda usa o horário padrão do cadastro do barbeiro */
  personalizado: boolean;
}

export interface FeriadoDTO {
  data: string;
  descricao: string;
}

export interface FeriadoResponseDTO {
  id: number;
  data: string;
  descricao: string;
  /** Preenchido só na criação: agendamentos já marcados no dia (precisam ser avisados/remarcados). */
  agendamentosAtivosNoDia: number | null;
}

// ---------------------------------------------------------------------------
// Recuperação de senha
// ---------------------------------------------------------------------------

export interface EsqueciSenhaDTO {
  email: string;
}

export interface RedefinirSenhaDTO {
  token: string;
  novaSenha: string;
}

export interface LinkRedefinicaoResponseDTO {
  link: string;
  nomeUsuario: string;
  expiraEm: string;
}

// ---------------------------------------------------------------------------
// LGPD (Art. 18, II e V — Portabilidade e Acesso aos Dados do Titular)
// ---------------------------------------------------------------------------

/** Agendamento cancelado em cascata pela desativação de barbeiro/cliente (o Gestor avisa o cliente). */
export interface AgendamentoCanceladoResumo {
  agendamentoId: number;
  dataHora: string;
  barbeiroNome: string | null;
  clienteNome: string | null;
  clienteTelefone: string | null;
}

/** Resposta de DELETE /api/barbeiros/{id} e DELETE /api/clientes/{id} (200). */
export interface DesativacaoResultadoDTO {
  agendamentosCancelados: number;
  agendamentos: AgendamentoCanceladoResumo[];
}

/** Atendimento na visão do titular (sem comissão do barbeiro nem identificação de funcionário). */
export interface AtendimentoTitularDTO {
  dataHoraAtendimento: string;
  barbeiroNome: string;
  servicoNome: string;
  valorTabela: number | null;
  valorPago: number;
  formaPagamento: string | null;
  descontoFidelidadeAplicado: boolean;
}

export interface DadosTitularLgpdDTO {
  geradoEm: string;
  perfil: ClienteResponseDTO;
  fidelidade: FidelidadeClienteDTO;
  agendamentos: AgendamentoResponseDTO[];
  historicoAtendimentos: AtendimentoTitularDTO[];
}
