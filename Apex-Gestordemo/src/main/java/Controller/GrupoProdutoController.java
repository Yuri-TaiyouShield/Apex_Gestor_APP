package Controller;

import DTO.GrupoProdutoRequestDTO;
import DTO.GrupoProdutoResponseDTO;
import Model.GrupoProduto;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.GrupoProdutoService;
import Service.TenantScopeService;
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
@Tag(name = "Grupos de Produtos", description = "Cadastro e gestao de grupos de produtos")
@RequestMapping({"/api/grupos-produtos", "/api/v1/grupos-produtos"})
public class GrupoProdutoController {

    private final GrupoProdutoService grupoProdutoService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;
    private final AuditTrailService auditTrailService;

    @Autowired
    public GrupoProdutoController(
            GrupoProdutoService grupoProdutoService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService,
            AuditTrailService auditTrailService) {
        this.grupoProdutoService = grupoProdutoService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
        this.auditTrailService = auditTrailService;
    }

    @GetMapping
    @Operation(summary = "Listar grupos de produtos visiveis no tenant")
    public List<GrupoProdutoResponseDTO> listarTodos(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_VIEW, "Produtos", "listar grupos de produto");
        return grupoProdutoService.listarTodos(empresaId(request), filialId(request)).stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar grupo de produto por ID")
    public ResponseEntity<GrupoProdutoResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_VIEW, "Produtos", "consultar grupo de produto");
        GrupoProduto grupo = grupoProdutoService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Grupo de produto nao encontrado."));
        return ResponseEntity.ok(toResponse(grupo));
    }

    @PostMapping
    public ResponseEntity<GrupoProdutoResponseDTO> criar(@Valid @RequestBody GrupoProdutoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_CREATE, "Produtos", "criar grupo de produto");
        GrupoProduto salvo = grupoProdutoService.salvar(toEntity(null, body, 1), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("GRUPO_PRODUTO_CRIADO", "GrupoProduto", salvo.getIdGrupoProduto(),
                "Produtos", null, resumo(salvo), request, "Grupo de produto criado.");
        return new ResponseEntity<>(toResponse(salvo), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<GrupoProdutoResponseDTO> atualizar(@PathVariable Long id,
            @Valid @RequestBody GrupoProdutoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_UPDATE, "Produtos", "atualizar grupo de produto");
        GrupoProduto existente = grupoProdutoService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Grupo de produto nao encontrado."));
        String anterior = resumo(existente);
        GrupoProduto salvo = grupoProdutoService.salvar(toEntity(id, body, existente.getStatus()), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("GRUPO_PRODUTO_ATUALIZADO", "GrupoProduto",
                salvo.getIdGrupoProduto(), "Produtos", anterior, resumo(salvo), request,
                "Grupo de produto atualizado.");
        return ResponseEntity.ok(toResponse(salvo));
    }

    @PatchMapping("/{id}/desativar")
    @Operation(summary = "Desativar grupo de produto")
    public ResponseEntity<GrupoProdutoResponseDTO> desativar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_DISABLE, "Produtos", "desativar grupo de produto");
        GrupoProduto existente = grupoProdutoService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Grupo de produto nao encontrado."));
        String anterior = resumo(existente);
        GrupoProduto salvo = grupoProdutoService.desativar(id, empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("GRUPO_PRODUTO_DESATIVADO", "GrupoProduto",
                salvo.getIdGrupoProduto(), "Produtos", anterior, resumo(salvo), request,
                "Grupo de produto desativado.");
        return ResponseEntity.ok(toResponse(salvo));
    }

    private GrupoProduto toEntity(Long id, GrupoProdutoRequestDTO body, int fallbackStatus) {
        GrupoProduto grupo = new GrupoProduto();
        grupo.setIdGrupoProduto(id);
        grupo.setNome(body.nome());
        grupo.setDescricao(body.descricao());
        grupo.setStatus(body.status() == null ? fallbackStatus : body.status());
        return grupo;
    }

    private GrupoProdutoResponseDTO toResponse(GrupoProduto grupo) {
        return new GrupoProdutoResponseDTO(
                grupo.getIdGrupoProduto(),
                grupo.getNome(),
                grupo.getDescricao(),
                grupo.getStatus(),
                grupo.getEmpresaId(),
                grupo.getFilialId());
    }

    private Long empresaId(HttpServletRequest request) {
        return tenantScopeService.empresaId(request);
    }

    private Long filialId(HttpServletRequest request) {
        return tenantScopeService.filialId(request);
    }

    private String resumo(GrupoProduto grupo) {
        return "nome=" + grupo.getNome() + ";status=" + grupo.getStatus();
    }
}
