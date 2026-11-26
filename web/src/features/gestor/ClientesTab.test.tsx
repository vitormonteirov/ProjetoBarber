import React from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { ClienteResponseDTO, PageResponse } from '@shared/types/api';
import { ToastProvider } from '@/components/ui/Toast';
import { gestorApi } from '@/lib/api/endpoints';
import { ClientesTab } from './ClientesTab';

function pagina(content: ClienteResponseDTO[]): PageResponse<ClienteResponseDTO> {
  return { content, page: { size: 20, number: 0, totalElements: content.length, totalPages: 1 } };
}

function renderTab() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ClientesTab />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

const JOAO: ClienteResponseDTO = { id: 9, nome: 'João Silva', telefone: '81999990000', email: 'joao@ex.com', ativo: true };
const ANA: ClienteResponseDTO = { id: 10, nome: 'Ana Inativa', telefone: '81988887777', email: 'ana@ex.com', ativo: false };

describe('ClientesTab', () => {
  afterEach(() => {
    cleanup();
    document.body.style.overflow = '';
  });

  it('lista clientes e só oferece "Desativar" para quem está ativo', async () => {
    vi.spyOn(gestorApi, 'listarClientesPagina').mockResolvedValue(pagina([JOAO, ANA]));
    renderTab();

    expect(await screen.findByText('João Silva')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Desativar cliente João Silva' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Desativar cliente Ana Inativa' })).toBeNull();
    expect(screen.getByText('Desativado')).toBeTruthy();
  });

  it('desativa após confirmação e mostra a lista de agendamentos cancelados com WhatsApp', async () => {
    vi.spyOn(gestorApi, 'listarClientesPagina').mockResolvedValue(pagina([JOAO]));
    const desativar = vi.spyOn(gestorApi, 'desativarCliente').mockResolvedValue({
      agendamentosCancelados: 1,
      agendamentos: [
        {
          agendamentoId: 1,
          dataHora: '2026-06-20T15:00:00',
          barbeiroNome: 'Carlos',
          clienteNome: 'João Silva',
          clienteTelefone: '81999990000',
        },
      ],
    });
    renderTab();

    fireEvent.click(await screen.findByRole('button', { name: 'Desativar cliente João Silva' }));
    const confirmacao = await screen.findByRole('dialog');
    expect(within(confirmacao).getByText(/reativá-lo depois/)).toBeTruthy();
    fireEvent.click(within(confirmacao).getByRole('button', { name: 'Sim, Desativar' }));

    await waitFor(() => expect(desativar).toHaveBeenCalledWith(9));
    const aviso = await screen.findByRole('dialog', { name: 'Avise os clientes' });
    const link = within(aviso).getByRole('link', { name: /Avisar no WhatsApp/ });
    expect(link.getAttribute('href')).toContain('https://wa.me/5581999990000');
  });

  it('reativa cliente desativado após confirmação', async () => {
    vi.spyOn(gestorApi, 'listarClientesPagina').mockResolvedValue(pagina([ANA]));
    const reativar = vi.spyOn(gestorApi, 'reativarCliente').mockResolvedValue({ ...ANA, ativo: true });
    renderTab();

    fireEvent.click(await screen.findByRole('button', { name: 'Reativar cliente Ana Inativa' }));
    const confirmacao = await screen.findByRole('dialog', { name: 'Reativar cliente' });
    expect(within(confirmacao).getByText(/não são restaurados/)).toBeTruthy();
    fireEvent.click(within(confirmacao).getByRole('button', { name: 'Sim, Reativar' }));

    await waitFor(() => expect(reativar).toHaveBeenCalledWith(10));
    expect(await screen.findByText(/Ana Inativa foi reativado/)).toBeTruthy();
  });

  it('não oferece reativar para cadastro excluído pelo próprio cliente (LGPD)', async () => {
    const anonimizado = { id: 11, nome: 'Cliente removido', telefone: '', email: null, ativo: false } as unknown as ClienteResponseDTO;
    vi.spyOn(gestorApi, 'listarClientesPagina').mockResolvedValue(pagina([anonimizado]));
    renderTab();

    expect(await screen.findByText('Excluído pelo cliente (LGPD)')).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Reativar cliente/ })).toBeNull();
  });

  it('busca no servidor só a partir de 2 caracteres', async () => {
    const listar = vi.spyOn(gestorApi, 'listarClientesPagina').mockResolvedValue(pagina([JOAO]));
    renderTab();
    await screen.findByText('João Silva');

    fireEvent.change(screen.getByLabelText('Buscar clientes por nome, e-mail ou telefone'), {
      target: { value: 'jo' },
    });
    await waitFor(() =>
      expect(listar).toHaveBeenLastCalledWith(expect.objectContaining({ termo: 'jo', apenasAtivos: true, page: 0 })),
    );
  });
});
