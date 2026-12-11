FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70

RUN apk upgrade --no-cache && addgroup -S -g 10001 lighthouse && adduser -S -D -H -u 10001 -G lighthouse lighthouse

WORKDIR /app
COPY --chown=10001:10001 target/*.jar app.jar

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

USER 10001:10001
EXPOSE 8082

HEALTHCHECK --interval=15s --timeout=3s --start-period=60s --retries=5 \
  CMD wget --quiet --output-document=/dev/null http://127.0.0.1:8082/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
