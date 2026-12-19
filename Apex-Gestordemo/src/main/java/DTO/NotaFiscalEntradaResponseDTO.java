package DTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record NotaFiscalEntradaResponseDTO(
        Long idNfEntrada,
        String numero,
        String serie,
        Long fornecedorId,
        String fornecedorNome,
        LocalDateTime dataEmissao,
        LocalDateTime dataEntrada,
        BigDecimal valorTotal,
        Long empresaId,
        Long filialId,
        List<ItemDTO> itens,
        String chaveAcesso,
        String cnpjEmitente,
        String cnpjDestinatario,
        String naturezaOperacao,
        BigDecimal valorProdutos,
        BigDecimal valorFrete,
        BigDecimal valorSeguro,
        BigDecimal valorDesconto,
        BigDecimal outrasDespesas,
        BigDecimal valorIpi,
        BigDecimal valorIcmsSt,
        String statusImportacao,
        boolean sefazVerificada,
        String usuarioImportacao,
        String usuarioEfetivacao) {

    public NotaFiscalEntradaResponseDTO(Long idNfEntrada, String numero, String serie,
            Long fornecedorId, String fornecedorNome, LocalDateTime dataEmissao,
            LocalDateTime dataEntrada, BigDecimal valorTotal, Long empresaId, Long filialId,
            List<ItemDTO> itens) {
        this(idNfEntrada, numero, serie, fornecedorId, fornecedorNome, dataEmissao, dataEntrada,
                valorTotal, empresaId, filialId, itens, null, null, null, null,
                valorTotal, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, "EFETIVADA", false, null, null);
    }

    public record ItemDTO(
            Long idItemNf,
            Long produtoId,
            String produtoDescricao,
            BigDecimal quantidade,
            BigDecimal valorCustoUnitario,
            String codigoFornecedor,
            String unidadeComercial,
            BigDecimal quantidadeComercial,
            BigDecimal fatorConversao,
            BigDecimal quantidadeEstoqueEfetivada,
            BigDecimal custoAquisicaoTotal,
            BigDecimal custoUnitarioEfetivo,
            String nivelReconhecimento) {

        public ItemDTO(Long idItemNf, Long produtoId, String produtoDescricao,
                BigDecimal quantidade, BigDecimal valorCustoUnitario) {
            this(idItemNf, produtoId, produtoDescricao, quantidade, valorCustoUnitario,
                    null, null, null, BigDecimal.ONE, quantidade, null, valorCustoUnitario, null);
        }
    }
}
