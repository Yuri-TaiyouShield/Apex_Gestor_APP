package com.apexgestor.comercial.crediario;

import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.crediario.CrediarioDtos.BaixarParcelaRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.BloquearCrediarioRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.ConsultarBureauRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.CrediarioContratoResponse;
import com.apexgestor.comercial.crediario.CrediarioDtos.CrediarioParcelaResponse;
import com.apexgestor.comercial.crediario.CrediarioDtos.CriarCrediarioContratoRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.DefinirLimiteRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.InadimplenciaRelatorioResponse;
import com.apexgestor.comercial.crediario.CrediarioDtos.LimiteClienteResponse;
import com.apexgestor.comercial.crediario.CrediarioDtos.RenegociarCrediarioRequest;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/comercial/crediario", "/api/comercial/crediario"})
@Tag(name = "Comercial Crediario", description = "Crediario proprio, limite, bureau LGPD, parcelamento, renegociacao, inadimplencia e carne PDF")
public class CrediarioController {

    private static final Set<String> ALLOWED_SORTS = Set.of("criadoEm", "numeroContrato", "valorFinanciado", "status");

    private final CrediarioService crediarioService;
    private final ComercialTenantSupport tenantSupport;

    public CrediarioController(
            CrediarioService crediarioService,
            ComercialTenantSupport tenantSupport) {
        this.crediarioService = crediarioService;
        this.tenantSupport = tenantSupport;
    }

    @PutMapping("/limites")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Definir ou atualizar limite de credito do cliente no crediario")
    public LimiteClienteResponse definirLimite(
            @Valid @RequestBody DefinirLimiteRequest body, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_MANAGE, "ComercialCrediario", "definir limite crediario");
        var scope = tenantSupport.requireScope(request);
        return crediarioService.definirLimite(body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @GetMapping("/limites/{clienteId}")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','AUDITOR','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar limite e saldo devedor do cliente")
    public LimiteClienteResponse consultarLimite(@PathVariable Long clienteId, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.CUSTOMER_VIEW, "ComercialCrediario", "consultar limite crediario");
        var scope = tenantSupport.requireScope(request);
        return crediarioService.consultarLimite(clienteId, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/analise-credito")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar bureau de credito externo com registro de base legal LGPD")
    public LimiteClienteResponse consultarBureau(
            @Valid @RequestBody ConsultarBureauRequest body, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.CUSTOMER_VIEW, "ComercialCrediario", "consultar bureau de credito");
        var scope = tenantSupport.requireScope(request);
        return crediarioService.consultarBureau(body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @PostMapping("/limites/{clienteId}/bloqueio")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Bloquear ou desbloquear credito do cliente com trilha de auditoria")
    public LimiteClienteResponse bloquearOuDesbloquear(
            @PathVariable Long clienteId,
            @Valid @RequestBody BloquearCrediarioRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_CHANGE, "ComercialCrediario", "bloquear/desbloquear crediario");
        var scope = tenantSupport.requireScope(request);
        return crediarioService.bloquearOuDesbloquear(
                clienteId, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @GetMapping("/limites/{clienteId}/auditoria-bloqueios")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','AUDITOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar historico de bloqueios e desbloqueios de crediario")
    public List<CrediarioBloqueioAuditoria> auditoriaBloqueios(
            @PathVariable Long clienteId, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.AUDIT_LOG_VIEW, "ComercialCrediario", "auditar bloqueios crediario");
        var scope = tenantSupport.requireScope(request);
        return crediarioService.listarAuditoriaBloqueios(clienteId, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/contratos")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Emitir contrato de crediario proprio e gerar parcelas")
    public ResponseEntity<CrediarioContratoResponse> criarContrato(
            @Valid @RequestBody CriarCrediarioContratoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CREATE, "ComercialCrediario", "criar contrato crediario");
        var scope = tenantSupport.requireScope(request);
        CriarCrediarioContratoRequest effective = (body.idempotencyKey() == null && headerIdempotencyKey != null)
                ? new CriarCrediarioContratoRequest(
                        body.clienteId(),
                        body.vendaId(),
                        body.valorPrincipal(),
                        body.valorEntrada(),
                        body.quantidadeParcelas(),
                        body.taxaJurosMensalPct(),
                        body.jurosMoraMensalPct(),
                        body.multaAtrasoPct(),
                        body.primeiroVencimento(),
                        body.consultarBureau(),
                        body.documentoCpfCnpj(),
                        body.baseLegalLgpd(),
                        body.provedorBureau(),
                        body.observacao(),
                        headerIdempotencyKey)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(crediarioService.criarContrato(
                        effective, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @GetMapping("/contratos")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar contratos de crediario paginados do tenant")
    public PageResponse<CrediarioContratoResponse> listarContratos(
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) CrediarioContratoStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "ComercialCrediario", "listar contratos crediario");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORTS, Sort.by(Sort.Direction.DESC, "criadoEm"));
        return crediarioService.listarContratos(clienteId, status, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/contratos/{id}")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar contrato e parcelas do crediario")
    public CrediarioContratoResponse consultarContrato(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "ComercialCrediario", "consultar contrato crediario");
        var scope = tenantSupport.requireScope(request);
        return crediarioService.consultarContrato(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/parcelas/{parcelaId}/baixar")
    @PreAuthorize("hasAnyRole('CAIXA','FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Liquidar total ou parcialmente parcela do crediario com encargos legais")
    public CrediarioParcelaResponse baixarParcela(
            @PathVariable Long parcelaId,
            @Valid @RequestBody BaixarParcelaRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.RECEIVABLE_SETTLE, "ComercialCrediario", "baixar parcela crediario");
        var scope = tenantSupport.requireScope(request);
        return crediarioService.baixarParcela(
                parcelaId, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @PostMapping("/contratos/{id}/renegociar")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Renegociar contrato de crediario atomicamente")
    public ResponseEntity<CrediarioContratoResponse> renegociar(
            @PathVariable Long id,
            @Valid @RequestBody RenegociarCrediarioRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_MANAGE, "ComercialCrediario", "renegociar contrato crediario");
        var scope = tenantSupport.requireScope(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(crediarioService.renegociar(
                        id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @GetMapping("/inadimplencia")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Relatorio de inadimplencia com aging e encargos atualizados")
    public InadimplenciaRelatorioResponse relatorioInadimplencia(
            @RequestParam(required = false) LocalDate dataReferencia, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "ComercialCrediario", "relatorio inadimplencia");
        var scope = tenantSupport.requireScope(request);
        return crediarioService.relatorioInadimplencia(dataReferencia, scope.empresaId(), scope.filialId());
    }

    @GetMapping(value = "/contratos/{id}/carne.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Gerar PDF do carne de crediario via OpenPDF")
    public ResponseEntity<byte[]> gerarCarnePdf(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "ComercialCrediario", "emitir carne PDF");
        var scope = tenantSupport.requireScope(request);
        byte[] pdf = crediarioService.gerarCarnePdf(id, scope.empresaId(), scope.filialId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"carne-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
