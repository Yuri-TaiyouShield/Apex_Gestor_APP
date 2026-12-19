package com.apexgestor.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Service.JwtTokenService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Testes de contrato OpenAPI 3 (/v3/api-docs e /v3/api-docs/v1).
 * Garante schema valido, esquemas de seguranca (bearerAuth, licenseKey),
 * modelo RFC 7807 ProblemDetail (no contrato OpenAPI e em resposta 400 real)
 * e cobertura dos grupos /api/v1/*.
 */
@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false"
        })
@ActiveProfiles("local")
@AutoConfigureMockMvc
class OpenApiContractTests {

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private OpenAPI apexOpenApi;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void openApiV3ApiDocs_requiresAuthAndReturnsValidOpenApi3SpecWithSecuritySchemesRfc7807AndV1Endpoints() throws Exception {
        // Security invariant: unauthenticated requests to /v3/api-docs are rejected
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());

        String token = jwtTokenService.issueAccessToken(
                1L, "QA Auditor", "qa_auditor", List.of("ROLE_DONO"), 1L, 1L, Duration.ofMinutes(15));

        String rawV1 = mvc.perform(get("/v3/api-docs/v1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode v1Doc = json.readTree(rawV1);
        assertThat(v1Doc.get("openapi").asText()).startsWith("3.");
        assertThat(v1Doc.path("info").path("title").asText()).contains("Apex Gestor");

        // Security schemes in v1 OpenAPI JSON
        JsonNode schemes = v1Doc.path("components").path("securitySchemes");
        assertThat(schemes.has("bearerAuth")).isTrue();
        assertThat(schemes.get("bearerAuth").path("type").asText()).isEqualTo("http");
        assertThat(schemes.get("bearerAuth").path("scheme").asText()).isEqualTo("bearer");

        assertThat(schemes.has("licenseKey")).isTrue();
        assertThat(schemes.get("licenseKey").path("type").asText()).isEqualTo("apiKey");
        assertThat(schemes.get("licenseKey").path("name").asText()).isEqualTo("X-Apex-License-Key");

        assertThat(schemes.has("idempotencyKey")).isTrue();

        // Documented /api/v1 paths across Fiscal, Pagamentos, Comercial
        List<String> paths = new ArrayList<>();
        v1Doc.path("paths").fieldNames().forEachRemaining(paths::add);
        assertThat(paths).anyMatch(p -> p.startsWith("/api/v1/fiscal/"));
        assertThat(paths).anyMatch(p -> p.startsWith("/api/v1/pagamentos/pix/"));
        assertThat(paths).anyMatch(p -> p.startsWith("/api/v1/pagamentos/tef/"));
        assertThat(paths).anyMatch(p -> p.startsWith("/api/v1/pagamentos/boletos"));
        assertThat(paths).anyMatch(p -> p.startsWith("/api/v1/comercial/crediario/"));
        assertThat(paths).anyMatch(p -> p.startsWith("/api/v1/comercial/comissoes/"));
        assertThat(paths).anyMatch(p -> p.startsWith("/api/v1/comercial/orcamentos"));
        assertThat(paths).anyMatch(p -> p.startsWith("/api/v1/comercial/entregas"));

        // Default /v3/api-docs returns HTTP 200 valid OpenAPI 3.x JSON with security schemes
        String rawRoot = mvc.perform(get("/v3/api-docs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode rootDoc = json.readTree(rawRoot);
        assertThat(rootDoc.get("openapi").asText()).startsWith("3.");
        assertThat(rootDoc.path("components").path("securitySchemes").has("bearerAuth")).isTrue();
        assertThat(rootDoc.path("components").path("securitySchemes").has("licenseKey")).isTrue();
        assertThat(rootDoc.path("components").path("securitySchemes").has("idempotencyKey")).isTrue();

        // Registered RFC 7807 ProblemDetail schema in OpenAPI bean
        Schema<?> problemSchema = apexOpenApi.getComponents().getSchemas().get("ProblemDetail");
        assertThat(problemSchema).isNotNull();
        assertThat(problemSchema.getProperties()).containsKeys("type", "title", "status", "detail", "path", "timestamp", "traceId");

        // Live RFC 7807 application/problem+json contract on validation error
        String errBody = mvc.perform(post("/api/v1/pagamentos/pix/cobrancas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        JsonNode problem = json.readTree(errBody);
        assertThat(problem.get("status").asInt()).isEqualTo(400);
        assertThat(problem.get("title").asText()).isNotBlank();
        assertThat(problem.get("detail").asText()).isNotBlank();
        assertThat(problem.has("traceId")).isTrue();
        assertThat(problem.has("fieldErrors")).isTrue();
        assertThat(problem.has("violations")).isTrue();
    }
}
