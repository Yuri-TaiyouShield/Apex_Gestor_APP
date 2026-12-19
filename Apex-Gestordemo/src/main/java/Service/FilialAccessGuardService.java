package Service;

import Model.Filial;
import Model.Usuario;
import Model.UsuarioFilial;
import Repository.FilialRepository;
import Repository.UsuarioFilialRepository;
import Repository.UsuarioRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class FilialAccessGuardService {

    private static final Set<String> CROSS_BRANCH_PRIVILEGED_ROLES = Set.of(
            "ROLE_SYSADMIN",
            "ROLE_DONO",
            "ROLE_DONO_GERENTE");

    private final FilialRepository filialRepository;
    private final UsuarioFilialRepository usuarioFilialRepository;
    private final UsuarioRepository usuarioRepository;
    private final PrivacyGuardService privacyGuardService;
    private final AuditTrailService auditTrailService;

    @Autowired
    public FilialAccessGuardService(
            FilialRepository filialRepository,
            UsuarioFilialRepository usuarioFilialRepository,
            UsuarioRepository usuarioRepository,
            PrivacyGuardService privacyGuardService,
            AuditTrailService auditTrailService) {
        this.filialRepository = filialRepository;
        this.usuarioFilialRepository = usuarioFilialRepository;
        this.usuarioRepository = usuarioRepository;
        this.privacyGuardService = privacyGuardService;
        this.auditTrailService = auditTrailService;
    }

    public boolean podeConsolidarMultiCnpj(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        Set<String> roles = privacyGuardService.currentRoles(request);
        return roles.stream().anyMatch(CROSS_BRANCH_PRIVILEGED_ROLES::contains);
    }

    public List<Filial> listarFiliaisAutorizadas(HttpServletRequest request, Long empresaId, Long currentFilialId) {
        List<Filial> ativasEmpresa = filialRepository.findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(empresaId)
                .stream()
                .filter(f -> f.getStatus() != 0)
                .toList();
        if (request == null || podeConsolidarMultiCnpj(request)) {
            return ativasEmpresa;
        }
        Set<Long> permitidas = new LinkedHashSet<>();
        if (currentFilialId != null) {
            permitidas.add(currentFilialId);
        }
        Long usuarioId = privacyGuardService.currentUserId(request);
        if (usuarioId != null) {
            for (UsuarioFilial uf : usuarioFilialRepository.findByUsuarioIdAndEmpresaIdAndAtivoTrue(usuarioId, empresaId)) {
                permitidas.add(uf.getFilialId());
            }
        }
        return ativasEmpresa.stream()
                .filter(f -> permitidas.contains(f.getIdFilial()))
                .toList();
    }

    public List<Filial> listarFiliaisAutorizadasPorUsuario(Usuario usuario) {
        if (usuario == null || usuario.getEmpresaId() == null) {
            return List.of();
        }
        List<Filial> ativasEmpresa = filialRepository
                .findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(usuario.getEmpresaId())
                .stream()
                .filter(f -> f.getStatus() != 0)
                .toList();
        String role = usuario.getPerfil() == null || usuario.getPerfil().getNome() == null
                ? ""
                : AuthorizationService.canonicalRole(usuario.getPerfil().getNome());
        if (CROSS_BRANCH_PRIVILEGED_ROLES.contains(role)) {
            return ativasEmpresa;
        }
        Set<Long> permitidas = new LinkedHashSet<>();
        if (usuario.getFilialId() != null) {
            permitidas.add(usuario.getFilialId());
        }
        if (usuario.getIdUsuario() != null) {
            for (UsuarioFilial uf : usuarioFilialRepository
                    .findByUsuarioIdAndEmpresaIdAndAtivoTrue(usuario.getIdUsuario(), usuario.getEmpresaId())) {
                permitidas.add(uf.getFilialId());
            }
        }
        return ativasEmpresa.stream()
                .filter(f -> permitidas.contains(f.getIdFilial()))
                .toList();
    }

    public Filial validarAcessoFilial(HttpServletRequest request, Long empresaId, Long currentFilialId, Long filialAlvoId) {
        if (filialAlvoId == null) {
            throw new IllegalArgumentException("Filial de destino obrigatoria.");
        }
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialAlvoId, empresaId)
                .filter(f -> f.getDeletedAt() == null && f.getStatus() != 0)
                .orElseThrow(() -> {
                    registrarBloqueio(request, empresaId, currentFilialId, filialAlvoId, "Filial inexistente na empresa ativa.");
                    return new EntityNotFoundException("Filial nao encontrada no escopo da empresa ativa.");
                });

        if (Objects.equals(currentFilialId, filialAlvoId) || podeConsolidarMultiCnpj(request)) {
            return filial;
        }
        Long usuarioId = privacyGuardService.currentUserId(request);
        boolean autorizada = usuarioId != null && usuarioFilialRepository
                .findByUsuarioIdAndEmpresaIdAndFilialIdAndAtivoTrue(usuarioId, empresaId, filialAlvoId)
                .isPresent();
        if (!autorizada) {
            registrarBloqueio(request, empresaId, currentFilialId, filialAlvoId, "Acesso cruzado de filial nao autorizado.");
            throw new AccessDeniedException("Usuario nao possui autorizacao para operar ou consultar esta filial.");
        }
        return filial;
    }

    public List<Long> resolverFiliaisEscopo(
            HttpServletRequest request,
            Long filialSolicitadaId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        if (Boolean.TRUE.equals(consolidarFiliais)) {
            if (!podeConsolidarMultiCnpj(request)) {
                registrarBloqueio(request, empresaId, currentFilialId, null,
                        "Consolidacao multi-filial/multi-CNPJ bloqueada para este perfil.");
                throw new AccessDeniedException(
                        "Consolidacao entre filiais de CNPJs distintos exige perfil proprietario (DONO/SYSADMIN).");
            }
            List<Filial> autorizadas = listarFiliaisAutorizadas(request, empresaId, currentFilialId);
            if (autorizadas.isEmpty()) {
                return List.of(currentFilialId);
            }
            return autorizadas.stream().map(Filial::getIdFilial).toList();
        }
        Long alvo = filialSolicitadaId == null ? currentFilialId : filialSolicitadaId;
        if (Objects.equals(alvo, currentFilialId)) {
            return List.of(currentFilialId);
        }
        validarAcessoFilial(request, empresaId, currentFilialId, alvo);
        return List.of(alvo);
    }

    public Map<Long, Filial> mapaFiliaisAtivas(Long empresaId) {
        Map<Long, Filial> map = new LinkedHashMap<>();
        for (Filial f : filialRepository.findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(empresaId)) {
            if (f.getStatus() != 0) {
                map.put(f.getIdFilial(), f);
            }
        }
        return map;
    }

    public void concederAcessoFilial(Long usuarioId, Long empresaId, Long filialId) {
        if (usuarioId == null || empresaId == null || filialId == null) {
            return;
        }
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new EntityNotFoundException("Usuario nao encontrado."));
        if (!Objects.equals(usuario.getEmpresaId(), empresaId)) {
            throw new AccessDeniedException("Usuario pertence a outra empresa.");
        }
        filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .filter(f -> f.getDeletedAt() == null && f.getStatus() != 0)
                .orElseThrow(() -> new EntityNotFoundException("Filial nao encontrada na empresa."));
        UsuarioFilial vinculo = usuarioFilialRepository.findByUsuarioIdAndFilialId(usuarioId, filialId)
                .orElseGet(UsuarioFilial::new);
        vinculo.setUsuarioId(usuarioId);
        vinculo.setEmpresaId(empresaId);
        vinculo.setFilialId(filialId);
        vinculo.setAtivo(true);
        usuarioFilialRepository.save(vinculo);
    }

    private void registrarBloqueio(HttpServletRequest request, Long empresaId, Long filialOrigem, Long filialAlvo, String motivo) {
        if (auditTrailService == null || request == null) {
            return;
        }
        auditTrailService.registrarPrivacidade(
                "TENTATIVA_ACESSO_CROSS_FILIAL",
                "Filial",
                filialAlvo,
                "Seguranca",
                "empresa=" + empresaId + ";filialOrigem=" + filialOrigem,
                "filialAlvo=" + filialAlvo,
                request,
                motivo);
    }
}
