package com.apexgestor.financeiro.analitico;

import Model.FinanceiroStatus;
import Model.Venda;
import Model.VendaStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio analitico read-only para agregacoes SQL de DRE por empresa, filial e competencia.
 */
public interface DreAnaliticoRepository extends Repository<Venda, Long> {

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreMovimentoResumoDTO(
                v.planoContaId,
                SUM(v.valorTotal),
                COUNT(v)
            )
            FROM Venda v
            WHERE v.empresaId = :empresaId
              AND v.filialId IN :filiaisIds
              AND v.status = 1
              AND (v.statusOperacional IS NULL OR v.statusOperacional IN :statuses)
              AND COALESCE(v.dataCompetencia, CAST(v.dataVenda AS LocalDate)) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR v.centroCustoId = :centroCustoId)
            GROUP BY v.planoContaId
            """)
    List<DreMovimentoResumoDTO> resumirVendasPorConta(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<VendaStatus> statuses,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("centroCustoId") Long centroCustoId);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreMovimentoResumoDTO(
                d.planoContaId,
                SUM(d.valor),
                COUNT(d)
            )
            FROM Despesa d
            WHERE d.empresaId = :empresaId
              AND d.filialId IN :filiaisIds
              AND d.status <> 0
              AND COALESCE(d.dataCompetencia, COALESCE(d.dataEmissao, d.dataVencimento)) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR d.centroCustoId = :centroCustoId)
            GROUP BY d.planoContaId
            """)
    List<DreMovimentoResumoDTO> resumirDespesasPorConta(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("centroCustoId") Long centroCustoId);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreMovimentoResumoDTO(
                cp.planoContaId,
                SUM(cp.valor),
                COUNT(cp)
            )
            FROM ContaPagar cp
            WHERE cp.empresaId = :empresaId
              AND cp.filialId IN :filiaisIds
              AND cp.status NOT IN :excludedStatuses
              AND COALESCE(cp.dataCompetencia, COALESCE(cp.dataEmissao, cp.vencimento)) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR cp.centroCustoId = :centroCustoId)
            GROUP BY cp.planoContaId
            """)
    List<DreMovimentoResumoDTO> resumirContasPagarPorConta(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("excludedStatuses") Collection<FinanceiroStatus> excludedStatuses,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("centroCustoId") Long centroCustoId);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.SaldoValorResumoDTO(
                SUM(cm.valor)
            )
            FROM CaixaMovimentacao cm
            WHERE cm.empresaId = :empresaId
              AND cm.filialId IN :filiaisIds
              AND UPPER(cm.tipo) = 'VENDA'
              AND cm.criadoEm BETWEEN :inicio AND :fim
            """)
    SaldoValorResumoDTO somarCaixaMovimentacoesVendaPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("inicio") LocalDateTime inicio,
            @Param("fim") LocalDateTime fim);
}
