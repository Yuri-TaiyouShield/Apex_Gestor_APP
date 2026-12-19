package com.apexgestor.financeiro.analitico;

import Model.Cliente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ClienteQueryRepository extends JpaRepository<Cliente, Long>, JpaSpecificationExecutor<Cliente> {
}
