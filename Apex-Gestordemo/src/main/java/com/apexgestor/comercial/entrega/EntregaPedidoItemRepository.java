package com.apexgestor.comercial.entrega;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EntregaPedidoItemRepository extends JpaRepository<EntregaPedidoItem, Long> {

    List<EntregaPedidoItem> findByEntregaIdAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(
            Long entregaId, Long empresaId, Long filialId);

    List<EntregaPedidoItem> findByEntregaIdInAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(
            Collection<Long> entregaIds, Long empresaId, Long filialId);
}
