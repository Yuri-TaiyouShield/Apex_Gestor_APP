package DTO;

import Model.ClassificacaoCusto;
import Model.GrupoDreGerencial;
import Model.NaturezaContaGerencial;
import Model.TipoContaGerencial;
import java.math.BigDecimal;

public record OrcamentoItemDetalheDTO(
        Long idOrcamentoItem,
        Long planoContaId,
        Long contaPaiId,
        String planoContaCodigo,
        String planoContaNome,
        TipoContaGerencial tipoConta,
        NaturezaContaGerencial natureza,
        ClassificacaoCusto classificacaoCusto,
        GrupoDreGerencial grupoDre,
        Long centroCustoId,
        String centroCustoCodigo,
        String centroCustoNome,
        Long filialAlocacaoId,
        String filialAlocacaoNome,
        String competenciaAnoMes,
        boolean competenciaEncerrada,
        BigDecimal valorOrcado,
        String observacao,
        Long version) {
}
