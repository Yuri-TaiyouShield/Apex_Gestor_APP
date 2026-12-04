package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NotaFiscalSaidaItemRepository extends JpaRepository<NotaFiscalSaidaItem, Long> {

    List<NotaFiscalSaidaItem> findByNotaFiscalSaidaIdNfSaidaOrderByNumeroItemAsc(Long nfSaidaId);
}
