package DTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record NfeXmlPreviewResponseDTO(
        String chaveAcesso,
        String xmlHashSha256,
        String numero,
        String serie,
        String modelo,
        String naturezaOperacao,
        LocalDateTime dataEmissao,
        String cnpjDestinatario,
        String razaoSocialDestinatario,
        String filialAtivaCnpj,
        boolean destinatarioCompativel,
        boolean notaDuplicada,
        boolean sefazVerificada,
        String avisoSefaz,
        List<String> avisos,
        List<String> impedimentos,
        NfeXmlFornecedorPreviewDTO fornecedor,
        BigDecimal valorProdutos,
        BigDecimal valorFrete,
        BigDecimal valorSeguro,
        BigDecimal valorDesconto,
        BigDecimal outrasDespesas,
        BigDecimal valorIpi,
        BigDecimal valorIcmsSt,
        BigDecimal valorTotal,
        int totalItens,
        int itensDePara,
        int itensEan,
        int itensNovos,
        int itensRevisao,
        List<NfeXmlItemPreviewDTO> itens,
        List<NfeXmlDuplicataDTO> duplicatas,
        String xmlOriginal) {
}
