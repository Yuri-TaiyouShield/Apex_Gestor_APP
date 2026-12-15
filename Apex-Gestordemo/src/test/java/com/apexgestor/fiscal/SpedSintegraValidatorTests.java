package com.apexgestor.fiscal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = ApexGestordemoApplication.class, properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.license.auto-trial-enabled=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class SpedSintegraValidatorTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void importaIbptValidaInconsistenciasGeraSpedBloco9SintegraEPacoteContadorZip() throws Exception {
        String token = login("v5_gerente");
        String cnpjFilial = jdbc.queryForObject("SELECT cnpj FROM filial WHERE id_filial=1", String.class);
        if (cnpjFilial == null || cnpjFilial.replaceAll("\\D", "").length() != 14) {
            jdbc.update("UPDATE filial SET cnpj=? WHERE id_filial=1", "11222333000181");
        }

        // Configura filial
        mvc.perform(put("/api/v1/fiscal/configuracao")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("crt", 1),
                                Map.entry("uf", "SP"),
                                Map.entry("codigoMunicipioIbge", "3550308"),
                                Map.entry("cidade", "Sao Paulo"),
                                Map.entry("logradouro", "Av Paulista"),
                                Map.entry("numero", "100"),
                                Map.entry("bairro", "Centro"),
                                Map.entry("cep", "01310100"),
                                Map.entry("ambienteFiscal", "HOMOLOGACAO"),
                                Map.entry("provedorFiscal", "HOMOLOGACAO_SIMULADA"),
                                Map.entry("contadorNome", "Maria Contadora"),
                                Map.entry("contadorCpf", "12345678909"),
                                Map.entry("contadorCrc", "1SP123456O0"),
                                Map.entry("contadorEmail", "contador@apex.local")))))
                .andExpect(status().isOk());

        // 1. Importa tabela IBPT CSV
        String ibptCsv = """
                codigo;ex;tipo;descricao;nacionalfederal;importadosfederal;estadual;municipal;vigenciainicio;vigenciafim;chave;versao;fonte
                84713012;;0;Notebook;13.45;20.15;18.00;0.00;01/01/2026;31/12/2027;KEY1;26.1.A;IBPT
                """;
        MockMultipartFile ibptFile = new MockMultipartFile(
                "file", "ibpt-sp.csv", "text/csv", ibptCsv.getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/fiscal/ibpt/importar")
                        .file(ibptFile)
                        .param("uf", "SP")
                        .param("versao", "26.1.A")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrosImportados").value(1));

        // 2. Emite NF-e para gerar movimentacao fiscal na competencia atual (calculando IBPT Lei 12.741)
        String nfeReq = json.writeValueAsString(Map.ofEntries(
                Map.entry("modelo", "55"),
                Map.entry("idempotencyKey", "sped-" + UUID.randomUUID()),
                Map.entry("destinatario", Map.of(
                        "cpfCnpj", "12345678909",
                        "nomeRazao", "Cliente SPED",
                        "indIeDest", 9,
                        "uf", "SP")),
                Map.entry("itens", List.of(Map.of(
                        "codigoProduto", "NB-001",
                        "descricao", "Notebook IBPT",
                        "ncm", "84713012",
                        "cfop", "5102",
                        "unidade", "UN",
                        "quantidade", new BigDecimal("1.0000"),
                        "valorUnitario", new BigDecimal("1000.0000"))))));
        mvc.perform(post("/api/v1/fiscal/notas/emitir")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nfeReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorTributosAproxIbpt").value(314.50));

        String competencia = YearMonth.now().toString();

        // 3. Validador pre-exportacao sinaliza produtos sem NCM valido no catalogo seed (se houver)
        String valJson = mvc.perform(get("/api/v1/fiscal/obrigacoes/validar?competencia=" + competencia)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competencia").value(competencia))
                .andReturn().getResponse().getContentAsString();
        JsonNode valNode = json.readTree(valJson);
        assertThat(valNode.get("totalDocumentos").asInt()).isGreaterThanOrEqualTo(1);

        // 4. SPED EFD ICMS/IPI com Bloco 0, C, E, H e Bloco 9 exato (|9999|<total>|)
        String spedIcms = mvc.perform(get("/api/v1/fiscal/obrigacoes/sped-efd-icms-ipi?competencia=" + competencia)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String[] spedLines = spedIcms.trim().split("\\r?\\n");
        assertThat(spedLines[0]).startsWith("|0000|018|");
        assertThat(spedIcms).contains("|0190|", "|0200|", "|C100|", "|C170|", "|C190|", "|E110|", "|H001|", "|9900|9999|1|");
        assertThat(spedLines[spedLines.length - 1]).isEqualTo("|9999|" + spedLines.length + "|");

        // 5. SPED EFD Contribuicoes e Sintegra
        String spedContrib = mvc.perform(get("/api/v1/fiscal/obrigacoes/sped-efd-contribuicoes?competencia=" + competencia)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(spedContrib).contains("|0000|006|", "|C100|", "|M200|", "|M600|", "|9999|");

        String sintegra = mvc.perform(get("/api/v1/fiscal/obrigacoes/sintegra?competencia=" + competencia)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(sintegra).contains("\n11", "\n50", "\n54", "\n90");

        // 6. Portal do Contador ZIP + Manifesto SHA-256
        byte[] zipBytes = mvc.perform(get("/api/v1/fiscal/portal-contador/pacote?competencia=" + competencia)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entries.put(entry.getName(), zis.readAllBytes());
            }
        }
        assertThat(entries.keySet()).anyMatch(k -> k.startsWith("xml-autorizados/") && k.endsWith(".xml"));
        assertThat(entries.keySet()).anyMatch(k -> k.startsWith("obrigacoes/SPED_EFD_ICMS_IPI_"));
        assertThat(entries.keySet()).contains("relatorio-conferencia.json", "MANIFEST_SHA256.txt");
        assertThat(new String(entries.get("MANIFEST_SHA256.txt"), StandardCharsets.UTF_8))
                .contains("relatorio-conferencia.json");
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
