package Controller;

import DTO.CaixaAbrirSessaoRequestDTO;
import DTO.CaixaFecharSessaoRequestDTO;
import DTO.CaixaMovimentacaoResponseDTO;
import DTO.CaixaOperacaoAbrirRequestDTO;
import DTO.CaixaOperacaoConferenciaResponseDTO;
import DTO.CaixaOperacaoFecharRequestDTO;
import DTO.CaixaOperacaoRequestDTO;
import DTO.CaixaSessaoResponseDTO;
import DTO.CaixaTerminalRequestDTO;
import DTO.CaixaTerminalResponseDTO;
import DTO.CreditoClienteResponseDTO;
import DTO.MotivoOperacaoRequestDTO;
import DTO.RecebimentoVendaRequestDTO;
import DTO.VendaResponseDTO;
import Model.CaixaMovimentacao;
import Model.CaixaSessao;
import Service.AuthorizationService;
import Service.CaixaService;
import Service.CreditoClienteService;
import Service.TenantScopeService;
import Service.VendaService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.financeiro.analitico.CaixaMovimentacaoQueryRepository;
import com.apexgestor.financeiro.analitico.CaixaSessaoQueryRepository;
import com.apexgestor.financeiro.analitico.PaginacaoQueryService;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.financeiro.analitico.VendaResponseAssembler;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Caixa", description = "Operacoes de caixa, sessoes, recebimentos PDV e movimentacoes")
@RequestMapping({"/api/caixa", "/api/v1/caixa"})
public class CaixaController {

    private static final Set<String> ALLOWED_SESSAO_SORT_FIELDS = Set.of(
            "idCaixaSessao", "abertoEm", "fechadoEm", "status", "totalVendas", "saldoInicial");
    private static final Set<String> ALLOWED_MOV_SORT_FIELDS = Set.of(
            "idCaixaMovimentacao", "criadoEm", "tipo", "valor");

    private final CaixaService caixaService;
    private final AuthorizationService authorizationService;
    private final VendaResponseAssembler vendaResponseAssembler;
    private final VendaService vendaService;
    private final TenantScopeService tenantScopeService;
    private final CreditoClienteService creditoClienteService;
    private final CaixaSessaoQueryRepository caixaSessaoQueryRepository;
    private final CaixaMovimentacaoQueryRepository caixaMovimentacaoQueryRepository;
    private final PaginacaoQueryService paginacaoQueryService;

    @Autowired
    public CaixaController(
            CaixaService caixaService,
            AuthorizationService authorizationService,
            VendaResponseAssembler vendaResponseAssembler,
            VendaService vendaService,
            TenantScopeService tenantScopeService,
            CreditoClienteService creditoClienteService,
            CaixaSessaoQueryRepository caixaSessaoQueryRepository,
            CaixaMovimentacaoQueryRepository caixaMovimentacaoQueryRepository,
            PaginacaoQueryService paginacaoQueryService) {
        this.caixaService = caixaService;
        this.authorizationService = authorizationService;
        this.vendaResponseAssembler = vendaResponseAssembler;
        this.vendaService = vendaService;
        this.tenantScopeService = tenantScopeService;
        this.creditoClienteService = creditoClienteService;
        this.caixaSessaoQueryRepository = caixaSessaoQueryRepository;
        this.caixaMovimentacaoQueryRepository = caixaMovimentacaoQueryRepository;
        this.paginacaoQueryService = paginacaoQueryService;
    }

    @GetMapping("/sessoes/paginado")
    @Operation(summary = "Listar sessoes de caixa paginadas com filtros e ordenacao")
    public PageResponse<CaixaSessaoResponseDTO> sessoesPaginadas(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "listar sessoes paginado");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SESSAO_SORT_FIELDS, Sort.by(Sort.Direction.DESC, "abertoEm"));
        Specification<CaixaSessao> statusSpec = caixaStatusSpecification(status);
        Specification<CaixaSessao> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(tenantScopeService.empresaId(request), tenantScopeService.filialId(request)),
                statusSpec,
                TenantSpecificationUtils.dateTimeBetween("abertoEm", dataInicio, dataFim),
                TenantSpecificationUtils.textSearch(q, "operadorLogin", "terminalNome"));
        return paginacaoQueryService.consultar(
                caixaSessaoQueryRepository, spec, pageable, caixaService::mapSessaoResponse);
    }

    @GetMapping("/movimentacoes/paginado")
    @Operation(summary = "Listar movimentacoes de caixa paginadas com filtros e ordenacao")
    public PageResponse<CaixaMovimentacaoResponseDTO> movimentacoesPaginadas(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) Long sessaoId,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "listar movimentacoes paginado");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_MOV_SORT_FIELDS, Sort.by(Sort.Direction.DESC, "criadoEm"));
        Specification<CaixaMovimentacao> sessaoSpec = sessaoId == null
                ? null
                : (root, query, cb) -> cb.equal(root.get("caixaSessao").get("idCaixaSessao"), sessaoId);
        Specification<CaixaMovimentacao> tipoSpec = (tipo == null || tipo.isBlank())
                ? null
                : (root, query, cb) -> cb.equal(cb.upper(root.get("tipo")), tipo.trim().toUpperCase(Locale.ROOT));
        Specification<CaixaMovimentacao> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(tenantScopeService.empresaId(request), tenantScopeService.filialId(request)),
                sessaoSpec,
                tipoSpec,
                TenantSpecificationUtils.dateTimeBetween("criadoEm", dataInicio, dataFim),
                TenantSpecificationUtils.textSearch(q, "observacao", "operadorLogin", "referenciaTipo"));
        return paginacaoQueryService.consultar(
                caixaMovimentacaoQueryRepository, spec, pageable, caixaService::mapMovimentoResponse);
    }

    private Specification<CaixaSessao> caixaStatusSpecification(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        Model.CaixaStatus statusEnum;
        try {
            statusEnum = Model.CaixaStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Status de sessao de caixa invalido.");
        }
        return (root, query, cb) -> cb.equal(root.get("status"), statusEnum);
    }

    @GetMapping("/operacao/atual")
    public ResponseEntity<CaixaOperacaoConferenciaResponseDTO> operacaoAtual(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "consultar operacao geral da filial");
        CaixaOperacaoConferenciaResponseDTO atual = caixaService.operacaoAtual(request);
        return atual == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(atual);
    }

    @PostMapping("/operacao/abrir")
    public ResponseEntity<CaixaOperacaoConferenciaResponseDTO> abrirOperacao(
            @RequestBody(required = false) @Valid CaixaOperacaoAbrirRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_OPEN, "Caixa", "abrir operacao geral de caixa da filial");
        return ResponseEntity.status(HttpStatus.CREATED).body(caixaService.abrirOperacaoFilial(body, request));
    }

    @GetMapping("/operacao/{id}/conferencia")
    public ResponseEntity<CaixaOperacaoConferenciaResponseDTO> conferenciaOperacao(
            @PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "consultar conferencia consolidada de caixa");
        return ResponseEntity.ok(caixaService.conferenciaOperacao(id, request));
    }

    @PostMapping("/operacao/{id}/fechar")
    public ResponseEntity<CaixaOperacaoConferenciaResponseDTO> fecharOperacao(
            @PathVariable Long id,
            @Valid @RequestBody CaixaOperacaoFecharRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_CLOSE, "Caixa", "fechar operacao geral de caixa da filial");
        return ResponseEntity.ok(caixaService.fecharOperacaoFilial(id, body, request));
    }

    @GetMapping("/terminais")
    public List<CaixaTerminalResponseDTO> listarTerminais(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "listar terminais de caixa");
        return caixaService.listarTerminais(request);
    }

    @PostMapping("/terminais")
    public ResponseEntity<CaixaTerminalResponseDTO> criarTerminal(
            @Valid @RequestBody CaixaTerminalRequestDTO body, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_OPEN, "Caixa", "cadastrar terminal de caixa");
        return ResponseEntity.status(HttpStatus.CREATED).body(caixaService.criarTerminal(body, request));
    }

    @GetMapping("/sessoes-abertas")
    public List<CaixaSessaoResponseDTO> sessoesAbertas(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "listar caixas abertos na filial");
        return caixaService.sessoesAbertas(request);
    }

    @GetMapping("/atual")
    public ResponseEntity<CaixaSessaoResponseDTO> atual(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "consultar caixa atual");
        CaixaSessaoResponseDTO atual = caixaService.statusAtual(request);
        return atual == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(atual);
    }

    @GetMapping("/historico")
    public List<CaixaSessaoResponseDTO> historico(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "consultar historico de caixa");
        return caixaService.historico(request);
    }

    @PostMapping("/abrir")
    public ResponseEntity<CaixaSessaoResponseDTO> abrir(@Valid @RequestBody CaixaAbrirSessaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_OPEN, "Caixa", "abrir caixa");
        return ResponseEntity.ok(caixaService.abrir(body, request));
    }

    @PostMapping("/{id}/suprimento")
    public ResponseEntity<CaixaSessaoResponseDTO> suprimento(@PathVariable Long id,
            @Valid @RequestBody CaixaOperacaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_SUPPLY, "Caixa", "registrar suprimento");
        return ResponseEntity.ok(caixaService.suprimento(id, body.valor(), body.observacao(), request));
    }

    @PostMapping("/{id}/sangria")
    public ResponseEntity<CaixaSessaoResponseDTO> sangria(@PathVariable Long id,
            @Valid @RequestBody CaixaOperacaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_WITHDRAW, "Caixa", "registrar sangria");
        return ResponseEntity.ok(caixaService.sangria(id, body.valor(), body.observacao(), request));
    }

    @PostMapping("/{id}/fechar")
    public ResponseEntity<CaixaSessaoResponseDTO> fechar(@PathVariable Long id,
            @Valid @RequestBody CaixaFecharSessaoRequestDTO body, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_CLOSE, "Caixa", "fechar caixa");
        return ResponseEntity.ok(caixaService.fecharComConferencia(id, body, request));
    }

    @GetMapping("/vendas-pendentes")
    @Operation(summary = "Listar fila de vendas aguardando recebimento no caixa")
    public List<VendaResponseDTO> pendentes(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_RECEIVE, "Caixa", "listar fila de recebimento");
        return vendaService.filaCaixa(tenantScopeService.empresaId(request), tenantScopeService.filialId(request))
                .stream().map(vendaResponseAssembler::toResponse).toList();
    }

    @PostMapping("/vendas/{id}/receber")
    @Operation(summary = "Receber venda no caixa")
    public VendaResponseDTO receber(@PathVariable Long id, @Valid @RequestBody RecebimentoVendaRequestDTO body,
            HttpServletRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        authorizationService.require(request, ApexPermission.SALE_RECEIVE, "Caixa", "receber venda");
        return vendaResponseAssembler.toResponse(vendaService.receberNoCaixa(id, body,
                tenantScopeService.empresaId(request), tenantScopeService.filialId(request), request, idempotencyKey));
    }

    @PostMapping("/vendas/{id}/recusar")
    @Operation(summary = "Recusar venda no caixa e devolver para ajuste")
    public VendaResponseDTO recusar(@PathVariable Long id, @Valid @RequestBody MotivoOperacaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_RECEIVE, "Caixa", "devolver venda para ajuste");
        return vendaResponseAssembler.toResponse(vendaService.recusarNoCaixa(id, body.motivo(),
                tenantScopeService.empresaId(request), tenantScopeService.filialId(request), request));
    }

    @GetMapping("/clientes/{clienteId}/creditos")
    public List<CreditoClienteResponseDTO> creditos(@PathVariable Long clienteId, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_RECEIVE, "Caixa", "consultar credito do cliente");
        return creditoClienteService.listarDisponiveis(clienteId, tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request)).stream().map(c -> new CreditoClienteResponseDTO(
                        c.getIdCredito(), c.getClienteId(), c.getVendaOrigemId(), c.getDevolucaoId(),
                        c.getValorOriginal(), c.getSaldo(), c.getStatus().name(), c.getEmpresaId(),
                        c.getFilialId(), c.getCriadoEm())).toList();
    }
}
