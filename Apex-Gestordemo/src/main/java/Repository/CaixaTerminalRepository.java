package Repository;

import Model.CaixaTerminal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CaixaTerminalRepository extends JpaRepository<CaixaTerminal, Long> {

    List<CaixaTerminal> findByEmpresaIdAndFilialIdAndStatusOrderByCodigoAsc(Long empresaId, Long filialId, int status);

    List<CaixaTerminal> findByEmpresaIdAndFilialIdOrderByCodigoAsc(Long empresaId, Long filialId);

    Optional<CaixaTerminal> findByIdCaixaTerminalAndEmpresaIdAndFilialId(
            Long idCaixaTerminal, Long empresaId, Long filialId);

    Optional<CaixaTerminal> findByCodigoAndEmpresaIdAndFilialId(String codigo, Long empresaId, Long filialId);
}
