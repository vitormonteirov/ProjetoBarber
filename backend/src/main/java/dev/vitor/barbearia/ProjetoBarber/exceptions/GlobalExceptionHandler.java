package dev.vitor.barbearia.ProjetoBarber.exceptions;

import dev.vitor.barbearia.ProjetoBarber.config.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationExceptions(MethodArgumentNotValidException ex) {
        ProblemDetail problem = buildProblem(
                HttpStatus.BAD_REQUEST,
                "Erro de Validação",
                "https://barber.dev/errors/validation-error",
                "Um ou mais campos contêm valores inválidos.",
                "Erro de validação nos campos informados.");

        Map<String, String> errors = new HashMap<>();
        for (ObjectError error : ex.getBindingResult().getAllErrors()) {
            String fieldName = (error instanceof FieldError fieldError)
                    ? fieldError.getField()
                    : error.getObjectName();
            errors.put(fieldName, error.getDefaultMessage());
        }
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            PropertyReferenceException.class
    })
    public ProblemDetail handleMalformedRequest(Exception ex) {
        String msg = "Requisição inválida: verifique o formato dos dados e parâmetros enviados.";
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "Requisição Inválida",
                "https://barber.dev/errors/bad-request",
                msg,
                msg);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        String msg = "Método HTTP não suportado para este endpoint.";
        return buildProblem(
                HttpStatus.METHOD_NOT_ALLOWED,
                "Método Não Permitido",
                "https://barber.dev/errors/method-not-allowed",
                msg,
                msg);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ProblemDetail handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        String msg = "Tipo de mídia (Content-Type) não suportado. Utilize application/json.";
        return buildProblem(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Tipo de Mídia Não Suportado",
                "https://barber.dev/errors/unsupported-media-type",
                msg,
                msg);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleNoResourceFound(NoResourceFoundException ex) {
        String msg = "Recurso ou rota não encontrada.";
        return buildProblem(
                HttpStatus.NOT_FOUND,
                "Recurso Não Encontrado",
                "https://barber.dev/errors/resource-not-found",
                msg,
                msg);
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

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex) {
        String msg = "Credenciais inválidas: verifique seu e-mail e senha.";
        return buildProblem(
                HttpStatus.UNAUTHORIZED,
                "Falha na Autenticação",
                "https://barber.dev/errors/authentication-failed",
                msg,
                msg);
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ProblemDetail handleAccessDeniedException(org.springframework.security.access.AccessDeniedException ex) {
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
        log.error("[INTERNAL SERVER ERROR] Exceção não tratada em {} {}: {}",
                request != null ? request.getMethod() : "UNKNOWN",
                request != null ? request.getRequestURI() : "UNKNOWN",
                ex.getMessage(), ex);
        String msg = "Ocorreu um erro interno inesperado no servidor.";
        return buildProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Erro Interno no Servidor",
                "https://barber.dev/errors/internal-server-error",
                msg,
                msg);
    }

    private ProblemDetail buildProblem(HttpStatus status, String title, String typeUri, String detail, String message) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create(typeUri));
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("message", message);
        String correlationId = MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID_KEY);
        if (correlationId != null) {
            problem.setProperty("correlationId", correlationId);
        }
        return problem;
    }
}

