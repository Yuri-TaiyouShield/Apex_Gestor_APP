package Repository;

import Model.UnidadeMedida;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UnidadeMedidaRepository extends JpaRepository<UnidadeMedida, Long> {

    Optional<UnidadeMedida> findFirstByEmpresaIdAndFilialIdAndCodigoIgnoreCaseAndAtivoTrue(
            Long empresaId, Long filialId, String codigo);

    Optional<UnidadeMedida> findFirstByEmpresaIdIsNullAndFilialIdIsNullAndCodigoIgnoreCaseAndAtivoTrue(String codigo);

    List<UnidadeMedida> findByAtivoTrueOrderByCodigoAsc();
}
