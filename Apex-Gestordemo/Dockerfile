FROM eclipse-temurin:25-jdk-jammy AS build

WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw
RUN ./mvnw -q -DskipTests dependency:go-offline

COPY src src
RUN ./mvnw -q -DskipTests package

FROM eclipse-temurin:25-jre-jammy

# The runtime image does not need a shell utility: Render performs the HTTP
# health check outside the container. Keep the application non-privileged.
RUN mkdir -p /app \
  && chown 10001:10001 /app

WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/target/*.jar /app/apex-gestor-api.jar
USER 10001:10001

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65.0 -XX:MaxMetaspaceSize=128m -Xss512k -Djava.security.egd=file:/dev/./urandom"
EXPOSE 8080
ENTRYPOINT ["java", "-Djava.io.tmpdir=/tmp", "-jar", "/app/apex-gestor-api.jar"]
