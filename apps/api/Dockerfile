FROM maven:3.9-eclipse-temurin-21 AS dependencias

WORKDIR /workspace/apps/api
COPY apps/api/pom.xml pom.xml
RUN mvn -B -q dependency:go-offline

FROM dependencias AS build

# Compila e executa a suíte de testes; a imagem final só é gerada se todos passarem.
COPY apps/api/src src
RUN mvn -B package

FROM eclipse-temurin:21-jre-alpine AS runtime

# UID/GID 1000: mesmo dono dos arquivos já gravados no volume de uploads pela API anterior.
RUN apk add --no-cache font-dejavu \
    && addgroup -S -g 1000 pmps && adduser -S -u 1000 -G pmps pmps \
    && mkdir -p /data/uploads && chown -R pmps:pmps /data

WORKDIR /app
COPY --from=build /workspace/apps/api/target/comunicacao-interna-api.jar app.jar

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -Djava.awt.headless=true"
USER pmps
EXPOSE 3333

# Sem argumentos: aplica as migrações e inicia a API. Outros comandos: migrar, criar-administrador, semear-desenvolvimento.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
