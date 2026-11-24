package dev.vitor.barbearia.ProjetoBarber.exceptions;

import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoDTO;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AlterarHorarioDTO;
import dev.vitor.barbearia.ProjetoBarber.agendamento.CancelarAgendamentoBarbeiroDTO;
import dev.vitor.barbearia.ProjetoBarber.agendamento.ConcluirAtendimentoDTO;
import dev.vitor.barbearia.ProjetoBarber.agendamento.NaoCompareceuDTO;
import dev.vitor.barbearia.ProjetoBarber.auth.AlterarSenhaDTO;
import dev.vitor.barbearia.ProjetoBarber.auth.LoginDTO;
import dev.vitor.barbearia.ProjetoBarber.auth.RegistroDTO;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroDTO;
import dev.vitor.barbearia.ProjetoBarber.barbeiro.BloqueioAgendaDTO;
import dev.vitor.barbearia.ProjetoBarber.cliente.ClienteDTO;
import dev.vitor.barbearia.ProjetoBarber.gestor.AtualizarComissaoBarbeiroDTO;
import dev.vitor.barbearia.ProjetoBarber.gestor.CriarBarbeiroUserDTO;
import dev.vitor.barbearia.ProjetoBarber.historico.FormaPagamento;
import dev.vitor.barbearia.ProjetoBarber.servico.ServicoDTO;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ValidationAndExceptionHandlerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-05-01T15:00:00Z");
    private static ValidatorFactory validatorFactory;
    private static Validator validator;
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    private final WebRequest webRequest = new ServletWebRequest(new MockHttpServletRequest("POST", "/api/test"));

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDownValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    @SuppressWarnings("unused")
    private void dummyMethod(String param) {
    }

    @Test
    @DisplayName("MethodArgumentNotValidException com ObjectError de classe não deve lançar ClassCastException e deve retornar 400")
    void handleValidationExceptionsDeveSuportarObjectErrorSemClassCastException() throws NoSuchMethodException {
        Method method = ValidationAndExceptionHandlerTest.class.getDeclaredMethod("dummyMethod", String.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "bloqueioAgendaDTO");
        bindingResult.addError(new FieldError("bloqueioAgendaDTO", "motivo", "Informe o motivo do bloqueio/folga."));
        bindingResult.addError(new ObjectError("bloqueioAgendaDTO", "O horário de término deve ser após o início."));

        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

        ResponseEntity<Object> response = handler.handleMethodArgumentNotValid(
                ex, new HttpHeaders(), HttpStatus.BAD_REQUEST, webRequest);

        assertNotNull(response);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ProblemDetail problem = assertInstanceOf(ProblemDetail.class, response.getBody());
        assertEquals(FIXED_NOW, problem.getProperties().get("timestamp"));
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) problem.getProperties().get("errors");
        assertNotNull(errors);
        assertEquals("Informe o motivo do bloqueio/folga.", errors.get("motivo"));
        assertEquals("O horário de término deve ser após o início.", errors.get("bloqueioAgendaDTO"));
    }

    @Test
    @DisplayName("BindException com ObjectError de classe deve retornar 400 sem ClassCastException")
    void handleBindExceptionDeveSuportarObjectError() {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "filtroPeriodo");
        bindingResult.addError(new ObjectError("filtroPeriodo", "Intervalo de datas inválido."));

        ProblemDetail problem = handler.handleBindException(new BindException(bindingResult));

        assertEquals(HttpStatus.BAD_REQUEST.value(), problem.getStatus());
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) problem.getProperties().get("errors");
        assertEquals("Intervalo de datas inválido.", errors.get("filtroPeriodo"));
    }

    @Test
    @DisplayName("ConstraintViolationException deve retornar 400 com caminho e mensagem da violação")
    void handleConstraintViolationDeveRetornarBadRequest() {
        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn("consultarDisponibilidade.barbeiroId");
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("deve ser maior que 0");

        ProblemDetail problem = handler.handleConstraintViolation(new ConstraintViolationException(Set.of(violation)));

        assertEquals(HttpStatus.BAD_REQUEST.value(), problem.getStatus());
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) problem.getProperties().get("errors");
        assertEquals("deve ser maior que 0", errors.get("consultarDisponibilidade.barbeiroId"));
    }

    @Test
    @DisplayName("HandlerMethodValidationException deve retornar 400 sem ClassCastException em ObjectError")
    void handleHandlerMethodValidationDeveRetornarBadRequest() throws NoSuchMethodException {
        Method method = ValidationAndExceptionHandlerTest.class.getDeclaredMethod("dummyMethod", String.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        ParameterValidationResult pvr = mock(ParameterValidationResult.class);
        when(pvr.getMethodParameter()).thenReturn(parameter);
        when(pvr.getResolvableErrors()).thenReturn(List.of(new ObjectError("paramObj", "Restrição de parâmetro violada.")));
        HandlerMethodValidationException ex = mock(HandlerMethodValidationException.class);
        when(ex.getParameterValidationResults()).thenReturn(List.of(pvr));

        ResponseEntity<Object> response = handler.handleHandlerMethodValidationException(
                ex, new HttpHeaders(), HttpStatus.BAD_REQUEST, webRequest);

        assertNotNull(response);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ProblemDetail problem = assertInstanceOf(ProblemDetail.class, response.getBody());
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) problem.getProperties().get("errors");
        assertEquals("Restrição de parâmetro violada.", errors.get("paramObj"));
    }

    @Test
    @DisplayName("ResponseEntityExceptionHandler deve tratar exceções padrão Spring MVC (405, 406, 415, 404) com ProblemDetail enriquecido")
    void deveTratarExcecoesPadraoSpringMvcComProblemDetailEnriquecido() throws Exception {
        ResponseEntity<Object> res405 = handler.handleException(
                new HttpRequestMethodNotSupportedException("PATCH"), webRequest);
        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, res405.getStatusCode());
        ProblemDetail p405 = assertInstanceOf(ProblemDetail.class, res405.getBody());
        assertEquals(FIXED_NOW, p405.getProperties().get("timestamp"));

        ResponseEntity<Object> res406 = handler.handleException(
                new HttpMediaTypeNotAcceptableException("Not acceptable"), webRequest);
        assertEquals(HttpStatus.NOT_ACCEPTABLE, res406.getStatusCode());
        ProblemDetail p406 = assertInstanceOf(ProblemDetail.class, res406.getBody());
        assertEquals(FIXED_NOW, p406.getProperties().get("timestamp"));
        assertNotNull(p406.getProperties().get("message"));

        ResponseEntity<Object> res415 = handler.handleException(
                new HttpMediaTypeNotSupportedException("Unsupported"), webRequest);
        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, res415.getStatusCode());

        ResponseEntity<Object> res404 = handler.handleException(
                new NoResourceFoundException(HttpMethod.GET, "/api/inexistente", "/api/inexistente"), webRequest);
        assertEquals(HttpStatus.NOT_FOUND, res404.getStatusCode());
    }

    @Test
    @DisplayName("Exceções de integridade, sort inválido e concorrência otimista/pessimista devem mapear para 409 e 400")
    void deveMapearIntegridadeSortEConcorrenciaCorretamente() {
        ProblemDetail integrity = handler.handleDataIntegrityViolation(new DataIntegrityViolationException("duplicate key"));
        assertEquals(HttpStatus.CONFLICT.value(), integrity.getStatus());

        ProblemDetail sort = handler.handlePropertyReferenceException(mock(PropertyReferenceException.class));
        assertEquals(HttpStatus.BAD_REQUEST.value(), sort.getStatus());

        ProblemDetail optSpring = handler.handleOptimisticLockingFailure(new OptimisticLockingFailureException("version mismatch"));
        assertEquals(HttpStatus.CONFLICT.value(), optSpring.getStatus());

        ProblemDetail optJpa = handler.handleOptimisticLockingFailure(new OptimisticLockException("stale"));
        assertEquals(HttpStatus.CONFLICT.value(), optJpa.getStatus());

        ProblemDetail pessSpring = handler.handlePessimisticLockingFailure(new PessimisticLockingFailureException("lock busy"));
        assertEquals(HttpStatus.CONFLICT.value(), pessSpring.getStatus());

        ProblemDetail lockTimeout = handler.handlePessimisticLockingFailure(new LockTimeoutException("timeout 5000ms"));
        assertEquals(HttpStatus.CONFLICT.value(), lockTimeout.getStatus());

        org.slf4j.MDC.put(dev.vitor.barbearia.ProjetoBarber.config.CorrelationIdFilter.MDC_CORRELATION_ID_KEY, "corr-409-test");
        try {
            ProblemDetail conflict = handler.handleConflictException(new ConflictException("Horário ocupado."));
            assertEquals(HttpStatus.CONFLICT.value(), conflict.getStatus());
            assertEquals("Horário ocupado.", conflict.getDetail());
            assertEquals("corr-409-test", conflict.getProperties().get("correlationId"));
        } finally {
            org.slf4j.MDC.clear();
        }
    }

    @Test
    @DisplayName("PageableSortValidator deve aceitar campos da allowlist e rejeitar propriedades inválidas ou sensíveis com 400")
    void pageableSortValidatorDeveValidarAllowlist() {
        Set<String> allowlist = Set.of("id", "nome", "ativo");

        PageableSortValidator.validate(
                org.springframework.data.domain.PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("nome")),
                allowlist);

        BusinessRuleException exSensivel = org.junit.jupiter.api.Assertions.assertThrows(
                BusinessRuleException.class,
                () -> PageableSortValidator.validate(
                        org.springframework.data.domain.PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("senha")),
                        allowlist));
        assertTrue(exSensivel.getMessage().contains("senha"));

        BusinessRuleException exMuitos = org.junit.jupiter.api.Assertions.assertThrows(
                BusinessRuleException.class,
                () -> PageableSortValidator.validate(
                        org.springframework.data.domain.PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("id", "nome", "ativo", "id")),
                        allowlist));
        assertTrue(exMuitos.getMessage().contains("máximo"));
    }

    @Test
    @DisplayName("Controllers buscarPorId devem lançar ResourceNotFoundException (RFC 7807 404) para inexistentes e inativos (não-gestor)")
    void controllersBuscarPorIdDevemLancarResourceNotFoundException() {
        var barbeiroService = mock(dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroService.class);
        var barbeiroController = new dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroController(
                barbeiroService, new dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroMapper());
        var barbeiroInativo = dev.vitor.barbearia.ProjetoBarber.barbeiro.BarbeiroModel.builder()
                .id(10L).nome("Inativo").ativo(false).build();
        when(barbeiroService.buscarPorId(10L)).thenReturn(java.util.Optional.of(barbeiroInativo));
        when(barbeiroService.buscarPorId(99L)).thenReturn(java.util.Optional.empty());

        org.junit.jupiter.api.Assertions.assertThrows(ResourceNotFoundException.class,
                () -> barbeiroController.buscarPorId(10L, null));
        org.junit.jupiter.api.Assertions.assertThrows(ResourceNotFoundException.class,
                () -> barbeiroController.buscarPorId(99L, null));

        var servicoService = mock(dev.vitor.barbearia.ProjetoBarber.servico.ServicoService.class);
        var servicoController = new dev.vitor.barbearia.ProjetoBarber.servico.ServicoController(
                servicoService, new dev.vitor.barbearia.ProjetoBarber.servico.ServicoMapper());
        var servicoInativo = dev.vitor.barbearia.ProjetoBarber.servico.ServicoModel.builder()
                .id(20L).nome("Antigo").ativo(false).build();
        when(servicoService.buscarPorId(20L)).thenReturn(java.util.Optional.of(servicoInativo));

        org.junit.jupiter.api.Assertions.assertThrows(ResourceNotFoundException.class,
                () -> servicoController.buscarPorId(20L, null));

        var clienteService = mock(dev.vitor.barbearia.ProjetoBarber.cliente.ClienteService.class);
        var clienteController = new dev.vitor.barbearia.ProjetoBarber.cliente.ClienteController(
                clienteService, new dev.vitor.barbearia.ProjetoBarber.cliente.ClienteMapper());
        when(clienteService.buscarPorIdAutorizado(30L, null)).thenReturn(java.util.Optional.empty());

        org.junit.jupiter.api.Assertions.assertThrows(ResourceNotFoundException.class,
                () -> clienteController.buscarPorId(30L, null));
    }

    @Test
    @DisplayName("ServicoDTO deve rejeitar descrição maior que VARCHAR(255) e preço com mais de 2 casas decimais")
    void servicoDtoDeveValidarSizeEDigits() {
        ServicoDTO dto = new ServicoDTO(
                "A".repeat(121),
                "D".repeat(256),
                new BigDecimal("45.125"),
                500
        );

        Set<String> camposInvalidos = camposInvalidos(dto);
        assertTrue(camposInvalidos.contains("nome"));
        assertTrue(camposInvalidos.contains("descricao"));
        assertTrue(camposInvalidos.contains("preco"));
        assertTrue(camposInvalidos.contains("duracaoMinutos"));
    }

    @Test
    @DisplayName("CriarBarbeiroUserDTO e AtualizarComissaoBarbeiroDTO devem exigir @Digits(3,2) na comissão")
    void comissaoBarbeiroDtosDevemValidarDigits() {
        CriarBarbeiroUserDTO criarDto = new CriarBarbeiroUserDTO(
                "N".repeat(121),
                "a".repeat(175) + "@barber.com",
                "1".repeat(73),
                "9".repeat(21),
                new BigDecimal("50.125")
        );
        Set<String> camposCriar = camposInvalidos(criarDto);
        assertTrue(camposCriar.contains("nome"));
        assertTrue(camposCriar.contains("email"));
        assertTrue(camposCriar.contains("senha"));
        assertTrue(camposCriar.contains("telefone"));
        assertTrue(camposCriar.contains("percentualComissao"));

        AtualizarComissaoBarbeiroDTO atualizarDto = new AtualizarComissaoBarbeiroDTO(new BigDecimal("45.999"));
        assertTrue(camposInvalidos(atualizarDto).contains("percentualComissao"));
    }

    @Test
    @DisplayName("ConcluirAtendimentoDTO deve rejeitar valorPago com mais de 2 casas decimais")
    void concluirAtendimentoDtoDeveValidarDigits() {
        ConcluirAtendimentoDTO dto = new ConcluirAtendimentoDTO(new BigDecimal("100.125"), FormaPagamento.PIX);
        assertTrue(camposInvalidos(dto).contains("valorPago"));
    }

    @Test
    @DisplayName("AgendamentoDTO deve rejeitar textos longos, IDs não positivos e elementos nulos em servicoIds")
    void agendamentoDtoDeveValidarSizeEElementos() {
        AgendamentoDTO dto = new AgendamentoDTO(
                0L,
                -1L,
                0L,
                Arrays.asList(1L, null, -2L),
                LocalDateTime.now().plusDays(1),
                "N".repeat(121),
                "9".repeat(21)
        );

        Set<String> campos = camposInvalidos(dto);
        assertTrue(campos.contains("clienteId"));
        assertTrue(campos.contains("barbeiroId"));
        assertTrue(campos.contains("servicoId"));
        assertTrue(campos.contains("nomeNaoUsuario"));
        assertTrue(campos.contains("telefoneNaoUsuario"));
        assertTrue(campos.stream().anyMatch(c -> c.startsWith("servicoIds")));
    }

    @Test
    @DisplayName("Demais DTOs de entrada devem bloquear payloads maiores que os limites do banco")
    void demaisDtosDevemValidarLimitesDeTamanho() {
        assertTrue(camposInvalidos(new AlterarHorarioDTO(LocalDateTime.now().plusDays(1), "A".repeat(401)))
                .contains("notaAlteracao"));
        assertTrue(camposInvalidos(new CancelarAgendamentoBarbeiroDTO("M".repeat(401)))
                .contains("motivo"));
        assertTrue(camposInvalidos(new NaoCompareceuDTO("O".repeat(256)))
                .contains("observacao"));
        assertTrue(camposInvalidos(new BloqueioAgendaDTO(0L, LocalDateTime.now().plusHours(1), LocalDateTime.now().plusHours(2), "B".repeat(256)))
                .containsAll(Set.of("barbeiroId", "motivo")));
        assertTrue(camposInvalidos(new ClienteDTO("N".repeat(121), "9".repeat(21), "a".repeat(175) + "@ex.com"))
                .containsAll(Set.of("nome", "telefone", "email")));
        assertTrue(camposInvalidos(new BarbeiroDTO("N".repeat(121), "a".repeat(175) + "@ex.com", "9".repeat(21)))
                .containsAll(Set.of("nome", "email", "telefone")));
        assertTrue(camposInvalidos(new RegistroDTO("N".repeat(121), "a".repeat(175) + "@ex.com", "s".repeat(73), "9".repeat(21)))
                .containsAll(Set.of("nome", "email", "senha", "telefone")));
        assertTrue(camposInvalidos(new LoginDTO("a".repeat(175) + "@ex.com", "s".repeat(73)))
                .containsAll(Set.of("email", "senha")));
        assertTrue(camposInvalidos(new AlterarSenhaDTO("s".repeat(73), "n".repeat(73)))
                .containsAll(Set.of("senhaAtual", "novaSenha")));
    }

    private <T> Set<String> camposInvalidos(T dto) {
        return validator.validate(dto).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }
}
