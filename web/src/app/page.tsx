'use client';

import React from 'react';
import Image from 'next/image';
import Link from 'next/link';
import { useQuery } from '@tanstack/react-query';
import { ArrowRight, Clock, MapPin, MessageCircle, Phone, Scissors, Sparkles } from 'lucide-react';
import { formatCurrencyBRL } from '@shared/utils/formatters';
import {
  BARBEARIA,
  enderecoLinha1,
  enderecoLinha2,
  mapaUrl,
  telefoneFormatado,
  telefoneUrl,
  whatsappUrl,
} from '@shared/config/barbearia';
import { catalogoApi } from '@/lib/api/endpoints';
import { EmptyState, ErrorState, LoadingCards } from '@/components/ui/StateFeedback';

export default function HomePage() {
  const servicosQuery = useQuery({
    queryKey: ['catalogo', 'servicos'],
    queryFn: () => catalogoApi.listarServicos(true, 50),
  });

  const barbeirosQuery = useQuery({
    queryKey: ['catalogo', 'barbeiros'],
    queryFn: () => catalogoApi.listarBarbeiros(true, 50),
  });

  return (
    <div>
      {/* HERO MOBILE-FIRST */}
      <section className="border-b border-slate-800 bg-[radial-gradient(ellipse_at_top,rgba(37,99,235,0.18),transparent_65%)] px-4 py-10 text-center sm:py-14">
        <div className="mx-auto max-w-4xl">
          <div className="mx-auto mb-7 max-w-2xl overflow-hidden rounded-[20px] border border-sky-400/20 bg-[#050A14] shadow-[0_24px_60px_-20px_rgba(37,99,235,0.35)]">
            <Image
              src="/hero-tenorios.webp"
              alt="Tenório's Barbearia"
              width={1372}
              height={736}
              priority
              sizes="(max-width: 768px) 100vw, 672px"
              className="h-auto w-full object-cover"
            />
          </div>

          <div className="mb-4 inline-flex items-center gap-2 rounded-full border border-sky-400/30 bg-blue-600/15 px-3.5 py-1.5 text-xs font-semibold text-sky-300">
            <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Tradição &amp; Agendamento Rápido</span>
          </div>

          <h1 className="text-3xl font-extrabold tracking-tight text-slate-50 sm:text-5xl sm:leading-tight">
            Corte preciso, sem fila e{' '}
            <span className="text-sky-400">sem complicação.</span>
          </h1>

          <p className="mx-auto mt-4 max-w-xl text-base text-slate-300">
            Escolha o serviço, o barbeiro e o horário livre em menos de um minuto. Pagamento no local após o atendimento.
          </p>

          <div className="mt-7 flex flex-col items-center justify-center gap-3 sm:flex-row">
            <Link
              href="/agendar"
              className="inline-flex min-h-[48px] w-full items-center justify-center gap-2 rounded-[12px] bg-blue-600 px-7 text-base font-bold text-white shadow-lg shadow-blue-600/25 transition-colors hover:bg-blue-700 sm:w-auto"
            >
              <span>Agende seu horário</span>
              <ArrowRight className="h-5 w-5" aria-hidden="true" />
            </Link>
            <a
              href="#servicos"
              className="inline-flex min-h-[48px] w-full items-center justify-center rounded-[12px] border border-slate-700 bg-[#141C2E] px-6 text-base font-semibold text-slate-100 transition-colors hover:border-sky-400 sm:w-auto"
            >
              Ver Serviços e Preços
            </a>
          </div>
        </div>
      </section>

      {/* CATÁLOGO DE SERVIÇOS */}
      <section id="servicos" className="mx-auto max-w-[1200px] px-4 py-12 sm:px-6">
        <div className="mb-7">
          <p className="text-xs font-bold uppercase tracking-widest text-sky-400">
            Menu de Cuidados
          </p>
          <h2 className="mt-1 text-2xl font-extrabold text-slate-50 sm:text-3xl">
            Serviços Disponíveis
          </h2>
        </div>

        {servicosQuery.isLoading && <LoadingCards count={3} />}

        {servicosQuery.isError && (
          <ErrorState
            message={
              servicosQuery.error instanceof Error
                ? servicosQuery.error.message
                : 'Erro ao buscar serviços.'
            }
            onRetry={() => servicosQuery.refetch()}
          />
        )}

        {servicosQuery.isSuccess && servicosQuery.data.length === 0 && (
          <EmptyState
            title="Nenhum serviço ativo no momento"
            description="A barbearia ainda está atualizando o catálogo de serviços."
          />
        )}

        {servicosQuery.isSuccess && servicosQuery.data.length > 0 && (
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {servicosQuery.data.map((servico) => (
              <article
                key={servico.id}
                className="flex flex-col justify-between rounded-[14px] border border-slate-800 bg-[#0E131F] p-5 transition-colors hover:border-sky-400/50"
              >
                <div>
                  <div className="mb-3 flex items-center justify-between gap-2">
                    <span className="inline-flex items-center gap-1.5 rounded-full bg-blue-600/15 px-3 py-1 text-xs font-semibold text-sky-300">
                      <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                      {servico.duracaoMinutos} min
                    </span>
                    <span className="text-xl font-extrabold text-sky-400">
                      {formatCurrencyBRL(servico.preco)}
                    </span>
                  </div>
                  <h3 className="text-lg font-bold text-slate-100">{servico.nome}</h3>
                  <p className="mt-1.5 text-sm text-slate-300">
                    {servico.descricao || 'Atendimento personalizado com acabamento de alta precisão.'}
                  </p>
                </div>

                <div className="mt-5 border-t border-slate-800 pt-4">
                  <Link
                    href={`/agendar?servicoId=${servico.id}`}
                    className="inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-700"
                  >
                    <span>Agendar este serviço</span>
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </Link>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      {/* BARBEIROS */}
      <section id="barbeiros" className="border-t border-slate-800 bg-[#06080C] px-4 py-12 sm:px-6">
        <div className="mx-auto max-w-[1200px]">
          <div className="mb-7">
            <p className="text-xs font-bold uppercase tracking-widest text-sky-400">
              Equipe
            </p>
            <h2 className="mt-1 text-2xl font-extrabold text-slate-50 sm:text-3xl">
              Nossos Barbeiros
            </h2>
          </div>

          {barbeirosQuery.isLoading && <LoadingCards count={3} />}

          {barbeirosQuery.isError && (
            <ErrorState
              message={
                barbeirosQuery.error instanceof Error
                  ? barbeirosQuery.error.message
                  : 'Erro ao carregar profissionais.'
              }
              onRetry={() => barbeirosQuery.refetch()}
            />
          )}

          {barbeirosQuery.isSuccess && barbeirosQuery.data.length === 0 && (
            <EmptyState
              title="Nenhum barbeiro ativo encontrado"
              description="Cadastre ou ative profissionais no Painel do Gestor."
            />
          )}

          {barbeirosQuery.isSuccess && barbeirosQuery.data.length > 0 && (
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {barbeirosQuery.data.map((barbeiro) => {
                const iniciais = barbeiro.nome
                  .split(' ')
                  .filter(Boolean)
                  .slice(0, 2)
                  .map((p) => p[0]?.toUpperCase() ?? '')
                  .join('');
                const primeiroNome = barbeiro.nome.split(' ')[0];

                return (
                  <article
                    key={barbeiro.id}
                    className="flex flex-col justify-between rounded-[14px] border border-slate-800 bg-[#0E131F] p-5"
                  >
                    <div>
                      <div className="mb-4 flex items-center gap-3.5">
                        <div
                          className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full border border-sky-400/60 bg-blue-600/20 text-base font-extrabold text-sky-200"
                          aria-hidden="true"
                        >
                          {iniciais || <Scissors className="h-5 w-5" />}
                        </div>
                        <div>
                          <h3 className="text-lg font-bold text-slate-100">{barbeiro.nome}</h3>
                          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-400">
                            <span className="h-2 w-2 rounded-full bg-emerald-400" aria-hidden="true" />
                            Disponível para agendamento
                          </span>
                        </div>
                      </div>
                    </div>

                    <div className="mt-2 border-t border-slate-800 pt-4">
                      <Link
                        href={`/agendar?barbeiroId=${barbeiro.id}`}
                        className="inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] border border-slate-700 bg-[#141C2E] px-4 text-sm font-semibold text-slate-100 hover:border-sky-400"
                      >
                        <span>Agendar com {primeiroNome}</span>
                        <ArrowRight className="h-4 w-4" aria-hidden="true" />
                      </Link>
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </div>
      </section>

      {/* LOCALIZAÇÃO, HORÁRIO E CONTATO */}
      <section id="contato" className="border-t border-slate-800 px-4 py-12 sm:px-6">
        <div className="mx-auto max-w-[1200px]">
          <div className="mb-7">
            <p className="text-xs font-bold uppercase tracking-widest text-sky-400">
              Visite-nos
            </p>
            <h2 className="mt-1 text-2xl font-extrabold text-slate-50 sm:text-3xl">
              Onde Estamos
            </h2>
          </div>

          <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
            <article className="flex flex-col rounded-[14px] border border-slate-800 bg-[#0E131F] p-5">
              <div className="mb-3 flex items-center gap-2 text-sky-400">
                <MapPin className="h-5 w-5" aria-hidden="true" />
                <h3 className="text-lg font-bold text-slate-100">Endereço</h3>
              </div>
              <address className="flex-1 text-sm not-italic leading-relaxed text-slate-300">
                {enderecoLinha1()}
                <br />
                {enderecoLinha2()}
              </address>
              <a
                href={mapaUrl()}
                target="_blank"
                rel="noopener noreferrer"
                className="mt-5 inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] border border-slate-700 bg-[#141C2E] px-4 text-sm font-semibold text-slate-100 hover:border-sky-400"
              >
                <span>Ver no mapa</span>
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </a>
            </article>

            <article className="rounded-[14px] border border-slate-800 bg-[#0E131F] p-5">
              <div className="mb-3 flex items-center gap-2 text-sky-400">
                <Clock className="h-5 w-5" aria-hidden="true" />
                <h3 className="text-lg font-bold text-slate-100">Horário de Funcionamento</h3>
              </div>
              <dl className="divide-y divide-slate-800 text-sm">
                {BARBEARIA.horarios.map((h) => (
                  <div key={h.dias} className="flex items-center justify-between gap-4 py-2.5">
                    <dt className="text-slate-300">{h.dias}</dt>
                    <dd
                      className={
                        h.horario === 'Fechado'
                          ? 'font-semibold text-slate-400'
                          : 'font-semibold text-slate-100'
                      }
                    >
                      {h.horario}
                    </dd>
                  </div>
                ))}
              </dl>
            </article>

            <article className="flex flex-col rounded-[14px] border border-slate-800 bg-[#0E131F] p-5">
              <div className="mb-3 flex items-center gap-2 text-sky-400">
                <Phone className="h-5 w-5" aria-hidden="true" />
                <h3 className="text-lg font-bold text-slate-100">Contato</h3>
              </div>
              <p className="flex-1 text-sm text-slate-300">
                Dúvidas ou atendimento pelo WhatsApp:
                <br />
                <a href={telefoneUrl()} className="font-semibold text-slate-100 hover:text-sky-400">
                  {telefoneFormatado()}
                </a>
              </p>
              <a
                href={whatsappUrl()}
                target="_blank"
                rel="noopener noreferrer"
                className="mt-5 inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-[10px] bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-700"
              >
                <MessageCircle className="h-4 w-4" aria-hidden="true" />
                <span>Chamar no WhatsApp</span>
              </a>
            </article>
          </div>
        </div>
      </section>
    </div>
  );
}
