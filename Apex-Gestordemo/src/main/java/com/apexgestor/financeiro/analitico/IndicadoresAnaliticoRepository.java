package com.apexgestor.financeiro.analitico;

import Model.FinanceiroStatus;
import Model.Produto;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio analitico read-only para agregacoes SQL de indicadores sem carregar tabelas inteiras em memoria.
 */
public interface IndicadoresAnaliticoRepository extends Repository<Produto, Long> {

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.SaldoValorResumoDTO(
                SUM(cf.saldoAtual)
            )
            FROM ContaFinanceira cf
            WHERE cf.empresaId = :empresaId
              AND cf.filialId IN :filiaisIds
              AND cf.ativo = true
            """)
    SaldoValorResumoDTO somarDisponibilidadesAtivas(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.SaldoValorResumoDTO(
                SUM(p.custo * p.quantidadeEstoque)
            )
            FROM Produto p
            WHERE p.empresaId = :empresaId
              AND p.filialId IN :filiaisIds
              AND p.status = 1
              AND p.quantidadeEstoque > :zero
              AND p.custo > :zero
            """)
    SaldoValorResumoDTO somarEstoqueCustoAtivo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("zero") BigDecimal zero);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.TituloAbertoResumoDTO(
                cr.filialId,
                cr.saldo,
                cr.valorLiquido,
                cr.valorPago
            )
            FROM ContaReceber cr
            WHERE cr.empresaId = :empresaId
              AND cr.filialId IN :filiaisIds
              AND cr.status IN :statuses
            """)
    List<TituloAbertoResumoDTO> listarTitulosReceberAbertos(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<FinanceiroStatus> statuses);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.TituloAbertoResumoDTO(
                cp.filialId,
                cp.saldo,
                cp.valor,
                cp.valorPago
            )
            FROM ContaPagar cp
            WHERE cp.empresaId = :empresaId
              AND cp.filialId IN :filiaisIds
              AND cp.status IN :statuses
            """)
    List<TituloAbertoResumoDTO> listarTitulosPagarAbertos(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<FinanceiroStatus> statuses);
}
