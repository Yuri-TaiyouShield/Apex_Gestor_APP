package Repository;

import Model.Produto;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface ProdutoRepository extends JpaRepository<Produto, Long> {

    List<Produto> findByEmpresaIdAndFilialIdOrderByDescricaoAsc(Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Produto> findByIdProdutoAndEmpresaIdAndFilialId(Long idProduto, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Produto> findLockedByIdProdutoAndEmpresaIdAndFilialId(Long idProduto, Long empresaId, Long filialId);

    Optional<Produto> findFirstByIdProdutoAndEmpresaIdAndFilialId(Long idProduto, Long empresaId, Long filialId);

    Optional<ProdutoSkuProjection> findProjectedByIdProdutoAndEmpresaIdAndFilialId(
            Long idProduto, Long empresaId, Long filialId);

    Optional<ProdutoSkuProjection> findProjectedByCodigoInternoAndEmpresaIdAndFilialId(
            String codigoInterno, Long empresaId, Long filialId);

    List<ProdutoSkuProjection> findAllProjectedByCodigoBarrasAndEmpresaIdAndFilialId(
            String codigoBarras, Long empresaId, Long filialId);

    interface ProdutoSkuProjection {
        Long getIdProduto();
        String getCodigoInterno();
        String getCodigoBarras();
    }

    Optional<Produto> findByCodigoBarrasAndEmpresaIdAndFilialId(String codigoBarras, Long empresaId, Long filialId);

    List<Produto> findAllByCodigoBarrasAndEmpresaIdAndFilialId(String codigoBarras, Long empresaId, Long filialId);

    Optional<Produto> findByCodigoInternoAndEmpresaIdAndFilialId(String codigoInterno, Long empresaId, Long filialId);

    boolean existsByCodigoInternoAndEmpresaIdAndFilialId(String codigoInterno, Long empresaId, Long filialId);

    long countByEmpresaIdAndFilialId(Long empresaId, Long filialId);

    List<Produto> findByIdProdutoInAndEmpresaIdAndFilialId(
            java.util.Collection<Long> ids, Long empresaId, Long filialId);
}
