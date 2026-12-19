package DTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record NfeXmlEfetivacaoRequestDTO(
        @NotBlank @Size(max = 44) String chaveAcesso,
        @NotBlank @Size(max = 5_500_000) String xmlOriginal,
        @NotBlank @Size(max = 20) String numero,
        @Size(max = 5) String serie,
        @Size(max = 10) String modelo,
        @Size(max = 120) String naturezaOperacao,
        LocalDateTime dataEmissao,
        @NotBlank @Size(max = 18) String cnpjEmitente,
        @NotBlank @Size(max = 18) String cnpjDestinatario,
        Long fornecedorId,
        @Valid FornecedorNovoDTO fornecedorNovo,
        BigDecimal valorProdutos,
        BigDecimal valorFrete,
        BigDecimal valorSeguro,
        BigDecimal valorDesconto,
        BigDecimal outrasDespesas,
        BigDecimal valorIpi,
        BigDecimal valorIcmsSt,
        BigDecimal valorTotal,
        Boolean gerarContasPagar,
        Long categoriaContaPagarId,
        @Size(max = 500) String observacoes,
        List<@Valid NfeXmlDuplicataDTO> duplicatas,
        @NotEmpty List<@Valid NfeXmlItemEfetivacaoDTO> itens) {

    public record FornecedorNovoDTO(
            @NotBlank @Size(max = 100) String razaoSocial,
            @Size(max = 45) String nomeFantasia,
            @NotBlank @Size(max = 18) String cnpj,
            @Size(max = 20) String inscricaoEstadual,
            @Size(max = 15) String telefone,
            @Size(max = 9) String cep,
            @Size(max = 100) String logradouro,
            @Size(max = 10) String numero,
            @Size(max = 100) String complemento,
            @Size(max = 100) String bairro,
            @Size(max = 45) String cidade,
            @Size(max = 2) String uf) {
    }
}
