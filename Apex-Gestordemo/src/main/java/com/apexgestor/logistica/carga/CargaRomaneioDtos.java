package com.apexgestor.logistica.carga;

import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class CargaRomaneioDtos {

    private CargaRomaneioDtos() {
    }

    public record CriarCargaRequest(
            @NotNull LocalDate dataProgramada,
            LocalTime horarioPrevistoSaida,
            Long veiculoId,
            Long motoristaId,
            Long rotaId,
            Long regiaoId,
            List<Long> ajudanteIds,
            List<Long> ordemEntregaIds,
            Integer capacidadeVolumesMax,
            Boolean autorizarSobrecarga,
            @Size(max = 500) String sobrecargaJustificativa,
            @Size(max = 500) String observacoes,
            String idempotencyKey) {
    }

    public record AtualizarCargaRequest(
            LocalDate dataProgramada,
            LocalTime horarioPrevistoSaida,
            Long veiculoId,
            Long motoristaId,
            Long rotaId,
            Long regiaoId,
            List<Long> ajudanteIds,
            Integer capacidadeVolumesMax,
            Boolean autorizarSobrecarga,
            @Size(max = 500) String sobrecargaJustificativa,
            @Size(max = 500) String observacoes) {
    }

    public record AdicionarOrdensCargaRequest(
            @NotEmpty List<@NotNull Long> ordemEntregaIds,
            Boolean autorizarSobrecarga,
            @Size(max = 500) String sobrecargaJustificativa) {
    }

    public record ParadaOrdemInput(
            @NotNull Long ordemEntregaId,
            LocalTime horarioPrevisto,
            Integer prioridade) {
    }

    public record ReordenarParadasRequest(
            @NotEmpty List<@Valid ParadaOrdemInput> paradas) {
    }

    public record CancelarCargaRequest(
            @NotNull @Size(min = 5, max = 300) String motivo) {
    }

    public record RegistrarCarregamentoRequest(
            Long ordemEntregaId,
            Long volumeId,
            Long produtoId,
            @Size(max = 80) String codigoBarrasLido,
            @DecimalMin("0.0001") BigDecimal quantidadeCarregada,
            Boolean carregarOrdemCompleta,
            @Size(max = 255) String divergencia,
            @Size(max = 255) String observacao,
            String idempotencyKey) {
    }

    public record FinalizarCarregamentoRequest(
            Boolean confirmarPendentes,
            @Size(max = 255) String observacao) {
    }

    public record AutorizarSaidaRequest(
            @Size(max = 255) String observacao,
            String idempotencyKey) {
    }

    public record CargaAjudanteResponse(
            Long id,
            Long ajudanteId,
            String nome,
            String telefone) {
    }

    public record CargaParadaResponse(
            Long id,
            Long ordemEntregaId,
            String numeroOrdem,
            OrdemEntregaStatus statusOrdem,
            int sequenciaEntregaFifo,
            int ordemCarregamentoLifo,
            Long clienteId,
            String clienteNome,
            String enderecoResumo,
            LocalTime horarioPrevisto,
            int prioridade,
            ParadaStatus statusParada,
            boolean carregada,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3,
            int quantidadeVolumes,
            List<Long> vendaIds,
            LocalDateTime chegadaEm,
            LocalDateTime concluidaEm) {
    }

    public record CarregamentoRegistroResponse(
            Long id,
            Long ordemEntregaId,
            Long volumeId,
            Long produtoId,
            String codigoBarrasLido,
            BigDecimal quantidadeCarregada,
            String divergencia,
            String observacao,
            Long operadorUsuarioId,
            LocalDateTime iniciadoEm,
            LocalDateTime concluidoEm,
            String idempotencyKey) {
    }

    public record CapacidadeResumoResponse(
            BigDecimal pesoTotalKg,
            BigDecimal capacidadePesoUtilKg,
            BigDecimal ocupacaoPesoPct,
            BigDecimal volumeTotalM3,
            BigDecimal capacidadeVolumeM3,
            BigDecimal ocupacaoVolumePct,
            int volumesTotais,
            int capacidadeVolumesMax,
            boolean sobrecargaDetectada,
            boolean sobrecargaAutorizada,
            String sobrecargaJustificativa,
            Long sobrecargaAutorizadaPorUsuarioId) {
    }

    public record CargaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String numeroRomaneio,
            String codigoManifesto,
            CargaStatus status,
            Long veiculoId,
            String veiculoPlaca,
            String veiculoModelo,
            Long motoristaId,
            String motoristaNome,
            String motoristaCnh,
            Long rotaId,
            String rotaNome,
            Long regiaoId,
            String regiaoNome,
            LocalDate dataProgramada,
            LocalTime horarioPrevistoSaida,
            CapacidadeResumoResponse capacidade,
            int reimpressoesCount,
            LocalDateTime saidaEm,
            Long saidaAutorizadaPorUsuarioId,
            LocalDateTime encerradaEm,
            String observacoes,
            String criadoPor,
            LocalDateTime criadoEm,
            Long version,
            List<CargaAjudanteResponse> ajudantes,
            List<CargaParadaResponse> paradas,
            List<CarregamentoRegistroResponse> registrosCarregamento) {
    }

    public record ChecklistItemResponse(
            int codigo,
            String chave,
            String descricao,
            boolean aprovado,
            String detalhe) {
    }

    public record ChecklistSaidaResponse(
            Long cargaId,
            String numeroRomaneio,
            CargaStatus statusCarga,
            boolean aptoParaSaida,
            List<ChecklistItemResponse> itens) {
    }

    public record RomaneioClienteItemResponse(
            Long produtoId,
            String descricaoProduto,
            String unidadeMedida,
            BigDecimal quantidadeTotal,
            List<Long> vendaIds,
            List<String> numerosVenda,
            boolean fragil) {
    }

    public record RomaneioClienteGrupoResponse(
            Long clienteId,
            String clienteNome,
            String enderecoResumo,
            int primeiraSequenciaFifo,
            List<Long> ordemEntregaIds,
            List<String> numerosOrdem,
            List<Long> vendaIds,
            List<String> numerosVenda,
            List<String> documentosFiscais,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3,
            int volumesTotais,
            List<RomaneioClienteItemResponse> itensConsolidados) {
    }

    public record RomaneioConsolidadoClientesResponse(
            Long cargaId,
            String numeroRomaneio,
            String codigoManifesto,
            LocalDate dataProgramada,
            String veiculoPlaca,
            String motoristaNome,
            int totalClientes,
            int totalOrdens,
            int totalPedidos,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3,
            int volumesTotais,
            List<RomaneioClienteGrupoResponse> clientes) {
    }
}
