package com.apexgestor.comercial.comissao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
class ComissaoIntegrationTests {

    @Autowired
    private MockMvc mvc;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void precedenciaCampanhaProdutoCategoriaVendedorBonusMetaEAutorizacaoEstorno() throws Exception {
        String tokenGerente = login("v5_gerente", "Apex@2026");
        long vendedorId = 8801L;
        long produtoId = 301L;
        long categoriaId = 401L;
        LocalDate hoje = LocalDate.now();

        // Cria regras em todas as camadas + meta mensal
        criarRegra(tokenGerente, Map.of(
                "codigo", "REG-VEND",
                "nome", "Regra Padrao Vendedor",
                "escopo", "VENDEDOR",
                "vendedorUsuarioId", vendedorId,
                "percentualComissao", new BigDecimal("2.00"),
                "vigenciaInicio", hoje.minusDays(5).toString()));

        criarRegra(tokenGerente, Map.of(
                "codigo", "REG-CAT",
                "nome", "Regra Categoria Especial",
                "escopo", "CATEGORIA",
                "categoriaId", categoriaId,
                "percentualComissao", new BigDecimal("4.00"),
                "vigenciaInicio", hoje.minusDays(5).toString()));

        criarRegra(tokenGerente, Map.of(
                "codigo", "REG-PROD",
                "nome", "Regra Produto Foco",
                "escopo", "PRODUTO",
                "produtoId", produtoId,
                "percentualComissao", new BigDecimal("6.00"),
                "vigenciaInicio", hoje.minusDays(5).toString()));

        criarRegra(tokenGerente, Map.of(
                "codigo", "REG-CAMP",
                "nome", "Campanha Black Friday",
                "escopo", "CAMPANHA",
                "campanhaCodigo", "BF2026",
                "percentualComissao", new BigDecimal("10.00"),
                "vigenciaInicio", hoje.minusDays(5).toString()));

        criarRegra(tokenGerente, Map.of(
                "codigo", "REG-META-1K",
                "nome", "Meta Mensal 1000",
                "escopo", "META",
                "percentualComissao", BigDecimal.ZERO,
                "metaValorMinimo", new BigDecimal("1000.00"),
                "bonusMetaPercentual", new BigDecimal("1.50"),
                "vigenciaInicio", hoje.minusDays(5).toString()));

        // 1. Venda com campanha + produto + categoria -> CAMPANHA (10%) vence! (base 600 < meta 1000 -> sem bonus)
        MvcResult ap1 = mvc.perform(post("/api/v1/comercial/comissoes/apurar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", 10001,
                                "vendedorUsuarioId", vendedorId,
                                "produtoId", produtoId,
                                "categoriaId", categoriaId,
                                "campanhaCodigo", "BF2026",
                                "baseCalculo", new BigDecimal("600.00"),
                                "dataVenda", hoje.toString(),
                                "idempotencyKey", "com-idem-1"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.escopoAplicado").value("CAMPANHA"))
                .andExpect(jsonPath("$.percentualAplicado").value(10.00))
                .andExpect(jsonPath("$.valorComissaoBase").value(60.00))
                .andExpect(jsonPath("$.valorBonusMeta").value(0.00))
                .andReturn();
        long ap1Id = json.readTree(ap1.getResponse().getContentAsString()).get("id").asLong();

        // 2. Venda sem campanha, com produto + categoria -> PRODUTO (6%) vence e ultrapassa meta 1000 -> bonus 1.5%!
        mvc.perform(post("/api/v1/comercial/comissoes/apurar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", 10002,
                                "vendedorUsuarioId", vendedorId,
                                "produtoId", produtoId,
                                "categoriaId", categoriaId,
                                "baseCalculo", new BigDecimal("500.00"),
                                "dataVenda", hoje.toString(),
                                "idempotencyKey", "com-idem-2"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.escopoAplicado").value("PRODUTO"))
                .andExpect(jsonPath("$.percentualAplicado").value(6.00))
                .andExpect(jsonPath("$.valorComissaoBase").value(30.00))
                .andExpect(jsonPath("$.percentualBonusMeta").value(1.50))
                .andExpect(jsonPath("$.valorBonusMeta").value(7.50))
                .andExpect(jsonPath("$.valorTotalComissao").value(37.50));

        // 3. Venda apenas com categoria -> CATEGORIA (4%) vence sobre VENDEDOR (2%)
        mvc.perform(post("/api/v1/comercial/comissoes/apurar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", 10003,
                                "vendedorUsuarioId", vendedorId,
                                "categoriaId", categoriaId,
                                "baseCalculo", new BigDecimal("100.00"),
                                "dataVenda", hoje.toString(),
                                "idempotencyKey", "com-idem-3"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.escopoAplicado").value("CATEGORIA"));

        // 4. Fluxo de aprovacao e pagamento na apuracao 1
        mvc.perform(post("/api/v1/comercial/comissoes/apuracoes/" + ap1Id + "/avaliar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("aprovar", true, "observacao", "Validado"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADA"));

        mvc.perform(post("/api/v1/comercial/comissoes/apuracoes/" + ap1Id + "/pagar")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAGA"));

        // 5. Devolucao parcial na venda 10002 (250 de 500 -> 50% estorno = 18.75)
        mvc.perform(post("/api/v1/comercial/comissoes/estornar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", 10002,
                                "referenciaDevolucaoId", 555L,
                                "valorDevolvido", new BigDecimal("250.00"),
                                "motivo", "Devolucao parcial do cliente"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ESTORNADA_PARCIAL"))
                .andExpect(jsonPath("$[0].valorEstornado").value(18.75));

        // Relatorio de auditoria
        mvc.perform(get("/api/v1/comercial/comissoes/relatorio-auditoria")
                        .param("vendedorUsuarioId", String.valueOf(vendedorId))
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalApuracoes").value(3))
                .andExpect(jsonPath("$.totalEstornado").value(18.75));
    }

    private void criarRegra(String token, Map<String, Object> body) throws Exception {
        mvc.perform(post("/api/v1/comercial/comissoes/regras")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isCreated());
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
