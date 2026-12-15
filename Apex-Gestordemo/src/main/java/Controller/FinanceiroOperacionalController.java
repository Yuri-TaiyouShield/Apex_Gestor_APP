package Controller;

import DTO.*;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.CreditoCliente;
import Model.FinanceiroStatus;
import Repository.*;
import Service.*;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.financeiro.analitico.ContaPagarQueryRepository;
import com.apexgestor.financeiro.analitico.ContaReceberQueryRepository;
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
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Financeiro Operacional", description = "Contas a receber, contas a pagar e creditos de cliente")
@RequestMapping({"/api/financeiro/operacional", "/api/v1/financeiro/operacional"})
public class FinanceiroOperacionalController {

    private static final Set<String> ALLOWED_RECEBER_SORT_FIELDS = Set.of(
            "idContaReceber", "vencimento", "valorLiquido", "saldo", "status", "criadoEm");
    private static final Set<String> ALLOWED_PAGAR_SORT_FIELDS = Set.of(
            "idContaPagar", "vencimento", "valor", "saldo", "status", "criadoEm");

    private final FinanceiroOperacionalService service;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;
    private final TenantFeatureGuardService tenantFeatureGuardService;
    private final CreditoClienteService creditoClienteService;
    private final ClienteRepository clienteRepository;
    private final VendaRepository vendaRepository;
    private final FormaPagamentoRepository formaPagamentoRepository;
    private final FornecedorRepository fornecedorRepository;
    private final CategoriaRepository categoriaRepository;
    private final ContaReceberQueryRepository contaReceberQueryRepository;
    private final ContaPagarQueryRepository contaPagarQueryRepository;
    private final PaginacaoQueryService paginacaoQueryService;

    @Autowired
    public FinanceiroOperacionalController(
            FinanceiroOperacionalService service,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService,
            ObjectProvider<TenantFeatureGuardService> tenantFeatureGuardProvider,
            CreditoClienteService creditoClienteService,
            ClienteRepository clienteRepository,
            VendaRepository vendaRepository,
            FormaPagamentoRepository formaPagamentoRepository,
            FornecedorRepository fornecedorRepository,
            CategoriaRepository categoriaRepository,
            ContaReceberQueryRepository contaReceberQueryRepository,
            ContaPagarQueryRepository contaPagarQueryRepository,
            PaginacaoQueryService paginacaoQueryService) {
        this.service = service;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
        this.tenantFeatureGuardService = tenantFeatureGuardProvider.getIfAvailable();
        this.creditoClienteService = creditoClienteService;
        this.clienteRepository = clienteRepository;
        this.vendaRepository = vendaRepository;
        this.formaPagamentoRepository = formaPagamentoRepository;
        this.fornecedorRepository = fornecedorRepository;
        this.categoriaRepository = categoriaRepository;
        this.contaReceberQueryRepository = contaReceberQueryRepository;
        this.contaPagarQueryRepository = contaPagarQueryRepository;
        this.paginacaoQueryService = paginacaoQueryService;
    }

    @GetMapping("/contas-receber/paginado")
    @Operation(summary = "Listar contas a receber paginadas com filtros e ordenacao")
    public PageResponse<ContaReceberResponseDTO> receberPaginado(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) Long formaPagamentoId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate vencimentoInicio,
            @RequestParam(required = false) LocalDate vencimentoFim,
            HttpServletRequest request) {
        requireCoreLicense(request, "listar contas a receber paginado");
        authorizationService.require(request, ApexPermission.FINANCE_VIEW, "Financeiro", "listar contas a receber paginado");
        Long empresaId = empresa(request);
        Long filialId = filial(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_RECEBER_SORT_FIELDS, Sort.by(Sort.Direction.ASC, "vencimento"));
        Specification<ContaReceber> clienteSpec = clienteId == null
                ? null
                : (root, query, cb) -> cb.equal(root.get("clienteId"), clienteId);
        Specification<ContaReceber> formaSpec = formaPagamentoId == null
                ? null
                : (root, query, cb) -> cb.equal(root.get("formaPagamentoId"), formaPagamentoId);
        Specification<ContaReceber> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                clienteSpec,
                formaSpec,
                financeiroStatusSpecification(status),
                TenantSpecificationUtils.dateBetween("vencimento", vencimentoInicio, vencimentoFim),
                TenantSpecificationUtils.textSearch(q, "descricao", "grupoParcelamento"));
        Map<Long, String> clientesById = clienteRepository
                .findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.Cliente::getIdCliente, Model.Cliente::getNomeRazao, (a, b) -> a));
        Map<Long, String> vendasById = vendaRepository
                .findByEmpresaIdAndFilialIdOrderByDataVendaDesc(empresaId, filialId)
                .stream()
                .filter(v -> v.getNumeroVenda() != null)
                .collect(Collectors.toMap(Model.Venda::getIdVenda, Model.Venda::getNumeroVenda, (a, b) -> a));
        Map<Long, String> formasById = formaPagamentoRepository
                .findVisibleToTenant(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.FormaPagamento::getIdFormaPagamento, Model.FormaPagamento::getNome, (a, b) -> a));
        return paginacaoQueryService.consultar(
                contaReceberQueryRepository,
                spec,
                pageable,
                c -> toResponse(c, clientesById, vendasById, formasById));
    }

    @GetMapping("/contas-pagar/paginado")
    @Operation(summary = "Listar contas a pagar paginadas com filtros e ordenacao")
    public PageResponse<ContaPagarResponseDTO> pagarPaginado(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long fornecedorId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate vencimentoInicio,
            @RequestParam(required = false) LocalDate vencimentoFim,
            HttpServletRequest request) {
        requireCoreLicense(request, "listar contas a pagar paginado");
        authorizationService.require(request, ApexPermission.FINANCE_VIEW, "Financeiro", "listar contas a pagar paginado");
        Long empresaId = empresa(request);
        Long filialId = filial(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_PAGAR_SORT_FIELDS, Sort.by(Sort.Direction.ASC, "vencimento"));
        Specification<ContaPagar> fornecedorSpec = fornecedorId == null
                ? null
                : (root, query, cb) -> cb.equal(root.get("fornecedorId"), fornecedorId);
        Specification<ContaPagar> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                fornecedorSpec,
                financeiroStatusSpecification(status),
                TenantSpecificationUtils.dateBetween("vencimento", vencimentoInicio, vencimentoFim),
                TenantSpecificationUtils.textSearch(q, "descricao", "grupoParcelamento"));
        Map<Long, String> fornecedoresById = fornecedorRepository
                .findByEmpresaIdAndFilialIdOrderByRazaoSocialAsc(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.Fornecedor::getIdFornecedor, Model.Fornecedor::getRazaoSocial, (a, b) -> a));
        Map<Long, String> categoriasById = categoriaRepository
                .findVisibleToTenant(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.Categoria::getIdCategoria, Model.Categoria::getDescricao, (a, b) -> a));
        Map<Long, String> formasById = formaPagamentoRepository
                .findVisibleToTenant(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.FormaPagamento::getIdFormaPagamento, Model.FormaPagamento::getNome, (a, b) -> a));
        return paginacaoQueryService.consultar(
                contaPagarQueryRepository,
                spec,
                pageable,
                c -> toResponse(c, fornecedoresById, categoriasById, formasById));
    }

    private <T> Specification<T> financeiroStatusSpecification(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        FinanceiroStatus statusEnum;
        try {
            statusEnum = FinanceiroStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Status financeiro invalido.");
        }
        return (root, query, cb) -> cb.equal(root.get("status"), statusEnum);
    }

    @GetMapping("/contas-receber")
    @Operation(summary = "Listar contas a receber do tenant")
    public List<ContaReceberResponseDTO> receber(@RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) Long formaPagamentoId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate vencimentoInicio,
            @RequestParam(required = false) LocalDate vencimentoFim,
            HttpServletRequest request) {
        requireCoreLicense(request, "listar contas a receber");
        authorizationService.require(request, ApexPermission.FINANCE_VIEW, "Financeiro", "listar contas a receber");
        Long empresaId = empresa(request);
        Long filialId = filial(request);
        Map<Long, String> clientesById = clienteRepository
                .findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.Cliente::getIdCliente, Model.Cliente::getNomeRazao, (a, b) -> a));
        Map<Long, String> vendasById = vendaRepository
                .findByEmpresaIdAndFilialIdOrderByDataVendaDesc(empresaId, filialId)
                .stream()
                .filter(v -> v.getNumeroVenda() != null)
                .collect(Collectors.toMap(Model.Venda::getIdVenda, Model.Venda::getNumeroVenda, (a, b) -> a));
        Map<Long, String> formasById = formaPagamentoRepository
                .findVisibleToTenant(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.FormaPagamento::getIdFormaPagamento, Model.FormaPagamento::getNome, (a, b) -> a));
        return service.listarReceber(empresaId, filialId).stream()
                .filter(c -> clienteId == null || clienteId.equals(c.getClienteId()))
                .filter(c -> formaPagamentoId == null || formaPagamentoId.equals(c.getFormaPagamentoId()))
                .filter(c -> status == null || status.isBlank() || c.getStatus().name().equalsIgnoreCase(status))
                .filter(c -> vencimentoInicio == null || !c.getVencimento().isBefore(vencimentoInicio))
                .filter(c -> vencimentoFim == null || !c.getVencimento().isAfter(vencimentoFim))
                .map(c -> toResponse(c, clientesById, vendasById, formasById)).toList();
    }

    @GetMapping("/contas-pagar")
    public List<ContaPagarResponseDTO> pagar(HttpServletRequest request) {
        requireCoreLicense(request, "listar contas a pagar");
        authorizationService.require(request, ApexPermission.FINANCE_VIEW, "Financeiro", "listar contas a pagar");
        Long empresaId = empresa(request);
        Long filialId = filial(request);
        Map<Long, String> fornecedoresById = fornecedorRepository
                .findByEmpresaIdAndFilialIdOrderByRazaoSocialAsc(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.Fornecedor::getIdFornecedor, Model.Fornecedor::getRazaoSocial, (a, b) -> a));
        Map<Long, String> categoriasById = categoriaRepository
                .findVisibleToTenant(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.Categoria::getIdCategoria, Model.Categoria::getDescricao, (a, b) -> a));
        Map<Long, String> formasById = formaPagamentoRepository
                .findVisibleToTenant(empresaId, filialId)
                .stream()
                .collect(Collectors.toMap(Model.FormaPagamento::getIdFormaPagamento, Model.FormaPagamento::getNome, (a, b) -> a));
        return service.listarPagar(empresaId, filialId).stream()
                .map(c -> toResponse(c, fornecedoresById, categoriasById, formasById)).toList();
    }

    @PostMapping("/contas-pagar")
    @ResponseStatus(HttpStatus.CREATED)
    public ContaPagarResponseDTO criar(@Valid @RequestBody ContaPagarRequestDTO body, HttpServletRequest request) {
        requireCoreLicense(request, "criar conta a pagar");
        authorizationService.require(request, ApexPermission.FINANCE_MANAGE, "Financeiro", "criar conta a pagar");
        return toResponse(service.criarContaPagar(body, empresa(request), filial(request), request));
    }

    @GetMapping("/creditos")
    public List<CreditoClienteResponseDTO> creditos(@RequestParam Long clienteId, HttpServletRequest request) {
        requireCoreLicense(request, "listar creditos do cliente");
        authorizationService.require(request, ApexPermission.FINANCE_VIEW, "Financeiro", "listar creditos do cliente");
        return creditoClienteService.listarDisponiveis(clienteId, empresa(request), filial(request)).stream()
                .map(this::toResponse).toList();
    }

    private void requireCoreLicense(HttpServletRequest request, String acao) {
        if (tenantFeatureGuardService != null) {
            tenantFeatureGuardService.requireFeature(request, ApexFeature.FINANCIAL_CORE, "Financeiro", acao);
        }
    }

    private ContaReceberResponseDTO toResponse(
            ContaReceber c,
            Map<Long, String> clientesById,
            Map<Long, String> vendasById,
            Map<Long, String> formasById) {
        String cliente = c.getClienteId() == null ? null : clientesById.get(c.getClienteId());
        String numeroVenda = c.getVendaId() == null ? null : vendasById.get(c.getVendaId());
        String forma = c.getFormaPagamentoId() == null ? "Misto" : formasById.get(c.getFormaPagamentoId());
        return new ContaReceberResponseDTO(c.getIdContaReceber(), c.getVendaId(), numeroVenda,
                c.getClienteId(), cliente, c.getFormaPagamentoId(), forma, c.getCondicaoPagamentoId(),
                c.getCaixaSessaoId(), c.getValorBruto(), c.getDesconto(), c.getValorLiquido(),
                c.getValorPago(), c.getSaldo(), c.getVencimento(), c.getStatus().name(), c.getEmpresaId(), c.getFilialId(),
                c.getDescricao(), c.getNumeroParcela(), c.getTotalParcelas(), c.getGrupoParcelamento(),
                c.getModalidadeRecebivel() == null ? "DIRETO" : c.getModalidadeRecebivel().name(),
                c.getTaxaPercentual(), c.getValorTaxa(), c.getDataPrevistaRepasse(), c.getVendaPagamentoId());
    }

    private ContaPagarResponseDTO toResponse(
            ContaPagar c,
            Map<Long, String> fornecedoresById,
            Map<Long, String> categoriasById,
            Map<Long, String> formasById) {
        String fornecedor = c.getFornecedorId() == null ? null : fornecedoresById.get(c.getFornecedorId());
        String categoria = c.getCategoriaId() == null ? null : categoriasById.get(c.getCategoriaId());
        String forma = c.getFormaPagamentoPrevistaId() == null ? null : formasById.get(c.getFormaPagamentoPrevistaId());
        return new ContaPagarResponseDTO(c.getIdContaPagar(), c.getFornecedorId(), fornecedor,
                c.getCategoriaId(), categoria, c.getDescricao(), c.getValor(), c.getVencimento(),
                c.getFormaPagamentoPrevistaId(), forma, c.getStatus().name(), c.getEmpresaId(), c.getFilialId());
    }

    private ContaPagarResponseDTO toResponse(ContaPagar c) {
        String fornecedor = c.getFornecedorId() == null ? null : fornecedorRepository
                .findByIdFornecedorAndEmpresaIdAndFilialId(c.getFornecedorId(), c.getEmpresaId(), c.getFilialId())
                .map(Model.Fornecedor::getRazaoSocial).orElse(null);
        String categoria = c.getCategoriaId() == null ? null : categoriaRepository
                .findVisibleById(c.getCategoriaId(), c.getEmpresaId(), c.getFilialId())
                .map(Model.Categoria::getDescricao).orElse(null);
        String forma = c.getFormaPagamentoPrevistaId() == null ? null : formaPagamentoRepository
                .findVisibleById(c.getFormaPagamentoPrevistaId(), c.getEmpresaId(), c.getFilialId())
                .map(Model.FormaPagamento::getNome).orElse(null);
        return new ContaPagarResponseDTO(c.getIdContaPagar(), c.getFornecedorId(), fornecedor,
                c.getCategoriaId(), categoria, c.getDescricao(), c.getValor(), c.getVencimento(),
                c.getFormaPagamentoPrevistaId(), forma, c.getStatus().name(), c.getEmpresaId(), c.getFilialId());
    }

    private CreditoClienteResponseDTO toResponse(CreditoCliente c) {
        return new CreditoClienteResponseDTO(c.getIdCredito(), c.getClienteId(), c.getVendaOrigemId(),
                c.getDevolucaoId(), c.getValorOriginal(), c.getSaldo(), c.getStatus().name(),
                c.getEmpresaId(), c.getFilialId(), c.getCriadoEm());
    }

    private Long empresa(HttpServletRequest r) { return tenantScopeService.empresaId(r); }
    private Long filial(HttpServletRequest r) { return tenantScopeService.filialId(r); }
}
