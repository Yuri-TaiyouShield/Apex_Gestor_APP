package com.apexgestor.logistica.config;

import Model.ModalidadeEntrega;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class LogisticaConfigDtos {

    private LogisticaConfigDtos() {
    }

    public record ParametroFilialRequest(
            String politicaEstoque,
            Boolean reservarPreCaixa,
            Boolean exigirConferenciaCega,
            Boolean bloquearSobrecargaVeiculo,
            @DecimalMin("0.00") @DecimalMax("50.00") BigDecimal toleranciaSobrecargaPct,
            Boolean permitirAgendamentoParcial,
            @Min(0) Integer prazoMinimoHorasAgendamento,
            @Min(1) Integer prazoValidadeRetiradaDias,
            @Min(5) Integer slaSeparacaoMinutos,
            @Min(5) Integer slaExpedicaoMinutos,
            @DecimalMin("0.0000") BigDecimal pesoLimiteRetiradaImediataKg,
            @DecimalMin("0.000000") BigDecimal volumeLimiteRetiradaImediataM3,
            Boolean exigirSodSeparacaoConferencia) {

        public ParametroFilialRequest(
                String politicaEstoque,
                Boolean reservarPreCaixa,
                Boolean exigirConferenciaCega,
                Boolean bloquearSobrecargaVeiculo,
                BigDecimal toleranciaSobrecargaPct,
                Boolean permitirAgendamentoParcial,
                Integer prazoMinimoHorasAgendamento,
                Integer prazoValidadeRetiradaDias,
                Integer slaSeparacaoMinutos,
                Integer slaExpedicaoMinutos,
                BigDecimal pesoLimiteRetiradaImediataKg,
                BigDecimal volumeLimiteRetiradaImediataM3) {
            this(politicaEstoque, reservarPreCaixa, exigirConferenciaCega, bloquearSobrecargaVeiculo,
                    toleranciaSobrecargaPct, permitirAgendamentoParcial, prazoMinimoHorasAgendamento,
                    prazoValidadeRetiradaDias, slaSeparacaoMinutos, slaExpedicaoMinutos,
                    pesoLimiteRetiradaImediataKg, volumeLimiteRetiradaImediataM3, null);
        }
    }

    public record ParametroFilialResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String politicaEstoque,
            boolean reservarPreCaixa,
            boolean exigirConferenciaCega,
            boolean bloquearSobrecargaVeiculo,
            BigDecimal toleranciaSobrecargaPct,
            boolean permitirAgendamentoParcial,
            int prazoMinimoHorasAgendamento,
            int prazoValidadeRetiradaDias,
            int slaSeparacaoMinutos,
            int slaExpedicaoMinutos,
            BigDecimal pesoLimiteRetiradaImediataKg,
            BigDecimal volumeLimiteRetiradaImediataM3,
            LocalDateTime criadoEm,
            LocalDateTime atualizadoEm,
            boolean exigirSodSeparacaoConferencia) {

        public static ParametroFilialResponse from(LogisticaParametroFilial e) {
            return new ParametroFilialResponse(
                    e.getIdLogisticaParametroFilial(),
                    e.getEmpresaId(),
                    e.getFilialId(),
                    e.getPoliticaEstoque(),
                    e.isReservarPreCaixa(),
                    e.isExigirConferenciaCega(),
                    e.isBloquearSobrecargaVeiculo(),
                    e.getToleranciaSobrecargaPct(),
                    e.isPermitirAgendamentoParcial(),
                    e.getPrazoMinimoHorasAgendamento(),
                    e.getPrazoValidadeRetiradaDias(),
                    e.getSlaSeparacaoMinutos(),
                    e.getSlaExpedicaoMinutos(),
                    e.getPesoLimiteRetiradaImediataKg(),
                    e.getVolumeLimiteRetiradaImediataM3(),
                    e.getCriadoEm(),
                    e.getAtualizadoEm(),
                    e.isExigirSodSeparacaoConferencia());
        }
    }

    public record ClassificarItemRequest(
            @NotNull Long produtoId,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidade,
            ModalidadeEntrega modalidadeSolicitada) {
    }

    public record ClassificarModalidadeRequest(
            Boolean clienteSolicitaEntrega,
            @NotEmpty @Valid List<ClassificarItemRequest> itens) {
    }

    public record ClassificarItemResponse(
            Long produtoId,
            String descricao,
            BigDecimal quantidade,
            ModalidadeEntrega modalidadeSugerida,
            List<ModalidadeEntrega> modalidadesPermitidas,
            String motivo,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3,
            BigDecimal saldoVendavel,
            boolean exigeExpedicao,
            boolean disponivelAreaVenda) {
    }

    public record ClassificarModalidadeResponse(
            ModalidadeEntrega modalidadeDominante,
            boolean pedidoHibrido,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3,
            List<ClassificarItemResponse> itens) {
    }
}
