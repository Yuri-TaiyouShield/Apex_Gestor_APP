package com.apexgestor.comercial.crediario;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrediarioBloqueioAuditoriaRepository extends JpaRepository<CrediarioBloqueioAuditoria, Long> {

    List<CrediarioBloqueioAuditoria> findByEmpresaIdAndFilialIdAndClienteIdOrderByRegistradoEmDesc(
            Long empresaId, Long filialId, Long clienteId);
}
