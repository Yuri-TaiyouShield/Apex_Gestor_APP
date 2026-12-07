package com.apexgestor.fiscal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Empresa;
import Model.Filial;
import Model.Perfil;
import Model.Usuario;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.PerfilRepository;
import Repository.UsuarioRepository;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.provider.HomologacaoSimuladaAdapter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = ApexGestordemoApplication.class, properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.license.auto-trial-enabled=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class EmissaoFiscalAndDanfeTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired FilialRepository filialRepository;
    @Autowired PerfilRepository perfilRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired HomologacaoSimuladaAdapter simuladaAdapter;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void cicloCompletoNfeNfceIdempotenciaEventosContingenciaUfDanfeRbacETenantIsolation() throws Exception {
        String gerenteToken = login("v5_gerente");
        String vendedorToken = login("v5_vendedor");

        String cnpjFilial = jdbc.queryForObject("SELECT cnpj FROM filial WHERE id_filial=1", String.class);
        if (cnpjFilial == null || cnpjFilial.replaceAll("\\D", "").length() != 14) {
            cnpjFilial = "11222333000181";
            jdbc.update("UPDATE filial SET cnpj=? WHERE id_filial=1", cnpjFilial);
        }

        // 1. RBAC: vendedor NAO pode alterar configuracao fiscal nem subir certificado A1 (403)
        mvc.perform(put("/api/v1/fiscal/configuracao")
                        .header("Authorization", bearer(vendedorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("crt", 1, "uf", "SP"))))
                .andExpect(status().isForbidden());

        // Sem autenticacao -> 401
        mvc.perform(get("/api/v1/fiscal/notas")).andExpect(status().isUnauthorized());

        // 2. Configurar filial em HOMOLOGACAO_SIMULADA + subir certificado A1 real
        String cfgBody = json.writeValueAsString(Map.ofEntries(
                Map.entry("crt", 1),
                Map.entry("uf", "SP"),
                Map.entry("codigoMunicipioIbge", "3550308"),
                Map.entry("cidade", "Sao Paulo"),
                Map.entry("logradouro", "Av Paulista"),
                Map.entry("numero", "1000"),
                Map.entry("bairro", "Bela Vista"),
                Map.entry("cep", "01310100"),
                Map.entry("ambienteFiscal", "HOMOLOGACAO"),
                Map.entry("provedorFiscal", "HOMOLOGACAO_SIMULADA"),
                Map.entry("qrcodeVersao", "3.00"),
                Map.entry("habilitarReformaTributaria", false)));
        mvc.perform(put("/api/v1/fiscal/configuracao")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cfgBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provedorFiscal").value("HOMOLOGACAO_SIMULADA"))
                .andExpect(jsonPath("$.qrcodeVersao").value("3.00"));

        var p12 = TestPkcs12Helper.generateSelfSignedP12("FILIAL MATRIZ:" + cnpjFilial.replaceAll("\\D", ""), "apex_test_only_pwd", 90);
        MockMultipartFile pfxPart = new MockMultipartFile("file", "cert.p12", "application/x-pkcs12", p12.p12Bytes());
        mvc.perform(multipart("/api/v1/fiscal/certificados/a1")
                        .file(pfxPart)
                        .param("senha", "apex_test_only_pwd")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ativo").value(true));

        // 3. Emitir NF-e 55 com Idempotency-Key -> AUTORIZADA
        String idempKey = "nfe-" + UUID.randomUUID();
        String nfeReq = json.writeValueAsString(Map.ofEntries(
                Map.entry("modelo", "55"),
                Map.entry("naturezaOperacao", "VENDA DE MERCADORIA"),
                Map.entry("destinatario", Map.of(
                        "cpfCnpj", "12345678909",
                        "nomeRazao", "Consumidor NFe Teste",
                        "indIeDest", 9,
                        "uf", "SP",
                        "codigoMunicipioIbge", "3550308",
                        "cidade", "Sao Paulo",
                        "logradouro", "Rua Teste",
                        "numero", "50",
                        "bairro", "Centro",
                        "cep", "01001000")),
                Map.entry("itens", List.of(Map.of(
                        "codigoProduto", "PROD-NFE-1",
                        "descricao", "Notebook Corporativo",
                        "ncm", "84713012",
                        "cfop", "5102",
                        "unidade", "UN",
                        "quantidade", new BigDecimal("1.0000"),
                        "valorUnitario", new BigDecimal("2500.0000")))),
                Map.entry("pagamentos", List.of(Map.of(
                        "meioPagamentoSefaz", "17",
                        "valorPago", new BigDecimal("2500.00"))))));

        String resp1 = mvc.perform(post("/api/v1/fiscal/notas/emitir")
                        .header("Authorization", bearer(gerenteToken))
                        .header("Idempotency-Key", idempKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nfeReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusSefaz").value("AUTORIZADA"))
                .andExpect(jsonPath("$.modelo").value("55"))
                .andExpect(jsonPath("$.numeroProtocolo").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        JsonNode nfeNode = json.readTree(resp1);
        long idNfe = nfeNode.get("idNfSaida").asLong();
        long numNfe = nfeNode.get("numero").asLong();
        assertThat(nfeNode.get("chaveAcesso").asText()).hasSize(44);

        // Repeticao com mesma Idempotency-Key nao duplica nota nem consome novo numero
        String respReplay = mvc.perform(post("/api/v1/fiscal/notas/emitir")
                        .header("Authorization", bearer(gerenteToken))
                        .header("Idempotency-Key", idempKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nfeReq))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(respReplay).get("idNfSaida").asLong()).isEqualTo(idNfe);
        assertThat(json.readTree(respReplay).get("numero").asLong()).isEqualTo(numNfe);

        // 4. Download DANFE A4 PDF (%PDF-) e XML assinado
        byte[] danfeA4 = mvc.perform(get("/api/v1/fiscal/notas/" + idNfe + "/danfe")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(danfeA4, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        String xmlNfe = mvc.perform(get("/api/v1/fiscal/notas/" + idNfe + "/xml")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(xmlNfe).contains("<nfeProc", "<Signature", "<protNFe");

        // 5. Carta de Correcao (110110) e Cancelamento (110111)
        mvc.perform(post("/api/v1/fiscal/notas/" + idNfe + "/carta-correcao")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("correcao", "Correcao de endereco de entrega conforme pedido"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoEvento").value("110110"))
                .andExpect(jsonPath("$.statusSefaz").value("HOMOLOGADO"));

        mvc.perform(post("/api/v1/fiscal/notas/" + idNfe + "/cancelar")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("justificativa", "Cancelamento por desistencia do comprador"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoEvento").value("110111"))
                .andExpect(jsonPath("$.statusSefaz").value("HOMOLOGADO"));

        mvc.perform(get("/api/v1/fiscal/notas/" + idNfe)
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusSefaz").value("CANCELADA"));

        // 6. NFC-e 65 em contingencia OFFLINE_NFCE (tpEmis=9) -> Outbox -> Retransmissao -> DANFE 80mm + ESC/POS
        String nfceContReq = json.writeValueAsString(Map.ofEntries(
                Map.entry("modelo", "65"),
                Map.entry("tipoEmissao", "OFFLINE_NFCE"),
                Map.entry("justificativaContingencia", "Queda de link de internet no caixa PDV"),
                Map.entry("idempotencyKey", "nfce-" + UUID.randomUUID()),
                Map.entry("itens", List.of(Map.of(
                        "codigoProduto", "BALCAO-1",
                        "descricao", "Cafe Expresso",
                        "ncm", "09012100",
                        "cfop", "5102",
                        "unidade", "UN",
                        "quantidade", new BigDecimal("2.0000"),
                        "valorUnitario", new BigDecimal("8.5000"))))));
        String nfceResp = mvc.perform(post("/api/v1/fiscal/notas/emitir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nfceContReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusSefaz").value("CONTINGENCIA"))
                .andExpect(jsonPath("$.tipoEmissao").value(9))
                .andExpect(jsonPath("$.qrcodeVersao").value("3.00"))
                .andReturn().getResponse().getContentAsString();
        long idNfce = json.readTree(nfceResp).get("idNfSaida").asLong();

        byte[] danfe80mm = mvc.perform(get("/api/v1/fiscal/notas/" + idNfce + "/danfe?larguraMm=80")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(danfe80mm, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        try (var reader = new org.openpdf.text.pdf.PdfReader(danfe80mm)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            String nfcePdfText = new org.openpdf.text.pdf.parser.PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(nfcePdfText).contains("R$ 17,00", "QR Code NFC-e");
        }

        byte[] escPos = mvc.perform(get("/api/v1/fiscal/notas/" + idNfce + "/escpos")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(escPos, java.nio.charset.Charset.forName("IBM850")))
                .contains("EMITIDA EM CONTINGENCIA", "QRCODE:", "R$ 17,00");

        // Retransmitir contingencia -> AUTORIZADA
        mvc.perform(post("/api/v1/fiscal/contingencia/outbox/" + idNfce + "/reenviar")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TRANSMITIDA"));

        // 7. Regra legal UF: EPEC (tpEmis=4) bloqueado em PR
        mvc.perform(put("/api/v1/fiscal/configuracao")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("uf", "PR"))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/fiscal/contingencia/ativar")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "tipoContingencia", "EPEC",
                                "motivo", "Tentativa de EPEC em UF que veda"))))
                .andExpect(status().isBadRequest());

        // Restaura UF SP
        mvc.perform(put("/api/v1/fiscal/configuracao")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("uf", "SP"))))
                .andExpect(status().isOk());

        // 8. Inutilizacao de numeracao
        mvc.perform(post("/api/v1/fiscal/inutilizar")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "modelo", "55",
                                "serie", 1,
                                "numeroInicial", 900,
                                "numeroFinal", 905,
                                "justificativa", "Inutilizacao de faixa pulada em teste operacional"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusSefaz").value("HOMOLOGADA"));

        // 9. Fail-closed: HomologacaoSimuladaAdapter bloqueado em PRODUCAO (tpAmb=1)
        assertThatThrownBy(() -> simuladaAdapter.assertAllowed(AmbienteFiscal.PRODUCAO))
                .isInstanceOf(IllegalStateException.class);

        // 10. Tenant isolation: usuario de outra empresa nao acessa nota da empresa 1
        String outroTenantToken = criarUsuarioOutroTenantELogar();
        mvc.perform(get("/api/v1/fiscal/notas/" + idNfe)
                        .header("Authorization", bearer(outroTenantToken)))
                .andExpect(status().isBadRequest());
    }

    private String criarUsuarioOutroTenantELogar() throws Exception {
        Empresa emp2 = new Empresa();
        emp2.setRazaoSocial("Empresa Isolada Fiscal 2 Ltda");
        emp2.setCnpj("44555666000199");
        emp2 = empresaRepository.save(emp2);

        Filial fil2 = new Filial();
        fil2.setEmpresa(emp2);
        fil2.setNome("Filial 2");
        fil2.setCnpj("44555666000199");
        fil2 = filialRepository.save(fil2);

        Perfil adminPerfil = perfilRepository.findAll().stream()
                .filter(p -> "GERENTE".equalsIgnoreCase(p.getNome()))
                .findFirst()
                .orElseThrow();
        String login = "fiscal_tenant2_" + UUID.randomUUID().toString().substring(0, 6);
        Usuario u = new Usuario();
        u.setNome("Gerente Tenant 2");
        u.setLogin(login);
        u.setSenha(passwordEncoder.encode("Apex@2026"));
        u.setDataNascimento(java.time.LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setEmpresaId(emp2.getIdEmpresa());
        u.setFilialId(fil2.getIdFilial());
        u.setPerfil(adminPerfil);
        usuarioRepository.save(u);
        return login(login);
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
