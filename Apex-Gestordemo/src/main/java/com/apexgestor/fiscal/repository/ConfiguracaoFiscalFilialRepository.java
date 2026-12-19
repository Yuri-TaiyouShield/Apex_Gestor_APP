package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface ConfiguracaoFiscalFilialRepository extends JpaRepository<ConfiguracaoFiscalFilial, Long> {

    Optional<ConfiguracaoFiscalFilial> findByEmpresaIdAndFilialId(Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ConfiguracaoFiscalFilial> findWithLockByEmpresaIdAndFilialId(Long empresaId, Long filialId);
}
