package com.apexgestor.logistica.transporte;

import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.ParadaStatus;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class TransporteDtos {

    private TransporteDtos() {
    }

    public record HistoricoEventoResponse(
            Long id,
            Long ordemEntregaId,
            Long cargaId,
            Long agendamentoId,
            Long vendaId,
            EtapaHistoricoLogistico etapa,
            String statusAnterior,
            String statusNovo,
            String descricao,
            Long atorUsuarioId,
            String atorNome,
            OrigemEventoLogistico origem,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal precisaoM,
            LocalDateTime capturedAtClient,
            String clientEventId,
            LocalDateTime ocorridoEm) {
    }

    public record TimelineOrdemResponse(
            Long ordemEntregaId,
            String numeroOrdem,
            OrdemEntregaStatus statusAtual,
            String clienteNome,
            String destinatarioNome,
            String destinatarioTelefone,
            String enderecoEntregaResumo,
            LocalDate dataProgramada,
            Long cargaId,
            String numeroRomaneio,
            List<HistoricoEventoResponse> eventos,
            List<ComprovanteEntregaResponse> comprovantes,
            List<QuestionarioQualidadeResponse> questionarios) {
    }

    public record MotoristaItemResumo(
            Long ordemEntregaItemId,
            Long produtoId,
            String descricaoProduto,
            String codigoBarras,
            String unidadeMedida,
            BigDecimal quantidadeProgramada,
            BigDecimal quantidadeCarregada,
            BigDecimal quantidadeEntregue,
            BigDecimal quantidadeRetornada,
            BigDecimal saldoPendente,
            boolean fragil) {
    }

    public record MotoristaParadaResponse(
            Long paradaId,
            Long ordemEntregaId,
            String numeroOrdem,
            int sequenciaEntregaFifo,
            int ordemCarregamentoLifo,
            ParadaStatus statusParada,
            OrdemEntregaStatus statusOrdem,
            Long clienteId,
            String clienteNome,
            String destinatarioNome,
            String destinatarioTelefone,
            String enderecoResumo,
            String enderecoReferencia,
            String instrucoesAcesso,
            String observacaoMotorista,
            LocalTime horarioPrevisto,
            LocalDateTime chegadaEm,
            LocalDateTime concluidaEm,
            int quantidadeVolumes,
            BigDecimal pesoTotalKg,
            List<MotoristaItemResumo> itens,
            boolean possuiPod,
            TipoEntregaPod ultimoTipoEntrega) {
    }

    public record MotoristaCargaResponse(
            Long cargaId,
            String numeroRomaneio,
            String codigoManifesto,
            CargaStatus status,
            LocalDate dataProgramada,
            LocalTime horarioPrevistoSaida,
            LocalDateTime saidaEm,
            Long veiculoId,
            String veiculoPlaca,
            String veiculoModelo,
            Long motoristaId,
            String motoristaNome,
            int totalParadas,
            int paradasConcluidas,
            int paradasPendentes,
            boolean requerConferenciaRetorno,
            List<MotoristaParadaResponse> paradas) {
    }

    public record RegistrarChegadaRequest(
            @Size(max = 500) String observacao,
            OrigemEventoLogistico origem,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal precisaoM,
            LocalDateTime capturedAtClient,
            @Size(max = 128) String clientEventId,
            @Size(max = 128) String idempotencyKey) {
    }

    public record ChegadaResponse(
            Long ordemEntregaId,
            String numeroOrdem,
            Long cargaId,
            OrdemEntregaStatus statusOrdem,
            ParadaStatus statusParada,
            LocalDateTime chegadaEm,
            Long eventoId,
            boolean replayIdempotente) {
    }

    public record UploadEvidenciaBase64Request(
            @NotNull TipoEvidenciaArquivo tipoEvidencia,
            @Size(max = 40) String referenciaTipo,
            Long referenciaId,
            @Size(max = 180) String nomeOriginal,
            @Size(max = 60) String mimeType,
            @NotBlank String conteudoBase64,
            @Min(1) @Max(3650) Integer retencaoDias) {
    }

    public record EvidenciaArquivoResponse(
            Long id,
            TipoEvidenciaArquivo tipoEvidencia,
            String referenciaTipo,
            Long referenciaId,
            String nomeOriginal,
            String mimeType,
            long tamanhoBytes,
            String sha256,
            LocalDateTime retencaoAte,
            LocalDateTime anonimizadoEm,
            LocalDateTime expurgadoEm,
            Long criadoPorUsuarioId,
            LocalDateTime criadoEm,
            String conteudoUrl) {
    }

    public record PodItemRequest(
            @NotNull Long ordemEntregaItemId,
            @NotNull @DecimalMin("0.0000") BigDecimal quantidadeEntregue,
            @DecimalMin("0.0000") BigDecimal quantidadeNaoEntregue,
            @Size(max = 255) String motivoNaoEntrega) {
    }

    public record QuestionarioQualidadeInput(
            @NotNull @Min(1) @Max(5) Integer notaGeral,
            Boolean pontualidadeOk,
            Boolean integridadeOk,
            Boolean atendimentoOk,
            @Size(max = 500) String comentario,
            @Size(max = 120) String respondidoPor) {
    }

    public record RegistrarPodRequest(
            @NotBlank @Size(max = 160) String recebedorNome,
            @Size(max = 40) String recebedorDocumento,
            LocalDateTime entregueEm,
            @Size(max = 500) String observacoes,
            Long assinaturaEvidenciaId,
            Long fotoEvidenciaId,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal precisaoM,
            LocalDateTime capturedAtClient,
            @Size(max = 128) String clientEventId,
            OrigemEventoLogistico origem,
            List<@Valid PodItemRequest> itens,
            @Valid QuestionarioQualidadeInput questionario,
            @Size(max = 128) String idempotencyKey) {
    }

    public record ComprovanteItemResponse(
            Long id,
            Long ordemEntregaItemId,
            Long produtoId,
            String descricaoProduto,
            BigDecimal quantidadeProgramada,
            BigDecimal quantidadeEntregue,
            BigDecimal quantidadeNaoEntregue,
            String motivoNaoEntrega) {
    }

    public record ComprovanteEntregaResponse(
            Long id,
            Long ordemEntregaId,
            Long cargaId,
            TipoEntregaPod tipoEntrega,
            String recebedorNome,
            String recebedorDocumento,
            LocalDateTime entregueEm,
            String observacoes,
            Long assinaturaEvidenciaId,
            Long fotoEvidenciaId,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal precisaoM,
            LocalDateTime capturedAtClient,
            String clientEventId,
            Long registradoPorUsuarioId,
            LocalDateTime anonimizadoEm,
            OrdemEntregaStatus statusOrdemAtual,
            CargaStatus statusCargaAtual,
            boolean requerConferenciaRetorno,
            List<ComprovanteItemResponse> itens,
            QuestionarioQualidadeResponse questionario) {
    }

    public record RegistrarQuestionarioRequest(
            Long comprovanteId,
            @NotNull @Min(1) @Max(5) Integer notaGeral,
            Boolean pontualidadeOk,
            Boolean integridadeOk,
            Boolean atendimentoOk,
            @Size(max = 500) String comentario,
            @Size(max = 120) String respondidoPor) {
    }

    public record QuestionarioQualidadeResponse(
            Long id,
            Long ordemEntregaId,
            Long comprovanteId,
            int notaGeral,
            boolean pontualidadeOk,
            boolean integridadeOk,
            boolean atendimentoOk,
            String comentario,
            String respondidoPor,
            LocalDateTime respondidoEm) {
    }

    public record EncerrarCargaRequest(
            @Size(max = 500) String observacao) {
    }

    public record EncerrarCargaResponse(
            Long cargaId,
            String numeroRomaneio,
            CargaStatus status,
            LocalDateTime encerradaEm,
            int totalParadas,
            int paradasEntregues,
            String observacao) {
    }
}
