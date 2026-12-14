package com.apexgestor.logistica.ordem;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_ordem_entrega",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_ordem_numero", columnNames = {"empresa_id", "filial_id", "numero_ordem"}),
                @UniqueConstraint(name = "uk_log_ordem_idemp", columnNames = {"empresa_id", "idempotency_key"}),
                @UniqueConstraint(name = "uk_log_ordem_qr_hash", columnNames = {"empresa_id", "qr_token_hash"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaOrdemEntrega {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_ordem_entrega")
    private Long idLogisticaOrdemEntrega;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "numero_ordem", nullable = false, length = 40)
    private String numeroOrdem;

    @Column(name = "qr_token_hash", nullable = false, length = 64)
    private String qrTokenHash;

    @Column(name = "qr_token_salt", nullable = false, length = 64)
    private String qrTokenSalt;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "agendamento_id")
    private Long agendamentoId;

    @Column(name = "separacao_lote_id")
    private Long separacaoLoteId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "endereco_entrega_id")
    private Long enderecoEntregaId;

    @Column(name = "regiao_id")
    private Long regiaoId;

    @Column(name = "rota_id")
    private Long rotaId;

    @Column(name = "janela_id")
    private Long janelaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrdemEntregaStatus status = OrdemEntregaStatus.PENDENTE;

    @Column(name = "cliente_nome", length = 160)
    private String clienteNome;

    @Column(name = "cliente_documento", length = 24)
    private String clienteDocumento;

    @Column(name = "destinatario_nome", length = 120)
    private String destinatarioNome;

    @Column(name = "destinatario_telefone", length = 24)
    private String destinatarioTelefone;

    @Column(name = "endereco_entrega_resumo", length = 500)
    private String enderecoEntregaResumo;

    @Column(name = "endereco_referencia", length = 160)
    private String enderecoReferencia;

    @Column(name = "endereco_instrucoes_acesso", length = 255)
    private String enderecoInstrucoesAcesso;

    @Column(name = "transporte_resumo", length = 255)
    private String transporteResumo;

    @Column(name = "peso_total_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoTotalKg = BigDecimal.ZERO;

    @Column(name = "volume_total_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeTotalM3 = BigDecimal.ZERO;

    @Column(name = "quantidade_volumes", nullable = false)
    private int quantidadeVolumes = 1;

    @Column(name = "valor_frete", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorFrete = BigDecimal.ZERO;

    @Column(name = "data_programada")
    private LocalDate dataProgramada;

    @Column(name = "janela_nome", length = 80)
    private String janelaNome;

    @Column(name = "observacao_motorista", length = 500)
    private String observacaoMotorista;

    @Column(name = "instrucoes_manuseio", length = 500)
    private String instrucoesManuseio;

    @Column(name = "observacoes_internas", length = 500)
    private String observacoesInternas;

    @Column(name = "reimpressoes_count", nullable = false)
    private int reimpressoesCount = 0;

    @Column(name = "emitida_em", nullable = false)
    private LocalDateTime emitidaEm;

    @Column(name = "emitida_por_usuario_id")
    private Long emitidaPorUsuarioId;

    @Column(name = "emitida_por", length = 80)
    private String emitidaPor;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (criadoEm == null) {
            criadoEm = now;
        }
        if (emitidaEm == null) {
            emitidaEm = now;
        }
        if (status == null) {
            status = OrdemEntregaStatus.PENDENTE;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaOrdemEntrega that)) return false;
        return idLogisticaOrdemEntrega != null
                && Objects.equals(idLogisticaOrdemEntrega, that.idLogisticaOrdemEntrega);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
