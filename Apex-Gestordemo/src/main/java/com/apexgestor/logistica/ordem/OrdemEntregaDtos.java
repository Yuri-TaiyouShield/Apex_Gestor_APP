package com.apexgestor.logistica.ordem;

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
import java.util.List;

public final class OrdemEntregaDtos {

    private OrdemEntregaDtos() {
    }

    public record CriarOrdemItemRequest(
            Long vendaId,
            Long agendamentoItemId,
            @NotNull Long produtoId,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidadeProgramada,
            @Size(max = 60) String loteProduto,
            @Size(max = 80) String numeroSerie,
            LocalDate validadeProduto) {
    }

    public record CriarVolumeRequest(
            @DecimalMin("0.0000") BigDecimal pesoKg,
            @DecimalMin("0.000000") BigDecimal volumeM3,
            @Size(max = 200) String descricao) {
    }

    public record CriarOrdemEntregaRequest(
            Long vendaId,
            List<Long> vendaIds,
            Long agendamentoId,
            List<Long> agendamentoIds,
            Long separacaoLoteId,
            Long enderecoEntregaId,
            Long regiaoId,
            Long rotaId,
            Long janelaId,
            LocalDate dataProgramada,
            @Size(max = 120) String destinatarioNome,
            @Size(max = 24) String destinatarioTelefone,
            @Size(max = 500) String enderecoEntregaResumo,
            @Size(max = 160) String enderecoReferencia,
            @Size(max = 255) String enderecoInstrucoesAcesso,
            @Size(max = 255) String transporteResumo,
            @Min(1) @Max(500) Integer quantidadeVolumes,
            @Size(max = 500) String observacaoMotorista,
            @Size(max = 500) String instrucoesManuseio,
            @Size(max = 500) String observacoesInternas,
            @Valid List<CriarOrdemItemRequest> itens,
            @Valid List<CriarVolumeRequest> volumes,
            String idempotencyKey) {
    }

    public record GerarVolumesRequest(
            @NotNull @Min(1) @Max(500) Integer quantidadeVolumes,
            @Size(max = 200) String descricaoPadrao) {
    }

    public record VincularDocumentoRequest(
            @NotNull TipoDocumentoOrdem tipoDocumento,
            Long referenciaId,
            @NotBlank @Size(max = 64) String numeroDocumento,
            @Size(max = 64) String chaveAcesso,
            @Size(max = 255) String observacao) {
    }

    public record ReagendarDestinoOrdemRequest(
            LocalDate novaDataProgramada,
            Long novaJanelaId,
            Long novoEnderecoEntregaId,
            @Size(max = 500) String novoEnderecoResumo,
            @Size(max = 160) String novaReferencia,
            @Size(max = 255) String novasInstrucoesAcesso,
            @Size(max = 120) String novoDestinatarioNome,
            @Size(max = 24) String novoDestinatarioTelefone,
            @Size(max = 500) String observacaoMotorista,
            @NotBlank @Size(min = 5, max = 300) String motivo) {
    }

    public record CancelarOrdemEntregaRequest(
            @NotBlank @Size(min = 5, max = 300) String motivo) {
    }

    public record OrdemEntregaItemResponse(
            Long id,
            Long vendaId,
            String numeroVenda,
            Long agendamentoId,
            Long agendamentoItemId,
            Long produtoId,
            String descricaoProduto,
            String codigoBarras,
            String unidadeMedida,
            BigDecimal quantidadeProgramada,
            BigDecimal quantidadeCarregada,
            BigDecimal quantidadeEntregue,
            BigDecimal quantidadeRetornada,
            BigDecimal pesoBrutoKg,
            BigDecimal volumeM3,
            String loteProduto,
            String numeroSerie,
            LocalDate validadeProduto,
            boolean fragil) {
    }

    public record OrdemVolumeResponse(
            Long id,
            String codigoVolume,
            String etiquetaCodigo,
            int numeroSequencia,
            int totalVolumes,
            BigDecimal pesoKg,
            BigDecimal volumeM3,
            String descricao,
            boolean carregado,
            LocalDateTime carregadoEm) {
    }

    public record OrdemDocumentoResponse(
            Long id,
            TipoDocumentoOrdem tipoDocumento,
            Long referenciaId,
            String numeroDocumento,
            String chaveAcesso,
            String observacao,
            LocalDateTime criadoEm) {
    }

    public record ImpactoAlteracaoOrdemResponse(
            boolean emCargaAtiva,
            Long cargaId,
            String numeroRomaneio,
            boolean emTransito,
            boolean requerReplanejamentoCarga,
            String mensagemImpacto) {
    }

    public record OrdemEntregaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String numeroOrdem,
            String qrToken,
            Long vendaId,
            List<Long> vendaIds,
            Long agendamentoId,
            Long separacaoLoteId,
            Long clienteId,
            String clienteNome,
            String clienteDocumento,
            Long enderecoEntregaId,
            Long regiaoId,
            Long rotaId,
            Long janelaId,
            String janelaNome,
            OrdemEntregaStatus status,
            String destinatarioNome,
            String destinatarioTelefone,
            String enderecoEntregaResumo,
            String enderecoReferencia,
            String enderecoInstrucoesAcesso,
            String transporteResumo,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3,
            int quantidadeVolumes,
            BigDecimal valorFrete,
            LocalDate dataProgramada,
            String observacaoMotorista,
            String instrucoesManuseio,
            String observacoesInternas,
            int reimpressoesCount,
            LocalDateTime emitidaEm,
            Long emitidaPorUsuarioId,
            String emitidaPor,
            Long version,
            List<OrdemEntregaItemResponse> itens,
            List<OrdemVolumeResponse> volumes,
            List<OrdemDocumentoResponse> documentos,
            ImpactoAlteracaoOrdemResponse impactoAlteracao) {
    }
}
