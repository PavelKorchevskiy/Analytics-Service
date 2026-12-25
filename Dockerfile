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
    && mkdir -p /data && chown analytics /data && chmod 1777 /data
# 1777: в /data может писать любой пользователь. Хостинг (Railway) может запускать
# контейнер не от того пользователя, что указан ниже, а база должна создаться всё равно.
USER analytics

COPY --from=build /src/target/analytics-server.jar app.jar

# Память ограничена явно: на хостингах вроде Railway платят за занятую память,
# а без лимита JVM берёт кучу от размера контейнера. Для этого сервиса 256 МБ с запасом.
ENV ANALYTICS_DB=/data/analytics.db \
    JAVA_TOOL_OPTIONS="-Xmx256m -XX:+UseSerialGC -Xss512k"
# Папку /data подключает docker-compose (./data) или хостинг (Railway Volume).
# Инструкции VOLUME нет: Railway её не принимает.
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
