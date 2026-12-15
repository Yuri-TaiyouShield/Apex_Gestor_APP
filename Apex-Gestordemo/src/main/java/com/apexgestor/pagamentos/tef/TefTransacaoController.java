package com.apexgestor.pagamentos.tef;

import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.pagamentos.config.PagamentosTenantSupport;
import com.apexgestor.pagamentos.tef.TefDtos.CancelarTefRequest;
import com.apexgestor.pagamentos.tef.TefDtos.ConfirmarTefRequest;
import com.apexgestor.pagamentos.tef.TefDtos.IniciarTefRequest;
import com.apexgestor.pagamentos.tef.TefDtos.TefComprovantesResponse;
import com.apexgestor.pagamentos.tef.TefDtos.TefConciliacaoResponse;
import com.apexgestor.pagamentos.tef.TefDtos.TefTransacaoResponse;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/pagamentos/tef", "/api/pagamentos/tef"})
@Tag(name = "Pagamentos TEF", description = "Fluxo TEF/Pinpad em duas etapas, recuperacao de pendencia, estorno, reimpressao e conciliacao")
public class TefTransacaoController {

    private static final Set<String> ALLOWED_SORTS = Set.of("iniciadoEm", "valor", "status", "idTefTransacao");

    private final TefTransacaoService tefService;
    private final PagamentosTenantSupport tenantSupport;

    public TefTransacaoController(
            TefTransacaoService tefService,
            PagamentosTenantSupport tenantSupport) {
        this.tefService = tefService;
        this.tenantSupport = tenantSupport;
    }

    @PostMapping("/tentativas")
    @PreAuthorize("hasAnyRole('CAIXA','VENDEDOR','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Registrar tentativa TEF (status inicial PENDENTE)")
    public ResponseEntity<TefTransacaoResponse> iniciarTentativa(
            @Valid @RequestBody IniciarTefRequest body, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_RECEIVE, "PagamentosTEF", "iniciar tentativa TEF");
        var scope = tenantSupport.requireScope(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tefService.iniciarTentativa(body, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @PostMapping("/{id}/autorizar")
    @PreAuthorize("hasAnyRole('CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Autorizar/confirmar tentativa TEF pendente no Pinpad/Gateway")
    public TefTransacaoResponse autorizar(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid ConfirmarTefRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_RECEIVE, "PagamentosTEF", "autorizar TEF");
        var scope = tenantSupport.requireScope(request);
        return tefService.autorizar(id, body, scope.empresaId(), scope.filialId(), request);
    }

    @PostMapping("/{id}/recuperar")
    @PreAuthorize("hasAnyRole('CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Recuperar transacao TEF com pendencia de comunicacao")
    public TefTransacaoResponse recuperarPendencia(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_RECEIVE, "PagamentosTEF", "recuperar pendencia TEF");
        var scope = tenantSupport.requireScope(request);
        return tefService.recuperarPendencia(id, scope.empresaId(), scope.filialId(), request);
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Cancelar ou estornar transacao TEF autorizada")
    public TefTransacaoResponse cancelar(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid CancelarTefRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CANCEL, "PagamentosTEF", "cancelar TEF");
        var scope = tenantSupport.requireScope(request);
        return tefService.cancelar(id, body, scope.empresaId(), scope.filialId(), request);
    }

    @PostMapping("/{id}/reimprimir")
    @PreAuthorize("hasAnyRole('CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Reimprimir comprovantes TEF (cliente e estabelecimento)")
    public TefComprovantesResponse reimprimir(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "PagamentosTEF", "reimprimir comprovante TEF");
        var scope = tenantSupport.requireScope(request);
        return tefService.reimprimirComprovantes(id, scope.empresaId(), scope.filialId(), request);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar transacoes TEF paginadas do tenant")
    public PageResponse<TefTransacaoResponse> listar(
            @RequestParam(required = false) TefStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "PagamentosTEF", "listar TEF");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORTS, Sort.by(Sort.Direction.DESC, "iniciadoEm"));
        return tefService.listar(status, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar transacao TEF por ID")
    public TefTransacaoResponse consultar(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "PagamentosTEF", "consultar TEF");
        var scope = tenantSupport.requireScope(request);
        return tefService.consultar(id, scope.empresaId(), scope.filialId());
    }

    @GetMapping("/pendencias")
    @PreAuthorize("hasAnyRole('CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar transacoes TEF com falha/pendencia de comunicacao")
    public List<TefTransacaoResponse> pendencias(HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.CASHIER_VIEW, "PagamentosTEF", "listar pendencias TEF");
        var scope = tenantSupport.requireScope(request);
        return tefService.listarPendenciasComunicacao(scope.empresaId(), scope.filialId());
    }

    @GetMapping("/conciliacao")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Relatorio de conciliacao TEF por bandeira e status")
    public TefConciliacaoResponse conciliacao(
            @RequestParam(required = false) LocalDateTime inicio,
            @RequestParam(required = false) LocalDateTime fim,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "PagamentosTEF", "consultar conciliacao TEF");
        var scope = tenantSupport.requireScope(request);
        return tefService.relatorioConciliacao(inicio, fim, scope.empresaId(), scope.filialId());
    }
}
