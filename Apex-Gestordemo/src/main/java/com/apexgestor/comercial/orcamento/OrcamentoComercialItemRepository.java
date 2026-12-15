package com.apexgestor.comercial.orcamento;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OrcamentoComercialItemRepository extends JpaRepository<OrcamentoComercialItem, Long> {

    List<OrcamentoComercialItem> findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByOrdemAsc(
            Long orcamentoId, Long empresaId, Long filialId);
}
