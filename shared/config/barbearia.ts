/**
 * Dados públicos da barbearia (endereço, contato e horário de funcionamento).
 * Fonte única para a vitrine do site (web/) e do app (mobile/).
 *
 * ⚠️ O horário abaixo é apenas informativo. A agenda online segue o expediente de cada barbeiro
 * e os feriados configurados no Painel do Gestor (aba "Horários e Feriados") — mantenha os dois iguais.
 */

export const BARBEARIA = {
  nome: "Tenório's Barbearia",
  endereco: {
    logradouro: 'Avenida Claudio José Gueiros Leite, 821',
    complemento: 'Térreo - Loja 4',
    bairro: 'Janga',
    cidade: 'Paulista',
    uf: 'PE',
    /** Exibido somente quando preenchido. */
    cep: '53435-000' as string | null,
  },
  /** Somente dígitos, com DDI 55. */
  telefone: '5581984418865',
  horarios: [
    { dias: 'Segunda a sexta', horario: '09:00 às 19:00' },
    { dias: 'Sábado', horario: '09:00 às 18:00' },
    { dias: 'Domingo', horario: 'Fechado' },
  ],
} as const;

/** "Avenida ..., 821 · Térreo - Loja 4" */
export function enderecoLinha1(): string {
  const { logradouro, complemento } = BARBEARIA.endereco;
  return complemento ? `${logradouro} · ${complemento}` : logradouro;
}

/** "Janga, Paulista - PE" (+ CEP quando houver) */
export function enderecoLinha2(): string {
  const { bairro, cidade, uf, cep } = BARBEARIA.endereco;
  const base = `${bairro}, ${cidade} - ${uf}`;
  return cep ? `${base}, ${cep}` : base;
}

export function enderecoCompleto(): string {
  return `${enderecoLinha1()}, ${enderecoLinha2()}`;
}

/** "+55 (81) 98441-8865" */
export function telefoneFormatado(): string {
  const d = BARBEARIA.telefone;
  return `+${d.slice(0, 2)} (${d.slice(2, 4)}) ${d.slice(4, 9)}-${d.slice(9)}`;
}

export function whatsappUrl(mensagem = "Olá! Vim pelo site da Tenório's Barbearia."): string {
  return `https://wa.me/${BARBEARIA.telefone}?text=${encodeURIComponent(mensagem)}`;
}

export function telefoneUrl(): string {
  return `tel:+${BARBEARIA.telefone}`;
}

export function mapaUrl(): string {
  const { logradouro, bairro, cidade, uf } = BARBEARIA.endereco;
  const query = `${BARBEARIA.nome}, ${logradouro}, ${bairro}, ${cidade} - ${uf}`;
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(query)}`;
}
