package com.apexgestor.logistica.relatorio;

import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repositorio analitico puro (JPQL SELECT somente leitura com filtro obrigatorio por :empresaId
 * e retorno exclusivo de DTOs/Resumos) conforme scripts/audit-spring-data-jpa.cjs.
 */
@Repository
public interface LogisticaAnaliticoRepository extends JpaRepository<LogisticaOrdemEntrega, Long> {

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$ChaveContagemResumo(
                CAST(o.status AS string),
                COUNT(o)
            )
            FROM LogisticaOrdemEntrega o
            WHERE o.empresaId = :empresaId
              AND o.filialId = :filialId
              AND o.dataProgramada >= :dataInicio
              AND o.dataProgramada <= :dataFim
            GROUP BY o.status
            """)
    List<ChaveContagemResumo> contarOrdensPorStatusNoPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("dataInicio") LocalDate dataInicio,
            @Param("dataFim") LocalDate dataFim);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$DataContagemResumo(
                o.dataProgramada,
                COUNT(o)
            )
            FROM LogisticaOrdemEntrega o
            WHERE o.empresaId = :empresaId
              AND o.filialId = :filialId
              AND o.dataProgramada >= :dataInicio
              AND o.dataProgramada <= :dataFim
              AND o.status <> :cancelada
            GROUP BY o.dataProgramada
            ORDER BY o.dataProgramada ASC
            """)
    List<DataContagemResumo> contarOrdensPorDia(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("dataInicio") LocalDate dataInicio,
            @Param("dataFim") LocalDate dataFim,
            @Param("cancelada") OrdemEntregaStatus cancelada);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$ChaveContagemResumo(
                COALESCE(o.janelaNome, 'SEM_JANELA'),
                COUNT(o)
            )
            FROM LogisticaOrdemEntrega o
            WHERE o.empresaId = :empresaId
              AND o.filialId = :filialId
              AND o.dataProgramada >= :dataInicio
              AND o.dataProgramada <= :dataFim
              AND o.status <> :cancelada
            GROUP BY o.janelaNome
            """)
    List<ChaveContagemResumo> contarOrdensPorPeriodoJanela(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("dataInicio") LocalDate dataInicio,
            @Param("dataFim") LocalDate dataFim,
            @Param("cancelada") OrdemEntregaStatus cancelada);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$IdContagemResumo(
                o.filialId,
                COUNT(o)
            )
            FROM LogisticaOrdemEntrega o
            WHERE o.empresaId = :empresaId
              AND o.dataProgramada >= :dataInicio
              AND o.dataProgramada <= :dataFim
              AND o.status <> :cancelada
            GROUP BY o.filialId
            """)
    List<IdContagemResumo> contarOrdensPorFilial(
            @Param("empresaId") Long empresaId,
            @Param("dataInicio") LocalDate dataInicio,
            @Param("dataFim") LocalDate dataFim,
            @Param("cancelada") OrdemEntregaStatus cancelada);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$IdContagemResumo(
                o.regiaoId,
                COUNT(o)
            )
            FROM LogisticaOrdemEntrega o
            WHERE o.empresaId = :empresaId
              AND o.filialId = :filialId
              AND o.dataProgramada >= :dataInicio
              AND o.dataProgramada <= :dataFim
              AND o.status <> :cancelada
              AND o.regiaoId IS NOT NULL
            GROUP BY o.regiaoId
            """)
    List<IdContagemResumo> contarOrdensPorRegiao(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("dataInicio") LocalDate dataInicio,
            @Param("dataFim") LocalDate dataFim,
            @Param("cancelada") OrdemEntregaStatus cancelada);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$IdContagemResumo(
                c.motoristaId,
                COUNT(p)
            )
            FROM LogisticaCargaParada p, LogisticaCarga c
            WHERE p.cargaId = c.idLogisticaCarga
              AND c.empresaId = :empresaId
              AND c.filialId = :filialId
              AND c.dataProgramada >= :dataInicio
              AND c.dataProgramada <= :dataFim
              AND c.status <> :cancelada
              AND c.motoristaId IS NOT NULL
            GROUP BY c.motoristaId
            """)
    List<IdContagemResumo> contarEntregasPorMotorista(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("dataInicio") LocalDate dataInicio,
            @Param("dataFim") LocalDate dataFim,
            @Param("cancelada") CargaStatus cancelada);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$IdContagemResumo(
                c.veiculoId,
                COUNT(p)
            )
            FROM LogisticaCargaParada p, LogisticaCarga c
            WHERE p.cargaId = c.idLogisticaCarga
              AND c.empresaId = :empresaId
              AND c.filialId = :filialId
              AND c.dataProgramada >= :dataInicio
              AND c.dataProgramada <= :dataFim
              AND c.status <> :cancelada
              AND c.veiculoId IS NOT NULL
            GROUP BY c.veiculoId
            """)
    List<IdContagemResumo> contarEntregasPorVeiculo(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("dataInicio") LocalDate dataInicio,
            @Param("dataFim") LocalDate dataFim,
            @Param("cancelada") CargaStatus cancelada);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$ContagemTotalResumo(
                COUNT(v)
            )
            FROM Venda v
            WHERE v.empresaId = :empresaId
              AND v.filialId = :filialId
              AND v.tipoEntrega = 'ENTREGA_DOMICILIO'
              AND v.status = 1
              AND v.dataVenda >= :inicio
              AND v.dataVenda <= :fim
              AND NOT EXISTS (
                  SELECT a.idLogisticaAgendamento
                  FROM LogisticaAgendamento a
                  WHERE a.empresaId = :empresaId
                    AND a.filialId = :filialId
                    AND a.vendaId = v.idVenda
                    AND a.status <> com.apexgestor.logistica.custodia.AgendamentoStatus.CANCELADO
              )
            """)
    ContagemTotalResumo contarPedidosSemAgendamento(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("inicio") LocalDateTime inicio,
            @Param("fim") LocalDateTime fim);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$CargaOcupacaoResumo(
                c.idLogisticaCarga,
                c.veiculoId,
                c.motoristaId,
                c.regiaoId,
                c.dataProgramada,
                c.pesoTotalKg,
                c.capacidadePesoUtilKg,
                c.volumeTotalM3,
                c.capacidadeVolumeM3,
                c.saidaEm,
                c.encerradaEm
            )
            FROM LogisticaCarga c
            WHERE c.empresaId = :empresaId
              AND c.filialId = :filialId
              AND c.dataProgramada >= :dataInicio
              AND c.dataProgramada <= :dataFim
              AND c.status NOT IN :statusExcluidos
            """)
    List<CargaOcupacaoResumo> listarCargasParaOcupacao(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("dataInicio") LocalDate dataInicio,
            @Param("dataFim") LocalDate dataFim,
            @Param("statusExcluidos") Collection<CargaStatus> statusExcluidos);

    @Query("""
            SELECT new com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos$ChaveContagemResumo(
                o.tipoCodigo,
                COUNT(o)
            )
            FROM LogisticaOcorrencia o
            WHERE o.empresaId = :empresaId
              AND o.filialId = :filialId
              AND o.ocorridoEm >= :inicio
              AND o.ocorridoEm <= :fim
            GROUP BY o.tipoCodigo
            """)
    List<ChaveContagemResumo> contarOcorrenciasPorTipoNoPeriodo(
            @Param("empresaId") Long empresaId,
            @Param("filialId") Long filialId,
            @Param("inicio") LocalDateTime inicio,
            @Param("fim") LocalDateTime fim);
}
