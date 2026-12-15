package com.apexgestor.logistica.separacao;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class LogisticaSeparacaoDtos {

    private LogisticaSeparacaoDtos() {
    }

    public record CriarSeparacaoRequest(
            @NotEmpty List<@NotNull Long> agendamentoIds,
            TipoLoteSeparacao tipoLote,
            Long separadorUsuarioId,
            @Min(1) Integer prioridade,
            Boolean aguardarLiberacao,
            @Size(max = 500) String observacoes,
            @Size(max = 128) String idempotencyKey) {
    }

    public record SepararItemRequest(
            @NotNull @DecimalMin("0.0000") BigDecimal quantidadeSeparada,
            @Size(max = 64) String codigoBarrasLido,
            @Size(max = 60) String loteProduto,
            LocalDate validadeProduto,
            @Size(max = 80) String numeroSerie,
            Long depositoEnderecoId,
            @Size(max = 255) String motivoDivergencia,
            EncaminhamentoDivergencia encaminhamento,
            @Size(max = 255) String observacoes) {
    }

    public record BiparSeparacaoRequest(
            @NotBlank @Size(max = 64) String codigoBarras,
            @DecimalMin("0.0001") BigDecimal quantidadeLida,
            Long depositoEnderecoId,
            @Size(max = 60) String loteProduto,
            LocalDate validadeProduto,
            @Size(max = 80) String numeroSerie,
            @Size(max = 255) String observacoes) {
    }

    public record FinalizarSeparacaoRequest(
            @Size(max = 500) String observacoes) {
    }

    public record CancelarSeparacaoRequest(
            @NotBlank @Size(max = 255) String motivo,
            Boolean cancelarAgendamento) {
    }

    public record EntregarBalcaoRequest(
            @NotBlank @Size(max = 40) String codigoRetirada,
            @NotBlank @Size(max = 120) String recebedorNome,
            @Size(max = 40) String recebedorDocumento,
            @Size(max = 255) String observacoes,
            @Size(max = 128) String idempotencyKey) {
    }

    public record IniciarConferenciaRequest(
            @Min(0) Integer volumesEsperados,
            @Size(max = 500) String observacoes,
            @Size(max = 128) String idempotencyKey) {
    }

    public record RegistrarConferenciaItemRequest(
            Long separacaoItemId,
            @Size(max = 64) String codigoBarrasLido,
            @NotNull @DecimalMin("0.0000") BigDecimal quantidadeConferida,
            @Size(max = 255) String motivoDivergencia,
            EncaminhamentoDivergencia encaminhamento,
            Boolean danificado) {
    }

    public record RegistrarConferenciaRequest(
            @Min(0) Integer volumesConferidos,
            @Size(max = 500) String observacoes,
            @NotEmpty @Valid List<RegistrarConferenciaItemRequest> itens) {
    }

    public record AprovarDivergenciaRequest(
            EncaminhamentoDivergencia encaminhamento,
            @NotBlank @Size(max = 255) String justificativa) {
    }

    public record SeparacaoRateioResponse(
            Long id,
            Long agendamentoId,
            Long agendamentoItemId,
            String codigoAgendamento,
            Long vendaId,
            String numeroVenda,
            String clienteNome,
            BigDecimal quantidadeRateada,
            BigDecimal quantidadeSeparadaRateada,
            BigDecimal quantidadeFaltanteRateada,
            BigDecimal quantidadeConferidaRateada) {
    }

    public record SeparacaoItemResponse(
            Long id,
            Long loteId,
            Long agendamentoItemId,
            Long produtoId,
            String codigoInterno,
            String codigoBarras,
            String descricaoProduto,
            String unidadeMedida,
            Long depositoEnderecoId,
            String localizacaoCodigo,
            int ordemPicking,
            String loteProduto,
            LocalDate validadeProduto,
            String numeroSerie,
            String codigoBarrasLido,
            BigDecimal quantidadeSolicitada,
            BigDecimal quantidadeSeparada,
            BigDecimal quantidadeFaltante,
            BigDecimal quantidadeConferida,
            boolean fragil,
            String cuidadosEspeciais,
            String motivoDivergencia,
            EncaminhamentoDivergencia encaminhamento,
            String separadoPor,
            LocalDateTime separadoEm,
            String observacoes,
            SeparacaoItemStatus status,
            List<SeparacaoRateioResponse> rateios) {
    }

    public record DivergenciaSeparacaoResponse(
            Long id,
            Long loteId,
            Long separacaoItemId,
            Long conferenciaId,
            Long produtoId,
            String descricaoProduto,
            String tipoDivergencia,
            BigDecimal quantidadeEsperada,
            BigDecimal quantidadeEncontrada,
            BigDecimal quantidadeDiferenca,
            DivergenciaResolucaoStatus statusResolucao,
            EncaminhamentoDivergencia encaminhamento,
            String motivo,
            String justificativaResolucao,
            String codigoBarrasLido,
            String resolvidoPor,
            LocalDateTime resolvidoEm,
            String criadoPor,
            LocalDateTime criadoEm) {
    }

    public record ConferenciaResponse(
            Long id,
            Long loteId,
            String codigoLote,
            Long conferenteUsuarioId,
            String conferenteNome,
            boolean conferenciaCega,
            ConferenciaStatus status,
            Integer volumesEsperados,
            Integer volumesConferidos,
            String observacoes,
            LocalDateTime iniciadoEm,
            LocalDateTime concluidoEm,
            String criadoPor,
            LocalDateTime criadoEm,
            List<SeparacaoItemResponse> itens,
            List<DivergenciaSeparacaoResponse> divergencias) {
    }

    public record SeparacaoLoteResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String codigoLote,
            TipoLoteSeparacao tipoLote,
            String modalidadeCanal,
            Long agendamentoId,
            Long separadorUsuarioId,
            String separadorNome,
            SeparacaoStatus status,
            int prioridade,
            LocalDateTime slaLimiteEm,
            LocalDateTime iniciadoEm,
            LocalDateTime concluidoEm,
            String observacoes,
            LocalDateTime retiradaEntregueEm,
            String retiradaRecebedorNome,
            String retiradaRecebedorDoc,
            String retiradaObservacoes,
            LocalDateTime canceladoEm,
            String motivoCancelamento,
            String criadoPor,
            LocalDateTime criadoEm,
            LocalDateTime atualizadoEm,
            int totalItens,
            long totalDivergenciasAbertas,
            String codigoRetirada,
            List<SeparacaoItemResponse> itens,
            ConferenciaResponse conferenciaAtual,
            List<DivergenciaSeparacaoResponse> divergencias) {
    }

    public record SeparacaoFilaResumoResponse(
            SeparacaoStatus status,
            long total,
            long expressasRetirada,
            long entregasDomicilio) {
    }
}
