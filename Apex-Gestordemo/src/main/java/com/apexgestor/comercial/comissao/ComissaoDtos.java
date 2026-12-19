package com.apexgestor.comercial.comissao;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ComissaoDtos {

    private ComissaoDtos() {
    }

    public record CriarComissaoRegraRequest(
            @NotBlank @Size(max = 40) String codigo,
            @NotBlank @Size(max = 120) String nome,
            @NotNull ComissaoEscopo escopo,
            Integer prioridade,
            @Size(max = 40) String campanhaCodigo,
            Long vendedorUsuarioId,
            Long produtoId,
            Long categoriaId,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal percentualComissao,
            @DecimalMin("0.00") BigDecimal valorFixoUnidade,
            @DecimalMin("0.00") BigDecimal metaValorMinimo,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal bonusMetaPercentual,
            @NotNull LocalDate vigenciaInicio,
            LocalDate vigenciaFim,
            Boolean ativo) {
    }

    public record ApurarComissaoRequest(
            @NotNull Long vendaId,
            Long vendaItemId,
            @NotNull Long vendedorUsuarioId,
            Long produtoId,
            Long categoriaId,
            @Size(max = 40) String campanhaCodigo,
            @NotNull @DecimalMin("0.01") BigDecimal baseCalculo,
            @DecimalMin("0.0001") BigDecimal quantidade,
            LocalDate dataVenda,
            @Size(max = 128) String idempotencyKey) {
    }

    public record EstornarComissaoRequest(
            @NotNull Long vendaId,
            Long referenciaDevolucaoId,
            @DecimalMin("0.01") BigDecimal valorDevolvido,
            @NotBlank @Size(max = 255) String motivo) {
    }

    public record AprovarComissaoRequest(
            @NotNull Boolean aprovar,
            @Size(max = 255) String observacao) {
    }

    public record ComissaoRegraResponse(
            Long id,
            String codigo,
            String nome,
            ComissaoEscopo escopo,
            Integer prioridade,
            String campanhaCodigo,
            Long vendedorUsuarioId,
            Long produtoId,
            Long categoriaId,
            BigDecimal percentualComissao,
            BigDecimal valorFixoUnidade,
            BigDecimal metaValorMinimo,
            BigDecimal bonusMetaPercentual,
            LocalDate vigenciaInicio,
            LocalDate vigenciaFim,
            boolean ativo) {

        public static ComissaoRegraResponse from(ComissaoRegra entity) {
            return new ComissaoRegraResponse(
                    entity.getIdComissaoRegra(),
                    entity.getCodigo(),
                    entity.getNome(),
                    entity.getEscopo(),
                    entity.getPrioridade(),
                    entity.getCampanhaCodigo(),
                    entity.getVendedorUsuarioId(),
                    entity.getProdutoId(),
                    entity.getCategoriaId(),
                    entity.getPercentualComissao(),
                    entity.getValorFixoUnidade(),
                    entity.getMetaValorMinimo(),
                    entity.getBonusMetaPercentual(),
                    entity.getVigenciaInicio(),
                    entity.getVigenciaFim(),
                    entity.isAtivo());
        }
    }

    public record ComissaoApuracaoResponse(
            Long id,
            Long vendaId,
            Long vendaItemId,
            Long vendedorUsuarioId,
            Long regraId,
            String regraCodigo,
            ComissaoEscopo escopoAplicado,
            Long produtoId,
            Long categoriaId,
            String campanhaCodigo,
            String competenciaAnoMes,
            BigDecimal baseCalculo,
            BigDecimal percentualAplicado,
            BigDecimal valorComissaoBase,
            BigDecimal percentualBonusMeta,
            BigDecimal valorBonusMeta,
            BigDecimal valorTotalComissao,
            BigDecimal valorEstornado,
            BigDecimal valorLiquidoComissao,
            ComissaoStatus status,
            Long referenciaDevolucaoId,
            String motivoEstorno,
            String aprovadoPor,
            LocalDateTime aprovadoEm,
            String estornadoPor,
            LocalDateTime estornadoEm,
            LocalDateTime criadoEm) {

        public static ComissaoApuracaoResponse from(ComissaoApuracao entity) {
            BigDecimal liquido = entity.getValorTotalComissao()
                    .subtract(entity.getValorEstornado())
                    .max(BigDecimal.ZERO);
            return new ComissaoApuracaoResponse(
                    entity.getIdComissaoApuracao(),
                    entity.getVendaId(),
                    entity.getVendaItemId(),
                    entity.getVendedorUsuarioId(),
                    entity.getRegraId(),
                    entity.getRegraCodigo(),
                    entity.getEscopoAplicado(),
                    entity.getProdutoId(),
                    entity.getCategoriaId(),
                    entity.getCampanhaCodigo(),
                    entity.getCompetenciaAnoMes(),
                    entity.getBaseCalculo(),
                    entity.getPercentualAplicado(),
                    entity.getValorComissaoBase(),
                    entity.getPercentualBonusMeta(),
                    entity.getValorBonusMeta(),
                    entity.getValorTotalComissao(),
                    entity.getValorEstornado(),
                    liquido,
                    entity.getStatus(),
                    entity.getReferenciaDevolucaoId(),
                    entity.getMotivoEstorno(),
                    entity.getAprovadoPor(),
                    entity.getAprovadoEm(),
                    entity.getEstornadoPor(),
                    entity.getEstornadoEm(),
                    entity.getCriadoEm());
        }
    }

    public record ComissaoAuditoriaRelatorioResponse(
            Long empresaId,
            Long filialId,
            @Pattern(regexp = "\\d{4}-\\d{2}") String competenciaAnoMes,
            Long vendedorUsuarioId,
            long totalApuracoes,
            BigDecimal totalBaseCalculo,
            BigDecimal totalComissaoBruta,
            BigDecimal totalBonusMeta,
            BigDecimal totalEstornado,
            BigDecimal totalComissaoLiquida,
            List<ComissaoApuracaoResponse> itens) {
    }
}
