FROM eclipse-temurin:21-jre

WORKDIR /app

# Install curl for container health checks
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Run as a non-root user
RUN useradd --system --create-home --uid 10001 app \
    && mkdir -p /app/uploads \
    && chown -R app:app /app
USER app

COPY --chown=app:app target/app.jar app.jar

# Container always listens on 8080 (overrides server.port=8083 from application.properties).
# Secrets/config are injected at runtime with --env-file, never baked into the image.
ENV SERVER_PORT=8080 \
    JAVA_OPTS=""

EXPOSE 8080

# exec so Java is PID 1 and receives SIGTERM for graceful shutdown
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]

# Context path is /api, so actuator lives under /api/actuator
HEALTHCHECK --interval=10s \
    --timeout=10s \
    --start-period=360s \
    --retries=3 \
    CMD curl -fsS http://localhost:8080/api/actuator/health || exit 1
