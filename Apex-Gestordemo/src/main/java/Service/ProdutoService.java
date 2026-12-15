package Service;

import Model.Produto;
import Model.TipoMovimentacaoEstoque;
import Repository.CategoriaRepository;
import Repository.FornecedorRepository;
import Repository.ProdutoRepository;
import com.apexgestor.estoque.UnidadeMedidaConversaoService;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProdutoService {

    private ProdutoRepository produtoRepository;
    private FornecedorRepository fornecedorRepository;
    private CategoriaRepository categoriaRepository;
    private AuditTrailService auditTrailService;
    private EstoqueMovimentacaoService estoqueMovimentacaoService;
    private UnidadeMedidaConversaoService unidadeMedidaConversaoService;

    public ProdutoService() {
    }

    @Autowired
    public ProdutoService(
            ProdutoRepository produtoRepository,
            FornecedorRepository fornecedorRepository,
            CategoriaRepository categoriaRepository,
            AuditTrailService auditTrailService,
            EstoqueMovimentacaoService estoqueMovimentacaoService,
            ObjectProvider<UnidadeMedidaConversaoService> unidadeMedidaConversaoProvider) {
        this.produtoRepository = produtoRepository;
        this.fornecedorRepository = fornecedorRepository;
        this.categoriaRepository = categoriaRepository;
        this.auditTrailService = auditTrailService;
        this.estoqueMovimentacaoService = estoqueMovimentacaoService;
        this.unidadeMedidaConversaoService = unidadeMedidaConversaoProvider == null ? null : unidadeMedidaConversaoProvider.getIfAvailable();
    }

    public List<Produto> listarTodos() {
        return produtoRepository.findAll();
    }

    public List<Produto> listarTodos(Long empresaId, Long filialId) {
        return produtoRepository.findByEmpresaIdAndFilialIdOrderByDescricaoAsc(empresaId, filialId);
    }

    public Optional<Produto> buscarPorId(Long id) {
        return produtoRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<Produto> buscarPorId(Long id, Long empresaId, Long filialId) {
        return produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(id, empresaId, filialId);
    }

    public Produto salvar(Produto produto) {
        return salvar(produto, produto.getEmpresaId(), produto.getFilialId());
    }

    @Transactional
    public Produto salvar(Produto produto, Long empresaId, Long filialId) {
        if (empresaId == null || filialId == null) {
            throw new IllegalArgumentException("Empresa e filial ativas sao obrigatorias.");
        }
        Long empresaAtual = empresaId;
        Long filialAtual = filialId;
        if (produto.getDescricao() == null || produto.getDescricao().isBlank()) {
            throw new IllegalArgumentException("Descricao do produto e obrigatoria.");
        }
        String codigoBarras = normalize(produto.getCodigoBarras());
        String codigoInterno = normalize(produto.getCodigoInterno());
        if (codigoBarras == null && codigoInterno == null) {
            throw new IllegalArgumentException("Codigo de barras ou codigo interno e obrigatorio para produto vendavel.");
        }
        produto.setCodigoBarras(codigoBarras);
        produto.setCodigoInterno(codigoInterno);
        if (codigoBarras != null) {
            Optional<Produto> produtoComMesmoCodigo = produtoRepository.findByCodigoBarrasAndEmpresaIdAndFilialId(
                    codigoBarras,
                    empresaAtual,
                    filialAtual);
            if (produtoComMesmoCodigo.isPresent()
                    && !produtoComMesmoCodigo.get().getIdProduto().equals(produto.getIdProduto())) {
                throw new IllegalArgumentException("Codigo de barras ja cadastrado neste escopo de empresa/filial.");
            }
        }
        if (produto.getCategoria() == null || produto.getCategoria().getIdCategoria() == null) {
            throw new IllegalArgumentException("Categoria do produto e obrigatoria.");
        }
        if (produto.getFornecedor() == null || produto.getFornecedor().getIdFornecedor() == null) {
            throw new IllegalArgumentException("Fornecedor do produto e obrigatorio.");
        }
        produto.setFornecedor(fornecedorRepository.findByIdFornecedorAndEmpresaIdAndFilialId(
                produto.getFornecedor().getIdFornecedor(),
                empresaAtual,
                filialAtual)
                .orElseThrow(() -> new IllegalArgumentException("Fornecedor fora do escopo da empresa/filial.")));
        produto.setCategoria(categoriaRepository.findVisibleById(
                produto.getCategoria().getIdCategoria(),
                empresaAtual,
                filialAtual)
                .orElseThrow(() -> new IllegalArgumentException("Categoria nao encontrada no escopo da empresa/filial.")));
        if (produto.getValorVenda() == null) {
            throw new IllegalArgumentException("Valor de venda do produto e obrigatorio.");
        }
        Optional<Produto> anterior = produto.getIdProduto() == null
                ? Optional.empty()
                : buscarPorId(produto.getIdProduto(), empresaAtual, filialAtual);
        if (produto.getIdProduto() != null && anterior.isEmpty()) {
            throw new EntityNotFoundException("Produto nao encontrado no escopo da empresa/filial.");
        }
        BigDecimal saldoAnterior = anterior.map(Produto::getQuantidadeEstoque)
                .map(v -> v.setScale(4, RoundingMode.HALF_UP))
                .orElse(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        BigDecimal estoqueNovo = produto.getQuantidadeEstoque() == null
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : produto.getQuantidadeEstoque().setScale(4, RoundingMode.HALF_UP);
        if (estoqueNovo.signum() < 0) {
            throw new IllegalArgumentException("Quantidade em estoque nao pode ser negativa.");
        }
        if (unidadeMedidaConversaoService != null && estoqueNovo.signum() > 0) {
            unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                    empresaAtual, filialAtual, produto, produto.getUnidadeMedida(), estoqueNovo);
        }
        produto.setQuantidadeEstoque(estoqueNovo);
        BigDecimal estoqueMin = produto.getEstoqueMinimo() == null
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : produto.getEstoqueMinimo().setScale(4, RoundingMode.HALF_UP);
        if (estoqueMin.signum() < 0) {
            throw new IllegalArgumentException("Estoque minimo nao pode ser negativo.");
        }
        produto.setEstoqueMinimo(estoqueMin);
        if (produto.getQuantidadeReservada() == null) {
            produto.setQuantidadeReservada(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        }
        if (produto.getFatorConversaoCompra() == null || produto.getFatorConversaoCompra().signum() <= 0) {
            produto.setFatorConversaoCompra(BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP));
        }
        if (produto.getCusto() == null) {
            produto.setCusto(BigDecimal.ZERO);
        }
        if (produto.getPesoBrutoKg() == null) produto.setPesoBrutoKg(BigDecimal.ZERO);
        if (produto.getPesoLiquidoKg() == null) produto.setPesoLiquidoKg(BigDecimal.ZERO);
        if (produto.getAlturaCm() == null) produto.setAlturaCm(BigDecimal.ZERO);
        if (produto.getLarguraCm() == null) produto.setLarguraCm(BigDecimal.ZERO);
        if (produto.getComprimentoCm() == null) produto.setComprimentoCm(BigDecimal.ZERO);
        if (produto.getVolumeM3() == null) {
            produto.setVolumeM3(BigDecimal.ZERO);
        }
        if (produto.getVolumeM3().signum() == 0
                && produto.getAlturaCm().signum() > 0
                && produto.getLarguraCm().signum() > 0
                && produto.getComprimentoCm().signum() > 0) {
            produto.setVolumeM3(produto.getAlturaCm()
                    .multiply(produto.getLarguraCm())
                    .multiply(produto.getComprimentoCm())
                    .divide(new BigDecimal("1000000"), 6, RoundingMode.HALF_UP));
        }
        if (produto.getIdProduto() == null && produto.getStatus() == 0) {
            produto.setStatus(1);
        }
        produto.setEmpresaId(empresaAtual);
        produto.setFilialId(filialAtual);
        Produto salvo = produtoRepository.save(produto);
        auditTrailService.registrarSistema(
                anterior.isPresent() ? "PRODUTO_ATUALIZADO" : "PRODUTO_CRIADO",
                "Produto",
                salvo.getIdProduto(),
                resumoProduto(anterior.orElse(null)),
                resumoProduto(salvo));
        if (saldoAnterior.compareTo(salvo.getQuantidadeEstoque()) != 0) {
            estoqueMovimentacaoService.registrar(
                    salvo,
                    TipoMovimentacaoEstoque.AJUSTE,
                    salvo.getQuantidadeEstoque().subtract(saldoAnterior).abs().setScale(4, RoundingMode.HALF_UP),
                    saldoAnterior,
                    salvo.getQuantidadeEstoque(),
                    "Produto",
                    salvo.getIdProduto(),
                    "Ajuste de saldo pelo cadastro de produto");
        }
        return salvo;
    }

    @Transactional
    public Produto desativar(Long id) {
        Produto p = produtoRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado."));
        return desativar(p, p.getEmpresaId(), p.getFilialId());
    }

    @Transactional
    public Produto desativar(Long id, Long empresaId, Long filialId) {
        Produto p = buscarPorId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado no escopo da empresa/filial."));
        return desativar(p, empresaId, filialId);
    }

    private Produto desativar(Produto p, Long empresaId, Long filialId) {
        String anterior = resumoProduto(p);
        p.setStatus(0);
        p.setEmpresaId(empresaId);
        p.setFilialId(filialId);
        Produto salvo = produtoRepository.save(p);
        auditTrailService.registrarSistema("PRODUTO_DESATIVADO", "Produto", salvo.getIdProduto(), anterior, resumoProduto(salvo));
        return salvo;
    }

    private String resumoProduto(Produto produto) {
        if (produto == null) {
            return null;
        }
        return "descricao=" + produto.getDescricao()
                + ";codigoBarras=" + produto.getCodigoBarras()
                + ";estoque=" + produto.getQuantidadeEstoque()
                + ";valorVenda=" + produto.getValorVenda()
                + ";status=" + produto.getStatus();
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
