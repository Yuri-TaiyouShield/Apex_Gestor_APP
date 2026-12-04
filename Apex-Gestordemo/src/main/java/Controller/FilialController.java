package Controller;

import DTO.FilialRequestDTO;
import DTO.FilialResponseDTO;
import Service.AuthorizationService;
import Service.FilialService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Filiais", description = "Gestao de filiais da empresa")
@RequestMapping({"/api/filiais", "/api/v1/filiais"})
public class FilialController {

    private final FilialService filialService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;

    @Autowired
    public FilialController(
            FilialService filialService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService) {
        this.filialService = filialService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
    }

    @GetMapping("/minhas")
    @Operation(summary = "Listar filiais autorizadas para o usuario autenticado")
    public List<FilialResponseDTO> minhas(HttpServletRequest request) {
        return filialService.listarAutorizadas(request, tenantScopeService.empresaId(request), tenantScopeService.filialId(request));
    }

    @GetMapping
    public List<FilialResponseDTO> listar(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SETTINGS_GLOBAL_MANAGE, "MultiFilial", "listar filiais");
        return filialService.listarTodasDaEmpresa(tenantScopeService.empresaId(request));
    }

    @PostMapping
    public ResponseEntity<FilialResponseDTO> criar(@Valid @RequestBody FilialRequestDTO body, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SETTINGS_GLOBAL_MANAGE, "MultiFilial", "criar filial");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(filialService.criar(body, tenantScopeService.empresaId(request), request));
    }

    @PutMapping("/{id}")
    public FilialResponseDTO atualizar(@PathVariable Long id, @Valid @RequestBody FilialRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SETTINGS_GLOBAL_MANAGE, "MultiFilial", "atualizar filial");
        return filialService.atualizar(id, body, tenantScopeService.empresaId(request), request);
    }
}
