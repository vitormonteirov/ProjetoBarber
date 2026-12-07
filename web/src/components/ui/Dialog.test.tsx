import React, { useState } from 'react';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Dialog } from './Dialog';

/** Reproduz o uso real: onClose inline (nova função a cada render) e estado atualizado a cada tecla. */
function ModalComFormulario({ onClose = () => {} }: { onClose?: () => void }) {
  const [nota, setNota] = useState('');
  const [valor, setValor] = useState('');
  return (
    <>
      <button type="button">fora do modal</button>
      <Dialog open title="Concluir atendimento" onClose={() => onClose()}>
        <input aria-label="Valor pago" value={valor} onChange={(e) => setValor(e.target.value)} />
        <input aria-label="Nota" value={nota} onChange={(e) => setNota(e.target.value)} />
        <button type="button">Confirmar</button>
      </Dialog>
    </>
  );
}

async function aguardarFocoInicial() {
  await act(async () => {
    await new Promise((r) => setTimeout(r, 20));
  });
}

describe('Dialog', () => {
  afterEach(() => {
    cleanup();
    document.body.style.overflow = '';
  });

  it('não devolve o foco ao primeiro campo enquanto o usuário digita (onClose inline)', async () => {
    render(<ModalComFormulario />);
    await aguardarFocoInicial();

    const nota = screen.getByLabelText('Nota');
    nota.focus();
    for (const letra of 'remarcado') {
      fireEvent.change(nota, { target: { value: (nota as HTMLInputElement).value + letra } });
    }
    await aguardarFocoInicial();

    expect(document.activeElement).toBe(nota);
    expect((nota as HTMLInputElement).value).toBe('remarcado');
  });

  it('prende o foco dentro do modal com Tab / Shift+Tab', async () => {
    render(<ModalComFormulario />);
    await aguardarFocoInicial();

    const confirmar = screen.getByRole('button', { name: 'Confirmar' });
    confirmar.focus();
    fireEvent.keyDown(document, { key: 'Tab' });
    expect(screen.getByRole('dialog').contains(document.activeElement)).toBe(true);
    expect(document.activeElement).not.toBe(screen.getByRole('button', { name: 'fora do modal' }));

    const fechar = screen.getByRole('button', { name: 'Fechar janela' });
    fechar.focus();
    fireEvent.keyDown(document, { key: 'Tab', shiftKey: true });
    expect(document.activeElement).toBe(confirmar);
  });

  it('fecha com Escape usando o onClose mais recente e trava o scroll do fundo', async () => {
    const onClose = vi.fn();
    render(<ModalComFormulario onClose={onClose} />);
    await aguardarFocoInicial();

    expect(document.body.style.overflow).toBe('hidden');
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);
  });
});
