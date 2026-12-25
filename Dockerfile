# --- Сборка -------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src

# Сначала только pom: зависимости кэшируются в отдельном слое
# и не скачиваются заново при каждом изменении кода
COPY pom.xml .
RUN mvn -q -B dependency:go-offline

COPY src ./src
RUN mvn -q -B package -DskipTests

# --- Запуск -------------------------------------------------------------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Не запускаем под root
RUN useradd --system --uid 10001 --home /app analytics \
    && mkdir -p /data && chown analytics /data
USER analytics

COPY --from=build /src/target/analytics-server.jar app.jar

ENV ANALYTICS_DB=/data/analytics.db \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
VOLUME /data
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
