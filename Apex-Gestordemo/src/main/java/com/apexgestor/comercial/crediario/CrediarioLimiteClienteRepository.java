package com.apexgestor.comercial.crediario;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrediarioLimiteClienteRepository extends JpaRepository<CrediarioLimiteCliente, Long> {

    Optional<CrediarioLimiteCliente> findByEmpresaIdAndFilialIdAndClienteId(
            Long empresaId, Long filialId, Long clienteId);
}
