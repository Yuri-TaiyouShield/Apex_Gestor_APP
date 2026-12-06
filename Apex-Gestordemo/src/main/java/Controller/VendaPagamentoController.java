package Controller;

import DTO.VendaPagamentoResponseDTO;
import Model.Venda;
import Model.VendaPagamento;
import Service.AuthorizationService;
import Service.PrivacyGuardService;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Pagamentos de Venda", description = "Consulta de pagamentos vinculados a vendas")
@RequestMapping({"/api/pagamentosvenda", "/api/v1/pagamentosvenda"})
public class VendaPagamentoController {
    private final VendaPagamentoService service;
    private final AuthorizationService auth;
    private final TenantScopeService tenant;
    private final PrivacyGuardService privacyGuardService;

    @Autowired
    public VendaPagamentoController(
            VendaPagamentoService service,
            AuthorizationService auth,
            TenantScopeService tenant,
            PrivacyGuardService privacyGuardService) {
        this.service = service;
        this.auth = auth;
        this.tenant = tenant;
        this.privacyGuardService = privacyGuardService;
    }

    @GetMapping
    @Operation(summary = "Listar pagamentos de venda do tenant")
    public List<VendaPagamentoResponseDTO> listar(HttpServletRequest r) {
        auth.require(r, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "listar pagamentos de venda");
        List<VendaPagamento> pagamentos = service.listarTodos(tenant.empresaId(r), tenant.filialId(r));
        if (isVendedorPuro(r)) {
            Long usuarioId = privacyGuardService.currentUserId(r);
            if (usuarioId == null) {
                return List.of();
            }
            pagamentos = pagamentos.stream()
                    .filter(p -> p.getVenda() != null && p.getVenda().getUsuario() != null
                            && usuarioId.equals(p.getVenda().getUsuario().getIdUsuario()))
                    .toList();
        }
        return pagamentos.stream().map(this::toResponse).toList();
    }

    @GetMapping("/buscar")
    @Operation(summary = "Buscar pagamento por venda e forma de pagamento")
    public ResponseEntity<VendaPagamentoResponseDTO> buscar(@RequestParam Long vendaId,
            @RequestParam Long formaPagamentoId, HttpServletRequest r) {
        auth.require(r, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "consultar pagamento de venda");
        VendaPagamento pagamento = service.buscarPorVendaEForma(vendaId, formaPagamentoId, tenant.empresaId(r), tenant.filialId(r))
                .orElseThrow(() -> new EntityNotFoundException("Pagamento de venda nao encontrado."));
        requireOwnerIfSeller(pagamento.getVenda(), r);
        return ResponseEntity.ok(toResponse(pagamento));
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
            throw new AccessDeniedException("Vendedor so pode acessar pagamentos das proprias vendas.");
        }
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
