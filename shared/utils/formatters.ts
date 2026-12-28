import type { ApiProblemDetail, FormaPagamento, StatusAgendamento } from '../types/api';

const currencyFormatter = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
});

export function formatCurrencyBRL(value: number | null | undefined): string {
  const num = Number(value ?? 0);
  return currencyFormatter.format(Number.isFinite(num) ? num : 0);
}

/**
 * Converte YYYY-MM-DD ou ISO LocalDateTime em dd/mm/aaaa.
 */
export function formatDateBR(isoDateOrDateTime: string | null | undefined): string {
  if (!isoDateOrDateTime) return '--';
  const datePart = isoDateOrDateTime.split('T')[0];
  const [year, month, day] = datePart.split('-');
  if (year && month && day) {
    return `${day}/${month}/${year}`;
  }
  return isoDateOrDateTime;
}

/**
 * Extrai HH:mm de "HH:mm:ss" ou "YYYY-MM-DDTHH:mm:ss".
 */
export function formatTimeBR(isoTimeOrDateTime: string | null | undefined): string {
  if (!isoTimeOrDateTime) return '--:--';
  const timePart = isoTimeOrDateTime.includes('T')
    ? isoTimeOrDateTime.split('T')[1]
    : isoTimeOrDateTime;
  return timePart.slice(0, 5);
}

export function formatDateTimeBR(isoDateTime: string | null | undefined): string {
  if (!isoDateTime) return '--';
  return `${formatDateBR(isoDateTime)} às ${formatTimeBR(isoDateTime)}`;
}

const BARBER_TIME_ZONE = 'America/Sao_Paulo';

const isoDateBrasiliaFormatter = new Intl.DateTimeFormat('en-CA', {
  timeZone: BARBER_TIME_ZONE,
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

function formatDateIsoBrasilia(date: Date): string {
  try {
    const parts = isoDateBrasiliaFormatter.formatToParts(date);
    const y = parts.find((p) => p.type === 'year')?.value;
    const m = parts.find((p) => p.type === 'month')?.value;
    const d = parts.find((p) => p.type === 'day')?.value;
    if (y && m && d) {
      return `${y}-${m}-${d}`;
    }
  } catch {
    // Fallback local caso ambiente JS não possua dados ICU para America/Sao_Paulo
  }
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function getTodayIsoLocal(): string {
  return formatDateIsoBrasilia(new Date());
}

/** Janela máxima de autoagendamento do cliente (espelha app.agendamento.janela-maxima-dias no backend). */
export const JANELA_MAXIMA_AGENDAMENTO_DIAS = 45;

export function getIsoLocalDaysAhead(days: number): string {
  const [y, m, d] = getTodayIsoLocal().split('-').map(Number);
  const utc = new Date(Date.UTC(y, m - 1, d + days));
  const yy = utc.getUTCFullYear();
  const mm = String(utc.getUTCMonth() + 1).padStart(2, '0');
  const dd = String(utc.getUTCDate()).padStart(2, '0');
  return `${yy}-${mm}-${dd}`;
}

/**
 * Parâmetros da agenda operacional (barbeiro/gestor): pendentes (AGENDADO) de 7 dias atrás até
 * 60 dias à frente. O filtro roda no backend ANTES da paginação; sem ele, a página trazia os
 * agendamentos mais antigos do histórico e a agenda do dia aparecia vazia.
 */
export function buildAgendaOperacionalQuery(page: number, size: number, status: string | null = 'AGENDADO'): string {
  const params = new URLSearchParams({
    de: getIsoLocalDaysAhead(-7),
    ate: getIsoLocalDaysAhead(60),
    page: String(page),
    size: String(Math.min(100, size)),
  });
  if (status) params.set('status', status);
  return params.toString();
}

export function getTomorrowIsoLocal(): string {
  return getIsoLocalDaysAhead(1);
}

/**
 * Gera chave única para cabeçalho HTTP Idempotency-Key em mutações críticas (ex.: criação de agendamento).
 */
export function generateIdempotencyKey(): string {
  if (typeof globalThis.crypto !== 'undefined' && typeof globalThis.crypto.randomUUID === 'function') {
    return globalThis.crypto.randomUUID();
  }
  const rand = Math.random().toString(36).slice(2, 12);
  return `idemp-${Date.now().toString(36)}-${rand}`;
}

export function formatPhoneBR(raw: string | null | undefined): string {
  if (!raw) return '';
  const digits = raw.replace(/\D/g, '');
  if (digits.length === 11) {
    return `(${digits.slice(0, 2)}) ${digits.slice(2, 7)}-${digits.slice(7)}`;
  }
  if (digits.length === 10) {
    return `(${digits.slice(0, 2)}) ${digits.slice(2, 6)}-${digits.slice(6)}`;
  }
  return raw;
}

/** Link do WhatsApp para avisar o cliente de um agendamento cancelado pela barbearia. */
export function buildWhatsAppCancelamentoUrl(params: {
  telefone: string | null | undefined;
  clienteNome: string | null | undefined;
  barbeiroNome: string | null | undefined;
  dataHora: string;
}): string | null {
  const digits = (params.telefone ?? '').replace(/\D/g, '');
  if (digits.length < 10 || digits.length > 13) return null;
  const phoneWithDDI = digits.length >= 12 && digits.startsWith('55') ? digits : `55${digits}`;
  const saudacao = params.clienteNome ? `Olá, ${params.clienteNome}!` : 'Olá!';
  const comBarbeiro = params.barbeiroNome ? ` com ${params.barbeiroNome}` : '';
  const msg =
    `${saudacao} Aqui é da Tenório's Barbearia. Infelizmente precisamos cancelar seu horário` +
    `${comBarbeiro} em ${formatDateTimeBR(params.dataHora)}h.\n` +
    `Podemos remarcar com outro profissional? É só responder esta mensagem ou agendar pelo site.`;
  return `https://wa.me/${phoneWithDDI}?text=${encodeURIComponent(msg)}`;
}

export function buildWhatsAppReminderUrl(params: {
  telefone: string;
  clienteNome: string;
  servicoNome: string;
  barbeiroNome: string;
  dataHora: string;
}): string | null {
  const digits = params.telefone.replace(/\D/g, '');
  if (digits.length < 10 || digits.length > 13) return null;
  const phoneWithDDI = digits.length >= 12 && digits.startsWith('55') ? digits : `55${digits}`;
  const msg =
    `Olá, ${params.clienteNome}! Passando para confirmar seu agendamento na Tenório's Barbearia:\n` +
    `✂️ Serviço: ${params.servicoNome}\n` +
    `💈 Barbeiro: ${params.barbeiroNome}\n` +
    `📅 Data: ${formatDateTimeBR(params.dataHora)}h\n` +
    `Podemos confirmar sua presença?`;

  return `https://wa.me/${phoneWithDDI}?text=${encodeURIComponent(msg)}`;
}

export const FORMA_PAGAMENTO_LABEL: Record<FormaPagamento, string> = {
  PIX: 'Pix',
  DINHEIRO: 'Dinheiro',
  CARTAO_DEBITO: 'Cartão de Débito',
  CARTAO_CREDITO: 'Cartão de Crédito',
};

export const STATUS_AGENDAMENTO_LABEL: Record<StatusAgendamento, string> = {
  AGENDADO: 'Agendado',
  CONCLUIDO: 'Concluído',
  CANCELADO: 'Cancelado',
  NAO_COMPARECEU: 'Não compareceu',
};

const MAX_ERROR_MESSAGE_LENGTH = 300;

function sanitizeErrorText(value: unknown): string | null {
  if (typeof value !== 'string') return null;
  const trimmed = value.trim();
  if (!trimmed) return null;
  // Evita exibir payloads HTML/stack traces crus vindos de proxies intermediários
  if (trimmed.startsWith('<') || trimmed.includes('<!DOCTYPE')) return null;
  return trimmed.length > MAX_ERROR_MESSAGE_LENGTH
    ? `${trimmed.slice(0, MAX_ERROR_MESSAGE_LENGTH)}…`
    : trimmed;
}

/**
 * Extrai mensagem amigável de erro a partir do padrão RFC 7807 (Spring ProblemDetail).
 */
export function extractApiErrorMessage(payload: unknown, fallbackStatus?: number): string {
  if (fallbackStatus && fallbackStatus >= 500) {
    return 'Algo não funcionou como esperado. Tente novamente em instantes.';
  }
  if (payload && typeof payload === 'object') {
    const err = payload as ApiProblemDetail;
    if (err.errors && typeof err.errors === 'object') {
      const fieldMsgs = Object.values(err.errors)
        .map(sanitizeErrorText)
        .filter((m): m is string => Boolean(m));
      if (fieldMsgs.length > 0) return fieldMsgs.join(' • ');
    }
    const detail = sanitizeErrorText(err.detail);
    if (detail) return detail;
    const mensagem = sanitizeErrorText(err.mensagem);
    if (mensagem) return mensagem;
    const message = sanitizeErrorText(err.message);
    if (message) return message;
  }
  if (fallbackStatus === 401) return 'Sessão expirada ou credenciais inválidas. Entre novamente.';
  if (fallbackStatus === 403) return 'Você não tem permissão para realizar esta ação.';
  if (fallbackStatus === 404) return 'Registro não encontrado.';
  if (fallbackStatus === 413) return 'Os dados enviados excedem o tamanho máximo permitido.';
  if (fallbackStatus === 429) return 'Muitas requisições em pouco tempo. Aguarde um minuto e tente novamente.';
  return 'Não foi possível concluir a solicitação. Verifique sua conexão e tente novamente.';
}
