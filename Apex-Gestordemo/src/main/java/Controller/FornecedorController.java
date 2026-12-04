package Controller;

import DTO.EnderecoResumoDTO;
import DTO.FornecedorRequestDTO;
import DTO.FornecedorResponseDTO;
import Model.Fornecedor;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.FornecedorService;
import Service.PrivacyGuardService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.financeiro.analitico.FornecedorQueryRepository;
import com.apexgestor.financeiro.analitico.PaginacaoQueryService;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Fornecedores", description = "Cadastro e gestao de fornecedores")
@RequestMapping({"/api/fornecedores", "/api/v1/fornecedores"})
public class FornecedorController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "idFornecedor", "razaoSocial", "nomeFantasia", "cnpj", "dataCadastro", "status");

    private final FornecedorService fornecedorService;
    private final FornecedorQueryRepository fornecedorQueryRepository;
    private final PaginacaoQueryService paginacaoQueryService;
    private final PrivacyGuardService privacyGuardService;
    private final AuditTrailService auditTrailService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;

    @Autowired
    public FornecedorController(
            FornecedorService fornecedorService,
            FornecedorQueryRepository fornecedorQueryRepository,
            PaginacaoQueryService paginacaoQueryService,
            PrivacyGuardService privacyGuardService,
            AuditTrailService auditTrailService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService) {
        this.fornecedorService = fornecedorService;
        this.fornecedorQueryRepository = fornecedorQueryRepository;
        this.paginacaoQueryService = paginacaoQueryService;
        this.privacyGuardService = privacyGuardService;
        this.auditTrailService = auditTrailService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
    }

    @GetMapping
    @Operation(summary = "Listar todos os fornecedores do tenant")
    public List<FornecedorResponseDTO> listarTodos(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SUPPLIER_VIEW, "Fornecedores", "listar fornecedores");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        auditTrailService.registrarPrivacidade(
                fullAccess ? "FORNECEDOR_LISTA_VISUALIZADA_COMPLETA" : "FORNECEDOR_LISTA_VISUALIZADA_MASCARADA",
                "Fornecedor",
                null,
                "Fornecedores",
                null,
                "consulta=listagem",
                request,
                "Consulta operacional de fornecedores.");
        return fornecedorService.listarTodos(empresaId(request), filialId(request)).stream()
                .map(fornecedor -> toResponse(fornecedor, fullAccess))
                .toList();
    }

    @GetMapping("/paginado")
    @Operation(summary = "Listar fornecedores paginados com busca, filtro de status e ordenacao")
    public PageResponse<FornecedorResponseDTO> listarPaginado(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer status,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SUPPLIER_VIEW, "Fornecedores", "listar fornecedores paginado");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORT_FIELDS, Sort.by(Sort.Direction.ASC, "razaoSocial"));
        Specification<Fornecedor> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId(request), filialId(request)),
                TenantSpecificationUtils.byStatus(status),
                TenantSpecificationUtils.textSearch(q, "razaoSocial", "nomeFantasia", "cnpj", "email"));
        return paginacaoQueryService.consultar(
                fornecedorQueryRepository, spec, pageable, fornecedor -> toResponse(fornecedor, fullAccess));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar fornecedor por ID")
    public ResponseEntity<FornecedorResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SUPPLIER_VIEW, "Fornecedores", "consultar fornecedor");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Fornecedor fornecedor = fornecedorService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Fornecedor nao encontrado."));
        auditTrailService.registrarPrivacidade(
                fullAccess ? "FORNECEDOR_VISUALIZADO_COMPLETO" : "FORNECEDOR_VISUALIZADO_MASCARADO",
                "Fornecedor",
                fornecedor.getIdFornecedor(),
                "Fornecedores",
                null,
                "consulta=detalhe",
                request,
                "Visualizacao contextual de fornecedor.");
        return ResponseEntity.ok(toResponse(fornecedor, fullAccess));
    }

    @PostMapping
    public ResponseEntity<FornecedorResponseDTO> criar(@Valid @RequestBody FornecedorRequestDTO requestBody,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SUPPLIER_CREATE, "Fornecedores", "criar fornecedor");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Fornecedor salvo = fornecedorService.salvar(toEntity(requestBody, null, true), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                "FORNECEDOR_CRIADO",
                "Fornecedor",
                salvo.getIdFornecedor(),
                "Fornecedores",
                null,
                resumoFornecedor(salvo),
                request,
                "Cadastro operacional de fornecedor.");
        return new ResponseEntity<>(toResponse(salvo, fullAccess),
                HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<FornecedorResponseDTO> atualizar(@PathVariable Long id,
            @Valid @RequestBody FornecedorRequestDTO requestBody,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SUPPLIER_UPDATE, "Fornecedores", "atualizar fornecedor");
        boolean fullAccess = privacyGuardService.canViewSensitiveData(request);
        Fornecedor existente = fornecedorService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Fornecedor nao encontrado."));
        boolean desativandoViaPut = requestBody.status() != null
                && requestBody.status() == 0
                && existente.getStatus() != 0;
        if (desativandoViaPut) {
            authorizationService.require(request, ApexPermission.SUPPLIER_DISABLE, "Fornecedores",
                    "desativar fornecedor");
        }
        String anterior = resumoFornecedor(existente);
        Long ownedEnderecoId = existente.getEndereco() == null
                ? null
                : existente.getEndereco().getIdEndereco();
        Fornecedor salvo = fornecedorService.salvarComEnderecoPermitido(
                toEntity(requestBody, existente, fullAccess),
                empresaId(request),
                filialId(request),
                ownedEnderecoId);
        auditTrailService.registrarPrivacidade(
                desativandoViaPut ? "FORNECEDOR_DESATIVADO" : "FORNECEDOR_ATUALIZADO",
                "Fornecedor",
                salvo.getIdFornecedor(),
                "Fornecedores",
                anterior,
                resumoFornecedor(salvo),
                request,
                desativandoViaPut
                        ? "Desativacao de fornecedor via atualizacao cadastral."
                        : "Atualizacao operacional de fornecedor.");
        return ResponseEntity.ok(toResponse(salvo, fullAccess));
    }

    @PatchMapping("/{id}/desativar")
    @Operation(summary = "Desativar fornecedor")
    public ResponseEntity<FornecedorResponseDTO> desativar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SUPPLIER_DISABLE, "Fornecedores", "desativar fornecedor");
        Fornecedor salvo = fornecedorService.desativar(id, empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade(
                "FORNECEDOR_DESATIVADO",
                "Fornecedor",
                salvo.getIdFornecedor(),
                "Fornecedores",
                null,
                resumoFornecedor(salvo),
                request,
                "Fornecedor desativado sem exclusao fisica.");
        return ResponseEntity.ok(toResponse(salvo, privacyGuardService.canViewSensitiveData(request)));
    }

    private Fornecedor toEntity(FornecedorRequestDTO request, Fornecedor existente, boolean fullAccess) {
        Fornecedor fornecedor = existente == null ? new Fornecedor() : existente;
        if (request.status() != null) {
            fornecedor.setStatus(request.status());
        }
        fornecedor.setRazaoSocial(request.razaoSocial());
        fornecedor.setNomeFantasia(request.nomeFantasia());
        fornecedor.setInscricaoEstadual(request.inscricaoEstadual());
        fornecedor.setSituacaoFiscal(request.situacaoFiscal());
        fornecedor.setCondicoesPagamento(request.condicoesPagamento());
        fornecedor.setObservacoes(request.observacoes());
        if (existente == null || fullAccess) {
            rejectMaskedPii(request);
            fornecedor.setCnpj(privacyGuardService.normalizeDocument(request.cnpj()));
            fornecedor.setEmail(request.email());
            fornecedor.setTelefone(privacyGuardService.normalizeDocument(request.telefone()));
            fornecedor.setCelular(privacyGuardService.normalizeDocument(request.celular()));
            fornecedor.setDadosBancarios(request.dadosBancarios());
            if (request.endereco() != null) {
                fornecedor.setEndereco(request.endereco().toEntity());
            }
        }
        return fornecedor;
    }

    private void rejectMaskedPii(FornecedorRequestDTO request) {
        if (privacyGuardService.isMaskedValue(request.cnpj())
                || privacyGuardService.isMaskedValue(request.email())
                || privacyGuardService.isMaskedValue(request.telefone())
                || privacyGuardService.isMaskedValue(request.celular())
                || privacyGuardService.isMaskedValue(request.dadosBancarios())) {
            throw new IllegalArgumentException("Payload contem marcadores de mascara LGPD e nao pode ser persistido.");
        }
        EnderecoResumoDTO endereco = request.endereco();
        if (endereco != null && (privacyGuardService.isMaskedValue(endereco.cep())
                || privacyGuardService.isMaskedValue(endereco.logradouro())
                || privacyGuardService.isMaskedValue(endereco.bairro())
                || privacyGuardService.isMaskedValue(endereco.numero())
                || privacyGuardService.isMaskedValue(endereco.complemento())
                || privacyGuardService.isMaskedValue(endereco.cidade())
                || privacyGuardService.isMaskedValue(endereco.estado()))) {
            throw new IllegalArgumentException("Endereco contem marcadores de mascara LGPD e nao pode ser persistido.");
        }
    }

    private FornecedorResponseDTO toResponse(Fornecedor fornecedor, boolean fullAccess) {
        return new FornecedorResponseDTO(
                fornecedor.getIdFornecedor(),
                fornecedor.getStatus(),
                fornecedor.getRazaoSocial(),
                fornecedor.getNomeFantasia(),
                fullAccess ? fornecedor.getCnpj() : privacyGuardService.maskDocument(fornecedor.getCnpj()),
                fornecedor.getInscricaoEstadual(),
                fullAccess ? fornecedor.getEmail() : privacyGuardService.maskEmail(fornecedor.getEmail()),
                fornecedor.getDataCadastro(),
                fullAccess ? fornecedor.getTelefone() : privacyGuardService.maskPhone(fornecedor.getTelefone()),
                fullAccess ? fornecedor.getCelular() : privacyGuardService.maskPhone(fornecedor.getCelular()),
                fornecedor.getSituacaoFiscal(),
                fornecedor.getCondicoesPagamento(),
                fullAccess ? fornecedor.getDadosBancarios() : "***",
                fornecedor.getObservacoes(),
                fornecedor.getEmpresaId(),
                fornecedor.getFilialId(),
                privacyGuardService.maskAddress(fornecedor.getEndereco(), fullAccess),
                "PROTEGIDO",
                !fullAccess);
    }

    private String resumoFornecedor(Fornecedor fornecedor) {
        return "id=" + fornecedor.getIdFornecedor()
                + ";razaoSocial=" + fornecedor.getRazaoSocial()
                + ";cnpj=" + privacyGuardService.maskDocument(fornecedor.getCnpj())
                + ";status=" + fornecedor.getStatus();
    }

    private Long empresaId(HttpServletRequest request) {
        return tenantScopeService.empresaId(request);
    }

    private Long filialId(HttpServletRequest request) {
        return tenantScopeService.filialId(request);
    }
}
