package DTO;

import java.time.LocalDateTime;

public record FilialResponseDTO(
        Long idFilial,
        Long empresaId,
        String nome,
        String codigo,
        String cnpj,
        String razaoSocial,
        String nomeFantasia,
        String inscricaoEstadual,
        boolean matriz,
        int status,
        LocalDateTime criadoEm
) {
}
