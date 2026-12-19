package com.apexgestor.financeiro.analitico;

import Model.ContaReceber;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ContaReceberQueryRepository
        extends JpaRepository<ContaReceber, Long>, JpaSpecificationExecutor<ContaReceber> {
}
