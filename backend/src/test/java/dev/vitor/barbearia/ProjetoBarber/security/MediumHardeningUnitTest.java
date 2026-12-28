package dev.vitor.barbearia.ProjetoBarber.security;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.vitor.barbearia.ProjetoBarber.config.TimeConfig;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoDTO;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoMapper;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoModel;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoService;
import dev.vitor.barbearia.ProjetoBarber.agendamento.DesativacaoAgendamentoListener;
import dev.vitor.barbearia.ProjetoBarber.agendamento.StatusAgendamento;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroDesativadoEvent;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroRepository;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroService;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaDTO;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaRepository;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaService;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.ConflitoAgendaBarbeiroChecker;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteDesativadoEvent;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteService;
import dev.vitor.barbearia.ProjetoBarber.config.CorrelationIdFilter;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.LoginEmEsperaException;
import dev.vitor.barbearia.ProjetoBarber.expediente.ExpedienteService;
import dev.vitor.barbearia.ProjetoBarber.fidelidade.FidelidadePolicy;
import dev.vitor.barbearia.ProjetoBarber.gestor.GestorDashboardService;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.notificacao.EmailService;
import dev.vitor.barbearia.ProjetoBarber.senha.TokenRedefinicaoCleanupJob;
import dev.vitor.barbearia.ProjetoBarber.senha.TokenRedefinicaoSenhaRepository;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.LockedException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class MediumHardeningUnitTest {

    private static final ZoneId ZONE_BRASILIA = TimeConfig.ZONE_BRASILIA;
    private static final Instant FIXED_INSTANT = Instant.parse("2026-06-10T13:00:00Z"); // 10:00 BRT
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, ZONE_BRASILIA);

    @Test
    @DisplayName("ProblemDetailResponseWriter deve escapar JSON corretamente e incluir timestamp, message, correlationId e extras")
    void problemDetailResponseWriterDeveGerarJsonValido() throws Exception {
        ProblemDetailResponseWriter writer = new ProblemDetailResponseWriter(JsonMapper.builder().build(), FIXED_CLOCK);
        MockHttpServletResponse response = new MockHttpServletResponse();

        MDC.put(CorrelationIdFilter.MDC_CORRELATION_ID_KEY, "corr-abc-123");
        try {
            writer.write(
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "https://barber.dev/errors/rate-limit",
                    "Muitas requisições",
                    "Detalhe com \"aspas\" e \\ barra",
                    Map.of("retryAfterSeconds", 60));
        } finally {
            MDC.clear();
        }

        assertEquals(429, response.getStatus());
        assertTrue(response.getContentType().startsWith("application/problem+json"));

        JsonNode json = JsonMapper.builder().build().readTree(response.getContentAsString());
        assertEquals("https://barber.dev/errors/rate-limit", json.get("type").asText());
        assertEquals("Muitas requisições", json.get("title").asText());
        assertEquals(429, json.get("status").asInt());
        assertEquals("Detalhe com \"aspas\" e \\ barra", json.get("detail").asText());
        assertEquals("Detalhe com \"aspas\" e \\ barra", json.get("message").asText());
        assertEquals(60, json.get("retryAfterSeconds").asInt());
        assertEquals(FIXED_INSTANT.toString(), json.get("timestamp").asText());
        assertEquals("corr-abc-123", json.get("correlationId").asText());
    }

    @Test
    @DisplayName("LoginAttemptService aplica espera progressiva (30s, 1min, 5min, 15min) e zera no sucesso ou após 2h")
    void loginAttemptServiceDeveAplicarEsperaProgressiva() {
        AtomicReference<Instant> nowRef = new AtomicReference<>(FIXED_INSTANT);
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZONE_BRASILIA;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return nowRef.get();
            }
        };

        LoginAttemptService service = new LoginAttemptService(mutableClock, 5, 15);
        String email = "Cliente@Teste.com";

        for (int i = 0; i < 4; i++) {
            service.registrarFalha(email);
            assertDoesNotThrow(() -> service.verificarNaoBloqueado(email));
        }

        // A partir da 5ª falha a espera cresce, e o contador não zera quando ela termina
        long[] esperas = {30, 60, 300, 900, 900};
        for (long espera : esperas) {
            service.reservarTentativa("  cliente@teste.com  ");
            Instant inicio = nowRef.get();
            LoginEmEsperaException ex = assertThrows(LoginEmEsperaException.class,
                    () -> service.verificarNaoBloqueado(email));
            assertEquals(espera, ex.getRetryAfterSeconds());

            nowRef.set(inicio.plusSeconds(espera - 1));
            assertEquals(1, assertThrows(LoginEmEsperaException.class,
                    () -> service.reservarTentativa(email)).getRetryAfterSeconds());

            nowRef.set(inicio.plusSeconds(espera));
            assertDoesNotThrow(() -> service.verificarNaoBloqueado(email));
        }

        // Sucesso (ou senha redefinida) limpa falhas acumuladas
        service.registrarSucesso(email);
        for (int i = 0; i < 4; i++) {
            service.registrarFalha(email);
        }
        assertDoesNotThrow(() -> service.verificarNaoBloqueado(email));

        // Após 2h sem tentativas, as falhas antigas são esquecidas
        nowRef.set(nowRef.get().plusSeconds(2 * 3600 + 1));
        service.registrarFalha(email);
        assertDoesNotThrow(() -> service.verificarNaoBloqueado(email));
    }

    @Test
    @DisplayName("LoginAttemptService.reservarTentativa limita tentativas simultâneas (antes de qualquer falha ser registrada)")
    void reservarTentativaLimitaTentativasConcorrentes() {
        LoginAttemptService service = new LoginAttemptService(Clock.fixed(FIXED_INSTANT, ZONE_BRASILIA), 5, 15);
        String email = "alvo@barber.com";

        // 5 logins em voo ao mesmo tempo: todos reservados, nenhum concluído ainda
        for (int i = 0; i < 5; i++) {
            assertDoesNotThrow(() -> service.reservarTentativa(email));
        }
        // A 6ª requisição simultânea já é recusada, sem chegar ao BCrypt
        assertThrows(LockedException.class, () -> service.reservarTentativa(email));

        // Sucesso zera o contador para o titular legítimo
        LoginAttemptService outro = new LoginAttemptService(Clock.fixed(FIXED_INSTANT, ZONE_BRASILIA), 5, 15);
        for (int i = 0; i < 4; i++) {
            outro.reservarTentativa(email);
        }
        outro.registrarSucesso(email);
        for (int i = 0; i < 4; i++) {
            assertDoesNotThrow(() -> outro.reservarTentativa(email));
        }
    }

    @Test
    @DisplayName("LoginAttemptService não libera bloqueios ativos quando o mapa enche (flood de e-mails aleatórios)")
    void loginAttemptServiceNaoLiberaBloqueiosAoEncherMapa() {
        Clock fixo = Clock.fixed(FIXED_INSTANT, ZONE_BRASILIA);
        LoginAttemptService service = new LoginAttemptService(fixo, 5, 15);
        String alvo = "vitima@barber.com";
        for (int i = 0; i < 5; i++) {
            service.registrarFalha(alvo);
        }
        assertThrows(LockedException.class, () -> service.verificarNaoBloqueado(alvo));

        // Atacante enche o mapa (limite 10.000) com e-mails descartáveis
        for (int i = 0; i < 12_000; i++) {
            service.registrarFalha("lixo" + i + "@spam.com");
        }

        assertThrows(LockedException.class, () -> service.verificarNaoBloqueado(alvo),
                "O bloqueio da conta-alvo não pode ser apagado pela evicção do mapa");
    }

    @Test
    @DisplayName("SenhaPolicyValidator deve bloquear senhas curtas, >72 bytes UTF-8, repetitivas e fracas")
    void senhaPolicyValidatorDeveAplicarPoliticaCompleta() {
        assertThrows(BusinessRuleException.class, () -> SenhaPolicyValidator.validar("1234567"));
        assertThrows(BusinessRuleException.class, () -> SenhaPolicyValidator.validar("aaaaaaaa"));
        assertThrows(BusinessRuleException.class, () -> SenhaPolicyValidator.validar("12345678"));
        assertThrows(BusinessRuleException.class, () -> SenhaPolicyValidator.validar("Barbearia123"));

        // 20 emojis = 80 bytes UTF-8 (> 72 bytes limite do BCrypt)
        String muitosEmojis = "✂".repeat(25);
        assertThrows(BusinessRuleException.class, () -> SenhaPolicyValidator.validar(muitosEmojis));

        assertDoesNotThrow(() -> SenhaPolicyValidator.validar("CorteNavalha!2026"));
    }

    @Test
    @DisplayName("EmailService não deve logar corpo/link sensível fora do perfil dev")
    void emailServiceNaoDeveLogarConteudoForaDeDev() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> emptyProvider = mock(ObjectProvider.class);
        when(emptyProvider.getIfAvailable()).thenReturn(null);

        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        EmailService prodEmailService = new EmailService(emptyProvider, "", "nao-responda@barber.com", prodEnv);

        Logger logger = (Logger) LoggerFactory.getLogger(EmailService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            String linkSecreto = "https://tenoriosbarber.com.br/redefinir-senha?token=SEGREDO_SUPER_CONFIDENCIAL";
            boolean enviado = prodEmailService.enviarTexto("cliente@barber.com", "Redefinir senha", linkSecreto);
            assertFalse(enviado);
            assertFalse(appender.list.isEmpty());
            assertTrue(appender.list.stream()
                    .noneMatch(e -> e.getFormattedMessage().contains("SEGREDO_SUPER_CONFIDENCIAL")));
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    @DisplayName("BloqueioAgendaService deve rejeitar bloqueio no passado, sobreposição de bloqueio e conflito com agendamento ativo")
    void bloqueioAgendaServiceDeveValidarPassadoSobreposicaoEAgendamentoAtivo() {
        BloqueioAgendaRepository bloqueioRepo = mock(BloqueioAgendaRepository.class);
        BarbeiroRepository barbeiroRepo = mock(BarbeiroRepository.class);
        ConflitoAgendaBarbeiroChecker conflitoChecker = mock(ConflitoAgendaBarbeiroChecker.class);

        BloqueioAgendaService service = new BloqueioAgendaService(bloqueioRepo, barbeiroRepo, FIXED_CLOCK, conflitoChecker);

        BarbeiroModel barbeiro = new BarbeiroModel();
        barbeiro.setId(7L);
        barbeiro.setEmail("barbeiro@barber.com");
        barbeiro.setAtivo(true);

        when(barbeiroRepo.findByEmailIgnoreCase("barbeiro@barber.com")).thenReturn(Optional.of(barbeiro));
        when(barbeiroRepo.findByIdWithLock(7L)).thenReturn(Optional.of(barbeiro));

        // 1. Bloqueio totalmente no passado (agora = 2026-06-10T10:00)
        BloqueioAgendaDTO passado = new BloqueioAgendaDTO(
                null, LocalDateTime.of(2026, 6, 10, 8, 0), LocalDateTime.of(2026, 6, 10, 9, 30), "Médico");
        assertThrows(BusinessRuleException.class,
                () -> service.criarBloqueio(passado, "barbeiro@barber.com", false));

        LocalDateTime inicioFuturo = LocalDateTime.of(2026, 6, 11, 14, 0);
        LocalDateTime fimFuturo = LocalDateTime.of(2026, 6, 11, 16, 0);
        BloqueioAgendaDTO futuro = new BloqueioAgendaDTO(null, inicioFuturo, fimFuturo, "Compromisso");

        // 2. Sobreposição com bloqueio existente -> 409 ConflictException
        when(bloqueioRepo.existsConflitoBloqueio(7L, inicioFuturo, fimFuturo)).thenReturn(true);
        assertThrows(ConflictException.class,
                () -> service.criarBloqueio(futuro, "barbeiro@barber.com", false));

        // 3. Conflito com agendamento AGENDADO no intervalo -> 409 ConflictException
        when(bloqueioRepo.existsConflitoBloqueio(7L, inicioFuturo, fimFuturo)).thenReturn(false);
        when(conflitoChecker.existeAgendamentoAtivoNoIntervalo(7L, inicioFuturo, fimFuturo)).thenReturn(true);
        assertThrows(ConflictException.class,
                () -> service.criarBloqueio(futuro, "barbeiro@barber.com", false));
    }

    @Test
    @DisplayName("GestorDashboardService deve rejeitar relatório com janela maior que 366 dias")
    void gestorDashboardServiceDeveRejeitarPeriodoSuperiorA366Dias() {
        GestorDashboardService service = new GestorDashboardService(
                mock(AgendamentoRepository.class),
                mock(BarbeiroRepository.class),
                mock(AtendimentoHistoricoRepository.class),
                FIXED_CLOCK);

        LocalDate inicio = LocalDate.of(2025, 1, 1);
        LocalDate fim = LocalDate.of(2026, 6, 1);
        assertThrows(BusinessRuleException.class, () -> service.obterRelatorioPeriodo(inicio, fim));
    }

    @Test
    @DisplayName("AgendamentoService deve rejeitar reutilização de Idempotency-Key com payload diferente (409) e aceitar payload idêntico")
    void agendamentoServiceDeveValidarFingerprintDaIdempotencyKey() {
        AgendamentoRepository agendamentoRepo = mock(AgendamentoRepository.class);
        AgendamentoService service = new AgendamentoService(
                agendamentoRepo,
                mock(ClienteService.class),
                mock(BarbeiroService.class),
                mock(ServicoService.class),
                mock(ApplicationEventPublisher.class),
                mock(AtendimentoHistoricoRepository.class),
                mock(BloqueioAgendaRepository.class),
                mock(AgendamentoMapper.class),
                new FidelidadePolicy(),
                FIXED_CLOCK,
                mock(ExpedienteService.class));

        AgendamentoDTO dtoOriginal = new AgendamentoDTO(
                10L, 1L, 2L, List.of(2L), LocalDateTime.of(2026, 6, 12, 15, 0), null, null);
        AgendamentoDTO dtoDivergente = new AgendamentoDTO(
                10L, 1L, 3L, List.of(3L), LocalDateTime.of(2026, 6, 12, 16, 0), null, null);

        AgendamentoModel existente = new AgendamentoModel();
        existente.setId(99L);
        existente.setIdempotencyPayloadHash("hash-diferente-do-payload-atual");

        when(agendamentoRepo.findByIdempotencyKey(any())).thenReturn(Optional.of(existente));

        assertThrows(ConflictException.class,
                () -> service.agendar(dtoDivergente, "cliente@barber.com", false, "chave-idemp-1"));

        // Quando o registro salvo tem payloadHash null (legado pré-V19), mantém compatibilidade
        existente.setIdempotencyPayloadHash(null);
        AgendamentoModel retornado = service.agendar(dtoOriginal, "cliente@barber.com", false, "chave-idemp-1");
        assertSame(existente, retornado);
    }

    @Test
    @DisplayName("DesativacaoAgendamentoListener deve cancelar agendamentos futuros ao desativar barbeiro ou cliente")
    void desativacaoAgendamentoListenerDeveCancelarAgendamentosFuturos() {
        AgendamentoRepository agendamentoRepo = mock(AgendamentoRepository.class);
        DesativacaoAgendamentoListener listener = new DesativacaoAgendamentoListener(agendamentoRepo, FIXED_CLOCK);

        AgendamentoModel agBarbeiro = new AgendamentoModel();
        agBarbeiro.setId(1L);
        agBarbeiro.setStatus(StatusAgendamento.AGENDADO);

        when(agendamentoRepo.findByBarbeiroIdAndStatusAndDataHoraAfter(
                eq(5L), eq(StatusAgendamento.AGENDADO), any(LocalDateTime.class)))
                .thenReturn(List.of(agBarbeiro));

        listener.onBarbeiroDesativado(new BarbeiroDesativadoEvent(5L, "barbeiro@barber.com"));
        assertEquals(StatusAgendamento.CANCELADO, agBarbeiro.getStatus());
        assertNotNull(agBarbeiro.getNotaAlteracao());
        verify(agendamentoRepo).saveAll(List.of(agBarbeiro));

        AgendamentoModel agCliente = new AgendamentoModel();
        agCliente.setId(2L);
        agCliente.setStatus(StatusAgendamento.AGENDADO);

        when(agendamentoRepo.findByClienteIdAndStatusAndDataHoraAfter(
                eq(8L), eq(StatusAgendamento.AGENDADO), any(LocalDateTime.class)))
                .thenReturn(List.of(agCliente));

        listener.onClienteDesativado(new ClienteDesativadoEvent(8L, "cliente@barber.com"));
        assertEquals(StatusAgendamento.CANCELADO, agCliente.getStatus());
        assertNotNull(agCliente.getNotaAlteracao());
        verify(agendamentoRepo).saveAll(List.of(agCliente));
    }

    @Test
    @DisplayName("TokenRedefinicaoCleanupJob deve limpar tokens expirados (>24h) e usados (>30d) com base no Clock")
    void tokenRedefinicaoCleanupJobDeveUsarJanelasCorretas() {
        TokenRedefinicaoSenhaRepository repo = mock(TokenRedefinicaoSenhaRepository.class);
        LocalDateTime agora = LocalDateTime.now(FIXED_CLOCK);
        when(repo.deletarExpiradosOuUsadosAntes(agora.minusHours(24), agora.minusDays(30))).thenReturn(4);

        TokenRedefinicaoCleanupJob job = new TokenRedefinicaoCleanupJob(repo, FIXED_CLOCK);
        int removidos = job.limparTokensAntigos();

        assertEquals(4, removidos);
        verify(repo).deletarExpiradosOuUsadosAntes(agora.minusHours(24), agora.minusDays(30));
    }
}
