package com.apexgestor.pagamentos.boleto;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BoletoTituloRepository extends JpaRepository<BoletoTitulo, Long> {

    Optional<BoletoTitulo> findByIdBoletoTituloAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    Optional<BoletoTitulo> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    Optional<BoletoTitulo> findByEmpresaIdAndFilialIdAndCodigoBancoAndNossoNumero(
            Long empresaId, Long filialId, String codigoBanco, String nossoNumero);

    List<BoletoTitulo> findByEmpresaIdAndFilialIdAndCodigoBancoAndStatus(
            Long empresaId, Long filialId, String codigoBanco, BoletoStatus status);

    List<BoletoTitulo> findByEmpresaIdAndFilialIdAndIdBoletoTituloIn(
            Long empresaId, Long filialId, Collection<Long> ids);

    Page<BoletoTitulo> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);

    Page<BoletoTitulo> findByEmpresaIdAndFilialIdAndStatus(
            Long empresaId, Long filialId, BoletoStatus status, Pageable pageable);
}
