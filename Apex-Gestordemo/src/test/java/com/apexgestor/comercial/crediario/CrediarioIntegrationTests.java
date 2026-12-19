package com.apexgestor.comercial.crediario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.apexgestor.comercial.config.ComercialEnvironmentGuard;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
        "apex.security.require-auth=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class CrediarioIntegrationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CrediarioCalculoEngine calculoEngine;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private FilialRepository filialRepository;

    @Autowired
    private PerfilRepository perfilRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void limitesLegaisCdcESandboxBloqueadoEmProd() {
        assertThatThrownBy(() -> calculoEngine.validarParametrosLegais(
                new BigDecimal("1.00"), new BigDecimal("2.50")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2%");

        assertThatThrownBy(() -> calculoEngine.validarParametrosLegais(
                new BigDecimal("1.50"), new BigDecimal("2.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1%");

        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        ComercialEnvironmentGuard guard = new ComercialEnvironmentGuard(prodEnv);
        assertThatThrownBy(() -> guard.assertSandboxAllowed("Bureau de Credito"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cicloCrediarioLimiteBloqueioRenegociacaoInadimplenciaECarnePdf() throws Exception {
        String tokenGerente = login("v5_gerente", "Apex@2026");
        long clienteId = 7001L;

        // 1. Define limite de R$ 1.000,00
        mvc.perform(put("/api/v1/comercial/crediario/limites")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteId,
                                "limiteCredito", new BigDecimal("1000.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limiteCredito").value(1000.00))
                .andExpect(jsonPath("$.saldoDisponivel").value(1000.00));

        // 2. Consulta bureau com base legal LGPD
        mvc.perform(post("/api/v1/comercial/crediario/analise-credito")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteId,
                                "documentoCpfCnpj", "12345678909",
                                "valorPretendido", new BigDecimal("600.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ultimaAnaliseStatus").value("APROVADA"))
                .andExpect(jsonPath("$.baseLegalLgpd").value("PROTECAO_AO_CREDITO_LGPD_ART_7_X"));

        // 3. Tentativa acima do limite (1200 > 1000) deve ser bloqueada
        mvc.perform(post("/api/v1/comercial/crediario/contratos")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteId,
                                "valorPrincipal", new BigDecimal("1200.00"),
                                "quantidadeParcelas", 4))))
                .andExpect(status().isBadRequest());

        // 4. Bloqueio impede contratacao e gera auditoria; desbloqueio libera
        mvc.perform(post("/api/v1/comercial/crediario/limites/" + clienteId + "/bloqueio")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "bloqueado", true,
                                "motivo", "Suspeita documental"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bloqueado").value(true));

        mvc.perform(post("/api/v1/comercial/crediario/contratos")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteId,
                                "valorPrincipal", new BigDecimal("600.00"),
                                "quantidadeParcelas", 3))))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/comercial/crediario/limites/" + clienteId + "/bloqueio")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "bloqueado", false,
                                "motivo", "Documentacao validada"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bloqueado").value(false));

        mvc.perform(get("/api/v1/comercial/crediario/limites/" + clienteId + "/auditoria-bloqueios")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 5. Cria contrato vencido no passado para testar inadimplencia, baixa e renegociacao
        MvcResult contratoRes = mvc.perform(post("/api/v1/comercial/crediario/contratos")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("clienteId", clienteId),
                                Map.entry("vendaId", 9001),
                                Map.entry("valorPrincipal", new BigDecimal("600.00")),
                                Map.entry("valorEntrada", new BigDecimal("100.00")),
                                Map.entry("quantidadeParcelas", 2),
                                Map.entry("taxaJurosMensalPct", BigDecimal.ZERO),
                                Map.entry("jurosMoraMensalPct", new BigDecimal("1.00")),
                                Map.entry("multaAtrasoPct", new BigDecimal("2.00")),
                                Map.entry("primeiroVencimento", LocalDate.now().minusDays(15).toString()),
                                Map.entry("idempotencyKey", "cred-idem-01")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorFinanciado").value(500.00))
                .andExpect(jsonPath("$.parcelas.length()").value(2))
                .andReturn();

        JsonNode contratoNode = json.readTree(contratoRes.getResponse().getContentAsString());
        long contratoId = contratoNode.get("id").asLong();
        long parcela1Id = contratoNode.get("parcelas").get(0).get("id").asLong();

        // 6. Carne PDF valido (%PDF-)
        MvcResult pdfRes = mvc.perform(get("/api/v1/comercial/crediario/contratos/" + contratoId + "/carne.pdf")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andReturn();
        byte[] pdfBytes = pdfRes.getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        // 7. Relatorio de inadimplencia lista a parcela vencida com encargos
        mvc.perform(get("/api/v1/comercial/crediario/inadimplencia")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalParcelasEmAtraso").value(1));

        // 8. Baixa parcial na parcela 1
        mvc.perform(post("/api/v1/comercial/crediario/parcelas/" + parcela1Id + "/baixar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valorPago", new BigDecimal("100.00"),
                                "formaPagamento", "PIX"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PARCIAL"));

        // 9. Renegociacao atomica encerra parcelas abertas do contrato antigo e gera novo contrato
        MvcResult renegRes = mvc.perform(post("/api/v1/comercial/crediario/contratos/" + contratoId + "/renegociar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "novasParcelas", 4,
                                "taxaJurosMensalPct", BigDecimal.ZERO,
                                "observacao", "Acordo cliente",
                                "idempotencyKey", "reneg-idem-01"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.renegociacaoRefId").value(contratoId))
                .andExpect(jsonPath("$.parcelas.length()").value(4))
                .andReturn();

        long novoContratoId = json.readTree(renegRes.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/v1/comercial/crediario/contratos/" + contratoId)
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RENEGOCIADO"))
                .andExpect(jsonPath("$.renegociacaoRefId").value(novoContratoId))
                .andExpect(jsonPath("$.parcelas[0].status").value("RENEGOCIADA"))
                .andExpect(jsonPath("$.parcelas[1].status").value("RENEGOCIADA"));

        // 10. Isolamento multi-tenant
        String tokenOutro = criarUsuarioOutroTenantELogar("cred_other");
        mvc.perform(get("/api/v1/comercial/crediario/contratos/" + novoContratoId)
                        .header("Authorization", "Bearer " + tokenOutro))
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

    private String criarUsuarioOutroTenantELogar(String prefix) throws Exception {
        String unique = prefix + "_" + System.nanoTime();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa " + unique);
        emp.setStatus(1);
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setNome("Filial " + unique);
        fil.setCodigo("FILX");
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        Perfil perfilGerente = perfilRepository.findByNome("GERENTE").orElseThrow();
        Usuario u = new Usuario();
        u.setNome("Gerente " + unique);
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
