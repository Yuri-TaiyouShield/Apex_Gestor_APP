package DTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record CaixaOperacaoConferenciaResponseDTO(
        Long idCaixaOperacao,
        Long empresaId,
        Long filialId,
        String filialCnpj,
        String status,
        String abertoPor,
        LocalDateTime abertoEm,
        String fechadoPor,
        LocalDateTime fechadoEm,
        BigDecimal totalEsperadoDinheiro,
        BigDecimal totalEsperadoPix,
        BigDecimal totalEsperadoCartao,
        BigDecimal totalEsperadoOutros,
        BigDecimal totalSuprimentos,
        BigDecimal totalSangrias,
        BigDecimal totalEstornos,
        BigDecimal totalConferidoDinheiro,
        BigDecimal totalConferidoPix,
        BigDecimal totalConferidoCartao,
        BigDecimal totalConferidoOutros,
        BigDecimal totalDiferenca,
        boolean conferenciaConfirmada,
        String justificativaFechamento,
        int quantidadeCaixasAbertos,
        int quantidadeCaixasFechados,
        List<String> impedimentosFechamento,
        List<CaixaSessaoResponseDTO> sessoes) {
}
