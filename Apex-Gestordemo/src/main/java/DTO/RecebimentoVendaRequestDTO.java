package DTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RecebimentoVendaRequestDTO(
        List<@Valid PagamentoDTO> pagamentos,
        Long formaPagamentoId,
        @DecimalMin("0.01") BigDecimal valorRecebido,
        @Min(1) Integer numeroParcelas,
        Boolean permitirSaldoPendente,
        LocalDate dataVencimentoSaldo,
        @Min(1) Integer parcelasSaldoPendente,
        @Size(max = 255) String observacaoRecebimento) {

    public RecebimentoVendaRequestDTO(Long formaPagamentoId, BigDecimal valorRecebido, Integer numeroParcelas) {
        this(List.of(), formaPagamentoId, valorRecebido, numeroParcelas, false, null, 1, null);
    }

    public RecebimentoVendaRequestDTO(List<PagamentoDTO> pagamentos, Long formaPagamentoId, BigDecimal valorRecebido,
            Integer numeroParcelas) {
        this(pagamentos, formaPagamentoId, valorRecebido, numeroParcelas, false, null, 1, null);
    }

    public record PagamentoDTO(
            @NotNull Long formaPagamentoId,
            @NotNull @DecimalMin("0.01") BigDecimal valor,
            @Min(1) Integer numeroParcelas,
            Long creditoId,
            @DecimalMin("0.00") BigDecimal taxaPercentual,
            @Size(max = 40) String bandeira,
            @Size(max = 80) String codigoAutorizacao,
            @Size(max = 80) String nsu,
            LocalDate dataVencimento,
            @Size(max = 255) String observacao) {

        public PagamentoDTO(Long formaPagamentoId, BigDecimal valor, Integer numeroParcelas, Long creditoId) {
            this(formaPagamentoId, valor, numeroParcelas, creditoId, null, null, null, null, null, null);
        }
    }
}
