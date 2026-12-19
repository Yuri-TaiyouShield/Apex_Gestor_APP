package com.apexgestor.financeiro.analitico;

import Model.EstoqueMovimentacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface EstoqueMovimentacaoQueryRepository
        extends JpaRepository<EstoqueMovimentacao, Long>, JpaSpecificationExecutor<EstoqueMovimentacao> {
}
