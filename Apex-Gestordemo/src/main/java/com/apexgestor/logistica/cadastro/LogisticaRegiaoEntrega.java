package com.apexgestor.logistica.cadastro;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_regiao_entrega",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_regiao_cod", columnNames = {"empresa_id", "filial_id", "codigo"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaRegiaoEntrega {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_regiao_entrega")
    private Long idLogisticaRegiaoEntrega;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 40)
    private String codigo;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(length = 80)
    private String cidade;

    @Column(length = 2)
    private String uf;

    @Column(name = "cep_inicio", length = 10)
    private String cepInicio;

    @Column(name = "cep_fim", length = 10)
    private String cepFim;

    @Column(name = "valor_frete_base", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorFreteBase = BigDecimal.ZERO;

    @Column(name = "prazo_padrao_dias", nullable = false)
    private int prazoPadraoDias = 1;

    @Column(name = "capacidade_padrao_pedidos", nullable = false)
    private int capacidadePadraoPedidos = 20;

    @Column(name = "capacidade_padrao_peso_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal capacidadePadraoPesoKg = new BigDecimal("5000.0000");

    @Column(name = "capacidade_padrao_volume_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal capacidadePadraoVolumeM3 = new BigDecimal("30.000000");

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaRegiaoEntrega that)) return false;
        return idLogisticaRegiaoEntrega != null
                && Objects.equals(idLogisticaRegiaoEntrega, that.idLogisticaRegiaoEntrega);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
