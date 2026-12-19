package Model;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
@Getter
@Setter
@EqualsAndHashCode
@ToString
public class VendaPagamentoId implements Serializable {

    @Column(name = "venda_id")
    private Long vendaId;
    @Column(name = "forma_pagamento_id")
    private Long formaPagamentoId;

    public VendaPagamentoId() {
    }

    public VendaPagamentoId(Long vendaId, Long formaPagamentoId) {
        this.vendaId = vendaId;
        this.formaPagamentoId = formaPagamentoId;
    }
}
