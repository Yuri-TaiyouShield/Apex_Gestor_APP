package com.apexgestor.comercial.crediario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "crediario_bloqueio_auditoria",
        indexes = {
                @Index(name = "idx_cred_bloq_aud_tenant", columnList = "empresa_id, filial_id, cliente_id, registrado_em")
        })
public class CrediarioBloqueioAuditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bloqueio_auditoria")
    private Long idBloqueioAuditoria;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(nullable = false, length = 20)
    private String acao;

    @Column(nullable = false, length = 255)
    private String motivo;

    @Column(name = "usuario_login", nullable = false, length = 80)
    private String usuarioLogin;

    @Column(name = "registrado_em", nullable = false)
    private LocalDateTime registradoEm;

    @PrePersist
    void onCreate() {
        if (registradoEm == null) {
            registradoEm = LocalDateTime.now();
        }
    }

    public Long getIdBloqueioAuditoria() {
        return idBloqueioAuditoria;
    }

    public void setIdBloqueioAuditoria(Long idBloqueioAuditoria) {
        this.idBloqueioAuditoria = idBloqueioAuditoria;
    }

    public Long getEmpresaId() {
        return empresaId;
    }

    public void setEmpresaId(Long empresaId) {
        this.empresaId = empresaId;
    }

    public Long getFilialId() {
        return filialId;
    }

    public void setFilialId(Long filialId) {
        this.filialId = filialId;
    }

    public Long getClienteId() {
        return clienteId;
    }

    public void setClienteId(Long clienteId) {
        this.clienteId = clienteId;
    }

    public String getAcao() {
        return acao;
    }

    public void setAcao(String acao) {
        this.acao = acao;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public String getUsuarioLogin() {
        return usuarioLogin;
    }

    public void setUsuarioLogin(String usuarioLogin) {
        this.usuarioLogin = usuarioLogin;
    }

    public LocalDateTime getRegistradoEm() {
        return registradoEm;
    }

    public void setRegistradoEm(LocalDateTime registradoEm) {
        this.registradoEm = registradoEm;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CrediarioBloqueioAuditoria that)) {
            return false;
        }
        return idBloqueioAuditoria != null && Objects.equals(idBloqueioAuditoria, that.idBloqueioAuditoria);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
