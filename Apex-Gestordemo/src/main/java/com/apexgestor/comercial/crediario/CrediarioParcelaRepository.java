package com.apexgestor.comercial.crediario;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrediarioParcelaRepository extends JpaRepository<CrediarioParcela, Long> {

    Optional<CrediarioParcela> findByIdCrediarioParcelaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<CrediarioParcela> findByContratoIdAndEmpresaIdAndFilialIdOrderByNumeroParcelaAsc(
            Long contratoId, Long empresaId, Long filialId);

    List<CrediarioParcela> findByEmpresaIdAndFilialIdAndStatusInAndDataVencimentoBeforeOrderByDataVencimentoAsc(
            Long empresaId, Long filialId, Collection<CrediarioParcelaStatus> statuses, LocalDate dataReferencia);

    List<CrediarioParcela> findByEmpresaIdAndFilialIdAndClienteIdAndStatusIn(
            Long empresaId, Long filialId, Long clienteId, Collection<CrediarioParcelaStatus> statuses);
}
