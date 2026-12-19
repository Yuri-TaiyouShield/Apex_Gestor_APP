package com.apexgestor.financeiro.analitico;

import Model.CaixaMovimentacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CaixaMovimentacaoQueryRepository
        extends JpaRepository<CaixaMovimentacao, Long>, JpaSpecificationExecutor<CaixaMovimentacao> {
}
