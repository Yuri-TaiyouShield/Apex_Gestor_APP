package DTO;

public record ForecastResumoDTO(
        Long idForecastPlanejamento,
        Long empresaId,
        Long filialId,
        boolean escopoMultifilial,
        String codigo,
        String nome,
        String descricao,
        Integer anoReferencia,
        Integer horizonteMesesPadrao,
        Long centroCustoPadraoId,
        Long orcamentoReferenciaId,
        Long versaoPublicadaId,
        boolean ativo,
        ForecastVersaoResumoDTO versaoVigente) {
}
