package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.CertificadoDigitalFiscal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CertificadoDigitalFiscalRepository extends JpaRepository<CertificadoDigitalFiscal, Long> {

    Optional<CertificadoDigitalFiscal> findFirstByEmpresaIdAndFilialIdAndAtivoTrueOrderByCriadoEmDesc(
            Long empresaId, Long filialId);

    Optional<CertificadoDigitalFiscal> findByIdCertificadoAndEmpresaIdAndFilialId(
            Long idCertificado, Long empresaId, Long filialId);

    List<CertificadoDigitalFiscal> findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(Long empresaId, Long filialId);

    List<CertificadoDigitalFiscal> findByAtivoTrueAndValidoAteBefore(LocalDateTime cutoff);
}
