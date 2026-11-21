package DTO;

import Model.ClassificacaoCusto;
import Model.GrupoDreGerencial;
import Model.NaturezaContaGerencial;
import Model.TipoContaGerencial;
import java.math.BigDecimal;
import java.util.List;

public record OrcamentoComparativoLinhaDTO(
        Long planoContaId,
        Long contaPaiId,
        String codigo,
        String nome,
        TipoContaGerencial tipoConta,
        NaturezaContaGerencial natureza,
        ClassificacaoCusto classificacaoCusto,
        GrupoDreGerencial grupoDre,
        boolean sintetica,
        BigDecimal valorOrcado,
        BigDecimal valorRealizado,
        BigDecimal valorComprometidoEmAberto,
        BigDecimal valorComprometidoTotal,
        BigDecimal valorProjetado,
        BigDecimal desvioAbsoluto,
        BigDecimal desvioPercentual,
        BigDecimal saldoOrcamentario,
        BigDecimal percentualExecucao,
        BigDecimal percentualComprometimento,
        String classificacaoDesvio,
        String statusSemaforo,
        List<OrcamentoComparativoLinhaDTO> filhas) {
}
