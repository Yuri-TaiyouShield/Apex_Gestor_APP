package DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FilialRequestDTO(
        @NotBlank @Size(max = 80) String nome,
        @NotBlank @Size(max = 30) String codigo,
        @NotBlank @Size(max = 18) String cnpj,
        @Size(max = 120) String razaoSocial,
        @Size(max = 120) String nomeFantasia,
        @Size(max = 20) String inscricaoEstadual,
        Boolean matriz,
        Integer status
) {
}
