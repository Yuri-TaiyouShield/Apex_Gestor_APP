package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.license.auto-trial-enabled=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class CaixaHierarchyAndNoAutoCloseTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void rbacHierarquiaSemAutoFechamentoNoLogoutEConferenciaObrigatoria() throws Exception {
        String cashierToken = login("v5_caixa");
        String managerToken = login("v5_gerente");
        String ownerToken = login("v5_dono");

        // Fecha eventuais sessoes ou operacoes residuais usando gerente/dono
        Integer openOpCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_operacao_filial WHERE empresa_id=1 AND filial_id=1 AND status='ABERTA'",
                Integer.class);
        if (openOpCount != null && openOpCount > 0) {
            Long openOpId = jdbc.queryForObject(
                    "SELECT id_caixa_operacao FROM caixa_operacao_filial WHERE empresa_id=1 AND filial_id=1 AND status='ABERTA' ORDER BY id_caixa_operacao DESC LIMIT 1",
                    Long.class);
            mvc.perform(post("/api/caixa/operacao/{id}/fechar", openOpId)
                            .header("Authorization", bearer(ownerToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "totalConferidoDinheiro", BigDecimal.ZERO,
                                    "totalConferidoPix", BigDecimal.ZERO,
                                    "totalConferidoCartao", BigDecimal.ZERO,
                                    "totalConferidoOutros", BigDecimal.ZERO,
                                    "conferenciaConfirmada", true,
                                    "justificativaFechamento", "Limpeza cenario teste",
                                    "excecaoAdministrativa", true))))
                    .andExpect(status().isOk());
        }

        // Caixa NAO pode abrir operacao da filial nem sessao nem terminal
        mvc.perform(post("/api/caixa/operacao/abrir").header("Authorization", bearer(cashierToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"observacao\":\"Caixa tentando\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/caixa/abrir").header("Authorization", bearer(cashierToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":100.00}"))
                .andExpect(status().isForbidden());

        // Gerente abre operacao da filial, cria terminal e abre sessao para operador v5_caixa
        String opJson = mvc.perform(post("/api/caixa/operacao/abrir").header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"observacao\":\"Abertura gerente\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ABERTA"))
                .andReturn().getResponse().getContentAsString();
        long operacaoId = json.readTree(opJson).get("idCaixaOperacao").asLong();

        String termJson = mvc.perform(post("/api/caixa/terminais").header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", com.apexgestor.testing.TestIdGenerator.shortCode("T-", 10),
                                "nome", "Terminal Teste"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long terminalId = json.readTree(termJson).get("idCaixaTerminal").asLong();

        String sessJson = mvc.perform(post("/api/caixa/abrir").header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("200.00"),
                                "valorTrocoInicial", new BigDecimal("200.00"),
                                "terminalId", terminalId,
                                "operadorLogin", "v5_caixa",
                                "observacao", "Sessao atribuida"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operadorLogin").value("v5_caixa"))
                .andExpect(jsonPath("$.terminalId").value(terminalId))
                .andReturn().getResponse().getContentAsString();
        long sessaoId = json.readTree(sessJson).get("idCaixaSessao").asLong();

        // Logout do operador NAO fecha o caixa automaticamente!
        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(cashierToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"manual\"}"))
                .andExpect(status().isNoContent());
        String statusAfterLogout = jdbc.queryForObject(
                "SELECT status FROM caixa_sessao WHERE id_caixa_sessao=?", String.class, sessaoId);
        assertThat(statusAfterLogout).isEqualTo("ABERTO");

        // Caixa ainda consegue consultar a sessao ativa apos novo login, mas NAO pode fechar
        String reloginCashier = login("v5_caixa");
        mvc.perform(get("/api/caixa/atual").header("Authorization", bearer(reloginCashier)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCaixaSessao").value(sessaoId));
        mvc.perform(post("/api/caixa/{id}/fechar", sessaoId).header("Authorization", bearer(reloginCashier))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":200.00,\"conferidoDinheiro\":200.00,\"conferenciaConfirmada\":true}"))
                .andExpect(status().isForbidden());

        // Gerente NAO pode fechar operacao da filial enquanto ha sessao aberta (conflito)
        mvc.perform(post("/api/caixa/operacao/{id}/fechar", operacaoId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "totalConferidoDinheiro", new BigDecimal("200.00"),
                                "totalConferidoPix", BigDecimal.ZERO,
                                "totalConferidoCartao", BigDecimal.ZERO,
                                "totalConferidoOutros", BigDecimal.ZERO,
                                "conferenciaConfirmada", true))))
                .andExpect(status().isConflict());

        // Fechamento da sessao sem conferencia confirmada (false ou null) -> 400 Bad Request
        mvc.perform(post("/api/caixa/{id}/fechar", sessaoId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":200.00,\"conferenciaConfirmada\":false}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/caixa/{id}/fechar", sessaoId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":200.00}"))
                .andExpect(status().isBadRequest());

        // Gerente fecha sessao com conferência manual e depois fecha a operação da filial
        mvc.perform(post("/api/caixa/{id}/fechar", sessaoId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("200.00"),
                                "conferidoDinheiro", new BigDecimal("200.00"),
                                "conferidoPix", BigDecimal.ZERO,
                                "conferidoCartao", BigDecimal.ZERO,
                                "conferidoOutros", BigDecimal.ZERO,
                                "conferenciaConfirmada", true,
                                "justificativa", "Conferencia OK"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FECHADO"));

        mvc.perform(post("/api/caixa/operacao/{id}/fechar", operacaoId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "totalConferidoDinheiro", new BigDecimal("200.00"),
                                "totalConferidoPix", BigDecimal.ZERO,
                                "totalConferidoCartao", BigDecimal.ZERO,
                                "totalConferidoOutros", BigDecimal.ZERO,
                                "conferenciaConfirmada", true,
                                "justificativaFechamento", "Fechamento diario regular"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FECHADA"));
    }

    private String login(String username) throws Exception {
        String res = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", username,
                                "senha", "Apex@2026",
                                "consentVersion", "2026-01",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("accessToken").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
