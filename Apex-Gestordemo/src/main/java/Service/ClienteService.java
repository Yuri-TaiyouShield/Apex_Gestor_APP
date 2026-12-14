package Service;

import Model.Cliente;
import Model.Endereco;
import Repository.ClienteRepository;
import Repository.EnderecoRepository;
import com.apexgestor.logistica.cadastro.LogisticaRegiaoEntregaRepository;
import com.apexgestor.shared.web.TenantContextMissingException;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final EnderecoRepository enderecoRepository;
    private final LogisticaRegiaoEntregaRepository regiaoEntregaRepository;

    public ClienteService(
            ClienteRepository clienteRepository,
            EnderecoRepository enderecoRepository) {
        this(clienteRepository, enderecoRepository, null);
    }

    @Autowired
    public ClienteService(
            ClienteRepository clienteRepository,
            EnderecoRepository enderecoRepository,
            ObjectProvider<LogisticaRegiaoEntregaRepository> regiaoEntregaProvider) {
        this.clienteRepository = clienteRepository;
        this.enderecoRepository = enderecoRepository;
        this.regiaoEntregaRepository = regiaoEntregaProvider == null ? null : regiaoEntregaProvider.getIfAvailable();
    }

    public List<Cliente> listarTodos(Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        return clienteRepository.findByEmpresaIdAndFilialIdAndAnonimizadoEmIsNullOrderByNomeRazaoAsc(empresaId, filialId);
    }

    public Optional<Cliente> buscarPorId(Long id, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        return clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(id, empresaId, filialId);
    }

    public Cliente salvar(Cliente cliente, Long empresaId, Long filialId) {
        return salvar(cliente, empresaId, filialId, "sistema");
    }

    public Cliente salvar(Cliente cliente, Long empresaId, Long filialId, String actorLogin) {
        return salvar(cliente, empresaId, filialId, actorLogin, null);
    }

    public Cliente salvar(Cliente cliente, Long empresaId, Long filialId, String actorLogin,
            Set<Long> enderecosPermitidosSnapshot) {
        requireTenant(empresaId, filialId);
        Long empresaAtual = empresaId;
        Long filialAtual = filialId;
        if (cliente.getNomeRazao() == null || cliente.getNomeRazao().isBlank()) {
            throw new IllegalArgumentException("Nome/Razao social do cliente e obrigatorio.");
        }
        if (cliente.getTelefone() == null || cliente.getTelefone().isBlank()) {
            throw new IllegalArgumentException("Telefone do cliente e obrigatorio.");
        }
        if (cliente.getCpfCnpj() == null || cliente.getCpfCnpj().isBlank()) {
            throw new IllegalArgumentException("CPF/CNPJ do cliente e obrigatorio.");
        }
        if (cliente.getEnderecos() == null || cliente.getEnderecos().isEmpty()) {
            throw new IllegalArgumentException("Informe ao menos um endereco para o cliente.");
        }
        Cliente existente = null;
        if (cliente.getIdCliente() != null) {
            existente = buscarPorId(cliente.getIdCliente(), empresaAtual, filialAtual)
                    .orElseThrow(() -> new EntityNotFoundException("Cliente nao encontrado no escopo da empresa/filial."));
            if (existente.getAnonimizadoEm() != null || cliente.getAnonimizadoEm() != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cliente anonimizado nao pode ser alterado ou reativado.");
            }
        } else if (cliente.getAnonimizadoEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cliente anonimizado nao pode ser salvo.");
        }

        Set<Long> enderecosPermitidos;
        if (enderecosPermitidosSnapshot != null) {
            enderecosPermitidos = enderecosPermitidosSnapshot;
        } else {
            enderecosPermitidos = existente == null || existente.getEnderecos() == null
                    ? Set.of()
                    : existente.getEnderecos().stream()
                            .map(Endereco::getIdEndereco)
                            .filter(java.util.Objects::nonNull)
                            .collect(Collectors.toSet());
        }

        cliente.getEnderecos().forEach(endereco -> {
            if (endereco.getCep() == null || endereco.getCep().isBlank()) {
                throw new IllegalArgumentException("CEP do endereco do cliente e obrigatorio.");
            }
            if (cliente.getIdCliente() == null) {
                endereco.setIdEndereco(null);
            } else if (endereco.getIdEndereco() != null) {
                boolean pertenceAoTenant = enderecoRepository
                        .findByIdEnderecoAndEmpresaIdAndFilialId(endereco.getIdEndereco(), empresaAtual, filialAtual)
                        .isPresent();
                if (!pertenceAoTenant || !enderecosPermitidos.contains(endereco.getIdEndereco())) {
                    throw new AccessDeniedException("Endereco informado nao pertence ao cliente ou ao escopo da empresa/filial.");
                }
            }
            if (endereco.getRegiaoEntregaId() != null && regiaoEntregaRepository != null) {
                regiaoEntregaRepository.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(
                                endereco.getRegiaoEntregaId(), empresaAtual, filialAtual)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Regiao de entrega nao encontrada no escopo da empresa/filial."));
            }
            endereco.setEmpresaId(empresaAtual);
            endereco.setFilialId(filialAtual);
        });

        if (cliente.getDataCadastro() == null) {
            cliente.setDataCadastro(LocalDateTime.now());
        }
        if (cliente.getIdCliente() == null && cliente.getStatus() == 0) {
            cliente.setStatus(1);
        }
        if (cliente.getIdCliente() != null && cliente.getStatus() == 1) {
            cliente.setDeletedAt(null);
            cliente.setDeletedBy(null);
            cliente.setMotivoRetencao(null);
        } else if (existente != null && cliente.getStatus() == 0 && existente.getStatus() != 0) {
            preencherMetadadosDesativacao(cliente, actorLogin);
        }
        if (cliente.getEmpresaId() == null) {
            cliente.setEmpresaId(empresaAtual);
        }
        if (cliente.getFilialId() == null) {
            cliente.setFilialId(filialAtual);
        }
        if (!cliente.getEmpresaId().equals(empresaAtual) || !cliente.getFilialId().equals(filialAtual)) {
            throw new IllegalArgumentException("Cliente fora do escopo da empresa/filial ativa.");
        }
        clienteRepository.findByTipoDocumentoAndCpfCnpjAndEmpresaIdAndFilialId(
                cliente.getTipoDocumento(), cliente.getCpfCnpj(), empresaAtual, filialAtual)
                .filter(outro -> cliente.getIdCliente() == null || !outro.getIdCliente().equals(cliente.getIdCliente()))
                .ifPresent(outro -> {
                    throw new IllegalArgumentException("Ja existe cliente cadastrado com este CPF/CNPJ nesta filial.");
                });
        return clienteRepository.save(cliente);
    }

    public Cliente desativar(Long id, Long empresaId, Long filialId) {
        return desativar(id, empresaId, filialId, "sistema");
    }

    public Cliente desativar(Long id, Long empresaId, Long filialId, String actorLogin) {
        requireTenant(empresaId, filialId);
        Cliente cliente = buscarPorId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Cliente nao encontrado"));
        return aplicarDesativacao(cliente, actorLogin);
    }

    public Cliente reativar(Long id, Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        Cliente cliente = buscarPorId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Cliente nao encontrado"));
        if (cliente.getAnonimizadoEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cliente anonimizado nao pode ser reativado.");
        }
        cliente.setStatus(1);
        cliente.setDeletedAt(null);
        cliente.setDeletedBy(null);
        cliente.setMotivoRetencao(null);
        return clienteRepository.save(cliente);
    }

    private void requireTenant(Long empresaId, Long filialId) {
        if (empresaId == null || empresaId <= 0 || filialId == null || filialId <= 0) {
            throw new TenantContextMissingException("Contexto de empresa e filial valido e obrigatorio para operacoes de cliente.");
        }
    }

    private Cliente aplicarDesativacao(Cliente cliente, String actorLogin) {
        if (cliente.getAnonimizadoEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cliente anonimizado nao pode ser alterado ou desativado.");
        }
        preencherMetadadosDesativacao(cliente, actorLogin);
        return clienteRepository.save(cliente);
    }

    private void preencherMetadadosDesativacao(Cliente cliente, String actorLogin) {
        String ator = actorLogin == null || actorLogin.isBlank() ? "sistema" : actorLogin;
        cliente.setStatus(0);
        if (cliente.getDeletedAt() == null) {
            cliente.setDeletedAt(LocalDateTime.now());
        }
        cliente.setDeletedBy(ator);
        cliente.setMotivoRetencao("Registro mantido para historico operacional, financeiro e auditoria.");
    }
}
