package Controller;

import DTO.FilialRequestDTO;
import DTO.FilialResponseDTO;
import Service.AuthorizationService;
import Service.FilialService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/filiais")
public class FilialController {

    @Autowired private FilialService filialService;
    @Autowired private AuthorizationService authorizationService;
    @Autowired private TenantScopeService tenantScopeService;

    @GetMapping("/minhas")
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
