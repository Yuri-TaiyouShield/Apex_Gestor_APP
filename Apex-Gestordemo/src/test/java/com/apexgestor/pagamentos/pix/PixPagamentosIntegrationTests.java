package com.apexgestor.pagamentos.pix;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Cliente;
import Model.Empresa;
import Model.Filial;
import Model.Perfil;
import Model.Usuario;
import Model.Venda;
import Model.VendaStatus;
import Repository.ClienteRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.PerfilRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import com.apexgestor.pagamentos.config.PagamentosProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = com.Apex.Apex_Gestordemo.ApexGestordemoApplication.class,
        properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.pagamentos.pix.webhook-hmac-secret=test-only-pix-webhook-hmac-key-32"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class PixPagamentosIntegrationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private PixBrCodeGenerator brCodeGenerator;

    @Autowired
    private PixWebhookSignatureVerifier signatureVerifier;

    @Autowired
    private PagamentosProperties pagamentosProperties;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private FilialRepository filialRepository;

    @Autowired
    private PerfilRepository perfilRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private VendaRepository vendaRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void brCodeCrc16CcittValidoEDetectaAdulteracao() {
        assertThat(PixBrCodeGenerator.calcularCrc16Ccitt("123456789")).isEqualTo("29B1");

        String payload = brCodeGenerator.gerarPayloadDinamico(
                "12345678000199",
                "Apex Gestor LTDA",
                "Brasilia",
                new BigDecimal("149.90"),
                "APEX12345678901234567890123456",
                null);

        assertThat(payload).startsWith("000201010212");
        assertThat(payload).contains("BR.GOV.BCB.PIX");
        assertThat(payload).contains("5303986");
        assertThat(payload).contains("5406149.90");
        assertThat(payload).contains("5802BR");
        assertThat(PixBrCodeGenerator.verificarCrc16(payload)).isTrue();

        String tampered = payload.substring(0, 20) + "X" + payload.substring(21);
        assertThat(PixBrCodeGenerator.verificarCrc16(tampered)).isFalse();
    }

    @Test
    void sandboxPixBloqueadoEmPerfilProd() {
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        PagamentosEnvironmentGuard prodGuard = new PagamentosEnvironmentGuard(prodEnv);
        PixSandboxSimulatorAdapter sandbox = new PixSandboxSimulatorAdapter(prodGuard);

        assertThatThrownBy(() -> prodGuard.assertSandboxAllowed("PIX"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prod");
        assertThatThrownBy(() -> sandbox.criarCobrancaDinamica(new PixProviderPort.ChargeCommand(
                1L, 1L, "APEX12345678901234567890123456", "chave", "Loja", "SP",
                new BigDecimal("10.00"), java.time.LocalDateTime.now().plusMinutes(10), "qr")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cicloCompletoPixCobrancaWebhookHmacIdempotenciaDevolucaoEIsolamentoTenant() throws Exception {
        String tokenCaixa = login("v5_caixa", "Apex@2026");
        String tokenGerente = login("v5_gerente", "Apex@2026");

        Usuario caixaUser = usuarioRepository.findByLogin("v5_caixa").orElseThrow();
        Cliente clienteTenant = clienteRepository.findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(
                        caixaUser.getEmpresaId(), caixaUser.getFilialId())
                .stream().findFirst().orElseThrow();
        Venda vendaTenant = new Venda();
        vendaTenant.setUsuario(caixaUser);
        vendaTenant.setCliente(clienteTenant);
        vendaTenant.setEmpresaId(caixaUser.getEmpresaId());
        vendaTenant.setFilialId(caixaUser.getFilialId());
        vendaTenant.setDataVenda(java.time.LocalDateTime.now());
        vendaTenant.setValorTotal(new BigDecimal("200.00"));
        vendaTenant.setDesconto(BigDecimal.ZERO);
        vendaTenant.setStatus(1);
        vendaTenant.setStatusOperacional(VendaStatus.AGUARDANDO_CAIXA);
        vendaTenant.setEstoqueMovimentado(false);
        vendaTenant.setVersion(0L);
        vendaTenant = vendaRepository.save(vendaTenant);

        String createBody = json.writeValueAsString(Map.of(
                "vendaId", vendaTenant.getIdVenda(),
                "clienteId", clienteTenant.getIdCliente(),
                "chavePix", "financeiro@apexgestor.local",
                "nomeRecebedor", "Apex Gestor Matriz",
                "cidadeRecebedor", "Brasilia",
                "valor", new BigDecimal("200.00"),
                "expiracaoSegundos", 3600,
                "idempotencyKey", "pix-idem-001"));

        MvcResult createdRes = mvc.perform(post("/api/v1/pagamentos/pix/cobrancas")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ATIVA"))
                .andExpect(jsonPath("$.valor").value(200.00))
                .andReturn();

        JsonNode created = json.readTree(createdRes.getResponse().getContentAsString());
        long cobrancaId = created.get("id").asLong();
        String txid = created.get("txid").asText();
        String qr = created.get("qrCodeCopiaECola").asText();
        assertThat(PixBrCodeGenerator.verificarCrc16(qr)).isTrue();

        // Replay idempotente
        MvcResult replayRes = mvc.perform(post("/api/v1/pagamentos/pix/cobrancas")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(json.readTree(replayRes.getResponse().getContentAsString()).get("id").asLong()).isEqualTo(cobrancaId);

        // Webhook com assinatura HMAC invalida deve falhar com 403
        String webhookPayload = json.writeValueAsString(Map.of(
                "txid", txid,
                "e2eId", "E12345678202612031730ABCDEF00001",
                "valorPago", new BigDecimal("200.00"),
                "pagadorNome", "Maria Silva",
                "pagadorDocumento", "12345678909",
                "webhookIdempotencyKey", "wh-pix-001"));

        mvc.perform(post("/api/v1/pagamentos/pix/webhook")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .header("X-Pix-Signature", "assinatura-invalida")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isForbidden());

        // Webhook com HMAC-SHA256 valido liquida a cobranca
        String canonical = txid + "|E12345678202612031730ABCDEF00001|200.00";
        String validHmac = signatureVerifier.computeHmacHex(
                pagamentosProperties.getPix().getWebhookHmacSecret(), canonical);

        mvc.perform(post("/api/v1/pagamentos/pix/webhook")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .header("X-Pix-Signature", "sha256=" + validHmac)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processado").value(true))
                .andExpect(jsonPath("$.duplicado").value(false))
                .andExpect(jsonPath("$.status").value("CONCLUIDA"));

        // Reenvio duplicado de webhook deve ser idempotente (duplicado = true)
        mvc.perform(post("/api/v1/pagamentos/pix/webhook")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .header("X-Pix-Signature", validHmac)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicado").value(true))
                .andExpect(jsonPath("$.status").value("CONCLUIDA"));

        // Devolucao parcial de 80.00 (CAIXA nao tem SALE_RETURN -> 403; GERENTE tem -> 201)
        String devParcial = json.writeValueAsString(Map.of(
                "valor", new BigDecimal("80.00"),
                "motivo", "Devolucao parcial item",
                "idempotencyKey", "dev-pix-1"));

        mvc.perform(post("/api/v1/pagamentos/pix/cobrancas/" + cobrancaId + "/devolucoes")
                        .header("Authorization", "Bearer " + tokenCaixa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(devParcial))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/pagamentos/pix/cobrancas/" + cobrancaId + "/devolucoes")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(devParcial))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONCLUIDA"))
                .andExpect(jsonPath("$.valor").value(80.00));

        // Devolucao excedente (> 120.00) deve ser rejeitada
        mvc.perform(post("/api/v1/pagamentos/pix/cobrancas/" + cobrancaId + "/devolucoes")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("150.00"),
                                "motivo", "Excesso"))))
                .andExpect(status().isBadRequest());

        // Devolucao restante (120.00) -> DEVOLVIDA_TOTAL
        mvc.perform(post("/api/v1/pagamentos/pix/cobrancas/" + cobrancaId + "/devolucoes")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("120.00"),
                                "motivo", "Saldo restante",
                                "idempotencyKey", "dev-pix-2"))))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/pagamentos/pix/cobrancas/" + cobrancaId)
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEVOLVIDA_TOTAL"))
                .andExpect(jsonPath("$.valorDevolvido").value(200.00));

        // Conciliacao
        mvc.perform(get("/api/v1/pagamentos/pix/conciliacao")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorTotalRecebido").isNumber())
                .andExpect(jsonPath("$.valorTotalDevolvido").isNumber());

        // Isolamento multi-tenant: usuario de outro tenant nao acessa cobranca do tenant A
        String tokenOutroTenant = criarUsuarioOutroTenantELogar("pix_other_tenant");
        mvc.perform(get("/api/v1/pagamentos/pix/cobrancas/" + cobrancaId)
                        .header("Authorization", "Bearer " + tokenOutroTenant))
                .andExpect(status().isNotFound());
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

    private String criarUsuarioOutroTenantELogar(String loginPrefix) throws Exception {
        String unique = loginPrefix + "_" + System.nanoTime();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa Isolada " + unique);
        emp.setStatus(1);
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setNome("Filial Isolada");
        fil.setCodigo("FIL2");
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        Perfil perfilGerente = perfilRepository.findByNome("GERENTE").orElseThrow();
        Usuario u = new Usuario();
        u.setNome("Gerente Isolado");
        u.setLogin(unique);
        u.setSenha(passwordEncoder.encode("Apex@2026"));
        u.setDataNascimento(LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setEmpresaId(emp.getIdEmpresa());
        u.setFilialId(fil.getIdFilial());
        u.setPerfil(perfilGerente);
        usuarioRepository.save(u);

        return login(unique, "Apex@2026");
    }
}
