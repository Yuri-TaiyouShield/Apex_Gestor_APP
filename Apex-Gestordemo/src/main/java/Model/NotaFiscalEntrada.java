package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import org.hibernate.envers.RelationTargetAuditMode;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Audited
@Table(name = "Nota_Fiscal_Entrada", uniqueConstraints = {
        @UniqueConstraint(name = "uk_nf_entrada_tenant_idempotency", columnNames = {"empresa_id", "filial_id", "idempotency_key"}),
        @UniqueConstraint(name = "uk_nf_entrada_tenant_natural", columnNames = {"empresa_id", "filial_id", "fornecedor_id", "numero", "serie"}),
        @UniqueConstraint(name = "uk_nf_entrada_tenant_chave", columnNames = {"empresa_id", "filial_id", "chave_acesso"})
}, indexes = {
        @Index(name = "idx_nf_entrada_tenant_entrada", columnList = "empresa_id, filial_id, data_entrada"),
        @Index(name = "idx_nf_entrada_classificacao", columnList = "empresa_id, filial_id, plano_conta_id, centro_custo_id")
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class NotaFiscalEntrada {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_nf_entrada")
    private Long idNfEntrada;
    @Column(nullable = false, length = 20)
    private String numero;
    @Column(length = 5)
    private String serie;
    @ManyToOne
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @JoinColumn(name = "fornecedor_id", nullable = false)
    private Fornecedor fornecedor;
    @Column(name = "data_emissao", nullable = false)
    private LocalDateTime dataEmissao;
    @Column(name = "data_entrada", nullable = false)
    private LocalDateTime dataEntrada;
    @Column(name = "data_competencia")
    private LocalDate dataCompetencia;
    @Column(name = "valor_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorTotal;
    @Column(name = "empresa_id")
    private Long empresaId;
    @Column(name = "filial_id")
    private Long filialId;
    @Column(name = "plano_conta_id")
    private Long planoContaId;
    @Column(name = "centro_custo_id")
    private Long centroCustoId;
    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;
    @Column(name = "idempotency_payload_hash", length = 64)
    private String idempotencyPayloadHash;

    @Column(name = "chave_acesso", length = 44)
    private String chaveAcesso;
    @Column(name = "xml_hash_sha256", length = 64)
    private String xmlHashSha256;
    @Column(name = "xml_original", columnDefinition = "LONGTEXT")
    private String xmlOriginal;
    @Column(name = "cnpj_emitente", length = 18)
    private String cnpjEmitente;
    @Column(name = "cnpj_destinatario", length = 18)
    private String cnpjDestinatario;
    @Column(name = "natureza_operacao", length = 120)
    private String naturezaOperacao;
    @Column(length = 10)
    private String modelo;
    @Column(name = "valor_produtos", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorProdutos = BigDecimal.ZERO;
    @Column(name = "valor_frete", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorFrete = BigDecimal.ZERO;
    @Column(name = "valor_seguro", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorSeguro = BigDecimal.ZERO;
    @Column(name = "valor_desconto", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorDesconto = BigDecimal.ZERO;
    @Column(name = "outras_despesas", nullable = false, precision = 12, scale = 2)
    private BigDecimal outrasDespesas = BigDecimal.ZERO;
    @Column(name = "valor_ipi", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorIpi = BigDecimal.ZERO;
    @Column(name = "valor_icms_st", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorIcmsSt = BigDecimal.ZERO;
    @Column(name = "status_importacao", nullable = false, length = 30)
    private String statusImportacao = "EFETIVADA";
    @Column(name = "sefaz_verificada", nullable = false)
    private boolean sefazVerificada = false;
    @Column(name = "usuario_importacao", length = 80)
    private String usuarioImportacao;
    @Column(name = "usuario_efetivacao", length = 80)
    private String usuarioEfetivacao;
    @Column(length = 500)
    private String observacoes;

    @Version
    @Column(nullable = false)
    private Long version;
    @NotAudited
    @OneToMany(mappedBy = "notaFiscal", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ItemNotaFiscal> itens;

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
        NotaFiscalEntrada that = (NotaFiscalEntrada) o;
        return getIdNfEntrada() != null && Objects.equals(getIdNfEntrada(), that.getIdNfEntrada());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
