package Service;

import DTO.ConsentimentoRequestDTO;
import DTO.ConsentimentoResponseDTO;
import Model.ConsentimentoPrivacidade;
import Repository.ClienteRepository;
import Repository.ConsentimentoPrivacidadeRepository;
import Repository.UsuarioRepository;
import com.apexgestor.shared.web.TenantContext;
import com.apexgestor.shared.web.TenantContextMissingException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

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
