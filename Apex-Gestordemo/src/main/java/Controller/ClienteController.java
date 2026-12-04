package Controller;

import DTO.ClienteRequestDTO;
import DTO.ClienteResponseDTO;
import DTO.ConsentimentoRequestDTO;
import DTO.EnderecoResumoDTO;
import Model.Cliente;
import Model.Endereco;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.ClienteService;
import Service.ConsentimentoPrivacidadeService;
import Service.PrivacyGuardService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.financeiro.analitico.ClienteQueryRepository;
import com.apexgestor.financeiro.analitico.PaginacaoQueryService;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.LinkedHashSet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@Tag(name = "Clientes", description = "Cadastro, LGPD e gestao operacional de clientes")
@RequestMapping({"/api/clientes", "/api/v1/clientes"})
public class ClienteController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "idCliente", "nomeRazao", "nomeFantasia", "cpfCnpj", "dataCadastro", "status");

    private final ClienteService clienteService;
    private final ClienteQueryRepository clienteQueryRepository;
    private final PaginacaoQueryService paginacaoQueryService;
    private final PrivacyGuardService privacyGuardService;
    private final AuditTrailService auditTrailService;
    private final ConsentimentoPrivacidadeService consentimentoService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;

    @Autowired
    public ClienteController(
            ClienteService clienteService,
            ClienteQueryRepository clienteQueryRepository,
            PaginacaoQueryService paginacaoQueryService,
            PrivacyGuardService privacyGuardService,
            AuditTrailService auditTrailService,
            ConsentimentoPrivacidadeService consentimentoService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService) {
        this.clienteService = clienteService;
        this.clienteQueryRepository = clienteQueryRepository;
        this.paginacaoQueryService = paginacaoQueryService;
        this.privacyGuardService = privacyGuardService;
        this.auditTrailService = auditTrailService;
        this.consentimentoService = consentimentoService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
    }

    @GetMapping
    @Operation(summary = "Listar todos os clientes do tenant")
    public List<ClienteResponseDTO> listarTodos(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CUSTOMER_VIEW, "Clientes", "listar clientes");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        auditTrailService.registrarPrivacidade(
                fullAccess ? "CLIENTE_LISTA_VISUALIZADA_COMPLETA" : "CLIENTE_LISTA_VISUALIZADA_MASCARADA",
                "Cliente",
                null,
                "Clientes",
                null,
                "total=consulta",
                request,
                "Consulta operacional de clientes.");
        return clienteService.listarTodos(empresaId(request), filialId(request)).stream()
                .map(cliente -> toResponse(cliente, fullAccess))
                .toList();
    }

    @GetMapping("/paginado")
    @Operation(summary = "Listar clientes paginados com filtros e ordenacao")
    public PageResponse<ClienteResponseDTO> listarPaginado(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer status,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CUSTOMER_VIEW, "Clientes", "listar clientes paginado");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORT_FIELDS, Sort.by(Sort.Direction.ASC, "nomeRazao"));
        Specification<Cliente> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId(request), filialId(request)),
                TenantSpecificationUtils.byStatus(status),
                TenantSpecificationUtils.textSearch(q, "nomeRazao", "nomeFantasia", "cpfCnpj", "email"));
        return paginacaoQueryService.consultar(
                clienteQueryRepository, spec, pageable, cliente -> toResponse(cliente, fullAccess));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar cliente por ID")
    public ResponseEntity<ClienteResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CUSTOMER_VIEW, "Clientes", "consultar cliente");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Cliente cliente = clienteService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Cliente nao encontrado."));
        auditTrailService.registrarPrivacidade(
                fullAccess ? "CLIENTE_VISUALIZADO_COMPLETO" : "CLIENTE_VISUALIZADO_MASCARADO",
                "Cliente",
                cliente.getIdCliente(),
                "Clientes",
                null,
                "consulta=detalhe",
                request,
                "Visualizacao contextual de cadastro.");
        return ResponseEntity.ok(toResponse(cliente, fullAccess));
    }

    @PostMapping
    public ResponseEntity<ClienteResponseDTO> criar(@Valid @RequestBody ClienteRequestDTO requestBody,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CUSTOMER_CREATE, "Clientes", "criar cliente");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Cliente salvo = clienteService.salvar(toEntity(requestBody, null, true), empresaId(request), filialId(request));
        registrarConsentimentoCadastro(salvo, requestBody, request);
        auditTrailService.registrarPrivacidade(
                "CLIENTE_CRIADO",
                "Cliente",
                salvo.getIdCliente(),
                "Clientes",
                null,
                resumoCliente(salvo),
                request,
                "Cadastro operacional de cliente.");
        return new ResponseEntity<>(toResponse(salvo, fullAccess),
                HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ClienteResponseDTO> atualizar(@PathVariable Long id,
            @Valid @RequestBody ClienteRequestDTO requestBody,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CUSTOMER_UPDATE, "Clientes", "atualizar cliente");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Cliente existente = clienteService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Cliente nao encontrado."));
        if (existente.getAnonimizadoEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cliente anonimizado nao pode ser alterado ou reativado.");
        }
        boolean desativandoViaPut = requestBody.status() != null
                && requestBody.status() == 0
                && existente.getStatus() != 0;
        if (desativandoViaPut) {
            authorizationService.require(request, ApexPermission.CUSTOMER_DISABLE, "Clientes",
                    "desativar cliente");
        }
        String anterior = resumoCliente(existente);
        java.util.Set<Long> enderecosPermitidos = existente.getEnderecos() == null
                ? java.util.Set.of()
                : existente.getEnderecos().stream()
                        .map(Model.Endereco::getIdEndereco)
                        .filter(java.util.Objects::nonNull)
                        .collect(Collectors.toSet());
        Cliente salvo = clienteService.salvar(
                toEntity(requestBody, existente, fullAccess),
                empresaId(request),
                filialId(request),
                privacyGuardService.currentUserLogin(request),
                enderecosPermitidos);
        registrarConsentimentoCadastro(salvo, requestBody, request);
        auditTrailService.registrarPrivacidade(
                desativandoViaPut ? "CLIENTE_DESATIVADO" : "CLIENTE_ATUALIZADO",
                "Cliente",
                salvo.getIdCliente(),
                "Clientes",
                anterior,
                resumoCliente(salvo),
                request,
                desativandoViaPut
                        ? "Desativacao de cliente via atualizacao cadastral."
                        : "Atualizacao operacional de cliente.");
        return ResponseEntity.ok(toResponse(salvo, fullAccess));
    }

    @PatchMapping("/{id}/desativar")
    @Operation(summary = "Desativar cliente (soft delete)")
    public ResponseEntity<ClienteResponseDTO> desativar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CUSTOMER_DISABLE, "Clientes", "desativar cliente");
        String actor = privacyGuardService.currentUserLogin(request);
        Cliente salvo = clienteService.desativar(id, empresaId(request), filialId(request), actor);
        auditTrailService.registrarPrivacidade(
                "CLIENTE_DESATIVADO",
                "Cliente",
                salvo.getIdCliente(),
                "Clientes",
                null,
                resumoCliente(salvo),
                request,
                "Soft delete aplicado; retencao mantida para historico operacional.");
        return ResponseEntity.ok(toResponse(salvo, privacyGuardService.canViewSensitiveData(request)));
    }

    @PatchMapping("/{id}/reativar")
    @Operation(summary = "Reativar cliente desativado")
    public ResponseEntity<ClienteResponseDTO> reativar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CUSTOMER_UPDATE, "Clientes", "reativar cliente");
        Cliente salvo = clienteService.reativar(id, empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                "CLIENTE_REATIVADO",
                "Cliente",
                salvo.getIdCliente(),
                "Clientes",
                null,
                resumoCliente(salvo),
                request,
                "Cliente reativado para operacao.");
        return ResponseEntity.ok(toResponse(salvo, privacyGuardService.canViewSensitiveData(request)));
    }

    private Cliente toEntity(ClienteRequestDTO request, Cliente existente, boolean fullAccess) {
        Cliente cliente = existente == null ? new Cliente() : existente;
        cliente.setNomeRazao(request.nomeRazao());
        cliente.setNomeFantasia(request.nomeFantasia());
        cliente.setRgIe(request.rgIe());
        cliente.setSituacaoFiscal(request.situacaoFiscal());
        if (request.observacoes() != null || existente == null) {
            cliente.setObservacoes(request.observacoes());
        }
        if (request.status() != null) {
            cliente.setStatus(request.status());
        }
        if (existente == null || fullAccess) {
            rejectMaskedPii(request);
            cliente.setTelefone(privacyGuardService.normalizeDocument(request.telefone()));
            cliente.setCelular(privacyGuardService.normalizeDocument(request.celular()));
            cliente.setEmail(request.email());
            cliente.setTipoDocumento(request.tipoDocumento());
            cliente.setCpfCnpj(privacyGuardService.normalizeDocument(request.cpfCnpj()));
            if (request.enderecos() != null) {
                cliente.setEnderecos(request.enderecos().stream()
                        .map(EnderecoResumoDTO::toEntity)
                        .collect(Collectors.toCollection(LinkedHashSet::new)));
            }
        }
        return cliente;
    }

    private void rejectMaskedPii(ClienteRequestDTO request) {
        if (privacyGuardService.isMaskedValue(request.telefone())
                || privacyGuardService.isMaskedValue(request.celular())
                || privacyGuardService.isMaskedValue(request.email())
                || privacyGuardService.isMaskedValue(request.cpfCnpj())) {
            throw new IllegalArgumentException("Payload contem marcadores de mascara LGPD e nao pode ser persistido.");
        }
        if (request.enderecos() != null) {
            for (EnderecoResumoDTO endereco : request.enderecos()) {
                if (endereco != null && (privacyGuardService.isMaskedValue(endereco.cep())
                        || privacyGuardService.isMaskedValue(endereco.logradouro())
                        || privacyGuardService.isMaskedValue(endereco.bairro())
                        || privacyGuardService.isMaskedValue(endereco.numero())
                        || privacyGuardService.isMaskedValue(endereco.complemento())
                        || privacyGuardService.isMaskedValue(endereco.cidade())
                        || privacyGuardService.isMaskedValue(endereco.estado()))) {
                    throw new IllegalArgumentException(
                            "Endereco contem marcadores de mascara LGPD e nao pode ser persistido.");
                }
            }
        }
    }

    private ClienteResponseDTO toResponse(Cliente cliente, boolean fullAccess) {
        Set<EnderecoResumoDTO> enderecos = cliente.getEnderecos() == null ? Set.of()
                : cliente.getEnderecos().stream()
                        .map(endereco -> privacyGuardService.maskAddress(endereco, fullAccess))
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        return new ClienteResponseDTO(
                cliente.getIdCliente(),
                cliente.getNomeRazao(),
                cliente.getNomeFantasia(),
                fullAccess ? cliente.getTelefone() : privacyGuardService.maskPhone(cliente.getTelefone()),
                fullAccess ? cliente.getCelular() : privacyGuardService.maskPhone(cliente.getCelular()),
                fullAccess ? cliente.getEmail() : privacyGuardService.maskEmail(cliente.getEmail()),
                cliente.getTipoDocumento(),
                fullAccess ? cliente.getCpfCnpj() : privacyGuardService.maskDocument(cliente.getCpfCnpj()),
                cliente.getRgIe(),
                cliente.getSituacaoFiscal(),
                cliente.getObservacoes(),
                cliente.getDataCadastro(),
                cliente.getStatus(),
                cliente.getEmpresaId(),
                cliente.getFilialId(),
                enderecos,
                cliente.getAnonimizadoEm() != null,
                cliente.getAnonimizadoEm() != null ? "ANONIMIZADO" : "PROTEGIDO",
                !fullAccess);
    }

    private void registrarConsentimentoCadastro(Cliente cliente, ClienteRequestDTO requestBody,
            HttpServletRequest request) {
        if (requestBody.consentimento() == null || !Boolean.TRUE.equals(requestBody.consentimento().aceito())) {
            return;
        }
        consentimentoService.registrar(new ConsentimentoRequestDTO(
                String.valueOf(cliente.getIdCliente()),
                "CLIENTE",
                cliente.getCpfCnpj(),
                requestBody.consentimento().finalidade(),
                requestBody.consentimento().versao(),
                requestBody.consentimento().canal()), request);
    }

    private String resumoCliente(Cliente cliente) {
        return "id=" + cliente.getIdCliente()
                + ";nome=" + cliente.getNomeRazao()
                + ";documento=" + privacyGuardService.maskDocument(cliente.getCpfCnpj())
                + ";status=" + cliente.getStatus();
    }

    private Long empresaId(HttpServletRequest request) {
        return tenantScopeService.empresaId(request);
    }

    private Long filialId(HttpServletRequest request) {
        return tenantScopeService.filialId(request);
    }
}
