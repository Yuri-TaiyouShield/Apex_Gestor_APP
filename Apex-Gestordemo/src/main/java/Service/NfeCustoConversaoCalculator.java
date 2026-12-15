package Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

@Service
public class NfeCustoConversaoCalculator {

    public record ResultadoConversaoCusto(
            BigDecimal quantidadeEstoqueEntrada,
            BigDecimal fatorConversao,
            BigDecimal custoAquisicaoTotal,
            BigDecimal custoUnitarioEfetivo,
            BigDecimal novoCustoMedio) {
    }

    public ResultadoConversaoCusto calcular(
            BigDecimal quantidadeComercial,
            BigDecimal fatorConversao,
            BigDecimal valorProdutosItem,
            BigDecimal valorDescontoItem,
            BigDecimal valorFreteItem,
            BigDecimal valorSeguroItem,
            BigDecimal valorOutrosItem,
            BigDecimal valorIpiItem,
            BigDecimal valorIcmsStItem,
            BigDecimal estoqueAtualProduto,
            BigDecimal custoMedioAtualProduto) {
        if (quantidadeComercial == null || quantidadeComercial.signum() <= 0) {
            throw new IllegalArgumentException("Quantidade comercial do item deve ser maior que zero.");
        }
        if (fatorConversao == null || fatorConversao.signum() <= 0) {
            throw new IllegalArgumentException("Fator de conversao deve ser maior que zero.");
        }
        BigDecimal fatorNorm = fatorConversao.setScale(6, RoundingMode.HALF_UP);
        BigDecimal qtdEstoqueEntrada = quantidadeComercial.multiply(fatorNorm).setScale(4, RoundingMode.HALF_UP);
        if (qtdEstoqueEntrada.signum() <= 0) {
            throw new IllegalArgumentException("Quantidade convertida para estoque deve ser maior que zero.");
        }

        BigDecimal custoTotal = nvl(valorProdutosItem)
                .subtract(nvl(valorDescontoItem))
                .add(nvl(valorFreteItem))
                .add(nvl(valorSeguroItem))
                .add(nvl(valorOutrosItem))
                .add(nvl(valorIpiItem))
                .add(nvl(valorIcmsStItem))
                .setScale(2, RoundingMode.HALF_UP);
        if (custoTotal.signum() < 0) {
            throw new IllegalArgumentException("Custo total efetivo do item nao pode ser negativo.");
        }

        BigDecimal custoUnitarioEfetivo = custoTotal.divide(
                qtdEstoqueEntrada, 4, RoundingMode.HALF_UP);

        BigDecimal estoqueAtual = estoqueAtualProduto == null ? BigDecimal.ZERO : estoqueAtualProduto;
        BigDecimal novoCustoMedio;
        if (estoqueAtual.signum() <= 0) {
            novoCustoMedio = custoUnitarioEfetivo;
        } else {
            BigDecimal custoAtual = custoMedioAtualProduto == null ? BigDecimal.ZERO : custoMedioAtualProduto;
            BigDecimal totalAtual = custoAtual.multiply(estoqueAtual);
            novoCustoMedio = totalAtual.add(custoTotal)
                    .divide(estoqueAtual.add(qtdEstoqueEntrada), 4, RoundingMode.HALF_UP);
        }

        return new ResultadoConversaoCusto(
                qtdEstoqueEntrada,
                fatorConversao.setScale(4, RoundingMode.HALF_UP),
                custoTotal,
                custoUnitarioEfetivo,
                novoCustoMedio);
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
