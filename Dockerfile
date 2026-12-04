# syntax=docker/dockerfile:1.7
# Single deployable image: the React build is baked into the Spring Boot jar and served same-origin.

FROM node:22-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk-alpine AS api
WORKDIR /src
COPY backend/.mvn/ .mvn/
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY backend/src/ src/
COPY --from=web /web/dist/ src/main/resources/static/
# Tests run in CI against real PostgreSQL; the image build only packages.
RUN ./mvnw -B -q -DskipTests package && cp target/findback.jar /findback.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S findback && adduser -S findback -G findback
WORKDIR /app
COPY --from=api /findback.jar app.jar
USER findback
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -Xss512k"
EXPOSE 8088
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD wget -qO- http://localhost:${PORT:-8088}/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
