package Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

@Service
public class NfeCustoConversaoCalculator {

    public record ResultadoConversaoCusto(
            int quantidadeEstoqueEntrada,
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
            int estoqueAtualProduto,
            BigDecimal custoMedioAtualProduto) {
        if (quantidadeComercial == null || quantidadeComercial.signum() <= 0) {
            throw new IllegalArgumentException("Quantidade comercial do item deve ser maior que zero.");
        }
        if (fatorConversao == null || fatorConversao.signum() <= 0) {
            throw new IllegalArgumentException("Fator de conversao deve ser maior que zero.");
        }
        BigDecimal fatorNorm = fatorConversao.setScale(4, RoundingMode.HALF_UP);
        BigDecimal qtdConvertida = quantidadeComercial.multiply(fatorNorm).setScale(4, RoundingMode.HALF_UP);
        BigDecimal qtdArredondada = qtdConvertida.setScale(0, RoundingMode.HALF_UP);
        if (qtdConvertida.subtract(qtdArredondada).abs().compareTo(new BigDecimal("0.0001")) > 0) {
            throw new IllegalArgumentException(
                    "Quantidade convertida (" + qtdConvertida + ") deve resultar em numero inteiro para controle de estoque.");
        }
        int qtdEstoqueEntrada = qtdArredondada.intValueExact();
        if (qtdEstoqueEntrada <= 0) {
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
                BigDecimal.valueOf(qtdEstoqueEntrada), 4, RoundingMode.HALF_UP);

        BigDecimal custoUnitario2Dec = custoUnitarioEfetivo.setScale(2, RoundingMode.HALF_UP);
        BigDecimal novoCustoMedio;
        if (estoqueAtualProduto <= 0) {
            novoCustoMedio = custoUnitario2Dec;
        } else {
            BigDecimal custoAtual = custoMedioAtualProduto == null ? BigDecimal.ZERO : custoMedioAtualProduto;
            BigDecimal totalAtual = custoAtual.multiply(BigDecimal.valueOf(estoqueAtualProduto));
            novoCustoMedio = totalAtual.add(custoTotal)
                    .divide(BigDecimal.valueOf(estoqueAtualProduto + qtdEstoqueEntrada), 2, RoundingMode.HALF_UP);
        }

        return new ResultadoConversaoCusto(
                qtdEstoqueEntrada,
                fatorNorm,
                custoTotal,
                custoUnitarioEfetivo,
                novoCustoMedio);
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
