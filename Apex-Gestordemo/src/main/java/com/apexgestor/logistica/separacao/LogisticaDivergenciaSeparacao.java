package com.apexgestor.logistica.separacao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_divergencia_separacao")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaDivergenciaSeparacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_divergencia_separacao")
    private Long idLogisticaDivergenciaSeparacao;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "lote_id", nullable = false)
    private Long loteId;

    @Column(name = "separacao_item_id", nullable = false)
    private Long separacaoItemId;

    @Column(name = "conferencia_id")
    private Long conferenciaId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "tipo_divergencia", nullable = false, length = 40)
    private String tipoDivergencia;

    @Column(name = "quantidade_esperada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeEsperada;

    @Column(name = "quantidade_encontrada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeEncontrada;

    @Column(name = "quantidade_diferenca", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeDiferenca;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_resolucao", nullable = false, length = 30)
    private DivergenciaResolucaoStatus statusResolucao = DivergenciaResolucaoStatus.PENDENTE;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private EncaminhamentoDivergencia encaminhamento;

    @Column(nullable = false, length = 255)
    private String motivo;

    @Column(name = "justificativa_resolucao", length = 255)
    private String justificativaResolucao;

    @Column(name = "codigo_barras_lido", length = 64)
    private String codigoBarrasLido;

    @Column(name = "resolvido_por", length = 80)
    private String resolvidoPor;

    @Column(name = "resolvido_em")
    private LocalDateTime resolvidoEm;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaDivergenciaSeparacao that)) return false;
        return idLogisticaDivergenciaSeparacao != null
                && Objects.equals(idLogisticaDivergenciaSeparacao, that.idLogisticaDivergenciaSeparacao);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
