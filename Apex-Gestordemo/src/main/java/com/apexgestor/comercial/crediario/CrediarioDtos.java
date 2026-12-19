package com.apexgestor.comercial.crediario;

import jakarta.validation.constraints.DecimalMax;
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

public final class CrediarioDtos {

    private CrediarioDtos() {
    }

    public record DefinirLimiteRequest(
            @NotNull Long clienteId,
            @NotNull @DecimalMin("0.00") BigDecimal limiteCredito) {
    }

    public record BloquearCrediarioRequest(
            @NotNull Boolean bloqueado,
            @NotBlank @Size(max = 255) String motivo) {
    }

    public record ConsultarBureauRequest(
            @NotNull Long clienteId,
            @Size(max = 18) String documentoCpfCnpj,
            @DecimalMin("0.00") BigDecimal valorPretendido,
            @Size(max = 120) String baseLegalLgpd,
            @Size(max = 40) String provedor) {
    }

    public record CriarCrediarioContratoRequest(
            @NotNull Long clienteId,
            Long vendaId,
            @NotNull @DecimalMin("0.01") BigDecimal valorPrincipal,
            @DecimalMin("0.00") BigDecimal valorEntrada,
            @NotNull @Min(1) @Max(60) Integer quantidadeParcelas,
            @DecimalMin("0.00") @DecimalMax("25.00") BigDecimal taxaJurosMensalPct,
            @DecimalMin("0.00") @DecimalMax("1.00") BigDecimal jurosMoraMensalPct,
            @DecimalMin("0.00") @DecimalMax("2.00") BigDecimal multaAtrasoPct,
            LocalDate primeiroVencimento,
            Boolean consultarBureau,
            @Size(max = 18) String documentoCpfCnpj,
            @Size(max = 120) String baseLegalLgpd,
            @Size(max = 40) String provedorBureau,
            @Size(max = 500) String observacao,
            @Size(max = 128) String idempotencyKey) {
    }

    public record BaixarParcelaRequest(
            @NotNull @DecimalMin("0.01") BigDecimal valorPago,
            @DecimalMin("0.00") BigDecimal valorDesconto,
            LocalDate dataPagamento,
            @Size(max = 40) String formaPagamento) {
    }

    public record RenegociarCrediarioRequest(
            @DecimalMin("0.00") BigDecimal valorEntrada,
            @NotNull @Min(1) @Max(60) Integer novasParcelas,
            @DecimalMin("0.00") @DecimalMax("25.00") BigDecimal taxaJurosMensalPct,
            @DecimalMin("0.00") @DecimalMax("1.00") BigDecimal jurosMoraMensalPct,
            @DecimalMin("0.00") @DecimalMax("2.00") BigDecimal multaAtrasoPct,
            LocalDate primeiroVencimento,
            @Size(max = 500) String observacao,
            @Size(max = 128) String idempotencyKey) {
    }

    public record LimiteClienteResponse(
            Long clienteId,
            BigDecimal limiteCredito,
            BigDecimal saldoDevedorUtilizado,
            BigDecimal saldoDisponivel,
            boolean bloqueado,
            String motivoBloqueio,
            Integer ultimaAnaliseScore,
            String ultimaAnaliseStatus,
            String ultimaAnaliseProvedor,
            String baseLegalLgpd,
            LocalDateTime ultimaAnaliseEm,
            LocalDateTime atualizadoEm) {

        public static LimiteClienteResponse from(CrediarioLimiteCliente entity) {
            BigDecimal disponivel = entity.getLimiteCredito().subtract(entity.getSaldoDevedorUtilizado());
            if (disponivel.signum() < 0) {
                disponivel = BigDecimal.ZERO;
            }
            return new LimiteClienteResponse(
                    entity.getClienteId(),
                    entity.getLimiteCredito(),
                    entity.getSaldoDevedorUtilizado(),
                    disponivel,
                    entity.isBloqueado(),
                    entity.getMotivoBloqueio(),
                    entity.getUltimaAnaliseScore(),
                    entity.getUltimaAnaliseStatus(),
                    entity.getUltimaAnaliseProvedor(),
                    entity.getBaseLegalLgpd(),
                    entity.getUltimaAnaliseEm(),
                    entity.getAtualizadoEm());
        }
    }

    public record CrediarioParcelaResponse(
            Long id,
            Long contratoId,
            Integer numeroParcela,
            Integer totalParcelas,
            LocalDate dataVencimento,
            BigDecimal valorOriginal,
            BigDecimal valorJurosMoraCobrado,
            BigDecimal valorMultaCobrada,
            BigDecimal valorDesconto,
            BigDecimal valorPago,
            BigDecimal saldoDevedor,
            CrediarioParcelaStatus status,
            LocalDate dataPagamento,
            String formaPagamento,
            Long renegociacaoRefId) {

        public static CrediarioParcelaResponse from(CrediarioParcela entity) {
            return new CrediarioParcelaResponse(
                    entity.getIdCrediarioParcela(),
                    entity.getContratoId(),
                    entity.getNumeroParcela(),
                    entity.getTotalParcelas(),
                    entity.getDataVencimento(),
                    entity.getValorOriginal(),
                    entity.getValorJurosMoraCobrado(),
                    entity.getValorMultaCobrada(),
                    entity.getValorDesconto(),
                    entity.getValorPago(),
                    entity.getSaldoDevedor(),
                    entity.getStatus(),
                    entity.getDataPagamento(),
                    entity.getFormaPagamento(),
                    entity.getRenegociacaoRefId());
        }
    }

    public record CrediarioContratoResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long clienteId,
            Long vendaId,
            String numeroContrato,
            BigDecimal limiteCredito,
            AnaliseCreditoStatus analiseCredito,
            Integer analiseScore,
            String provedorConsulta,
            String baseLegalLgpd,
            BigDecimal valorPrincipal,
            BigDecimal valorEntrada,
            BigDecimal valorFinanciado,
            Integer quantidadeParcelas,
            BigDecimal taxaJurosMensalPct,
            BigDecimal jurosMora,
            BigDecimal multaAtraso,
            BigDecimal valorTotalContrato,
            CrediarioContratoStatus status,
            Long renegociacaoRefId,
            LocalDateTime criadoEm,
            List<CrediarioParcelaResponse> parcelas) {

        public static CrediarioContratoResponse from(CrediarioContrato entity, List<CrediarioParcela> parcelas) {
            List<CrediarioParcelaResponse> list = parcelas == null
                    ? List.of()
                    : parcelas.stream().map(CrediarioParcelaResponse::from).toList();
            return new CrediarioContratoResponse(
                    entity.getIdCrediarioContrato(),
                    entity.getEmpresaId(),
                    entity.getFilialId(),
                    entity.getClienteId(),
                    entity.getVendaId(),
                    entity.getNumeroContrato(),
                    entity.getLimiteCredito(),
                    entity.getAnaliseCredito(),
                    entity.getAnaliseScore(),
                    entity.getProvedorConsulta(),
                    entity.getBaseLegalLgpd(),
                    entity.getValorPrincipal(),
                    entity.getValorEntrada(),
                    entity.getValorFinanciado(),
                    entity.getQuantidadeParcelas(),
                    entity.getTaxaJurosMensalPct(),
                    entity.getJurosMora(),
                    entity.getMultaAtraso(),
                    entity.getValorTotalContrato(),
                    entity.getStatus(),
                    entity.getRenegociacaoRefId(),
                    entity.getCriadoEm(),
                    list);
        }
    }

    public record ParcelaInadimplenteItem(
            Long parcelaId,
            Long contratoId,
            Long clienteId,
            Integer numeroParcela,
            LocalDate dataVencimento,
            long diasAtraso,
            String faixaAging,
            BigDecimal saldoPrincipal,
            BigDecimal multaCalculada,
            BigDecimal jurosMoraCalculado,
            BigDecimal valorAtualizado) {
    }

    public record InadimplenciaRelatorioResponse(
            Long empresaId,
            Long filialId,
            LocalDate dataReferencia,
            long totalParcelasEmAtraso,
            long clientesInadimplentes,
            BigDecimal totalPrincipalAberto,
            BigDecimal totalEncargosCalculados,
            BigDecimal totalAtualizadoDevido,
            List<ParcelaInadimplenteItem> itens) {
    }
}
