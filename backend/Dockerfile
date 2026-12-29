# Runtime image for the API on ECS Fargate (Spot runs on x86_64, so CDK builds this for linux/amd64).
# The jar is built on the host by Gradle (:backend:bootJar) before the image is built, so this file
# has no RUN steps and needs no CPU emulation on Apple Silicon.
FROM eclipse-temurin:21-jre

WORKDIR /app
COPY build/libs/app.jar app.jar

USER 1000:1000
EXPOSE 8080

# Leave room for metaspace, threads and the JVM itself inside the 1 GB task.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
