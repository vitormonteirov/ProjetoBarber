package dev.vitor.barbearia.ProjetoBarber.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Requisição HTTP real (Tomcat embutido) com corpo JSON CHUNKED (sem Content-Length) acima do limite.
 * O Jackson lê o stream dentro do Spring MVC e a exceção do filtro chega embrulhada; o contrato exige
 * 413 RFC 7807 — antes da correção a resposta era 400.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PayloadChunkedIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private RateLimitingFilter rateLimitingFilter;

    @BeforeEach
    void setUp() {
        rateLimitingFilter.resetBuckets();
    }

    @Test
    @DisplayName("JSON chunked acima de 64KB retorna 413 ProblemDetail (não 400)")
    void jsonChunkedAcimaDoLimiteRetorna413() throws Exception {
        String grande = "{\"email\":\"" + "a".repeat(100_000) + "@barber.com\",\"senha\":\"x\"}";
        byte[] corpo = grande.getBytes(StandardCharsets.UTF_8);

        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                // ofInputStream => tamanho desconhecido => Transfer-Encoding: chunked (sem Content-Length)
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(corpo)))
                .build();

        HttpResponse<String> response = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(413, response.statusCode(), "Corpo: " + response.body());
        assertTrue(response.body().contains("payload-too-large"), "Corpo: " + response.body());
    }
}
