package com.apexgestor.logistica.agendamento;

import Model.ModalidadeEntrega;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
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

public final class LogisticaAgendamentoDtos {

    private LogisticaAgendamentoDtos() {
    }

    public record AgendamentoItemRequest(
            @NotNull Long produtoId,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidade,
            ModalidadeEntrega modalidade) {
    }

    public record CriarAgendamentoRequest(
            @NotNull Long vendaId,
            ModalidadeEntrega modalidade,
            LocalDate dataAgendada,
            Long janelaId,
            Long regiaoId,
            Long rotaId,
            Long enderecoEntregaId,
            @Size(max = 120) String destinatarioNome,
            @Size(max = 20) String destinatarioTelefone,
            @Size(max = 500) String enderecoResumo,
            @NotEmpty @Valid List<AgendamentoItemRequest> itens,
            @Size(max = 128) String idempotencyKey) {
    }

    public record ReagendarAgendamentoRequest(
            @NotNull LocalDate novaDataAgendada,
            Long novaJanelaId,
            Long novaRegiaoId,
            @Size(max = 255) String motivo) {
    }

    public record CancelarAgendamentoRequest(
            @Size(max = 255) String motivo) {
    }

    public record AgendamentoItemResponse(
            Long id,
            Long produtoId,
            String descricaoProduto,
            String unidadeMedida,
            ModalidadeEntrega modalidade,
            BigDecimal quantidadeSolicitada,
            BigDecimal quantidadeAtendida,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3) {

        public static AgendamentoItemResponse from(LogisticaAgendamentoItem e) {
            return new AgendamentoItemResponse(
                    e.getIdLogisticaAgendamentoItem(),
                    e.getProdutoId(),
                    e.getDescricaoProduto(),
                    e.getUnidadeMedida(),
                    e.getModalidade(),
                    e.getQuantidadeSolicitada(),
                    e.getQuantidadeAtendida(),
                    e.getPesoTotalKg(),
                    e.getVolumeTotalM3());
        }
    }

    public record AgendamentoResumoModalidade(
            Long id,
            String codigoAgendamento,
            ModalidadeEntrega modalidade,
            AgendamentoStatus status,
            LocalDate dataAgendada,
            String codigoRetirada,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3,
            List<AgendamentoItemResponse> itens) {
    }

    public record AgendamentoResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long clienteId,
            Long enderecoEntregaId,
            Long regiaoId,
            Long rotaId,
            Long janelaId,
            Long capacidadeDiaId,
            String codigoAgendamento,
            ModalidadeEntrega modalidade,
            AgendamentoStatus status,
            LocalDate dataAgendada,
            String codigoRetirada,
            String destinatarioNome,
            String destinatarioTelefone,
            String enderecoResumo,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3,
            String motivoReagendamento,
            String motivoCancelamento,
            LocalDateTime criadoEm,
            LocalDateTime atualizadoEm,
            LocalDateTime canceladoEm,
            List<AgendamentoItemResponse> itens,
            List<AgendamentoResumoModalidade> desdobramentos,
            String numeroVenda,
            String janelaNome,
            String regiaoNome) {

        public static AgendamentoResponse from(
                LogisticaAgendamento e,
                List<LogisticaAgendamentoItem> itens,
                List<AgendamentoResumoModalidade> desdobramentos) {
            return from(e, itens, desdobramentos, null, null, null);
        }

        public static AgendamentoResponse from(
                LogisticaAgendamento e,
                List<LogisticaAgendamentoItem> itens,
                List<AgendamentoResumoModalidade> desdobramentos,
                String numeroVenda,
                String janelaNome,
                String regiaoNome) {
            List<AgendamentoItemResponse> itemDtos = itens == null
                    ? List.of()
                    : itens.stream().map(AgendamentoItemResponse::from).toList();
            return new AgendamentoResponse(
                    e.getIdLogisticaAgendamento(),
                    e.getEmpresaId(),
                    e.getFilialId(),
                    e.getVendaId(),
                    e.getClienteId(),
                    e.getEnderecoEntregaId(),
                    e.getRegiaoId(),
                    e.getRotaId(),
                    e.getJanelaId(),
                    e.getCapacidadeDiaId(),
                    e.getCodigoAgendamento(),
                    e.getModalidade(),
                    e.getStatus(),
                    e.getDataAgendada(),
                    e.getCodigoRetirada(),
                    e.getDestinatarioNome(),
                    e.getDestinatarioTelefone(),
                    e.getEnderecoResumo(),
                    e.getPesoTotalKg(),
                    e.getVolumeTotalM3(),
                    e.getMotivoReagendamento(),
                    e.getMotivoCancelamento(),
                    e.getCriadoEm(),
                    e.getAtualizadoEm(),
                    e.getCanceladoEm(),
                    itemDtos,
                    desdobramentos == null ? List.of() : desdobramentos,
                    numeroVenda,
                    janelaNome,
                    regiaoNome);
        }
    }

    public record DisponibilidadeSlotResponse(
            LocalDate dataEntrega,
            Long janelaId,
            String janelaCodigo,
            String janelaNome,
            LocalTime horaInicio,
            LocalTime horaFim,
            ModalidadeEntrega modalidade,
            Long regiaoId,
            int capacidadePedidos,
            int pedidosAlocados,
            int vagasRestantes,
            BigDecimal capacidadePesoKg,
            BigDecimal pesoAlocadoKg,
            BigDecimal capacidadeVolumeM3,
            BigDecimal volumeAlocadoM3,
            boolean bloqueado,
            String motivoBloqueio) {
    }

    public record ItemPendenteAgendamentoResponse(
            Long produtoId,
            String descricaoProduto,
            String unidadeMedida,
            BigDecimal quantidadeVendida,
            BigDecimal quantidadeAgendada,
            BigDecimal saldoPendente) {
    }

    public record PedidoPendenteAgendamentoResponse(
            Long vendaId,
            String numeroVenda,
            Long clienteId,
            String clienteNome,
            String statusVenda,
            boolean estoqueMovimentado,
            LocalDateTime dataVenda,
            BigDecimal saldoPendenteTotal,
            List<ItemPendenteAgendamentoResponse> itens,
            BigDecimal valorTotal,
            BigDecimal valorFrete,
            Long enderecoEntregaId,
            String enderecoResumo,
            Long regiaoId,
            String observacaoEntrega) {

        public PedidoPendenteAgendamentoResponse(
                Long vendaId,
                String numeroVenda,
                Long clienteId,
                String clienteNome,
                String statusVenda,
                boolean estoqueMovimentado,
                LocalDateTime dataVenda,
                BigDecimal saldoPendenteTotal,
                List<ItemPendenteAgendamentoResponse> itens) {
            this(vendaId, numeroVenda, clienteId, clienteNome, statusVenda, estoqueMovimentado,
                    dataVenda, saldoPendenteTotal, itens, null, null, null, null, null, null);
        }
    }

    public record CalendarioAgendamentoDiaResponse(
            LocalDate data,
            boolean bloqueado,
            String motivoBloqueio,
            int totalAgendamentos,
            List<AgendamentoResponse> agendamentos) {
    }
}
