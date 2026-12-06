package Controller;

import DTO.AuthResponseDTO;
import DTO.LoginRequestDTO;
import DTO.RefreshTokenRequestDTO;
import DTO.TrocarFilialRequestDTO;
import Service.AuditLogService;
import Service.AuthService;
import Service.JwtTokenService;
import Service.PrivacyGuardService;
import Service.TenantScopeService;
import com.apexgestor.security.AuthCookieService;
import com.apexgestor.security.JwtSessionDenylistService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/auth", "/api/v1/auth"})
public class AuthController {

    private final AuthService authService;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private PrivacyGuardService privacyGuardService;
    @Autowired(required = false)
    private TenantScopeService tenantScopeService;
    @Autowired(required = false)
    private AuthCookieService authCookieService;
    @Autowired(required = false)
    private JwtSessionDenylistService jwtSessionDenylistService;
    @Autowired(required = false)
    private JwtTokenService jwtTokenService;

    public AuthController(AuthService authService, AuditLogService auditLogService) {
        this.authService = authService;
        this.auditLogService = auditLogService;
    }

    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken csrfToken) {
        if (csrfToken != null) {
            csrfToken.getToken();
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequestDTO request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        if (!Boolean.TRUE.equals(request.acceptedPrivacyTerms())) {
            return problem(HttpStatus.BAD_REQUEST, "Consentimento obrigatorio",
                    "Aceite a politica de privacidade para acessar o ambiente.");
        }
        AuthResponseDTO response = authService.login(request, servletRequest);
        return ResponseEntity.ok(applyCookieIfWeb(response, servletRequest, servletResponse));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponseDTO> refresh(
            @RequestBody(required = false) RefreshTokenRequestDTO request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        String cookieToken = authCookieService != null ? authCookieService.extractRefreshToken(servletRequest) : null;
        String bodyToken = request != null ? request.refreshToken() : null;
        String resolved = (cookieToken != null && !cookieToken.isBlank()) ? cookieToken : bodyToken;
        if (resolved == null || resolved.isBlank()) {
            throw new IllegalArgumentException("Refresh token obrigatorio.");
        }
        AuthResponseDTO response = authService.refresh(new RefreshTokenRequestDTO(resolved.trim()), servletRequest);
        return ResponseEntity.ok(applyCookieIfWeb(response, servletRequest, servletResponse));
    }

    @PostMapping("/trocar-filial")
    public ResponseEntity<AuthResponseDTO> trocarFilial(@Valid @RequestBody TrocarFilialRequestDTO request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        String login = privacyGuardService.currentUserLogin(servletRequest);
        Long empresaId = tenantScopeService.empresaId(servletRequest);
        Long filialAtualId = tenantScopeService.filialId(servletRequest);
        AuthResponseDTO response = authService.trocarFilial(
                request.filialId(), login, empresaId, filialAtualId, servletRequest);
        return ResponseEntity.ok(applyCookieIfWeb(response, servletRequest, servletResponse));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) LogoutRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse,
            Authentication authentication) {
        JwtTokenService.JwtClaims claims = resolveClaims(servletRequest, authentication);
        if (jwtSessionDenylistService != null && claims != null) {
            if (claims.sid() != null) {
                jwtSessionDenylistService.revokeSession(claims.sid());
            } else if (claims.userId() != null) {
                jwtSessionDenylistService.revokeUserSessions(claims.userId());
            }
        }
        Long authenticatedUserId = claims != null ? claims.userId() : null;
        String bodyToken = request != null ? request.refreshToken() : null;
        String cookieToken = authCookieService != null ? authCookieService.extractRefreshToken(servletRequest) : null;
        String refreshToken = (bodyToken != null && !bodyToken.isBlank()) ? bodyToken : cookieToken;
        RefreshTokenRequestDTO refreshRequest = (refreshToken != null && !refreshToken.isBlank())
                ? new RefreshTokenRequestDTO(refreshToken.trim())
                : null;
        if (refreshRequest != null || authenticatedUserId != null) {
            authService.logout(refreshRequest, authenticatedUserId);
        }
        if (authCookieService != null) {
            authCookieService.clearRefreshCookie(servletResponse, servletRequest);
        }
        auditLogService.recordLogout(servletRequest, authentication, request == null ? null : request.reason());
        return ResponseEntity.noContent().build();
    }

    private AuthResponseDTO applyCookieIfWeb(
            AuthResponseDTO response,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        if (authCookieService != null && authCookieService.isCookieMode(servletRequest)) {
            authCookieService.writeRefreshCookie(servletResponse, response.refreshToken(), servletRequest);
            return new AuthResponseDTO(
                    response.accessToken(),
                    "",
                    response.expiresAt(),
                    response.tokenType(),
                    response.usuarioId(),
                    response.nome(),
                    response.login(),
                    response.roles(),
                    response.empresaId(),
                    response.filialId(),
                    response.filialNome(),
                    response.filialCnpj());
        }
        return response;
    }

    private JwtTokenService.JwtClaims resolveClaims(HttpServletRequest request, Authentication authentication) {
        if (authentication != null && authentication.getDetails() instanceof JwtTokenService.JwtClaims claims) {
            return claims;
        }
        if (jwtTokenService != null && request != null) {
            String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
                try {
                    return jwtTokenService.parseAndValidate(authorization.substring(7).trim());
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return ResponseEntity.status(status).body(problem);
    }

    public record LogoutRequest(String reason, String refreshToken) {
    }
}
