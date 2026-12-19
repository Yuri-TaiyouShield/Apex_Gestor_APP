package Controller;

import DTO.AtualizarItensOrcamentoRequestDTO;
import DTO.CriarNovaVersaoOrcamentoRequestDTO;
import DTO.CriarOrcamentoRequestDTO;
import DTO.GerarBaseOrcamentoRequestDTO;
import DTO.OrcamentoComparativoResponseDTO;
import DTO.OrcamentoDashboardResponseDTO;
import DTO.OrcamentoDetalheResponseDTO;
import DTO.OrcamentoOpcoesResponseDTO;
import DTO.OrcamentoResumoDTO;
import DTO.TransicaoOrcamentoRequestDTO;
import Model.StatusVersaoOrcamento;
import Model.TipoPeriodicidadeOrcamento;
import Service.AuthorizationService;
import Service.FilialAccessGuardService;
import Service.OrcamentoEmpresarialService;
import Service.TenantFeatureGuardService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@RestController
@Tag(name = "Orcamento Empresarial", description = "Planejamento orcamentario, versoes, aprovacao e comparativo realizado")
@RequestMapping({"/api/financeiro/orcamentos", "/api/v1/financeiro/orcamentos"})
public class OrcamentoEmpresarialController {

    private final OrcamentoEmpresarialService orcamentoService;
    private final TenantFeatureGuardService tenantFeatureGuardService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;
    private final ObjectMapper objectMapper;
    private final FilialAccessGuardService filialAccessGuardService;

    public OrcamentoEmpresarialController(
            OrcamentoEmpresarialService orcamentoService,
            TenantFeatureGuardService tenantFeatureGuardService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService,
            ObjectMapper objectMapper) {
        this.orcamentoService = orcamentoService;
        this.tenantFeatureGuardService = tenantFeatureGuardService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
        this.objectMapper = objectMapper;
        this.filialAccessGuardService = null;
    }

    @Autowired
    public OrcamentoEmpresarialController(
            OrcamentoEmpresarialService orcamentoService,
            TenantFeatureGuardService tenantFeatureGuardService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService,
            ObjectMapper objectMapper,
            ObjectProvider<FilialAccessGuardService> filialAccessGuardProvider) {
        this.orcamentoService = orcamentoService;
        this.tenantFeatureGuardService = tenantFeatureGuardService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
        this.objectMapper = objectMapper;
        this.filialAccessGuardService = filialAccessGuardProvider.getIfAvailable();
    }

    @GetMapping("/opcoes")
    public ResponseEntity<OrcamentoOpcoesResponseDTO> carregarOpcoes(
            @RequestParam(required = false) Integer anoReferencia,
            HttpServletRequest request) {
        requireBudgetRead(request, "carregar opcoes de orcamento empresarial");
        return ResponseEntity.ok(orcamentoService.carregarOpcoes(
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                anoReferencia,
                request));
    }

    @GetMapping
    public ResponseEntity<List<OrcamentoResumoDTO>> listar(
            @RequestParam(required = false) Integer anoReferencia,
            @RequestParam(required = false) TipoPeriodicidadeOrcamento periodicidade,
            @RequestParam(required = false) StatusVersaoOrcamento status,
            @RequestParam(required = false) Long filialFiltroId,
            @RequestParam(required = false) Boolean somenteAtivos,
            HttpServletRequest request) {
        requireBudgetRead(request, "listar orcamentos empresariais");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, false, empresaId, filialId);
        return ResponseEntity.ok(orcamentoService.listar(
                empresaId,
                filialId,
                anoReferencia,
                periodicidade,
                status,
                filialFiltroId,
                somenteAtivos,
                request));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<OrcamentoDashboardResponseDTO> dashboard(
            @RequestParam(required = false) Long orcamentoId,
            @RequestParam(required = false) Integer anoReferencia,
            @RequestParam(required = false) TipoPeriodicidadeOrcamento periodicidade,
            @RequestParam(required = false) Long filialFiltroId,
            @RequestParam(required = false) Boolean consolidarFiliais,
            @RequestParam(required = false) Long centroCustoFiltroId,
            HttpServletRequest request) {
        requireBudgetRead(request, "consultar dashboard executivo de orcamento");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, consolidarFiliais, empresaId, filialId);
        return ResponseEntity.ok(orcamentoService.consultarDashboard(
                orcamentoId,
                anoReferencia,
                periodicidade,
                filialFiltroId,
                consolidarFiliais,
                centroCustoFiltroId,
                empresaId,
                filialId,
                request));
    }

    @PostMapping
    public ResponseEntity<OrcamentoDetalheResponseDTO> criar(
            @Valid @RequestBody CriarOrcamentoRequestDTO body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        requireBudgetManage(request, "criar orcamento empresarial");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, null, body.escopoMultifilial(), empresaId, filialId);
        return ResponseEntity.status(HttpStatus.CREATED).body(orcamentoService.criarOrcamento(
                body,
                idempotencyKey,
                empresaId,
                filialId,
                request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrcamentoDetalheResponseDTO> buscarPorId(
            @PathVariable Long id,
            @RequestParam(required = false) Long versaoId,
            HttpServletRequest request) {
        requireBudgetRead(request, "consultar detalhes de orcamento");
        return ResponseEntity.ok(orcamentoService.buscarDetalhe(
                id,
                versaoId,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @PutMapping("/{id}/versoes/{versaoId}/itens")
    public ResponseEntity<OrcamentoDetalheResponseDTO> atualizarItens(
            @PathVariable Long id,
            @PathVariable Long versaoId,
            @Valid @RequestBody AtualizarItensOrcamentoRequestDTO body,
            HttpServletRequest request) {
        requireBudgetManage(request, "atualizar itens de orcamento");
        return ResponseEntity.ok(orcamentoService.atualizarItens(
                id,
                versaoId,
                body,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @PostMapping("/{id}/versoes/{versaoId}/gerar-base-historica")
    public ResponseEntity<OrcamentoDetalheResponseDTO> gerarBaseHistorica(
            @PathVariable Long id,
            @PathVariable Long versaoId,
            @Valid @RequestBody GerarBaseOrcamentoRequestDTO body,
            HttpServletRequest request) {
        requireBudgetManage(request, "gerar base historica pela DRE no orcamento");
        return ResponseEntity.ok(orcamentoService.gerarBaseHistorica(
                id,
                versaoId,
                body,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @PostMapping("/{id}/versoes/{versaoId}/transicao")
    public ResponseEntity<OrcamentoDetalheResponseDTO> transicionar(
            @PathVariable Long id,
            @PathVariable Long versaoId,
            @Valid @RequestBody TransicaoOrcamentoRequestDTO body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        requireBudgetFeatures(request, "transicionar status de versao orçamentaria");
        return ResponseEntity.ok(orcamentoService.executarTransicao(
                id,
                versaoId,
                body,
                idempotencyKey,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @PostMapping("/{id}/nova-versao")
    public ResponseEntity<OrcamentoDetalheResponseDTO> criarNovaVersao(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CriarNovaVersaoOrcamentoRequestDTO body,
            HttpServletRequest request) {
        requireBudgetManage(request, "criar nova versao formal de orcamento");
        CriarNovaVersaoOrcamentoRequestDTO payload = body == null
                ? new CriarNovaVersaoOrcamentoRequestDTO(null, null, null)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED).body(orcamentoService.criarNovaVersao(
                id,
                payload,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @GetMapping("/{id}/comparativo")
    public ResponseEntity<OrcamentoComparativoResponseDTO> comparativo(
            @PathVariable Long id,
            @RequestParam(required = false) Long versaoId,
            @RequestParam(required = false) Long filialFiltroId,
            @RequestParam(required = false) Boolean consolidarFiliais,
            @RequestParam(required = false) Long centroCustoFiltroId,
            HttpServletRequest request) {
        requireBudgetRead(request, "consultar comparativo orcado x realizado");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, consolidarFiliais, empresaId, filialId);
        return ResponseEntity.ok(orcamentoService.consultarComparativo(
                id,
                versaoId,
                filialFiltroId,
                consolidarFiliais,
                centroCustoFiltroId,
                empresaId,
                filialId,
                request));
    }

    @GetMapping("/{id}/exportar")
    public ResponseEntity<byte[]> exportar(
            @PathVariable Long id,
            @RequestParam(defaultValue = "CSV") String formato,
            @RequestParam(required = false) Long versaoId,
            @RequestParam(required = false) Long filialFiltroId,
            @RequestParam(required = false) Boolean consolidarFiliais,
            @RequestParam(required = false) Long centroCustoFiltroId,
            HttpServletRequest request) {
        requireBudgetRead(request, "exportar relatorio orçamentario");
        authorizationService.require(request, ApexPermission.REPORT_EXPORT,
                "Orcamento", "exportar relatorio orçamentario");

        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, consolidarFiliais, empresaId, filialId);
        String fmt = formato == null ? "CSV" : formato.trim().toUpperCase(Locale.ROOT);
        if (!"CSV".equals(fmt) && !"JSON".equals(fmt)) {
            throw new IllegalArgumentException("Formato de exportacao invalido (" + fmt + "). Utilize CSV ou JSON.");
        }

        if ("JSON".equals(fmt)) {
            OrcamentoComparativoResponseDTO dto = orcamentoService.exportarJsonAuditado(
                    id, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, filialId, request);
            try {
                byte[] bytes = objectMapper.writeValueAsString(dto).getBytes(StandardCharsets.UTF_8);
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.setContentDisposition(ContentDisposition.attachment()
                        .filename("orcamento-comparativo-" + id + ".json")
                        .build());
                return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
            } catch (JacksonException ex) {
                throw new IllegalStateException("Falha ao serializar exportacao JSON do orcamento.", ex);
            }
        }

        String csv = orcamentoService.exportarCsv(
                id, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, filialId, request);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("orcamento-comparativo-" + id + ".csv")
                .build());
        return new ResponseEntity<>(csv.getBytes(StandardCharsets.UTF_8), headers, HttpStatus.OK);
    }

    private void requireBudgetFeatures(HttpServletRequest request, String action) {
        tenantFeatureGuardService.requireFeature(request, ApexFeature.FINANCIAL_CORE, "Orcamento", action);
        tenantFeatureGuardService.requireFeature(request, ApexFeature.ADVANCED_FINANCE, "Orcamento", action);
    }

    private void requireBudgetRead(HttpServletRequest request, String action) {
        requireBudgetFeatures(request, action);
        authorizationService.require(request, ApexPermission.BUDGET_VIEW, "Orcamento", action);
    }

    private void requireBudgetManage(HttpServletRequest request, String action) {
        requireBudgetFeatures(request, action);
        authorizationService.require(request, ApexPermission.BUDGET_MANAGE, "Orcamento", action);
    }

    private void validarEscopoFilial(HttpServletRequest request, Long filialFiltroId, Boolean consolidarFiliais,
            Long empresaId, Long currentFilialId) {
        if (filialAccessGuardService != null) {
            filialAccessGuardService.resolverFiliaisEscopo(request, filialFiltroId, consolidarFiliais, empresaId, currentFilialId);
        }
    }
}
