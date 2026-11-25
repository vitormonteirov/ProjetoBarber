/**
 * Dados do controlador exibidos na Política de Privacidade (LGPD art. 9º, III e art. 41).
 *
 * ⚠️ Antes de publicar: preencha razão social e CNPJ reais e confirme que a caixa de e-mail de
 * privacidade existe e é monitorada (pedidos de titulares devem ser respondidos em até 15 dias).
 * Campos `null` simplesmente não são exibidos na página.
 */
export const LEGAL = {
  nomeFantasia: "Tenório's Barbearia",
  razaoSocial: null as string | null,
  cnpj: null as string | null,
  emailPrivacidade: 'privacidade@tenoriosbarber.com.br',
  /** Data da última revisão do texto da política (exibida no topo). */
  ultimaAtualizacao: '25 de novembro de 2026',
} as const;
