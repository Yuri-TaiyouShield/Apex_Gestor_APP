package com.apexgestor.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import DTO.ConsentimentoRequestDTO;
import DTO.TitularDataRequestDTO;
import Model.Cliente;
import Model.Despesa;
import Model.Endereco;
import Model.FinancialDigitalDocument;
import Model.FinancialDocumentDeliveryOutbox;
import Model.Fornecedor;
import Model.Menu;
import Model.Perfil;
import Model.TipoDespesa;
import Model.Usuario;
import Repository.ClienteRepository;
import Repository.DespesaRepository;
import Repository.EnderecoRepository;
import Repository.FinancialDigitalDocumentRepository;
import Repository.FinancialDocumentDeliveryOutboxRepository;
import Repository.FornecedorRepository;
import Repository.MenuRepository;
import Repository.PerfilRepository;
import Repository.TipoDespesaRepository;
import Repository.UsuarioRepository;
import Service.ClienteService;
import Service.ConsentimentoPrivacidadeService;
import Service.DireitosTitularService;
import Service.EnderecoService;
import Service.FinanceiroService;
import Service.FinancialDocumentDeliveryService;
import Service.FornecedorService;
import Service.JwtTokenService;
import Service.UsuarioService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.apexgestor.shared.web.TenantContextMissingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "apex.license.enforcement.enabled=true",
                "apex.license.catalog=LIC-TENANT-A|all|3|30|PREMIUM|BASIC_PRICING,FINANCIAL_CORE|tenant-a|101;LIC-TENANT-B|all|3|30|PREMIUM|BASIC_PRICING,FINANCIAL_CORE|tenant-b|202;LIC-DESKTOP-ONLY|desktop|1|30|ESSENTIAL|BASIC_PRICING|tenant-desk|303",
                "apex.security.rate-limit.enabled=false"
        })
@ActiveProfiles("test")
@AutoConfigureMockMvc
class MultiTenantIdorSecurityTests {

    private static final AtomicLong SEQ = new AtomicLong(50_000L);

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private ClienteService clienteService;
    @Autowired private FornecedorService fornecedorService;
    @Autowired private UsuarioService usuarioService;
    @Autowired private EnderecoService enderecoService;
    @Autowired private FinanceiroService financeiroService;
    @Autowired private ConsentimentoPrivacidadeService consentimentoService;
    @Autowired private DireitosTitularService direitosTitularService;
    @Autowired private FinancialDocumentDeliveryService deliveryService;

    @Autowired private ClienteRepository clienteRepository;
    @Autowired private FornecedorRepository fornecedorRepository;
    @Autowired private EnderecoRepository enderecoRepository;
    @Autowired private TipoDespesaRepository tipoDespesaRepository;
    @Autowired private DespesaRepository despesaRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private MenuRepository menuRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private FinancialDigitalDocumentRepository financialDocumentRepository;
    @Autowired private FinancialDocumentDeliveryOutboxRepository outboxRepository;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void tenantDonoNaoPodeMutarPerfisOuMenusGlobaisEnquantoSysadminConsegueEGetPreservado() throws Exception {
        activateLicense("LIC-TENANT-A", "dev-sec-a", "web-client");

        Perfil globalPerfil = new Perfil();
        globalPerfil.setNome("PERFIL_TESTE_" + SEQ.incrementAndGet());
        globalPerfil.setStatus(1);
        globalPerfil = perfilRepository.save(globalPerfil);

        Menu globalMenu = new Menu();
        globalMenu.setNome("Menu Teste " + SEQ.incrementAndGet());
        globalMenu.setLink("/teste-sec");
        globalMenu.setIcone("shield");
        globalMenu.setExibir(1);
        globalMenu = menuRepository.save(globalMenu);

        String donoToken = token(1001L, "dono_a", "ROLE_DONO", 101L, 1L);
        String sysadminToken = token(1002L, "sysadmin", "ROLE_SYSADMIN", 101L, 1L);

        // GET continua acessivel para ROLE_DONO autorizado
        mvc.perform(get("/api/perfis")
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/menus")
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isOk());

        // Mutacoes por ROLE_DONO devem retornar 403 Forbidden
        mvc.perform(post("/api/perfis")
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nome", "PERFIL_TENANT_FORJADO", "status", 1))))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/perfis/{id}", globalPerfil.getIdPerfil())
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nome", "VENDEDOR_ALTERADO", "status", 1))))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/perfis/{id}/desativar", globalPerfil.getIdPerfil())
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/perfis/{p}/menus/{m}", globalPerfil.getIdPerfil(), globalMenu.getIdMenu())
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        mvc.perform(delete("/api/perfis/{p}/menus/{m}", globalPerfil.getIdPerfil(), globalMenu.getIdMenu())
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/menus")
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nome", "Menu Hack", "link", "/hack", "exibir", 1))))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/menus/{id}", globalMenu.getIdMenu())
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nome", "Menu Hijack", "link", "/hijack", "exibir", 0))))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/menus/{id}/desativar", globalMenu.getIdMenu())
                        .header("Authorization", bearer(donoToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        // SYSADMIN consegue mutar normalmente
        mvc.perform(put("/api/menus/{id}", globalMenu.getIdMenu())
                        .header("Authorization", bearer(sysadminToken))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-sec-a")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nome", "Menu Sysadmin", "link", "/sys", "exibir", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Menu Sysadmin"));
    }

    @Test
    void contextoTenantNuloFalhaFechadoComTenantContextMissingENuncaGravaEm1L() {
        long beforeClientes = clienteRepository.count();
        long beforeFornecedores = fornecedorRepository.count();
        long beforeUsuarios = usuarioRepository.count();

        Cliente cliente = novoCliente(null, null);
        assertThatThrownBy(() -> clienteService.salvar(cliente, null, 1L))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> clienteService.salvar(cliente, 1L, null))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> clienteService.listarTodos(null, 1L))
                .isInstanceOf(TenantContextMissingException.class);

        Fornecedor fornecedor = novoFornecedor(null, null);
        assertThatThrownBy(() -> fornecedorService.salvar(fornecedor, null, 1L))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> fornecedorService.salvar(fornecedor, 1L, null))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> fornecedorService.listarTodos(1L, null))
                .isInstanceOf(TenantContextMissingException.class);

        Usuario usuario = new Usuario();
        usuario.setNome("Sem Tenant");
        usuario.setLogin("sem_tenant_" + SEQ.incrementAndGet());
        usuario.setSenha("Apex@2026Seguro");
        assertThatThrownBy(() -> usuarioService.salvar(usuario, null, 1L))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> usuarioService.salvar(usuario, 1L, null))
                .isInstanceOf(TenantContextMissingException.class);

        Endereco endereco = novoEndereco(null, null);
        assertThatThrownBy(() -> enderecoService.salvar(endereco, null, 1L))
                .isInstanceOf(TenantContextMissingException.class);

        assertThat(clienteRepository.count()).isEqualTo(beforeClientes);
        assertThat(fornecedorRepository.count()).isEqualTo(beforeFornecedores);
        assertThat(usuarioRepository.count()).isEqualTo(beforeUsuarios);
    }

    @Test
    void bloqueiaIdorCrossTenantEmClientesEnderecosDespesasEOutboxDlq() throws Exception {
        activateLicense("LIC-TENANT-A", "dev-idor-a", "web-client");
        activateLicense("LIC-TENANT-B", "dev-idor-b", "web-client");

        Cliente clienteA = clienteService.salvar(novoCliente(101L, 1L), 101L, 1L);
        Endereco enderecoA = enderecoRepository.save(novoEndereco(101L, 1L));
        TipoDespesa tipoA = new TipoDespesa();
        tipoA.setNome("Energia " + SEQ.incrementAndGet());
        tipoA.setStatus(1);
        tipoA = financeiroService.salvarTipoDespesa(tipoA, 101L, 1L);
        Despesa despesaA = new Despesa();
        despesaA.setDescricao("Conta Luz Tenant A");
        despesaA.setValor(new BigDecimal("199.90"));
        despesaA.setDataVencimento(LocalDate.now().plusDays(5));
        despesaA.setStatus(1);
        despesaA.setTipoDespesa(tipoA);
        despesaA = financeiroService.salvarDespesa(despesaA, 101L, 1L);

        // Tenant B nao consegue consultar nem alterar cliente de Tenant A via HTTP (404)
        String tokenB = token(2002L, "dono_b", "ROLE_DONO", 202L, 1L);
        mvc.perform(get("/api/clientes/{id}", clienteA.getIdCliente())
                        .header("Authorization", bearer(tokenB))
                        .header("X-Apex-License-Key", "LIC-TENANT-B")
                        .header("X-Apex-Device-Fingerprint", "dev-idor-b")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/enderecos/{id}", enderecoA.getIdEndereco())
                        .header("Authorization", bearer(tokenB))
                        .header("X-Apex-License-Key", "LIC-TENANT-B")
                        .header("X-Apex-Device-Fingerprint", "dev-idor-b")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isNotFound());

        // Servicos EnderecoService e FinanceiroService bloqueiam update com ID de outro tenant
        Endereco hijackEnd = novoEndereco(202L, 1L);
        hijackEnd.setIdEndereco(enderecoA.getIdEndereco());
        assertThatThrownBy(() -> enderecoService.salvar(hijackEnd, 202L, 1L))
                .isInstanceOf(EntityNotFoundException.class);

        Despesa hijackDesp = new Despesa();
        hijackDesp.setIdDespesa(despesaA.getIdDespesa());
        hijackDesp.setDescricao("Hijack");
        hijackDesp.setValor(BigDecimal.ONE);
        hijackDesp.setDataVencimento(LocalDate.now());
        hijackDesp.setStatus(1);
        hijackDesp.setTipoDespesa(tipoA);
        assertThatThrownBy(() -> financeiroService.salvarDespesa(hijackDesp, 202L, 1L))
                .isInstanceOf(EntityNotFoundException.class);

        // Outbox DLQ reprocessamento exige escopo de tenant
        FinancialDigitalDocument doc = new FinancialDigitalDocument();
        doc.setTipoDocumento("BALANCO");
        doc.setFuncionarioNome("Analista Teste");
        doc.setFuncionarioEmail("analista@apex.local");
        doc.setCargoAssinanteObrigatorio("CONTADOR");
        doc.setConteudo("{}");
        doc.setConteudoHash("abc123");
        doc.setStatus("SIGNED");
        doc.setGeradoPor("sys");
        doc.setGeradoEm(LocalDateTime.now());
        doc.setEmpresaId(101L);
        doc.setFilialId(1L);
        doc = financialDocumentRepository.save(doc);

        FinancialDocumentDeliveryOutbox outbox = new FinancialDocumentDeliveryOutbox();
        outbox.setDocument(doc);
        outbox.setStatus("DEAD_LETTER");
        outbox.setQueuedBy("sys");
        outbox.setQueuedAt(LocalDateTime.now());
        outbox.setAttempts(5);
        outbox.setEmpresaId(101L);
        outbox.setFilialId(1L);
        outbox = outboxRepository.save(outbox);
        Long outboxId = outbox.getIdFinancialDocumentOutbox();

        assertThatThrownBy(() -> deliveryService.reprocessDeadLetter(outboxId))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> deliveryService.reprocessDeadLetter(outboxId, 202L, 1L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void consentimentoSemTenantOuCrossTenantERejeitadoEDireitosTitularValidaPropriedade() throws Exception {
        Cliente clienteA = clienteService.salvar(novoCliente(101L, 1L), 101L, 1L);
        String tokenB = token(2003L, "dono_b_lgpd", "ROLE_DONO", 202L, 1L);
        String tokenA = token(1003L, "dono_a_lgpd", "ROLE_DONO", 101L, 1L);

        // Sem autenticacao -> 401
        mvc.perform(post("/api/privacy/consents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "titularId", String.valueOf(clienteA.getIdCliente()),
                                "tipoTitular", "CLIENTE",
                                "versao", "2026-01"))))
                .andExpect(status().isUnauthorized());

        // Servico sem tenant -> TenantContextMissingException
        ConsentimentoRequestDTO consentDto = new ConsentimentoRequestDTO(
                String.valueOf(clienteA.getIdCliente()), "CLIENTE", clienteA.getCpfCnpj(),
                "COMUNICACAO_COMERCIAL", "2026-01", "WEB");
        assertThatThrownBy(() -> consentimentoService.registrar(consentDto, new MockHttpServletRequest()))
                .isInstanceOf(TenantContextMissingException.class);

        // Token sem empresaId/filialId -> 403 TENANT_CONTEXT_MISSING
        String tokenSemTenant = jwtTokenService.issueAccessToken(
                9900L, "Sem Tenant", "sem_tenant", List.of("ROLE_DONO"), null, null, Duration.ofMinutes(5));
        mvc.perform(post("/api/privacy/consents")
                        .header("Authorization", bearer(tokenSemTenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "titularId", String.valueOf(clienteA.getIdCliente()),
                                "tipoTitular", "CLIENTE",
                                "versao", "2026-01"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TENANT_CONTEXT_MISSING"));

        // Tenant B tentando registrar consentimento para titular de Tenant A -> 403
        mvc.perform(post("/api/privacy/consents")
                        .header("Authorization", bearer(tokenB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "titularId", String.valueOf(clienteA.getIdCliente()),
                                "tipoTitular", "CLIENTE",
                                "versao", "2026-01"))))
                .andExpect(status().isForbidden());

        // Tenant A registra consentimento legitimo e consulta possuiConsentimentoAtivo isolada por tenant
        mvc.perform(post("/api/privacy/consents")
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "titularId", String.valueOf(clienteA.getIdCliente()),
                                "tipoTitular", "CLIENTE",
                                "finalidade", "COMUNICACAO_COMERCIAL",
                                "versao", "2026-01",
                                "canal", "WEB"))))
                .andExpect(status().isCreated());

        assertThat(consentimentoService.possuiConsentimentoAtivo(
                String.valueOf(clienteA.getIdCliente()), "CLIENTE", "COMUNICACAO_COMERCIAL", 101L, 1L)).isTrue();
        assertThat(consentimentoService.possuiConsentimentoAtivo(
                String.valueOf(clienteA.getIdCliente()), "CLIENTE", "COMUNICACAO_COMERCIAL", 202L, 1L)).isFalse();
        assertThatThrownBy(() -> consentimentoService.possuiConsentimentoAtivo(
                String.valueOf(clienteA.getIdCliente()), "CLIENTE", "COMUNICACAO_COMERCIAL"))
                .isInstanceOf(TenantContextMissingException.class);

        // DireitosTitularService.registrarSolicitacao rejeita titular de outro tenant
        MockHttpServletRequest reqB = new MockHttpServletRequest();
        reqB.addHeader("Authorization", bearer(tokenB));
        assertThatThrownBy(() -> direitosTitularService.registrarSolicitacao(
                new TitularDataRequestDTO(String.valueOf(clienteA.getIdCliente()), "CLIENTE", "ANONIMIZACAO",
                        "Solicitacao cruzada indevida de outro tenant"),
                reqB))
                .isInstanceOf(java.util.NoSuchElementException.class);
    }

    @Test
    void licencaCrossTenantRetorna403ProdBloqueiaDemoKeyEInvalidRedactaMetadados() throws Exception {
        activateLicense("LIC-TENANT-A", "dev-cross-a", "web-client");

        // Tenant B (empresaId=202) tentando usar chave de licenca da empresa 101 -> 403 LICENSE_TENANT_MISMATCH
        String tokenTenantB = token(2099L, "dono_tenant_b", "ROLE_DONO", 202L, 1L);
        mvc.perform(get("/api/clientes")
                        .header("Authorization", bearer(tokenTenantB))
                        .header("X-Apex-License-Key", "LIC-TENANT-A")
                        .header("X-Apex-Device-Fingerprint", "dev-cross-a")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("LICENSE_TENANT_MISMATCH"));

        // Endpoint publico /api/licenses/validate redacta metadados internos de plano quando invalido
        String invalidBody = mvc.perform(post("/api/licenses/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "licenseKey", "LIC-DESKTOP-ONLY",
                                "deviceFingerprint", "dev-redact",
                                "appId", "web-client"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode invalidJson = json.readTree(invalidBody);
        assertThat(invalidJson.get("valid").asBoolean()).isFalse();
        assertThat(invalidJson.get("status").asText()).isEqualTo("APP_NOT_ALLOWED");
        assertThat(invalidJson.get("licensePlan").isNull()).isTrue();
        assertThat(invalidJson.get("tenantCode").isNull()).isTrue();
        assertThat(invalidJson.get("subscriptionTier").isNull()).isTrue();
        assertThat(invalidJson.get("allowedApps")).isEmpty();
        assertThat(invalidJson.get("features")).isEmpty();

        // Prod guard falha fechado caso APEX-DEMO-2026 esteja presente
        ProdSecurityConfigValidator validator = new ProdSecurityConfigValidator("APEX-DEMO-2026", "", true);
        assertThatThrownBy(validator::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APEX-DEMO-2026");
    }

    private void activateLicense(String key, String device, String appId) throws Exception {
        mvc.perform(post("/api/licenses/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "licenseKey", key,
                                "deviceFingerprint", device,
                                "appId", appId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
    }

    private String token(Long uid, String login, String role, Long empresaId, Long filialId) {
        return jwtTokenService.issueAccessToken(uid, login, login, List.of(role), empresaId, filialId,
                Duration.ofMinutes(15));
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private Cliente novoCliente(Long empresaId, Long filialId) {
        long seq = SEQ.incrementAndGet();
        Cliente c = new Cliente();
        c.setNomeRazao("Cliente Seg " + seq);
        c.setTelefone("11999990000");
        c.setTipoDocumento(1);
        c.setCpfCnpj(String.format("%011d", seq));
        c.setStatus(1);
        c.setEmpresaId(empresaId);
        c.setFilialId(filialId);
        c.setEnderecos(Set.of(novoEndereco(empresaId, filialId)));
        return c;
    }

    private Fornecedor novoFornecedor(Long empresaId, Long filialId) {
        long seq = SEQ.incrementAndGet();
        Fornecedor f = new Fornecedor();
        f.setRazaoSocial("Fornecedor Seg " + seq);
        f.setNomeFantasia("Forn Seg " + seq);
        f.setCnpj(String.format("%014d", seq));
        f.setTelefone("1133334444");
        f.setStatus(1);
        f.setEmpresaId(empresaId);
        f.setFilialId(filialId);
        f.setEndereco(novoEndereco(empresaId, filialId));
        return f;
    }

    private Endereco novoEndereco(Long empresaId, Long filialId) {
        Endereco e = new Endereco();
        e.setCep("70070100");
        e.setCidade("Brasilia");
        e.setUf("DF");
        e.setEstado("Distrito Federal");
        e.setLogradouro("Quadra 1");
        e.setEmpresaId(empresaId);
        e.setFilialId(filialId);
        return e;
    }
}
