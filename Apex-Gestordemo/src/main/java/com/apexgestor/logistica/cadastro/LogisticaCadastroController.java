package com.apexgestor.logistica.cadastro;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.cadastro.LogisticaCadastroDtos.*;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/logistica", "/api/v1/logistica"})
@Tag(name = "Logistica Cadastros", description = "Frota, equipe, regioes, rotas, enderecos de estoque, janelas, bloqueios e motivos")
public class LogisticaCadastroController {

    private static final Set<String> SORTS_CODIGO_NOME = Set.of("codigo", "nome", "criadoEm", "ativo");
    private static final Set<String> SORTS_VEICULO = Set.of("placa", "modelo", "status", "criadoEm", "ativo");
    private static final Set<String> SORTS_PESSOA = Set.of("nome", "status", "criadoEm", "ativo");
    private static final Set<String> SORTS_BLOQUEIO = Set.of("dataBloqueio", "tipoBloqueio", "criadoEm");
    private static final Set<String> SORTS_ENDERECO_EST = Set.of("codigo", "deposito", "rua", "ordemPicking", "criadoEm");
    private static final Set<String> SORTS_MOTIVO = Set.of("codigo", "descricao", "categoria", "criadoEm", "ativo");

    private final LogisticaCadastroService service;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public LogisticaCadastroController(
            LogisticaCadastroService service,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.service = service;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    // --- Veiculos ---
    @GetMapping("/veiculos")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<VeiculoResponse> listarVeiculos(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar veiculos");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_VEICULO, Sort.by(Sort.Direction.ASC, "placa"));
        return service.listarVeiculos(q, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/veiculos/{id}")
    @PreAuthorize("isAuthenticated()")
    public VeiculoResponse obterVeiculo(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireView(req, "consultar veiculo");
        return service.obterVeiculo(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/veiculos")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<VeiculoResponse> criarVeiculo(
            @Valid @RequestBody VeiculoRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "criar veiculo");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarVeiculo(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/veiculos/{id}")
    @PreAuthorize("isAuthenticated()")
    public VeiculoResponse atualizarVeiculo(
            @PathVariable Long id, @Valid @RequestBody VeiculoRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "atualizar veiculo");
        return service.salvarVeiculo(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @PatchMapping("/veiculos/{id}/desativar")
    @PreAuthorize("isAuthenticated()")
    public VeiculoResponse desativarVeiculo(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "desativar veiculo");
        return service.desativarVeiculo(id, scope.empresaId(), scope.filialId(), req);
    }

    // --- Motoristas ---
    @GetMapping("/motoristas")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<MotoristaResponse> listarMotoristas(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar motoristas");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_PESSOA, Sort.by(Sort.Direction.ASC, "nome"));
        return service.listarMotoristas(q, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/motoristas/{id}")
    @PreAuthorize("isAuthenticated()")
    public MotoristaResponse obterMotorista(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireView(req, "consultar motorista");
        return service.obterMotorista(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/motoristas")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<MotoristaResponse> criarMotorista(
            @Valid @RequestBody MotoristaRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "criar motorista");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarMotorista(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/motoristas/{id}")
    @PreAuthorize("isAuthenticated()")
    public MotoristaResponse atualizarMotorista(
            @PathVariable Long id, @Valid @RequestBody MotoristaRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "atualizar motorista");
        return service.salvarMotorista(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @PatchMapping("/motoristas/{id}/desativar")
    @PreAuthorize("isAuthenticated()")
    public MotoristaResponse desativarMotorista(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "desativar motorista");
        return service.desativarMotorista(id, scope.empresaId(), scope.filialId(), req);
    }

    // --- Ajudantes ---
    @GetMapping("/ajudantes")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<AjudanteResponse> listarAjudantes(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar ajudantes");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_PESSOA, Sort.by(Sort.Direction.ASC, "nome"));
        return service.listarAjudantes(q, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/ajudantes/{id}")
    @PreAuthorize("isAuthenticated()")
    public AjudanteResponse obterAjudante(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireView(req, "consultar ajudante");
        return service.obterAjudante(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/ajudantes")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AjudanteResponse> criarAjudante(
            @Valid @RequestBody AjudanteRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "criar ajudante");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarAjudante(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/ajudantes/{id}")
    @PreAuthorize("isAuthenticated()")
    public AjudanteResponse atualizarAjudante(
            @PathVariable Long id, @Valid @RequestBody AjudanteRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "atualizar ajudante");
        return service.salvarAjudante(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @PatchMapping("/ajudantes/{id}/desativar")
    @PreAuthorize("isAuthenticated()")
    public AjudanteResponse desativarAjudante(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.FLEET_MANAGE, "desativar ajudante");
        return service.desativarAjudante(id, scope.empresaId(), scope.filialId(), req);
    }

    // --- Regioes ---
    @GetMapping("/regioes")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<RegiaoEntregaResponse> listarRegioes(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar regioes");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_CODIGO_NOME, Sort.by(Sort.Direction.ASC, "nome"));
        return service.listarRegioes(q, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/regioes/{id}")
    @PreAuthorize("isAuthenticated()")
    public RegiaoEntregaResponse obterRegiao(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireView(req, "consultar regiao");
        return service.obterRegiao(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/regioes")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<RegiaoEntregaResponse> criarRegiao(
            @Valid @RequestBody RegiaoEntregaRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "criar regiao");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarRegiao(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/regioes/{id}")
    @PreAuthorize("isAuthenticated()")
    public RegiaoEntregaResponse atualizarRegiao(
            @PathVariable Long id, @Valid @RequestBody RegiaoEntregaRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "atualizar regiao");
        return service.salvarRegiao(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @PatchMapping("/regioes/{id}/desativar")
    @PreAuthorize("isAuthenticated()")
    public RegiaoEntregaResponse desativarRegiao(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "desativar regiao");
        return service.desativarRegiao(id, scope.empresaId(), scope.filialId(), req);
    }

    // --- Rotas ---
    @GetMapping("/rotas")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<RotaResponse> listarRotas(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar rotas");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_CODIGO_NOME, Sort.by(Sort.Direction.ASC, "nome"));
        return service.listarRotas(q, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/rotas/{id}")
    @PreAuthorize("isAuthenticated()")
    public RotaResponse obterRota(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireView(req, "consultar rota");
        return service.obterRota(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/rotas")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<RotaResponse> criarRota(@Valid @RequestBody RotaRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOAD_PLAN, "criar rota");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarRota(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/rotas/{id}")
    @PreAuthorize("isAuthenticated()")
    public RotaResponse atualizarRota(
            @PathVariable Long id, @Valid @RequestBody RotaRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOAD_PLAN, "atualizar rota");
        return service.salvarRota(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @PatchMapping("/rotas/{id}/desativar")
    @PreAuthorize("isAuthenticated()")
    public RotaResponse desativarRota(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOAD_PLAN, "desativar rota");
        return service.desativarRota(id, scope.empresaId(), scope.filialId(), req);
    }

    // --- Enderecos de Estoque ---
    @GetMapping("/enderecos-estoque")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<DepositoEnderecoResponse> listarEnderecosEstoque(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar enderecos estoque");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_ENDERECO_EST, Sort.by(Sort.Direction.ASC, "ordemPicking"));
        return service.listarEnderecosEstoque(q, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/enderecos-estoque/{id}")
    @PreAuthorize("isAuthenticated()")
    public DepositoEnderecoResponse obterEnderecoEstoque(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireView(req, "consultar endereco estoque");
        return service.obterEnderecoEstoque(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/enderecos-estoque")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<DepositoEnderecoResponse> criarEnderecoEstoque(
            @Valid @RequestBody DepositoEnderecoRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "criar endereco estoque");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarEnderecoEstoque(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/enderecos-estoque/{id}")
    @PreAuthorize("isAuthenticated()")
    public DepositoEnderecoResponse atualizarEnderecoEstoque(
            @PathVariable Long id, @Valid @RequestBody DepositoEnderecoRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "atualizar endereco estoque");
        return service.salvarEnderecoEstoque(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @PatchMapping("/enderecos-estoque/{id}/desativar")
    @PreAuthorize("isAuthenticated()")
    public DepositoEnderecoResponse desativarEnderecoEstoque(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "desativar endereco estoque");
        return service.desativarEnderecoEstoque(id, scope.empresaId(), scope.filialId(), req);
    }

    // --- Janelas de Atendimento ---
    @GetMapping("/janelas")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<JanelaAtendimentoResponse> listarJanelas(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar janelas");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_CODIGO_NOME, Sort.by(Sort.Direction.ASC, "codigo"));
        return service.listarJanelas(q, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/janelas/{id}")
    @PreAuthorize("isAuthenticated()")
    public JanelaAtendimentoResponse obterJanela(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireView(req, "consultar janela");
        return service.obterJanela(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/janelas")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<JanelaAtendimentoResponse> criarJanela(
            @Valid @RequestBody JanelaAtendimentoRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "criar janela");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarJanela(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/janelas/{id}")
    @PreAuthorize("isAuthenticated()")
    public JanelaAtendimentoResponse atualizarJanela(
            @PathVariable Long id, @Valid @RequestBody JanelaAtendimentoRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "atualizar janela");
        return service.salvarJanela(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @PatchMapping("/janelas/{id}/desativar")
    @PreAuthorize("isAuthenticated()")
    public JanelaAtendimentoResponse desativarJanela(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "desativar janela");
        return service.desativarJanela(id, scope.empresaId(), scope.filialId(), req);
    }

    // --- Bloqueios de Calendario ---
    @GetMapping("/bloqueios")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<BloqueioCalendarioResponse> listarBloqueios(
            @RequestParam(required = false) LocalDate inicio,
            @RequestParam(required = false) LocalDate fim,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar bloqueios");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_BLOQUEIO, Sort.by(Sort.Direction.ASC, "dataBloqueio"));
        return service.listarBloqueios(inicio, fim, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @PostMapping("/bloqueios")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<BloqueioCalendarioResponse> criarBloqueio(
            @Valid @RequestBody BloqueioCalendarioRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.DELIVERY_SCHEDULE_MANAGE, "criar bloqueio calendario");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarBloqueio(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/bloqueios/{id}")
    @PreAuthorize("isAuthenticated()")
    public BloqueioCalendarioResponse atualizarBloqueio(
            @PathVariable Long id, @Valid @RequestBody BloqueioCalendarioRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.DELIVERY_SCHEDULE_MANAGE, "atualizar bloqueio calendario");
        return service.salvarBloqueio(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @DeleteMapping("/bloqueios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("isAuthenticated()")
    public void removerBloqueio(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.DELIVERY_SCHEDULE_MANAGE, "remover bloqueio calendario");
        service.removerBloqueio(id, scope.empresaId(), scope.filialId(), req);
    }

    // --- Motivos de Ocorrencia ---
    @GetMapping("/motivos-ocorrencia")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<MotivoOcorrenciaResponse> listarMotivos(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = requireView(req, "listar motivos ocorrencia");
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_MOTIVO, Sort.by(Sort.Direction.ASC, "codigo"));
        return service.listarMotivos(q, ativo, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/motivos-ocorrencia/{id}")
    @PreAuthorize("isAuthenticated()")
    public MotivoOcorrenciaResponse obterMotivo(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireView(req, "consultar motivo ocorrencia");
        return service.obterMotivo(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/motivos-ocorrencia")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<MotivoOcorrenciaResponse> criarMotivo(
            @Valid @RequestBody MotivoOcorrenciaRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "criar motivo ocorrencia");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.salvarMotivo(null, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PutMapping("/motivos-ocorrencia/{id}")
    @PreAuthorize("isAuthenticated()")
    public MotivoOcorrenciaResponse atualizarMotivo(
            @PathVariable Long id, @Valid @RequestBody MotivoOcorrenciaRequest body, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "atualizar motivo ocorrencia");
        return service.salvarMotivo(id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }

    @PatchMapping("/motivos-ocorrencia/{id}/desativar")
    @PreAuthorize("isAuthenticated()")
    public MotivoOcorrenciaResponse desativarMotivo(@PathVariable Long id, HttpServletRequest req) {
        var scope = requireManage(req, ApexPermission.LOGISTICS_CONFIG_MANAGE, "desativar motivo ocorrencia");
        return service.desativarMotivo(id, scope.empresaId(), scope.filialId(), req);
    }

    private ComercialTenantSupport.TenantScope requireView(HttpServletRequest req, String action) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_VIEW, "Logistica", action);
        return tenantSupport.requireScope(req);
    }

    private ComercialTenantSupport.TenantScope requireManage(
            HttpServletRequest req, ApexPermission permission, String action) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        tenantSupport.requirePermission(req, permission, "Logistica", action);
        return tenantSupport.requireScope(req);
    }
}
