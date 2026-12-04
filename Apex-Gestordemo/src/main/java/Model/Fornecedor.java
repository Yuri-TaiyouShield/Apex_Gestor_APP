package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Audited
@Table(name = "fornecedor", uniqueConstraints = {
    @UniqueConstraint(name = "uk_fornecedor_tenant_cnpj", columnNames = {"empresa_id", "filial_id", "cnpj"})})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class Fornecedor {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_fornecedor")
    private Long idFornecedor;
    @Column(nullable = false)
    private int status;
    @Column(name = "razao_social", nullable = false, length = 100)
    private String razaoSocial;
    @Column(name = "nome_fantasia", nullable = false, length = 45)
    private String nomeFantasia;
    @Column(nullable = false, length = 18)
    private String cnpj;
    @Column(name = "inscricao_estadual", length = 20)
    private String inscricaoEstadual;
    @Column(length = 120)
    private String email;
    @Column(length = 15)
    private String celular;
    @Column(name = "situacao_fiscal", length = 60)
    private String situacaoFiscal;
    @Column(name = "condicoes_pagamento", length = 255)
    private String condicoesPagamento;
    @Column(name = "dados_bancarios", length = 255)
    private String dadosBancarios;
    @Column(length = 500)
    private String observacoes;
    @Column(name = "empresa_id")
    private Long empresaId;
    @Column(name = "filial_id")
    private Long filialId;
    @Column(name = "data_cadastro", nullable = false)
    private LocalDateTime dataCadastro;
    @Column(nullable = false, length = 15)
    private String telefone;
    @OneToOne(cascade = CascadeType.ALL)
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    @JoinColumn(name = "endereco_id", referencedColumnName = "id_endereco", nullable = false)
    private Endereco endereco;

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
        Fornecedor that = (Fornecedor) o;
        return getIdFornecedor() != null && Objects.equals(getIdFornecedor(), that.getIdFornecedor());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
