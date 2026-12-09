# ==============================================================================
# ESTÁGIO 1: Build da Aplicação com Maven & JDK 21
# ==============================================================================
FROM eclipse-temurin:21.0.13.1_2-jdk-alpine AS builder
WORKDIR /build

# Copia o Maven Wrapper e o pom.xml primeiro para aproveitar cache de camadas
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

# Copia o código-fonte e empacota o JAR executável (sem rodar testes no build de imagem)
COPY src/ src/
RUN ./mvnw clean package -DskipTests -B

# ==============================================================================
# ESTÁGIO 2: Runtime Enxuto (JRE 21 Alpine) com Usuário Não-Root e JAR Somente-Leitura
# ==============================================================================
FROM eclipse-temurin:21.0.13.1_2-jre-alpine
WORKDIR /app

# Configura timezone padrão para America/Sao_Paulo e cria grupo/usuário não-root (sem instalar curl).
# apk upgrade aplica as correções de CVE de todos os pacotes da base Alpine (busybox, OpenSSL,
# sqlite-libs...) publicadas antes de sair uma nova tag da imagem eclipse-temurin, sem depender de
# uma lista fixa de pacotes que fica desatualizada.
RUN apk upgrade --no-cache \
    && apk add --no-cache tzdata \
    && cp /usr/share/zoneinfo/America/Sao_Paulo /etc/localtime \
    && echo "America/Sao_Paulo" > /etc/timezone \
    && addgroup -S barbergroup && adduser -S barberuser -G barbergroup

COPY --from=builder /build/target/*.jar /app/app.jar
RUN chown root:barbergroup /app /app/app.jar \
    && chmod 0550 /app \
    && chmod 0440 /app/app.jar

USER barberuser

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/actuator/health || exit 1

# MaxRAMPercentage=60: com mem_limit 768m o heap fica em ~460MB, deixando ~300MB para memória
# nativa (metaspace, code cache, threads, buffers NIO/GC). Com 75% a JVM estourava o cgroup
# sob carga e o kernel matava o container (exit 137) antes de qualquer OutOfMemoryError.
ENV TZ=America/Sao_Paulo \
    JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=60.0 -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

# exec garante PID 1 para o processo Java e shutdown gracioso via SIGTERM
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
