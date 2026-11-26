package dev.vitor.barbearia.ProjetoBarber.security;

import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfigurations {

    private final RequestSizeLimitFilter requestSizeLimitFilter;
    private final RateLimitingFilter rateLimitingFilter;
    private final SecurityFilter securityFilter;
    private final UsuarioRepository usuarioRepository;
    private final Environment environment;
    private final ProblemDetailResponseWriter problemWriter;

    @Value("${springdoc.swagger-ui.enabled:false}")
    private boolean swaggerUiEnabled;

    @Value("${springdoc.api-docs.enabled:false}")
    private boolean apiDocsEnabled;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        return http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                problemWriter.write(
                                        response,
                                        HttpStatus.UNAUTHORIZED,
                                        "https://barber.dev/errors/unauthorized",
                                        "Não Autenticado",
                                        "Autenticação obrigatória ou token inválido/expirado."))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                problemWriter.write(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        "https://barber.dev/errors/access-denied",
                                        "Acesso Negado",
                                        "Acesso negado: você não possui permissão para realizar esta operação."))
                )
                .authorizeHttpRequests(req -> {
                    // Documentação OpenAPI / Swagger UI: desabilitada por padrão fora do perfil dev; se ativada em prod, restrita ao Gestor
                    if (swaggerUiEnabled || apiDocsEnabled) {
                        if (isProd) {
                            req.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").hasRole("GESTOR");
                        } else {
                            req.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                        }
                    } else {
                        req.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").denyAll();
                    }

                    // Observabilidade (apenas probes /actuator/health liberados para Docker/Proxy; info e metrics restritos ao Gestor)
                    req.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll();
                    // Scraping Prometheus: somente a partir das redes internas Docker/loopback (IP TCP real,
                    // pois forward-headers-strategy=none). Externamente é inalcançável: o Caddy bloqueia
                    // /actuator/* e o proxy Next.js só encaminha /api/**.
                    req.requestMatchers(HttpMethod.GET, "/actuator/prometheus").access((authentication, context) ->
                            new org.springframework.security.authorization.AuthorizationDecision(
                                    isRedeInterna(context.getRequest().getRemoteAddr())));
                    req.requestMatchers("/actuator/**").hasRole("GESTOR");

                    // Autenticação e Registro Públicos
                    req.requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/registrar").permitAll();
                    // Recuperação de senha (link de uso único); sob /api/auth/** herda o rate limiting de autenticação
                    req.requestMatchers(HttpMethod.POST, "/api/auth/esqueci-senha", "/api/auth/redefinir-senha").permitAll();

                    // Rotas Públicas somente leitura (GET) para consulta de catálogo e disponibilidade
                    req.requestMatchers(HttpMethod.GET, "/api/servicos/**").permitAll();
                    req.requestMatchers(HttpMethod.GET, "/api/barbeiros/**").permitAll();
                    req.requestMatchers(HttpMethod.GET, "/api/agendamentos/disponibilidade").permitAll();

                    // Mutação de catálogo de Serviços e Barbeiros exclusiva do Gestor
                    req.requestMatchers(HttpMethod.POST, "/api/servicos/**").hasRole("GESTOR");
                    req.requestMatchers(HttpMethod.PUT, "/api/servicos/**", "/api/barbeiros/**").hasRole("GESTOR");
                    req.requestMatchers(HttpMethod.DELETE, "/api/servicos/**", "/api/barbeiros/**").hasRole("GESTOR");

                    // Rotas restritas para Gestor
                    req.requestMatchers("/api/gestor/**").hasRole("GESTOR");

                    // Ações sobre agendamentos e bloqueios compartilhadas entre Barbeiro (própria agenda) e Gestor
                    req.requestMatchers("/api/barbeiro/agendamentos/**", "/api/barbeiro/bloqueios/**").hasAnyRole("BARBEIRO", "GESTOR");

                    // Rotas restritas para Barbeiro
                    req.requestMatchers("/api/barbeiro/**").hasRole("BARBEIRO");

                    // Rotas de Clientes (detalhamento protegido adicionalmente via @PreAuthorize e checagem de titularidade)
                    req.requestMatchers("/api/clientes/**").hasAnyRole("CLIENTE", "GESTOR");
                    req.requestMatchers("/api/cliente/**").hasRole("CLIENTE");

                    // Demais requisições autenticadas
                    req.anyRequest().authenticated();
                })
                .headers(headers -> {
                    headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::deny);
                    headers.contentTypeOptions(Customizer.withDefaults());
                    headers.cacheControl(Customizer.withDefaults());
                    headers.referrerPolicy(referrer -> referrer
                            .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN));
                    headers.addHeaderWriter(new StaticHeadersWriter(
                            "Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()"));
                    headers.contentSecurityPolicy(csp -> csp
                            .policyDirectives("default-src 'none'; frame-ancestors 'none'"));
                })
                .addFilterBefore(requestSizeLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(rateLimitingFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(securityFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public FilterRegistrationBean<RequestSizeLimitFilter> requestSizeLimitFilterRegistration(RequestSizeLimitFilter filter) {
        FilterRegistrationBean<RequestSizeLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<RateLimitingFilter> rateLimitingFilterRegistration(RateLimitingFilter filter) {
        FilterRegistrationBean<RateLimitingFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<SecurityFilter> securityFilterRegistration(SecurityFilter filter) {
        FilterRegistrationBean<SecurityFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            String normalized = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(username);
            return usuarioRepository.findByEmailIgnoreCase(normalized != null ? normalized : username)
                    .orElseThrow(() -> new UsernameNotFoundException("Credenciais inválidas."));
        };
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider(userDetailsService());
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static boolean isRedeInterna(String remoteAddr) {
        return remoteAddr != null && RateLimitingFilter.isTrustedProxyIp(remoteAddr);
    }
}
