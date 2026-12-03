package DTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record CaixaSessaoResponseDTO(
        Long idCaixaSessao,
        String operadorLogin,
        Long empresaId,
        Long filialId,
        String status,
        BigDecimal saldoInicial,
        BigDecimal totalVendas,
        BigDecimal totalSuprimentos,
        BigDecimal totalSangrias,
        BigDecimal saldoAtual,
        BigDecimal saldoFinal,
        BigDecimal saldoInformado,
        BigDecimal diferencaFechamento,
        LocalDateTime abertoEm,
        LocalDateTime fechadoEm,
        List<CaixaMovimentacaoResponseDTO> movimentacoes,
        List<CaixaFormaPagamentoResumoDTO> resumoPagamentos,
        Long operacaoFilialId,
        Long terminalId,
        String terminalNome,
        String abertoPor,
        String fechadoPor,
        BigDecimal valorTrocoInicial,
        BigDecimal totalVendasDinheiro,
        BigDecimal totalVendasPix,
        BigDecimal totalVendasCartao,
        BigDecimal totalVendasOutros,
        BigDecimal totalEstornos,
        BigDecimal conferidoDinheiro,
        BigDecimal conferidoPix,
        BigDecimal conferidoCartao,
        BigDecimal conferidoOutros,
        boolean conferenciaConfirmada,
        String justificativaFechamento,
        String observacaoAbertura) {

    public CaixaSessaoResponseDTO(
            Long idCaixaSessao,
            String operadorLogin,
            Long empresaId,
            Long filialId,
            String status,
            BigDecimal saldoInicial,
            BigDecimal totalVendas,
            BigDecimal totalSuprimentos,
            BigDecimal totalSangrias,
            BigDecimal saldoAtual,
            BigDecimal saldoFinal,
            BigDecimal saldoInformado,
            BigDecimal diferencaFechamento,
            LocalDateTime abertoEm,
            LocalDateTime fechadoEm,
            List<CaixaMovimentacaoResponseDTO> movimentacoes,
            List<CaixaFormaPagamentoResumoDTO> resumoPagamentos) {
        this(idCaixaSessao, operadorLogin, empresaId, filialId, status, saldoInicial, totalVendas,
                totalSuprimentos, totalSangrias, saldoAtual, saldoFinal, saldoInformado, diferencaFechamento,
                abertoEm, fechadoEm, movimentacoes, resumoPagamentos,
                null, null, null, operadorLogin, null, BigDecimal.ZERO,
                totalVendas, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                null, null, null, null, false, null, null);
    }
}
