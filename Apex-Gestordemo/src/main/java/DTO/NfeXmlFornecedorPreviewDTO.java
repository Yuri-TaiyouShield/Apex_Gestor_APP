package DTO;

public record NfeXmlFornecedorPreviewDTO(
        boolean existente,
        Long fornecedorId,
        String cnpj,
        String razaoSocial,
        String nomeFantasia,
        String inscricaoEstadual,
        String telefone,
        String cep,
        String logradouro,
        String numero,
        String complemento,
        String bairro,
        String cidade,
        String uf) {
}
