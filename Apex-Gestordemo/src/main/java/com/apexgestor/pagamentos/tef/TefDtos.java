package com.apexgestor.pagamentos.tef;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

public final class TefDtos {

    private TefDtos() {
    }

    public record IniciarTefRequest(
            Long vendaId,
            Long caixaSessaoId,
            @Size(max = 40) String terminalCodigo,
            @Size(max = 40) String provedor,
            @NotBlank(message = "idempotencyKey obrigatorio.") @Size(max = 128) String idempotencyKey,
            @NotNull(message = "Modalidade obrigatoria.") TefModalidade modalidade,
            TefTipoParcelamento tipoParcelamento,
            @Min(1) @Max(24) Integer parcelas,
            @NotNull(message = "Valor obrigatorio.") @DecimalMin("0.01") BigDecimal valor) {
    }

    public record ConfirmarTefRequest(
            @Size(max = 40) String nsuHost,
            @Size(max = 40) String nsuSitef,
            @Size(max = 40) String codigoAutorizacao,
            @Size(max = 40) String bandeira,
            @Size(max = 60) String redeAdquirente,
            @Size(max = 4) String ultimosDigitosCartao,
            Boolean simularNegacao,
            Boolean simularFalhaComunicacao,
            @Size(max = 255) String motivoNegacao) {
    }

    public record CancelarTefRequest(
            @DecimalMin("0.01") BigDecimal valorEstorno,
            @Size(max = 255) String motivo) {
    }

    public record TefComprovantesResponse(
            Long transacaoId,
            TefStatus status,
            String nsuSitef,
            String nsuHost,
            String codigoAutorizacao,
            String bandeira,
            Integer reimpressoes,
            String comprovanteCliente,
            String comprovanteEstabelecimento) {
    }

    public record TefTransacaoResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long caixaSessaoId,
            String terminalCodigo,
            String provedor,
            String idempotencyKey,
            TefModalidade modalidade,
            TefTipoParcelamento tipoParcelamento,
            Integer parcelas,
            BigDecimal valor,
            BigDecimal valorEstornado,
            String nsuHost,
            String nsuSitef,
            String bandeira,
            String codigoAutorizacao,
            String redeAdquirente,
            String ultimosDigitosCartao,
            TefStatus status,
            String codigoRetorno,
            String mensagemRetorno,
            boolean pendenciaComunicacao,
            Integer tentativasRecuperacao,
            Integer reimpressoes,
            String comprovanteCliente,
            String comprovanteEstabelecimento,
            LocalDateTime iniciadoEm,
            LocalDateTime autorizadoEm,
            LocalDateTime canceladoEm) {

        public static TefTransacaoResponse from(TefTransacao entity) {
            return new TefTransacaoResponse(
                    entity.getIdTefTransacao(),
                    entity.getEmpresaId(),
                    entity.getFilialId(),
                    entity.getVendaId(),
                    entity.getCaixaSessaoId(),
                    entity.getTerminalCodigo(),
                    entity.getProvedor(),
                    entity.getIdempotencyKey(),
                    entity.getModalidade(),
                    entity.getTipoParcelamento(),
                    entity.getParcelas(),
                    entity.getValor(),
                    entity.getValorEstornado(),
                    entity.getNsuHost(),
                    entity.getNsuSitef(),
                    entity.getBandeira(),
                    entity.getCodigoAutorizacao(),
                    entity.getRedeAdquirente(),
                    entity.getUltimosDigitosCartao(),
                    entity.getStatus(),
                    entity.getCodigoRetorno(),
                    entity.getMensagemRetorno(),
                    entity.isPendenciaComunicacao(),
                    entity.getTentativasRecuperacao(),
                    entity.getReimpressoes(),
                    entity.getComprovanteCliente(),
                    entity.getComprovanteEstabelecimento(),
                    entity.getIniciadoEm(),
                    entity.getAutorizadoEm(),
                    entity.getCanceladoEm());
        }
    }

    public record TefConciliacaoResponse(
            Long empresaId,
            Long filialId,
            LocalDateTime inicio,
            LocalDateTime fim,
            long totalTransacoes,
            long pendentes,
            long autorizadas,
            long negadas,
            long canceladasEstornadas,
            long pendenciasComunicacao,
            BigDecimal valorBrutoAutorizado,
            BigDecimal valorTotalCanceladoEstornado,
            BigDecimal valorLiquido,
            Map<String, BigDecimal> totaisPorBandeira) {
    }
}
