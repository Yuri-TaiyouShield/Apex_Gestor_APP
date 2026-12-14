package com.apexgestor.logistica.cadastro;

import Model.ModalidadeEntrega;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class LogisticaCadastroDtos {

    private LogisticaCadastroDtos() {
    }

    public record VeiculoRequest(
            @NotBlank @Size(max = 16) String placa,
            @NotBlank @Size(max = 80) String modelo,
            @Size(max = 30) String tipoVeiculo,
            @DecimalMin("0.0000") BigDecimal taraKg,
            @NotNull @DecimalMin("0.0001") BigDecimal capacidadePesoKg,
            @NotNull @DecimalMin("0.000001") BigDecimal capacidadeVolumeM3,
            @Min(0) Integer capacidadePaletes,
            @Size(max = 30) String status,
            @Size(max = 255) String observacoes,
            Boolean ativo) {
    }

    public record VeiculoResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String placa,
            String modelo,
            String tipoVeiculo,
            BigDecimal taraKg,
            BigDecimal capacidadePesoKg,
            BigDecimal capacidadeVolumeM3,
            int capacidadePaletes,
            String status,
            String observacoes,
            boolean ativo,
            LocalDateTime criadoEm) {

        public static VeiculoResponse from(LogisticaVeiculo e) {
            return new VeiculoResponse(
                    e.getIdLogisticaVeiculo(), e.getEmpresaId(), e.getFilialId(),
                    e.getPlaca(), e.getModelo(), e.getTipoVeiculo(), e.getTaraKg(),
                    e.getCapacidadePesoKg(), e.getCapacidadeVolumeM3(), e.getCapacidadePaletes(),
                    e.getStatus(), e.getObservacoes(), e.isAtivo(), e.getCriadoEm());
        }
    }

    public record MotoristaRequest(
            Long usuarioId,
            @NotBlank @Size(max = 120) String nome,
            @NotBlank @Size(max = 18) String cpf,
            @NotBlank @Size(max = 24) String cnh,
            @NotBlank @Size(max = 10) String categoriaCnh,
            @NotNull LocalDate validadeCnh,
            @Size(max = 20) String telefone,
            @Size(max = 30) String status,
            Boolean ativo) {
    }

    public record MotoristaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long usuarioId,
            String nome,
            String cpf,
            String cnh,
            String categoriaCnh,
            LocalDate validadeCnh,
            String telefone,
            String status,
            boolean ativo,
            LocalDateTime criadoEm) {

        public static MotoristaResponse from(LogisticaMotorista e) {
            return new MotoristaResponse(
                    e.getIdLogisticaMotorista(), e.getEmpresaId(), e.getFilialId(),
                    e.getUsuarioId(), e.getNome(), e.getCpf(), e.getCnh(),
                    e.getCategoriaCnh(), e.getValidadeCnh(), e.getTelefone(),
                    e.getStatus(), e.isAtivo(), e.getCriadoEm());
        }
    }

    public record AjudanteRequest(
            Long usuarioId,
            @NotBlank @Size(max = 120) String nome,
            @Size(max = 20) String documento,
            @Size(max = 20) String telefone,
            @Size(max = 30) String status,
            Boolean ativo) {
    }

    public record AjudanteResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long usuarioId,
            String nome,
            String documento,
            String telefone,
            String status,
            boolean ativo,
            LocalDateTime criadoEm) {

        public static AjudanteResponse from(LogisticaAjudante e) {
            return new AjudanteResponse(
                    e.getIdLogisticaAjudante(), e.getEmpresaId(), e.getFilialId(),
                    e.getUsuarioId(), e.getNome(), e.getDocumento(), e.getTelefone(),
                    e.getStatus(), e.isAtivo(), e.getCriadoEm());
        }
    }

    public record RegiaoEntregaRequest(
            @NotBlank @Size(max = 40) String codigo,
            @NotBlank @Size(max = 120) String nome,
            @Size(max = 80) String cidade,
            @Size(max = 2) String uf,
            @Size(max = 10) String cepInicio,
            @Size(max = 10) String cepFim,
            @DecimalMin("0.00") BigDecimal valorFreteBase,
            @Min(0) Integer prazoPadraoDias,
            @Min(1) Integer capacidadePadraoPedidos,
            @DecimalMin("0.0001") BigDecimal capacidadePadraoPesoKg,
            @DecimalMin("0.000001") BigDecimal capacidadePadraoVolumeM3,
            Boolean ativo) {
    }

    public record RegiaoEntregaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String codigo,
            String nome,
            String cidade,
            String uf,
            String cepInicio,
            String cepFim,
            BigDecimal valorFreteBase,
            int prazoPadraoDias,
            int capacidadePadraoPedidos,
            BigDecimal capacidadePadraoPesoKg,
            BigDecimal capacidadePadraoVolumeM3,
            boolean ativo,
            LocalDateTime criadoEm) {

        public static RegiaoEntregaResponse from(LogisticaRegiaoEntrega e) {
            return new RegiaoEntregaResponse(
                    e.getIdLogisticaRegiaoEntrega(), e.getEmpresaId(), e.getFilialId(),
                    e.getCodigo(), e.getNome(), e.getCidade(), e.getUf(),
                    e.getCepInicio(), e.getCepFim(), e.getValorFreteBase(),
                    e.getPrazoPadraoDias(), e.getCapacidadePadraoPedidos(),
                    e.getCapacidadePadraoPesoKg(), e.getCapacidadePadraoVolumeM3(),
                    e.isAtivo(), e.getCriadoEm());
        }
    }

    public record RotaBairroRequest(
            @NotBlank @Size(max = 100) String bairro,
            @NotBlank @Size(max = 80) String cidade,
            @NotBlank @Size(max = 2) String uf,
            @Size(max = 10) String cepPrefixo,
            @Min(1) Integer ordemAtendimento) {
    }

    public record RotaBairroResponse(
            Long id,
            String bairro,
            String cidade,
            String uf,
            String cepPrefixo,
            int ordemAtendimento,
            boolean ativo) {

        public static RotaBairroResponse from(LogisticaRotaBairro e) {
            return new RotaBairroResponse(
                    e.getIdLogisticaRotaBairro(), e.getBairro(), e.getCidade(),
                    e.getUf(), e.getCepPrefixo(), e.getOrdemAtendimento(), e.isAtivo());
        }
    }

    public record RotaRequest(
            Long regiaoId,
            @NotBlank @Size(max = 40) String codigo,
            @NotBlank @Size(max = 120) String nome,
            @Size(max = 40) String diasSemana,
            @Size(max = 20) String turnoPadrao,
            @DecimalMin("0.00") BigDecimal distanciaEstimadaKm,
            @Min(0) Integer tempoEstimadoMin,
            Boolean ativo,
            List<@Valid RotaBairroRequest> bairros) {
    }

    public record RotaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long regiaoId,
            String codigo,
            String nome,
            String diasSemana,
            String turnoPadrao,
            BigDecimal distanciaEstimadaKm,
            Integer tempoEstimadoMin,
            boolean ativo,
            List<RotaBairroResponse> bairros,
            LocalDateTime criadoEm) {

        public static RotaResponse from(LogisticaRota e, List<LogisticaRotaBairro> bairros) {
            List<RotaBairroResponse> list = bairros == null
                    ? List.of()
                    : bairros.stream().map(RotaBairroResponse::from).toList();
            return new RotaResponse(
                    e.getIdLogisticaRota(), e.getEmpresaId(), e.getFilialId(), e.getRegiaoId(),
                    e.getCodigo(), e.getNome(), e.getDiasSemana(), e.getTurnoPadrao(),
                    e.getDistanciaEstimadaKm(), e.getTempoEstimadoMin(), e.isAtivo(), list, e.getCriadoEm());
        }
    }

    public record DepositoEnderecoRequest(
            @NotBlank @Size(max = 40) String codigo,
            @Size(max = 60) String deposito,
            @NotBlank @Size(max = 30) String rua,
            @Size(max = 30) String predio,
            @Size(max = 30) String nivel,
            @Size(max = 30) String apartamento,
            @Size(max = 30) String tipoArea,
            @DecimalMin("0.0000") BigDecimal capacidadePesoKg,
            @DecimalMin("0.000000") BigDecimal capacidadeVolumeM3,
            @Min(1) Integer ordemPicking,
            Boolean ativo) {
    }

    public record DepositoEnderecoResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String codigo,
            String deposito,
            String rua,
            String predio,
            String nivel,
            String apartamento,
            String tipoArea,
            BigDecimal capacidadePesoKg,
            BigDecimal capacidadeVolumeM3,
            int ordemPicking,
            boolean ativo,
            LocalDateTime criadoEm) {

        public static DepositoEnderecoResponse from(LogisticaDepositoEndereco e) {
            return new DepositoEnderecoResponse(
                    e.getIdLogisticaDepositoEndereco(), e.getEmpresaId(), e.getFilialId(),
                    e.getCodigo(), e.getDeposito(), e.getRua(), e.getPredio(), e.getNivel(),
                    e.getApartamento(), e.getTipoArea(), e.getCapacidadePesoKg(),
                    e.getCapacidadeVolumeM3(), e.getOrdemPicking(), e.isAtivo(), e.getCriadoEm());
        }
    }

    public record JanelaAtendimentoRequest(
            @NotBlank @Size(max = 40) String codigo,
            @NotBlank @Size(max = 80) String nome,
            @NotNull LocalTime horaInicio,
            @NotNull LocalTime horaFim,
            ModalidadeEntrega modalidade,
            @NotNull @Min(1) Integer capacidadePedidos,
            @NotNull @DecimalMin("0.0001") BigDecimal capacidadePesoKg,
            @NotNull @DecimalMin("0.000001") BigDecimal capacidadeVolumeM3,
            Boolean ativo) {
    }

    public record JanelaAtendimentoResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String codigo,
            String nome,
            LocalTime horaInicio,
            LocalTime horaFim,
            ModalidadeEntrega modalidade,
            int capacidadePedidos,
            BigDecimal capacidadePesoKg,
            BigDecimal capacidadeVolumeM3,
            boolean ativo,
            LocalDateTime criadoEm) {

        public static JanelaAtendimentoResponse from(LogisticaJanelaAtendimento e) {
            return new JanelaAtendimentoResponse(
                    e.getIdLogisticaJanelaAtendimento(), e.getEmpresaId(), e.getFilialId(),
                    e.getCodigo(), e.getNome(), e.getHoraInicio(), e.getHoraFim(),
                    e.getModalidade(), e.getCapacidadePedidos(), e.getCapacidadePesoKg(),
                    e.getCapacidadeVolumeM3(), e.isAtivo(), e.getCriadoEm());
        }
    }

    public record BloqueioCalendarioRequest(
            @NotNull LocalDate dataBloqueio,
            Long janelaId,
            Long regiaoId,
            @NotBlank @Size(max = 200) String motivo,
            @Size(max = 30) String tipoBloqueio) {
    }

    public record BloqueioCalendarioResponse(
            Long id,
            Long empresaId,
            Long filialId,
            LocalDate dataBloqueio,
            Long janelaId,
            Long regiaoId,
            String motivo,
            String tipoBloqueio,
            boolean ativo,
            LocalDateTime criadoEm) {

        public static BloqueioCalendarioResponse from(LogisticaBloqueioCalendario e) {
            return new BloqueioCalendarioResponse(
                    e.getIdLogisticaBloqueioCalendario(), e.getEmpresaId(), e.getFilialId(),
                    e.getDataBloqueio(), e.getJanelaId(), e.getRegiaoId(), e.getMotivo(),
                    e.getTipoBloqueio(), e.isAtivo(), e.getCriadoEm());
        }
    }

    public record MotivoOcorrenciaRequest(
            @NotBlank @Size(max = 40) String codigo,
            @NotBlank @Size(max = 160) String descricao,
            @Size(max = 30) String categoria,
            Boolean exigeFoto,
            Boolean permiteReagendamento,
            Boolean geraEstornoEstoque,
            Boolean ativo) {
    }

    public record MotivoOcorrenciaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String codigo,
            String descricao,
            String categoria,
            boolean exigeFoto,
            boolean permiteReagendamento,
            boolean geraEstornoEstoque,
            boolean ativo,
            LocalDateTime criadoEm) {

        public static MotivoOcorrenciaResponse from(LogisticaMotivoOcorrencia e) {
            return new MotivoOcorrenciaResponse(
                    e.getIdLogisticaMotivoOcorrencia(), e.getEmpresaId(), e.getFilialId(),
                    e.getCodigo(), e.getDescricao(), e.getCategoria(), e.isExigeFoto(),
                    e.isPermiteReagendamento(), e.isGeraEstornoEstoque(), e.isAtivo(), e.getCriadoEm());
        }
    }
}
