package Controller;

import DTO.VendaPagamentoResponseDTO;
import Model.VendaPagamento;
import Service.AuthorizationService;
import Service.TenantScopeService;
import Service.VendaPagamentoService;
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
@Tag(name = "Pagamentos de Venda", description = "Consulta de pagamentos vinculados a vendas")
@RequestMapping({"/api/pagamentosvenda", "/api/v1/pagamentosvenda"})
public class VendaPagamentoController {
    private final VendaPagamentoService service;
    private final AuthorizationService auth;
    private final TenantScopeService tenant;

    @Autowired
    public VendaPagamentoController(
            VendaPagamentoService service,
            AuthorizationService auth,
            TenantScopeService tenant) {
        this.service = service;
        this.auth = auth;
        this.tenant = tenant;
    }

    @GetMapping
    @Operation(summary = "Listar pagamentos de venda do tenant")
    public List<VendaPagamentoResponseDTO> listar(HttpServletRequest r) {
        auth.require(r, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "listar pagamentos de venda");
        return service.listarTodos(tenant.empresaId(r), tenant.filialId(r)).stream().map(this::toResponse).toList();
    }

    @GetMapping("/buscar")
    @Operation(summary = "Buscar pagamento por venda e forma de pagamento")
    public ResponseEntity<VendaPagamentoResponseDTO> buscar(@RequestParam Long vendaId,
            @RequestParam Long formaPagamentoId, HttpServletRequest r) {
        auth.require(r, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "consultar pagamento de venda");
        VendaPagamento pagamento = service.buscarPorVendaEForma(vendaId, formaPagamentoId, tenant.empresaId(r), tenant.filialId(r))
                .orElseThrow(() -> new EntityNotFoundException("Pagamento de venda nao encontrado."));
        return ResponseEntity.ok(toResponse(pagamento));
    }

    private VendaPagamentoResponseDTO toResponse(VendaPagamento p) {
        return new VendaPagamentoResponseDTO(
                p.getIdVendaPagamento(),
                p.getVenda().getIdVenda(),
                p.getFormaPagamento().getIdFormaPagamento(),
                p.getFormaPagamento().getNome(),
                p.getValorPago(),
                p.getNumeroParcelas(),
                p.getCreditoId(),
                p.getStatusPagamento(),
                p.getTaxaPercentual(),
                p.getValorTaxa(),
                p.getValorLiquido(),
                p.getBandeira(),
                p.getCodigoAutorizacao(),
                p.getNsu(),
                p.getDataVencimento());
    }
}
