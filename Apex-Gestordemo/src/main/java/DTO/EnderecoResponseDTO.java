package DTO;

import java.math.BigDecimal;

public record EnderecoResponseDTO(
        Long idEndereco,
        String estado,
        String cidade,
        String cep,
        String bairro,
        String logradouro,
        String uf,
        String numero,
        String complemento,
        Long empresaId,
        Long filialId,
        String referencia,
        String instrucoesAcesso,
        Long regiaoEntregaId,
        Boolean padraoEntrega,
        BigDecimal latitude,
        BigDecimal longitude) {

    public EnderecoResponseDTO(
            Long idEndereco,
            String estado,
            String cidade,
            String cep,
            String bairro,
            String logradouro,
            String uf,
            String numero,
            String complemento,
            Long empresaId,
            Long filialId) {
        this(idEndereco, estado, cidade, cep, bairro, logradouro, uf, numero, complemento,
                empresaId, filialId, null, null, null, Boolean.FALSE, null, null);
    }
}
