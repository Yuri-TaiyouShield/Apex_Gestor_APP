package DTO;

import Model.AcaoOrcamentoAprovacao;
import Model.StatusVersaoOrcamento;
import java.time.LocalDateTime;

public record OrcamentoAprovacaoHistoricoDTO(
        Long idOrcamentoAprovacao,
        Long orcamentoVersaoId,
        AcaoOrcamentoAprovacao acao,
        StatusVersaoOrcamento statusAnterior,
        StatusVersaoOrcamento statusNovo,
        Long usuarioId,
        String usuarioLogin,
        String papelUsuario,
        String parecer,
        boolean autoaprovacaoUnipessoal,
        String snapshotHash,
        LocalDateTime criadoEm) {
}
