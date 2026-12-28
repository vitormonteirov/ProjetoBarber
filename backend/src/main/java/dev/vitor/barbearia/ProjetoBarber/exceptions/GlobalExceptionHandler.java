package dev.vitor.barbearia.ProjetoBarber.exceptions;

import dev.vitor.barbearia.ProjetoBarber.config.CorrelationIdFilter;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.TypeMismatchException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final Clock clock;

    @Autowired
    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public GlobalExceptionHandler() {
        this(Clock.systemUTC());
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            @Nullable Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            enriquecerProblemDetail(problem);
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problem = buildBindingValidationProblem(ex.getBindingResult());
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            String fallbackName = result.getMethodParameter().getParameterName();
            if (fallbackName == null || fallbackName.isBlank()) {
                fallbackName = "parametro";
            }
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                String key = (error instanceof FieldError fieldError)
                        ? fieldError.getField()
                        : (error instanceof ObjectError objectError ? objectError.getObjectName() : fallbackName);
                String message = error.getDefaultMessage() != null ? error.getDefaultMessage() : "Valor inválido.";
                errors.merge(key, message, (existente, novo) -> existente + "; " + novo);
            }
        }
        ProblemDetail problem = buildValidationProblem(errors);
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        // Corpo chunked (sem Content-Length) acima do limite: o Jackson lê o stream dentro do
        // Spring MVC e a PayloadTooLargeException chega embrulhada. Preserva o contrato 413.
        if (contemPayloadTooLarge(ex)) {
            return createResponseEntity(buildPayloadTooLargeProblem(), headers, HttpStatus.CONTENT_TOO_LARGE, request);
        }
        ProblemDetail problem = buildMalformedRequestProblem();
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problem = buildMalformedRequestProblem();
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problem = buildMalformedRequestProblem();
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        String msg = "Método HTTP não suportado para este endpoint.";
        ProblemDetail problem = buildProblem(
                HttpStatus.METHOD_NOT_ALLOWED,
                "Método Não Permitido",
                "https://barber.dev/errors/method-not-allowed",
                msg,
                msg);
        return createResponseEntity(problem, headers, HttpStatus.METHOD_NOT_ALLOWED, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        String msg = "Tipo de mídia (Content-Type) não suportado. Utilize application/json.";
        ProblemDetail problem = buildProblem(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Tipo de Mídia Não Suportado",
                "https://barber.dev/errors/unsupported-media-type",
                msg,
                msg);
        return createResponseEntity(problem, headers, HttpStatus.UNSUPPORTED_MEDIA_TYPE, request);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        String msg = "Recurso ou rota não encontrada.";
        ProblemDetail problem = buildProblem(
                HttpStatus.NOT_FOUND,
                "Recurso Não Encontrado",
                "https://barber.dev/errors/resource-not-found",
                msg,
                msg);
        return createResponseEntity(problem, headers, HttpStatus.NOT_FOUND, request);
    }

    @ExceptionHandler(PayloadTooLargeException.class)
    public ProblemDetail handlePayloadTooLarge(PayloadTooLargeException ex) {
        return buildPayloadTooLargeProblem();
    }

    @ExceptionHandler(BindException.class)
    public ProblemDetail handleBindException(BindException ex) {
        return buildBindingValidationProblem(ex.getBindingResult());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (ex.getConstraintViolations() != null) {
            for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
                String path = violation.getPropertyPath() != null && !violation.getPropertyPath().toString().isBlank()
                        ? violation.getPropertyPath().toString()
                        : "parametro";
                String message = violation.getMessage() != null ? violation.getMessage() : "Valor inválido.";
                errors.merge(path, message, (existente, novo) -> existente + "; " + novo);
            }
        }
        return buildValidationProblem(errors);
    }

    @ExceptionHandler(PropertyReferenceException.class)
    public ProblemDetail handlePropertyReferenceException(PropertyReferenceException ex) {
        return buildMalformedRequestProblem();
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleResourceNotFoundException(ResourceNotFoundException ex) {
        return buildProblem(
                HttpStatus.NOT_FOUND,
                "Recurso Não Encontrado",
                "https://barber.dev/errors/resource-not-found",
                ex.getMessage(),
                ex.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRuleException(BusinessRuleException ex) {
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "Violação de Regra de Negócio",
                "https://barber.dev/errors/business-rule-violation",
                ex.getMessage(),
                ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflictException(ConflictException ex) {
        io.micrometer.core.instrument.Metrics.counter("barber.conflitos").increment();
        return buildProblem(
                HttpStatus.CONFLICT,
                "Conflito de Estado ou Recurso",
                "https://barber.dev/errors/conflict",
                ex.getMessage(),
                ex.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        log.warn("[DATA INTEGRITY] Conflito de integridade no banco de dados (detalhes omitidos da resposta pública).");
        String msg = "Conflito de dados: o registro já existe ou viola uma restrição de integridade.";
        return buildProblem(
                HttpStatus.CONFLICT,
                "Conflito de Dados",
                "https://barber.dev/errors/data-conflict",
                msg,
                msg);
    }

    @ExceptionHandler({
            OptimisticLockingFailureException.class,
            OptimisticLockException.class
    })
    public ProblemDetail handleOptimisticLockingFailure(Exception ex) {
        log.warn("[CONCURRENCY] Conflito de versão otimista detectado: {}", ex.getClass().getSimpleName());
        String msg = "O registro foi modificado simultaneamente por outra operação. Recarregue os dados e tente novamente.";
        return buildProblem(
                HttpStatus.CONFLICT,
                "Conflito de Concorrência",
                "https://barber.dev/errors/concurrency-conflict",
                msg,
                msg);
    }

    @ExceptionHandler({
            PessimisticLockingFailureException.class,
            CannotAcquireLockException.class,
            LockTimeoutException.class
    })
    public ProblemDetail handlePessimisticLockingFailure(Exception ex) {
        log.warn("[CONCURRENCY] Timeout ou disputa de lock pessimista: {}", ex.getClass().getSimpleName());
        String msg = "A agenda está processando outra operação simultânea no momento. Tente novamente em instantes.";
        return buildProblem(
                HttpStatus.CONFLICT,
                "Recurso Temporariamente Ocupado",
                "https://barber.dev/errors/lock-conflict",
                msg,
                msg);
    }

    @ExceptionHandler(CredentialsExpiredException.class)
    public ProblemDetail handleCredentialsExpired(CredentialsExpiredException ex) {
        String msg = "Sua sessão expirou. Faça login novamente.";
        return buildProblem(
                HttpStatus.UNAUTHORIZED,
                "Sessão Expirada",
                "https://barber.dev/errors/session-expired",
                msg,
                msg);
    }

    @ExceptionHandler(LoginEmEsperaException.class)
    public ResponseEntity<ProblemDetail> handleLoginEmEspera(LoginEmEsperaException ex) {
        ProblemDetail problem = buildProblem(
                HttpStatus.TOO_MANY_REQUESTS,
                "Aguarde para Tentar Novamente",
                "https://barber.dev/errors/login-throttled",
                ex.getMessage(),
                ex.getMessage());
        problem.setProperty("retryAfterSeconds", ex.getRetryAfterSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(problem);
    }

    @ExceptionHandler(org.springframework.security.authentication.LockedException.class)
    public ProblemDetail handleLockedException(org.springframework.security.authentication.LockedException ex) {
        String msg = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : "Conta temporariamente bloqueada devido a múltiplas tentativas inválidas. Tente novamente em alguns minutos.";
        return buildProblem(
                HttpStatus.TOO_MANY_REQUESTS,
                "Conta Temporariamente Bloqueada",
                "https://barber.dev/errors/account-locked",
                msg,
                msg);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex) {
        String msg = "Usuário ou senha inválidos, verifique e tente novamente.";
        return buildProblem(
                HttpStatus.UNAUTHORIZED,
                "Falha na Autenticação",
                "https://barber.dev/errors/authentication-failed",
                msg,
                msg);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDeniedException(AccessDeniedException ex) {
        String msg = (ex.getMessage() != null && !ex.getMessage().equals("Access Denied"))
                ? ex.getMessage()
                : "Acesso negado: você não possui permissão para realizar esta operação.";
        return buildProblem(
                HttpStatus.FORBIDDEN,
                "Acesso Negado",
                "https://barber.dev/errors/access-denied",
                msg,
                msg);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGenericException(Exception ex, HttpServletRequest request) {
        if (contemPayloadTooLarge(ex)) {
            return buildPayloadTooLargeProblem();
        }
        log.error("[INTERNAL SERVER ERROR] Exceção não tratada em {} {}: {}",
                request != null ? request.getMethod() : "UNKNOWN",
                request != null ? request.getRequestURI() : "UNKNOWN",
                ex.getMessage(), ex);
        String msg = "Algo não funcionou como esperado. Tente novamente em instantes.";
        return buildProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Erro Interno no Servidor",
                "https://barber.dev/errors/internal-server-error",
                msg,
                msg);
    }

    private static boolean contemPayloadTooLarge(Throwable ex) {
        Throwable cause = ex;
        int depth = 0;
        while (cause != null && depth++ < 16) {
            if (cause instanceof PayloadTooLargeException) {
                return true;
            }
            if (cause.getCause() == cause) {
                break;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private ProblemDetail buildPayloadTooLargeProblem() {
        String msg = "O corpo da requisição excede o limite máximo permitido.";
        return buildProblem(
                HttpStatus.CONTENT_TOO_LARGE,
                "Payload Muito Grande",
                "https://barber.dev/errors/payload-too-large",
                msg,
                msg);
    }

    private ProblemDetail buildMalformedRequestProblem() {
        String msg = "Requisição inválida: verifique o formato dos dados e parâmetros enviados.";
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "Requisição Inválida",
                "https://barber.dev/errors/bad-request",
                msg,
                msg);
    }

    private ProblemDetail buildBindingValidationProblem(BindingResult bindingResult) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ObjectError error : bindingResult.getAllErrors()) {
            String fieldName = (error instanceof FieldError fieldError)
                    ? fieldError.getField()
                    : error.getObjectName();
            String message = error.getDefaultMessage() != null ? error.getDefaultMessage() : "Valor inválido.";
            errors.merge(fieldName, message, (existente, novo) -> existente + "; " + novo);
        }
        return buildValidationProblem(errors);
    }

    private ProblemDetail buildValidationProblem(Map<String, String> errors) {
        ProblemDetail problem = buildProblem(
                HttpStatus.BAD_REQUEST,
                "Erro de Validação",
                "https://barber.dev/errors/validation-error",
                "Um ou mais campos contêm valores inválidos.",
                "Erro de validação nos campos informados.");
        problem.setProperty("errors", errors);
        return problem;
    }

    private ProblemDetail buildProblem(HttpStatus status, String title, String typeUri, String detail, String message) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create(typeUri));
        problem.setProperty("message", message);
        enriquecerProblemDetail(problem);
        return problem;
    }

    private void enriquecerProblemDetail(ProblemDetail problem) {
        Map<String, Object> props = problem.getProperties();
        if (props == null || !props.containsKey("timestamp")) {
            problem.setProperty("timestamp", Instant.now(clock));
        }
        if ((props == null || !props.containsKey("message")) && problem.getDetail() != null) {
            problem.setProperty("message", problem.getDetail());
        }
        String correlationId = MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID_KEY);
        if (correlationId != null && (props == null || !props.containsKey("correlationId"))) {
            problem.setProperty("correlationId", correlationId);
        }
    }
}
