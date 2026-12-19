package Repository;

import Model.EstoqueMovimentacao;
import Model.TipoMovimentacaoEstoque;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface EstoqueMovimentacaoRepository extends JpaRepository<EstoqueMovimentacao, Long> {

    Optional<EstoqueMovimentacaoLinkProjection> findProjectedByIdMovimentacaoAndEmpresaIdAndFilialId(
            Long idMovimentacao,
            Long empresaId,
            Long filialId);

    interface EstoqueMovimentacaoLinkProjection {
        Long getIdMovimentacao();
        TipoMovimentacaoEstoque getTipo();
        Long getMovimentacaoRelacionadaId();
    }

    Optional<EstoqueMovimentacao> findByIdMovimentacaoAndEmpresaIdAndFilialId(
            Long idMovimentacao,
            Long empresaId,
            Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EstoqueMovimentacao> findWithLockByIdMovimentacaoAndEmpresaIdAndFilialId(
            Long idMovimentacao,
            Long empresaId,
            Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EstoqueMovimentacao> findWithLockByIdMovimentacaoAndEmpresaId(
            Long idMovimentacao,
            Long empresaId);

    List<EstoqueMovimentacao> findByProdutoIdProdutoOrderByCriadoEmDesc(Long produtoId);

    List<EstoqueMovimentacao> findByProdutoIdProdutoAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
            Long produtoId,
            Long empresaId,
            Long filialId);

    List<EstoqueMovimentacao> findByEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            Long empresaId,
            Long filialId);

    List<EstoqueMovimentacao> findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmAsc(
            Long empresaId,
            Long filialId,
            LocalDateTime inicio,
            LocalDateTime fim);
}
