package com.apexgestor.logistica.cadastro;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaDepositoEnderecoRepository
        extends JpaRepository<LogisticaDepositoEndereco, Long>, JpaSpecificationExecutor<LogisticaDepositoEndereco> {

    Optional<LogisticaDepositoEndereco> findByIdLogisticaDepositoEnderecoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    boolean existsByCodigoAndEmpresaIdAndFilialId(String codigo, Long empresaId, Long filialId);

    java.util.List<LogisticaDepositoEndereco> findByIdLogisticaDepositoEnderecoInAndEmpresaIdAndFilialId(
            java.util.Collection<Long> ids, Long empresaId, Long filialId);

    java.util.List<LogisticaDepositoEndereco> findByEmpresaIdAndFilialIdAndAtivoTrueOrderByOrdemPickingAscCodigoAsc(
            Long empresaId, Long filialId);
}
