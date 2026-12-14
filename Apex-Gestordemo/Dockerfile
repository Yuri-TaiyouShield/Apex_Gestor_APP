# Base build: Temurin OpenJDK 25 Jammy pinada por digest SHA-256
FROM eclipse-temurin:25-jdk-jammy@sha256:43d6f1775a0660b561c1c42edfdf8538a89672a040961acb3730c3ccc53c53de AS build

WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -DskipTests dependency:go-offline

COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -DskipTests package

# Compila HealthProbe Java puro (elimina necessidade de curl/apt-get na imagem final)
RUN mkdir -p /probe \
  && printf '%s\n' \
    'import java.net.URI;' \
    'import java.net.http.HttpClient;' \
    'import java.net.http.HttpRequest;' \
    'import java.net.http.HttpResponse;' \
    'import java.time.Duration;' \
    'public class HealthProbe {' \
    '  public static void main(String[] args) {' \
    '    String port = System.getenv("SERVER_PORT");' \
    '    if (port == null || port.isBlank()) port = System.getenv("PORT");' \
    '    if (port == null || port.isBlank()) port = System.getenv("API_PORT");' \
    '    if (port == null || port.isBlank()) port = "8080";' \
    '    try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {' \
    '      var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/actuator/health"))' \
    '        .timeout(Duration.ofSeconds(3)).GET().build();' \
    '      var res = client.send(req, HttpResponse.BodyHandlers.ofString());' \
    '      if (res.statusCode() == 200 && res.body().replaceAll("\\s+", "").contains("\"status\":\"UP\"")) {' \
    '        System.exit(0);' \
    '      }' \
    '    } catch (Exception ignored) {}' \
    '    System.exit(1);' \
    '  }' \
    '}' > /probe/HealthProbe.java \
  && javac -d /probe /probe/HealthProbe.java

# Runtime Temurin 25 JRE Jammy pinada por digest SHA-256, executando estritamente sem root
FROM eclipse-temurin:25-jre-jammy@sha256:1c6798886da1ae157e6c751cedb80eacf15d883e651ffe9acdcc534c19f482de

RUN DEBIAN_FRONTEND=noninteractive apt-get update \
  && apt-get upgrade -y --no-install-recommends \
  && rm -rf /var/lib/apt/lists/* \
  && groupadd --gid 10001 apex \
  && useradd --uid 10001 --gid 10001 --create-home --home-dir /home/apex --shell /usr/sbin/nologin apex \
  && mkdir -p /app \
  && chown -R 10001:10001 /app

WORKDIR /app
COPY --chown=10001:10001 --from=build /workspace/target/*.jar /app/apex-gestor-api.jar
COPY --chown=10001:10001 --from=build /probe/HealthProbe.class /app/HealthProbe.class

USER 10001:10001
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=40.0 -XX:+ExitOnOutOfMemoryError -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/tmp/heapdump.hprof"
EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=5s --start-period=45s --retries=12 \
  CMD ["env", "JAVA_TOOL_OPTIONS=-XX:InitialRAMPercentage=2.0 -XX:MaxRAMPercentage=5.0", "java", "-cp", "/app", "HealthProbe"]

ENTRYPOINT ["java", "-Djava.io.tmpdir=/tmp", "-jar", "/app/apex-gestor-api.jar"]
