package com.apexgestor.financeiro.analitico;

import Model.CaixaSessao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CaixaSessaoQueryRepository
        extends JpaRepository<CaixaSessao, Long>, JpaSpecificationExecutor<CaixaSessao> {
}
