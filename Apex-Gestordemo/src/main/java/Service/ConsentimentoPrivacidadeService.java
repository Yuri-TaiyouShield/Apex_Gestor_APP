package Service;

import DTO.ConsentimentoRequestDTO;
import DTO.ConsentimentoResponseDTO;
import Model.ConsentimentoPrivacidade;
import Model.Usuario;
import Repository.ClienteRepository;
import Repository.ConsentimentoPrivacidadeRepository;
import Repository.UsuarioRepository;
import com.apexgestor.shared.web.TenantContext;
import com.apexgestor.shared.web.TenantContextMissingException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ConsentimentoPrivacidadeService {

    private final ConsentimentoPrivacidadeRepository repository;
    private final PrivacyGuardService privacyGuardService;
    private final AuditTrailService auditTrailService;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;

    @Autowired
    public ConsentimentoPrivacidadeService(
            ConsentimentoPrivacidadeRepository repository,
            PrivacyGuardService privacyGuardService,
            AuditTrailService auditTrailService,
            ObjectProvider<ClienteRepository> clienteRepositoryProvider,
            ObjectProvider<UsuarioRepository> usuarioRepositoryProvider) {
        this.repository = repository;
        this.privacyGuardService = privacyGuardService;
        this.auditTrailService = auditTrailService;
        this.clienteRepository = clienteRepositoryProvider == null ? null : clienteRepositoryProvider.getIfAvailable();
        this.usuarioRepository = usuarioRepositoryProvider == null ? null : usuarioRepositoryProvider.getIfAvailable();
    }

    public ConsentimentoResponseDTO registrar(ConsentimentoRequestDTO request, HttpServletRequest httpRequest) {
        if (request == null) {
            throw new IllegalArgumentException("Dados do consentimento sao obrigatorios.");
        }
        Long empresaId = resolveEmpresaId(httpRequest);
        Long filialId = resolveFilialId(httpRequest);
        requireTenant(empresaId, filialId);

        String titularId = required(request.titularId(), "Titular do consentimento e obrigatorio.");
        String tipoTitular = defaultText(request.tipoTitular(), "USUARIO");
        String finalidade = defaultText(request.finalidade(), "ACESSO_SISTEMA");
        String versao = required(request.versao(), "Versao do termo e obrigatoria.");
        String canal = defaultText(request.canal(), "WEB");

        validarTitularPertenceAoTenant(titularId, tipoTitular, empresaId, filialId);

        ConsentimentoPrivacidade consentimento = new ConsentimentoPrivacidade();
        consentimento.setTitularId(titularId);
        consentimento.setTipoTitular(tipoTitular);
        consentimento.setDocumentoHash(privacyGuardService.sha256(request.documento()));
        consentimento.setFinalidade(finalidade);
        consentimento.setVersaoTermo(versao);
        consentimento.setOrigem(canal);
        consentimento.setStatus("ATIVO");
        consentimento.setEmpresaId(empresaId);
        consentimento.setFilialId(filialId);

        ConsentimentoPrivacidade salvo = repository.save(consentimento);
        auditTrailService.registrarPrivacidade(
                "CONSENTIMENTO_REGISTRADO",
                "ConsentimentoPrivacidade",
                salvo.getIdConsentimento(),
                "Privacidade",
                null,
                "titular=" + salvo.getTitularId() + ";finalidade=" + salvo.getFinalidade()
                        + ";versao=" + salvo.getVersaoTermo(),
                httpRequest,
                "Aceite contextual registrado no fluxo operacional.");

        return new ConsentimentoResponseDTO(
                salvo.getIdConsentimento(),
                salvo.getTitularId(),
                salvo.getTipoTitular(),
                salvo.getFinalidade(),
                salvo.getVersaoTermo(),
                salvo.getStatus(),
                salvo.getAceitoEm());
    }

    @Transactional
    public ConsentimentoResponseDTO registrarAcessoSistema(
            Usuario usuario,
            String consentVersion,
            HttpServletRequest httpRequest) {
        if (usuario == null || usuario.getIdUsuario() == null) {
            throw new IllegalArgumentException("Usuario autenticado obrigatorio para registrar consentimento.");
        }
        Long empresaId = usuario.getEmpresaId();
        Long filialId = usuario.getFilialId();
        requireTenant(empresaId, filialId);

        String titularId = String.valueOf(usuario.getIdUsuario());
        String versao = defaultText(consentVersion, "2026-01");
        String canal = resolveCanal(httpRequest);

        var existenteAtivo = repository.findByTitularIdAndTipoTitularAndFinalidadeAndStatus(
                        titularId, "USUARIO", "ACESSO_SISTEMA", "ATIVO")
                .stream()
                .filter(c -> Objects.equals(c.getEmpresaId(), empresaId)
                        && Objects.equals(c.getFilialId(), filialId)
                        && versao.equalsIgnoreCase(c.getVersaoTermo()))
                .findFirst();
        if (existenteAtivo.isPresent()) {
            ConsentimentoPrivacidade c = existenteAtivo.get();
            return toResponse(c);
        }

        ConsentimentoPrivacidade consentimento = new ConsentimentoPrivacidade();
        consentimento.setTitularId(titularId);
        consentimento.setTipoTitular("USUARIO");
        consentimento.setFinalidade("ACESSO_SISTEMA");
        consentimento.setVersaoTermo(versao);
        consentimento.setOrigem(canal);
        consentimento.setStatus("ATIVO");
        consentimento.setEmpresaId(empresaId);
        consentimento.setFilialId(filialId);

        ConsentimentoPrivacidade salvo = repository.save(consentimento);
        auditTrailService.registrarSistema(
                "CONSENTIMENTO_REGISTRADO",
                "ConsentimentoPrivacidade",
                salvo.getIdConsentimento(),
                null,
                "titular=" + salvo.getTitularId() + ";finalidade=ACESSO_SISTEMA;versao=" + salvo.getVersaoTermo(),
                empresaId,
                filialId);

        return toResponse(salvo);
    }

    @Transactional
    public ConsentimentoResponseDTO revogar(Long consentId, String motivo, HttpServletRequest httpRequest) {
        Long empresaId = resolveEmpresaId(httpRequest);
        Long filialId = resolveFilialId(httpRequest);
        requireTenant(empresaId, filialId);

        ConsentimentoPrivacidade consentimento = repository.findById(consentId)
                .orElseThrow(() -> new EntityNotFoundException("Consentimento nao encontrado."));
        if (!Objects.equals(consentimento.getEmpresaId(), empresaId)
                || !Objects.equals(consentimento.getFilialId(), filialId)) {
            throw new EntityNotFoundException("Consentimento nao encontrado.");
        }

        boolean privacyOwner = httpRequest != null && privacyGuardService.isPrivacyOwner(httpRequest);
        Long actorUserId = httpRequest != null ? privacyGuardService.currentUserId(httpRequest) : null;
        String actorLogin = httpRequest != null ? privacyGuardService.currentUserLogin(httpRequest) : null;
        boolean sameUserTitular = "USUARIO".equalsIgnoreCase(consentimento.getTipoTitular())
                && ((actorUserId != null && String.valueOf(actorUserId).equals(consentimento.getTitularId()))
                        || (actorLogin != null && !actorLogin.isBlank()
                                && actorLogin.equalsIgnoreCase(consentimento.getTitularId())));
        if (!privacyOwner && !sameUserTitular) {
            throw new AccessDeniedException("Permissao insuficiente para revogar este consentimento LGPD.");
        }

        if ("REVOGADO".equalsIgnoreCase(consentimento.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Consentimento ja foi revogado anteriormente.");
        }

        String anterior = "status=" + consentimento.getStatus();
        consentimento.setStatus("REVOGADO");
        consentimento.setRevogadoEm(LocalDateTime.now());
        ConsentimentoPrivacidade salvo = repository.save(consentimento);

        String justificativa = (motivo != null && !motivo.isBlank())
                ? motivo.trim()
                : "Revogacao de consentimento LGPD solicitada pelo titular/responsavel.";
        auditTrailService.registrarPrivacidade(
                "CONSENTIMENTO_REVOGADO",
                "ConsentimentoPrivacidade",
                salvo.getIdConsentimento(),
                "Privacidade",
                anterior,
                "status=REVOGADO;titular=" + salvo.getTitularId() + ";finalidade=" + salvo.getFinalidade(),
                httpRequest,
                justificativa);

        return toResponse(salvo);
    }

    private ConsentimentoResponseDTO toResponse(ConsentimentoPrivacidade salvo) {
        return new ConsentimentoResponseDTO(
                salvo.getIdConsentimento(),
                salvo.getTitularId(),
                salvo.getTipoTitular(),
                salvo.getFinalidade(),
                salvo.getVersaoTermo(),
                salvo.getStatus(),
                salvo.getAceitoEm());
    }

    private String resolveCanal(HttpServletRequest httpRequest) {
        if (httpRequest == null) {
            return "WEB";
        }
        String platform = httpRequest.getHeader("X-Client-Platform");
        if (platform != null && !platform.isBlank()) {
            String trimmed = platform.trim().toUpperCase(java.util.Locale.ROOT);
            return trimmed.length() <= 40 ? trimmed : trimmed.substring(0, 40);
        }
        String client = httpRequest.getHeader("X-Apex-Client");
        if (client != null && !client.isBlank()) {
            String trimmed = client.trim().toUpperCase(java.util.Locale.ROOT);
            return trimmed.length() <= 40 ? trimmed : trimmed.substring(0, 40);
        }
        return "WEB";
    }

    public boolean possuiConsentimentoAtivo(String titularId, String tipoTitular, String finalidade) {
        return possuiConsentimentoAtivo(
                titularId, tipoTitular, finalidade,
                TenantContext.requireEmpresaId(), TenantContext.requireFilialId());
    }

    public boolean possuiConsentimentoAtivo(
            String titularId,
            String tipoTitular,
            String finalidade,
            Long empresaId,
            Long filialId) {
        requireTenant(empresaId, filialId);
        if (titularId == null || titularId.isBlank()) {
            return false;
        }
        return repository.findByTitularIdAndTipoTitularAndFinalidadeAndStatus(
                        titularId.trim(),
                        defaultText(tipoTitular, "CLIENTE"),
                        defaultText(finalidade, "COMUNICACAO_COMERCIAL"),
                        "ATIVO")
                .stream()
                .anyMatch(item -> Objects.equals(item.getEmpresaId(), empresaId)
                        && Objects.equals(item.getFilialId(), filialId));
    }

    private void validarTitularPertenceAoTenant(String titularId, String tipoTitular, Long empresaId, Long filialId) {
        if ("CLIENTE".equalsIgnoreCase(tipoTitular) && clienteRepository != null) {
            Long clienteId;
            try {
                clienteId = Long.valueOf(titularId);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Identificador do cliente titular invalido.");
            }
            clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(clienteId, empresaId, filialId)
                    .orElseThrow(() -> new AccessDeniedException(
                            "Titular cliente nao pertence ao escopo da empresa/filial ativa."));
        } else if ("USUARIO".equalsIgnoreCase(tipoTitular) && usuarioRepository != null) {
            Long numericId = tryParseLong(titularId);
            if (numericId != null) {
                usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(numericId, empresaId, filialId)
                        .orElseThrow(() -> new AccessDeniedException(
                                "Titular usuario nao pertence ao escopo da empresa/filial ativa."));
            } else {
                var usuario = usuarioRepository.findByLogin(titularId.toLowerCase(java.util.Locale.ROOT))
                        .orElseThrow(() -> new EntityNotFoundException("Titular usuario nao encontrado."));
                if (!Objects.equals(usuario.getEmpresaId(), empresaId)
                        || !Objects.equals(usuario.getFilialId(), filialId)) {
                    throw new AccessDeniedException(
                            "Titular usuario nao pertence ao escopo da empresa/filial ativa.");
                }
            }
        }
    }

    private Long resolveEmpresaId(HttpServletRequest httpRequest) {
        Long fromJwt = httpRequest != null ? privacyGuardService.currentEmpresaId(httpRequest) : null;
        return fromJwt != null ? fromJwt : TenantContext.getEmpresaIdOptional().orElse(null);
    }

    private Long resolveFilialId(HttpServletRequest httpRequest) {
        Long fromJwt = httpRequest != null ? privacyGuardService.currentFilialId(httpRequest) : null;
        return fromJwt != null ? fromJwt : TenantContext.getFilialIdOptional().orElse(null);
    }

    private void requireTenant(Long empresaId, Long filialId) {
        if (empresaId == null || empresaId <= 0 || filialId == null || filialId <= 0) {
            throw new TenantContextMissingException(
                    "Contexto de empresa e filial valido e obrigatorio para operacoes de consentimento LGPD.");
        }
    }

    private Long tryParseLong(String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
