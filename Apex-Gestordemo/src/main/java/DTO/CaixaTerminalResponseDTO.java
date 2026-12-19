package DTO;

import java.time.LocalDateTime;

public record CaixaTerminalResponseDTO(
        Long idCaixaTerminal,
        Long empresaId,
        Long filialId,
        String codigo,
        String nome,
        int status,
        LocalDateTime criadoEm,
        boolean possuiSessaoAberta,
        String operadorAtualLogin) {
}
