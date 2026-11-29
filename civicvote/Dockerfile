# syntax=docker/dockerfile:1.7
# ==============================================================================
# One multi-stage Dockerfile for every CivicVote microservice.
#   docker build --build-arg MODULE=auth-service -t civicvote/auth-service .
# Stage 1 compiles the module with Maven (the React UI is already built into the
# gateway's static resources, so no Node.js is needed). Stage 2 is a small JRE
# image that runs the jar as a non-root user.
# ==============================================================================
FROM maven:3.9-eclipse-temurin-17 AS build
ARG MODULE
WORKDIR /src
COPY ${MODULE}/pom.xml ${MODULE}/pom.xml
COPY ${MODULE}/src ${MODULE}/src
# The Maven cache is shared between the six builds; "locked" stops parallel builds corrupting it.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -q -f ${MODULE}/pom.xml package -Dmaven.test.skip=true \
 && cp ${MODULE}/target/${MODULE}-1.0.0.jar /app.jar

FROM eclipse-temurin:17-jre
ARG MODULE
LABEL org.opencontainers.image.title="civicvote-${MODULE}" \
      org.opencontainers.image.description="CivicVote microservice: ${MODULE}"
RUN useradd --system --uid 1001 --no-create-home civicvote
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
USER civicvote
# Small-VM friendly JVM: heap sized from the container memory limit, fast start-up.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
