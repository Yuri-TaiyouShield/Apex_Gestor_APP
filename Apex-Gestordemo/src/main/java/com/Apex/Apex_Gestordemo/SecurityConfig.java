package com.Apex.Apex_Gestordemo;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final com.Apex.Apex_Gestordemo.security.JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(com.Apex.Apex_Gestordemo.security.JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    private static final String[] ADMIN_ROLES = {
            "SYSADMIN", "DONO_GERENTE", "DONO", "ADMIN_MASTER", "ADMIN", "ADMINISTRACAO", "GESTOR", "GERENTE"
    };
    private static final String[] MANAGER_ROLES = {
            "SYSADMIN", "DONO_GERENTE", "DONO", "ADMIN_MASTER", "ADMIN", "ADMINISTRACAO", "GESTOR", "GERENTE", "SUPERVISOR"
    };
    private static final String[] SALES_ROLES = {
            "VENDEDOR", "CAIXA", "SUPERVISOR", "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER",
            "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] CASHIER_ADMIN_ROLES = {
            "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] CASHIER_ROLES = {
            "CAIXA", "SUPERVISOR", "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER", "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] CASHIER_VIEW_ROLES = {
            "CAIXA", "SUPERVISOR", "FINANCEIRO", "FINANCAS", "AUDITOR", "CONTADOR",
            "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER", "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] STOCK_ROLES = {
            "ESTOQUISTA", "SUPERVISOR", "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER",
            "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] NF_ROLES = {
            "ESTOQUISTA", "DESPACHANTE", "FINANCEIRO", "FINANCAS",
            "SUPERVISOR", "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER", "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] FINANCE_ROLES = {
            "FINANCEIRO", "FINANCAS", "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER",
            "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] FINANCE_CLASSIFICATION_ROLES = {
            "FINANCEIRO", "FINANCAS", "CONTADOR", "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER",
            "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] FINANCE_READ_ROLES = {
            "FINANCEIRO", "FINANCAS", "AUDITOR", "CONTADOR",
            "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER", "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] FINANCE_COMPLIANCE_ROLES = {
            "FINANCEIRO", "FINANCAS", "AUDITOR", "CONTADOR", "ADVOGADO",
            "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO", "ADMIN_MASTER", "DONO", "DONO_GERENTE", "SYSADMIN"
    };
    private static final String[] PRIVACY_OWNER_ROLES = {
            "SYSADMIN", "DONO_GERENTE", "DONO"
    };
    private static final String[] AUDIT_VIEW_ROLES = {
            "SYSADMIN", "DONO_GERENTE", "DONO", "ADMIN_MASTER", "ADMIN", "ADMINISTRACAO",
            "GESTOR", "GERENTE", "AUDITOR", "FINANCEIRO", "FINANCAS"
    };
    private static final String[] STAFF_READ_ROLES = {
            "VENDEDOR", "CAIXA", "FINANCEIRO", "FINANCAS", "ESTOQUISTA", "DESPACHANTE",
            "MOTORISTA", "SEPARADOR", "CONFERENTE",
            "AUDITOR", "CONTADOR", "ADVOGADO", "SUPERVISOR", "GESTOR", "GERENTE", "ADMIN", "ADMINISTRACAO",
            "ADMIN_MASTER", "DONO", "DONO_GERENTE", "SYSADMIN"
    };

    @Value("${apex.security.require-auth:true}")
    private boolean requireAuthentication = true;

    @Value("${apex.security.cookie.secure:false}")
    private boolean cookieSecure = false;

    @Value("${apex.security.cors.allowed-origins:http://localhost,https://localhost,http://localhost:*,https://localhost:*,http://127.0.0.1,https://127.0.0.1,http://127.0.0.1:*,https://127.0.0.1:*,app://localhost,ionic://localhost,capacitor://localhost}")
    private String allowedOrigins = "http://localhost,https://localhost,http://localhost:*,https://localhost:*,http://127.0.0.1,https://127.0.0.1,http://127.0.0.1:*,https://127.0.0.1:*,app://localhost,ionic://localhost,capacitor://localhost";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokenRepository.setCookieCustomizer(cookie -> cookie.sameSite("Strict").secure(cookieSecure).path("/"));
        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        csrfRequestHandler.setCsrfRequestAttributeName(null);

        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(csrfRequestHandler)
                        .requireCsrfProtectionMatcher(cookieAuthenticatedMutationMatcher()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new HttpStatusEntryPoint(org.springframework.http.HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            response.getWriter().write("{\"message\":\"Acesso negado para esta operacao.\"}");
                        }))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'self'; form-action 'self'"))
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .preload(true)
                                .maxAgeInSeconds(31536000)));
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        if (!requireAuthentication) {
            throw new IllegalStateException("Autenticacao obrigatoria: defina APEX_SECURITY_REQUIRE_AUTH=true apenas em ambientes explicitamente locais.");
        }
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness")
                        .permitAll()
                        .requestMatchers("/actuator/info", "/actuator/metrics", "/actuator/metrics/**",
                                "/actuator/prometheus")
                        .hasAnyRole("SYSADMIN", "ADMIN_MASTER")
                        .requestMatchers("/actuator/**")
                        .hasAnyRole("SYSADMIN", "ADMIN_MASTER")
                        .requestMatchers(HttpMethod.GET, api("/auth/csrf")).permitAll()
                        .requestMatchers(HttpMethod.POST, api("/auth/login", "/auth/refresh",
                                "/licenses/validate", "/pagamentos/pix/webhook")).permitAll()
                        .requestMatchers(api("/privacy/admin/**", "/privacy/requests", "/privacy/export/**",
                                "/privacy/clientes/**"))
                        .hasAnyRole(PRIVACY_OWNER_ROLES)
                        .requestMatchers(api("/financeiro/documentos/**"))
                        .hasAnyRole(FINANCE_COMPLIANCE_ROLES)
                        .requestMatchers(HttpMethod.GET, api("/financeiro/**"))
                        .hasAnyRole(FINANCE_READ_ROLES)
                        .requestMatchers(api("/financeiro/plano-contas/**", "/financeiro/centros-custo/**",
                                "/financeiro/classificacoes/**", "/financeiro/consolidacao/**"))
                        .hasAnyRole(FINANCE_CLASSIFICATION_ROLES)
                        .requestMatchers(api("/financeiro/**"))
                        .hasAnyRole(FINANCE_ROLES)
                        .requestMatchers(HttpMethod.GET, api("/formaspagamento/**", "/condicoes-pagamento/**",
                                "/categorias/**", "/grupos-produtos/**"))
                        .hasAnyRole(STAFF_READ_ROLES)
                        .requestMatchers(HttpMethod.GET, api("/despesas/**", "/relatorios/**"))
                        .hasAnyRole(FINANCE_READ_ROLES)
                        .requestMatchers(HttpMethod.POST, api("/despesas/tipos"))
                        .hasAnyRole(FINANCE_CLASSIFICATION_ROLES)
                        .requestMatchers(HttpMethod.PUT, api("/despesas/tipos/**"))
                        .hasAnyRole(FINANCE_CLASSIFICATION_ROLES)
                        .requestMatchers(api("/despesas/**", "/relatorios/**", "/admcalc/**",
                                "/condicoes-pagamento/**"))
                        .hasAnyRole(FINANCE_ROLES)
                        .requestMatchers(HttpMethod.GET, api("/caixa/atual", "/caixa/historico",
                                "/caixa/operacao/atual", "/caixa/operacao/*/conferencia",
                                "/caixa/terminais", "/caixa/sessoes-abertas"))
                        .hasAnyRole(CASHIER_VIEW_ROLES)
                        .requestMatchers(HttpMethod.POST, api("/caixa/operacao/**", "/caixa/terminais/**",
                                "/caixa/abrir", "/caixa/*/fechar"))
                        .hasAnyRole(CASHIER_ADMIN_ROLES)
                        .requestMatchers(api("/caixa/**"))
                        .hasAnyRole(CASHIER_ROLES)
                        .requestMatchers(HttpMethod.GET, api("/filiais/minhas"))
                        .hasAnyRole(STAFF_READ_ROLES)
                        .requestMatchers(api("/filiais/**"))
                        .hasAnyRole(PRIVACY_OWNER_ROLES)
                        .requestMatchers(api("/grupos-produtos/**", "/categorias/**", "/formaspagamento/**"))
                        .hasAnyRole(ADMIN_ROLES)
                        .requestMatchers(HttpMethod.GET, api("/perfis/**", "/menus/**"))
                        .hasAnyRole(ADMIN_ROLES)
                        .requestMatchers(api("/perfis/**", "/menus/**"))
                        .hasRole("SYSADMIN")
                        .requestMatchers(api("/usuarios/**"))
                        .hasAnyRole(ADMIN_ROLES)
                        .requestMatchers(api("/auditoria/**"))
                        .hasAnyRole(AUDIT_VIEW_ROLES)
                        .requestMatchers(HttpMethod.GET, api("/nfs/**"))
                        .hasAnyRole(NF_ROLES)
                        .requestMatchers(HttpMethod.POST, api("/nfs/**"))
                        .hasAnyRole(NF_ROLES)
                        .requestMatchers(api("/estoque/**"))
                        .hasAnyRole(STOCK_ROLES)
                        .requestMatchers(HttpMethod.PATCH, api("/produtos/**"))
                        .hasAnyRole(STOCK_ROLES)
                        .requestMatchers(HttpMethod.POST, api("/produtos/**"))
                        .hasAnyRole(STOCK_ROLES)
                        .requestMatchers(HttpMethod.PUT, api("/produtos/**"))
                        .hasAnyRole(STOCK_ROLES)
                        .requestMatchers(HttpMethod.PATCH, api("/vendas/*/cancelar"))
                        .hasAnyRole(MANAGER_ROLES)
                        .requestMatchers(HttpMethod.POST, api("/vendas/**"))
                        .hasAnyRole(SALES_ROLES)
                        .requestMatchers(HttpMethod.PATCH, api("/vendas/**"))
                        .hasAnyRole(SALES_ROLES)
                        .requestMatchers(api("/logistica/**"))
                        .hasAnyRole(STAFF_READ_ROLES)
                        .anyRequest().authenticated());

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(parseAllowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Idempotency-Key",
                "X-Requested-With",
                "X-Trace-Id",
                "X-Client-Platform",
                "X-Apex-Client",
                "X-XSRF-TOKEN",
                "X-CSRF-TOKEN",
                "X-Apex-License-Key",
                "X-Apex-Device-Fingerprint",
                "X-Apex-App-Id",
                "X-Apex-Tenant-Code"));
        configuration.setExposedHeaders(List.of("X-Trace-Id", "Retry-After"));
        configuration.setMaxAge(3600L);
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private RequestMatcher cookieAuthenticatedMutationMatcher() {
        Set<String> safeMethods = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
        return (HttpServletRequest request) -> {
            if (safeMethods.contains(request.getMethod().toUpperCase())) {
                return false;
            }
            String uri = request.getRequestURI();
            if (uri != null && uri.startsWith("/actuator/")) {
                return false;
            }
            String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
                return false;
            }
            return hasRefreshCookie(request);
        };
    }

    private boolean hasRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }
        for (Cookie cookie : cookies) {
            if (com.apexgestor.security.AuthCookieService.REFRESH_COOKIE_NAME.equals(cookie.getName())
                    && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return true;
            }
        }
        return false;
    }

    private static String[] api(String... suffixes) {
        List<String> expanded = new ArrayList<>(suffixes.length * 2);
        for (String suffix : suffixes) {
            String normalized = suffix.startsWith("/") ? suffix : "/" + suffix;
            expanded.add("/api" + normalized);
            expanded.add("/api/v1" + normalized);
        }
        return expanded.toArray(String[]::new);
    }

    private List<String> parseAllowedOrigins() {
        return Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isBlank())
                .toList();
    }
}
