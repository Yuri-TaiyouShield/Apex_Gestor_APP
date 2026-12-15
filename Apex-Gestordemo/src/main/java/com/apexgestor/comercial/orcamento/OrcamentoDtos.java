package com.apexgestor.comercial.orcamento;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class OrcamentoDtos {

    private OrcamentoDtos() {
    }

    public record OrcamentoItemRequest(
            Long produtoId,
            @Size(max = 60) String codigoItem,
            @Size(max = 180) String descricaoItem,
            @Size(max = 12) String unidadeMedida,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidade,
            @DecimalMin("0.0001") BigDecimal valorUnitario,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal descontoPercentual) {
    }

    public record CriarOrcamentoRequest(
            Long clienteId,
            @Size(max = 120) String clienteNome,
            @Size(max = 18) String clienteDocumento,
            @Size(max = 20) String clienteTelefone,
            Long vendedorUsuarioId,
            @NotNull LocalDate validade,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal descontoAutorizadoPct,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal descontoGeralPct,
            @DecimalMin("0.00") BigDecimal valorFrete,
            @Size(max = 120) String condicaoPagamentoDescricao,
            String observacoes,
            @NotEmpty @Valid List<OrcamentoItemRequest> itens,
            @Size(max = 128) String idempotencyKey) {
    }

    public record EnviarWhatsAppOrcamentoRequest(
            @Size(max = 20) String telefoneDestino,
            @Size(max = 40) String provedor,
            @Size(max = 120) String templateName,
            String mensagemAdicional) {
    }

    public record RecusarOrcamentoRequest(
            @Size(max = 500) String motivo) {
    }

    public record ConverterOrcamentoRequest(
            Long clienteId,
            Long condicaoPagamentoId,
            @Size(max = 500) String observacao,
            @Size(max = 500) String observacaoEntrega,
            @Size(max = 500) String observacaoFinanceira,
            Long vendaConvertidaId) {
    }

    public record OrcamentoItemResponse(
            Long id,
            Integer ordem,
            Long produtoId,
            String codigoItem,
            String descricaoItem,
            String unidadeMedida,
            BigDecimal quantidade,
            BigDecimal valorUnitario,
            BigDecimal descontoPercentual,
            BigDecimal valorDesconto,
            BigDecimal valorTotal) {

        public static OrcamentoItemResponse from(OrcamentoComercialItem entity) {
            return new OrcamentoItemResponse(
                    entity.getIdOrcamentoComercialItem(),
                    entity.getOrdem(),
                    entity.getProdutoId(),
                    entity.getCodigoItem(),
                    entity.getDescricaoItem(),
                    entity.getUnidadeMedida(),
                    entity.getQuantidade(),
                    entity.getValorUnitario(),
                    entity.getDescontoPercentual(),
                    entity.getValorDesconto(),
                    entity.getValorTotal());
        }
    }

    public record OrcamentoResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String numeroOrcamento,
            Long clienteId,
            String clienteNome,
            String clienteDocumento,
            String clienteTelefone,
            Long vendedorUsuarioId,
            LocalDate validade,
            BigDecimal descontoAutorizado,
            BigDecimal descontoAplicadoPct,
            BigDecimal valorBruto,
            BigDecimal valorDesconto,
            BigDecimal valorFrete,
            BigDecimal valorLiquido,
            OrcamentoStatus status,
            Long vendaConvertidaId,
            String whatsappMensagemId,
            String whatsappStatus,
            String condicaoPagamentoDescricao,
            String observacoes,
            LocalDateTime criadoEm,
            LocalDateTime aprovadoEm,
            LocalDateTime convertidoEm,
            List<OrcamentoItemResponse> itens) {

        public static OrcamentoResponse from(OrcamentoComercial entity, List<OrcamentoComercialItem> itens) {
            List<OrcamentoItemResponse> itemList = itens == null
                    ? List.of()
                    : itens.stream().map(OrcamentoItemResponse::from).toList();
            return new OrcamentoResponse(
                    entity.getIdOrcamentoComercial(),
                    entity.getEmpresaId(),
                    entity.getFilialId(),
                    entity.getNumeroOrcamento(),
                    entity.getClienteId(),
                    entity.getClienteNome(),
                    entity.getClienteDocumento(),
                    entity.getClienteTelefone(),
                    entity.getVendedorUsuarioId(),
                    entity.getValidade(),
                    entity.getDescontoAutorizado(),
                    entity.getDescontoAplicadoPct(),
                    entity.getValorBruto(),
                    entity.getValorDesconto(),
                    entity.getValorFrete(),
                    entity.getValorLiquido(),
                    entity.getStatus(),
                    entity.getVendaConvertidaId(),
                    entity.getWhatsappMensagemId(),
                    entity.getWhatsappStatus(),
                    entity.getCondicaoPagamentoDescricao(),
                    entity.getObservacoes(),
                    entity.getCriadoEm(),
                    entity.getAprovadoEm(),
                    entity.getConvertidoEm(),
                    itemList);
        }
    }

    public record OrcamentoConversaoVendaPayload(
            Long orcamentoId,
            String numeroOrcamento,
            Long vendaConvertidaId,
            Long clienteId,
            Long vendedorUsuarioId,
            BigDecimal valorBruto,
            BigDecimal valorDesconto,
            BigDecimal valorFrete,
            BigDecimal valorLiquido,
            OrcamentoStatus status,
            boolean jaConvertidoIdempotente,
            List<OrcamentoItemResponse> itens,
            String numeroVenda) {
    }
}
