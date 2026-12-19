package Controller;

import DTO.ProdutoVendaResponseDTO;
import Model.*;
import Service.*;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Itens de Venda", description = "Consulta de itens lancados em vendas")
@RequestMapping({"/api/itensvenda", "/api/v1/itensvenda"})
public class ProdutoVendaController {
    private final ProdutoVendaService service;
    private final AuthorizationService auth;
    private final TenantScopeService tenant;
    private final PrivacyGuardService privacyGuardService;

    @Autowired
    public ProdutoVendaController(
            ProdutoVendaService service,
            AuthorizationService auth,
            TenantScopeService tenant,
            PrivacyGuardService privacyGuardService) {
        this.service = service;
        this.auth = auth;
        this.tenant = tenant;
        this.privacyGuardService = privacyGuardService;
    }

    @GetMapping
    @Operation(summary = "Listar itens de venda do tenant")
    public List<ProdutoVendaResponseDTO> listar(HttpServletRequest r) {
        auth.require(r, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "listar itens de venda");
        List<ProdutoVenda> itens = service.listarTodos(tenant.empresaId(r), tenant.filialId(r));
        if (isVendedorPuro(r)) {
            Long usuarioId = privacyGuardService.currentUserId(r);
            if (usuarioId == null) {
                return List.of();
            }
            itens = itens.stream()
                    .filter(i -> i.getVenda() != null && i.getVenda().getUsuario() != null
                            && usuarioId.equals(i.getVenda().getUsuario().getIdUsuario()))
                    .toList();
        }
        return itens.stream().map(this::toResponse).toList();
    }

    @GetMapping("/buscar")
    @Operation(summary = "Buscar item de venda por produtoId e vendaId")
    public ResponseEntity<ProdutoVendaResponseDTO> buscar(@RequestParam Long produtoId, @RequestParam Long vendaId, HttpServletRequest r) {
        auth.require(r, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "consultar item de venda");
        ProdutoVenda item = service.buscarPorId(new ProdutoVendaId(produtoId, vendaId), tenant.empresaId(r), tenant.filialId(r))
                .orElseThrow(() -> new EntityNotFoundException("Item de venda nao encontrado."));
        requireOwnerIfSeller(item.getVenda(), r);
        return ResponseEntity.ok(toResponse(item));
    }

    private boolean isVendedorPuro(HttpServletRequest request) {
        return privacyGuardService.currentRoles(request).contains("ROLE_VENDEDOR")
                && !auth.can(request, ApexPermission.SALE_CANCEL);
    }

    private void requireOwnerIfSeller(Venda venda, HttpServletRequest request) {
        if (!isVendedorPuro(request)) {
            return;
        }
        Long usuarioId = privacyGuardService.currentUserId(request);
        if (usuarioId == null || venda == null || venda.getUsuario() == null
                || !usuarioId.equals(venda.getUsuario().getIdUsuario())) {
            throw new AccessDeniedException("Vendedor so pode acessar itens das proprias vendas.");
        }
    }
    private ProdutoVendaResponseDTO toResponse(ProdutoVenda i) { return new ProdutoVendaResponseDTO(i.getProduto().getIdProduto(), i.getVenda().getIdVenda(), i.getProduto().getDescricao(), i.getQuantidade(), i.getPrecoUnitario(), i.getPrecoTotal()); }
}
