package com.apexgestor.comercial.comissao;

import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.comissao.ComissaoDtos.AprovarComissaoRequest;
import com.apexgestor.comercial.comissao.ComissaoDtos.ApurarComissaoRequest;
import com.apexgestor.comercial.comissao.ComissaoDtos.ComissaoApuracaoResponse;
import com.apexgestor.comercial.comissao.ComissaoDtos.ComissaoAuditoriaRelatorioResponse;
import com.apexgestor.comercial.comissao.ComissaoDtos.ComissaoRegraResponse;
import com.apexgestor.comercial.comissao.ComissaoDtos.CriarComissaoRegraRequest;
import com.apexgestor.comercial.comissao.ComissaoDtos.EstornarComissaoRequest;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/comercial/comissoes", "/api/comercial/comissoes"})
@Tag(name = "Comercial Comissoes", description = "Regras por precedencia (campanha/produto/categoria/vendedor), metas, apuracao, aprovacao e estorno")
public class ComissaoController {

    private static final Set<String> ALLOWED_REGRA_SORTS = Set.of("prioridade", "codigo", "escopo", "criadoEm");
    private static final Set<String> ALLOWED_APUR_SORTS = Set.of("criadoEm", "valorTotalComissao", "status", "competenciaAnoMes");

    private final ComissaoService comissaoService;
    private final ComercialTenantSupport tenantSupport;

    public ComissaoController(
            ComissaoService comissaoService,
            ComercialTenantSupport tenantSupport) {
        this.comissaoService = comissaoService;
        this.tenantSupport = tenantSupport;
    }

    @PostMapping("/regras")
    @PreAuthorize("hasAnyRole('SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Cadastrar regra de comissao ou faixa de meta")
    public ResponseEntity<ComissaoRegraResponse> criarRegra(
            @Valid @RequestBody CriarComissaoRegraRequest body, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.PRICING_MANAGE, "ComercialComissoes", "criar regra comissao");
        var scope = tenantSupport.requireScope(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comissaoService.criarRegra(body, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @GetMapping("/regras")
    @PreAuthorize("hasAnyRole('VENDEDOR','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar regras de comissao do tenant")
    public PageResponse<ComissaoRegraResponse> listarRegras(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.GOALS_VIEW, "ComercialComissoes", "listar regras comissao");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_REGRA_SORTS, Sort.by(Sort.Direction.ASC, "prioridade"));
        return comissaoService.listarRegras(scope.empresaId(), scope.filialId(), pageable);
    }

    @PostMapping("/apurar")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Apurar comissao de venda com resolucao de precedencia e bonus de meta")
    public ResponseEntity<ComissaoApuracaoResponse> apurar(
            @Valid @RequestBody ApurarComissaoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CREATE, "ComercialComissoes", "apurar comissao");
        var scope = tenantSupport.requireScope(request);
        ApurarComissaoRequest effective = (body.idempotencyKey() == null && headerIdempotencyKey != null)
                ? new ApurarComissaoRequest(
                        body.vendaId(),
                        body.vendaItemId(),
                        body.vendedorUsuarioId(),
                        body.produtoId(),
                        body.categoriaId(),
                        body.campanhaCodigo(),
                        body.baseCalculo(),
                        body.quantidade(),
                        body.dataVenda(),
                        headerIdempotencyKey)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comissaoService.apurarVenda(effective, scope.empresaId(), scope.filialId(), request));
    }

    @PostMapping("/estornar")
    @PreAuthorize("hasAnyRole('SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Estornar comissao total ou proporcional em devolucao/cancelamento de venda")
    public List<ComissaoApuracaoResponse> estornar(
            @Valid @RequestBody EstornarComissaoRequest body, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_RETURN, "ComercialComissoes", "estornar comissao");
        var scope = tenantSupport.requireScope(request);
        return comissaoService.estornarPorDevolucao(
                body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @PostMapping("/apuracoes/{id}/avaliar")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Aprovar ou rejeitar apuracao de comissao")
    public ComissaoApuracaoResponse avaliar(
            @PathVariable Long id,
            @Valid @RequestBody AprovarComissaoRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_MANAGE, "ComercialComissoes", "aprovar/rejeitar comissao");
        var scope = tenantSupport.requireScope(request);
        return comissaoService.aprovarOuRejeitar(
                id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @PostMapping("/apuracoes/{id}/pagar")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Marcar comissao aprovada como paga")
    public ComissaoApuracaoResponse pagar(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.PAYABLE_SETTLE, "ComercialComissoes", "pagar comissao");
        var scope = tenantSupport.requireScope(request);
        return comissaoService.marcarPaga(id, scope.empresaId(), scope.filialId(), request);
    }

    @GetMapping("/apuracoes")
    @PreAuthorize("hasAnyRole('VENDEDOR','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar apuracoes de comissao paginadas")
    public PageResponse<ComissaoApuracaoResponse> listarApuracoes(
            @RequestParam(required = false) String competenciaAnoMes,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "ComercialComissoes", "listar apuracoes comissao");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_APUR_SORTS, Sort.by(Sort.Direction.DESC, "criadoEm"));
        return comissaoService.listarApuracoes(competenciaAnoMes, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/relatorio-auditoria")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Relatorio consolidado de auditoria de comissoes por competencia e vendedor")
    public ComissaoAuditoriaRelatorioResponse relatorioAuditoria(
            @RequestParam(required = false) String competenciaAnoMes,
            @RequestParam(required = false) Long vendedorUsuarioId,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "ComercialComissoes", "relatorio auditoria comissoes");
        var scope = tenantSupport.requireScope(request);
        return comissaoService.relatorioAuditoria(competenciaAnoMes, vendedorUsuarioId, scope.empresaId(), scope.filialId());
    }
}
