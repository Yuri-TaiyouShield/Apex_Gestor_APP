package com.apexgestor.financeiro.analitico;

import Model.Despesa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface DespesaQueryRepository extends JpaRepository<Despesa, Long>, JpaSpecificationExecutor<Despesa> {
}
