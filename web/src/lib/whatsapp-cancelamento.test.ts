import { describe, expect, it } from 'vitest';
import { buildWhatsAppCancelamentoUrl } from '@shared/utils/formatters';

describe('buildWhatsAppCancelamentoUrl', () => {
  it('monta link wa.me com DDI 55 e mensagem de cancelamento', () => {
    const url = buildWhatsAppCancelamentoUrl({
      telefone: '(81) 99999-0000',
      clienteNome: 'João',
      barbeiroNome: 'Carlos',
      dataHora: '2026-06-20T15:00:00',
    });
    expect(url).not.toBeNull();
    expect(url!.startsWith('https://wa.me/5581999990000?text=')).toBe(true);
    const msg = decodeURIComponent(url!.split('text=')[1]);
    expect(msg).toContain('João');
    expect(msg).toContain('Carlos');
    expect(msg).toContain('cancelar');
  });

  it('retorna null sem telefone válido (cliente avulso sem WhatsApp)', () => {
    expect(
      buildWhatsAppCancelamentoUrl({ telefone: null, clienteNome: 'Pedro', barbeiroNome: null, dataHora: '2026-06-20T15:00:00' }),
    ).toBeNull();
    expect(
      buildWhatsAppCancelamentoUrl({ telefone: '123', clienteNome: 'Pedro', barbeiroNome: null, dataHora: '2026-06-20T15:00:00' }),
    ).toBeNull();
  });
});
