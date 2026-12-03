package Model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Data;

@Entity
@Table(name = "item_nota_fiscal")
@Data
public class ItemNotaFiscal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_item_nf")
    private Long idItemNf;
    @ManyToOne
    @JoinColumn(name = "nf_entrada_id", nullable = false)
    private NotaFiscalEntrada notaFiscal;
    @ManyToOne
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;
    @Column(nullable = false)
    private int quantidade;
    @Column(name = "valor_custo_unitario", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorCustoUnitario;

    @Column(name = "numero_item")
    private Integer numeroItem;
    @Column(name = "codigo_fornecedor", length = 60)
    private String codigoFornecedor;
    @Column(name = "descricao_xml", length = 160)
    private String descricaoXml;
    @Column(name = "ean_xml", length = 20)
    private String eanXml;
    @Column(length = 12)
    private String ncm;
    @Column(length = 12)
    private String cfop;
    @Column(name = "unidade_comercial", length = 20)
    private String unidadeComercial;
    @Column(name = "quantidade_comercial", precision = 14, scale = 4)
    private BigDecimal quantidadeComercial;
    @Column(name = "valor_unitario_comercial", precision = 14, scale = 4)
    private BigDecimal valorUnitarioComercial;
    @Column(name = "unidade_tributavel", length = 20)
    private String unidadeTributavel;
    @Column(name = "quantidade_tributavel", precision = 14, scale = 4)
    private BigDecimal quantidadeTributavel;
    @Column(name = "unidade_estoque", length = 20)
    private String unidadeEstoque;
    @Column(name = "fator_conversao", nullable = false, precision = 14, scale = 4)
    private BigDecimal fatorConversao = BigDecimal.ONE;
    @Column(name = "quantidade_estoque_efetivada")
    private Integer quantidadeEstoqueEfetivada;
    @Column(name = "valor_produtos_item", precision = 12, scale = 2)
    private BigDecimal valorProdutosItem;
    @Column(name = "valor_desconto_item", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorDescontoItem = BigDecimal.ZERO;
    @Column(name = "valor_frete_item", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorFreteItem = BigDecimal.ZERO;
    @Column(name = "valor_seguro_item", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorSeguroItem = BigDecimal.ZERO;
    @Column(name = "valor_outros_item", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorOutrosItem = BigDecimal.ZERO;
    @Column(name = "valor_ipi_item", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorIpiItem = BigDecimal.ZERO;
    @Column(name = "valor_icms_st_item", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorIcmsStItem = BigDecimal.ZERO;
    @Column(name = "custo_aquisicao_total", precision = 12, scale = 2)
    private BigDecimal custoAquisicaoTotal;
    @Column(name = "custo_unitario_efetivo", precision = 14, scale = 4)
    private BigDecimal custoUnitarioEfetivo;
    @Column(name = "nivel_reconhecimento", length = 30)
    private String nivelReconhecimento;
    @Column(name = "produto_criado_na_entrada", nullable = false)
    private boolean produtoCriadoNaEntrada = false;
}
