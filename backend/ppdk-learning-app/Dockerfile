FROM eclipse-temurin:21.0.12.1_1-jre-jammy
LABEL org.opencontainers.image.title="ppdk-learning"
ENV TZ=UTC
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app --home-dir /app app
COPY --chown=app:app target/app.jar /app/app.jar
USER app
EXPOSE 8091
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
  CMD curl --fail --silent "http://127.0.0.1:${SERVER_PORT:-8091}/actuator/health/readiness" || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
