package com.apexgestor.financeiro.analitico;

import Model.NotaFiscalEntrada;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface NotaFiscalQueryRepository
        extends JpaRepository<NotaFiscalEntrada, Long>, JpaSpecificationExecutor<NotaFiscalEntrada> {
}
