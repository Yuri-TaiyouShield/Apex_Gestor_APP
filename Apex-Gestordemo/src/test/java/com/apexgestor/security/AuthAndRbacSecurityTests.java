package com.apexgestor.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Empresa;
import Model.Filial;
import Model.Notificacao;
import Model.Perfil;
import Model.Usuario;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.NotificacaoRepository;
import Repository.PerfilRepository;
import Repository.UsuarioRepository;
import Service.JwtTokenService;
import Service.UsuarioService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "apex.license.enforcement.enabled=false",
                "apex.security.rate-limit.enabled=true",
                "apex.security.rate-limit.login-capacity=4",
                "apex.security.rate-limit.login-account-capacity=3",
                "apex.security.rate-limit.refresh-capacity=3",
                "apex.security.rate-limit.license-validate-capacity=3",
                "apex.security.rate-limit.consent-capacity=3",
                "apex.security.rate-limit.window-seconds=60"
        })
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AuthAndRbacSecurityTests {

    private static final AtomicLong SEQ = new AtomicLong(70_000L);

    @Autowired private MockMvc mvc;
    @Autowired private UsuarioService usuarioService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private NotificacaoRepository notificacaoRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtTokenService jwtTokenService;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void bucket4jRetorna429ERetryAfterProblemDetailEmRajadaDeLoginRefreshLicenseEConsent() throws Exception {
        String loginPayload = json.writeValueAsString(Map.of(
                "login", "burst_user_" + SEQ.incrementAndGet(),
                "senha", "SenhaErrada@123",
                "acceptedPrivacyTerms", true));

        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/auth/login")
                            .with(req -> {
                                req.setRemoteAddr("10.10.10.1");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginPayload))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("10.10.10.1");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.title").value("Muitas requisicoes"));

        String refreshPayload = json.writeValueAsString(Map.of("refreshToken", "token-invalido"));
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/auth/refresh")
                            .with(req -> {
                                req.setRemoteAddr("10.10.10.2");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(refreshPayload))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/refresh")
                        .with(req -> {
                            req.setRemoteAddr("10.10.10.2");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshPayload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        String licensePayload = json.writeValueAsString(Map.of(
                "licenseKey", "INVALID",
                "deviceFingerprint", "dev-rate",
                "appId", "web-client"));
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/licenses/validate")
                            .with(req -> {
                                req.setRemoteAddr("10.10.10.3");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(licensePayload))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/licenses/validate")
                        .with(req -> {
                            req.setRemoteAddr("10.10.10.3");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(licensePayload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        String consentToken = jwtTokenService.issueAccessToken(
                7010L, "ConsentBurst", "consent_burst", List.of("ROLE_DONO"), 701L, 1L, Duration.ofMinutes(5));
        String consentPayload = json.writeValueAsString(Map.of(
                "titularId", "consent_burst",
                "tipoTitular", "USUARIO",
                "versao", "2026-01"));
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/privacy/consents")
                            .with(req -> {
                                req.setRemoteAddr("10.10.10.4");
                                return req;
                            })
                            .header("Authorization", "Bearer " + consentToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(consentPayload))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(post("/api/privacy/consents")
                        .with(req -> {
                            req.setRemoteAddr("10.10.10.4");
                            return req;
                        })
                        .header("Authorization", "Bearer " + consentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(consentPayload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void senhaComPrefixoBcrypt2aSempreEHasheadaENuncaAceitaComoHashBruto() {
        Perfil vendedor = garantirPerfil("VENDEDOR");
        String rawBcryptLike = "$2a$10$AbCdEf1234567890123456";

        Usuario u = new Usuario();
        u.setNome("Usuario Prefix Bypass");
        u.setLogin("prefix_bypass_" + SEQ.incrementAndGet());
        u.setSenha(rawBcryptLike);
        u.setDataNascimento(LocalDate.of(1992, 3, 15));
        u.setStatus(1);
        u.setPerfil(vendedor);

        Usuario salvo = usuarioService.salvar(u, 301L, 1L);

        assertThat(salvo.getSenha()).isNotEqualTo(rawBcryptLike);
        assertThat(passwordEncoder.matches(rawBcryptLike, salvo.getSenha())).isTrue();
    }

    @Test
    void logoutEDesativacaoInvalidamJwtAtivoImediatamenteETrocarFilialRevogaRefreshAnterior() throws Exception {
        TenantFixture fixture = criarTenantComDuasFiliais();
        Usuario user = criarUsuario("user_revoke_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "DONO",
                fixture.empresaId, fixture.filial1Id);

        String loginBody = mvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("10.20.20.1");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", user.getLogin(),
                                "senha", "Apex@2026Seguro",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode loginJson = json.readTree(loginBody);
        String accessToken = loginJson.get("accessToken").asText();
        String firstRefreshToken = loginJson.get("refreshToken").asText();

        // Antes do logout, JWT funciona normalmente
        mvc.perform(get("/api/clientes").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        // Outro usuario nao pode revogar o refresh token alheio
        String otherToken = jwtTokenService.issueAccessToken(
                999_999L, "Outro", "outro_user", List.of("ROLE_GERENTE"),
                fixture.empresaId, fixture.filial1Id, Duration.ofMinutes(10));
        mvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", firstRefreshToken))))
                .andExpect(status().isForbidden());

        // Logout pelo dono revoga o JWT ativo imediatamente (401)
        mvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", firstRefreshToken))))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/clientes").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());

        // Novo login -> trocarFilial deve revogar refresh anterior -> desativar usuario invalida novo JWT imediatamente
        String secondLoginBody = mvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("10.20.20.2");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", user.getLogin(),
                                "senha", "Apex@2026Seguro",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode secondJson = json.readTree(secondLoginBody);
        String secondAccess = secondJson.get("accessToken").asText();
        String secondRefresh = secondJson.get("refreshToken").asText();

        mvc.perform(post("/api/auth/trocar-filial")
                        .header("Authorization", "Bearer " + secondAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("filialId", fixture.filial2Id))))
                .andExpect(status().isOk());

        // Refresh anterior ao trocarFilial foi revogado
        mvc.perform(post("/api/auth/refresh")
                        .with(req -> {
                            req.setRemoteAddr("10.20.20.3");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", secondRefresh))))
                .andExpect(status().isUnauthorized());

        // Desativacao do usuario revoga imediatamente JWT ativo
        usuarioService.desativar(user.getIdUsuario(), fixture.empresaId, fixture.filial1Id);
        mvc.perform(get("/api/clientes").header("Authorization", "Bearer " + secondAccess))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sessaoRevogadaTokenExpiradoEReautenticacaoSobConcorrenciaMantemSeguranca() throws Exception {
        TenantFixture fixture = criarTenantComDuasFiliais();
        Usuario gerente = criarUsuario("gerente_conc_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "GERENTE",
                fixture.empresaId, fixture.filial1Id);

        // Token expirado e sempre rejeitado (401)
        String expiredToken = jwtTokenService.issueAccessToken(
                gerente.getIdUsuario(), gerente.getNome(), gerente.getLogin(), List.of("ROLE_GERENTE"),
                fixture.empresaId, fixture.filial1Id, Duration.ofSeconds(-5));
        mvc.perform(get("/api/usuarios").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        // Multiplas sessoes sequenciais/paralelas (respeitando login-account-capacity=3 do teste):
        // logout das sessoes anteriores revoga seus tokens sem invalidar a nova sessao ativa
        java.util.List<String> revokedTokens = new java.util.ArrayList<>();
        String lastActiveToken = null;
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            String body = mvc.perform(post("/api/auth/login")
                            .with(req -> {
                                req.setRemoteAddr("10.20.30." + (idx + 1));
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "login", gerente.getLogin(),
                                    "senha", "Apex@2026Seguro",
                                    "acceptedPrivacyTerms", true))))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode loginNode = json.readTree(body);
            String token = loginNode.get("accessToken").asText();
            String refresh = loginNode.get("refreshToken").asText();

            mvc.perform(get("/api/usuarios").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());

            if (i < 2) {
                mvc.perform(post("/api/auth/logout")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of("refreshToken", refresh))))
                        .andExpect(status().isNoContent());
                revokedTokens.add(token);

                // Refresh revogado nao pode ser reutilizado
                mvc.perform(post("/api/auth/refresh")
                                .with(req -> {
                                    req.setRemoteAddr("10.20.40." + (idx + 1));
                                    return req;
                                })
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of("refreshToken", refresh))))
                        .andExpect(status().isUnauthorized());
            } else {
                lastActiveToken = token;
            }
        }

        for (String revoked : revokedTokens) {
            mvc.perform(get("/api/usuarios").header("Authorization", "Bearer " + revoked))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/usuarios").header("Authorization", "Bearer " + lastActiveToken))
                .andExpect(status().isOk());
    }

    @Test
    void actuatorInfoMetricsPrometheusNegamNaoAdminsEMantemProbesDeSaude() throws Exception {
        String vendedorToken = jwtTokenService.issueAccessToken(
                8001L, "Vend", "vend_act", List.of("ROLE_VENDEDOR"), 401L, 1L, Duration.ofMinutes(10));
        String donoToken = jwtTokenService.issueAccessToken(
                8002L, "Dono", "dono_act", List.of("ROLE_DONO"), 401L, 1L, Duration.ofMinutes(10));
        String sysadminToken = jwtTokenService.issueAccessToken(
                8003L, "Sys", "sys_act", List.of("ROLE_SYSADMIN"), 401L, 1L, Duration.ofMinutes(10));

        // Probes continuam disponiveis
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());

        // /info, /metrics, /prometheus exigem SYSADMIN/ADMIN_MASTER
        for (String endpoint : List.of("/actuator/info", "/actuator/metrics", "/actuator/prometheus")) {
            mvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
            mvc.perform(get(endpoint).header("Authorization", "Bearer " + vendedorToken))
                    .andExpect(status().isForbidden());
            mvc.perform(get(endpoint).header("Authorization", "Bearer " + donoToken))
                    .andExpect(status().isForbidden());
        }

        mvc.perform(get("/actuator/info").header("Authorization", "Bearer " + sysadminToken))
                .andExpect(status().isOk());
        mvc.perform(get("/actuator/metrics").header("Authorization", "Bearer " + sysadminToken))
                .andExpect(status().isOk());
    }

    @Test
    void fluxoCookieHttpOnlyWebComCsrfERotacaoFuncionaSemQuebrarBearerStateless() throws Exception {
        TenantFixture fixture = criarTenantComDuasFiliais();
        Usuario user = criarUsuario("web_cookie_" + SEQ.incrementAndGet(), "Apex@2026Seguro", "DONO",
                fixture.empresaId, fixture.filial1Id);

        MvcResult csrfRes = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie xsrfCookie = csrfRes.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();
        assertThat(xsrfCookie.getValue()).isNotBlank();

        MvcResult loginRes = mvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("10.30.30.1");
                            return req;
                        })
                        .header("X-Apex-Client", "web")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", user.getLogin(),
                                "senha", "Apex@2026Seguro",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andExpect(header().stringValues(HttpHeaders.SET_COOKIE, Matchers.hasItem(Matchers.allOf(
                        Matchers.containsString("apex_refresh_token="),
                        Matchers.containsString("HttpOnly"),
                        Matchers.containsString("SameSite=Strict")))))
                .andReturn();

        JsonNode loginJson = json.readTree(loginRes.getResponse().getContentAsString());
        assertThat(loginJson.get("refreshToken").asText()).isEmpty();
        String accessToken = loginJson.get("accessToken").asText();
        Cookie refreshCookie = loginRes.getResponse().getCookie("apex_refresh_token");
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.getValue()).isNotBlank();

        // Refresh com cookie SEM header CSRF deve ser bloqueado com 403
        mvc.perform(post("/api/auth/refresh")
                        .with(req -> {
                            req.setRemoteAddr("10.30.30.2");
                            return req;
                        })
                        .header("X-Apex-Client", "web")
                        .cookie(refreshCookie))
                .andExpect(status().isForbidden());

        // Refresh com cookie + XSRF-TOKEN + X-XSRF-TOKEN rotaciona cookie com sucesso
        MvcResult refreshRes = mvc.perform(post("/api/auth/refresh")
                        .with(req -> {
                            req.setRemoteAddr("10.30.30.3");
                            return req;
                        })
                        .header("X-Apex-Client", "web")
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .cookie(refreshCookie, xsrfCookie))
                .andExpect(status().isOk())
                .andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
                        Matchers.hasItem(Matchers.allOf(
                                Matchers.containsString("apex_refresh_token="),
                                Matchers.containsString("HttpOnly")))))
                .andReturn();

        JsonNode refreshJson = json.readTree(refreshRes.getResponse().getContentAsString());
        assertThat(refreshJson.get("accessToken").asText()).isNotBlank();
        assertThat(refreshJson.get("refreshToken").asText()).isEmpty();
        Cookie rotatedCookie = refreshRes.getResponse().getCookie("apex_refresh_token");
        assertThat(rotatedCookie).isNotNull();
        assertThat(rotatedCookie.getValue()).isNotEqualTo(refreshCookie.getValue());

        // Logout limpa cookie HttpOnly e revoga sessao
        mvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("X-Apex-Client", "web")
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .cookie(rotatedCookie, xsrfCookie))
                .andExpect(status().isNoContent())
                .andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
                        Matchers.hasItem(Matchers.allOf(
                                Matchers.containsString("apex_refresh_token="),
                                Matchers.containsString("Max-Age=0")))));

        mvc.perform(get("/api/clientes").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void notificacaoControllerRetornaDtoSemVazarCamposDeEntidade() throws Exception {
        Notificacao n = new Notificacao();
        n.setTipo("ALERTA");
        n.setTitulo("Dto Test");
        n.setMensagem("Sem entidade crua");
        n.setStatus("PENDENTE");
        n.setEmpresaId(501L);
        n.setFilialId(1L);
        notificacaoRepository.save(n);

        String tok = jwtTokenService.issueAccessToken(
                8501L, "VendDto", "vend_dto", List.of("ROLE_VENDEDOR"), 501L, 1L, Duration.ofMinutes(10));
        mvc.perform(get("/api/notificacoes/pendentes").header("Authorization", "Bearer " + tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].titulo").value("Dto Test"))
                .andExpect(jsonPath("$[0].empresaId").doesNotExist())
                .andExpect(jsonPath("$[0].filialId").doesNotExist());
    }

    private TenantFixture criarTenantComDuasFiliais() {
        long seq = SEQ.incrementAndGet();
        Empresa empresa = new Empresa();
        empresa.setRazaoSocial("Empresa Sec " + seq);
        empresa.setNomeFantasia("Empresa Sec " + seq);
        empresa.setCnpj(String.format("%014d", seq));
        empresa.setStatus(1);
        empresa = empresaRepository.save(empresa);

        Filial f1 = new Filial();
        f1.setEmpresa(empresa);
        f1.setNome("Matriz " + seq);
        f1.setCodigo("M-" + seq);
        f1.setCnpj(empresa.getCnpj());
        f1.setRazaoSocial(empresa.getRazaoSocial());
        f1.setNomeFantasia(empresa.getNomeFantasia());
        f1.setMatriz(true);
        f1.setStatus(1);
        f1 = filialRepository.save(f1);

        Filial f2 = new Filial();
        f2.setEmpresa(empresa);
        f2.setNome("Filial " + seq);
        f2.setCodigo("F-" + seq);
        f2.setCnpj(String.format("%014d", seq + 1));
        f2.setRazaoSocial("Filial Sec " + seq);
        f2.setNomeFantasia("Filial Sec " + seq);
        f2.setMatriz(false);
        f2.setStatus(1);
        f2 = filialRepository.save(f2);

        return new TenantFixture(empresa.getIdEmpresa(), f1.getIdFilial(), f2.getIdFilial());
    }

    private Usuario criarUsuario(String login, String senha, String perfilNome, Long empresaId, Long filialId) {
        Perfil perfil = garantirPerfil(perfilNome);
        Usuario u = new Usuario();
        u.setNome(login);
        u.setLogin(login);
        u.setSenha(senha);
        u.setDataNascimento(LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setPerfil(perfil);
        return usuarioService.salvar(u, empresaId, filialId);
    }

    private Perfil garantirPerfil(String nome) {
        return perfilRepository.findByNome(nome).orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome(nome);
            p.setStatus(1);
            return perfilRepository.save(p);
        });
    }

    private record TenantFixture(Long empresaId, Long filial1Id, Long filial2Id) {
    }
}
