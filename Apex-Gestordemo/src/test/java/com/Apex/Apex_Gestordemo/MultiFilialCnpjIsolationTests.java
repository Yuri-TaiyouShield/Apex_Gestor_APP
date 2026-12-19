package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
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
class MultiFilialCnpjIsolationTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void trocaFilialCnpjEIsolamentoFinanceiroEntreFiliais() throws Exception {
        String donoToken = login("v5_dono");
        String vendedorToken = login("v5_vendedor");

        String cnpjFilial2 = validCnpj("445566770002");
        String codigo = com.apexgestor.testing.TestIdGenerator.shortCode("FIL-", 12);
        String createdFilialJson = mvc.perform(post("/api/filiais")
                        .header("Authorization", bearer(donoToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nome", "Filial Sul",
                                "codigo", codigo,
                                "cnpj", cnpjFilial2,
                                "razaoSocial", "Apex Sul Comércio Ltda",
                                "nomeFantasia", "Apex Sul",
                                "matriz", false,
                                "status", 1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cnpj").value(cnpjFilial2))
                .andReturn().getResponse().getContentAsString();
        long filial2Id = json.readTree(createdFilialJson).get("idFilial").asLong();

        // Dono pode trocar para Filial 2 e recebe novo JWT com filialId e filialCnpj atualizados
        String switchedJson = mvc.perform(post("/api/auth/trocar-filial")
                        .header("Authorization", bearer(donoToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("filialId", filial2Id))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filialId").value(filial2Id))
                .andExpect(jsonPath("$.filialCnpj").value(cnpjFilial2))
                .andReturn().getResponse().getContentAsString();
        String donoFilial2Token = json.readTree(switchedJson).get("accessToken").asText();
        String donoFilial2RefreshToken = json.readTree(switchedJson).get("refreshToken").asText();

        // Refresh apos troca de filial deve preservar filialId e filialCnpj da Filial 2
        String refreshedJson = mvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", donoFilial2RefreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filialId").value(filial2Id))
                .andExpect(jsonPath("$.filialCnpj").value(cnpjFilial2))
                .andReturn().getResponse().getContentAsString();
        String donoFilial2AfterRefreshToken = json.readTree(refreshedJson).get("accessToken").asText();
        mvc.perform(get("/api/financeiro/dre")
                        .header("Authorization", bearer(donoFilial2AfterRefreshToken)))
                .andExpect(status().isOk());

        // Restringe vendedor apenas a Filial 1 em usuario_filial -> tentativa de acesso a Filial 2 retorna 403
        Long vendedorId = jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE login='v5_vendedor'", Long.class);
        Integer linkCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM usuario_filial WHERE usuario_id=? AND filial_id=1",
                Integer.class, vendedorId);
        if (linkCount == null || linkCount == 0) {
            jdbc.update("INSERT INTO usuario_filial (empresa_id, usuario_id, filial_id, ativo, criado_em) VALUES (1, ?, 1, TRUE, CURRENT_TIMESTAMP)",
                    vendedorId);
        }
        mvc.perform(post("/api/auth/trocar-filial")
                        .header("Authorization", bearer(vendedorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("filialId", filial2Id))))
                .andExpect(status().isForbidden());

        // Cadastra cliente e produto especificos na Filial 2 e confirma invisibilidade na Filial 1
        String uniqueClientName = "Cliente Exclusivo Filial2 " + System.nanoTime();
        mvc.perform(post("/api/clientes")
                        .header("Authorization", bearer(donoFilial2Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nomeRazao", uniqueClientName,
                                "tipoDocumento", 1,
                                "cpfCnpj", validCpf("556677889"),
                                "telefone", "(11) 98888-7777",
                                "status", 1,
                                "enderecos", List.of(Map.of("cep", "70070100", "cidade", "Brasília", "uf", "DF"))))))
                .andExpect(status().isCreated());

        String filial1Clients = mvc.perform(get("/api/clientes").header("Authorization", bearer(donoToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(filial1Clients).doesNotContain(uniqueClientName);

        // Usuario sem role de dono/auditor/contador nao pode consolidar filiais no DRE/Fluxo de Caixa
        String gerenteToken = login("v5_gerente");
        mvc.perform(get("/api/financeiro/dre?consolidarFiliais=true")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/fluxo-caixa?consolidarFiliais=true")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/indicadores?filialId=" + filial2Id)
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());

        // Usuario sem role de dono/sysadmin nao pode criar/simular Forecast/Orcamento multi-filial
        mvc.perform(post("/api/financeiro/forecast/simular-previa")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "anoReferencia", 2026,
                                "horizonteMeses", 3,
                                "tipoCenario", "REALISTA",
                                "metodoPrincipal", "MEDIA_HISTORICA",
                                "consolidarFiliais", true))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "FC-BLOCK-" + System.nanoTime(),
                                "nome", "Forecast Multi Bloqueado",
                                "anoReferencia", 2026,
                                "horizonteMeses", 3,
                                "tipoCenario", "REALISTA",
                                "metodoPrincipal", "MEDIA_HISTORICA",
                                "escopoMultifilial", true))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-BLOCK-" + System.nanoTime(),
                                "nome", "Orcamento Multi Bloqueado",
                                "periodicidade", "ANUAL",
                                "anoReferencia", 2026,
                                "escopoMultifilial", true))))
                .andExpect(status().isForbidden());

        // Dono cria Forecast e Orcamento multi-filial aprovado; Gerente nao-DONO deve receber 403 mesmo omitindo consolidarFiliais=true
        mvc.perform(post("/api/financeiro/plano-contas/inicializar-padrao")
                        .header("Authorization", bearer(donoToken)))
                .andExpect(status().isOk());
        Long contaAnaliticaId = jdbc.queryForObject(
                "SELECT id_plano_conta FROM plano_contas_gerencial WHERE empresa_id=1 AND filial_id=1 AND aceita_lancamento=TRUE AND ativo=TRUE LIMIT 1",
                Long.class);
        String multiOrcCode = "ORC-ISO-" + System.nanoTime();
        String multiOrcJson = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", bearer(donoToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", multiOrcCode,
                                "nome", "Orcamento Consolidado Restrito",
                                "periodicidade", "ANUAL",
                                "anoReferencia", 2027,
                                "escopoMultifilial", true,
                                "itens", List.of(Map.of(
                                        "planoContaId", contaAnaliticaId,
                                        "competenciaAnoMes", "2027-01",
                                        "valorOrcado", new BigDecimal("1000.00")))))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode multiOrcNode = json.readTree(multiOrcJson);
        long multiOrcId = multiOrcNode.get("orcamento").get("idOrcamento").asLong();
        long multiVerId = multiOrcNode.get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long multiVerVersion = multiOrcNode.get("versaoSelecionada").get("version").asLong();

        String subMultiJson = mvc.perform(post("/api/financeiro/orcamentos/" + multiOrcId + "/versoes/" + multiVerId + "/transicao")
                        .header("Authorization", bearer(donoToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", multiVerVersion,
                                "acao", "SUBMETIDO",
                                "parecer", "Submissao multi-filial para teste de isolamento."))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long subVerVersion = json.readTree(subMultiJson).get("versaoSelecionada").get("version").asLong();
        String sysadminToken = login("v5_sysadmin");
        mvc.perform(post("/api/financeiro/orcamentos/" + multiOrcId + "/versoes/" + multiVerId + "/transicao")
                        .header("Authorization", bearer(sysadminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", subVerVersion,
                                "acao", "APROVADO",
                                "parecer", "Aprovacao multi-filial para validar bloqueio em forecast."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("APROVADO"));

        String multiFcCode = "FC-ISO-" + System.nanoTime();
        String multiFcJson = mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", bearer(donoToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", multiFcCode,
                                "nome", "Forecast Consolidado Restrito",
                                "anoReferencia", 2026,
                                "horizonteMeses", 3,
                                "tipoCenario", "REALISTA",
                                "metodoPrincipal", "MEDIA_HISTORICA",
                                "escopoMultifilial", true))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long multiFcId = json.readTree(multiFcJson).get("planejamento").get("idForecastPlanejamento").asLong();

        String singleFcJson = mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "FC-SINGLE-" + System.nanoTime(),
                                "nome", "Forecast Filial Unica Gerente",
                                "anoReferencia", 2026,
                                "horizonteMeses", 3,
                                "tipoCenario", "REALISTA",
                                "metodoPrincipal", "MEDIA_HISTORICA",
                                "escopoMultifilial", false))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long singleFcId = json.readTree(singleFcJson).get("planejamento").get("idForecastPlanejamento").asLong();

        mvc.perform(get("/api/financeiro/orcamentos/" + multiOrcId).header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/orcamentos/" + multiOrcId + "/comparativo").header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/orcamentos/dashboard?orcamentoId=" + multiOrcId).header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/orcamentos/" + multiOrcId + "/exportar?formato=JSON").header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        String listOrcGerente = mvc.perform(get("/api/financeiro/orcamentos").header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(listOrcGerente).doesNotContain(multiOrcCode);

        mvc.perform(get("/api/financeiro/forecast/" + multiFcId).header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/forecast/" + multiFcId + "/comparativo-cenarios").header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/forecast/" + multiFcId + "/comparativo-exercicio").header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/forecast/" + multiFcId + "/acuracia").header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/forecast/" + multiFcId + "/exportar?formato=JSON").header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());
        String listFcGerente = mvc.perform(get("/api/financeiro/forecast").header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(listFcGerente).doesNotContain(multiFcCode);

        // Gerente nao pode listar orcamento multi-filial aprovado em /opcoes nem referencia-lo em simular-previa, criar ou comparativo-exercicio
        String opcoesGerente = mvc.perform(get("/api/financeiro/forecast/opcoes?anoExercicio=2027")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(opcoesGerente).doesNotContain(multiOrcCode);

        mvc.perform(post("/api/financeiro/forecast/simular-previa")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "anoReferencia", 2027,
                                "horizonteMeses", 3,
                                "tipoCenario", "REALISTA",
                                "metodoPrincipal", "MEDIA_HISTORICA",
                                "consolidarFiliais", false,
                                "orcamentoReferenciaId", multiOrcId))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "FC-REF-BLK-" + System.nanoTime(),
                                "nome", "Forecast Ref Multi Bloqueado",
                                "anoReferencia", 2027,
                                "horizonteMeses", 3,
                                "tipoCenario", "REALISTA",
                                "metodoPrincipal", "MEDIA_HISTORICA",
                                "escopoMultifilial", false,
                                "orcamentoReferenciaId", multiOrcId))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/forecast/" + singleFcId + "/comparativo-exercicio?orcamentoId=" + multiOrcId)
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isForbidden());

        // Dono consegue consultar DRE no escopo da Filial 2 com sucesso
        mvc.perform(get("/api/financeiro/dre")
                        .header("Authorization", bearer(donoFilial2Token)))
                .andExpect(status().isOk());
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

    private String validCnpj(String base12) {
        int[] w1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int[] w2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int sum1 = 0;
        for (int i = 0; i < 12; i++) sum1 += (base12.charAt(i) - '0') * w1[i];
        int d1 = sum1 % 11 < 2 ? 0 : 11 - (sum1 % 11);
        String base13 = base12 + d1;
        int sum2 = 0;
        for (int i = 0; i < 13; i++) sum2 += (base13.charAt(i) - '0') * w2[i];
        int d2 = sum2 % 11 < 2 ? 0 : 11 - (sum2 % 11);
        return base13 + d2;
    }

    private String validCpf(String base9) {
        int sum1 = 0;
        for (int i = 0; i < 9; i++) sum1 += (base9.charAt(i) - '0') * (10 - i);
        int d1 = sum1 % 11 < 2 ? 0 : 11 - (sum1 % 11);
        String base10 = base9 + d1;
        int sum2 = 0;
        for (int i = 0; i < 10; i++) sum2 += (base10.charAt(i) - '0') * (11 - i);
        int d2 = sum2 % 11 < 2 ? 0 : 11 - (sum2 % 11);
        return base10 + d2;
    }
}
