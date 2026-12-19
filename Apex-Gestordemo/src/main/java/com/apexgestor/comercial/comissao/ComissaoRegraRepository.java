package com.apexgestor.comercial.comissao;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ComissaoRegraRepository extends JpaRepository<ComissaoRegra, Long> {

    Optional<ComissaoRegra> findByIdComissaoRegraAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    Optional<ComissaoRegra> findByCodigoAndEmpresaIdAndFilialId(String codigo, Long empresaId, Long filialId);

    List<ComissaoRegra> findByEmpresaIdAndFilialIdAndAtivoTrue(Long empresaId, Long filialId);

    Page<ComissaoRegra> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);
}
