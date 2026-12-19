package com.apexgestor.financeiro.analitico;

import Model.FinanceiroStatus;
import Model.Venda;
import Model.VendaStatus;
import java.math.BigDecimal;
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
              AND COALESCE(v.dataCompetencia, COALESCE(CAST(v.finalizadoEm AS LocalDate), CAST(v.dataVenda AS LocalDate))) BETWEEN :inicio AND :fim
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
            SELECT new com.apexgestor.financeiro.analitico.DreVendaResumoDTO(
                v.planoContaId,
                SUM(v.valorTotal),
                SUM(CASE WHEN v.desconto > :zero THEN v.desconto ELSE :zero END),
                COUNT(v),
                SUM(CASE WHEN v.desconto > :zero THEN 1L ELSE 0L END),
                SUM(CASE WHEN v.dataCompetencia IS NULL THEN 1L ELSE 0L END)
            )
            FROM Venda v
            WHERE v.empresaId = :empresaId
              AND v.filialId IN :filiaisIds
              AND v.status = 1
              AND (v.statusOperacional IS NULL OR v.statusOperacional IN :statuses)
              AND COALESCE(v.dataCompetencia, COALESCE(CAST(v.finalizadoEm AS LocalDate), CAST(v.dataVenda AS LocalDate))) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR v.centroCustoId = :centroCustoId)
            GROUP BY v.planoContaId
            """)
    List<DreVendaResumoDTO> resumirVendasDetalhadoPorConta(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<VendaStatus> statuses,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("centroCustoId") Long centroCustoId,
            @Param("zero") BigDecimal zero);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreCmvResumoDTO(
                SUM(pv.custoUnitario * pv.quantidade),
                COUNT(DISTINCT v.idVenda)
            )
            FROM ProdutoVenda pv
            JOIN pv.venda v
            WHERE v.empresaId = :empresaId
              AND v.filialId IN :filiaisIds
              AND v.status = 1
              AND (v.statusOperacional IS NULL OR v.statusOperacional IN :statuses)
              AND COALESCE(v.dataCompetencia, COALESCE(CAST(v.finalizadoEm AS LocalDate), CAST(v.dataVenda AS LocalDate))) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR v.centroCustoId = :centroCustoId)
              AND pv.custoUnitario IS NOT NULL
              AND pv.custoUnitario > :zero
              AND pv.quantidade IS NOT NULL
              AND pv.quantidade > :zero
            """)
    DreCmvResumoDTO resumirCmvVendasPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<VendaStatus> statuses,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("centroCustoId") Long centroCustoId,
            @Param("zero") BigDecimal zero);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreContagemResumoDTO(
                COUNT(pv)
            )
            FROM ProdutoVenda pv
            JOIN pv.venda v
            WHERE v.empresaId = :empresaId
              AND v.filialId IN :filiaisIds
              AND v.status = 1
              AND (v.statusOperacional IS NULL OR v.statusOperacional IN :statuses)
              AND COALESCE(v.dataCompetencia, COALESCE(CAST(v.finalizadoEm AS LocalDate), CAST(v.dataVenda AS LocalDate))) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR v.centroCustoId = :centroCustoId)
              AND (pv.custoUnitario IS NULL OR pv.custoUnitario <= :zero)
            """)
    DreContagemResumoDTO contarItensVendaSemCustoPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<VendaStatus> statuses,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("centroCustoId") Long centroCustoId,
            @Param("zero") BigDecimal zero);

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
            SELECT new com.apexgestor.financeiro.analitico.DreDespesaCompetenciaResumoDTO(
                d.planoContaId,
                SUM(d.valor),
                COUNT(d),
                SUM(CASE WHEN d.dataCompetencia IS NULL THEN 1L ELSE 0L END),
                SUM(CASE WHEN d.dataCompetencia IS NULL AND d.dataEmissao IS NULL THEN 1L ELSE 0L END)
            )
            FROM Despesa d
            WHERE d.empresaId = :empresaId
              AND d.filialId IN :filiaisIds
              AND d.status <> 0
              AND COALESCE(d.dataCompetencia, COALESCE(d.dataEmissao, d.dataVencimento)) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR d.centroCustoId = :centroCustoId)
            GROUP BY d.planoContaId
            """)
    List<DreDespesaCompetenciaResumoDTO> resumirDespesasCompetenciaPorConta(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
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
              AND d.dataPagamento IS NOT NULL
              AND d.dataPagamento BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR d.centroCustoId = :centroCustoId)
            GROUP BY d.planoContaId
            """)
    List<DreMovimentoResumoDTO> resumirDespesasCaixaPorConta(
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
              AND COALESCE(cp.dataCompetencia, COALESCE(cp.dataEmissao, COALESCE(CAST(cp.criadoEm AS LocalDate), cp.vencimento))) BETWEEN :inicio AND :fim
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
            SELECT new com.apexgestor.financeiro.analitico.DreDespesaCompetenciaResumoDTO(
                cp.planoContaId,
                SUM(cp.valor),
                COUNT(cp),
                SUM(CASE WHEN cp.dataCompetencia IS NULL THEN 1L ELSE 0L END),
                SUM(CASE WHEN cp.dataCompetencia IS NULL AND cp.dataEmissao IS NULL AND cp.criadoEm IS NULL THEN 1L ELSE 0L END)
            )
            FROM ContaPagar cp
            WHERE cp.empresaId = :empresaId
              AND cp.filialId IN :filiaisIds
              AND cp.status NOT IN :excludedStatuses
              AND COALESCE(cp.dataCompetencia, COALESCE(cp.dataEmissao, COALESCE(CAST(cp.criadoEm AS LocalDate), cp.vencimento))) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR cp.centroCustoId = :centroCustoId)
            GROUP BY cp.planoContaId
            """)
    List<DreDespesaCompetenciaResumoDTO> resumirContasPagarCompetenciaPorConta(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("excludedStatuses") Collection<FinanceiroStatus> excludedStatuses,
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
              AND cp.status = :statusPago
              AND cp.pagoEm IS NOT NULL
              AND cp.pagoEm >= :inicioTime
              AND cp.pagoEm < :fimExclusivo
              AND (:centroCustoId IS NULL OR cp.centroCustoId = :centroCustoId)
            GROUP BY cp.planoContaId
            """)
    List<DreMovimentoResumoDTO> resumirContasPagarCaixaPorConta(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statusPago") FinanceiroStatus statusPago,
            @Param("inicioTime") LocalDateTime inicioTime,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            @Param("centroCustoId") Long centroCustoId);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreMovimentoResumoDTO(
                cr.planoContaId,
                SUM(CASE
                    WHEN (COALESCE(cr.valorBruto, :zero) - COALESCE(cr.desconto, :zero)) >= COALESCE(cr.valorLiquido, :zero)
                    THEN (COALESCE(cr.valorBruto, :zero) - COALESCE(cr.desconto, :zero))
                    ELSE COALESCE(cr.valorLiquido, :zero)
                END),
                COUNT(cr)
            )
            FROM ContaReceber cr
            WHERE cr.empresaId = :empresaId
              AND cr.filialId IN :filiaisIds
              AND cr.vendaId IS NULL
              AND cr.status NOT IN :excludedStatuses
              AND COALESCE(cr.dataCompetencia, COALESCE(cr.dataEmissao, COALESCE(CAST(cr.criadoEm AS LocalDate), cr.vencimento))) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR cr.centroCustoId = :centroCustoId)
              AND (
                  (COALESCE(cr.valorBruto, :zero) - COALESCE(cr.desconto, :zero)) > :zero
                  OR COALESCE(cr.valorLiquido, :zero) > :zero
              )
            GROUP BY cr.planoContaId
            """)
    List<DreMovimentoResumoDTO> resumirContasReceberAvulsasPorConta(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("excludedStatuses") Collection<FinanceiroStatus> excludedStatuses,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("centroCustoId") Long centroCustoId,
            @Param("zero") BigDecimal zero);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.SaldoValorResumoDTO(
                SUM(cr.valorPago)
            )
            FROM ContaReceber cr
            WHERE cr.empresaId = :empresaId
              AND cr.filialId IN :filiaisIds
              AND cr.status <> :statusCancelado
              AND (:centroCustoId IS NULL OR cr.centroCustoId = :centroCustoId)
              AND cr.pagoEm IS NOT NULL
              AND cr.pagoEm >= :inicioTime
              AND cr.pagoEm < :fimExclusivo
              AND cr.valorPago > :zero
            """)
    SaldoValorResumoDTO somarContasReceberCaixaPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statusCancelado") FinanceiroStatus statusCancelado,
            @Param("inicioTime") LocalDateTime inicioTime,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            @Param("centroCustoId") Long centroCustoId,
            @Param("zero") BigDecimal zero);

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

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.SaldoValorResumoDTO(
                SUM(cm.valor)
            )
            FROM CaixaMovimentacao cm
            WHERE cm.caixaSessao.empresaId = :empresaId
              AND cm.caixaSessao.filialId IN :filiaisIds
              AND UPPER(cm.tipo) = 'VENDA'
              AND cm.criadoEm >= :inicioTime
              AND cm.criadoEm < :fimExclusivo
              AND (
                  cm.referenciaId IS NULL
                  OR (
                      NOT EXISTS (
                          SELECT 1
                          FROM ContaReceber cr
                          WHERE cr.empresaId = :empresaId
                            AND cr.filialId = cm.caixaSessao.filialId
                            AND cr.vendaId = cm.referenciaId
                      )
                      AND NOT EXISTS (
                          SELECT 1
                          FROM CaixaMovimentacao cm2
                          WHERE cm2.caixaSessao.empresaId = :empresaId
                            AND cm2.caixaSessao.filialId = cm.caixaSessao.filialId
                            AND UPPER(cm2.tipo) = 'VENDA'
                            AND cm2.criadoEm >= :inicioTime
                            AND cm2.criadoEm < :fimExclusivo
                            AND cm2.referenciaId = cm.referenciaId
                            AND (
                                cm2.criadoEm > cm.criadoEm
                                OR (cm2.criadoEm = cm.criadoEm AND cm2.idCaixaMovimentacao > cm.idCaixaMovimentacao)
                            )
                      )
                  )
              )
            """)
    SaldoValorResumoDTO somarCaixaMovimentacoesVendaSemCrPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("inicioTime") LocalDateTime inicioTime,
            @Param("fimExclusivo") LocalDateTime fimExclusivo);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.SaldoValorResumoDTO(
                SUM(v.valorTotal)
            )
            FROM Venda v
            WHERE v.empresaId = :empresaId
              AND v.filialId IN :filiaisIds
              AND v.status = 1
              AND (v.statusOperacional IS NULL OR v.statusOperacional IN :statuses)
              AND (:centroCustoId IS NULL OR v.centroCustoId = :centroCustoId)
              AND COALESCE(v.finalizadoEm, v.recebidoCaixaEm) >= :inicioTime
              AND COALESCE(v.finalizadoEm, v.recebidoCaixaEm) < :fimExclusivo
              AND NOT EXISTS (
                  SELECT 1
                  FROM ContaReceber cr
                  WHERE cr.empresaId = :empresaId
                    AND cr.filialId = v.filialId
                    AND cr.vendaId = v.idVenda
              )
              AND NOT EXISTS (
                  SELECT 1
                  FROM CaixaMovimentacao cm
                  WHERE cm.caixaSessao.empresaId = :empresaId
                    AND cm.caixaSessao.filialId = v.filialId
                    AND UPPER(cm.tipo) = 'VENDA'
                    AND cm.criadoEm >= :inicioTime
                    AND cm.criadoEm < :fimExclusivo
                    AND cm.referenciaId = v.idVenda
              )
            """)
    SaldoValorResumoDTO somarVendasCaixaFallbackSemCrESemMovPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<VendaStatus> statuses,
            @Param("inicioTime") LocalDateTime inicioTime,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            @Param("centroCustoId") Long centroCustoId);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreContagemResumoDTO(
                COUNT(nf)
            )
            FROM NotaFiscalEntrada nf
            WHERE nf.empresaId = :empresaId
              AND nf.filialId IN :filiaisIds
              AND nf.dataCompetencia BETWEEN :inicio AND :fim
            """)
    DreContagemResumoDTO contarNotasFiscaisEntradaPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim);

    @Query("""
            SELECT DISTINCT new com.apexgestor.financeiro.analitico.DreIdResumoDTO(
                cr.vendaId
            )
            FROM ContaReceber cr
            WHERE cr.empresaId = :empresaId
              AND cr.filialId = :filialId
              AND cr.vendaId IN :vendasIds
            """)
    List<DreIdResumoDTO> listarVendasIdsComContaReceber(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("vendasIds") Collection<Long> vendasIds);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreCmvEItensSemCustoResumoDTO(
                SUM(CASE
                    WHEN pv.custoUnitario IS NOT NULL AND pv.custoUnitario > :zero AND pv.quantidade IS NOT NULL AND pv.quantidade > :zero
                    THEN pv.custoUnitario * pv.quantidade
                    ELSE :zero
                END),
                COUNT(DISTINCT CASE
                    WHEN pv.custoUnitario IS NOT NULL AND pv.custoUnitario > :zero AND pv.quantidade IS NOT NULL AND pv.quantidade > :zero
                    THEN v.idVenda
                END),
                SUM(CASE
                    WHEN pv.custoUnitario IS NULL OR pv.custoUnitario <= :zero
                    THEN 1L
                    ELSE 0L
                END)
            )
            FROM ProdutoVenda pv
            JOIN pv.venda v
            WHERE v.empresaId = :empresaId
              AND v.filialId IN :filiaisIds
              AND v.status = 1
              AND (v.statusOperacional IS NULL OR v.statusOperacional IN :statuses)
              AND COALESCE(v.dataCompetencia, COALESCE(CAST(v.finalizadoEm AS LocalDate), CAST(v.dataVenda AS LocalDate))) BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR v.centroCustoId = :centroCustoId)
            """)
    DreCmvEItensSemCustoResumoDTO resumirCmvEItensSemCustoVendasPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<VendaStatus> statuses,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("centroCustoId") Long centroCustoId,
            @Param("zero") BigDecimal zero);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreCaixaMovVendaProjecaoDTO(
                cm.idCaixaMovimentacao,
                cm.caixaSessao.filialId,
                cm.referenciaId,
                cm.valor,
                cm.criadoEm
            )
            FROM CaixaMovimentacao cm
            WHERE cm.caixaSessao.empresaId = :empresaId
              AND cm.caixaSessao.filialId IN :filiaisIds
              AND UPPER(cm.tipo) = 'VENDA'
              AND cm.criadoEm >= :inicioTime
              AND cm.criadoEm < :fimExclusivo
            ORDER BY cm.criadoEm DESC, cm.idCaixaMovimentacao DESC
            """)
    List<DreCaixaMovVendaProjecaoDTO> listarCaixaMovimentacoesVendaPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("inicioTime") LocalDateTime inicioTime,
            @Param("fimExclusivo") LocalDateTime fimExclusivo);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.DreVendaCaixaFallbackProjecaoDTO(
                v.idVenda,
                v.filialId,
                v.valorTotal
            )
            FROM Venda v
            WHERE v.empresaId = :empresaId
              AND v.filialId IN :filiaisIds
              AND v.status = 1
              AND (v.statusOperacional IS NULL OR v.statusOperacional IN :statuses)
              AND (:centroCustoId IS NULL OR v.centroCustoId = :centroCustoId)
              AND COALESCE(v.finalizadoEm, v.recebidoCaixaEm) >= :inicioTime
              AND COALESCE(v.finalizadoEm, v.recebidoCaixaEm) < :fimExclusivo
            """)
    List<DreVendaCaixaFallbackProjecaoDTO> listarVendasCaixaFallbackPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("statuses") Collection<VendaStatus> statuses,
            @Param("inicioTime") LocalDateTime inicioTime,
            @Param("fimExclusivo") LocalDateTime fimExclusivo,
            @Param("centroCustoId") Long centroCustoId);

    @Query("""
            SELECT DISTINCT new com.apexgestor.financeiro.analitico.DreFilialVendaIdDTO(
                cr.filialId,
                cr.vendaId
            )
            FROM ContaReceber cr
            WHERE cr.empresaId = :empresaId
              AND cr.filialId IN :filiaisIds
              AND cr.vendaId IS NOT NULL
            """)
    List<DreFilialVendaIdDTO> listarFilialVendaIdsComContaReceber(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds);
}
