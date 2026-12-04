package Repository;

import Model.CaixaSessao;
import Model.CaixaStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface CaixaSessaoRepository extends JpaRepository<CaixaSessao, Long> {

    Optional<CaixaSessao> findTopByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
            String operadorLogin,
            Long empresaId,
            Long filialId,
            CaixaStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CaixaSessao> findFirstByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
            String operadorLogin,
            Long empresaId,
            Long filialId,
            CaixaStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CaixaSessao> findByIdCaixaSessaoAndEmpresaIdAndFilialId(Long idCaixaSessao, Long empresaId, Long filialId);

    List<CaixaSessao> findByEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
            Long empresaId, Long filialId, CaixaStatus status);

    List<CaixaSessao> findByOperacaoFilialIdAndEmpresaIdAndFilialIdOrderByAbertoEmDesc(
            Long operacaoFilialId, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CaixaSessao> findFirstByTerminalIdAndEmpresaIdAndFilialIdAndStatus(
            Long terminalId, Long empresaId, Long filialId, CaixaStatus status);

    List<CaixaSessao> findTop20ByEmpresaIdAndFilialIdOrderByAbertoEmDesc(Long empresaId, Long filialId);
}
