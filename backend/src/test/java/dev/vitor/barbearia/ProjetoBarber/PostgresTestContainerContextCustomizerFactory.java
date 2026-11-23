package dev.vitor.barbearia.ProjetoBarber;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

/**
 * Inicializa e reutiliza um único container PostgreSQL 16 (via Testcontainers) para todas as
 * suítes de integração Spring Boot, garantindo fidelidade total com PostgreSQL em produção.
 * Caso {@code TEST_DATABASE_URL} ou {@code -Dspring.datasource.url} seja informado, usa o banco externo.
 */
public class PostgresTestContainerContextCustomizerFactory implements ContextCustomizerFactory {

    private static final PostgresContextCustomizer SINGLETON_CUSTOMIZER = new PostgresContextCustomizer();

    @Override
    public ContextCustomizer createContextCustomizer(
            Class<?> testClass,
            List<ContextConfigurationAttributes> configAttributes) {
        return SINGLETON_CUSTOMIZER;
    }

    private static final class PostgresContextCustomizer implements ContextCustomizer {

        private static final Object LOCK = new Object();
        private static volatile PostgreSQLContainer container;

        @Override
        public void customizeContext(
                ConfigurableApplicationContext context,
                MergedContextConfiguration mergedConfig) {

            String externalUrl = System.getProperty("spring.datasource.url");
            if (externalUrl == null || externalUrl.isBlank()) {
                externalUrl = System.getenv("TEST_DATABASE_URL");
            }

            ConfigurableEnvironment environment = context.getEnvironment();
            if (externalUrl != null && !externalUrl.isBlank()) {
                TestPropertyValues.of(
                        "spring.datasource.url=" + externalUrl,
                        "spring.datasource.driver-class-name=org.postgresql.Driver"
                ).applyTo(environment);
                return;
            }

            PostgreSQLContainer pg = getOrStartContainer();
            TestPropertyValues.of(
                    "spring.datasource.url=" + pg.getJdbcUrl(),
                    "spring.datasource.username=" + pg.getUsername(),
                    "spring.datasource.password=" + pg.getPassword(),
                    "spring.datasource.driver-class-name=org.postgresql.Driver"
            ).applyTo(environment);
        }

        private static PostgreSQLContainer getOrStartContainer() {
            PostgreSQLContainer current = container;
            if (current == null) {
                synchronized (LOCK) {
                    current = container;
                    if (current == null) {
                        current = new PostgreSQLContainer("postgres:16-alpine")
                                .withDatabaseName("barber_test")
                                .withUsername("barber_test")
                                .withPassword("barber_test");
                        current.start();
                        container = current;
                    }
                }
            }
            return current;
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof PostgresContextCustomizer;
        }

        @Override
        public int hashCode() {
            return PostgresContextCustomizer.class.hashCode();
        }
    }
}
