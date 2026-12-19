package Service;

import DTO.AuthResponseDTO;
import DTO.LoginRequestDTO;
import DTO.RefreshTokenRequestDTO;
import Model.Filial;
import Model.RefreshToken;
import Model.Usuario;
import Repository.FilialRepository;
import Repository.RefreshTokenRepository;
import Repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String FALLBACK_DUMMY_BCRYPT =
            "$2a$10$7EqJtq98hPqEX7fNZaFWoOHiZ9nJ7lP2oA6mM4rT9s1kU8qW3xYzK";
    private static final Set<String> CLIENT_PROFILES = Set.of(
            "CLIENTE",
            "CLIENTE_B2C",
            "ROLE_CLIENTE",
            "ROLE_CLIENTE_B2C"
    );

    private final UsuarioRepository usuarioRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final DataProtectionService dataProtectionService;
    private final String dummyPasswordHash;
    private final SecureRandom secureRandom = new SecureRandom();

    private final FilialRepository filialRepository;
    private final FilialAccessGuardService filialAccessGuardService;
    private final AuditTrailService auditTrailService;
    private final ConsentimentoPrivacidadeService consentimentoPrivacidadeService;

    @Value("${apex.security.jwt.refresh-token-days:30}")
    private long refreshTokenDays;

    public AuthService(
            UsuarioRepository usuarioRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            DataProtectionService dataProtectionService
    ) {
        this.usuarioRepository = usuarioRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.dataProtectionService = dataProtectionService;
        this.filialRepository = null;
        this.filialAccessGuardService = null;
        this.auditTrailService = null;
        this.consentimentoPrivacidadeService = null;
        String encodedDummy = passwordEncoder != null ? passwordEncoder.encode("apex-constant-time-dummy") : null;
        this.dummyPasswordHash = (encodedDummy == null || encodedDummy.isBlank()) ? FALLBACK_DUMMY_BCRYPT : encodedDummy;
    }

    @Autowired
    public AuthService(
            UsuarioRepository usuarioRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            DataProtectionService dataProtectionService,
            ObjectProvider<FilialRepository> filialRepositoryProvider,
            ObjectProvider<FilialAccessGuardService> filialAccessGuardProvider,
            ObjectProvider<AuditTrailService> auditTrailProvider,
            ObjectProvider<ConsentimentoPrivacidadeService> consentimentoPrivacidadeProvider
    ) {
        this.usuarioRepository = usuarioRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.dataProtectionService = dataProtectionService;
        this.filialRepository = filialRepositoryProvider == null ? null : filialRepositoryProvider.getIfAvailable();
        this.filialAccessGuardService = filialAccessGuardProvider == null ? null : filialAccessGuardProvider.getIfAvailable();
        this.auditTrailService = auditTrailProvider == null ? null : auditTrailProvider.getIfAvailable();
        this.consentimentoPrivacidadeService = consentimentoPrivacidadeProvider == null
                ? null : consentimentoPrivacidadeProvider.getIfAvailable();
        String encodedDummy = passwordEncoder != null ? passwordEncoder.encode("apex-constant-time-dummy") : null;
        this.dummyPasswordHash = (encodedDummy == null || encodedDummy.isBlank()) ? FALLBACK_DUMMY_BCRYPT : encodedDummy;
    }

    @Transactional
    public AuthResponseDTO login(LoginRequestDTO request, HttpServletRequest servletRequest) {
        if (!Boolean.TRUE.equals(request.acceptedPrivacyTerms())) {
            throw new IllegalArgumentException("Aceite a politica de privacidade para acessar o ambiente.");
        }
        String login = request.login().trim().toLowerCase(Locale.ROOT);
        Optional<Usuario> found = usuarioRepository.findByLogin(login);
        if (found.isEmpty()) {
            // Executa verificacao BCrypt dummy para mitigar enumeracao de usuarios por tempo de resposta.
            passwordEncoder.matches(request.senha(), dummyPasswordHash);
            throw new BadCredentialsException("Credenciais invalidas");
        }

        Usuario usuario = found.get();
        boolean passwordMatches = passwordEncoder.matches(request.senha(), usuario.getSenha());
        if (usuario.getStatus() == 0 || usuario.getEmpresaId() == null || usuario.getFilialId() == null
                || !passwordMatches) {
            throw new BadCredentialsException("Credenciais invalidas");
        }
        if (isClientProfile(usuario)) {
            throw new AccessDeniedException("Acesso de login para perfil cliente foi desabilitado.");
        }

        if (consentimentoPrivacidadeService != null && Boolean.TRUE.equals(request.acceptedPrivacyTerms())) {
            consentimentoPrivacidadeService.registrarAcessoSistema(
                    usuario, request.consentVersion(), servletRequest);
        }

        String refreshToken = issueRefreshToken(usuario, usuario.getFilialId(), servletRequest);
        return authResponseComFilial(usuario, usuario.getFilialId(), refreshToken);
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AuthResponseDTO refresh(RefreshTokenRequestDTO request, HttpServletRequest servletRequest) {
        String hash = dataProtectionService.hash(request.refreshToken());
        RefreshToken current = refreshTokenRepository.findForUpdateByTokenHash(hash)
                .orElseThrow(() -> new BadCredentialsException("Refresh token invalido"));

        if (current.getRevokedAt() != null) {
            revokeActiveTokens(current.getUsuario());
            throw new BadCredentialsException("Refresh token expirado ou revogado");
        }
        if (current.getExpiresAt().isBefore(LocalDateTime.now())
                || current.getUsuario() == null
                || current.getUsuario().getStatus() == 0
                || current.getUsuario().getEmpresaId() == null
                || current.getUsuario().getFilialId() == null) {
            throw new BadCredentialsException("Refresh token expirado ou usuario inativo");
        }
        if (isClientProfile(current.getUsuario())) {
            revokeActiveTokens(current.getUsuario());
            throw new BadCredentialsException("Refresh token expirado ou usuario inativo");
        }

        Usuario usuario = current.getUsuario();
        final Long requestedFilialId = current.getFilialId() != null ? current.getFilialId() : usuario.getFilialId();
        Long targetFilialId = requestedFilialId;
        if (filialAccessGuardService != null) {
            List<Filial> autorizadas = filialAccessGuardService.listarFiliaisAutorizadasPorUsuario(usuario);
            boolean targetAutorizada = autorizadas.stream()
                    .anyMatch(f -> Objects.equals(f.getIdFilial(), requestedFilialId));
            if (!targetAutorizada) {
                boolean homeAutorizada = autorizadas.stream()
                        .anyMatch(f -> Objects.equals(f.getIdFilial(), usuario.getFilialId()));
                if (!homeAutorizada) {
                    revokeActiveTokens(usuario);
                    throw new BadCredentialsException("Refresh token sem filial autorizada ativa.");
                }
                targetFilialId = usuario.getFilialId();
            }
        }

        current.setRevokedAt(LocalDateTime.now());
        refreshTokenRepository.save(current);
        String newRefreshToken = issueRefreshToken(usuario, targetFilialId, servletRequest);
        return authResponseComFilial(usuario, targetFilialId, newRefreshToken);
    }

    @Transactional
    public AuthResponseDTO trocarFilial(Long filialIdDestino, String login, Long empresaId, Long filialAtualId,
            HttpServletRequest servletRequest) {
        Usuario usuario = usuarioRepository.findByLogin(login)
                .orElseThrow(() -> new BadCredentialsException("Usuario autenticado nao encontrado."));
        if (usuario.getStatus() == 0 || !Objects.equals(usuario.getEmpresaId(), empresaId)) {
            throw new AccessDeniedException("Usuario fora do escopo da empresa ativa.");
        }
        if (filialAccessGuardService == null) {
            throw new IllegalStateException("Servico de guarda de filiais indisponivel.");
        }
        Filial destino = filialAccessGuardService.validarAcessoFilial(servletRequest, empresaId, filialAtualId, filialIdDestino);
        List<String> roles = jwtTokenService.response(usuario, null).roles();
        Duration ttl = Duration.ofMinutes(30);
        String accessToken = jwtTokenService.issueAccessToken(
                usuario.getIdUsuario(),
                usuario.getNome(),
                usuario.getLogin(),
                roles,
                empresaId,
                destino.getIdFilial(),
                ttl);
        revokeActiveTokens(usuario);
        String refreshToken = issueRefreshToken(usuario, destino.getIdFilial(), servletRequest);
        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("FILIAL_TROCADA", "Filial", destino.getIdFilial(), "Sessao",
                    "filial=" + filialAtualId,
                    "filial=" + destino.getIdFilial() + ";cnpj=" + destino.getCnpj(),
                    servletRequest, "Troca de filial ativa pelo usuario.");
        }
        return new AuthResponseDTO(
                accessToken,
                refreshToken,
                Instant.now().plus(ttl),
                "Bearer",
                usuario.getIdUsuario(),
                usuario.getNome(),
                usuario.getLogin(),
                roles,
                empresaId,
                destino.getIdFilial(),
                destino.getNome(),
                destino.getCnpj());
    }

    @Transactional
    public void logout(RefreshTokenRequestDTO request) {
        logout(request, null);
    }

    @Transactional
    public void logout(RefreshTokenRequestDTO request, Long authenticatedUserId) {
        if (request == null || request.refreshToken() == null || request.refreshToken().isBlank()) {
            if (authenticatedUserId != null) {
                usuarioRepository.findById(authenticatedUserId).ifPresent(this::revokeActiveTokens);
            }
            return;
        }
        String hash = dataProtectionService.hash(request.refreshToken());
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            if (authenticatedUserId != null && token.getUsuario() != null
                    && !Objects.equals(token.getUsuario().getIdUsuario(), authenticatedUserId)) {
                throw new AccessDeniedException("Refresh token pertence a outro usuario.");
            }
            token.setRevokedAt(LocalDateTime.now());
            refreshTokenRepository.save(token);
        });
    }

    private AuthResponseDTO authResponseComFilial(Usuario usuario, Long filialId, String refreshToken) {
        String filialNome = null;
        String filialCnpj = null;
        if (filialRepository != null && usuario.getEmpresaId() != null && filialId != null) {
            var opt = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, usuario.getEmpresaId());
            if (opt.isPresent()) {
                filialNome = opt.get().getNome();
                filialCnpj = opt.get().getCnpj();
            }
        }
        return jwtTokenService.response(usuario, filialId, refreshToken, filialNome, filialCnpj);
    }

    private void revokeActiveTokens(Usuario usuario) {
        if (usuario == null) {
            return;
        }
        List<RefreshToken> activeTokens = refreshTokenRepository.findByUsuarioAndRevokedAtIsNull(usuario);
        if (activeTokens.isEmpty()) {
            return;
        }
        LocalDateTime revokedAt = LocalDateTime.now();
        activeTokens.forEach(token -> token.setRevokedAt(revokedAt));
        refreshTokenRepository.saveAll(activeTokens);
    }

    private boolean isClientProfile(Usuario usuario) {
        if (usuario == null || usuario.getPerfil() == null || usuario.getPerfil().getNome() == null) {
            return false;
        }
        String normalized = Normalizer.normalize(usuario.getPerfil().getNome().trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9]", "_")
                .replaceAll("^_+|_+$", "")
                .toUpperCase(Locale.ROOT);
        return CLIENT_PROFILES.contains(normalized);
    }

    private String issueRefreshToken(Usuario usuario, Long filialId, HttpServletRequest request) {
        byte[] random = new byte[48];
        secureRandom.nextBytes(random);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(random);

        RefreshToken token = new RefreshToken();
        token.setUsuario(usuario);
        token.setFilialId(filialId != null ? filialId : usuario.getFilialId());
        token.setTokenHash(dataProtectionService.hash(rawToken));
        token.setCreatedAt(LocalDateTime.now());
        token.setExpiresAt(LocalDateTime.now().plusDays(refreshTokenDays));
        token.setIpHash(dataProtectionService.hash(clientIp(request)));
        token.setUserAgentHash(dataProtectionService.hash(request == null ? null : request.getHeader("User-Agent")));
        refreshTokenRepository.save(token);
        return rawToken;
    }

    private String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        return request.getRemoteAddr();
    }
}
