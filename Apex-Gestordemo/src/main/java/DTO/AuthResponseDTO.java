package DTO;

import java.time.Instant;
import java.util.List;

public record AuthResponseDTO(
        String accessToken,
        String refreshToken,
        Instant expiresAt,
        String tokenType,
        Long usuarioId,
        String nome,
        String login,
        List<String> roles,
        Long empresaId,
        Long filialId,
        String filialNome,
        String filialCnpj
) {
    public AuthResponseDTO(
            String accessToken,
            String refreshToken,
            Instant expiresAt,
            String tokenType,
            Long usuarioId,
            String nome,
            String login,
            List<String> roles) {
        this(accessToken, refreshToken, expiresAt, tokenType, usuarioId, nome, login, roles, null, null, null, null);
    }
}
