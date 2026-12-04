# syntax=docker/dockerfile:1
FROM node:24-bookworm-slim AS frontend
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY frontend/ ./
ENV VITE_API_BASE_URL=/api
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build/backend
COPY backend/pom.xml ./
COPY backend/src/main/ ./src/main/
COPY --from=frontend /build/frontend/dist/ ./src/main/resources/static/
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy AS runtime
WORKDIR /app
RUN groupadd --system trackinv && useradd --system --gid trackinv --home-dir /app trackinv
COPY --from=backend --chown=trackinv:trackinv /build/backend/target/trackinv-api-0.0.1-SNAPSHOT.jar /app/trackinv.jar
ENV SPRING_PROFILES_ACTIVE=prod \
    TZ=Europe/Madrid \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=45.0 -XX:InitialRAMPercentage=12.5 -XX:+UseSerialGC -XX:MaxDirectMemorySize=32m -XX:ReservedCodeCacheSize=48m -Xss512k -XX:+ExitOnOutOfMemoryError"
USER trackinv
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/trackinv.jar"]
