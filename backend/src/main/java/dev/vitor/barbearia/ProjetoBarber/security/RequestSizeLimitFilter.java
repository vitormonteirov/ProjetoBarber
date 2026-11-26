package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.exceptions.PayloadTooLargeException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Filtro de proteção contra DoS por payloads grandes (incluindo application/json e chunked encoding),
 * complementando server.tomcat.max-http-form-post-size (que só cobre form-urlencoded).
 */
@Component
@Slf4j
public class RequestSizeLimitFilter extends OncePerRequestFilter {

    private final ProblemDetailResponseWriter problemWriter;

    @Value("${app.security.max-request-body-bytes:65536}")
    private long maxRequestBodyBytes;

    @org.springframework.beans.factory.annotation.Autowired
    public RequestSizeLimitFilter(ProblemDetailResponseWriter problemWriter) {
        this.problemWriter = problemWriter != null ? problemWriter : ProblemDetailResponseWriter.createDefault();
    }

    public RequestSizeLimitFilter() {
        this(ProblemDetailResponseWriter.createDefault());
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        long maxBytes = maxRequestBodyBytes > 0 ? maxRequestBodyBytes : 65_536L;
        long contentLength = request.getContentLengthLong();
        if (contentLength > maxBytes) {
            log.warn("[PAYLOAD LIMIT] Requisição {} {} rejeitada: Content-Length {} excede limite de {} bytes",
                    request.getMethod(), request.getRequestURI(), contentLength, maxBytes);
            escreverPayloadTooLarge(response, maxBytes);
            return;
        }

        try {
            filterChain.doFilter(new LimitedBodyHttpServletRequest(request, maxBytes), response);
        } catch (PayloadTooLargeException ex) {
            log.warn("[PAYLOAD LIMIT] Corpo da requisição {} {} excedeu limite de {} bytes durante leitura",
                    request.getMethod(), request.getRequestURI(), maxBytes);
            if (!response.isCommitted()) {
                escreverPayloadTooLarge(response, maxBytes);
            }
        }
    }

    private void escreverPayloadTooLarge(HttpServletResponse response, long maxBytes) throws IOException {
        String detail = "O corpo da requisição excede o limite máximo permitido de " + (maxBytes / 1024) + " KB.";
        problemWriter.write(
                response,
                HttpStatus.CONTENT_TOO_LARGE,
                "https://barber.dev/errors/payload-too-large",
                "Payload Muito Grande",
                detail);
    }

    private static final class LimitedBodyHttpServletRequest extends HttpServletRequestWrapper {
        private final long maxBytes;
        private ServletInputStream limitedStream;

        LimitedBodyHttpServletRequest(HttpServletRequest request, long maxBytes) {
            super(request);
            this.maxBytes = maxBytes;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (limitedStream == null) {
                ServletInputStream delegate = super.getInputStream();
                limitedStream = new ServletInputStream() {
                    private long totalRead = 0L;

                    @Override
                    public int read() throws IOException {
                        int b = delegate.read();
                        if (b != -1 && ++totalRead > maxBytes) {
                            throw new PayloadTooLargeException();
                        }
                        return b;
                    }

                    @Override
                    public int read(byte[] b, int off, int len) throws IOException {
                        int count = delegate.read(b, off, len);
                        if (count > 0) {
                            totalRead += count;
                            if (totalRead > maxBytes) {
                                throw new PayloadTooLargeException();
                            }
                        }
                        return count;
                    }

                    @Override
                    public boolean isFinished() {
                        return delegate.isFinished();
                    }

                    @Override
                    public boolean isReady() {
                        return delegate.isReady();
                    }

                    @Override
                    public void setReadListener(ReadListener readListener) {
                        delegate.setReadListener(readListener);
                    }
                };
            }
            return limitedStream;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
