package Repository;

import Model.UsuarioFilial;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UsuarioFilialRepository extends JpaRepository<UsuarioFilial, Long> {

    List<UsuarioFilial> findByUsuarioIdAndEmpresaIdAndAtivoTrue(Long usuarioId, Long empresaId);

    Optional<UsuarioFilial> findByUsuarioIdAndEmpresaIdAndFilialIdAndAtivoTrue(
            Long usuarioId, Long empresaId, Long filialId);

    Optional<UsuarioFilial> findByUsuarioIdAndFilialId(Long usuarioId, Long filialId);
}
