package com.apexgestor.pagamentos.pix;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PixDevolucaoRepository extends JpaRepository<PixDevolucao, Long> {

    List<PixDevolucao> findByPixCobrancaIdAndEmpresaIdAndFilialIdOrderBySolicitadoEmDesc(
            Long pixCobrancaId, Long empresaId, Long filialId);

    Optional<PixDevolucao> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    Optional<PixDevolucao> findByDevolucaoIdExternoAndEmpresaIdAndFilialId(
            String devolucaoIdExterno, Long empresaId, Long filialId);
}
