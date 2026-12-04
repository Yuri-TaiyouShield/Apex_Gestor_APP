package Service;

import Model.Endereco;
import Model.Fornecedor;
import Repository.EnderecoRepository;
import Repository.FornecedorRepository;
import com.apexgestor.shared.web.TenantContextMissingException;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class FornecedorService {

    private final FornecedorRepository fornecedorRepository;
    private final EnderecoRepository enderecoRepository;

    @Autowired
    public FornecedorService(
            FornecedorRepository fornecedorRepository,
            EnderecoRepository enderecoRepository) {
        this.fornecedorRepository = fornecedorRepository;
        this.enderecoRepository = enderecoRepository;
    }

    public List<Fornecedor> listarTodos(Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        return fornecedorRepository.findByEmpresaIdAndFilialIdOrderByRazaoSocialAsc(empresaId, filialId);
    }

    public Optional<Fornecedor> buscarPorId(Long id, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        return fornecedorRepository.findByIdFornecedorAndEmpresaIdAndFilialId(id, empresaId, filialId);
    }

    public Fornecedor salvar(Fornecedor fornecedor, Long empresaId, Long filialId) {
        return salvar(fornecedor, empresaId, filialId, false, null);
    }

    public Fornecedor salvarComEnderecoPermitido(Fornecedor fornecedor, Long empresaId, Long filialId,
            Long ownedEnderecoIdSnapshot) {
        return salvar(fornecedor, empresaId, filialId, true, ownedEnderecoIdSnapshot);
    }

    private Fornecedor salvar(Fornecedor fornecedor, Long empresaId, Long filialId,
            boolean usarSnapshotOwnedEndereco, Long ownedEnderecoIdSnapshot) {
        requireTenant(empresaId, filialId);
        Long empresaAtual = empresaId;
        Long filialAtual = filialId;
        if (fornecedor.getRazaoSocial() == null || fornecedor.getRazaoSocial().isBlank()) {
            throw new IllegalArgumentException("Razao social do fornecedor e obrigatoria.");
        }
        if (fornecedor.getNomeFantasia() == null || fornecedor.getNomeFantasia().isBlank()) {
            throw new IllegalArgumentException("Nome fantasia do fornecedor e obrigatorio.");
        }
        if (fornecedor.getCnpj() == null || fornecedor.getCnpj().isBlank()) {
            throw new IllegalArgumentException("CNPJ do fornecedor e obrigatorio.");
        }
        if (fornecedor.getTelefone() == null || fornecedor.getTelefone().isBlank()) {
            throw new IllegalArgumentException("Telefone do fornecedor e obrigatorio.");
        }
        if (fornecedor.getEndereco() == null || fornecedor.getEndereco().getCep() == null
                || fornecedor.getEndereco().getCep().isBlank()) {
            throw new IllegalArgumentException("Endereco com CEP e obrigatorio para fornecedor.");
        }
        if (fornecedor.getDataCadastro() == null) {
            fornecedor.setDataCadastro(LocalDateTime.now());
        }
        if (fornecedor.getIdFornecedor() == null && fornecedor.getStatus() == 0) {
            fornecedor.setStatus(1);
        }
        if (fornecedor.getIdFornecedor() == null) {
            fornecedor.getEndereco().setIdEndereco(null);
        } else {
            Fornecedor existente = buscarPorId(fornecedor.getIdFornecedor(), empresaAtual, filialAtual)
                    .orElseThrow(() -> new EntityNotFoundException("Fornecedor nao encontrado no escopo da empresa/filial."));
            Endereco enderecoAtual = fornecedor.getEndereco();
            Long incomingEndId = enderecoAtual.getIdEndereco();
            Long ownedEndId = usarSnapshotOwnedEndereco
                    ? ownedEnderecoIdSnapshot
                    : (existente.getEndereco() == null ? null : existente.getEndereco().getIdEndereco());
            if (incomingEndId != null) {
                boolean pertenceAoTenant = enderecoRepository
                        .findByIdEnderecoAndEmpresaIdAndFilialId(incomingEndId, empresaAtual, filialAtual)
                        .isPresent();
                if (!pertenceAoTenant || !incomingEndId.equals(ownedEndId)) {
                    throw new AccessDeniedException("Endereco informado nao pertence ao fornecedor ou ao escopo da empresa/filial.");
                }
            } else if (ownedEndId != null) {
                enderecoAtual.setIdEndereco(ownedEndId);
            }
        }
        fornecedor.getEndereco().setEmpresaId(empresaAtual);
        fornecedor.getEndereco().setFilialId(filialAtual);
        fornecedor.setEmpresaId(empresaAtual);
        fornecedor.setFilialId(filialAtual);
        return fornecedorRepository.save(fornecedor);
    }

    public Fornecedor desativar(Long id, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        Fornecedor fornecedor = buscarPorId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Fornecedor nao encontrado"));
        return desativar(fornecedor, empresaId, filialId);
    }

    private Fornecedor desativar(Fornecedor fornecedor, Long empresaId, Long filialId) {
        fornecedor.setStatus(0);
        fornecedor.setEmpresaId(empresaId);
        fornecedor.setFilialId(filialId);
        return fornecedorRepository.save(fornecedor);
    }

    private void requireTenant(Long empresaId, Long filialId) {
        if (empresaId == null || empresaId <= 0 || filialId == null || filialId <= 0) {
            throw new TenantContextMissingException("Contexto de empresa e filial valido e obrigatorio para operacoes de fornecedor.");
        }
    }
}
