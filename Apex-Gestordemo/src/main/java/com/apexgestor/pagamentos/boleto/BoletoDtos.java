package com.apexgestor.pagamentos.boleto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class BoletoDtos {

    private BoletoDtos() {
    }

    public record EmitirBoletoRequest(
            Long vendaId,
            Long clienteId,
            Long contaReceberId,
            @NotBlank @Pattern(regexp = "\\d{3}", message = "Codigo do banco deve conter 3 digitos.") String codigoBanco,
            @NotBlank @Size(max = 10) String agencia,
            @NotBlank @Size(max = 20) String contaCorrente,
            @NotBlank @Size(max = 6) String carteira,
            @Size(max = 20) String convenio,
            @NotBlank @Size(max = 25) String nossoNumero,
            @NotBlank @Size(max = 30) String numeroDocumento,
            CnabFormato cnabFormato,
            @Size(max = 10) String especieTitulo,
            @NotNull @DecimalMin("0.01") BigDecimal valorNominal,
            @DecimalMin("0.00") BigDecimal valorJurosMoraDia,
            @DecimalMin("0.00") BigDecimal valorMulta,
            LocalDate dataEmissao,
            @NotNull LocalDate dataVencimento,
            @NotBlank @Size(max = 120) String pagadorNome,
            @NotBlank @Size(max = 18) String pagadorDocumento,
            @NotBlank @Size(max = 120) String beneficiarioNome,
            @NotBlank @Size(max = 18) String beneficiarioDocumento,
            @Size(max = 500) String instrucoes,
            @Size(max = 128) String idempotencyKey) {
    }

    public record GerarCnabRemessaRequest(
            @NotBlank @Pattern(regexp = "\\d{3}") String codigoBanco,
            CnabFormato formato,
            List<Long> boletoIds) {
    }

    public record ProcessarCnabRetornoRequest(
            @NotBlank @Pattern(regexp = "\\d{3}") String codigoBanco,
            @NotNull CnabFormato formato,
            @Size(max = 160) String nomeArquivo,
            @NotBlank String conteudoArquivo) {
    }

    public record BoletoTituloResponse(
            Long id,
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long clienteId,
            String codigoBanco,
            String agencia,
            String contaCorrente,
            String carteira,
            String nossoNumero,
            String numeroDocumento,
            String codigoBarras,
            String linhaDigitavel,
            String linhaDigitavelNumerica,
            CnabFormato cnabFormato,
            BoletoStatus status,
            BigDecimal valorNominal,
            BigDecimal valorPago,
            LocalDate dataEmissao,
            LocalDate dataVencimento,
            LocalDate dataLiquidacao,
            String pagadorNome,
            String motivoRejeicao,
            Long remessaLoteId,
            Long retornoLoteId,
            LocalDateTime criadoEm) {

        public static BoletoTituloResponse from(BoletoTitulo entity) {
            return new BoletoTituloResponse(
                    entity.getIdBoletoTitulo(),
                    entity.getEmpresaId(),
                    entity.getFilialId(),
                    entity.getVendaId(),
                    entity.getClienteId(),
                    entity.getCodigoBanco(),
                    entity.getAgencia(),
                    entity.getContaCorrente(),
                    entity.getCarteira(),
                    entity.getNossoNumero(),
                    entity.getNumeroDocumento(),
                    entity.getCodigoBarras(),
                    entity.getLinhaDigitavel(),
                    FebrabanCodigoBarrasCalculator.onlyDigits(entity.getLinhaDigitavel()),
                    entity.getCnabFormato(),
                    entity.getStatus(),
                    entity.getValorNominal(),
                    entity.getValorPago(),
                    entity.getDataEmissao(),
                    entity.getDataVencimento(),
                    entity.getDataLiquidacao(),
                    entity.getPagadorNome(),
                    entity.getMotivoRejeicao(),
                    entity.getRemessaLoteId(),
                    entity.getRetornoLoteId(),
                    entity.getCriadoEm());
        }
    }

    public record CnabArquivoLoteResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String codigoBanco,
            CnabTipoArquivo tipoArquivo,
            CnabFormato formato,
            Long sequencialArquivo,
            String nomeArquivo,
            String hashSha256,
            Integer quantidadeRegistros,
            Integer quantidadeLiquidados,
            Integer quantidadeBaixados,
            Integer quantidadeRejeitados,
            BigDecimal valorTotal,
            CnabLoteStatus status,
            boolean duplicado,
            String conteudoArquivo,
            LocalDateTime criadoEm,
            LocalDateTime processadoEm) {

        public static CnabArquivoLoteResponse from(CnabArquivoLote entity, boolean duplicado) {
            return new CnabArquivoLoteResponse(
                    entity.getIdCnabLote(),
                    entity.getEmpresaId(),
                    entity.getFilialId(),
                    entity.getCodigoBanco(),
                    entity.getTipoArquivo(),
                    entity.getFormato(),
                    entity.getSequencialArquivo(),
                    entity.getNomeArquivo(),
                    entity.getHashSha256(),
                    entity.getQuantidadeRegistros(),
                    entity.getQuantidadeLiquidados(),
                    entity.getQuantidadeBaixados(),
                    entity.getQuantidadeRejeitados(),
                    entity.getValorTotal(),
                    entity.getStatus(),
                    duplicado,
                    entity.getConteudoArquivo(),
                    entity.getCriadoEm(),
                    entity.getProcessadoEm());
        }
    }
}
