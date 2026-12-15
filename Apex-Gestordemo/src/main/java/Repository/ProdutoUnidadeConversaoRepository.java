package Repository;

import Model.ProdutoUnidadeConversao;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProdutoUnidadeConversaoRepository extends JpaRepository<ProdutoUnidadeConversao, Long> {

    Optional<ProdutoUnidadeConversao> findFirstByEmpresaIdAndFilialIdAndProdutoIdProdutoAndUnidadeOrigemIgnoreCaseAndContextoIgnoreCaseAndAtivoTrue(
            Long empresaId, Long filialId, Long produtoId, String unidadeOrigem, String contexto);

    List<ProdutoUnidadeConversao> findByEmpresaIdAndFilialIdAndProdutoIdProdutoAndAtivoTrueOrderByContextoAscUnidadeOrigemAsc(
            Long empresaId, Long filialId, Long produtoId);

    Optional<ProdutoUnidadeConversao> findFirstByEmpresaIdAndFilialIdAndCodigoBarrasEmbalagemAndAtivoTrue(
            Long empresaId, Long filialId, String codigoBarrasEmbalagem);
}
