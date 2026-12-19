package Service;

import Model.Endereco;
import Repository.EnderecoRepository;
import com.apexgestor.shared.web.TenantContextMissingException;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class EnderecoService {

    private final EnderecoRepository enderecoRepository;

    @Autowired
    public EnderecoService(EnderecoRepository enderecoRepository) {
        this.enderecoRepository = enderecoRepository;
    }

    public List<Endereco> listarTodos(Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        return enderecoRepository.findByEmpresaIdAndFilialIdOrderByCidadeAsc(empresaId, filialId);
    }

    public Optional<Endereco> buscarPorId(Long id, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        return enderecoRepository.findByIdEnderecoAndEmpresaIdAndFilialId(id, empresaId, filialId);
    }

    public Endereco salvar(Endereco endereco, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        if (endereco.getIdEndereco() != null) {
            buscarPorId(endereco.getIdEndereco(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Endereco nao encontrado no escopo da empresa/filial."));
        }
        endereco.setEmpresaId(empresaId);
        endereco.setFilialId(filialId);
        return enderecoRepository.save(endereco);
    }

    public void deletar(Long id, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        Endereco endereco = buscarPorId(id, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Endereco nao encontrado no tenant."));
        enderecoRepository.delete(endereco);
    }

    private void requireTenant(Long empresaId, Long filialId) {
        if (empresaId == null || empresaId <= 0 || filialId == null || filialId <= 0) {
            throw new TenantContextMissingException("Contexto de empresa e filial valido e obrigatorio para operacoes de endereco.");
        }
    }
}
