package Repository;

import Model.CreditoMovimentacao;
import Model.CreditoMovimentoTipo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditoMovimentacaoRepository extends JpaRepository<CreditoMovimentacao, Long> {
    List<CreditoMovimentacao> findByCreditoIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            Long creditoId, Long empresaId, Long filialId);

    List<CreditoMovimentacao> findByVendaIdAndEmpresaIdAndFilialIdAndTipo(
            Long vendaId, Long empresaId, Long filialId, CreditoMovimentoTipo tipo);
}
