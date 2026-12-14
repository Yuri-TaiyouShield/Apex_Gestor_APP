package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import org.hibernate.envers.RelationTargetAuditMode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Audited
@Table(name = "venda", indexes = {
    @Index(name = "idx_venda_status_data", columnList = "status, data_venda"),
    @Index(name = "idx_venda_cliente", columnList = "cliente_id"),
    @Index(name = "idx_venda_usuario", columnList = "usuario_id"),
    @Index(name = "idx_venda_idempotency", columnList = "empresa_id, filial_id, idempotency_key"),
    @Index(name = "idx_venda_recebimento_idempotency", columnList = "empresa_id, filial_id, recebimento_idempotency_key"),
    @Index(name = "idx_venda_tenant_data_status", columnList = "empresa_id, filial_id, data_venda, status"),
    @Index(name = "idx_venda_classificacao", columnList = "empresa_id, filial_id, plano_conta_id, centro_custo_id")
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class Venda {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venda")
    private Long idVenda;
    @ManyToOne
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;
    @ManyToOne
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;
    @Column(nullable = false)
    private int status;
    @Enumerated(EnumType.STRING)
    @Column(name = "status_operacional", length = 24)
    private VendaStatus statusOperacional;
    @Column(name = "numero_venda", length = 40)
    private String numeroVenda;
    @Column(name = "valor_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorTotal;
    @Column(name = "valor_bruto", precision = 12, scale = 2)
    private BigDecimal valorBruto;
    @Column(precision = 10, scale = 2)
    private BigDecimal desconto;
    @Column(name = "desconto_tipo", length = 20)
    private String descontoTipo;
    @Column(name = "desconto_percentual", precision = 7, scale = 4)
    private BigDecimal descontoPercentual;
    @Column(name = "motivo_desconto", length = 255)
    private String motivoDesconto;
    @Column(columnDefinition = "TEXT")
    private String observacao;
    @Column(name = "observacao_entrega", columnDefinition = "TEXT")
    private String observacaoEntrega;
    @Column(name = "valor_frete", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorFrete = BigDecimal.ZERO;
    @Column(name = "tipo_entrega", length = 30)
    private String tipoEntrega;
    @Column(name = "endereco_entrega_id")
    private Long enderecoEntregaId;
    @Column(name = "observacao_financeira", columnDefinition = "TEXT")
    private String observacaoFinanceira;
    @Column(name = "valor_pago_parcial", precision = 12, scale = 2)
    private BigDecimal valorPagoParcial;
    @Column(name = "valor_saldo_pendente", precision = 12, scale = 2)
    private BigDecimal valorSaldoPendente;
    @Column(name = "empresa_id")
    private Long empresaId;
    @Column(name = "filial_id")
    private Long filialId;
    @Column(name = "caixa_sessao_id")
    private Long caixaSessaoId;
    @Column(name = "condicao_pagamento_id")
    private Long condicaoPagamentoId;
    @Column(name = "forma_pagamento_real_id")
    private Long formaPagamentoRealId;
    @Column(name = "valor_recebido", precision = 12, scale = 2)
    private BigDecimal valorRecebido;
    @Column(precision = 12, scale = 2)
    private BigDecimal troco;
    @Column(precision = 12, scale = 2)
    private BigDecimal diferenca;
    @Column(name = "enviado_caixa_em")
    private LocalDateTime enviadoCaixaEm;
    @Column(name = "recebido_caixa_em")
    private LocalDateTime recebidoCaixaEm;
    @Column(name = "finalizado_em")
    private LocalDateTime finalizadoEm;
    @Column(name = "motivo_recusa", length = 255)
    private String motivoRecusa;
    @Column(name = "motivo_cancelamento", length = 255)
    private String motivoCancelamento;
    @Column(name = "venda_original_id")
    private Long vendaOriginalId;
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_devolucao", length = 16)
    private TipoDevolucao tipoDevolucao;
    @Column(name = "motivo_devolucao", length = 255)
    private String motivoDevolucao;
    @Column(name = "estoque_movimentado", nullable = false)
    private boolean estoqueMovimentado;
    @Transient
    private boolean reservarEstoque;
    @Version
    @Column(nullable = false)
    private Long version;
    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;
    @Column(name = "idempotency_payload_hash", length = 64)
    private String idempotencyPayloadHash;
    @Column(name = "recebimento_idempotency_key", length = 128)
    private String recebimentoIdempotencyKey;
    @Column(name = "recebimento_idempotency_payload_hash", length = 64)
    private String recebimentoIdempotencyPayloadHash;
    @Column(name = "data_venda", nullable = false)
    private LocalDateTime dataVenda;
    @Column(name = "data_competencia")
    private LocalDate dataCompetencia;
    @Column(name = "data_emissao")
    private LocalDate dataEmissao;
    @Column(name = "plano_conta_id")
    private Long planoContaId;
    @Column(name = "centro_custo_id")
    private Long centroCustoId;
    @OneToMany(mappedBy = "venda", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProdutoVenda> itens;
    @OneToMany(mappedBy = "venda", cascade = CascadeType.ALL, orphanRemoval = true)
    @NotAudited
    private List<VendaPagamento> pagamentos;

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
        Venda that = (Venda) o;
        return getIdVenda() != null && Objects.equals(getIdVenda(), that.getIdVenda());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
