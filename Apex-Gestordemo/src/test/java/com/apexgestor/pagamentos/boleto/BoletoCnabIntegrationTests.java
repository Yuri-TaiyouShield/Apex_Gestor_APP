package com.apexgestor.pagamentos.boleto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
class BoletoCnabIntegrationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private FebrabanCodigoBarrasCalculator calculator;

    @Autowired
    private BoletoBancoAdapters bancoAdapters;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void codigoBarras44ELinhaDigitavel47FebrabanValidadosParaMultiplosBancos() {
        assertThat(calculator.calcularFatorVencimento(LocalDate.of(2025, 2, 22))).isEqualTo("1000");
        assertThat(calculator.calcularFatorVencimento(LocalDate.of(2025, 2, 21))).isEqualTo("9999");

        for (String banco : List.of("001", "033", "237", "341", "756", "104")) {
            String campoLivre = bancoAdapters.resolve(banco).montarCampoLivre(
                    "1234", "567890", "09", "1234567", "000012345");
            var res = calculator.calcular(banco, LocalDate.of(2026, 12, 31), new BigDecimal("350.45"), campoLivre);

            assertThat(res.codigoBarras44()).hasSize(44).containsOnlyDigits();
            assertThat(res.linhaDigitavel47()).hasSize(47).containsOnlyDigits();
            assertThat(calculator.validarCodigoBarras(res.codigoBarras44())).isTrue();
            assertThat(calculator.validarLinhaDigitavel(res.linhaDigitavel47())).isTrue();
        }
    }

    @Test
    void cnab240ECnab400RoundTripRemessaRetornoIdempotente() throws Exception {
        String tokenGerente = login("v5_gerente", "Apex@2026");

        // Emite 2 boletos do Itau (341) para CNAB240
        long b1 = emitirBoleto(tokenGerente, "341", "10000001", "DOC-240-1", "CNAB240", "450.00");
        long b2 = emitirBoleto(tokenGerente, "341", "10000002", "DOC-240-2", "CNAB240", "180.00");

        // Gera Remessa CNAB 240
        MvcResult rem240Res = mvc.perform(post("/api/v1/pagamentos/boletos/cnab/remessa")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBanco", "341",
                                "formato", "CNAB240",
                                "boletoIds", List.of(b1, b2)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.formato").value("CNAB240"))
                .andExpect(jsonPath("$.quantidadeRegistros").value(2))
                .andReturn();

        String rem240Content = json.readTree(rem240Res.getResponse().getContentAsString())
                .get("conteudoArquivo").asText();
        for (String line : rem240Content.split("\n")) {
            assertThat(line).hasSize(240);
        }

        // Verifica que os boletos passaram para REGISTRADO
        mvc.perform(get("/api/v1/pagamentos/boletos/" + b1)
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REGISTRADO"));

        // Monta retorno CNAB 240 real (T + U): b1 liquidado (06), b2 rejeitado (03)
        String ret240 = buildCnab240Retorno("341",
                new RetornoSpec("10000001", "06", 45000L, "03122026", ""),
                new RetornoSpec("10000002", "03", 0L, "03122026", "09"));

        mvc.perform(post("/api/v1/pagamentos/boletos/cnab/retorno")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBanco", "341",
                                "formato", "CNAB240",
                                "nomeArquivo", "RET_341_240.ret",
                                "conteudoArquivo", ret240))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicado").value(false))
                .andExpect(jsonPath("$.quantidadeLiquidados").value(1))
                .andExpect(jsonPath("$.quantidadeRejeitados").value(1));

        // Reprocessamento do mesmo arquivo retorno e idempotente
        mvc.perform(post("/api/v1/pagamentos/boletos/cnab/retorno")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBanco", "341",
                                "formato", "CNAB240",
                                "nomeArquivo", "RET_341_240.ret",
                                "conteudoArquivo", ret240))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicado").value(true));

        mvc.perform(get("/api/v1/pagamentos/boletos/" + b1).header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LIQUIDADO"))
                .andExpect(jsonPath("$.valorPago").value(450.00));
        mvc.perform(get("/api/v1/pagamentos/boletos/" + b2).header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJEITADO"));

        // Round-trip CNAB 400 (Bradesco 237)
        long b400 = emitirBoleto(tokenGerente, "237", "20000001", "DOC-400-1", "CNAB400", "299.90");
        MvcResult rem400Res = mvc.perform(post("/api/v1/pagamentos/boletos/cnab/remessa")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBanco", "237",
                                "formato", "CNAB400",
                                "boletoIds", List.of(b400)))))
                .andExpect(status().isCreated())
                .andReturn();

        String rem400Content = json.readTree(rem400Res.getResponse().getContentAsString())
                .get("conteudoArquivo").asText();
        for (String line : rem400Content.split("\n")) {
            assertThat(line).hasSize(400);
        }

        String ret400 = buildCnab400Retorno("237", "20000001", "06", 29990L, "031226");
        mvc.perform(post("/api/v1/pagamentos/boletos/cnab/retorno")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBanco", "237",
                                "formato", "CNAB400",
                                "nomeArquivo", "RET_237_400.ret",
                                "conteudoArquivo", ret400))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeLiquidados").value(1));

        mvc.perform(get("/api/v1/pagamentos/boletos/" + b400).header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LIQUIDADO"))
                .andExpect(jsonPath("$.valorPago").value(299.90));
    }

    private long emitirBoleto(
            String token, String banco, String nossoNumero, String doc, String formato, String valor) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/pagamentos/boletos")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("codigoBanco", banco),
                                Map.entry("agencia", "1234"),
                                Map.entry("contaCorrente", "56789"),
                                Map.entry("carteira", "109"),
                                Map.entry("nossoNumero", nossoNumero),
                                Map.entry("numeroDocumento", doc),
                                Map.entry("cnabFormato", formato),
                                Map.entry("valorNominal", new BigDecimal(valor)),
                                Map.entry("dataVencimento", LocalDate.now().plusDays(15).toString()),
                                Map.entry("pagadorNome", "Cliente Boleto Teste"),
                                Map.entry("pagadorDocumento", "12345678909"),
                                Map.entry("beneficiarioNome", "Apex Gestor LTDA"),
                                Map.entry("beneficiarioDocumento", "12345678000199")))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = json.readTree(res.getResponse().getContentAsString());
        assertThat(node.get("codigoBarras").asText()).hasSize(44);
        assertThat(node.get("linhaDigitavelNumerica").asText()).hasSize(47);
        return node.get("id").asLong();
    }

    private record RetornoSpec(String nossoNumero, String ocorrencia, long valorPagoCents, String data, String motivo) {
    }

    private String buildCnab240Retorno(String banco, RetornoSpec... specs) {
        StringBuilder sb = new StringBuilder();
        sb.append(pad240(banco + "00000")).append("\n");
        for (RetornoSpec s : specs) {
            StringBuilder segT = new StringBuilder(" ".repeat(240));
            put(segT, 0, banco);
            put(segT, 3, "0001");
            put(segT, 7, "3");
            put(segT, 13, "T");
            put(segT, 15, s.ocorrencia);
            put(segT, 37, s.nossoNumero);
            put(segT, 81, String.format("%015d", s.valorPagoCents));
            put(segT, 213, s.motivo);
            sb.append(segT).append("\n");

            StringBuilder segU = new StringBuilder(" ".repeat(240));
            put(segU, 0, banco);
            put(segU, 3, "0001");
            put(segU, 7, "3");
            put(segU, 13, "U");
            put(segU, 15, s.ocorrencia);
            put(segU, 77, String.format("%015d", s.valorPagoCents));
            put(segU, 137, s.data);
            sb.append(segU).append("\n");
        }
        sb.append(pad240(banco + "99999"));
        return sb.toString();
    }

    private String buildCnab400Retorno(
            String banco, String nossoNumero, String ocorrencia, long valorPagoCents, String dataDdMmYy) {
        StringBuilder header = new StringBuilder(" ".repeat(400));
        put(header, 0, "02RETORNO");
        put(header, 76, banco);
        StringBuilder det = new StringBuilder(" ".repeat(400));
        put(det, 0, "1");
        put(det, 62, nossoNumero);
        put(det, 108, ocorrencia);
        put(det, 110, dataDdMmYy);
        put(det, 126, String.format("%013d", valorPagoCents));
        put(det, 253, String.format("%013d", valorPagoCents));
        StringBuilder trailer = new StringBuilder(" ".repeat(400));
        put(trailer, 0, "9");
        return header + "\n" + det + "\n" + trailer;
    }

    private String pad240(String prefix) {
        return prefix + " ".repeat(240 - prefix.length());
    }

    private void put(StringBuilder sb, int start, String value) {
        for (int i = 0; i < value.length() && (start + i) < sb.length(); i++) {
            sb.setCharAt(start + i, value.charAt(i));
        }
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
