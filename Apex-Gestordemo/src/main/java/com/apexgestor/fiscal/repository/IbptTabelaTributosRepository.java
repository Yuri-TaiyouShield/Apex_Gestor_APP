package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.IbptTabelaTributos;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface IbptTabelaTributosRepository extends JpaRepository<IbptTabelaTributos, Long> {

    Optional<IbptTabelaTributos> findFirstByNcmAndExTipiAndUfAndVigenciaInicioLessThanEqualAndVigenciaFimGreaterThanEqualOrderByVigenciaInicioDesc(
            String ncm, String exTipi, String uf, LocalDate inicio, LocalDate fim);

    Optional<IbptTabelaTributos> findByNcmAndExTipiAndUfAndVigenciaInicio(
            String ncm, String exTipi, String uf, LocalDate vigenciaInicio);
}
