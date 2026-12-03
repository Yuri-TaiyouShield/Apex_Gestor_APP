package Controller;

import DTO.AuthResponseDTO;
import DTO.LoginRequestDTO;
import DTO.RefreshTokenRequestDTO;
import DTO.TrocarFilialRequestDTO;
import Service.AuditLogService;
import Service.AuthService;
import Service.PrivacyGuardService;
import Service.TenantScopeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private PrivacyGuardService privacyGuardService;
    @Autowired(required = false)
    private TenantScopeService tenantScopeService;

    public AuthController(AuthService authService, AuditLogService auditLogService) {
        this.authService = authService;
        this.auditLogService = auditLogService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequestDTO request,
            HttpServletRequest servletRequest) {
        if (!Boolean.TRUE.equals(request.acceptedPrivacyTerms())) {
            return problem(HttpStatus.BAD_REQUEST, "Consentimento obrigatorio",
                    "Aceite a politica de privacidade para acessar o ambiente.");
        }
        return ResponseEntity.ok(authService.login(request, servletRequest));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponseDTO> refresh(@Valid @RequestBody RefreshTokenRequestDTO request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.ok(authService.refresh(request, servletRequest));
    }

    @PostMapping("/trocar-filial")
    public ResponseEntity<AuthResponseDTO> trocarFilial(@Valid @RequestBody TrocarFilialRequestDTO request,
            HttpServletRequest servletRequest) {
        String login = privacyGuardService.currentUserLogin(servletRequest);
        Long empresaId = tenantScopeService.empresaId(servletRequest);
        Long filialAtualId = tenantScopeService.filialId(servletRequest);
        return ResponseEntity.ok(
                authService.trocarFilial(request.filialId(), login, empresaId, filialAtualId, servletRequest));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) LogoutRequest request,
            HttpServletRequest servletRequest, Authentication authentication) {
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            authService.logout(new RefreshTokenRequestDTO(request.refreshToken()));
        }
        auditLogService.recordLogout(servletRequest, authentication, request == null ? null : request.reason());
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return ResponseEntity.status(status).body(problem);
    }

    public record LogoutRequest(String reason, String refreshToken) {
    }
}
