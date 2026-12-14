package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

@Entity
@Audited
@Table(name = "produtos", indexes = {
    @Index(name = "idx_produtos_status", columnList = "status"),
    @Index(name = "idx_produtos_descricao", columnList = "descricao"),
    @Index(name = "idx_produtos_codigo_barras", columnList = "codigo_barras"),
    @Index(name = "idx_produtos_tenant_status", columnList = "empresa_id, filial_id, status")
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class Produto {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_produto")
    private Long idProduto;
    @Column(nullable = false, length = 160)
    private String descricao;
    @Column(nullable = false, precision = 15, scale = 4)
    private BigDecimal custo; // Custo Médio
    @Column(name = "codigo_barras", length = 32)
    private String codigoBarras;
    @Column(name = "codigo_interno", length = 40)
    private String codigoInterno;
    @Column(name = "codigo_original", length = 60)
    private String codigoOriginal;
    @Column(length = 45)
    private String marca;
    @Column(length = 60)
    private String grupo;
    @Column(length = 60)
    private String subgrupo;
    @Column(name = "unidade_medida", length = 10)
    private String unidadeMedida;
    @Column(name = "unidade_compra", length = 10)
    private String unidadeCompra;
    @Column(name = "unidade_venda", length = 10)
    private String unidadeVenda;
    @Column(name = "fator_conversao_compra", nullable = false, precision = 18, scale = 6)
    private BigDecimal fatorConversaoCompra = BigDecimal.ONE;
    @Column(name = "permite_venda_fracionada", nullable = false)
    private boolean permiteVendaFracionada = false;
    @Column(name = "casas_decimais_quantidade", nullable = false)
    private int casasDecimaisQuantidade = 0;
    @Column(length = 40)
    private String embalagem;
    @Column(name = "data_aquisicao")
    private LocalDateTime dataAquisicao;
    @Column(name = "quantidade_estoque", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeEstoque = BigDecimal.ZERO;
    @Column(name = "quantidade_reservada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeReservada = BigDecimal.ZERO;
    @Column(name = "estoque_minimo", nullable = false, precision = 15, scale = 4)
    private BigDecimal estoqueMinimo = BigDecimal.ZERO;
    @Column(name = "valor_venda", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorVenda;
    @Column(precision = 10, scale = 2)
    private BigDecimal margem;
    @Column(length = 80)
    private String localizacao;
    @Column(name = "peso_bruto_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoBrutoKg = BigDecimal.ZERO;
    @Column(name = "peso_liquido_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoLiquidoKg = BigDecimal.ZERO;
    @Column(name = "volume_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeM3 = BigDecimal.ZERO;
    @Column(name = "altura_cm", nullable = false, precision = 10, scale = 2)
    private BigDecimal alturaCm = BigDecimal.ZERO;
    @Column(name = "largura_cm", nullable = false, precision = 10, scale = 2)
    private BigDecimal larguraCm = BigDecimal.ZERO;
    @Column(name = "comprimento_cm", nullable = false, precision = 10, scale = 2)
    private BigDecimal comprimentoCm = BigDecimal.ZERO;
    @Column(nullable = false)
    private boolean fragil = false;
    @Column(name = "exige_expedicao", nullable = false)
    private boolean exigeExpedicao = false;
    @Column(name = "disponivel_area_venda", nullable = false)
    private boolean disponivelAreaVenda = true;
    @Column(name = "controla_lote", nullable = false)
    private boolean controlaLote = false;
    @Column(name = "controla_serie", nullable = false)
    private boolean controlaSerie = false;
    @Column(name = "exige_validade", nullable = false)
    private boolean exigeValidade = false;
    @Column(name = "cuidados_especiais", length = 255)
    private String cuidadosEspeciais;
    @Column(name = "situacao_fiscal", length = 60)
    private String situacaoFiscal;
    @Column(length = 12)
    private String ncm;
    @Column(length = 12)
    private String cfop;
    @Column(precision = 7, scale = 2)
    private BigDecimal icms;
    @Column(precision = 7, scale = 2)
    private BigDecimal ipi;
    @Column(precision = 7, scale = 2)
    private BigDecimal pis;
    @Column(precision = 7, scale = 2)
    private BigDecimal cofins;
    @Column(length = 500)
    private String observacoes;
    @Column(name = "empresa_id")
    private Long empresaId;
    @Column(name = "filial_id")
    private Long filialId;
    @Column(nullable = false)
    private int status;

    @Version
    @Column(nullable = false)
    private Long version;
    @ManyToOne
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;
    @ManyToOne
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @Override
    public final boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null) {
            return false;
        }
        Class<?> oEffectiveClass = o instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : o.getClass();
        Class<?> thisEffectiveClass = this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : this.getClass();
        if (thisEffectiveClass != oEffectiveClass) {
            return false;
        }
        Produto that = (Produto) o;
        return getIdProduto() != null && Objects.equals(getIdProduto(), that.getIdProduto());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
