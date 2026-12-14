package Controller;

import DTO.CategoriaResumoDTO;
import DTO.FornecedorResumoDTO;
import DTO.ProdutoRequestDTO;
import DTO.ProdutoResponseDTO;
import Model.Categoria;
import Model.Fornecedor;
import Model.Produto;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.ProdutoService;
import Service.PrivacyGuardService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.financeiro.analitico.PaginacaoQueryService;
import com.apexgestor.financeiro.analitico.ProdutoQueryRepository;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Produtos", description = "Catalogo, precificacao e saldos de produtos")
@RequestMapping({"/api/produtos", "/api/v1/produtos"})
public class ProdutoController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "idProduto", "descricao", "codigoBarras", "codigoInterno", "valorVenda", "quantidadeEstoque", "status");

    private ProdutoService produtoService;
    private ProdutoQueryRepository produtoQueryRepository;
    private PaginacaoQueryService paginacaoQueryService;
    private PrivacyGuardService privacyGuardService;
    private AuthorizationService authorizationService;
    private AuditTrailService auditTrailService;
    private TenantScopeService tenantScopeService;

    public ProdutoController() {
    }

    @Autowired
    public ProdutoController(
            ProdutoService produtoService,
            ProdutoQueryRepository produtoQueryRepository,
            PaginacaoQueryService paginacaoQueryService,
            PrivacyGuardService privacyGuardService,
            AuthorizationService authorizationService,
            AuditTrailService auditTrailService,
            TenantScopeService tenantScopeService) {
        this.produtoService = produtoService;
        this.produtoQueryRepository = produtoQueryRepository;
        this.paginacaoQueryService = paginacaoQueryService;
        this.privacyGuardService = privacyGuardService;
        this.authorizationService = authorizationService;
        this.auditTrailService = auditTrailService;
        this.tenantScopeService = tenantScopeService;
    }

    @GetMapping
    @Operation(summary = "Listar todos os produtos do tenant")
    public List<ProdutoResponseDTO> listarTodos(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_VIEW, "Produtos", "listar produtos");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        return produtoService.listarTodos(empresaId(request), filialId(request)).stream()
                .map(produto -> toResponse(produto, fullAccess))
                .toList();
    }

    @GetMapping("/paginado")
    @Operation(summary = "Listar produtos paginados com busca, filtro de status e ordenacao")
    public PageResponse<ProdutoResponseDTO> listarPaginado(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer status,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_VIEW, "Produtos", "listar produtos paginado");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORT_FIELDS, Sort.by(Sort.Direction.ASC, "descricao"));
        Specification<Produto> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId(request), filialId(request)),
                TenantSpecificationUtils.byStatus(status),
                TenantSpecificationUtils.textSearch(q, "descricao", "codigoBarras", "codigoInterno", "marca"));
        return paginacaoQueryService.consultar(
                produtoQueryRepository, spec, pageable, produto -> toResponse(produto, fullAccess));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar produto por ID")
    public ResponseEntity<ProdutoResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_VIEW, "Produtos", "consultar produto");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Produto produto = produtoService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado."));
        return ResponseEntity.ok(toResponse(produto, fullAccess));
    }

    @PostMapping
    public ResponseEntity<ProdutoResponseDTO> criar(@Valid @RequestBody ProdutoRequestDTO requestBody,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_CREATE, "Produtos", "criar produto");
        requirePricePermission(request, null, requestBody.valorVenda());
        Produto produto = toEntity(requestBody, new Produto());
        Produto salvo = produtoService.salvar(produto, empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                "PRODUTO_CRIADO",
                "Produto",
                salvo.getIdProduto(),
                "Produtos",
                null,
                resumoProduto(salvo),
                request,
                "Cadastro operacional de produto.");
        return new ResponseEntity<>(toResponse(salvo, privacyGuardService.canViewSensitiveData(request)),
                HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProdutoResponseDTO> atualizar(@PathVariable Long id,
            @Valid @RequestBody ProdutoRequestDTO requestBody,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_UPDATE, "Produtos", "atualizar produto");
        Produto existente = produtoService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado."));
        requirePricePermission(request, existente.getValorVenda(), requestBody.valorVenda());
        requireStockAdjustPermission(request, existente.getQuantidadeEstoque(), requestBody.quantidadeEstoque());
        boolean desativandoViaPut = requestBody.status() != null
                && requestBody.status() == 0
                && existente.getStatus() != 0;
        if (desativandoViaPut) {
            authorizationService.require(request, ApexPermission.PRODUCT_DISABLE, "Produtos",
                    "desativar produto");
        }
        String anterior = resumoProduto(existente);
        Produto salvo = produtoService.salvar(toEntity(requestBody, existente), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                desativandoViaPut ? "PRODUTO_DESATIVADO" : "PRODUTO_ATUALIZADO",
                "Produto",
                salvo.getIdProduto(),
                "Produtos",
                anterior,
                resumoProduto(salvo),
                request,
                desativandoViaPut
                        ? "Inativacao de produto via atualizacao cadastral."
                        : "Atualizacao operacional de produto.");
        return ResponseEntity.ok(toResponse(salvo, privacyGuardService.canViewSensitiveData(request)));
    }

    @PatchMapping("/{id}/desativar")
    @Operation(summary = "Desativar produto")
    public ResponseEntity<ProdutoResponseDTO> desativar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_DISABLE, "Produtos", "desativar produto");
        Produto salvo = produtoService.desativar(id, empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                "PRODUTO_DESATIVADO",
                "Produto",
                salvo.getIdProduto(),
                "Produtos",
                null,
                resumoProduto(salvo),
                request,
                "Inativacao operacional de produto.");
        return ResponseEntity.ok(toResponse(salvo, privacyGuardService.canViewSensitiveData(request)));
    }

    private Produto toEntity(ProdutoRequestDTO request, Produto produto) {
        produto.setDescricao(request.descricao());
        produto.setCusto(request.custo());
        produto.setCodigoBarras(request.codigoBarras());
        produto.setCodigoInterno(request.codigoInterno());
        produto.setCodigoOriginal(request.codigoOriginal());
        produto.setMarca(request.marca());
        produto.setGrupo(request.grupo());
        produto.setSubgrupo(request.subgrupo());
        produto.setUnidadeMedida(request.unidadeMedida());
        produto.setEmbalagem(request.embalagem());
        produto.setDataAquisicao(request.dataAquisicao());
        boolean criando = produto.getIdProduto() == null;
        if (request.quantidadeEstoque() != null) {
            produto.setQuantidadeEstoque(request.quantidadeEstoque());
        } else if (criando) {
            produto.setQuantidadeEstoque(BigDecimal.ZERO);
        }
        if (request.estoqueMinimo() != null) {
            produto.setEstoqueMinimo(request.estoqueMinimo());
        } else if (criando) {
            produto.setEstoqueMinimo(BigDecimal.ZERO);
        }
        if (request.unidadeCompra() != null) {
            produto.setUnidadeCompra(request.unidadeCompra());
        }
        if (request.unidadeVenda() != null) {
            produto.setUnidadeVenda(request.unidadeVenda());
        }
        if (request.fatorConversaoCompra() != null) {
            produto.setFatorConversaoCompra(request.fatorConversaoCompra());
        }
        if (request.permiteVendaFracionada() != null) {
            produto.setPermiteVendaFracionada(request.permiteVendaFracionada());
        }
        if (request.casasDecimaisQuantidade() != null) {
            produto.setCasasDecimaisQuantidade(request.casasDecimaisQuantidade());
        }
        produto.setValorVenda(request.valorVenda());
        produto.setMargem(request.margem());
        produto.setLocalizacao(request.localizacao());
        if (request.pesoBrutoKg() != null) {
            produto.setPesoBrutoKg(request.pesoBrutoKg());
        }
        if (request.pesoLiquidoKg() != null) {
            produto.setPesoLiquidoKg(request.pesoLiquidoKg());
        }
        if (request.volumeM3() != null) {
            produto.setVolumeM3(request.volumeM3());
        }
        if (request.alturaCm() != null) {
            produto.setAlturaCm(request.alturaCm());
        }
        if (request.larguraCm() != null) {
            produto.setLarguraCm(request.larguraCm());
        }
        if (request.comprimentoCm() != null) {
            produto.setComprimentoCm(request.comprimentoCm());
        }
        if (request.fragil() != null) {
            produto.setFragil(request.fragil());
        }
        if (request.exigeExpedicao() != null) {
            produto.setExigeExpedicao(request.exigeExpedicao());
        }
        if (request.disponivelAreaVenda() != null) {
            produto.setDisponivelAreaVenda(request.disponivelAreaVenda());
        }
        if (request.controlaLote() != null) {
            produto.setControlaLote(request.controlaLote());
        }
        if (request.controlaSerie() != null) {
            produto.setControlaSerie(request.controlaSerie());
        }
        if (request.exigeValidade() != null) {
            produto.setExigeValidade(request.exigeValidade());
        }
        if (request.cuidadosEspeciais() != null) {
            produto.setCuidadosEspeciais(request.cuidadosEspeciais());
        }
        produto.setSituacaoFiscal(request.situacaoFiscal());
        produto.setNcm(request.ncm());
        produto.setCfop(request.cfop());
        produto.setIcms(request.icms());
        produto.setIpi(request.ipi());
        produto.setPis(request.pis());
        produto.setCofins(request.cofins());
        produto.setObservacoes(request.observacoes());
        produto.setStatus(request.status() == null ? 1 : request.status());
        if (request.categoria() == null || request.categoria().categoriaId() == null) {
            throw new IllegalArgumentException("Categoria do produto e obrigatoria.");
        }
        if (request.fornecedor() == null || request.fornecedor().fornecedorId() == null) {
            throw new IllegalArgumentException("Fornecedor do produto e obrigatorio.");
        }
        Categoria categoria = new Categoria();
        categoria.setIdCategoria(request.categoria().categoriaId());
        produto.setCategoria(categoria);
        Fornecedor fornecedor = new Fornecedor();
        fornecedor.setIdFornecedor(request.fornecedor().fornecedorId());
        produto.setFornecedor(fornecedor);
        return produto;
    }

    private void requirePricePermission(HttpServletRequest request, BigDecimal previousPrice, BigDecimal nextPrice) {
        boolean unchanged = previousPrice == null
                ? nextPrice == null
                : (nextPrice != null && previousPrice.compareTo(nextPrice) == 0);
        if (!unchanged) {
            authorizationService.require(request, ApexPermission.PRODUCT_PRICE_UPDATE, "Produtos", "alterar preco");
        }
    }

    private void requireStockAdjustPermission(HttpServletRequest request, BigDecimal previousStock, BigDecimal nextStock) {
        if (nextStock == null) {
            return;
        }
        BigDecimal prev = previousStock == null ? BigDecimal.ZERO : previousStock;
        if (prev.compareTo(nextStock) != 0) {
            authorizationService.require(request, ApexPermission.STOCK_ADJUST, "Produtos", "ajustar estoque");
        }
    }

    private ProdutoResponseDTO toResponse(Produto produto, boolean fullAccess) {
        return new ProdutoResponseDTO(
                produto.getIdProduto(),
                produto.getDescricao(),
                produto.getCusto(),
                produto.getCodigoBarras(),
                produto.getCodigoInterno(),
                produto.getCodigoOriginal(),
                produto.getMarca(),
                produto.getGrupo(),
                produto.getSubgrupo(),
                produto.getUnidadeMedida(),
                produto.getEmbalagem(),
                produto.getDataAquisicao(),
                produto.getQuantidadeEstoque(),
                produto.getEstoqueMinimo(),
                produto.getValorVenda(),
                produto.getMargem(),
                produto.getLocalizacao(),
                produto.getSituacaoFiscal(),
                produto.getNcm(),
                produto.getCfop(),
                produto.getIcms(),
                produto.getIpi(),
                produto.getPis(),
                produto.getCofins(),
                produto.getObservacoes(),
                produto.getStatus(),
                produto.getEmpresaId(),
                produto.getFilialId(),
                fornecedorResumo(produto.getFornecedor(), fullAccess),
                categoriaResumo(produto.getCategoria()),
                produto.getUnidadeCompra(),
                produto.getUnidadeVenda(),
                produto.getFatorConversaoCompra(),
                produto.isPermiteVendaFracionada(),
                produto.getCasasDecimaisQuantidade(),
                produto.getQuantidadeReservada(),
                produto.getPesoBrutoKg(),
                produto.getPesoLiquidoKg(),
                produto.getVolumeM3(),
                produto.getAlturaCm(),
                produto.getLarguraCm(),
                produto.getComprimentoCm(),
                produto.isFragil(),
                produto.isExigeExpedicao(),
                produto.isDisponivelAreaVenda(),
                produto.isControlaLote(),
                produto.isControlaSerie(),
                produto.isExigeValidade(),
                produto.getCuidadosEspeciais(),
                saldoVendavel(produto));
    }

    private BigDecimal saldoVendavel(Produto produto) {
        BigDecimal est = produto.getQuantidadeEstoque() == null ? BigDecimal.ZERO : produto.getQuantidadeEstoque();
        BigDecimal res = produto.getQuantidadeReservada() == null ? BigDecimal.ZERO : produto.getQuantidadeReservada();
        return est.subtract(res).max(BigDecimal.ZERO);
    }

    private FornecedorResumoDTO fornecedorResumo(Fornecedor fornecedor, boolean fullAccess) {
        if (fornecedor == null) {
            return null;
        }
        return new FornecedorResumoDTO(
                fornecedor.getIdFornecedor(),
                fornecedor.getRazaoSocial(),
                fornecedor.getNomeFantasia(),
                fullAccess ? fornecedor.getCnpj() : privacyGuardService.maskDocument(fornecedor.getCnpj()),
                fullAccess ? fornecedor.getTelefone() : privacyGuardService.maskPhone(fornecedor.getTelefone()));
    }

    private CategoriaResumoDTO categoriaResumo(Categoria categoria) {
        if (categoria == null) {
            return null;
        }
        return new CategoriaResumoDTO(categoria.getIdCategoria(), categoria.getDescricao(), categoria.getStatus());
    }

    private String resumoProduto(Produto produto) {
        if (produto == null) {
            return null;
        }
        return "id=" + produto.getIdProduto()
                + ";descricao=" + produto.getDescricao()
                + ";estoque=" + produto.getQuantidadeEstoque()
                + ";preco=" + produto.getValorVenda()
                + ";status=" + produto.getStatus();
    }

    private Long empresaId(HttpServletRequest request) {
        return tenantScopeService.empresaId(request);
    }

    private Long filialId(HttpServletRequest request) {
        return tenantScopeService.filialId(request);
    }
}
