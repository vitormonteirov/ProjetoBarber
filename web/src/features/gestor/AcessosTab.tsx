'use client';

import React, { useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import { Copy, KeyRound, MessageCircle } from 'lucide-react';
import type { LinkRedefinicaoResponseDTO } from '@shared/types/api';
import { formatDateTimeBR } from '@shared/utils/formatters';
import { gestorApi } from '@/lib/api/endpoints';
import { Button } from '@/components/ui/Button';
import { useToast } from '@/components/ui/Toast';

/**
 * Gera um link de redefinição de senha para um cliente ou barbeiro que esqueceu a senha.
 * O Gestor envia o link pelo WhatsApp; ele vale por 24 h e só pode ser usado uma vez.
 * O Gestor nunca vê nem define a senha do usuário.
 */
export function AcessosTab() {
  const { showToast } = useToast();
  const [email, setEmail] = useState('');
  const [resultado, setResultado] = useState<LinkRedefinicaoResponseDTO | null>(null);

  const gerarMutation = useMutation({
    mutationFn: () => gestorApi.gerarLinkRedefinicaoSenha(email.trim()),
    onSuccess: (res) => {
      setResultado(res);
      showToast('Link gerado. Envie para o usuário pelo WhatsApp.');
    },
    onError: (err) => {
      setResultado(null);
      showToast(err instanceof Error ? err.message : 'Erro ao gerar link.', 'error');
    },
  });

  async function copiar() {
    if (!resultado) return;
    try {
      await navigator.clipboard.writeText(resultado.link);
      showToast('Link copiado!');
    } catch {
      showToast('Não foi possível copiar. Selecione o link e copie manualmente.', 'error');
    }
  }

  const mensagemWhatsApp = resultado
    ? `Olá, ${resultado.nomeUsuario}! Para criar uma nova senha na Tenório's Barbearia, acesse: ${resultado.link} (válido até ${formatDateTimeBR(resultado.expiraEm)}, uso único).`
    : '';

  return (
    <section className="max-w-2xl rounded-[16px] border border-slate-800 bg-[#0E131F] p-5">
      <h2 className="flex items-center gap-2 text-lg font-bold text-slate-50">
        <KeyRound className="h-5 w-5 text-sky-400" aria-hidden="true" />
        Redefinição de senha
      </h2>
      <p className="mt-1 mb-4 text-xs leading-relaxed text-slate-300">
        Para clientes ou barbeiros que esqueceram a senha e não receberam o e-mail. Gere um link e envie
        pelo WhatsApp: ele vale por 24 horas, funciona uma única vez e encerra as sessões abertas da conta.
        Você não vê nem define a senha da pessoa.
      </p>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          gerarMutation.mutate();
        }}
        className="flex flex-col gap-3 sm:flex-row sm:items-end"
      >
        <div className="flex-1">
          <label htmlFor="acesso-email" className="mb-1.5 block text-sm font-semibold text-slate-200">
            E-mail da conta
          </label>
          <input
            id="acesso-email"
            type="email"
            required
            autoComplete="off"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="cliente@email.com"
            className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-3 text-sm text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
          />
        </div>
        <Button type="submit" loading={gerarMutation.isPending}>
          Gerar link
        </Button>
      </form>

      {resultado && (
        <div className="mt-5 rounded-[12px] border border-sky-500/30 bg-sky-500/5 p-4" role="status">
          <p className="text-sm text-slate-200">
            Link para <strong>{resultado.nomeUsuario}</strong>, válido até {formatDateTimeBR(resultado.expiraEm)}:
          </p>
          <p className="mt-2 break-all rounded-[8px] bg-[#080A0F] p-2 font-mono text-xs text-slate-100">
            {resultado.link}
          </p>
          <div className="mt-3 flex flex-wrap gap-2">
            <Button variant="secondary" onClick={copiar}>
              <Copy className="h-4 w-4" aria-hidden="true" />
              Copiar link
            </Button>
            <a
              href={`https://wa.me/?text=${encodeURIComponent(mensagemWhatsApp)}`}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex min-h-[44px] items-center gap-2 rounded-[10px] border border-emerald-500/40 bg-emerald-700 px-4 text-sm font-semibold text-white hover:bg-emerald-800"
            >
              <MessageCircle className="h-4 w-4" aria-hidden="true" />
              Enviar pelo WhatsApp
            </a>
          </div>
        </div>
      )}
    </section>
  );
}
