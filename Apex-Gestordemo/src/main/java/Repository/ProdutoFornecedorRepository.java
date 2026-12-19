package Repository;

import Model.ProdutoFornecedor;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProdutoFornecedorRepository extends JpaRepository<ProdutoFornecedor, Long> {

    @EntityGraph(attributePaths = {"produto", "fornecedor"})
    Optional<ProdutoFornecedor> findByEmpresaIdAndFilialIdAndFornecedorIdFornecedorAndCodigoFornecedorAndAtivoTrue(
            Long empresaId, Long filialId, Long fornecedorId, String codigoFornecedor);

    @EntityGraph(attributePaths = {"produto", "fornecedor"})
    List<ProdutoFornecedor> findByEmpresaIdAndFilialIdOrderByAtualizadoEmDesc(Long empresaId, Long filialId);

    @EntityGraph(attributePaths = {"produto", "fornecedor"})
    List<ProdutoFornecedor> findByEmpresaIdAndFilialIdAndProdutoIdProduto(
            Long empresaId, Long filialId, Long produtoId);
}
