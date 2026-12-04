package com.apexgestor.pagamentos.boleto;

import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.pagamentos.boleto.BoletoDtos.BoletoTituloResponse;
import com.apexgestor.pagamentos.boleto.BoletoDtos.CnabArquivoLoteResponse;
import com.apexgestor.pagamentos.boleto.BoletoDtos.EmitirBoletoRequest;
import com.apexgestor.pagamentos.boleto.BoletoDtos.GerarCnabRemessaRequest;
import com.apexgestor.pagamentos.boleto.BoletoDtos.ProcessarCnabRetornoRequest;
import com.apexgestor.pagamentos.config.PagamentosTenantSupport;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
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
@RequestMapping({"/api/v1/pagamentos/boletos", "/api/pagamentos/boletos"})
@Tag(name = "Pagamentos Boletos e CNAB", description = "Emissao FEBRABAN (codigo de barras/linha digitavel) e arquivos CNAB 240/400")
public class BoletoController {

    private static final Set<String> ALLOWED_BOLETO_SORTS = Set.of("criadoEm", "dataVencimento", "valorNominal", "status");
    private static final Set<String> ALLOWED_LOTE_SORTS = Set.of("criadoEm", "sequencialArquivo", "codigoBanco");

    private final BoletoService boletoService;
    private final PagamentosTenantSupport tenantSupport;

    public BoletoController(
            BoletoService boletoService,
            PagamentosTenantSupport tenantSupport) {
        this.boletoService = boletoService;
        this.tenantSupport = tenantSupport;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CAIXA','FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Emitir boleto registrado FEBRABAN com Mod-10/Mod-11")
    public ResponseEntity<BoletoTituloResponse> emitir(
            @Valid @RequestBody EmitirBoletoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_MANAGE, "PagamentosBoleto", "emitir boleto");
        var scope = tenantSupport.requireScope(request);
        EmitirBoletoRequest effective = (body.idempotencyKey() == null && headerIdempotencyKey != null)
                ? new EmitirBoletoRequest(
                        body.vendaId(),
                        body.clienteId(),
                        body.contaReceberId(),
                        body.codigoBanco(),
                        body.agencia(),
                        body.contaCorrente(),
                        body.carteira(),
                        body.convenio(),
                        body.nossoNumero(),
                        body.numeroDocumento(),
                        body.cnabFormato(),
                        body.especieTitulo(),
                        body.valorNominal(),
                        body.valorJurosMoraDia(),
                        body.valorMulta(),
                        body.dataEmissao(),
                        body.dataVencimento(),
                        body.pagadorNome(),
                        body.pagadorDocumento(),
                        body.beneficiarioNome(),
                        body.beneficiarioDocumento(),
                        body.instrucoes(),
                        headerIdempotencyKey)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(boletoService.emitirBoleto(effective, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('CAIXA','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar boletos paginados do tenant")
    public PageResponse<BoletoTituloResponse> listar(
            @RequestParam(required = false) BoletoStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "PagamentosBoleto", "listar boletos");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_BOLETO_SORTS, Sort.by(Sort.Direction.DESC, "criadoEm"));
        return boletoService.listar(status, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CAIXA','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar boleto por ID")
    public BoletoTituloResponse consultar(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "PagamentosBoleto", "consultar boleto");
        var scope = tenantSupport.requireScope(request);
        return boletoService.consultar(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/{id}/baixar")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Solicitar baixa de boleto")
    public BoletoTituloResponse baixar(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.RECEIVABLE_SETTLE, "PagamentosBoleto", "baixar boleto");
        var scope = tenantSupport.requireScope(request);
        return boletoService.baixarManual(id, scope.empresaId(), scope.filialId(), request);
    }

    @PostMapping("/cnab/remessa")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Gerar arquivo de remessa CNAB 240 ou CNAB 400")
    public ResponseEntity<CnabArquivoLoteResponse> gerarRemessa(
            @Valid @RequestBody GerarCnabRemessaRequest body, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_MANAGE, "PagamentosBoleto", "gerar remessa CNAB");
        var scope = tenantSupport.requireScope(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(boletoService.gerarRemessa(body, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @PostMapping("/cnab/retorno")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Processar arquivo de retorno CNAB 240 ou CNAB 400 de forma idempotente")
    public CnabArquivoLoteResponse processarRetorno(
            @Valid @RequestBody ProcessarCnabRetornoRequest body, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.RECEIVABLE_SETTLE, "PagamentosBoleto", "processar retorno CNAB");
        var scope = tenantSupport.requireScope(request);
        return boletoService.processarRetorno(body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @GetMapping("/cnab/lotes")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar historico de lotes CNAB remessa e retorno")
    public PageResponse<CnabArquivoLoteResponse> listarLotes(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "PagamentosBoleto", "listar lotes CNAB");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_LOTE_SORTS, Sort.by(Sort.Direction.DESC, "criadoEm"));
        return boletoService.listarLotes(scope.empresaId(), scope.filialId(), pageable);
    }
}
