package com.apexgestor.estoque;

import Model.Produto;
import Model.ProdutoUnidadeConversao;
import Model.UnidadeMedida;
import Repository.ProdutoUnidadeConversaoRepository;
import Repository.UnidadeMedidaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servico de validacao e conversao de unidades de medida para estoque fracionado.
 * Mantem fatores intermediarios em escala 6 e quantidades armazenadas em escala 4 (HALF_UP).
 */
@Service
public class UnidadeMedidaConversaoService {

    public static final int ESCALA_ESTOQUE = 4;
    public static final int ESCALA_FATOR = 6;
    private static final Set<String> UNIDADES_INTEIRAS_PADRAO = Set.of("UN", "CX", "PCT", "FD", "PAR");
    private static final Map<String, Integer> DECIMAIS_PADRAO = Map.ofEntries(
            Map.entry("UN", 0),
            Map.entry("CX", 0),
            Map.entry("PCT", 0),
            Map.entry("FD", 0),
            Map.entry("PAR", 0),
            Map.entry("KG", 3),
            Map.entry("G", 2),
            Map.entry("TON", 4),
            Map.entry("L", 3),
            Map.entry("ML", 2),
            Map.entry("M", 3),
            Map.entry("M2", 4),
            Map.entry("M3", 4),
            Map.entry("BARRA", 2),
            Map.entry("ROLO", 2));

    private static final Map<String, BigDecimal> CONVERSOES_METRICAS = Map.of(
            "G->KG", new BigDecimal("0.001000"),
            "KG->G", new BigDecimal("1000.000000"),
            "KG->TON", new BigDecimal("0.001000"),
            "TON->KG", new BigDecimal("1000.000000"),
            "ML->L", new BigDecimal("0.001000"),
            "L->ML", new BigDecimal("1000.000000"));

    public record ResultadoConversao(
            BigDecimal quantidadeOrigem,
            String unidadeOrigem,
            String unidadeDestino,
            BigDecimal fatorConversao,
            BigDecimal quantidadeBase,
            BigDecimal precoVendaEspecifico) {
    }

    private final UnidadeMedidaRepository unidadeMedidaRepository;
    private final ProdutoUnidadeConversaoRepository conversaoRepository;

    public UnidadeMedidaConversaoService(
            UnidadeMedidaRepository unidadeMedidaRepository,
            ProdutoUnidadeConversaoRepository conversaoRepository) {
        this.unidadeMedidaRepository = unidadeMedidaRepository;
        this.conversaoRepository = conversaoRepository;
    }

    @Transactional(readOnly = true)
    public Optional<UnidadeMedida> resolverUnidade(Long empresaId, Long filialId, String codigo) {
        String norm = normalizarCodigo(codigo);
        if (norm == null) {
            return Optional.empty();
        }
        if (empresaId != null && filialId != null) {
            Optional<UnidadeMedida> tenantUnit = unidadeMedidaRepository
                    .findFirstByEmpresaIdAndFilialIdAndCodigoIgnoreCaseAndAtivoTrue(empresaId, filialId, norm);
            if (tenantUnit.isPresent()) {
                return tenantUnit;
            }
        }
        return unidadeMedidaRepository.findFirstByEmpresaIdIsNullAndFilialIdIsNullAndCodigoIgnoreCaseAndAtivoTrue(norm);
    }

    @Transactional(readOnly = true)
    public void validarQuantidadeParaProduto(
            Long empresaId, Long filialId, Produto produto, String unidadeCodigo, BigDecimal quantidade) {
        if (quantidade == null || quantidade.signum() <= 0) {
            throw new IllegalArgumentException("Quantidade deve ser maior que zero.");
        }
        String codigoEfetivo = normalizarCodigo(unidadeCodigo);
        if (codigoEfetivo == null && produto != null) {
            codigoEfetivo = normalizarCodigo(produto.getUnidadeMedida());
        }
        Optional<UnidadeMedida> unidadeOpt = resolverUnidade(empresaId, filialId, codigoEfetivo);

        boolean permiteFracionado;
        int maxDecimais;
        if (unidadeOpt.isPresent()) {
            UnidadeMedida u = unidadeOpt.get();
            permiteFracionado = u.isPermiteFracionado();
            maxDecimais = u.getCasasDecimais();
        } else if (codigoEfetivo != null && DECIMAIS_PADRAO.containsKey(codigoEfetivo)) {
            permiteFracionado = !UNIDADES_INTEIRAS_PADRAO.contains(codigoEfetivo);
            maxDecimais = DECIMAIS_PADRAO.get(codigoEfetivo);
        } else if (produto != null) {
            permiteFracionado = produto.isPermiteVendaFracionada();
            maxDecimais = produto.getCasasDecimaisQuantidade();
        } else {
            permiteFracionado = true;
            maxDecimais = ESCALA_ESTOQUE;
        }

        if (produto != null && codigoEfetivo != null
                && codigoEfetivo.equalsIgnoreCase(normalizarCodigo(produto.getUnidadeMedida()))
                && produto.isPermiteVendaFracionada()
                && !UNIDADES_INTEIRAS_PADRAO.contains(codigoEfetivo)) {
            permiteFracionado = true;
            maxDecimais = Math.max(maxDecimais, produto.getCasasDecimaisQuantidade());
        }

        BigDecimal stripped = quantidade.stripTrailingZeros();
        int scale = Math.max(0, stripped.scale());
        if (!permiteFracionado && scale > 0) {
            String label = codigoEfetivo != null ? codigoEfetivo : "UN";
            throw new IllegalArgumentException(
                    "Unidade " + label + " nao permite quantidade fracionada (" + quantidade + ").");
        }
        int limite = Math.min(ESCALA_ESTOQUE, Math.max(0, maxDecimais));
        if (permiteFracionado && scale > limite) {
            throw new IllegalArgumentException(
                    "Quantidade " + quantidade + " excede o limite de " + limite + " casas decimais para unidade "
                            + (codigoEfetivo != null ? codigoEfetivo : "padrao") + ".");
        }
    }

    @Transactional(readOnly = true)
    public ResultadoConversao converterParaEstoqueBase(
            Long empresaId,
            Long filialId,
            Produto produto,
            String unidadeOrigem,
            String contexto,
            BigDecimal quantidadeOrigem) {
        if (produto == null) {
            throw new IllegalArgumentException("Produto obrigatorio para conversao de unidade.");
        }
        if (quantidadeOrigem == null || quantidadeOrigem.signum() <= 0) {
            throw new IllegalArgumentException("Quantidade de origem deve ser maior que zero.");
        }
        String origemNorm = normalizarCodigo(unidadeOrigem);
        String baseNorm = normalizarCodigo(produto.getUnidadeMedida());
        if (baseNorm == null) {
            baseNorm = "UN";
        }
        if (origemNorm == null) {
            origemNorm = baseNorm;
        }

        validarQuantidadeParaProduto(empresaId, filialId, produto, origemNorm, quantidadeOrigem);

        if (origemNorm.equals(baseNorm)) {
            BigDecimal qtdNorm = quantidadeOrigem.setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP);
            return new ResultadoConversao(
                    qtdNorm,
                    origemNorm,
                    baseNorm,
                    BigDecimal.ONE.setScale(ESCALA_FATOR, RoundingMode.HALF_UP),
                    qtdNorm,
                    null);
        }

        String ctxNorm = normalizarCodigo(contexto);
        if (ctxNorm == null) {
            ctxNorm = "ARMAZENAMENTO";
        }

        BigDecimal fator = null;
        String destino = baseNorm;
        BigDecimal precoEspecifico = null;

        if (empresaId != null && filialId != null && produto.getIdProduto() != null) {
            Optional<ProdutoUnidadeConversao> convOpt = conversaoRepository
                    .findFirstByEmpresaIdAndFilialIdAndProdutoIdProdutoAndUnidadeOrigemIgnoreCaseAndContextoIgnoreCaseAndAtivoTrue(
                            empresaId, filialId, produto.getIdProduto(), origemNorm, ctxNorm);
            if (convOpt.isEmpty() && !"ARMAZENAMENTO".equals(ctxNorm)) {
                convOpt = conversaoRepository
                        .findFirstByEmpresaIdAndFilialIdAndProdutoIdProdutoAndUnidadeOrigemIgnoreCaseAndContextoIgnoreCaseAndAtivoTrue(
                                empresaId, filialId, produto.getIdProduto(), origemNorm, "ARMAZENAMENTO");
            }
            if (convOpt.isPresent()) {
                ProdutoUnidadeConversao conv = convOpt.get();
                fator = conv.getFatorConversao();
                if (conv.getUnidadeDestino() != null && !conv.getUnidadeDestino().isBlank()) {
                    destino = normalizarCodigo(conv.getUnidadeDestino());
                }
                precoEspecifico = conv.getPrecoVendaEspecifico();
            }
        }

        if (fator == null && "COMPRA".equals(ctxNorm)
                && origemNorm.equals(normalizarCodigo(produto.getUnidadeCompra()))
                && produto.getFatorConversaoCompra() != null
                && produto.getFatorConversaoCompra().signum() > 0) {
            fator = produto.getFatorConversaoCompra();
        }

        if (fator == null) {
            fator = CONVERSOES_METRICAS.get(origemNorm + "->" + baseNorm);
        }

        if (fator == null || fator.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Conversao de unidade nao configurada de " + origemNorm + " para " + baseNorm + ".");
        }

        BigDecimal fatorNorm = fator.setScale(ESCALA_FATOR, RoundingMode.HALF_UP);
        BigDecimal qtdBase = quantidadeOrigem.multiply(fatorNorm).setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP);
        if (qtdBase.signum() <= 0) {
            throw new IllegalArgumentException("Quantidade convertida para estoque deve ser maior que zero.");
        }
        validarQuantidadeParaProduto(empresaId, filialId, produto, destino, qtdBase);

        return new ResultadoConversao(
                quantidadeOrigem.setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP),
                origemNorm,
                destino,
                fatorNorm,
                qtdBase,
                precoEspecifico);
    }

    public static BigDecimal normalizarQuantidade(BigDecimal valor) {
        if (valor == null) {
            return BigDecimal.ZERO.setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP);
        }
        return valor.setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP);
    }

    private String normalizarCodigo(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return codigo.trim().toUpperCase(Locale.ROOT);
    }
}
