package Model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Data;

@Entity
@Table(name = "formas_pagamento")
@Data
public class FormaPagamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_forma_pagamento")
    private Long idFormaPagamento;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String descricao;
    @Column(nullable = false, length = 50)
    private String nome;
    @Column(nullable = false)
    private int status;
    @Column(name = "tipo_pagamento", nullable = false)
    private int tipoPagamento;

    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(name = "filial_id")
    private Long filialId;

    @Column(name = "gera_recebivel", nullable = false)
    private boolean geraRecebivel = false;

    @Column(name = "baixa_automatica", nullable = false)
    private boolean baixaAutomatica = true;

    @Column(name = "permite_parcelamento", nullable = false)
    private boolean permiteParcelamento = false;

    @Column(name = "max_parcelas", nullable = false)
    private int maxParcelas = 1;

    @Column(name = "prazo_repasse_dias", nullable = false)
    private int prazoRepasseDias = 0;

    @Column(name = "taxa_percentual_padrao", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxaPercentualPadrao = BigDecimal.ZERO;

    @Column(name = "aceita_troco", nullable = false)
    private boolean aceitaTroco = false;

    @Column(name = "modalidade_padrao", length = 30)
    private String modalidadePadrao;
}
