package com.apexgestor.financeiro.analitico;

import Model.Produto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ProdutoQueryRepository extends JpaRepository<Produto, Long>, JpaSpecificationExecutor<Produto> {
}
