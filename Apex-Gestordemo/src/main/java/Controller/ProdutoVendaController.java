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
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Itens de Venda", description = "Consulta de itens lancados em vendas")
@RequestMapping({"/api/itensvenda", "/api/v1/itensvenda"})
public class ProdutoVendaController {
    private final ProdutoVendaService service;
    private final AuthorizationService auth;
    private final TenantScopeService tenant;

    @Autowired
    public ProdutoVendaController(
            ProdutoVendaService service,
            AuthorizationService auth,
            TenantScopeService tenant) {
        this.service = service;
        this.auth = auth;
        this.tenant = tenant;
    }

    @GetMapping
    @Operation(summary = "Listar itens de venda do tenant")
    public List<ProdutoVendaResponseDTO> listar(HttpServletRequest r) { auth.require(r, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "listar itens de venda"); return service.listarTodos(tenant.empresaId(r), tenant.filialId(r)).stream().map(this::toResponse).toList(); }

    @GetMapping("/buscar")
    @Operation(summary = "Buscar item de venda por produtoId e vendaId")
    public ResponseEntity<ProdutoVendaResponseDTO> buscar(@RequestParam Long produtoId, @RequestParam Long vendaId, HttpServletRequest r) { auth.require(r, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "consultar item de venda"); return service.buscarPorId(new ProdutoVendaId(produtoId, vendaId), tenant.empresaId(r), tenant.filialId(r)).map(i -> ResponseEntity.ok(toResponse(i))).orElseThrow(() -> new EntityNotFoundException("Item de venda nao encontrado.")); }
    private ProdutoVendaResponseDTO toResponse(ProdutoVenda i) { return new ProdutoVendaResponseDTO(i.getProduto().getIdProduto(), i.getVenda().getIdVenda(), i.getProduto().getDescricao(), i.getQuantidade(), i.getPrecoUnitario(), i.getPrecoTotal()); }
}
