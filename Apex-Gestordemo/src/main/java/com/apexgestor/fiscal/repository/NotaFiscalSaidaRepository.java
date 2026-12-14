package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.NotaFiscalSaida;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NotaFiscalSaidaRepository extends JpaRepository<NotaFiscalSaida, Long> {

    @EntityGraph(attributePaths = "itens")
    Optional<NotaFiscalSaida> findByIdNfSaidaAndEmpresaIdAndFilialId(Long idNfSaida, Long empresaId, Long filialId);

    @EntityGraph(attributePaths = "itens")
    Optional<NotaFiscalSaida> findByChaveAcessoAndEmpresaIdAndFilialId(
            String chaveAcesso, Long empresaId, Long filialId);

    @EntityGraph(attributePaths = "itens")
    Optional<NotaFiscalSaida> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    Optional<NotaFiscalSaida> findByEmpresaIdAndFilialIdAndModeloAndSerieAndNumeroAndAmbiente(
            Long empresaId, Long filialId, String modelo, Integer serie, Long numero, Integer ambiente);

    @EntityGraph(attributePaths = "itens")
    List<NotaFiscalSaida> findByEmpresaIdAndFilialIdAndDataEmissaoBetweenOrderByDataEmissaoAscNumeroAsc(
            Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim);

    List<NotaFiscalSaida> findByEmpresaIdAndFilialIdOrderByDataEmissaoDescIdNfSaidaDesc(
            Long empresaId, Long filialId);

    List<NotaFiscalSaida> findByVendaIdInAndEmpresaIdAndFilialIdOrderByDataEmissaoDescIdNfSaidaDesc(
            java.util.Collection<Long> vendaIds, Long empresaId, Long filialId);
}
