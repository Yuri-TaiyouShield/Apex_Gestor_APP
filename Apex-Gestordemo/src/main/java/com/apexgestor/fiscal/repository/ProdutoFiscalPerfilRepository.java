package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.ProdutoFiscalPerfil;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProdutoFiscalPerfilRepository extends JpaRepository<ProdutoFiscalPerfil, Long> {

    Optional<ProdutoFiscalPerfil> findByEmpresaIdAndFilialIdAndProdutoId(
            Long empresaId, Long filialId, Long produtoId);

    List<ProdutoFiscalPerfil> findByEmpresaIdAndFilialId(Long empresaId, Long filialId);
}
