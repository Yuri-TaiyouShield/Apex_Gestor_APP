package com.apexgestor.logistica.ocorrencia;

import com.apexgestor.logistica.carga.CargaStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class OcorrenciaRetornoDtos {

    private OcorrenciaRetornoDtos() {
    }

    public record OcorrenciaItemInput(
            Long ordemEntregaItemId,
            @NotNull Long produtoId,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidade,
            @Size(max = 255) String observacao) {
    }

    public record CriarOcorrenciaRequest(
            Long ordemEntregaId,
            Long cargaId,
            Long vendaId,
            Long motivoId,
            @Size(max = 40) String tipoCodigo,
            @NotBlank @Size(max = 500) String descricao,
            @NotNull EncaminhamentoOcorrencia encaminhamento,
            Long evidenciaId,
            LocalDateTime ocorridoEm,
            LocalDate novaDataReagendamento,
            Long novaJanelaId,
            @Valid List<OcorrenciaItemInput> itens,
            @Size(max = 128) String idempotencyKey) {
    }

    public record TratarOcorrenciaRequest(
            @NotNull StatusOcorrenciaLogistica novoStatus,
            EncaminhamentoOcorrencia encaminhamento,
            @NotBlank @Size(max = 500) String resolucaoObservacao,
            LocalDate novaDataReagendamento,
            Long novaJanelaId,
            Boolean abrirRetornoAutomatico) {
    }

    public record OcorrenciaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long ordemEntregaId,
            String numeroOrdem,
            Long cargaId,
            String numeroRomaneio,
            Long vendaId,
            Long motivoId,
            String motivoCodigo,
            String motivoDescricao,
            String tipoCodigo,
            String descricao,
            EncaminhamentoOcorrencia encaminhamento,
            StatusOcorrenciaLogistica status,
            Long evidenciaId,
            Long responsavelUsuarioId,
            LocalDateTime ocorridoEm,
            LocalDateTime resolvidoEm,
            String resolucaoObservacao,
            List<OcorrenciaItemInput> itens,
            Long retornoGeradoId,
            Long version,
            LocalDateTime criadoEm) {
    }

    public record RetornoItemInput(
            Long ordemEntregaItemId,
            @NotNull Long produtoId,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidadeRetornada,
            @Size(max = 500) String observacao) {
    }

    public record AbrirRetornoRequest(
            @NotNull Long cargaId,
            Long ordemEntregaId,
            Long ocorrenciaId,
            @Size(max = 500) String observacoes,
            @Valid List<RetornoItemInput> itens,
            @Size(max = 128) String idempotencyKey) {
    }

    public record ConferirRetornoItemInput(
            @NotNull Long retornoItemId,
            @NotNull CondicaoFisicaRetorno condicaoFisica,
            @NotNull AcaoDestinoRetorno acaoDestino,
            @Size(max = 500) String observacao) {
    }

    public record ConferirRetornoRequest(
            @NotEmpty @Valid List<ConferirRetornoItemInput> itens,
            LocalDate novaDataReagendamento,
            @Size(max = 500) String observacoes,
            Boolean encerrarCargaSeConcluido,
            @Size(max = 128) String idempotencyKey) {
    }

    public record RetornoItemResponse(
            Long id,
            Long ordemEntregaItemId,
            Long produtoId,
            String descricaoProduto,
            BigDecimal quantidadeRetornada,
            CondicaoFisicaRetorno condicaoFisica,
            AcaoDestinoRetorno acaoDestino,
            Long estoqueMovimentacaoId,
            Long devolucaoAutorizadaPorUsuarioId,
            boolean pendenciaFinanceiraIndicada,
            String observacao) {
    }

    public record RetornoMercadoriaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long cargaId,
            String numeroRomaneio,
            CargaStatus statusCarga,
            Long ordemEntregaId,
            String numeroOrdem,
            Long ocorrenciaId,
            StatusRetornoMercadoria status,
            Long conferenteUsuarioId,
            LocalDateTime conferidoEm,
            String observacoes,
            boolean cargaEncerrada,
            boolean pendenciaFinanceiraIndicada,
            List<RetornoItemResponse> itens,
            Long version,
            LocalDateTime criadoEm) {
    }
}
