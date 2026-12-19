package com.apexgestor.comercial.entrega;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EntregaOcorrenciaRepository extends JpaRepository<EntregaOcorrencia, Long> {

    List<EntregaOcorrencia> findByEntregaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmAsc(
            Long entregaId, Long empresaId, Long filialId);
}
