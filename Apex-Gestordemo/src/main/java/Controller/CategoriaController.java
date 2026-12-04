package Controller;

import DTO.CategoriaRequestDTO;
import DTO.CategoriaResponseDTO;
import Model.Categoria;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.CategoriaService;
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
@Tag(name = "Categorias", description = "Cadastro e manutencao de categorias de produtos")
@RequestMapping({"/api/categorias", "/api/v1/categorias"})
public class CategoriaController {

    private final CategoriaService categoriaService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;
    private final AuditTrailService auditTrailService;

    @Autowired
    public CategoriaController(
            CategoriaService categoriaService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService,
            AuditTrailService auditTrailService) {
        this.categoriaService = categoriaService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
        this.auditTrailService = auditTrailService;
    }

    @GetMapping
    @Operation(summary = "Listar categorias visiveis no tenant")
    public List<CategoriaResponseDTO> listarTodos(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_VIEW, "Produtos", "listar categorias");
        return categoriaService.listarTodos(empresaId(request), filialId(request)).stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar categoria por ID")
    public ResponseEntity<CategoriaResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_VIEW, "Produtos", "consultar categoria");
        Categoria categoria = categoriaService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Categoria nao encontrada."));
        return ResponseEntity.ok(toResponse(categoria));
    }

    @PostMapping
    public ResponseEntity<CategoriaResponseDTO> criar(@Valid @RequestBody CategoriaRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_CREATE, "Produtos", "criar categoria");
        Categoria salva = categoriaService.salvar(toEntity(null, body, 1), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("CATEGORIA_CRIADA", "Categoria", salva.getIdCategoria(), "Produtos",
                null, resumo(salva), request, "Cadastro auxiliar de produto criado.");
        return new ResponseEntity<>(toResponse(salva), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<CategoriaResponseDTO> atualizar(@PathVariable Long id,
            @Valid @RequestBody CategoriaRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_UPDATE, "Produtos", "atualizar categoria");
        Categoria existente = categoriaService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Categoria nao encontrada."));
        String anterior = resumo(existente);
        Categoria salva = categoriaService.salvar(toEntity(id, body, existente.getStatus()), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("CATEGORIA_ATUALIZADA", "Categoria", salva.getIdCategoria(),
                "Produtos", anterior, resumo(salva), request, "Cadastro auxiliar de produto atualizado.");
        return ResponseEntity.ok(toResponse(salva));
    }

    @PatchMapping("/{id}/desativar")
    @Operation(summary = "Desativar categoria")
    public ResponseEntity<CategoriaResponseDTO> desativar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_DISABLE, "Produtos", "desativar categoria");
        Categoria existente = categoriaService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Categoria nao encontrada."));
        String anterior = resumo(existente);
        Categoria salva = categoriaService.desativar(id, empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("CATEGORIA_DESATIVADA", "Categoria", salva.getIdCategoria(),
                "Produtos", anterior, resumo(salva), request, "Cadastro auxiliar de produto desativado.");
        return ResponseEntity.ok(toResponse(salva));
    }

    private Categoria toEntity(Long id, CategoriaRequestDTO body, int fallbackStatus) {
        Categoria categoria = new Categoria();
        categoria.setIdCategoria(id);
        categoria.setDescricao(body.descricao());
        categoria.setStatus(body.status() == null ? fallbackStatus : body.status());
        return categoria;
    }

    private CategoriaResponseDTO toResponse(Categoria categoria) {
        return new CategoriaResponseDTO(
                categoria.getIdCategoria(),
                categoria.getDescricao(),
                categoria.getStatus(),
                categoria.getEmpresaId(),
                categoria.getFilialId());
    }

    private Long empresaId(HttpServletRequest request) {
        return tenantScopeService.empresaId(request);
    }

    private Long filialId(HttpServletRequest request) {
        return tenantScopeService.filialId(request);
    }

    private String resumo(Categoria categoria) {
        return "descricao=" + categoria.getDescricao() + ";status=" + categoria.getStatus();
    }
}
