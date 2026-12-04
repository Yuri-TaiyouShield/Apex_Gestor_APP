package com.apexgestor.pagamentos.tef;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = com.Apex.Apex_Gestordemo.ApexGestordemoApplication.class,
        properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class TefPagamentosIntegrationTests {

    @Autowired
    private MockMvc mvc;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void sandboxTefBloqueadoEmProd() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        PagamentosEnvironmentGuard guard = new PagamentosEnvironmentGuard(prodEnv);
        assertThatThrownBy(() -> guard.assertSandboxAllowed("TEF"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void separacaoTentativaVsAutorizacaoNegacaoRecuperacaoReimpressaoECancelamento() throws Exception {
        String tokenCaixa = login("v5_caixa", "Apex@2026");
        String tokenGerente = login("v5_gerente", "Apex@2026");

        // 1. Tentativa cria registro estritamente PENDENTE (sem NSU nem codigoAutorizacao)
        MvcResult attemptRes = mvc.perform(post("/api/v1/pagamentos/tef/tentativas")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", 500,
                                "terminalCodigo", "PDV-01",
                                "idempotencyKey", "tef-idem-auth-01",
                                "modalidade", "CREDITO",
                                "tipoParcelamento", "PARCELADO_LOJA",
                                "parcelas", 3,
                                "valor", new BigDecimal("300.00")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.nsuSitef").doesNotExist())
                .andExpect(jsonPath("$.codigoAutorizacao").doesNotExist())
                .andReturn();

        long tefId = json.readTree(attemptRes.getResponse().getContentAsString()).get("id").asLong();

        // 2. Autorizacao gera NSU, codigoAutorizacao e vias cliente/estabelecimento
        mvc.perform(post("/api/v1/pagamentos/tef/" + tefId + "/autorizar")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "bandeira", "MASTERCARD",
                                "ultimosDigitosCartao", "8844"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTORIZADA"))
                .andExpect(jsonPath("$.nsuSitef").isNotEmpty())
                .andExpect(jsonPath("$.nsuHost").isNotEmpty())
                .andExpect(jsonPath("$.codigoAutorizacao").isNotEmpty())
                .andExpect(jsonPath("$.comprovanteCliente").isNotEmpty())
                .andExpect(jsonPath("$.comprovanteEstabelecimento").isNotEmpty());

        // 3. Reimpressao incrementa contador
        mvc.perform(post("/api/v1/pagamentos/tef/" + tefId + "/reimprimir")
                        .header("Authorization", "Bearer " + tokenCaixa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reimpressoes").value(1));

        // 4. Cancelamento parcial e total
        mvc.perform(post("/api/v1/pagamentos/tef/" + tefId + "/cancelar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valorEstorno", new BigDecimal("100.00"),
                                "motivo", "Devolucao parcial"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ESTORNADA"))
                .andExpect(jsonPath("$.valorEstornado").value(100.00));

        mvc.perform(post("/api/v1/pagamentos/tef/" + tefId + "/cancelar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valorEstorno", new BigDecimal("200.00"),
                                "motivo", "Cancelamento restante"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"))
                .andExpect(jsonPath("$.valorEstornado").value(300.00));

        // 5. Fluxo de negacao
        MvcResult negAttempt = mvc.perform(post("/api/v1/pagamentos/tef/tentativas")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "idempotencyKey", "tef-idem-neg-01",
                                "modalidade", "DEBITO",
                                "parcelas", 1,
                                "valor", new BigDecimal("50.00")))))
                .andExpect(status().isCreated())
                .andReturn();
        long negId = json.readTree(negAttempt.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/pagamentos/tef/" + negId + "/autorizar")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("simularNegacao", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEGADA"))
                .andExpect(jsonPath("$.codigoRetorno").value("51"));

        // 6. Fluxo de queda de comunicacao e recuperacao
        MvcResult commAttempt = mvc.perform(post("/api/v1/pagamentos/tef/tentativas")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "idempotencyKey", "tef-idem-comm-01",
                                "modalidade", "CREDITO",
                                "parcelas", 1,
                                "valor", new BigDecimal("120.00")))))
                .andExpect(status().isCreated())
                .andReturn();
        long commId = json.readTree(commAttempt.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/pagamentos/tef/" + commId + "/autorizar")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("simularFalhaComunicacao", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.pendenciaComunicacao").value(true));

        MvcResult pendRes = mvc.perform(get("/api/v1/pagamentos/tef/pendencias")
                        .header("Authorization", "Bearer " + tokenCaixa))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pendArray = json.readTree(pendRes.getResponse().getContentAsString());
        assertThat(pendArray.toString()).contains("tef-idem-comm-01");

        mvc.perform(post("/api/v1/pagamentos/tef/" + commId + "/recuperar")
                        .header("Authorization", "Bearer " + tokenCaixa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTORIZADA"))
                .andExpect(jsonPath("$.pendenciaComunicacao").value(false))
                .andExpect(jsonPath("$.tentativasRecuperacao").value(1));

        mvc.perform(get("/api/v1/pagamentos/tef/conciliacao")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autorizadas").isNumber());
    }

    private String login(String login, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", login,
                                "senha", password,
                                "consentVersion", "2026-01",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
