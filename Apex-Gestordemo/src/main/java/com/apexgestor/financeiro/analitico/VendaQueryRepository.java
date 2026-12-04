package com.apexgestor.financeiro.analitico;

import Model.Venda;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface VendaQueryRepository extends JpaRepository<Venda, Long>, JpaSpecificationExecutor<Venda> {
}
