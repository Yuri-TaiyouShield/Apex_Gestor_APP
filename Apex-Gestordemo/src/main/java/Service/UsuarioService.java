package Service;

import Model.Perfil;
import Model.Usuario;
import Repository.PerfilRepository;
import Repository.UsuarioRepository;
import com.apexgestor.security.JwtSessionDenylistService;
import com.apexgestor.shared.web.TenantContextMissingException;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final PerfilRepository perfilRepository;
    private final JwtSessionDenylistService jwtSessionDenylistService;
    private final AuthorizationService authorizationService;

    @Autowired
    public UsuarioService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            PerfilRepository perfilRepository,
            ObjectProvider<JwtSessionDenylistService> jwtSessionDenylistProvider,
            ObjectProvider<AuthorizationService> authorizationServiceProvider) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.perfilRepository = perfilRepository;
        this.jwtSessionDenylistService = jwtSessionDenylistProvider == null ? null : jwtSessionDenylistProvider.getIfAvailable();
        this.authorizationService = authorizationServiceProvider == null ? null : authorizationServiceProvider.getIfAvailable();
    }

    public List<Usuario> listarTodos(Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        return usuarioRepository.findByEmpresaIdAndFilialIdOrderByNomeAsc(empresaId, filialId);
    }

    public Optional<Usuario> buscarPorId(Long id, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        return usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(id, empresaId, filialId);
    }

    public Optional<Usuario> buscarPorLogin(String login) {
        return usuarioRepository.findByLogin(login);
    }

    public Usuario salvar(Usuario usuario, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        Long empresaAtual = empresaId;
        Long filialAtual = filialId;
        if (usuario.getNome() == null || usuario.getNome().isBlank()) {
            throw new IllegalArgumentException("Nome do usuario e obrigatorio.");
        }
        if (usuario.getLogin() == null || usuario.getLogin().isBlank()) {
            throw new IllegalArgumentException("Login do usuario e obrigatorio.");
        }
        Optional<Usuario> anterior = usuario.getIdUsuario() == null
                ? Optional.empty()
                : buscarPorId(usuario.getIdUsuario(), empresaAtual, filialAtual);
        if (usuario.getIdUsuario() != null && anterior.isEmpty()) {
            throw new EntityNotFoundException("Usuario nao encontrado no escopo da empresa/filial.");
        }
        validarEscopoPerfilSeAutenticado(usuario, anterior.orElse(null));
        if (usuario.getSenha() == null || usuario.getSenha().isBlank()) {
            usuario.setSenha(anterior.map(Usuario::getSenha)
                    .orElseThrow(() -> new IllegalArgumentException("Senha inicial e obrigatoria.")));
        } else {
            validarSenhaForte(usuario.getSenha());
            usuario.setSenha(passwordEncoder.encode(usuario.getSenha()));
        }
        if (usuario.getDataNascimento() == null) {
            usuario.setDataNascimento(anterior.map(Usuario::getDataNascimento).orElse(LocalDate.of(2000, 1, 1)));
        }
        if (usuario.getIdUsuario() == null && usuario.getStatus() == 0) {
            usuario.setStatus(1);
        }
        if (usuario.getPerfil() == null || usuario.getPerfil().getIdPerfil() == null) {
            usuario.setPerfil(resolvePerfilPadrao());
        }
        usuario.setEmpresaId(empresaAtual);
        usuario.setFilialId(filialAtual);
        Usuario saved = usuarioRepository.save(usuario);
        if (saved.getStatus() == 0 && jwtSessionDenylistService != null) {
            jwtSessionDenylistService.revokeUserSessions(saved.getIdUsuario());
        }
        return saved;
    }

    public Usuario desativar(Long id, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        Usuario usuario = buscarPorId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Nao encontrado"));
        return desativar(usuario, empresaId, filialId);
    }

    private Usuario desativar(Usuario usuario, Long empresaId, Long filialId) {
        usuario.setStatus(0);
        usuario.setEmpresaId(empresaId);
        usuario.setFilialId(filialId);
        Usuario saved = usuarioRepository.save(usuario);
        if (jwtSessionDenylistService != null) {
            jwtSessionDenylistService.revokeUserSessions(saved.getIdUsuario());
        }
        return saved;
    }

    private void validarEscopoPerfilSeAutenticado(Usuario alvo, Usuario anterior) {
        if (authorizationService == null) {
            return;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return;
        }
        boolean ownerOrSysadmin = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role -> authorizationService.isOwnerOrSysadminRole(role));
        if (ownerOrSysadmin) {
            return;
        }
        if (anterior != null && anterior.getPerfil() != null
                && authorizationService.isRoleOutsideAdminMasterScope(anterior.getPerfil().getNome())) {
            throw new AccessDeniedException(
                    "Apenas proprietario (DONO/DONO_GERENTE) ou SYSADMIN pode alterar ou redefinir senha desta conta.");
        }
        String targetRoleName = resolverNomePerfil(alvo.getPerfil());
        if (targetRoleName != null && authorizationService.isRoleOutsideAdminMasterScope(targetRoleName)) {
            throw new AccessDeniedException(
                    "Apenas proprietario (DONO/DONO_GERENTE) ou SYSADMIN pode gerenciar ou atribuir o perfil "
                            + targetRoleName + ".");
        }
    }

    private String resolverNomePerfil(Perfil perfil) {
        if (perfil == null) {
            return null;
        }
        if (perfil.getNome() != null && !perfil.getNome().isBlank()) {
            return perfil.getNome();
        }
        if (perfil.getIdPerfil() != null) {
            return perfilRepository.findById(perfil.getIdPerfil()).map(Perfil::getNome).orElse(null);
        }
        return null;
    }

    private void requireTenant(Long empresaId, Long filialId) {
        if (empresaId == null || empresaId <= 0 || filialId == null || filialId <= 0) {
            throw new TenantContextMissingException("Contexto de empresa e filial valido e obrigatorio para operacoes de usuario.");
        }
    }

    private void validarSenhaForte(String senha) {
        boolean forte = senha.length() >= 8
                && senha.matches(".*[A-Z].*")
                && senha.matches(".*[a-z].*")
                && senha.matches(".*\\d.*")
                && senha.matches(".*[^A-Za-z0-9].*");
        if (!forte) {
            throw new IllegalArgumentException(
                    "A senha deve ter ao menos 8 caracteres, letra maiuscula, minuscula, numero e simbolo.");
        }
    }

    private Perfil resolvePerfilPadrao() {
        return perfilRepository.findByNome("VENDEDOR")
                .or(() -> perfilRepository.findByNome("Operador"))
                .orElseGet(() -> {
                    Perfil perfil = new Perfil();
                    perfil.setNome("VENDEDOR");
                    perfil.setStatus(1);
                    return perfilRepository.save(perfil);
                });
    }
}
