'use client';

import React, { useState } from 'react';
import { useRouter } from 'next/navigation';
import { useMutation } from '@tanstack/react-query';
import { Trash2 } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { useToast } from '@/components/ui/Toast';
import { useAuth } from '@/features/auth/auth-context';

/**
 * Autoexclusão de conta do cliente (LGPD art. 18, VI / exigência App Store e Google Play).
 * Exige a senha atual; o backend anonimiza os dados, cancela horários futuros e revoga as sessões.
 */
export function ExcluirContaSection() {
  const router = useRouter();
  const { showToast } = useToast();
  const { excluirConta } = useAuth();
  const [open, setOpen] = useState(false);
  const [senha, setSenha] = useState('');

  const fechar = () => {
    setOpen(false);
    setSenha('');
  };

  const excluirMutation = useMutation({
    mutationFn: (senhaAtual: string) => excluirConta(senhaAtual),
    onSuccess: () => {
      setSenha('');
      setOpen(false);
      showToast('Sua conta foi excluída e seus dados pessoais foram anonimizados.');
      router.replace('/');
    },
    onError: (err) => {
      showToast(err instanceof Error ? err.message : 'Não foi possível excluir a conta.', 'error');
    },
  });

  return (
    <section
      aria-label="Excluir conta"
      className="mt-10 rounded-[16px] border border-red-500/30 bg-[#0E131F] p-5"
    >
      <h2 className="text-base font-bold text-slate-50">Excluir minha conta</h2>
      <p className="mt-1 text-sm text-slate-300">
        Seus dados pessoais (nome, e-mail e telefone) serão removidos de forma definitiva e seus
        próximos horários serão cancelados. Esta ação não pode ser desfeita.
      </p>
      <Button
        variant="ghost"
        className="mt-4 border-red-500/40 text-red-300 hover:bg-red-500/10"
        onClick={() => setOpen(true)}
      >
        <Trash2 className="h-4 w-4" aria-hidden="true" />
        Excluir minha conta
      </Button>

      <Dialog
        open={open}
        onClose={fechar}
        title="Excluir conta definitivamente"
        description="Confirme sua senha para continuar. Seu cartão fidelidade e seu histórico deixarão de estar vinculados a você."
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!senha) return;
            excluirMutation.mutate(senha);
          }}
        >
          <label htmlFor="excluir-conta-senha" className="mb-1.5 block text-sm font-semibold text-slate-200">
            Senha atual
          </label>
          <input
            id="excluir-conta-senha"
            type="password"
            required
            maxLength={72}
            autoComplete="current-password"
            value={senha}
            onChange={(e) => setSenha(e.target.value)}
            className="min-h-[44px] w-full rounded-[10px] border border-slate-700 bg-[#141C2E] px-4 py-2.5 text-base text-slate-100 placeholder:text-slate-400 focus:border-sky-400 focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-400"
          />

          <div className="mt-5 flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button type="button" variant="ghost" onClick={fechar}>
              Voltar
            </Button>
            <Button
              type="submit"
              variant="danger"
              loading={excluirMutation.isPending}
              disabled={!senha}
            >
              Excluir definitivamente
            </Button>
          </div>
        </form>
      </Dialog>
    </section>
  );
}
