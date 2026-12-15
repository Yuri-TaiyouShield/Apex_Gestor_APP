package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.ExportacaoContabilLote;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ExportacaoContabilLoteRepository extends JpaRepository<ExportacaoContabilLote, Long> {

    List<ExportacaoContabilLote> findByEmpresaIdAndFilialIdOrderByGeradoEmDesc(Long empresaId, Long filialId);
}
