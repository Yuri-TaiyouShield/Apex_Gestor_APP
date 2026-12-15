package com.apexgestor.comercial.entrega;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class EntregaDtos {

    private EntregaDtos() {
    }

    public record EntregaItemRequest(
            Long produtoId,
            @NotBlank @Size(max = 180) String descricaoItem,
            @Size(max = 12) String unidadeMedida,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidade) {
    }

    public record CriarEntregaRequest(
            @NotNull Long vendaId,
            Long orcamentoId,
            Long clienteId,
            @NotBlank @Size(max = 120) String destinatarioNome,
            @Size(max = 20) String destinatarioTelefone,
            @NotBlank @Size(max = 500) String endereco,
            @Size(max = 80) String cidade,
            @Size(max = 2) String uf,
            @Size(max = 10) String cep,
            @NotNull LocalDateTime prazo,
            @Size(max = 120) String responsavel,
            @Size(max = 40) String rotaCodigo,
            @NotEmpty @Valid List<EntregaItemRequest> itens,
            @Size(max = 128) String idempotencyKey) {
    }

    public record DespacharEntregaRequest(
            @NotBlank @Size(max = 120) String responsavel,
            @Size(max = 16) String veiculoPlaca,
            @Size(max = 40) String rotaCodigo,
            @Size(max = 500) String observacao) {
    }

    public record RegistrarOcorrenciaRequest(
            @NotNull EntregaOcorrenciaTipo tipo,
            @NotBlank @Size(max = 500) String descricao,
            @DecimalMin("0.0001") BigDecimal quantidadeAfetada,
            BigDecimal latitude,
            BigDecimal longitude,
            LocalDateTime novoPrazo) {
    }

    public record ItemConfirmadoRequest(
            Long entregaItemId,
            Long produtoId,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidadeEntregue) {
    }

    public record ConfirmarEntregaRequest(
            @NotBlank @Size(max = 120) String recebedorNome,
            @Size(max = 20) String recebedorDocumento,
            @Size(max = 500) String comprovanteUrl,
            @Size(max = 500) String observacao,
            List<@Valid ItemConfirmadoRequest> itensEntregues) {

        public ConfirmarEntregaRequest(
                String recebedorNome,
                String recebedorDocumento,
                String comprovanteUrl,
                String observacao) {
            this(recebedorNome, recebedorDocumento, comprovanteUrl, observacao, null);
        }
    }

    public record CancelarEntregaRequest(
            @NotBlank @Size(max = 500) String motivo) {
    }

    public record EntregaItemResponse(
            Long id,
            Long produtoId,
            String descricaoItem,
            String unidadeMedida,
            BigDecimal quantidade,
            BigDecimal quantidadeEntregue) {

        public static EntregaItemResponse from(EntregaPedidoItem entity) {
            return new EntregaItemResponse(
                    entity.getIdEntregaPedidoItem(),
                    entity.getProdutoId(),
                    entity.getDescricaoItem(),
                    entity.getUnidadeMedida(),
                    entity.getQuantidade(),
                    entity.getQuantidadeEntregue());
        }
    }

    public record EntregaOcorrenciaResponse(
            Long id,
            EntregaOcorrenciaTipo tipo,
            String descricao,
            BigDecimal quantidadeAfetada,
            BigDecimal latitude,
            BigDecimal longitude,
            String registradoPor,
            LocalDateTime ocorridoEm) {

        public static EntregaOcorrenciaResponse from(EntregaOcorrencia entity) {
            return new EntregaOcorrenciaResponse(
                    entity.getIdEntregaOcorrencia(),
                    entity.getTipo(),
                    entity.getDescricao(),
                    entity.getQuantidadeAfetada(),
                    entity.getLatitude(),
                    entity.getLongitude(),
                    entity.getRegistradoPor(),
                    entity.getOcorridoEm());
        }
    }

    public record EntregaPedidoResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long orcamentoId,
            Long clienteId,
            String codigoRastreio,
            String destinatarioNome,
            String destinatarioTelefone,
            String endereco,
            String cidade,
            String uf,
            String cep,
            LocalDateTime prazo,
            String responsavel,
            String veiculoPlaca,
            String rotaCodigo,
            EntregaStatus status,
            String comprovanteUrl,
            String recebedorNome,
            String recebedorDocumento,
            BigDecimal quantidadeTotalItens,
            boolean estoqueReservadoBaixado,
            LocalDateTime despachadoEm,
            LocalDateTime entregueEm,
            LocalDateTime canceladoEm,
            LocalDateTime criadoEm,
            List<EntregaItemResponse> itens,
            List<EntregaOcorrenciaResponse> ocorrencias) {

        public static EntregaPedidoResponse from(
                EntregaPedido entity,
                List<EntregaPedidoItem> itens,
                List<EntregaOcorrencia> ocorrencias) {
            List<EntregaItemResponse> itemList = itens == null
                    ? List.of()
                    : itens.stream().map(EntregaItemResponse::from).toList();
            List<EntregaOcorrenciaResponse> occList = ocorrencias == null
                    ? List.of()
                    : ocorrencias.stream().map(EntregaOcorrenciaResponse::from).toList();
            return new EntregaPedidoResponse(
                    entity.getIdEntregaPedido(),
                    entity.getEmpresaId(),
                    entity.getFilialId(),
                    entity.getVendaId(),
                    entity.getOrcamentoId(),
                    entity.getClienteId(),
                    entity.getCodigoRastreio(),
                    entity.getDestinatarioNome(),
                    entity.getDestinatarioTelefone(),
                    entity.getEndereco(),
                    entity.getCidade(),
                    entity.getUf(),
                    entity.getCep(),
                    entity.getPrazo(),
                    entity.getResponsavel(),
                    entity.getVeiculoPlaca(),
                    entity.getRotaCodigo(),
                    entity.getStatus(),
                    entity.getComprovanteUrl(),
                    entity.getRecebedorNome(),
                    entity.getRecebedorDocumento(),
                    entity.getQuantidadeTotalItens(),
                    entity.isEstoqueReservadoBaixado(),
                    entity.getDespachadoEm(),
                    entity.getEntregueEm(),
                    entity.getCanceladoEm(),
                    entity.getCriadoEm(),
                    itemList,
                    occList);
        }
    }
}
