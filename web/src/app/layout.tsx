import type { Metadata } from 'next';
import localFont from 'next/font/local';
import Image from 'next/image';
import { Providers } from './providers';
import Link from 'next/link';
import { Navbar } from '@/components/ui/Navbar';
import { LEGAL } from '@/lib/legal';
import { enderecoCompleto, telefoneFormatado, whatsappUrl } from '@shared/config/barbearia';
import './globals.css';

// Fonte versionada no projeto (subconjunto latin, variável): com next/font/google o build baixava o
// arquivo do Google e falhava quando a resposta vinha inválida.
const jakarta = localFont({
  src: './fonts/PlusJakartaSans-latin.woff2',
  weight: '200 800',
  variable: '--font-jakarta',
  display: 'swap',
});

// Renderização dinâmica obrigatória: a CSP com nonce (src/middleware.ts) exige que o HTML seja gerado
// por requisição para o Next.js aplicar o nonce aos scripts. Páginas estáticas do build ficariam sem
// nonce e seriam bloqueadas pelo navegador.
export const dynamic = 'force-dynamic';

export const metadata: Metadata = {
  title: "Tenório's Barbearia | Agendamento e Gestão",
  description:
    'Barbearia no Janga, Paulista - PE. Agende seu corte ou barba online em poucos cliques. Seg a sex 09h às 19h, sáb 09h às 18h.',
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="pt-BR" className={jakarta.variable}>
      <body className="min-h-screen flex flex-col bg-[#080A0F] text-slate-50">
        <a
          href="#conteudo-principal"
          className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-[100] focus:rounded-[10px] focus:bg-blue-600 focus:px-4 focus:py-2 focus:text-sm focus:font-semibold focus:text-white focus:outline-none focus:ring-2 focus:ring-sky-400"
        >
          Pular para o conteúdo principal
        </a>
        <Providers>
          <Navbar />
          <main id="conteudo-principal" tabIndex={-1} className="flex-1 focus:outline-none">
            {children}
          </main>
          <footer className="border-t border-slate-800 bg-[#080A0F] py-6 text-center text-xs text-slate-400">
            <div className="mx-auto flex max-w-[1200px] flex-col items-center gap-2.5 px-4">
              <Link href="/" aria-label="Tenório's Barbearia — Página inicial">
                <Image
                  src="/logo-tenorios.png"
                  alt="Tenório's Barbearia"
                  width={120}
                  height={50}
                  className="h-10 w-auto"
                />
              </Link>
              <span className="text-slate-300">
                {enderecoCompleto()}
                {' · '}
                <a href={whatsappUrl()} target="_blank" rel="noopener noreferrer" className="hover:text-sky-400">
                  WhatsApp {telefoneFormatado()}
                </a>
              </span>
              <span>© {new Date().getFullYear()} Tenório&apos;s Barbearia. Todos os direitos reservados.</span>
              <span>
                <Link href="/privacidade" className="font-semibold text-slate-300 hover:text-sky-400">
                  Política de Privacidade
                </Link>
                {' · '}
                <a href={`mailto:${LEGAL.emailPrivacidade}`} className="hover:text-sky-400">
                  {LEGAL.emailPrivacidade}
                </a>
              </span>
            </div>
          </footer>
        </Providers>
      </body>
    </html>
  );
}
