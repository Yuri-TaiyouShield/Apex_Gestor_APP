package com.apexgestor.financeiro.analitico;

import Model.FinanceiroStatus;
import Model.ModalidadeRecebivel;
import Model.MovimentacaoFinanceira;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio analitico read-only para agregacoes SQL de fluxo de caixa por tenant e filial.
 */
public interface FluxoCaixaAnaliticoRepository extends Repository<MovimentacaoFinanceira, Long> {

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.SaldoValorResumoDTO(
                SUM(cf.saldoAtual)
            )
            FROM ContaFinanceira cf
            WHERE cf.empresaId = :empresaId
              AND cf.filialId IN :filiaisIds
              AND cf.ativo = true
              AND (:contaFinanceiraId IS NULL OR cf.idContaFinanceira = :contaFinanceiraId)
            """)
    SaldoValorResumoDTO somarSaldoAtualContasAtivas(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("contaFinanceiraId") Long contaFinanceiraId);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.FluxoMovimentacaoTipoResumoDTO(
                m.tipoMovimentacao,
                SUM(m.valorLiquido),
                SUM(m.valorTaxa),
                COUNT(m)
            )
            FROM MovimentacaoFinanceira m
            WHERE m.empresaId = :empresaId
              AND m.filialId IN :filiaisIds
              AND m.dataMovimentacao BETWEEN :inicio AND :fim
              AND m.estornado = false
              AND (:contaFinanceiraId IS NULL OR m.contaFinanceiraId = :contaFinanceiraId)
              AND (:centroCustoId IS NULL OR m.centroCustoId = :centroCustoId)
            GROUP BY m.tipoMovimentacao
            """)
    List<FluxoMovimentacaoTipoResumoDTO> resumirMovimentacoesAtivasPorTipo(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("contaFinanceiraId") Long contaFinanceiraId,
            @Param("centroCustoId") Long centroCustoId);

    @Query("""
            SELECT new com.apexgestor.financeiro.analitico.FluxoCartaoResumoDTO(
                SUM(COALESCE(cr.valorBruto, :zero)),
                SUM(CASE WHEN cr.antecipado = true THEN COALESCE(cr.valorBruto, :zero) ELSE :zero END)
            )
            FROM ContaReceber cr
            WHERE cr.empresaId = :empresaId
              AND cr.filialId IN :filiaisIds
              AND cr.status NOT IN :excludedStatuses
              AND cr.modalidadeRecebivel IN :modalidadesCartao
              AND (:contaFinanceiraId IS NULL OR cr.contaFinanceiraId = :contaFinanceiraId)
              AND (:centroCustoId IS NULL OR cr.centroCustoId = :centroCustoId)
            """)
    FluxoCartaoResumoDTO resumirRecebiveisCartao(
            @Param("empresaId") Long empresaId,
            @Param("filiaisIds") Collection<Long> filiaisIds,
            @Param("excludedStatuses") Collection<FinanceiroStatus> excludedStatuses,
            @Param("modalidadesCartao") Collection<ModalidadeRecebivel> modalidadesCartao,
            @Param("contaFinanceiraId") Long contaFinanceiraId,
            @Param("centroCustoId") Long centroCustoId,
            @Param("zero") BigDecimal zero);

    @Query("""
            SELECT DISTINCT new com.apexgestor.financeiro.analitico.DreIdResumoDTO(
                cr.vendaId
            )
            FROM ContaReceber cr
            WHERE cr.empresaId = :empresaId
              AND cr.filialId = :filialId
              AND cr.status NOT IN :excludedStatuses
              AND cr.vendaId IN :vendasIds
            """)
    List<DreIdResumoDTO> listarVendasIdsComContaReceberAtiva(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("excludedStatuses") Collection<FinanceiroStatus> excludedStatuses,
            @Param("vendasIds") Collection<Long> vendasIds);
}
