package DTO;

import java.util.List;

public record OrcamentoDetalheResponseDTO(
        OrcamentoResumoDTO orcamento,
        OrcamentoVersaoResumoDTO versaoSelecionada,
        List<OrcamentoVersaoResumoDTO> versoes,
        List<OrcamentoItemDetalheDTO> itens,
        List<OrcamentoAprovacaoHistoricoDTO> historicoAprovacoes,
        boolean podeEditarItens,
        boolean podeSubmeter,
        boolean podeAprovar,
        boolean podeReabrir,
        boolean podeCriarNovaVersao,
        boolean bloqueioSodMesmoUsuario,
        String motivoBloqueioEdicaoOuSod) {
}
