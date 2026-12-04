package Controller;

import DTO.PerfilResumoDTO;
import DTO.UsuarioRequestDTO;
import DTO.UsuarioResponseDTO;
import Model.Perfil;
import Model.Usuario;
import Repository.PerfilRepository;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.TenantScopeService;
import Service.UsuarioService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Usuarios", description = "Cadastro e gestao de usuarios do tenant")
@RequestMapping({"/api/usuarios", "/api/v1/usuarios"})
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final AuditTrailService auditTrailService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;
    private final PerfilRepository perfilRepository;

    @Autowired
    public UsuarioController(
            UsuarioService usuarioService,
            AuditTrailService auditTrailService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService,
            PerfilRepository perfilRepository) {
        this.usuarioService = usuarioService;
        this.auditTrailService = auditTrailService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
        this.perfilRepository = perfilRepository;
    }

    @GetMapping
    @Operation(summary = "Listar usuarios do tenant")
    public List<UsuarioResponseDTO> listarTodos(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.USER_VIEW, "Usuarios", "listar usuarios");
        return usuarioService.listarTodos(empresaId(request), filialId(request)).stream().map(this::toResponse).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar usuario por ID")
    public ResponseEntity<UsuarioResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.USER_VIEW, "Usuarios", "consultar usuario");
        Usuario usuario = usuarioService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Usuario nao encontrado."));
        return ResponseEntity.ok(toResponse(usuario));
    }

    @GetMapping("/login/{login}")
    @Operation(summary = "Buscar usuario por login")
    public ResponseEntity<UsuarioResponseDTO> buscarPorLogin(@PathVariable String login, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.USER_VIEW, "Usuarios", "consultar usuario por login");
        Usuario usuario = usuarioService.buscarPorLogin(login)
                .filter(u -> java.util.Objects.equals(u.getEmpresaId(), empresaId(request))
                        && java.util.Objects.equals(u.getFilialId(), filialId(request)))
                .orElseThrow(() -> new EntityNotFoundException("Usuario nao encontrado."));
        return ResponseEntity.ok(toResponse(usuario));
    }

    @PostMapping
    public ResponseEntity<UsuarioResponseDTO> criar(@Valid @RequestBody UsuarioRequestDTO requestBody,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.USER_MANAGE, "Usuarios", "criar usuario");
        validarHierarquiaPerfilDestino(requestBody, request);
        Usuario salvo = usuarioService.salvar(toEntity(requestBody, null), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                "USUARIO_CRIADO",
                "Usuario",
                salvo.getIdUsuario(),
                "Usuarios",
                null,
                resumoUsuario(salvo),
                request,
                "Cadastro de usuario com senha armazenada por hash.");
        return new ResponseEntity<>(toResponse(salvo), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<UsuarioResponseDTO> atualizar(@PathVariable Long id,
            @Valid @RequestBody UsuarioRequestDTO requestBody,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.USER_MANAGE, "Usuarios", "atualizar usuario");
        Usuario existente = usuarioService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Usuario nao encontrado."));
        authorizationService.validateProtectedTargetUser(request, existente);
        validarHierarquiaPerfilDestino(requestBody, request);
        String anterior = resumoUsuario(existente);
        Usuario salvo = usuarioService.salvar(toEntity(requestBody, existente), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                "USUARIO_ATUALIZADO",
                "Usuario",
                salvo.getIdUsuario(),
                "Usuarios",
                anterior,
                resumoUsuario(salvo),
                request,
                "Atualizacao de usuario sem exposicao de senha.");
        return ResponseEntity.ok(toResponse(salvo));
    }

    @PatchMapping("/{id}/desativar")
    @Operation(summary = "Desativar usuario")
    public ResponseEntity<UsuarioResponseDTO> desativar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.USER_MANAGE, "Usuarios", "desativar usuario");
        Usuario existente = usuarioService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Usuario nao encontrado."));
        authorizationService.validateProtectedTargetUser(request, existente);
        Usuario salvo = usuarioService.desativar(id, empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                "USUARIO_DESATIVADO",
                "Usuario",
                salvo.getIdUsuario(),
                "Usuarios",
                null,
                resumoUsuario(salvo),
                request,
                "Usuario desativado sem remocao fisica.");
        return ResponseEntity.ok(toResponse(salvo));
    }

    private void validarHierarquiaPerfilDestino(UsuarioRequestDTO requestBody, HttpServletRequest request) {
        if (requestBody.perfil() != null && requestBody.perfil().idPerfil() != null) {
            Perfil targetPerfil = perfilRepository.findById(requestBody.perfil().idPerfil())
                    .orElseThrow(() -> new EntityNotFoundException("Perfil informado nao encontrado."));
            authorizationService.validatePerfilAssignment(request, targetPerfil.getNome());
        } else {
            authorizationService.validatePerfilAssignment(request, "VENDEDOR");
        }
    }

    private Usuario toEntity(UsuarioRequestDTO request, Usuario existente) {
        Usuario usuario = existente == null ? new Usuario() : existente;
        usuario.setNome(request.nome());
        usuario.setLogin(request.login());
        usuario.setSenha(request.senha());
        usuario.setDataNascimento(request.dataNascimento());
        if (request.status() != null) {
            usuario.setStatus(request.status());
        }
        usuario.setEmpresaId(request.empresaId());
        usuario.setFilialId(request.filialId());
        if (request.perfil() != null && request.perfil().idPerfil() != null) {
            Perfil perfil = new Perfil();
            perfil.setIdPerfil(request.perfil().idPerfil());
            usuario.setPerfil(perfil);
        }
        return usuario;
    }

    private UsuarioResponseDTO toResponse(Usuario usuario) {
        Perfil perfil = usuario.getPerfil();
        PerfilResumoDTO perfilDto = perfil == null ? null
                : new PerfilResumoDTO(perfil.getIdPerfil(), perfil.getNome(), perfil.getStatus());
        return new UsuarioResponseDTO(
                usuario.getIdUsuario(),
                usuario.getNome(),
                usuario.getLogin(),
                usuario.getDataNascimento(),
                usuario.getStatus(),
                usuario.getEmpresaId(),
                usuario.getFilialId(),
                perfilDto);
    }

    private String resumoUsuario(Usuario usuario) {
        return "id=" + usuario.getIdUsuario()
                + ";login=" + usuario.getLogin()
                + ";perfil=" + (usuario.getPerfil() == null ? null : usuario.getPerfil().getIdPerfil())
                + ";status=" + usuario.getStatus();
    }

    private Long empresaId(HttpServletRequest request) {
        return tenantScopeService.empresaId(request);
    }

    private Long filialId(HttpServletRequest request) {
        return tenantScopeService.filialId(request);
    }
}
