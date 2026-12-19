package Controller;

import DTO.EstoqueMovimentacaoRequest;
import DTO.EstoqueMovimentacaoResponseDTO;
import DTO.EstornarEstoqueMovimentacaoRequestDTO;
import Model.EstoqueMovimentacao;
import Model.TipoMovimentacaoEstoque;
import Service.AuthorizationService;
import Service.EstoqueMovimentacaoService;
import Service.PrivacyGuardService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.financeiro.analitico.EstoqueMovimentacaoQueryRepository;
import com.apexgestor.financeiro.analitico.PaginacaoQueryService;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Movimentacoes de Estoque", description = "Historico e ajustes de saldo de estoque")
@RequestMapping({"/api/estoque/movimentacoes", "/api/v1/estoque/movimentacoes"})
public class EstoqueMovimentacaoController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "idMovimentacao", "criadoEm", "tipo", "quantidade");

    private final EstoqueMovimentacaoService estoqueMovimentacaoService;
    private final EstoqueMovimentacaoQueryRepository estoqueMovimentacaoQueryRepository;
    private final PaginacaoQueryService paginacaoQueryService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;
    private final PrivacyGuardService privacyGuardService;

    @Autowired
    public EstoqueMovimentacaoController(
            EstoqueMovimentacaoService estoqueMovimentacaoService,
            EstoqueMovimentacaoQueryRepository estoqueMovimentacaoQueryRepository,
            PaginacaoQueryService paginacaoQueryService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService,
            PrivacyGuardService privacyGuardService) {
        this.estoqueMovimentacaoService = estoqueMovimentacaoService;
        this.estoqueMovimentacaoQueryRepository = estoqueMovimentacaoQueryRepository;
        this.paginacaoQueryService = paginacaoQueryService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
        this.privacyGuardService = privacyGuardService;
    }

    @GetMapping("/paginado")
    @Operation(summary = "Listar movimentacoes de estoque paginadas com filtros e ordenacao")
    public PageResponse<EstoqueMovimentacaoResponseDTO> listarPaginado(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long produtoId,
            @RequestParam(required = false) String tipo,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.STOCK_VIEW, "Estoque", "listar movimentacoes paginado");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORT_FIELDS, Sort.by(Sort.Direction.DESC, "criadoEm"));
        Specification<EstoqueMovimentacao> produtoSpec = produtoId == null
                ? null
                : (root, query, cb) -> cb.equal(root.get("produto").get("idProduto"), produtoId);
        Specification<EstoqueMovimentacao> tipoSpec = tipoSpecification(tipo);
        Specification<EstoqueMovimentacao> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(tenantScopeService.empresaId(request), tenantScopeService.filialId(request)),
                produtoSpec,
                tipoSpec,
                TenantSpecificationUtils.dateTimeBetween("criadoEm", dataInicio, dataFim),
                TenantSpecificationUtils.textSearch(q, "motivo", "referenciaTipo"));
        return paginacaoQueryService.consultar(estoqueMovimentacaoQueryRepository, spec, pageable, this::toResponse);
    }

    @GetMapping("/produto/{produtoId}")
    @Operation(summary = "Listar movimentacoes de estoque de um produto")
    public List<EstoqueMovimentacaoResponseDTO> listarPorProduto(@PathVariable Long produtoId,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.STOCK_VIEW, "Estoque", "listar movimentacoes");
        return estoqueMovimentacaoService.listarPorProduto(
                produtoId,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request)).stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping
    @Operation(summary = "Registrar ajuste ou movimentacao manual de estoque")
    public ResponseEntity<EstoqueMovimentacaoResponseDTO> registrar(@Valid @RequestBody EstoqueMovimentacaoRequest body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.STOCK_ADJUST, "Estoque", "ajustar estoque");
        EstoqueMovimentacao movimentacao = estoqueMovimentacaoService.aplicar(
                body.getProdutoId(),
                body.getTipo(),
                body.getQuantidade(),
                body.getSaldoContado(),
                body.getUnidadeMovimentacao(),
                body.getFatorConversao(),
                body.getReferenciaTipo(),
                body.getReferenciaId(),
                body.getMotivo(),
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                privacyGuardService.currentUserId(request),
                body.getFilialDestinoId(),
                body.getProdutoDestinoId(),
                request);
        return new ResponseEntity<>(toResponse(movimentacao), HttpStatus.CREATED);
    }

    @PostMapping("/{id}/estornar")
    @Operation(summary = "Estornar movimentacao manual, perda, avaria ou transferencia de estoque")
    public ResponseEntity<EstoqueMovimentacaoResponseDTO> estornar(
            @PathVariable Long id,
            @Valid @RequestBody EstornarEstoqueMovimentacaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.STOCK_ADJUST, "Estoque", "estornar movimentacao");
        EstoqueMovimentacao estorno = estoqueMovimentacaoService.estornar(
                id,
                body.motivo(),
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                privacyGuardService.currentUserId(request),
                request);
        return ResponseEntity.ok(toResponse(estorno));
    }

    private Specification<EstoqueMovimentacao> tipoSpecification(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return null;
        }
        TipoMovimentacaoEstoque tipoEnum;
        try {
            tipoEnum = TipoMovimentacaoEstoque.valueOf(tipo.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Tipo de movimentacao de estoque invalido.");
        }
        return (root, query, cb) -> cb.equal(root.get("tipo"), tipoEnum);
    }

    private EstoqueMovimentacaoResponseDTO toResponse(EstoqueMovimentacao movimentacao) {
        return new EstoqueMovimentacaoResponseDTO(
                movimentacao.getIdMovimentacao(),
                movimentacao.getProduto() == null ? null : movimentacao.getProduto().getIdProduto(),
                movimentacao.getProduto() == null ? null : movimentacao.getProduto().getDescricao(),
                movimentacao.getTipo(),
                movimentacao.getQuantidade(),
                movimentacao.getSaldoAnterior(),
                movimentacao.getSaldoPosterior(),
                movimentacao.getReferenciaTipo(),
                movimentacao.getReferenciaId(),
                movimentacao.getMotivo(),
                movimentacao.getUsuarioId(),
                movimentacao.getEmpresaId(),
                movimentacao.getFilialId(),
                movimentacao.getCriadoEm(),
                movimentacao.getUnidadeMovimentacao(),
                movimentacao.getFatorConversao(),
                movimentacao.getFilialDestinoId(),
                movimentacao.getProdutoDestinoId(),
                movimentacao.getMovimentacaoRelacionadaId(),
                movimentacao.isEstornada(),
                movimentacao.getEstornadaEm(),
                movimentacao.getEstornadaPorUsuarioId());
    }
}
