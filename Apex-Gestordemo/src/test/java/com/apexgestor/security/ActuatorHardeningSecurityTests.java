package com.apexgestor.security;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import Service.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Testes de hardening do Spring Boot Actuator cobrindo os vetores dos CVEs
 * CVE-2026-22731 (Health Group additional-path auth bypass) e
 * CVE-2026-22733 (CloudFoundry Actuator endpoints auth bypass).
 */
@SpringBootTest(classes = com.Apex.Apex_Gestordemo.ApexGestordemoApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ActuatorHardeningSecurityTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private Environment environment;

    @Test
    void probesPublicosRetornamApenasStatusSemExporComponentesOuDetalhes() throws Exception {
        for (String probe : List.of("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness")) {
            String body = mvc.perform(get(probe))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body)
                    .doesNotContain("components")
                    .doesNotContain("details")
                    .doesNotContain("database")
                    .doesNotContain("diskSpace");
        }
    }

    @Test
    void caminhosAlternativosDeHealthGroupEEndpointsAdministrativosExigemAdminMasterOuSysadmin() throws Exception {
        String vendedorToken = jwtTokenService.issueAccessToken(
                9101L, "Vend Act", "vend_act_hard", List.of("ROLE_VENDEDOR"), 401L, 1L, Duration.ofMinutes(10));
        String gerenteToken = jwtTokenService.issueAccessToken(
                9102L, "Ger Act", "ger_act_hard", List.of("ROLE_GERENTE"), 401L, 1L, Duration.ofMinutes(10));

        List<String> protectedPaths = List.of(
                "/actuator/health/custom",
                "/actuator/health/db",
                "/actuator/health/liveness/extra",
                "/actuator/metrics",
                "/actuator/metrics/jvm.memory.used",
                "/actuator/prometheus",
                "/actuator/info",
                "/actuator/env",
                "/actuator/beans",
                "/actuator/mappings",
                "/actuator/heapdump",
                "/actuator/threaddump"
        );

        for (String path : protectedPaths) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", "Bearer " + vendedorToken))
                    .andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", "Bearer " + gerenteToken))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void endpointsCloudFoundrySaoBloqueadosParaQualquerPerfilMesmoSysadmin() throws Exception {
        String sysadminToken = jwtTokenService.issueAccessToken(
                9103L, "Sys Act", "sys_act_hard", List.of("ROLE_SYSADMIN"), 401L, 1L, Duration.ofMinutes(10));

        for (String cfPath : List.of(
                "/cloudfoundryapplication",
                "/cloudfoundryapplication/",
                "/cloudfoundryapplication/health",
                "/cloudfoundryapplication/env")) {
            mvc.perform(get(cfPath)).andExpect(status().isUnauthorized());
            mvc.perform(get(cfPath).header("Authorization", "Bearer " + sysadminToken))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void configuracoesAplicacaoEProxyDesabilitamCloudFoundryEAdditionalPaths() throws Exception {
        assertThat(environment.getProperty("management.cloudfoundry.enabled")).isEqualTo("false");

        Path baseProps = Path.of("src/main/resources/application.properties");
        Path prodProps = Path.of("src/main/resources/application-prod.properties");
        String baseContent = Files.readString(baseProps);
        String prodContent = Files.readString(prodProps);

        assertThat(baseContent)
                .contains("management.cloudfoundry.enabled=false")
                .contains("management.endpoint.health.show-details=when_authorized")
                .contains("management.endpoint.health.show-components=when_authorized")
                .doesNotContain("additional-path");

        assertThat(prodContent)
                .contains("management.cloudfoundry.enabled=false")
                .contains("management.endpoint.health.show-details=when_authorized")
                .contains("management.endpoint.health.show-components=when_authorized")
                .doesNotContain("additional-path");

        Path nginxTemplate = Path.of("..", "Apex_Gestor", "nginx.conf.template").normalize();
        if (Files.exists(nginxTemplate)) {
            String nginx = Files.readString(nginxTemplate);
            assertThat(nginx)
                    .contains("location = /actuator/health")
                    .contains("location = /actuator/health/liveness")
                    .contains("location = /actuator/health/readiness")
                    .contains("location /cloudfoundryapplication")
                    .contains("location /actuator/")
                    .doesNotContain("location /actuator/health/ {");
        }
    }
}
