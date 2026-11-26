package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.config.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Serializador centralizado de respostas de erro RFC 7807 (application/problem+json) para filtros
 * de segurança e handlers fora do Spring MVC, evitando construção manual de JSON via String.format
 * e garantindo uso consistente do Clock injetado e do correlationId do MDC.
 */
@Component
public class ProblemDetailResponseWriter {

    private static final ObjectMapper DEFAULT_MAPPER = JsonMapper.builder().build();

    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Autowired
    public ProblemDetailResponseWriter(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = objectMapper != null ? objectMapper : DEFAULT_MAPPER;
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public static ProblemDetailResponseWriter createDefault() {
        return new ProblemDetailResponseWriter(DEFAULT_MAPPER, Clock.systemUTC());
    }

    public void write(
            HttpServletResponse response,
            HttpStatus status,
            String typeUri,
            String title,
            String detail) throws IOException {
        write(response, status, typeUri, title, detail, null);
    }

    public void write(
            HttpServletResponse response,
            HttpStatus status,
            String typeUri,
            String title,
            String detail,
            Map<String, Object> extraFields) throws IOException {
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", typeUri);
        payload.put("title", title);
        payload.put("status", status.value());
        payload.put("detail", detail);
        payload.put("message", detail);
        if (extraFields != null && !extraFields.isEmpty()) {
            payload.putAll(extraFields);
        }
        payload.put("timestamp", Instant.now(clock).toString());

        String correlationId = MDC.get(CorrelationIdFilter.MDC_CORRELATION_ID_KEY);
        if (correlationId != null && !correlationId.isBlank()) {
            payload.put("correlationId", correlationId);
        }

        response.getWriter().write(objectMapper.writeValueAsString(payload));
    }
}
