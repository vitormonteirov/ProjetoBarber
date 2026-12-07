'use client';

import React from 'react';
import { MessageCircle } from 'lucide-react';
import type { DesativacaoResultadoDTO } from '@shared/types/api';
import { buildWhatsAppCancelamentoUrl, formatDateTimeBR, formatPhoneBR } from '@shared/utils/formatters';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';

/**
 * Lista os agendamentos futuros cancelados em cascata por uma desativação (barbeiro ou cliente), com
 * link de WhatsApp para o Gestor avisar cada cliente. Fica aberta até o Gestor concluir: um toast some
 * em segundos e a barbearia não envia aviso automático.
 */
export function AvisoCancelamentosDialog({
  aberto,
  descricao,
  resultado,
  onClose,
}: {
  aberto: boolean;
  descricao: string;
  resultado: DesativacaoResultadoDTO | null;
  onClose: () => void;
}) {
  return (
    <Dialog open={aberto} onClose={onClose} title="Avise os clientes" description={descricao} maxWidthClass="max-w-xl">
      <ul className="mb-5 max-h-[50vh] space-y-2 overflow-y-auto" aria-label="Agendamentos cancelados">
        {(resultado?.agendamentos ?? []).map((a) => {
          const whatsapp = buildWhatsAppCancelamentoUrl({
            telefone: a.clienteTelefone,
            clienteNome: a.clienteNome,
            barbeiroNome: a.barbeiroNome,
            dataHora: a.dataHora,
          });
          return (
            <li
              key={a.agendamentoId}
              className="flex flex-wrap items-center justify-between gap-3 rounded-[12px] border border-slate-800 bg-[#141C2E] p-3"
            >
              <div className="min-w-0 text-sm">
                <p className="font-semibold text-slate-100">{a.clienteNome || 'Cliente sem nome'}</p>
                <p className="text-xs text-slate-300">
                  {formatDateTimeBR(a.dataHora)}
                  {a.barbeiroNome ? ` • com ${a.barbeiroNome}` : ''}
                  {a.clienteTelefone ? ` • ${formatPhoneBR(a.clienteTelefone)}` : ' • sem telefone'}
                </p>
              </div>
              {whatsapp ? (
                <a
                  href={whatsapp}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex min-h-[40px] items-center gap-2 rounded-[10px] bg-emerald-700 px-3 text-sm font-semibold text-white hover:bg-emerald-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
                >
                  <MessageCircle className="h-4 w-4" aria-hidden="true" />
                  Avisar no WhatsApp
                </a>
              ) : (
                <span className="text-xs text-amber-300">Sem WhatsApp válido</span>
              )}
            </li>
          );
        })}
      </ul>
      <div className="flex justify-end">
        <Button variant="secondary" onClick={onClose}>
          Concluir
        </Button>
      </div>
    </Dialog>
  );
}
