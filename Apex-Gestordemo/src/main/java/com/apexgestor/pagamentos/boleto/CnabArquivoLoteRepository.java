package com.apexgestor.pagamentos.boleto;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CnabArquivoLoteRepository extends JpaRepository<CnabArquivoLote, Long> {

    Optional<CnabArquivoLote> findByEmpresaIdAndFilialIdAndTipoArquivoAndHashSha256(
            Long empresaId, Long filialId, CnabTipoArquivo tipoArquivo, String hashSha256);

    long countByEmpresaIdAndFilialIdAndCodigoBancoAndTipoArquivo(
            Long empresaId, Long filialId, String codigoBanco, CnabTipoArquivo tipoArquivo);

    Page<CnabArquivoLote> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);
}
