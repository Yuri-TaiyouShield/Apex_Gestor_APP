package com.apexgestor.comercial.orcamento;

import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.ConverterOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.CriarOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.EnviarWhatsAppOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoConversaoVendaPayload;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoResponse;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.RecusarOrcamentoRequest;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping({"/api/v1/comercial/orcamentos", "/api/comercial/orcamentos"})
@Tag(name = "Comercial Orcamentos", description = "Orcamentos comerciais fracionados, desconto autorizado, PDF, WhatsApp Cloud API e conversao em venda")
public class OrcamentoComercialController {

    private static final Set<String> ALLOWED_SORTS = Set.of("criadoEm", "validade", "valorLiquido", "status", "numeroOrcamento");

    private final OrcamentoComercialService orcamentoService;
    private final ComercialTenantSupport tenantSupport;

    public OrcamentoComercialController(
            OrcamentoComercialService orcamentoService,
            ComercialTenantSupport tenantSupport) {
        this.orcamentoService = orcamentoService;
        this.tenantSupport = tenantSupport;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Criar orcamento comercial com quantidades fracionadas e validacao de desconto")
    public ResponseEntity<OrcamentoResponse> criar(
            @Valid @RequestBody CriarOrcamentoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CREATE, "ComercialOrcamento", "criar orcamento");
        var scope = tenantSupport.requireScope(request);
        CriarOrcamentoRequest effective = (body.idempotencyKey() == null && headerIdempotencyKey != null)
                ? new CriarOrcamentoRequest(
                        body.clienteId(),
                        body.clienteNome(),
                        body.clienteDocumento(),
                        body.clienteTelefone(),
                        body.vendedorUsuarioId(),
                        body.validade(),
                        body.descontoAutorizadoPct(),
                        body.descontoGeralPct(),
                        body.valorFrete(),
                        body.condicaoPagamentoDescricao(),
                        body.observacoes(),
                        body.itens(),
                        headerIdempotencyKey)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orcamentoService.criarOrcamento(
                        effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Editar orcamento comercial enquanto em RASCUNHO ou ENVIADO")
    public OrcamentoResponse atualizar(
            @PathVariable Long id,
            @Valid @RequestBody CriarOrcamentoRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CREATE, "ComercialOrcamento", "editar orcamento");
        var scope = tenantSupport.requireScope(request);
        return orcamentoService.atualizarOrcamento(
                id, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), request);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar orcamentos comerciais paginados do tenant com filtros")
    public PageResponse<OrcamentoResponse> listar(
            @RequestParam(required = false) OrcamentoStatus status,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "ComercialOrcamento", "listar orcamentos");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORTS, Sort.by(Sort.Direction.DESC, "criadoEm"));
        return orcamentoService.listar(
                status, clienteId, q, dataInicio, dataFim, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar orcamento comercial por ID")
    public OrcamentoResponse consultar(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "ComercialOrcamento", "consultar orcamento");
        var scope = tenantSupport.requireScope(request);
        return orcamentoService.consultar(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/{id}/aprovar")
    @PreAuthorize("hasAnyRole('SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Aprovar orcamento comercial dentro da validade")
    public OrcamentoResponse aprovar(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.DISCOUNT_APPROVE, "ComercialOrcamento", "aprovar orcamento");
        var scope = tenantSupport.requireScope(request);
        return orcamentoService.aprovar(id, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @PostMapping("/{id}/recusar")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Marcar orcamento comercial como RECUSADO")
    public OrcamentoResponse recusar(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid RecusarOrcamentoRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CREATE, "ComercialOrcamento", "recusar orcamento");
        var scope = tenantSupport.requireScope(request);
        return orcamentoService.recusar(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('VENDEDOR','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Cancelar orcamento comercial")
    public OrcamentoResponse cancelar(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CANCEL, "ComercialOrcamento", "cancelar orcamento");
        var scope = tenantSupport.requireScope(request);
        return orcamentoService.cancelar(id, scope.empresaId(), scope.filialId(), request);
    }

    @PostMapping("/{id}/enviar-whatsapp")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Enviar proposta do orcamento via WhatsApp Cloud API")
    public OrcamentoResponse enviarWhatsApp(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid EnviarWhatsAppOrcamentoRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CREATE, "ComercialOrcamento", "enviar orcamento WhatsApp");
        var scope = tenantSupport.requireScope(request);
        return orcamentoService.enviarWhatsApp(id, body, scope.empresaId(), scope.filialId(), request);
    }

    @PostMapping("/{id}/converter-venda")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Converter orcamento em venda real de forma transacional e idempotente")
    public OrcamentoConversaoVendaPayload converterParaVenda(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid ConverterOrcamentoRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CREATE, "ComercialOrcamento", "converter orcamento em venda");
        var scope = tenantSupport.requireScope(request);
        return orcamentoService.converterParaVenda(
                id, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), request);
    }

    @GetMapping(value = "/{id}/proposta.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Gerar PDF da proposta comercial via OpenPDF")
    public ResponseEntity<byte[]> gerarPropostaPdf(
            @PathVariable Long id,
            @RequestParam(value = "segundaVia", defaultValue = "false") boolean segundaVia,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "ComercialOrcamento", "exportar proposta PDF");
        var scope = tenantSupport.requireScope(request);
        byte[] pdf = orcamentoService.gerarPropostaPdf(id, scope.empresaId(), scope.filialId(), segundaVia);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"proposta-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
