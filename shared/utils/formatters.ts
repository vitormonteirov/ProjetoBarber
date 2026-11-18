import type { ApiProblemDetail, FormaPagamento, StatusAgendamento } from '../types/api';

const currencyFormatter = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
});

export function formatCurrencyBRL(value: number | null | undefined): string {
  return currencyFormatter.format(Number(value ?? 0));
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

export function getTodayIsoLocal(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function getTomorrowIsoLocal(): string {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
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

export function buildWhatsAppReminderUrl(params: {
  telefone: string;
  clienteNome: string;
  servicoNome: string;
  barbeiroNome: string;
  dataHora: string;
}): string | null {
  const digits = params.telefone.replace(/\D/g, '');
  if (!digits) return null;
  const phoneWithDDI = digits.startsWith('55') ? digits : `55${digits}`;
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

/**
 * Extrai mensagem amigável de erro a partir do padrão RFC 7807 (Spring ProblemDetail).
 */
export function extractApiErrorMessage(payload: unknown, fallbackStatus?: number): string {
  if (payload && typeof payload === 'object') {
    const err = payload as ApiProblemDetail;
    if (err.errors && typeof err.errors === 'object') {
      const fieldMsgs = Object.values(err.errors).filter(Boolean);
      if (fieldMsgs.length > 0) return fieldMsgs.join(' • ');
    }
    if (err.detail) return err.detail;
    if (err.mensagem) return err.mensagem;
    if (err.message) return err.message;
  }
  if (fallbackStatus === 401) return 'Sessão expirada ou credenciais inválidas. Entre novamente.';
  if (fallbackStatus === 403) return 'Você não tem permissão para realizar esta ação.';
  if (fallbackStatus === 404) return 'Registro não encontrado.';
  if (fallbackStatus && fallbackStatus >= 500) {
    return 'Servidor instável no momento. Tente novamente em instantes.';
  }
  return 'Não foi possível concluir a solicitação. Verifique sua conexão e tente novamente.';
}
