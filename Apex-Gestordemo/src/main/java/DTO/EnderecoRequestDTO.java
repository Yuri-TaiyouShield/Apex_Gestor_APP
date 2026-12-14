package DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record EnderecoRequestDTO(
        String estado,
        String cidade,
        @NotBlank @Size(max = 9) String cep,
        String bairro,
        String logradouro,
        @Size(max = 2) String uf,
        String numero,
        String complemento,
        @Size(max = 160) String referencia,
        @Size(max = 255) String instrucoesAcesso,
        Long regiaoEntregaId,
        Boolean padraoEntrega,
        BigDecimal latitude,
        BigDecimal longitude) {

    public EnderecoRequestDTO(
            String estado,
            String cidade,
            String cep,
            String bairro,
            String logradouro,
            String uf,
            String numero,
            String complemento) {
        this(estado, cidade, cep, bairro, logradouro, uf, numero, complemento,
                null, null, null, null, null, null);
    }
}
