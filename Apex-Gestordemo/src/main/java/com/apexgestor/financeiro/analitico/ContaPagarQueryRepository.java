package com.apexgestor.financeiro.analitico;

import Model.ContaPagar;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ContaPagarQueryRepository extends JpaRepository<ContaPagar, Long>, JpaSpecificationExecutor<ContaPagar> {
}
