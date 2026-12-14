package com.apexgestor.logistica.relatorio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class LogisticaRelatorioDtos {

    private LogisticaRelatorioDtos() {
    }

    // --- Projecoes para LogisticaAnaliticoRepository ---

    public record ChaveContagemResumo(String chave, long quantidade) {
    }

    public record IdContagemResumo(Long id, long quantidade) {
    }

    public record DataContagemResumo(LocalDate data, long quantidade) {
    }

    public record ContagemTotalResumo(long total) {
    }

    public record CargaOcupacaoResumo(
            Long cargaId,
            Long veiculoId,
            Long motoristaId,
            Long regiaoId,
            LocalDate dataProgramada,
            BigDecimal pesoTotalKg,
            BigDecimal capacidadePesoUtilKg,
            BigDecimal volumeTotalM3,
            BigDecimal capacidadeVolumeM3,
            LocalDateTime saidaEm,
            LocalDateTime encerradaEm) {
    }

    // --- Dashboard Operacional (15 contadores + series + percentuais + tempos medios) ---

    public record ContadoresDashboardDto(
            long hoje,
            long proximosDias,
            long atrasadas,
            long aguardandoSeparacao,
            long emSeparacao,
            long aguardandoConferencia,
            long aguardandoCarregamento,
            long prontasExpedicao,
            long emTransito,
            long concluidas,
            long parciais,
            long comOcorrencia,
            long canceladas,
            long pedidosSemAgendamento,
            long prioritarias) {
    }

    public record SeriePontoDto(String chave, String label, long valor) {
    }

    public record SeriesDashboardDto(
            List<SeriePontoDto> porDia,
            List<SeriePontoDto> porPeriodo,
            List<SeriePontoDto> porFilial,
            List<SeriePontoDto> porMotorista,
            List<SeriePontoDto> porVeiculo,
            List<SeriePontoDto> porRegiao) {
    }

    public record PercentuaisDashboardDto(
            BigDecimal concluidas,
            BigDecimal atrasadas,
            BigDecimal integrais,
            BigDecimal parciais) {
    }

    public record TemposMediosDashboardDto(
            BigDecimal vendaEntregaMin,
            BigDecimal separacaoMin,
            BigDecimal carregamentoMin) {
    }

    public record DashboardLogisticaResponse(
            LocalDate dataInicio,
            LocalDate dataFim,
            ContadoresDashboardDto contadores,
            SeriesDashboardDto series,
            PercentuaisDashboardDto percentuais,
            TemposMediosDashboardDto temposMedios) {
    }

    // --- Indicadores Gerenciais (OTIF, Fill Rate, Lead Time, Ocupacao, Produtividade) ---

    public record ProdutividadeFuncionarioDto(
            Long usuarioId,
            String nome,
            long lotesConcluidos,
            long linhasSeparadas,
            BigDecimal unidadesSeparadas,
            BigDecimal horasTrabalhadas,
            BigDecimal linhasPorHora,
            BigDecimal unidadesPorHora,
            BigDecimal acuracidadePercent) {
    }

    public record IndicadoresLogisticaResponse(
            LocalDate dataInicio,
            LocalDate dataFim,
            BigDecimal otifPercent,
            BigDecimal onTimePercent,
            BigDecimal inFullPercent,
            BigDecimal orderFillRatePercent,
            BigDecimal lineFillRatePercent,
            BigDecimal unitFillRatePercent,
            BigDecimal leadTimeMediaHoras,
            BigDecimal leadTimeP50Horas,
            BigDecimal leadTimeP90Horas,
            BigDecimal tempoFilaLiberacaoMin,
            BigDecimal tempoPickingPackingMin,
            BigDecimal tempoDocaEsperaMin,
            BigDecimal tempoTransitoMin,
            BigDecimal taxaParciaisPercent,
            BigDecimal taxaInsucessoPercent,
            BigDecimal ocupacaoPesoMediaPercent,
            BigDecimal ocupacaoVolumeMediaPercent,
            BigDecimal ocupacaoEfetivaMediaPercent,
            BigDecimal custoLogisticoMedioPorEntrega,
            List<ProdutividadeFuncionarioDto> produtividadePorFuncionario,
            long totalEntregasConsideradas,
            long totalCanceladasExcluidasDenominador) {
    }

    // --- 20 Relatorios Logisticos ---

    public record CatalogoRelatorioItemDto(
            TipoRelatorioLogistico tipo,
            String titulo,
            String descricao) {
    }

    public record FiltroRelatorioLogistico(
            LocalDate dataInicio,
            LocalDate dataFim,
            Long clienteId,
            Long motoristaId,
            Long veiculoId,
            Long regiaoId,
            String status) {
    }

    public record ColunaRelatorioDto(String chave, String titulo) {
    }

    public record RelatorioLogisticoResponse(
            TipoRelatorioLogistico tipo,
            String titulo,
            String descricao,
            LocalDate dataInicio,
            LocalDate dataFim,
            LocalDateTime geradoEm,
            long totalRegistros,
            Map<String, Object> resumo,
            List<ColunaRelatorioDto> colunas,
            List<Map<String, Object>> linhas) {
    }
}
