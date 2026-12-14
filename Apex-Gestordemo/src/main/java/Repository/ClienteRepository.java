package Repository;

import Model.Cliente;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    @Override
    @EntityGraph(attributePaths = "enderecos")
    Optional<Cliente> findById(Long id);

    @EntityGraph(attributePaths = "enderecos")
    List<Cliente> findByEmpresaIdAndFilialIdAndDeletedAtIsNullOrderByNomeRazaoAsc(Long empresaId, Long filialId);

    @EntityGraph(attributePaths = "enderecos")
    List<Cliente> findByEmpresaIdAndFilialIdAndAnonimizadoEmIsNullOrderByNomeRazaoAsc(Long empresaId, Long filialId);

    List<Cliente> findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(Long empresaId, Long filialId);

    @EntityGraph(attributePaths = "enderecos")
    Optional<Cliente> findByIdClienteAndEmpresaIdAndFilialId(Long idCliente, Long empresaId, Long filialId);

    @EntityGraph(attributePaths = "enderecos")
    Optional<Cliente> findByIdClienteAndEmpresaIdAndFilialIdAndAnonimizadoEmIsNull(Long idCliente, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "enderecos")
    Optional<Cliente> findWithLockByIdClienteAndEmpresaIdAndFilialId(Long idCliente, Long empresaId, Long filialId);

    /**
     * @deprecated Use {@link #findByCpfCnpjAndEmpresaIdAndFilialId(String, Long, Long)} para isolamento multi-tenant.
     */
    @Deprecated(forRemoval = true)
    Optional<Cliente> findByCpfCnpj(String cpfCnpj);

    Optional<Cliente> findByCpfCnpjAndEmpresaIdAndFilialId(String cpfCnpj, Long empresaId, Long filialId);

    Optional<Cliente> findByTipoDocumentoAndCpfCnpjAndEmpresaIdAndFilialId(
            int tipoDocumento, String cpfCnpj, Long empresaId, Long filialId);

    List<Cliente> findByIdClienteInAndEmpresaIdAndFilialId(
            java.util.Collection<Long> ids, Long empresaId, Long filialId);
}
