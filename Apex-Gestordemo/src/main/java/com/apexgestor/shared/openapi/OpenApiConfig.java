package com.apexgestor.shared.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuracao OpenAPI 3 para a API Apex Gestor (/api/v1 e rotas legadas /api).
 */
@Configuration
public class OpenApiConfig {

    public static final String SECURITY_BEARER_JWT = "bearerAuth";
    public static final String SECURITY_LICENSE_KEY = "licenseKey";
    public static final String SECURITY_IDEMPOTENCY_KEY = "idempotencyKey";

    @Bean
    @SuppressWarnings("rawtypes")
    public OpenAPI apexOpenApi() {
        Map<String, Schema> problemProperties = new LinkedHashMap<>();
        problemProperties.put("type", new StringSchema().example("https://apexgestor.local/problems/400"));
        problemProperties.put("title", new StringSchema().example("Dados invalidos"));
        problemProperties.put("status", new IntegerSchema().example(400));
        problemProperties.put("detail", new StringSchema().example("Revise os campos destacados e tente novamente."));
        problemProperties.put("path", new StringSchema().example("/api/v1/produtos"));
        problemProperties.put("timestamp", new StringSchema().example("2026-12-03T16:30:00Z"));
        problemProperties.put("traceId", new StringSchema().example("c2f879a8-53cf-4f6a-9c83-2fd3c1a2e410"));

        Schema<?> problemDetailSchema = new ObjectSchema()
                .description("Erro padronizado RFC 7807 (application/problem+json)")
                .properties(problemProperties);

        return new OpenAPI()
                .info(new Info()
                        .title("Apex Gestor ERP API")
                        .version("v1")
                        .description("API REST do Apex Gestor ERP (autenticacao JWT Bearer, "
                                + "licenciamento via header X-Apex-License-Key, idempotencia via "
                                + "header Idempotency-Key e erros padronizados em RFC 7807 ProblemDetail).")
                        .contact(new Contact().name("Apex Gestor Engineering")))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_BEARER_JWT, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Token JWT obtido via /api/v1/auth/login"))
                        .addSecuritySchemes(SECURITY_LICENSE_KEY, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-Apex-License-Key")
                                .description("Chave de licenca SaaS vinculada ao tenant"))
                        .addSecuritySchemes(SECURITY_IDEMPOTENCY_KEY, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("Idempotency-Key")
                                .description("Chave de idempotencia para operacoes criticas de escrita"))
                        .addSchemas("ProblemDetail", problemDetailSchema))
                .addSecurityItem(new SecurityRequirement()
                        .addList(SECURITY_BEARER_JWT)
                        .addList(SECURITY_LICENSE_KEY));
    }

    @Bean
    public GroupedOpenApi apiV1Group() {
        return GroupedOpenApi.builder()
                .group("v1")
                .pathsToMatch("/api/v1/**")
                .build();
    }

    @Bean
    public GroupedOpenApi apiLegacyGroup() {
        return GroupedOpenApi.builder()
                .group("legacy")
                .pathsToMatch("/api/**")
                .pathsToExclude("/api/v1/**")
                .build();
    }
}
