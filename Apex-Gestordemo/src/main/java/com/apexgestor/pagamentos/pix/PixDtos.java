package com.apexgestor.pagamentos.pix;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class PixDtos {

    private PixDtos() {
    }

    public record CriarPixCobrancaRequest(
            Long vendaId,
            Long clienteId,
            @NotBlank(message = "Chave PIX obrigatoria.") @Size(max = 120) String chavePix,
            @NotBlank(message = "Nome do recebedor obrigatorio.") @Size(max = 120) String nomeRecebedor,
            @NotBlank(message = "Cidade do recebedor obrigatoria.") @Size(max = 60) String cidadeRecebedor,
            @NotNull(message = "Valor obrigatorio.") @DecimalMin(value = "0.01", message = "Valor deve ser positivo.") BigDecimal valor,
            @Min(60) @Max(2592000) Integer expiracaoSegundos,
            @Size(max = 40) String provedor,
            @Size(max = 128) String idempotencyKey) {
    }

    public record PixWebhookRequest(
            @NotBlank(message = "txid obrigatorio.") @Size(max = 35) String txid,
            @NotBlank(message = "e2eId obrigatorio.") @Size(max = 64) String e2eId,
            @NotNull(message = "Valor pago obrigatorio.") @DecimalMin("0.01") BigDecimal valorPago,
            @Size(max = 120) String pagadorNome,
            @Size(max = 32) String pagadorDocumento,
            @Size(max = 128) String webhookIdempotencyKey,
            LocalDateTime pagoEm) {
    }

    public record SolicitarPixDevolucaoRequest(
            @NotNull(message = "Valor da devolucao obrigatorio.") @DecimalMin("0.01") BigDecimal valor,
            @Size(max = 255) String motivo,
            @Size(max = 128) String idempotencyKey) {
    }

    public record PixDevolucaoResponse(
            Long id,
            String devolucaoIdExterno,
            String rtrId,
            BigDecimal valor,
            String motivo,
            PixDevolucaoStatus status,
            String solicitadoPor,
            LocalDateTime solicitadoEm,
            LocalDateTime concluidoEm) {

        public static PixDevolucaoResponse from(PixDevolucao entity) {
            return new PixDevolucaoResponse(
                    entity.getIdPixDevolucao(),
                    entity.getDevolucaoIdExterno(),
                    entity.getRtrId(),
                    entity.getValor(),
                    entity.getMotivo(),
                    entity.getStatus(),
                    entity.getSolicitadoPor(),
                    entity.getSolicitadoEm(),
                    entity.getConcluidoEm());
        }
    }

    public record PixCobrancaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long clienteId,
            String txid,
            String chavePix,
            String provedor,
            BigDecimal valor,
            BigDecimal valorDevolvido,
            String qrCodeCopiaECola,
            String locationUrl,
            LocalDateTime expiracao,
            PixStatus status,
            String e2eId,
            String pagadorNome,
            String pagadorDocumentoMascarado,
            LocalDateTime pagoEm,
            LocalDateTime criadoEm,
            List<PixDevolucaoResponse> devolucoes) {

        public static PixCobrancaResponse from(PixCobranca entity, List<PixDevolucao> devolucoes) {
            List<PixDevolucaoResponse> devs = devolucoes == null
                    ? List.of()
                    : devolucoes.stream().map(PixDevolucaoResponse::from).toList();
            return new PixCobrancaResponse(
                    entity.getIdPixCobranca(),
                    entity.getEmpresaId(),
                    entity.getFilialId(),
                    entity.getVendaId(),
                    entity.getClienteId(),
                    entity.getTxid(),
                    entity.getChavePix(),
                    entity.getProvedor(),
                    entity.getValor(),
                    entity.getValorDevolvido(),
                    entity.getQrCodeCopiaECola(),
                    entity.getLocationUrl(),
                    entity.getExpiracao(),
                    entity.getStatus(),
                    entity.getE2eId(),
                    entity.getPagadorNome(),
                    entity.getPagadorDocumentoMascarado(),
                    entity.getPagoEm(),
                    entity.getCriadoEm(),
                    devs);
        }
    }

    public record PixWebhookResponse(
            boolean processado,
            boolean duplicado,
            String txid,
            PixStatus status,
            String e2eId,
            LocalDateTime pagoEm) {
    }

    public record PixConciliacaoResumoResponse(
            Long empresaId,
            Long filialId,
            LocalDateTime inicio,
            LocalDateTime fim,
            long totalCobrancas,
            long ativas,
            long concluidas,
            long expiradas,
            long canceladas,
            long devolvidas,
            BigDecimal valorTotalEmitido,
            BigDecimal valorTotalRecebido,
            BigDecimal valorTotalDevolvido,
            BigDecimal saldoLiquido) {
    }
}
