package Service;

import Model.EstoqueMovimentacao;
import Model.Produto;
import Model.TipoMovimentacaoEstoque;
import Repository.EstoqueMovimentacaoRepository;
import Repository.ProdutoRepository;
import com.apexgestor.estoque.UnidadeMedidaConversaoService;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EstoqueMovimentacaoService {

    private final EstoqueMovimentacaoRepository estoqueMovimentacaoRepository;
    private final ProdutoRepository produtoRepository;
    private final AuditTrailService auditTrailService;
    private final UnidadeMedidaConversaoService unidadeMedidaConversaoService;

    @Autowired
    public EstoqueMovimentacaoService(
            EstoqueMovimentacaoRepository estoqueMovimentacaoRepository,
            ProdutoRepository produtoRepository,
            AuditTrailService auditTrailService,
            ObjectProvider<UnidadeMedidaConversaoService> unidadeMedidaConversaoProvider) {
        this.estoqueMovimentacaoRepository = estoqueMovimentacaoRepository;
        this.produtoRepository = produtoRepository;
        this.auditTrailService = auditTrailService;
        this.unidadeMedidaConversaoService = unidadeMedidaConversaoProvider == null ? null : unidadeMedidaConversaoProvider.getIfAvailable();
    }

    public List<EstoqueMovimentacao> listarPorProduto(Long produtoId) {
        return estoqueMovimentacaoRepository.findByProdutoIdProdutoOrderByCriadoEmDesc(produtoId);
    }

    public List<EstoqueMovimentacao> listarPorProduto(Long produtoId, Long empresaId, Long filialId) {
        return estoqueMovimentacaoRepository.findByProdutoIdProdutoAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
                produtoId,
                empresaId,
                filialId);
    }

    @Transactional
    public EstoqueMovimentacao aplicar(
            Long produtoId,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoContado,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long empresaId,
            Long filialId,
            Long usuarioId) {
        return aplicar(produtoId, tipo, quantidade, saldoContado, null, null,
                referenciaTipo, referenciaId, motivo, empresaId, filialId, usuarioId);
    }

    @Transactional
    public EstoqueMovimentacao aplicar(
            Long produtoId,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoContado,
            String unidadeMovimentacao,
            BigDecimal fatorConversaoExplicito,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long empresaId,
            Long filialId,
            Long usuarioId) {
        Produto produto = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(produtoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado no escopo da empresa/filial"));

        BigDecimal qtdBase = quantidade == null ? BigDecimal.ZERO : quantidade;
        BigDecimal fatorAplicado = fatorConversaoExplicito != null && fatorConversaoExplicito.signum() > 0
                ? fatorConversaoExplicito.setScale(6, RoundingMode.HALF_UP)
                : BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP);
        String unidadeEfetiva = unidadeMovimentacao != null && !unidadeMovimentacao.isBlank()
                ? unidadeMovimentacao.trim().toUpperCase()
                : produto.getUnidadeMedida();

        if (tipo != TipoMovimentacaoEstoque.AJUSTE && tipo != TipoMovimentacaoEstoque.INVENTARIO) {
            if (qtdBase.signum() <= 0) {
                throw new IllegalArgumentException("Quantidade da movimentacao deve ser maior que zero.");
            }
            if (unidadeMedidaConversaoService != null) {
                if (fatorConversaoExplicito == null && unidadeMovimentacao != null && !unidadeMovimentacao.isBlank()) {
                    var conv = unidadeMedidaConversaoService.converterParaEstoqueBase(
                            empresaId, filialId, produto, unidadeMovimentacao, "ARMAZENAMENTO", qtdBase);
                    qtdBase = conv.quantidadeBase();
                    fatorAplicado = conv.fatorConversao();
                } else {
                    unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                            empresaId, filialId, produto, unidadeEfetiva, qtdBase);
                    qtdBase = qtdBase.multiply(fatorAplicado).setScale(4, RoundingMode.HALF_UP);
                    unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                            empresaId, filialId, produto, produto.getUnidadeMedida(), qtdBase);
                }
            } else {
                qtdBase = qtdBase.multiply(fatorAplicado).setScale(4, RoundingMode.HALF_UP);
            }
        } else if (saldoContado != null) {
            if (saldoContado.signum() < 0) {
                throw new IllegalArgumentException("Saldo contado nao pode ser negativo.");
            }
            if (unidadeMedidaConversaoService != null && saldoContado.signum() > 0) {
                unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                        empresaId, filialId, produto, produto.getUnidadeMedida(), saldoContado);
            }
        }

        BigDecimal saldoAnterior = nvl4(produto.getQuantidadeEstoque());
        BigDecimal saldoPosterior = calcularSaldoPosterior(tipo, qtdBase, saldoContado, saldoAnterior)
                .setScale(4, RoundingMode.HALF_UP);

        if (saldoPosterior.signum() < 0) {
            throw new IllegalArgumentException("Movimentacao deixaria o estoque negativo");
        }

        produto.setQuantidadeEstoque(saldoPosterior);
        produtoRepository.save(produto);

        BigDecimal qtdMov = saldoPosterior.subtract(saldoAnterior).abs().setScale(4, RoundingMode.HALF_UP);
        EstoqueMovimentacao movimentacao = registrar(
                produto,
                tipo,
                qtdMov,
                saldoAnterior,
                saldoPosterior,
                referenciaTipo,
                referenciaId,
                motivo,
                usuarioId,
                produto.getCusto(),
                produto.getCusto(),
                produto.getCusto(),
                produto.getCusto() == null ? null : produto.getCusto().multiply(qtdMov).setScale(2, RoundingMode.HALF_UP),
                unidadeEfetiva,
                fatorAplicado);
        movimentacao.setEmpresaId(empresaId);
        movimentacao.setFilialId(filialId);
        movimentacao.setUsuarioId(usuarioId);
        EstoqueMovimentacao salva = estoqueMovimentacaoRepository.save(movimentacao);

        auditTrailService.registrarSistema(
                "ESTOQUE_" + tipo.name(),
                "Produto",
                produto.getIdProduto(),
                "saldo=" + saldoAnterior,
                "saldo=" + saldoPosterior + ";movimentacao=" + salva.getIdMovimentacao());
        return salva;
    }

    public EstoqueMovimentacao registrar(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo) {
        BigDecimal custoAtual = produto.getCusto();
        BigDecimal qtdNorm = nvl4(quantidade);
        BigDecimal valorTotalCusto = custoAtual == null
                ? null
                : custoAtual.multiply(qtdNorm).setScale(2, RoundingMode.HALF_UP);
        return registrar(produto, tipo, qtdNorm, saldoAnterior, saldoPosterior,
                referenciaTipo, referenciaId, motivo, custoAtual, custoAtual, custoAtual, valorTotalCusto);
    }

    public EstoqueMovimentacao registrar(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            BigDecimal custoUnitario,
            BigDecimal custoMedioAnterior,
            BigDecimal custoMedioPosterior,
            BigDecimal valorTotalCusto) {
        return registrar(produto, tipo, quantidade, saldoAnterior, saldoPosterior, referenciaTipo, referenciaId,
                motivo, null, custoUnitario, custoMedioAnterior, custoMedioPosterior, valorTotalCusto);
    }

    public EstoqueMovimentacao registrar(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long usuarioId,
            BigDecimal custoUnitario,
            BigDecimal custoMedioAnterior,
            BigDecimal custoMedioPosterior,
            BigDecimal valorTotalCusto) {
        return registrar(produto, tipo, quantidade, saldoAnterior, saldoPosterior, referenciaTipo, referenciaId,
                motivo, usuarioId, custoUnitario, custoMedioAnterior, custoMedioPosterior, valorTotalCusto,
                produto.getUnidadeMedida(), BigDecimal.ONE);
    }

    public EstoqueMovimentacao registrar(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long usuarioId,
            BigDecimal custoUnitario,
            BigDecimal custoMedioAnterior,
            BigDecimal custoMedioPosterior,
            BigDecimal valorTotalCusto,
            String unidadeMovimentacao,
            BigDecimal fatorConversao) {
        EstoqueMovimentacao movimentacao = new EstoqueMovimentacao();
        movimentacao.setProduto(produto);
        movimentacao.setTipo(tipo);
        movimentacao.setQuantidade(nvl4(quantidade));
        movimentacao.setSaldoAnterior(nvl4(saldoAnterior));
        movimentacao.setSaldoPosterior(nvl4(saldoPosterior));
        movimentacao.setUnidadeMovimentacao(unidadeMovimentacao);
        movimentacao.setFatorConversao(fatorConversao == null || fatorConversao.signum() <= 0
                ? BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP)
                : fatorConversao.setScale(6, RoundingMode.HALF_UP));
        movimentacao.setReferenciaTipo(referenciaTipo);
        movimentacao.setReferenciaId(referenciaId);
        movimentacao.setMotivo(motivo);
        movimentacao.setUsuarioId(usuarioId);
        movimentacao.setEmpresaId(produto.getEmpresaId());
        movimentacao.setFilialId(produto.getFilialId());
        movimentacao.setCustoUnitario(custoUnitario);
        movimentacao.setCustoMedioAnterior(custoMedioAnterior);
        movimentacao.setCustoMedioPosterior(custoMedioPosterior);
        movimentacao.setValorTotalCusto(valorTotalCusto);
        return estoqueMovimentacaoRepository.save(movimentacao);
    }

    private BigDecimal calcularSaldoPosterior(
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoContado,
            BigDecimal saldoAnterior) {
        BigDecimal qtd = nvl4(quantidade);
        if (tipo == TipoMovimentacaoEstoque.ENTRADA || tipo == TipoMovimentacaoEstoque.CANCELAMENTO_VENDA
                || tipo == TipoMovimentacaoEstoque.DEVOLUCAO) {
            return saldoAnterior.add(qtd);
        }
        if (tipo == TipoMovimentacaoEstoque.SAIDA || tipo == TipoMovimentacaoEstoque.TROCA_SAIDA) {
            return saldoAnterior.subtract(qtd);
        }
        if (tipo == TipoMovimentacaoEstoque.AJUSTE || tipo == TipoMovimentacaoEstoque.INVENTARIO) {
            if (saldoContado == null) {
                throw new IllegalArgumentException("Saldo contado e obrigatorio para ajuste ou inventario");
            }
            return saldoContado.setScale(4, RoundingMode.HALF_UP);
        }
        if (tipo == TipoMovimentacaoEstoque.TRANSFERENCIA) {
            return saldoAnterior.subtract(qtd);
        }
        return saldoAnterior;
    }

    private BigDecimal nvl4(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : value.setScale(4, RoundingMode.HALF_UP);
    }
}
