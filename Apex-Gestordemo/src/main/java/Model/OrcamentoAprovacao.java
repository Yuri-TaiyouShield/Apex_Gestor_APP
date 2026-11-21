package Model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Data;

@Entity
@Table(
        name = "orcamento_aprovacao",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_orc_aprov_idemp",
                        columnNames = {"empresa_id", "orcamento_versao_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_orc_aprov_versao_data", columnList = "orcamento_versao_id, criado_em"),
                @Index(name = "idx_orc_aprov_tenant_idemp", columnList = "empresa_id, filial_id, orcamento_versao_id, idempotency_key")
        })
@Data
public class OrcamentoAprovacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orcamento_aprovacao")
    private Long idOrcamentoAprovacao;

    @Column(name = "orcamento_id", nullable = false)
    private Long orcamentoId;

    @Column(name = "orcamento_versao_id", nullable = false)
    private Long orcamentoVersaoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AcaoOrcamentoAprovacao acao;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_anterior", nullable = false, length = 24)
    private StatusVersaoOrcamento statusAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_novo", nullable = false, length = 24)
    private StatusVersaoOrcamento statusNovo;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "usuario_login", nullable = false, length = 80)
    private String usuarioLogin;

    @Column(name = "papel_usuario", length = 40)
    private String papelUsuario;

    @Column(length = 600)
    private String parecer;

    @Column(name = "autoaprovacao_unipessoal", nullable = false)
    private boolean autoaprovacaoUnipessoal = false;

    @Column(name = "snapshot_hash", length = 64)
    private String snapshotHash;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @PrePersist
    void prePersist() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }
}
