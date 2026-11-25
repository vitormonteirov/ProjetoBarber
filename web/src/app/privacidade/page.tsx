import type { Metadata } from 'next';
import Link from 'next/link';
import { LEGAL } from '@/lib/legal';

export const metadata: Metadata = {
  title: `Política de Privacidade | ${LEGAL.nomeFantasia}`,
  description:
    'Como a barbearia coleta, usa, compartilha e protege seus dados pessoais, e como exercer seus direitos pela LGPD.',
};

const SECOES = [
  { id: 'controlador', titulo: '1. Quem é o responsável pelos seus dados' },
  { id: 'dados', titulo: '2. Quais dados coletamos' },
  { id: 'finalidades', titulo: '3. Para que usamos e com qual base legal' },
  { id: 'compartilhamento', titulo: '4. Com quem compartilhamos' },
  { id: 'armazenamento', titulo: '5. Armazenamento no seu dispositivo' },
  { id: 'retencao', titulo: '6. Por quanto tempo guardamos' },
  { id: 'direitos', titulo: '7. Seus direitos e como exercê-los' },
  { id: 'seguranca', titulo: '8. Como protegemos seus dados' },
  { id: 'alteracoes', titulo: '9. Alterações desta política' },
  { id: 'contato', titulo: '10. Contato' },
] as const;

const FINALIDADES: { finalidade: string; dados: string; base: string }[] = [
  {
    finalidade: 'Criar e manter sua conta e permitir o login',
    dados: 'Nome, e-mail, telefone e senha (armazenada apenas como hash)',
    base: 'Execução de contrato (art. 7º, V)',
  },
  {
    finalidade: 'Agendar, alterar e cancelar horários',
    dados: 'Nome, telefone, serviço, barbeiro, data e hora',
    base: 'Execução de contrato (art. 7º, V)',
  },
  {
    finalidade: 'Enviar lembrete do horário pelo WhatsApp',
    dados: 'Nome, telefone, serviço, barbeiro, data e hora',
    base: 'Execução de contrato (art. 7º, V)',
  },
  {
    finalidade: 'Cartão fidelidade (selos e benefícios)',
    dados: 'Quantidade de atendimentos concluídos',
    base: 'Execução de contrato (art. 7º, V)',
  },
  {
    finalidade: 'Organizar a agenda, registrando comparecimento e faltas',
    dados: 'Histórico de agendamentos e quantidade de faltas',
    base: 'Legítimo interesse (art. 7º, IX)',
  },
  {
    finalidade: 'Registrar pagamentos e comissões da equipe',
    dados: 'Serviço, valor pago e forma de pagamento',
    base: 'Cumprimento de obrigação legal (art. 7º, II) e execução de contrato (art. 7º, V)',
  },
  {
    finalidade: 'Proteger o sistema contra fraudes, invasões e abuso',
    dados: 'Endereço IP, data e hora de acesso e registros técnicos',
    base: 'Legítimo interesse (art. 7º, IX) e segurança (art. 46)',
  },
];

function Secao({ id, titulo, children }: { id: string; titulo: string; children: React.ReactNode }) {
  return (
    <section id={id} aria-labelledby={`${id}-titulo`} className="scroll-mt-24">
      <h2 id={`${id}-titulo`} className="text-xl font-extrabold text-slate-50">
        {titulo}
      </h2>
      <div className="mt-3 space-y-3 text-[15px] leading-relaxed text-slate-300">{children}</div>
    </section>
  );
}

function EmailPrivacidade() {
  return (
    <a
      href={`mailto:${LEGAL.emailPrivacidade}`}
      className="font-semibold text-sky-400 underline-offset-2 hover:underline"
    >
      {LEGAL.emailPrivacidade}
    </a>
  );
}

export default function PoliticaPrivacidadePage() {
  return (
    <div className="mx-auto max-w-[860px] px-4 py-8 sm:px-6 sm:py-12">
      <header className="mb-8">
        <p className="text-xs font-bold uppercase tracking-wider text-sky-400">LGPD · Lei nº 13.709/2018</p>
        <h1 className="mt-2 text-3xl font-extrabold text-slate-50 sm:text-4xl">Política de Privacidade</h1>
        <p className="mt-3 text-[15px] leading-relaxed text-slate-300">
          Esta política explica, de forma direta, como a {LEGAL.nomeFantasia} trata os dados pessoais
          de quem usa nosso site e nosso aplicativo para agendar horários. Ela vale para clientes com
          conta e para clientes atendidos no balcão.
        </p>
        <p className="mt-2 text-sm text-slate-400">Última atualização: {LEGAL.ultimaAtualizacao}</p>
      </header>

      <nav
        aria-label="Sumário"
        className="mb-10 rounded-[14px] border border-slate-800 bg-[#0E131F] p-5"
      >
        <h2 className="text-sm font-bold text-slate-100">Nesta página</h2>
        <ol className="mt-3 grid gap-1.5 text-sm sm:grid-cols-2">
          {SECOES.map((s) => (
            <li key={s.id}>
              <a href={`#${s.id}`} className="text-slate-300 hover:text-sky-400">
                {s.titulo}
              </a>
            </li>
          ))}
        </ol>
      </nav>

      <div className="space-y-10">
        <Secao id="controlador" titulo={SECOES[0].titulo}>
          <p>
            O controlador dos seus dados é a <strong className="text-slate-100">{LEGAL.nomeFantasia}</strong>
            {LEGAL.razaoSocial && <> ({LEGAL.razaoSocial})</>}
            {LEGAL.cnpj && <>, inscrita no CNPJ sob o nº {LEGAL.cnpj}</>}. Somos nós que decidimos como
            e por que seus dados são usados.
          </p>
          <p>
            Para qualquer assunto sobre privacidade, fale com nosso canal dedicado: <EmailPrivacidade />.
          </p>
        </Secao>

        <Secao id="dados" titulo={SECOES[1].titulo}>
          <ul className="list-disc space-y-2 pl-5">
            <li>
              <strong className="text-slate-100">Dados de cadastro:</strong> nome, e-mail, telefone
              (WhatsApp) e senha. A senha nunca é guardada em texto legível, apenas como um código
              criptográfico irreversível (hash).
            </li>
            <li>
              <strong className="text-slate-100">Dados de agendamento:</strong> serviço escolhido,
              barbeiro, data e hora, status (agendado, concluído, cancelado ou falta) e observações de
              alteração ou cancelamento.
            </li>
            <li>
              <strong className="text-slate-100">Dados de atendimento:</strong> valor pago, forma de
              pagamento e uso de benefício do cartão fidelidade.
            </li>
            <li>
              <strong className="text-slate-100">Clientes atendidos no balcão (sem conta):</strong> o
              barbeiro pode registrar apenas o nome e o telefone para reservar o horário.
            </li>
            <li>
              <strong className="text-slate-100">Dados técnicos:</strong> endereço IP, data e hora das
              requisições e registros de erro, usados exclusivamente para segurança e estabilidade.
            </li>
          </ul>
          <p>
            Não coletamos dados sensíveis (como saúde, religião ou biometria), não usamos seus dados
            para publicidade e não utilizamos cookies de rastreamento, de anúncios ou de terceiros.
          </p>
        </Secao>

        <Secao id="finalidades" titulo={SECOES[2].titulo}>
          <p>Cada uso dos seus dados tem uma finalidade definida e uma base legal prevista na LGPD:</p>
          <div className="overflow-x-auto rounded-[12px] border border-slate-800">
            <table className="w-full min-w-[560px] text-left text-sm">
              <thead className="bg-[#141C2E] text-slate-100">
                <tr>
                  <th scope="col" className="px-4 py-3 font-bold">Finalidade</th>
                  <th scope="col" className="px-4 py-3 font-bold">Dados usados</th>
                  <th scope="col" className="px-4 py-3 font-bold">Base legal</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800 bg-[#0E131F]">
                {FINALIDADES.map((f) => (
                  <tr key={f.finalidade}>
                    <td className="px-4 py-3 text-slate-200">{f.finalidade}</td>
                    <td className="px-4 py-3">{f.dados}</td>
                    <td className="px-4 py-3">{f.base}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p>
            Não tomamos decisões automatizadas que afetem seus interesses. O registro de faltas serve
            apenas para a organização interna da agenda.
          </p>
        </Secao>

        <Secao id="compartilhamento" titulo={SECOES[3].titulo}>
          <p>Não vendemos nem alugamos seus dados. Eles são compartilhados apenas quando necessário:</p>
          <ul className="list-disc space-y-2 pl-5">
            <li>
              <strong className="text-slate-100">Nossa equipe:</strong> o barbeiro responsável pelo seu
              horário vê seu nome, telefone e histórico de comparecimento. O Gestor da barbearia tem
              acesso aos dados de agenda e aos registros financeiros.
            </li>
            <li>
              <strong className="text-slate-100">Hospedagem:</strong> o sistema e o banco de dados ficam
              em servidor contratado de provedor de infraestrutura, que atua apenas como operador e não
              usa seus dados para fins próprios.
            </li>
            <li>
              <strong className="text-slate-100">WhatsApp (Meta):</strong> quando o barbeiro envia um
              lembrete, seu nome, telefone e os dados do horário são transmitidos pelo WhatsApp. Esse
              serviço pode processar dados fora do Brasil, o que caracteriza transferência
              internacional (art. 33 da LGPD) necessária para a execução do serviço que você contratou.
            </li>
            <li>
              <strong className="text-slate-100">Autoridades:</strong> somente mediante obrigação legal
              ou ordem judicial.
            </li>
          </ul>
        </Secao>

        <Secao id="armazenamento" titulo={SECOES[4].titulo}>
          <p>
            Para manter você conectado, guardamos uma chave de sessão temporária no seu dispositivo:
          </p>
          <ul className="list-disc space-y-2 pl-5">
            <li>
              <strong className="text-slate-100">No site:</strong> no armazenamento da aba do navegador
              (<em>sessionStorage</em>), apagado automaticamente ao fechar a aba ou sair da conta.
            </li>
            <li>
              <strong className="text-slate-100">No aplicativo:</strong> no cofre seguro do sistema do
              celular (Keychain no iOS / Keystore no Android), apagado ao sair da conta.
            </li>
          </ul>
          <p>Essa sessão expira automaticamente e é invalidada no servidor quando você sai ou troca a senha.</p>
        </Secao>

        <Secao id="retencao" titulo={SECOES[5].titulo}>
          <ul className="list-disc space-y-2 pl-5">
            <li>
              <strong className="text-slate-100">Conta e agendamentos:</strong> enquanto sua conta
              estiver ativa.
            </li>
            <li>
              <strong className="text-slate-100">Após a exclusão da conta:</strong> nome, e-mail,
              telefone e observações são anonimizados imediatamente e seus próximos horários são
              cancelados.
            </li>
            <li>
              <strong className="text-slate-100">Registros financeiros:</strong> valores de atendimentos
              são mantidos pelo prazo exigido pela legislação fiscal e contábil, já sem nenhuma
              informação que identifique você (art. 16, II da LGPD).
            </li>
            <li>
              <strong className="text-slate-100">Cópias de segurança (backups):</strong> substituídas
              automaticamente em ciclos curtos; dados apagados deixam de existir nelas ao fim do ciclo.
            </li>
            <li>
              <strong className="text-slate-100">Registros técnicos:</strong> mantidos com rotação
              automática e com e-mails mascarados.
            </li>
          </ul>
        </Secao>

        <Secao id="direitos" titulo={SECOES[6].titulo}>
          <p>Pela LGPD (art. 18), você pode, a qualquer momento e sem custo:</p>
          <ul className="list-disc space-y-1.5 pl-5">
            <li>confirmar se tratamos seus dados e acessá-los;</li>
            <li>corrigir dados incompletos, inexatos ou desatualizados;</li>
            <li>pedir a anonimização, o bloqueio ou a eliminação de dados desnecessários;</li>
            <li>pedir a portabilidade dos seus dados;</li>
            <li>saber com quem compartilhamos seus dados;</li>
            <li>excluir sua conta e seus dados pessoais;</li>
            <li>apresentar reclamação à Autoridade Nacional de Proteção de Dados (ANPD).</li>
          </ul>
          <div className="rounded-[12px] border border-sky-400/30 bg-[#0E131F] p-4">
            <p className="font-semibold text-slate-100">Excluir sua conta você mesmo</p>
            <p className="mt-1">
              No site, acesse{' '}
              <Link href="/meus-agendamentos" className="text-sky-400 underline-offset-2 hover:underline">
                Meus Agendamentos
              </Link>{' '}
              → <em>Excluir minha conta</em>. No aplicativo, acesse a aba <em>Conta</em> →{' '}
              <em>Excluir minha conta</em>. Por segurança, pedimos a confirmação da sua senha.
            </p>
          </div>
          <p>
            Para os demais direitos, ou se você foi atendido no balcão sem criar conta, envie um
            e-mail para <EmailPrivacidade />. Responderemos em até 15 dias. Poderemos pedir uma
            confirmação de identidade para proteger seus dados.
          </p>
        </Secao>

        <Secao id="seguranca" titulo={SECOES[7].titulo}>
          <ul className="list-disc space-y-2 pl-5">
            <li>conexão sempre criptografada (HTTPS/TLS);</li>
            <li>senhas armazenadas apenas como hash (BCrypt);</li>
            <li>sessões revogadas ao sair, ao trocar a senha ou ao excluir a conta;</li>
            <li>cada pessoa da equipe acessa apenas o necessário para sua função;</li>
            <li>limite de tentativas de login contra ataques de adivinhação de senha;</li>
            <li>banco de dados isolado em rede interna, sem acesso direto pela internet.</li>
          </ul>
          <p>
            Se ocorrer um incidente de segurança que possa causar risco ou dano relevante, avisaremos
            você e a ANPD, conforme o art. 48 da LGPD.
          </p>
        </Secao>

        <Secao id="alteracoes" titulo={SECOES[8].titulo}>
          <p>
            Podemos atualizar esta política para refletir mudanças no serviço ou na legislação. A data
            da última atualização fica sempre no topo desta página. Mudanças relevantes serão avisadas
            no site ou no aplicativo.
          </p>
        </Secao>

        <Secao id="contato" titulo={SECOES[9].titulo}>
          <p>
            Dúvidas, pedidos ou reclamações sobre seus dados pessoais: <EmailPrivacidade />.
          </p>
        </Secao>
      </div>
    </div>
  );
}
