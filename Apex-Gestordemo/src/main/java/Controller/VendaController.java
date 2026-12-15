package Controller;

import DTO.MotivoOperacaoRequestDTO;
import DTO.VendaDevolucaoRequestDTO;
import DTO.VendaDevolucaoResponseDTO;
import DTO.VendaEventoResponseDTO;
import DTO.VendaObservacoesRequestDTO;
import DTO.VendaRequestDTO;
import DTO.VendaResponseDTO;
import Model.Cliente;
import Model.FormaPagamento;
import Model.Produto;
import Model.ProdutoVenda;
import Model.Usuario;
import Model.Venda;
import Model.VendaPagamento;
import Model.VendaStatus;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.PrivacyGuardService;
import Service.TenantScopeService;
import Service.VendaService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.financeiro.analitico.VendaResponseAssembler;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Vendas", description = "Fluxo de vendas, envio ao caixa, cancelamentos e devolucoes")
@RequestMapping({"/api/vendas", "/api/v1/vendas"})
public class VendaController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "idVenda", "numeroVenda", "dataVenda", "valorTotal", "statusOperacional");

    private final VendaService vendaService;
    private final VendaResponseAssembler vendaResponseAssembler;
    private final AuthorizationService authorizationService;
    private final AuditTrailService auditTrailService;
    private final TenantScopeService tenantScopeService;
    private final PrivacyGuardService privacyGuardService;

    @Autowired
    public VendaController(
            VendaService vendaService,
            VendaResponseAssembler vendaResponseAssembler,
            AuthorizationService authorizationService,
            AuditTrailService auditTrailService,
            TenantScopeService tenantScopeService,
            PrivacyGuardService privacyGuardService) {
        this.vendaService = vendaService;
        this.vendaResponseAssembler = vendaResponseAssembler;
        this.authorizationService = authorizationService;
        this.auditTrailService = auditTrailService;
        this.tenantScopeService = tenantScopeService;
        this.privacyGuardService = privacyGuardService;
    }

    @GetMapping
    @Operation(summary = "Listar vendas no escopo do usuario e tenant")
    public List<VendaResponseDTO> listarTodos(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "Vendas", "listar vendas");
        return filtrarEscopoVendedor(vendaService.listarTodos(empresaId(request), filialId(request)), request).stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/paginado")
    @Operation(summary = "Listar vendas paginadas com filtros e ordenacao")
    public PageResponse<VendaResponseDTO> listarPaginado(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "Vendas", "listar vendas paginado");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORT_FIELDS, Sort.by(Sort.Direction.DESC, "dataVenda"));
        Specification<Venda> sellerSpec = sellerScopeSpecification(request);
        Specification<Venda> statusSpec = vendaStatusSpecification(status);
        Specification<Venda> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId(request), filialId(request)),
                sellerSpec,
                statusSpec,
                TenantSpecificationUtils.dateTimeBetween("dataVenda", dataInicio, dataFim),
                TenantSpecificationUtils.textSearch(q, "numeroVenda", "observacao"));
        return vendaResponseAssembler.listarPaginado(spec, pageable);
    }

    @GetMapping("/historico")
    @Operation(summary = "Consultar historico de vendas")
    public List<VendaResponseDTO> historico(@RequestParam(required = false) String q,
            @RequestParam(required = false) String status, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "consultar historico");
        List<Venda> vendas = filtrarEscopoVendedor(
                vendaService.listarTodos(empresaId(request), filialId(request)), request);
        String termo = q == null ? "" : q.trim().toLowerCase();
        if (termo.replaceAll("\\D", "").length() >= 11) {
            auditTrailService.registrarPrivacidade("VENDA_BUSCA_DOCUMENTO", "Venda", null, "Vendas",
                    null, "busca sensivel mascarada", request, "Pesquisa no historico por identificador documental.");
        }
        return vendas.stream()
                .filter(v -> status == null || status.isBlank()
                        || status.equalsIgnoreCase(status(v)))
                .filter(v -> termo.isBlank() || corresponde(v, termo))
                .map(this::toResponse).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar venda por ID")
    public ResponseEntity<VendaResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "Vendas", "consultar venda");
        Venda venda = vendaService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Venda nao encontrada."));
        requireOwnerIfSeller(venda, request);
        return ResponseEntity.ok(toResponse(venda));
    }

    @PostMapping
    public ResponseEntity<VendaResponseDTO> realizarVenda(@Valid @RequestBody VendaRequestDTO requestBody,
            HttpServletRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "Vendas", "enviar venda ao caixa");
        validarPermissaoDesconto(requestBody, request);
        Venda novaVenda = vendaService.realizarVenda(toEntity(requestBody, request), empresaId(request), filialId(request),
                request, idempotencyKey);
        return new ResponseEntity<>(toResponse(novaVenda), HttpStatus.CREATED);
    }

    @PatchMapping("/{id}/observacoes")
    public VendaResponseDTO atualizarObservacoes(@PathVariable Long id,
            @Valid @RequestBody VendaObservacoesRequestDTO body, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "Vendas", "atualizar observacoes da venda");
        Venda existente = vendaService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new IllegalArgumentException("Venda nao encontrada no tenant."));
        requireOwnerIfSeller(existente, request);
        return toResponse(vendaService.atualizarObservacoes(id, body, empresaId(request), filialId(request), request));
    }

    @PatchMapping("/{id}/enviar-caixa")
    public VendaResponseDTO reenviar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "Vendas", "reenviar venda ao caixa");
        requireOwnerIfSeller(vendaService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new IllegalArgumentException("Venda nao encontrada no tenant.")), request);
        return toResponse(vendaService.reenviarAoCaixa(id, empresaId(request), filialId(request), request));
    }

    @PatchMapping("/{id}/cancelar")
    public ResponseEntity<VendaResponseDTO> cancelarVenda(@PathVariable Long id,
            @RequestBody(required = false) MotivoOperacaoRequestDTO body, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CANCEL, "Vendas", "cancelar venda");
        Venda cancelada = vendaService.cancelarVenda(id, empresaId(request), filialId(request),
                body == null ? "Cancelamento administrativo" : body.motivo(), request);
        auditTrailService.registrarPrivacidade("VENDA_CANCELADA", "Venda", cancelada.getIdVenda(), "Vendas",
                null, resumoVenda(cancelada), request, "Cancelamento de venda com estorno de estoque.");
        return ResponseEntity.ok(toResponse(cancelada));
    }

    @PostMapping("/{id}/devolucoes")
    public VendaDevolucaoResponseDTO devolver(@PathVariable Long id,
            @Valid @RequestBody VendaDevolucaoRequestDTO body, HttpServletRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        authorizationService.require(request, ApexPermission.SALE_RETURN, "Vendas", "trocar ou devolver venda");
        var devolucao = vendaService.registrarDevolucao(id, body, empresaId(request), filialId(request), request,
                idempotencyKey);
        return new VendaDevolucaoResponseDTO(devolucao.getIdVendaDevolucao(), devolucao.getVendaOriginalId(),
                devolucao.getTipo().name(), devolucao.getMotivo(), devolucao.getValorAjuste(), devolucao.getCriadoEm(),
                devolucao.getItens().stream().map(item -> new VendaDevolucaoResponseDTO.ItemDTO(
                        item.getProdutoOriginalId(), item.getProdutoNovoId(), item.getQuantidade(), item.getValorUnitario()))
                        .toList());
    }

    @GetMapping("/{id}/eventos")
    public List<VendaEventoResponseDTO> eventos(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_HISTORY_VIEW, "Vendas", "consultar eventos da venda");
        Venda venda = vendaService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new IllegalArgumentException("Venda nao encontrada no tenant."));
        requireOwnerIfSeller(venda, request);
        return vendaService.eventos(id, empresaId(request), filialId(request)).stream()
                .map(e -> new VendaEventoResponseDTO(e.getIdVendaEvento(), e.getEvento(), e.getStatusAnterior(),
                        e.getStatusNovo(), e.getMotivo(), e.getUsuarioLogin(), e.getCriadoEm())).toList();
    }

    private Venda toEntity(VendaRequestDTO request, HttpServletRequest httpRequest) {
        Venda venda = new Venda();
        Cliente cliente = new Cliente();
        cliente.setIdCliente(request.clienteId());
        venda.setCliente(cliente);
        Usuario usuario = new Usuario();
        Long currentUserId = privacyGuardService.currentUserId(httpRequest);
        usuario.setIdUsuario(currentUserId != null ? currentUserId : request.usuarioId());
        venda.setUsuario(usuario);
        venda.setDesconto(request.desconto() == null ? BigDecimal.ZERO : request.desconto());
        venda.setDescontoTipo(request.descontoTipo());
        venda.setDescontoPercentual(request.descontoPercentual());
        venda.setMotivoDesconto(request.motivoDesconto());
        venda.setObservacao(request.observacao());
        venda.setObservacaoEntrega(request.observacaoEntrega());
        venda.setObservacaoFinanceira(request.observacaoFinanceira());
        venda.setValorFrete(request.valorFrete() != null ? request.valorFrete() : BigDecimal.ZERO);
        venda.setTipoEntrega(request.tipoEntrega());
        venda.setEnderecoEntregaId(request.enderecoEntregaId());
        venda.setReservarEstoque(Boolean.TRUE.equals(request.reservarEstoque()));
        venda.setCaixaSessaoId(request.caixaSessaoId());
        venda.setCondicaoPagamentoId(request.condicaoPagamentoId());
        List<ProdutoVenda> itens = new ArrayList<>();
        for (VendaRequestDTO.ItemDTO item : request.itens()) {
            Produto produto = new Produto();
            produto.setIdProduto(item.produtoId());
            ProdutoVenda produtoVenda = new ProdutoVenda();
            produtoVenda.setProduto(produto);
            produtoVenda.setQuantidade(item.quantidade());
            produtoVenda.setUnidadeVenda(item.unidadeVenda());
            produtoVenda.setDescontoTipo(item.descontoTipo());
            produtoVenda.setDescontoValor(item.descontoValor());
            produtoVenda.setDescontoPercentual(item.descontoPercentual());
            produtoVenda.setModalidadeEntrega(item.modalidadeEntrega());
            produtoVenda.setQtdRetiradaImediata(item.qtdRetiradaImediata() != null ? item.qtdRetiradaImediata() : BigDecimal.ZERO);
            produtoVenda.setQtdRetiradaExpedicao(item.qtdRetiradaExpedicao() != null ? item.qtdRetiradaExpedicao() : BigDecimal.ZERO);
            produtoVenda.setQtdEntregaDomicilio(item.qtdEntregaDomicilio() != null ? item.qtdEntregaDomicilio() : BigDecimal.ZERO);
            itens.add(produtoVenda);
        }
        venda.setItens(itens);
        List<VendaPagamento> pagamentos = new ArrayList<>();
        for (VendaRequestDTO.PagamentoDTO pagamento : request.pagamentos() == null ? List.<VendaRequestDTO.PagamentoDTO>of() : request.pagamentos()) {
            FormaPagamento formaPagamento = new FormaPagamento();
            formaPagamento.setIdFormaPagamento(pagamento.formaPagamentoId());
            VendaPagamento vendaPagamento = new VendaPagamento();
            vendaPagamento.setFormaPagamento(formaPagamento);
            vendaPagamento.setValorPago(pagamento.valorPago());
            vendaPagamento.setNumeroParcelas(pagamento.numeroParcelas());
            pagamentos.add(vendaPagamento);
        }
        venda.setPagamentos(pagamentos);
        return venda;
    }

    private void validarPermissaoDesconto(VendaRequestDTO request, HttpServletRequest httpRequest) {
        BigDecimal desconto = request.desconto() == null ? BigDecimal.ZERO : request.desconto();
        BigDecimal descontoPct = request.descontoPercentual() == null ? BigDecimal.ZERO : request.descontoPercentual();
        boolean temDescontoItem = request.itens().stream().anyMatch(item ->
                (item.descontoValor() != null && item.descontoValor().compareTo(BigDecimal.ZERO) > 0)
                        || (item.descontoPercentual() != null && item.descontoPercentual().compareTo(BigDecimal.ZERO) > 0));
        if (desconto.compareTo(BigDecimal.ZERO) <= 0 && descontoPct.compareTo(BigDecimal.ZERO) <= 0 && !temDescontoItem) {
            return;
        }
        authorizationService.require(httpRequest, ApexPermission.SALE_DISCOUNT_APPLY, "Vendas", "aplicar desconto");
        BigDecimal maxPctItem = request.itens().stream()
                .map(i -> i.descontoPercentual() == null ? BigDecimal.ZERO : i.descontoPercentual())
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        BigDecimal somaValorItens = request.itens().stream()
                .map(i -> i.descontoValor() == null ? BigDecimal.ZERO : i.descontoValor())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean acimaLimiteValor = desconto.add(somaValorItens).compareTo(new BigDecimal("50.00")) > 0;
        boolean acimaLimitePct = descontoPct.compareTo(new BigDecimal("10.00")) > 0
                || maxPctItem.compareTo(new BigDecimal("10.00")) > 0;
        if (acimaLimiteValor || acimaLimitePct) {
            if (!authorizationService.can(httpRequest, ApexPermission.SALE_DISCOUNT_OVERRIDE)
                    && !authorizationService.can(httpRequest, ApexPermission.DISCOUNT_APPROVE)) {
                authorizationService.require(httpRequest, ApexPermission.SALE_DISCOUNT_OVERRIDE, "Vendas",
                        "autorizar desconto acima do limite operacional");
            }
        }
        auditTrailService.registrarPrivacidade("VENDA_DESCONTO_APLICADO", "Venda", null, "Vendas",
                null, "desconto=" + desconto + ";pct=" + descontoPct + ";motivo=" + request.motivoDesconto(),
                httpRequest, "Desconto aplicado no PDV.");
    }

    public VendaResponseDTO toPublicResponse(Venda venda) {
        return toResponse(venda);
    }

    private VendaResponseDTO toResponse(Venda venda) {
        return vendaResponseAssembler.toResponse(venda);
    }

    private Specification<Venda> sellerScopeSpecification(HttpServletRequest request) {
        boolean vendedorPuro = privacyGuardService.currentRoles(request).contains("ROLE_VENDEDOR")
                && !authorizationService.can(request, ApexPermission.SALE_CANCEL);
        Long usuarioId = privacyGuardService.currentUserId(request);
        if (vendedorPuro && usuarioId != null) {
            return (root, query, cb) -> cb.equal(root.get("usuario").get("idUsuario"), usuarioId);
        }
        return null;
    }

    private Specification<Venda> vendaStatusSpecification(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        VendaStatus statusEnum;
        try {
            statusEnum = VendaStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Status de venda invalido.");
        }
        return (root, query, cb) -> cb.equal(root.get("statusOperacional"), statusEnum);
    }

    private String resumoVenda(Venda venda) {
        return "id=" + venda.getIdVenda()
                + ";status=" + venda.getStatus()
                + ";valorTotal=" + venda.getValorTotal()
                + ";desconto=" + venda.getDesconto();
    }

    private List<Venda> filtrarEscopoVendedor(List<Venda> vendas, HttpServletRequest request) {
        boolean vendedorPuro = privacyGuardService.currentRoles(request).contains("ROLE_VENDEDOR")
                && !authorizationService.can(request, ApexPermission.SALE_CANCEL);
        Long usuarioId = privacyGuardService.currentUserId(request);
        return vendedorPuro && usuarioId != null
                ? vendas.stream().filter(v -> v.getUsuario() != null && usuarioId.equals(v.getUsuario().getIdUsuario())).toList()
                : vendas;
    }

    private boolean corresponde(Venda venda, String termo) {
        if (String.valueOf(venda.getIdVenda()).equals(termo)
                || contains(venda.getNumeroVenda(), termo)
                || contains(status(venda), termo)
                || (venda.getCliente() != null && (contains(venda.getCliente().getNomeRazao(), termo)
                    || contains(venda.getCliente().getCpfCnpj(), termo)))
                || (venda.getUsuario() != null && contains(venda.getUsuario().getNome(), termo))) {
            return true;
        }
        return toResponse(venda).itens().stream().anyMatch(item -> contains(item.descricao(), termo)
                || String.valueOf(item.produtoId()).equals(termo)
                || (venda.getItens() != null && venda.getItens().stream().anyMatch(raw -> raw.getProduto() != null
                    && raw.getProduto().getIdProduto().equals(item.produtoId())
                    && (contains(raw.getProduto().getCodigoBarras(), termo)
                        || contains(raw.getProduto().getCodigoInterno(), termo)))));
    }

    private void requireOwnerIfSeller(Venda venda, HttpServletRequest request) {
        boolean vendedorPuro = privacyGuardService.currentRoles(request).contains("ROLE_VENDEDOR")
                && !authorizationService.can(request, ApexPermission.SALE_CANCEL);
        Long usuarioId = privacyGuardService.currentUserId(request);
        if (vendedorPuro && (usuarioId == null || venda.getUsuario() == null
                || !usuarioId.equals(venda.getUsuario().getIdUsuario()))) {
            throw new org.springframework.security.access.AccessDeniedException("Vendedor so pode acessar as proprias vendas.");
        }
    }

    private boolean contains(String value, String termo) {
        return value != null && value.toLowerCase().contains(termo);
    }

    private String status(Venda venda) {
        return venda.getStatusOperacional() == null
                ? (venda.getStatus() == 0 ? "CANCELADA" : "FINALIZADA")
                : venda.getStatusOperacional().name();
    }

    private Long empresaId(HttpServletRequest request) {
        return tenantScopeService.empresaId(request);
    }

    private Long filialId(HttpServletRequest request) {
        return tenantScopeService.filialId(request);
    }
}
