package com.apexgestor.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.AuditLog;
import Model.Categoria;
import Model.Cliente;
import Model.ConsentimentoPrivacidade;
import Model.ContaReceber;
import Model.Empresa;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.FormaPagamento;
import Model.Menu;
import Model.ModalidadeRecebivel;
import Model.Perfil;
import Model.Produto;
import Model.ProdutoVenda;
import Model.ProdutoVendaId;
import Model.RefreshToken;
import Model.Usuario;
import Model.Venda;
import Model.VendaPagamento;
import Model.VendaStatus;
import Repository.AuditLogRepository;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.ConsentimentoPrivacidadeRepository;
import Repository.ContaReceberRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.FormaPagamentoRepository;
import Repository.MenuRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.ProdutoVendaRepository;
import Repository.RefreshTokenRepository;
import Repository.UsuarioRepository;
import Repository.VendaPagamentoRepository;
import Repository.VendaRepository;
import Service.DataProtectionService;
import Service.JwtTokenService;
import Service.UsuarioService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.StatusNotaFiscal;
import com.apexgestor.fiscal.repository.NotaFiscalSaidaRepository;
import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import com.apexgestor.pagamentos.config.PagamentosProperties;
import com.apexgestor.pagamentos.pix.PixCobranca;
import com.apexgestor.pagamentos.pix.PixCobrancaRepository;
import com.apexgestor.pagamentos.pix.PixStatus;
import com.apexgestor.pagamentos.pix.PixWebhookSignatureVerifier;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:apex_f4_onda1_sec;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000;DB_CLOSE_DELAY=-1",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.flyway.enabled=true",
                "spring.jpa.hibernate.ddl-auto=validate",
                "apex.license.enforcement.enabled=true",
                "apex.license.catalog=LIC-F4-A|all|20|30|PREMIUM|BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE",
                "apex.security.rate-limit.enabled=true",
                "apex.security.rate-limit.login-capacity=30",
                "apex.security.rate-limit.login-account-capacity=25",
                "apex.security.rate-limit.refresh-capacity=40",
                "apex.security.rate-limit.license-validate-capacity=5",
                "apex.security.rate-limit.consent-capacity=20",
                "apex.security.rate-limit.window-seconds=60",
                "apex.pagamentos.pix.webhook-hmac-secret=test-only-f4-pix-hmac-secret-32c",
                "apex.lgpd.retention.enabled=true",
                "apex.lgpd.retention.refresh-token-days=30",
                "apex.lgpd.retention.revoked-consent-days=365",
                "apex.lgpd.retention.inactive-client-days=365"
        })
@ActiveProfiles("test")
@AutoConfigureMockMvc
class Onda1Fase4SecurityRegressionTests {

    private static final AtomicLong SEQ = new AtomicLong(90_000L);

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private UsuarioService usuarioService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private DataProtectionService dataProtectionService;
    @Autowired private PixWebhookSignatureVerifier pixWebhookSignatureVerifier;
    @Autowired private LgpdRetentionJob lgpdRetentionJob;

    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private MenuRepository menuRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private ConsentimentoPrivacidadeRepository consentimentoRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private FormaPagamentoRepository formaPagamentoRepository;
    @Autowired private VendaRepository vendaRepository;
    @Autowired private ProdutoVendaRepository produtoVendaRepository;
    @Autowired private VendaPagamentoRepository vendaPagamentoRepository;
    @Autowired private ContaReceberRepository contaReceberRepository;
    @Autowired private NotaFiscalSaidaRepository notaFiscalSaidaRepository;
    @Autowired private PixCobrancaRepository pixCobrancaRepository;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void bug1_adminMasterCannotCreateOrResetPasswordOfPrivilegedRolesOutsideItsScope() throws Exception {
        activateLicense("LIC-F4-A", "dev-bug1", "web-client");
        TenantPair tenant = ensureTenantWithFilial(101L);

        Usuario master = criarUsuario("adm_m_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "ADMIN_MASTER",
                tenant.empresaId, tenant.filialId);
        String masterTok = token(master, "ROLE_ADMIN_MASTER");
        String donoTok = token(91001L, "dono_bug1", "ROLE_DONO", tenant.empresaId, tenant.filialId);

        for (String privilegedRole : List.of("GERENTE", "FINANCEIRO", "CONTADOR", "AUDITOR")) {
            Perfil targetPerfil = garantirPerfil(privilegedRole);
            mvc.perform(post("/api/v1/usuarios")
                            .header("Authorization", bearer(masterTok))
                            .header("X-Apex-License-Key", "LIC-F4-A")
                            .header("X-Apex-Device-Fingerprint", "dev-bug1")
                            .header("X-Apex-App-Id", "web-client")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "nome", "Tentativa " + privilegedRole,
                                    "login", "esc_" + privilegedRole.toLowerCase() + "_" + SEQ.incrementAndGet(),
                                    "senha", "Apex@2026Seguro",
                                    "perfil", Map.of("idPerfil", targetPerfil.getIdPerfil())))))
                    .andExpect(status().isForbidden());

            Usuario existingPrivileged = criarUsuario(
                    "priv_" + privilegedRole.toLowerCase() + "_" + SEQ.incrementAndGet(),
                    "Apex@2026Seguro",
                    privilegedRole,
                    tenant.empresaId,
                    tenant.filialId);

            mvc.perform(put("/api/v1/usuarios/{id}", existingPrivileged.getIdUsuario())
                            .header("Authorization", bearer(masterTok))
                            .header("X-Apex-License-Key", "LIC-F4-A")
                            .header("X-Apex-Device-Fingerprint", "dev-bug1")
                            .header("X-Apex-App-Id", "web-client")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "nome", existingPrivileged.getNome(),
                                    "login", existingPrivileged.getLogin(),
                                    "senha", "NovaSenha@2026!",
                                    "perfil", Map.of("idPerfil", targetPerfil.getIdPerfil())))))
                    .andExpect(status().isForbidden());

            // DONO consegue atualizar normalmente
            mvc.perform(put("/api/v1/usuarios/{id}", existingPrivileged.getIdUsuario())
                            .header("Authorization", bearer(donoTok))
                            .header("X-Apex-License-Key", "LIC-F4-A")
                            .header("X-Apex-Device-Fingerprint", "dev-bug1")
                            .header("X-Apex-App-Id", "web-client")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "nome", existingPrivileged.getNome() + " Ok",
                                    "login", existingPrivileged.getLogin(),
                                    "senha", "NovaSenha@2026!",
                                    "perfil", Map.of("idPerfil", targetPerfil.getIdPerfil())))))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void bug2AndSecF402_logoutRevokesSidAndActiveRefreshTokensWithoutBodyAndLoginRecordsConsent() throws Exception {
        TenantPair tenant = ensureTenantWithFilial(101L);
        Usuario user = criarUsuario("logout_no_rt_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "VENDEDOR",
                tenant.empresaId, tenant.filialId);

        String loginBody = mvc.perform(post("/api/v1/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("10.50.1.1");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", user.getLogin(),
                                "senha", "Apex@2026Seguro",
                                "consentVersion", "2026-04",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode loginJson = json.readTree(loginBody);
        String accessToken = loginJson.get("accessToken").asText();
        String refreshToken = loginJson.get("refreshToken").asText();

        // SEC-F4-02: consentimento ACESSO_SISTEMA gravado atomicamente no login com tenant real
        List<ConsentimentoPrivacidade> consents = consentimentoRepository
                .findByTitularIdAndTipoTitularAndFinalidadeAndStatus(
                        String.valueOf(user.getIdUsuario()), "USUARIO", "ACESSO_SISTEMA", "ATIVO");
        assertThat(consents).anyMatch(c -> "2026-04".equals(c.getVersaoTermo())
                && tenant.empresaId.equals(c.getEmpresaId())
                && tenant.filialId.equals(c.getFilialId()));

        // Logout SEM refreshToken no body nem cookie deve revogar sid, limpar cookie E revogar refresh tokens ativos
        mvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", bearer(accessToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNoContent())
                .andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
                        Matchers.hasItem(Matchers.allOf(
                                Matchers.containsString("apex_refresh_token="),
                                Matchers.containsString("Max-Age=0")))));

        // Access token imediatamente rejeitado (401) mesmo antes de expirar
        mvc.perform(get("/api/v1/notificacoes/pendentes")
                        .header("Authorization", bearer(accessToken)))
                .andExpect(status().isUnauthorized());

        // Refresh token ativo do usuario tambem foi revogado (401)
        mvc.perform(post("/api/v1/auth/refresh")
                        .with(req -> {
                            req.setRemoteAddr("10.50.1.2");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized());

        // Revogacao de consentimento LGPD (/api/v1/privacy/consents/{id}/revogar)
        Long consentId = consents.get(0).getIdConsentimento();
        String freshAccess = loginAndExtractAccessToken(user.getLogin(), "Apex@2026Seguro", "10.50.1.3");
        mvc.perform(post("/api/v1/privacy/consents/{id}/revogar", consentId)
                        .header("Authorization", bearer(freshAccess))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Solicitacao do titular\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOGADO"));
        ConsentimentoPrivacidade revokedConsent = consentimentoRepository.findById(consentId).orElseThrow();
        assertThat(revokedConsent.getRevogadoEm()).isNotNull();
    }

    @Test
    void bug3_concurrentRefreshTokenRotationSerializesWithPessimisticLockAndRevokesFamily() throws Exception {
        TenantPair tenant = ensureTenantWithFilial(101L);
        Usuario user = criarUsuario("rt_conc_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "CAIXA",
                tenant.empresaId, tenant.filialId);

        String loginBody = mvc.perform(post("/api/v1/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("10.50.2.1");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", user.getLogin(),
                                "senha", "Apex@2026Seguro",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String initialRefresh = json.readTree(loginBody).get("refreshToken").asText();
        String refreshPayload = json.writeValueAsString(Map.of("refreshToken", initialRefresh));

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                Callable<MvcResult> task = () -> {
                    ready.countDown();
                    assertThat(start.await(15, TimeUnit.SECONDS)).isTrue();
                    return mvc.perform(post("/api/v1/auth/refresh")
                                    .with(req -> {
                                        req.setRemoteAddr("10.50.2." + (10 + idx));
                                        return req;
                                    })
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(refreshPayload))
                            .andReturn();
                };
                futures.add(pool.submit(task));
            }
            assertThat(ready.await(15, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            List<String> rotatedTokens = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                MvcResult res = future.get(30, TimeUnit.SECONDS);
                int status = res.getResponse().getStatus();
                statuses.add(status);
                if (status == 200) {
                    rotatedTokens.add(json.readTree(res.getResponse().getContentAsString()).get("refreshToken").asText());
                }
            }

            assertThat(statuses.stream().filter(s -> s == 200).count())
                    .as("Exatamente 1 refresh concorrente deve vencer: %s", statuses)
                    .isEqualTo(1L);
            assertThat(statuses.stream().filter(s -> s == 401).count())
                    .as("Todas as demais chamadas concorrentes devem receber 401: %s", statuses)
                    .isEqualTo(threads - 1L);

            // Como houve reuso concorrente apos rotacao, toda a familia foi revogada -> ate o novo token falha com 401
            assertThat(rotatedTokens).hasSize(1);
            mvc.perform(post("/api/v1/auth/refresh")
                            .with(req -> {
                                req.setRemoteAddr("10.50.2.99");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("refreshToken", rotatedTokens.get(0)))))
                    .andExpect(status().isUnauthorized());
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void bug4AndTwin_vendedorPuroIsolatedHorizontallyInVendaPagamentoAndProdutoVenda() throws Exception {
        activateLicense("LIC-F4-A", "dev-bug4", "web-client");
        TenantPair tenant = ensureTenantWithFilial(101L);

        Usuario sellerA = criarUsuario("vend_a_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "VENDEDOR",
                tenant.empresaId, tenant.filialId);
        Usuario sellerB = criarUsuario("vend_b_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "VENDEDOR",
                tenant.empresaId, tenant.filialId);
        Usuario gerente = criarUsuario("ger_v_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "GERENTE",
                tenant.empresaId, tenant.filialId);

        Produto prod = criarProduto(tenant.empresaId, tenant.filialId);
        Cliente cli = criarCliente(tenant.empresaId, tenant.filialId, 1, LocalDateTime.now());
        FormaPagamento fp = criarFormaPagamento(tenant.empresaId, tenant.filialId);

        Venda vendaA = criarVendaComItemEPagamento(tenant, sellerA, cli, prod, fp, new BigDecimal("100.00"));
        Venda vendaB = criarVendaComItemEPagamento(tenant, sellerB, cli, prod, fp, new BigDecimal("250.00"));

        String tokA = token(sellerA, "ROLE_VENDEDOR");
        String tokGer = token(gerente, "ROLE_GERENTE");

        // Seller A ve apenas seus proprios pagamentos e itens em listar()
        String pagListBody = mvc.perform(get("/api/v1/pagamentosvenda")
                        .header("Authorization", bearer(tokA))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-bug4")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode pagList = json.readTree(pagListBody);
        assertThat(pagList).anyMatch(n -> n.get("vendaId").asLong() == vendaA.getIdVenda());
        assertThat(pagList).noneMatch(n -> n.get("vendaId").asLong() == vendaB.getIdVenda());

        String itemListBody = mvc.perform(get("/api/v1/itensvenda")
                        .header("Authorization", bearer(tokA))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-bug4")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode itemList = json.readTree(itemListBody);
        assertThat(itemList).anyMatch(n -> n.get("vendaId").asLong() == vendaA.getIdVenda());
        assertThat(itemList).noneMatch(n -> n.get("vendaId").asLong() == vendaB.getIdVenda());

        // Seller A recebe 403 ao buscar pagamento ou item da venda de Seller B
        mvc.perform(get("/api/v1/pagamentosvenda/buscar")
                        .param("vendaId", String.valueOf(vendaB.getIdVenda()))
                        .param("formaPagamentoId", String.valueOf(fp.getIdFormaPagamento()))
                        .header("Authorization", bearer(tokA))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-bug4")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/itensvenda/buscar")
                        .param("produtoId", String.valueOf(prod.getIdProduto()))
                        .param("vendaId", String.valueOf(vendaB.getIdVenda()))
                        .header("Authorization", bearer(tokA))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-bug4")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        // Seller A consegue buscar pagamento e item da propria venda A
        mvc.perform(get("/api/v1/pagamentosvenda/buscar")
                        .param("vendaId", String.valueOf(vendaA.getIdVenda()))
                        .param("formaPagamentoId", String.valueOf(fp.getIdFormaPagamento()))
                        .header("Authorization", bearer(tokA))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-bug4")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/itensvenda/buscar")
                        .param("produtoId", String.valueOf(prod.getIdProduto()))
                        .param("vendaId", String.valueOf(vendaA.getIdVenda()))
                        .header("Authorization", bearer(tokA))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-bug4")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isOk());

        // GERENTE continua vendo todas as vendas do tenant
        String gerPagBody = mvc.perform(get("/api/v1/pagamentosvenda")
                        .header("Authorization", bearer(tokGer))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-bug4")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode gerPagList = json.readTree(gerPagBody);
        assertThat(gerPagList).anyMatch(n -> n.get("vendaId").asLong() == vendaA.getIdVenda());
        assertThat(gerPagList).anyMatch(n -> n.get("vendaId").asLong() == vendaB.getIdVenda());
    }

    @Test
    void secF401AndSecF404AndSecF406_apiV1RbacParitySysadminOnlyPerfilMenuAndLargeLoginStreamIntact() throws Exception {
        activateLicense("LIC-F4-A", "dev-v1", "web-client");
        TenantPair tenant = ensureTenantWithFilial(101L);

        String vendTok = token(92001L, "vend_v1", "ROLE_VENDEDOR", tenant.empresaId, tenant.filialId);
        String adminMasterTok = token(92002L, "master_v1", "ROLE_ADMIN_MASTER", tenant.empresaId, tenant.filialId);
        String sysadminTok = token(92003L, "sys_v1", "ROLE_SYSADMIN", tenant.empresaId, tenant.filialId);

        // /api/v1/** aplica exatamente as mesmas regras de RBAC de /api/** (sem bypass)
        mvc.perform(get("/api/v1/financeiro/dre")
                        .header("Authorization", bearer(vendTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/caixa/abrir")
                        .header("Authorization", bearer(vendTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/filiais")
                        .header("Authorization", bearer(vendTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/v1/vendas/1/cancelar")
                        .header("Authorization", bearer(vendTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isForbidden());

        // Dual-mapping dos 5 controllers (/api/v1/auth/csrf, /api/v1/perfis, /api/v1/menus, /api/v1/notificacoes/pendentes)
        mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/notificacoes/pendentes")
                        .header("Authorization", bearer(vendTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client"))
                .andExpect(status().isOk());

        // SEC-F4-04: ADMIN_MASTER bloqueado (403) em mutacoes globais de Perfil e Menu (/api e /api/v1); apenas SYSADMIN pode
        Perfil p = new Perfil();
        p.setNome("PERFIL_GLOBAL_SEC_" + SEQ.incrementAndGet());
        p.setStatus(1);
        p = perfilRepository.save(p);

        Menu m = new Menu();
        m.setNome("Menu Sec " + SEQ.incrementAndGet());
        m.setLink("/sec");
        m.setIcone("lock");
        m.setExibir(1);
        m = menuRepository.save(m);

        mvc.perform(post("/api/v1/perfis")
                        .header("Authorization", bearer(adminMasterTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"FORJADO_MASTER\",\"status\":1}"))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/v1/perfis/{id}", p.getIdPerfil())
                        .header("Authorization", bearer(adminMasterTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"ALTERADO_MASTER\",\"status\":1}"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/menus")
                        .header("Authorization", bearer(adminMasterTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Menu Master\",\"link\":\"/m\",\"exibir\":1}"))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/v1/menus/{id}", m.getIdMenu())
                        .header("Authorization", bearer(sysadminTok))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-v1")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Menu Sysadmin Ok\",\"link\":\"/sys-ok\",\"exibir\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Menu Sysadmin Ok"));

        // RateLimitFilter protege /api/v1/licenses/validate (capacidade 5 -> 6a retorna 429) sem exigir header de licenca
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/v1/licenses/validate")
                            .with(req -> {
                                req.setRemoteAddr("10.50.9.1");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"licenseKey\":\"INVALID\",\"deviceFingerprint\":\"d\",\"appId\":\"web-client\"}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/licenses/validate")
                        .with(req -> {
                            req.setRemoteAddr("10.50.9.1");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licenseKey\":\"INVALID\",\"deviceFingerprint\":\"d\",\"appId\":\"web-client\"}"))
                .andExpect(status().isTooManyRequests());

        // SEC-F4-06: Body > 16KB no login (chunked, contentLength=-1) nao perde bytes no RateLimitFilter
        Usuario largeBodyUser = criarUsuario("large_login_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "VENDEDOR",
                tenant.empresaId, tenant.filialId);
        String padding = "x".repeat(20_000);
        String largeJson = json.writeValueAsString(Map.of(
                "login", largeBodyUser.getLogin(),
                "senha", "Apex@2026Seguro",
                "acceptedPrivacyTerms", true,
                "consentVersion", "2026-04",
                "totpCode", padding));
        assertThat(largeJson.length()).isGreaterThan(16_384);

        mvc.perform(post("/api/v1/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("10.50.9.2");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(largeJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // Tambem valida explicitamente contentLength=-1 (chunked) com body > 16KB atraves do RateLimitFilter
        byte[] largeBytes = largeJson.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        org.springframework.mock.web.MockHttpServletRequest chunkedReq =
                new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/v1/auth/login") {
                    @Override
                    public long getContentLengthLong() {
                        return -1L;
                    }
                };
        chunkedReq.setRemoteAddr("10.50.9.3");
        chunkedReq.setContentType(MediaType.APPLICATION_JSON_VALUE);
        chunkedReq.setContent(largeBytes);
        org.springframework.mock.web.MockHttpServletResponse chunkedRes =
                new org.springframework.mock.web.MockHttpServletResponse();
        RateLimitFilter filter = new RateLimitFilter(true, 10, 10, 10, 10, 10, 60);
        final byte[][] capturedDownstream = new byte[1][];
        filter.doFilter(chunkedReq, chunkedRes, (req, res) ->
                capturedDownstream[0] = req.getInputStream().readAllBytes());
        assertThat(capturedDownstream[0]).isEqualTo(largeBytes);
    }

    @Test
    void secF403_pixWebhookPublicWithoutJwtOrLicenseStrictHmacNoMtlsBypassAndTenantFkValidation() throws Exception {
        activateLicense("LIC-F4-A", "dev-pix", "web-client");
        TenantPair tenantA = ensureTenantWithFilial(101L);
        TenantPair tenantB = ensureTenantWithFilial(202L);

        Usuario caixaA = criarUsuario("cx_pix_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "CAIXA",
                tenantA.empresaId, tenantA.filialId);
        Cliente clienteB = criarCliente(tenantB.empresaId, tenantB.filialId, 1, LocalDateTime.now());
        String tokA = token(caixaA, "ROLE_CAIXA");

        // Criar cobranca com clienteId de Tenant B -> 404 Not Found (FK cross-tenant bloqueada)
        mvc.perform(post("/api/v1/pagamentos/pix/cobrancas")
                        .header("Authorization", bearer(tokA))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-pix")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteB.getIdCliente(),
                                "chavePix", "pix@apex.local",
                                "nomeRecebedor", "Loja A",
                                "cidadeRecebedor", "Brasilia",
                                "valor", new BigDecimal("55.00")))))
                .andExpect(status().isNotFound());

        // Criar cobranca valida em Tenant A
        Cliente clienteA = criarCliente(tenantA.empresaId, tenantA.filialId, 1, LocalDateTime.now());
        String createdBody = mvc.perform(post("/api/v1/pagamentos/pix/cobrancas")
                        .header("Authorization", bearer(tokA))
                        .header("X-Apex-License-Key", "LIC-F4-A")
                        .header("X-Apex-Device-Fingerprint", "dev-pix")
                        .header("X-Apex-App-Id", "web-client")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteA.getIdCliente(),
                                "chavePix", "pix@apex.local",
                                "nomeRecebedor", "Loja A",
                                "cidadeRecebedor", "Brasilia",
                                "valor", new BigDecimal("55.00")))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String txid = json.readTree(createdBody).get("txid").asText();

        String e2e = "E" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
        String whPayload = json.writeValueAsString(Map.of(
                "txid", txid,
                "e2eId", e2e,
                "valorPago", new BigDecimal("55.00"),
                "pagadorNome", "Pagador Externo",
                "pagadorDocumento", "12345678909"));

        // Anti-spoofing: X-SSL-Client-Verify: SUCCESS + fingerprint arbitrario NAO pode pular HMAC-SHA256!
        mvc.perform(post("/api/v1/pagamentos/pix/webhook")
                        .header("X-SSL-Client-Verify", "SUCCESS")
                        .header("X-SSL-Client-Fingerprint", "spoofed-arbitrary-fingerprint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(whPayload))
                .andExpect(status().isForbidden());

        // PSP externo SEM JWT e SEM header de licenca, com X-Apex-Pix-Signature valido -> 200 OK!
        String validHmac = pixWebhookSignatureVerifier.computeHmacHex(
                "test-only-f4-pix-hmac-secret-32c", txid + "|" + e2e + "|55.00");
        mvc.perform(post("/api/v1/pagamentos/pix/webhook")
                        .header("X-Apex-Pix-Signature", "sha256=" + validHmac)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(whPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDA"));

        PixCobranca persisted = pixCobrancaRepository.findByTxid(txid).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(PixStatus.CONCLUIDA);

        // txid desconhecido com HMAC valido -> 404 Not Found
        String unknownTxid = "APEXUNKNOWN000000000000000000000";
        String unknownHmac = pixWebhookSignatureVerifier.computeHmacHex(
                "test-only-f4-pix-hmac-secret-32c", unknownTxid + "|" + e2e + "|55.00");
        mvc.perform(post("/api/pagamentos/pix/webhook")
                        .header("X-Apex-Pix-Signature", unknownHmac)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "txid", unknownTxid,
                                "e2eId", e2e,
                                "valorPago", new BigDecimal("55.00")))))
                .andExpect(status().isNotFound());

        // Validacao estrita mTLS: exige trustedProxy=true E fingerprint na allowlist E HMAC valido
        PagamentosProperties props = new PagamentosProperties();
        props.getPix().setWebhookHmacSecret("secret-mtls-test-32-chars-minimum!");
        props.getPix().setMtlsRequired(true);
        PagamentosEnvironmentGuard guard = new PagamentosEnvironmentGuard(new MockEnvironment());

        PixWebhookSignatureVerifier untrustedProxyVerifier = new PixWebhookSignatureVerifier(
                props, guard, false, "aabbccdd");
        String mtlsHmac = untrustedProxyVerifier.computeHmacHex("secret-mtls-test-32-chars-minimum!", "p|e|10.00");
        assertThatThrownBy(() -> untrustedProxyVerifier.verify("p|e|10.00", mtlsHmac, "SUCCESS", "aabbccdd"))
                .isInstanceOf(AccessDeniedException.class);

        PixWebhookSignatureVerifier trustedMtlsVerifier = new PixWebhookSignatureVerifier(
                props, guard, true, "AA:BB:CC:DD,11223344");
        assertThatThrownBy(() -> trustedMtlsVerifier.verify("p|e|10.00", mtlsHmac, "SUCCESS", "deadbeef"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> trustedMtlsVerifier.verify("p|e|10.00", null, "SUCCESS", "aabbccdd"))
                .isInstanceOf(AccessDeniedException.class);
        trustedMtlsVerifier.verify("p|e|10.00", mtlsHmac, "SUCCESS", "aabbccdd");
    }

    @Test
    void lgpdRetentionJobPurgesExpiredTokensAndAnonymizesInactiveClientsWithoutDeletingFiscalRows() {
        TenantPair tenant = ensureTenantWithFilial(101L);
        Usuario user = criarUsuario("ret_user_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "VENDEDOR",
                tenant.empresaId, tenant.filialId);

        // 1) Refresh token expirado ha 60 dias (>30d) -> deve ser purgado
        RefreshToken oldToken = new RefreshToken();
        oldToken.setUsuario(user);
        oldToken.setFilialId(tenant.filialId);
        oldToken.setTokenHash(dataProtectionService.hash("old-rt-" + UUID.randomUUID()));
        oldToken.setCreatedAt(LocalDateTime.now().minusDays(90));
        oldToken.setExpiresAt(LocalDateTime.now().minusDays(60));
        oldToken = refreshTokenRepository.save(oldToken);

        // 2) Consentimento revogado ha 400 dias (>365d) -> deve ser purgado; recente e ativo -> preservados
        ConsentimentoPrivacidade oldRevoked = new ConsentimentoPrivacidade();
        oldRevoked.setTitularId(String.valueOf(user.getIdUsuario()));
        oldRevoked.setTipoTitular("USUARIO");
        oldRevoked.setFinalidade("ACESSO_SISTEMA");
        oldRevoked.setVersaoTermo("2025-01");
        oldRevoked.setOrigem("WEB");
        oldRevoked.setStatus("REVOGADO");
        oldRevoked.setAceitoEm(LocalDateTime.now().minusDays(500));
        oldRevoked.setRevogadoEm(LocalDateTime.now().minusDays(400));
        oldRevoked.setEmpresaId(tenant.empresaId);
        oldRevoked.setFilialId(tenant.filialId);
        oldRevoked = consentimentoRepository.save(oldRevoked);

        ConsentimentoPrivacidade recentRevoked = new ConsentimentoPrivacidade();
        recentRevoked.setTitularId(String.valueOf(user.getIdUsuario()));
        recentRevoked.setTipoTitular("USUARIO");
        recentRevoked.setFinalidade("MARKETING");
        recentRevoked.setVersaoTermo("2026-01");
        recentRevoked.setOrigem("WEB");
        recentRevoked.setStatus("REVOGADO");
        recentRevoked.setAceitoEm(LocalDateTime.now().minusDays(30));
        recentRevoked.setRevogadoEm(LocalDateTime.now().minusDays(10));
        recentRevoked.setEmpresaId(tenant.empresaId);
        recentRevoked.setFilialId(tenant.filialId);
        recentRevoked = consentimentoRepository.save(recentRevoked);

        ConsentimentoPrivacidade activeConsent = new ConsentimentoPrivacidade();
        activeConsent.setTitularId(String.valueOf(user.getIdUsuario()));
        activeConsent.setTipoTitular("USUARIO");
        activeConsent.setFinalidade("ACESSO_SISTEMA");
        activeConsent.setVersaoTermo("2025-01");
        activeConsent.setOrigem("WEB");
        activeConsent.setStatus("ATIVO");
        activeConsent.setAceitoEm(LocalDateTime.now().minusDays(500));
        activeConsent.setEmpresaId(tenant.empresaId);
        activeConsent.setFilialId(tenant.filialId);
        activeConsent = consentimentoRepository.save(activeConsent);

        // 3) Cliente inativo antigo COM venda e NF-e emitida (retencao fiscal): anonimiza PII cadastral, NUNCA deleta venda/NF
        Cliente oldInactiveWithFiscal = criarCliente(
                tenant.empresaId, tenant.filialId, 0, LocalDateTime.now().minusDays(400));
        oldInactiveWithFiscal.setDeletedAt(LocalDateTime.now().minusDays(400));
        oldInactiveWithFiscal = clienteRepository.save(oldInactiveWithFiscal);

        Venda fiscalVenda = new Venda();
        fiscalVenda.setEmpresaId(tenant.empresaId);
        fiscalVenda.setFilialId(tenant.filialId);
        fiscalVenda.setUsuario(user);
        fiscalVenda.setCliente(oldInactiveWithFiscal);
        fiscalVenda.setDataVenda(LocalDateTime.now().minusDays(400));
        fiscalVenda.setValorTotal(new BigDecimal("199.90"));
        fiscalVenda.setDesconto(BigDecimal.ZERO);
        fiscalVenda.setStatus(1);
        fiscalVenda.setStatusOperacional(VendaStatus.PAGA);
        fiscalVenda.setEstoqueMovimentado(false);
        fiscalVenda.setVersion(0L);
        fiscalVenda = vendaRepository.save(fiscalVenda);

        NotaFiscalSaida nf = new NotaFiscalSaida();
        nf.setEmpresaId(tenant.empresaId);
        nf.setFilialId(tenant.filialId);
        nf.setVendaId(fiscalVenda.getIdVenda());
        nf.setClienteId(oldInactiveWithFiscal.getIdCliente());
        nf.setModelo("55");
        nf.setSerie(1);
        nf.setNumero(SEQ.incrementAndGet());
        nf.setAmbiente(2);
        nf.setNaturezaOperacao("VENDA");
        nf.setDataEmissao(LocalDateTime.now().minusDays(400));
        nf.setChaveAcesso(String.format("%044d", SEQ.incrementAndGet()));
        nf.setValorTotal(new BigDecimal("199.90"));
        nf.setStatusSefaz(StatusNotaFiscal.AUTORIZADA);
        nf.setXmlAutorizado("<nfe/>");
        nf.setCriadoPor("test");
        nf = notaFiscalSaidaRepository.save(nf);

        // 4) Cliente inativo antigo COM conta a receber ABERTA -> bloqueado (nao anonimiza!)
        Cliente blockedClient = criarCliente(
                tenant.empresaId, tenant.filialId, 0, LocalDateTime.now().minusDays(400));
        blockedClient.setDeletedAt(LocalDateTime.now().minusDays(400));
        blockedClient = clienteRepository.save(blockedClient);
        ContaReceber openReceivable = new ContaReceber();
        openReceivable.setEmpresaId(tenant.empresaId);
        openReceivable.setFilialId(tenant.filialId);
        openReceivable.setClienteId(blockedClient.getIdCliente());
        openReceivable.setDescricao("Titulo em aberto retencao");
        openReceivable.setValorBruto(new BigDecimal("50.00"));
        openReceivable.setDesconto(BigDecimal.ZERO);
        openReceivable.setValorLiquido(new BigDecimal("50.00"));
        openReceivable.setValorPago(BigDecimal.ZERO);
        openReceivable.setSaldo(new BigDecimal("50.00"));
        openReceivable.setVencimento(LocalDate.now().plusDays(10));
        openReceivable.setStatus(FinanceiroStatus.ABERTO);
        openReceivable.setCriadoEm(LocalDateTime.now());
        openReceivable.setModalidadeRecebivel(ModalidadeRecebivel.DIRETO);
        contaReceberRepository.save(openReceivable);

        LgpdRetentionJob.RetentionSummary summary = lgpdRetentionJob.executeRetentionCycle();
        assertThat(summary.purgedRefreshTokens()).isGreaterThanOrEqualTo(1);
        assertThat(summary.purgedRevokedConsents()).isGreaterThanOrEqualTo(1);
        assertThat(summary.anonymizedClients()).isGreaterThanOrEqualTo(1);

        assertThat(refreshTokenRepository.findById(oldToken.getIdRefreshToken())).isEmpty();
        assertThat(consentimentoRepository.findById(oldRevoked.getIdConsentimento())).isEmpty();
        assertThat(consentimentoRepository.findById(recentRevoked.getIdConsentimento())).isPresent();
        assertThat(consentimentoRepository.findById(activeConsent.getIdConsentimento())).isPresent();

        Cliente reloadedWithFiscal = clienteRepository.findById(oldInactiveWithFiscal.getIdCliente()).orElseThrow();
        assertThat(reloadedWithFiscal.getAnonimizadoEm()).isNotNull();
        assertThat(reloadedWithFiscal.getAnonimizadoPor()).isEqualTo("LGPD_RETENTION_JOB");
        assertThat(reloadedWithFiscal.getCpfCnpj()).startsWith("ANON");
        assertThat(vendaRepository.findById(fiscalVenda.getIdVenda())).isPresent();
        assertThat(notaFiscalSaidaRepository.findById(nf.getIdNfSaida())).isPresent();

        Cliente reloadedBlocked = clienteRepository.findById(blockedClient.getIdCliente()).orElseThrow();
        assertThat(reloadedBlocked.getAnonimizadoEm()).isNull();

        List<AuditLog> logs = auditLogRepository.findAll();
        assertThat(logs).anyMatch(l -> "LGPD_RETENTION_EXECUTED".equals(l.getAcao()));
    }

    // --- Helpers ---

    private record TenantPair(Long empresaId, Long filialId) {
    }

    private TenantPair ensureTenantWithFilial(Long ignoredSeed) {
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa F4 " + SEQ.incrementAndGet());
        emp.setNomeFantasia("Apex F4");
        emp.setCnpj(String.format("94%012d", SEQ.incrementAndGet()));
        emp.setStatus(1);
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setNome("Matriz F4");
        fil.setCodigo("F4-" + SEQ.incrementAndGet());
        fil.setCnpj(emp.getCnpj());
        fil.setMatriz(true);
        fil.setStatus(1);
        fil = filialRepository.save(fil);
        return new TenantPair(emp.getIdEmpresa(), fil.getIdFilial());
    }

    private void activateLicense(String key, String device, String appId) throws Exception {
        mvc.perform(post("/api/v1/licenses/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "licenseKey", key,
                                "deviceFingerprint", device,
                                "appId", appId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
    }

    private String loginAndExtractAccessToken(String login, String senha, String ip) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .with(req -> {
                            req.setRemoteAddr(ip);
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", login,
                                "senha", senha,
                                "consentVersion", "2026-04",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("accessToken").asText();
    }

    private Perfil garantirPerfil(String nome) {
        return perfilRepository.findByNome(nome).orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome(nome);
            p.setStatus(1);
            return perfilRepository.save(p);
        });
    }

    private Usuario criarUsuario(String login, String senha, String perfilNome, Long empresaId, Long filialId) {
        Perfil perfil = garantirPerfil(perfilNome);
        Usuario u = new Usuario();
        u.setNome(login);
        u.setLogin(login);
        u.setSenha(senha);
        u.setDataNascimento(LocalDate.of(1992, 5, 10));
        u.setStatus(1);
        u.setPerfil(perfil);
        return usuarioService.salvar(u, empresaId, filialId);
    }

    private Produto criarProduto(Long empresaId, Long filialId) {
        Categoria cat = new Categoria();
        cat.setDescricao("Cat F4 " + SEQ.incrementAndGet());
        cat.setStatus(1);
        cat.setEmpresaId(empresaId);
        cat.setFilialId(filialId);
        cat = categoriaRepository.save(cat);

        Produto p = new Produto();
        p.setDescricao("Prod F4 " + SEQ.incrementAndGet());
        p.setCodigoBarras("7894" + String.format("%09d", SEQ.incrementAndGet()));
        p.setCodigoInterno("F4-" + SEQ.incrementAndGet());
        p.setCusto(new BigDecimal("10.00"));
        p.setValorVenda(new BigDecimal("25.00"));
        p.setQuantidadeEstoque(new BigDecimal("50"));
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setStatus(1);
        p.setEmpresaId(empresaId);
        p.setFilialId(filialId);
        p.setCategoria(cat);
        return produtoRepository.save(p);
    }

    private Cliente criarCliente(Long empresaId, Long filialId, int status, LocalDateTime dataCadastro) {
        long seq = SEQ.incrementAndGet();
        Cliente c = new Cliente();
        c.setNomeRazao("Cliente F4 " + seq);
        c.setTelefone("61999990000");
        c.setTipoDocumento(1);
        c.setCpfCnpj(String.format("%011d", seq));
        c.setStatus(status);
        c.setDataCadastro(dataCadastro);
        c.setEmpresaId(empresaId);
        c.setFilialId(filialId);
        return clienteRepository.save(c);
    }

    private FormaPagamento criarFormaPagamento(Long empresaId, Long filialId) {
        FormaPagamento fp = new FormaPagamento();
        fp.setNome("Pix F4 " + SEQ.incrementAndGet());
        fp.setDescricao("Pix Teste");
        fp.setTipoPagamento(2);
        fp.setModalidadePadrao("PIX");
        fp.setAceitaTroco(false);
        fp.setBaixaAutomatica(true);
        fp.setGeraRecebivel(false);
        fp.setPermiteParcelamento(false);
        fp.setMaxParcelas(1);
        fp.setPrazoRepasseDias(0);
        fp.setTaxaPercentualPadrao(BigDecimal.ZERO);
        fp.setStatus(1);
        fp.setEmpresaId(empresaId);
        fp.setFilialId(filialId);
        return formaPagamentoRepository.save(fp);
    }

    private Venda criarVendaComItemEPagamento(
            TenantPair tenant, Usuario vendedor, Cliente cliente, Produto prod, FormaPagamento fp, BigDecimal valor) {
        Venda v = new Venda();
        v.setEmpresaId(tenant.empresaId);
        v.setFilialId(tenant.filialId);
        v.setUsuario(vendedor);
        v.setCliente(cliente);
        v.setDataVenda(LocalDateTime.now());
        v.setValorTotal(valor);
        v.setDesconto(BigDecimal.ZERO);
        v.setStatus(1);
        v.setStatusOperacional(VendaStatus.PAGA);
        v.setEstoqueMovimentado(false);
        v.setVersion(0L);
        v = vendaRepository.save(v);

        ProdutoVenda pv = new ProdutoVenda();
        pv.setId(new ProdutoVendaId(prod.getIdProduto(), v.getIdVenda()));
        pv.setProduto(prod);
        pv.setVenda(v);
        pv.setQuantidade(BigDecimal.ONE);
        pv.setPrecoUnitario(valor);
        pv.setCustoUnitario(prod.getCusto());
        pv.setPrecoTotal(valor);
        produtoVendaRepository.save(pv);

        VendaPagamento vp = new VendaPagamento();
        vp.setVenda(v);
        vp.setFormaPagamento(fp);
        vp.setValorPago(valor);
        vp.setNumeroParcelas(1);
        vendaPagamentoRepository.save(vp);

        return v;
    }

    private String token(Usuario user, String role) {
        return token(user.getIdUsuario(), user.getLogin(), role, user.getEmpresaId(), user.getFilialId());
    }

    private String token(Long uid, String login, String role, Long empresaId, Long filialId) {
        return jwtTokenService.issueAccessToken(
                uid, login, login, List.of(role), empresaId, filialId, Duration.ofMinutes(15));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
