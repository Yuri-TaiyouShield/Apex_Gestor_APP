package Repository;

import Model.VendaPagamento;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VendaPagamentoRepository extends JpaRepository<VendaPagamento, Long> {

    List<VendaPagamento> findByVendaEmpresaIdAndVendaFilialId(Long empresaId, Long filialId);

    Optional<VendaPagamento> findByIdVendaPagamentoAndVendaEmpresaIdAndVendaFilialId(
            Long idVendaPagamento, Long empresaId, Long filialId);

    Optional<VendaPagamento> findFirstByVendaIdVendaAndFormaPagamentoIdFormaPagamentoAndVendaEmpresaIdAndVendaFilialIdOrderByOrdemAsc(
            Long vendaId, Long formaPagamentoId, Long empresaId, Long filialId);

    @EntityGraph(attributePaths = "formaPagamento")
    List<VendaPagamento> findByVendaCaixaSessaoIdAndVendaEmpresaIdAndVendaFilialId(
            Long caixaSessaoId, Long empresaId, Long filialId);

    @EntityGraph(attributePaths = "formaPagamento")
    List<VendaPagamento> findByVendaIdVendaAndVendaEmpresaIdAndVendaFilialIdOrderByOrdemAsc(
            Long vendaId, Long empresaId, Long filialId);
}
