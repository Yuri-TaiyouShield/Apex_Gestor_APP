package Controller;

import DTO.ArquivarForecastRequestDTO;
import DTO.AtualizarPremissasForecastRequestDTO;
import DTO.CalcularForecastPreviaRequestDTO;
import DTO.CriarForecastRequestDTO;
import DTO.CriarNovaVersaoForecastRequestDTO;
import DTO.ForecastAcuraciaResponseDTO;
import DTO.ForecastComparativoCenariosResponseDTO;
import DTO.ForecastComparativoExercicioResponseDTO;
import DTO.ForecastDetalheResponseDTO;
import DTO.ForecastOpcoesResponseDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastResumoDTO;
import DTO.PublicarForecastRequestDTO;
import DTO.RecalcularForecastRequestDTO;
import Model.StatusVersaoForecast;
import Model.TipoCenarioForecast;
import Service.AuthorizationService;
import Service.FilialAccessGuardService;
import Service.ForecastEstrategicoService;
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

/**
 * Controller REST do Sublote 5.2 (Planejamento Financeiro e Motor de Forecast).
 * Protegido por licenciamento (FINANCIAL_CORE + ADVANCED_FINANCE), RBAC granular e multi-tenancy JWT.
 */
@RestController
@Tag(name = "Forecast Estrategico", description = "Planejamento financeiro, cenarios de forecast, comparativos e acuracia")
@RequestMapping({"/api/financeiro/forecast", "/api/v1/financeiro/forecast"})
public class ForecastPlanejamentoController {

    private final ForecastEstrategicoService forecastService;
    private final TenantScopeService tenantScopeService;
    private final TenantFeatureGuardService tenantFeatureGuardService;
    private final AuthorizationService authorizationService;
    private final ObjectMapper objectMapper;
    private final FilialAccessGuardService filialAccessGuardService;

    public ForecastPlanejamentoController(
            ForecastEstrategicoService forecastService,
            TenantScopeService tenantScopeService,
            TenantFeatureGuardService tenantFeatureGuardService,
            AuthorizationService authorizationService,
            ObjectMapper objectMapper) {
        this.forecastService = forecastService;
        this.tenantScopeService = tenantScopeService;
        this.tenantFeatureGuardService = tenantFeatureGuardService;
        this.authorizationService = authorizationService;
        this.objectMapper = objectMapper;
        this.filialAccessGuardService = null;
    }

    @Autowired
    public ForecastPlanejamentoController(
            ForecastEstrategicoService forecastService,
            TenantScopeService tenantScopeService,
            TenantFeatureGuardService tenantFeatureGuardService,
            AuthorizationService authorizationService,
            ObjectMapper objectMapper,
            ObjectProvider<FilialAccessGuardService> filialAccessGuardProvider) {
        this.forecastService = forecastService;
        this.tenantScopeService = tenantScopeService;
        this.tenantFeatureGuardService = tenantFeatureGuardService;
        this.authorizationService = authorizationService;
        this.objectMapper = objectMapper;
        this.filialAccessGuardService = filialAccessGuardProvider.getIfAvailable();
    }

    @GetMapping("/opcoes")
    public ResponseEntity<ForecastOpcoesResponseDTO> opcoes(
            @RequestParam(required = false) Integer anoExercicio,
            HttpServletRequest request) {
        requireForecastRead(request, "consultar opcoes de planejamento financeiro");
        return ResponseEntity.ok(forecastService.obterOpcoes(
                anoExercicio,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @GetMapping
    public ResponseEntity<List<ForecastResumoDTO>> listar(
            @RequestParam(required = false) Integer anoExercicio,
            @RequestParam(required = false) TipoCenarioForecast tipoCenario,
            @RequestParam(required = false) StatusVersaoForecast status,
            @RequestParam(required = false) Long filialFiltroId,
            @RequestParam(required = false) Boolean somenteAtivos,
            HttpServletRequest request) {
        requireForecastRead(request, "listar planejamentos de forecast");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, false, empresaId, filialId);
        return ResponseEntity.ok(forecastService.listar(
                anoExercicio,
                tipoCenario,
                status,
                filialFiltroId,
                somenteAtivos,
                empresaId,
                filialId,
                request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ForecastDetalheResponseDTO> detalhar(
            @PathVariable Long id,
            @RequestParam(required = false) Long versaoId,
            @RequestParam(required = false) Long filialFiltroId,
            @RequestParam(required = false) Boolean consolidarFiliais,
            @RequestParam(required = false) Long centroCustoFiltroId,
            HttpServletRequest request) {
        requireForecastRead(request, "consultar detalhe de forecast");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, consolidarFiliais, empresaId, filialId);
        return ResponseEntity.ok(forecastService.detalhar(
                id,
                versaoId,
                filialFiltroId,
                consolidarFiliais,
                centroCustoFiltroId,
                empresaId,
                filialId,
                request));
    }

    @PostMapping
    public ResponseEntity<ForecastDetalheResponseDTO> criar(
            @Valid @RequestBody CriarForecastRequestDTO body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        requireForecastManage(request, "criar planejamento de forecast");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, body.filialAlocacaoId(), body.escopoMultifilial(), empresaId, filialId);
        return ResponseEntity.status(HttpStatus.CREATED).body(forecastService.criar(
                body,
                idempotencyKey,
                empresaId,
                filialId,
                request));
    }

    @PostMapping("/simular-previa")
    public ResponseEntity<ForecastProjecaoCalculadaDTO> simularPrevia(
            @Valid @RequestBody CalcularForecastPreviaRequestDTO body,
            HttpServletRequest request) {
        requireForecastManage(request, "simular previa de forecast");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, body.filialFiltroId(), body.consolidarFiliais(), empresaId, filialId);
        return ResponseEntity.ok(forecastService.simularPrevia(
                body,
                empresaId,
                filialId,
                request));
    }

    @PutMapping("/{id}/versoes/{versaoId}/premissas")
    public ResponseEntity<ForecastDetalheResponseDTO> atualizarPremissas(
            @PathVariable Long id,
            @PathVariable Long versaoId,
            @Valid @RequestBody AtualizarPremissasForecastRequestDTO body,
            HttpServletRequest request) {
        requireForecastManage(request, "atualizar premissas de versao de forecast");
        return ResponseEntity.ok(forecastService.atualizarPremissas(
                id,
                versaoId,
                body,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @PostMapping("/{id}/versoes/{versaoId}/recalcular")
    public ResponseEntity<ForecastDetalheResponseDTO> recalcular(
            @PathVariable Long id,
            @PathVariable Long versaoId,
            @Valid @RequestBody RecalcularForecastRequestDTO body,
            HttpServletRequest request) {
        requireForecastManage(request, "recalcular versao de forecast");
        return ResponseEntity.ok(forecastService.recalcular(
                id,
                versaoId,
                body,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @PostMapping("/{id}/versoes/{versaoId}/publicar")
    public ResponseEntity<ForecastDetalheResponseDTO> publicar(
            @PathVariable Long id,
            @PathVariable Long versaoId,
            @Valid @RequestBody PublicarForecastRequestDTO body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        requireForecastManage(request, "publicar e congelar versao de forecast");
        return ResponseEntity.ok(forecastService.publicar(
                id,
                versaoId,
                body,
                idempotencyKey,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @PostMapping("/{id}/versoes/{versaoId}/arquivar")
    public ResponseEntity<ForecastDetalheResponseDTO> arquivar(
            @PathVariable Long id,
            @PathVariable Long versaoId,
            @Valid @RequestBody ArquivarForecastRequestDTO body,
            HttpServletRequest request) {
        requireForecastManage(request, "arquivar versao de forecast");
        return ResponseEntity.ok(forecastService.arquivar(
                id,
                versaoId,
                body,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @PostMapping("/{id}/nova-versao")
    public ResponseEntity<ForecastDetalheResponseDTO> criarNovaVersao(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CriarNovaVersaoForecastRequestDTO body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        requireForecastManage(request, "criar nova versao de forecast");
        return ResponseEntity.status(HttpStatus.CREATED).body(forecastService.criarNovaVersao(
                id,
                body,
                idempotencyKey,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
                request));
    }

    @GetMapping("/{id}/comparativo-cenarios")
    public ResponseEntity<ForecastComparativoCenariosResponseDTO> compararCenarios(
            @PathVariable Long id,
            @RequestParam(required = false) Long versaoId,
            @RequestParam(required = false) Long filialFiltroId,
            @RequestParam(required = false) Boolean consolidarFiliais,
            @RequestParam(required = false) Long centroCustoFiltroId,
            HttpServletRequest request) {
        requireForecastRead(request, "comparar cenarios de forecast");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, consolidarFiliais, empresaId, filialId);
        return ResponseEntity.ok(forecastService.compararCenarios(
                id,
                versaoId,
                filialFiltroId,
                consolidarFiliais,
                centroCustoFiltroId,
                empresaId,
                filialId,
                request));
    }

    @GetMapping("/{id}/comparativo-exercicio")
    public ResponseEntity<ForecastComparativoExercicioResponseDTO> compararExercicio(
            @PathVariable Long id,
            @RequestParam(required = false) Long versaoId,
            @RequestParam(required = false) Long orcamentoId,
            @RequestParam(required = false) Long filialFiltroId,
            @RequestParam(required = false) Boolean consolidarFiliais,
            @RequestParam(required = false) Long centroCustoFiltroId,
            HttpServletRequest request) {
        requireForecastRead(request, "comparar orcamento, realizado e forecast no exercicio");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, consolidarFiliais, empresaId, filialId);
        return ResponseEntity.ok(forecastService.compararExercicio(
                id,
                versaoId,
                orcamentoId,
                filialFiltroId,
                consolidarFiliais,
                centroCustoFiltroId,
                empresaId,
                filialId,
                request));
    }

    @GetMapping("/{id}/acuracia")
    public ResponseEntity<ForecastAcuraciaResponseDTO> acuracia(
            @PathVariable Long id,
            @RequestParam(required = false) Long versaoId,
            @RequestParam(required = false) Integer linhaDre,
            HttpServletRequest request) {
        requireForecastRead(request, "consultar acuracia forecast versus realizado");
        return ResponseEntity.ok(forecastService.consultarAcuracia(
                id,
                versaoId,
                linhaDre,
                tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request),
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
        requireForecastRead(request, "exportar relatorio de forecast");
        authorizationService.require(request, ApexPermission.REPORT_EXPORT,
                "Forecast", "exportar relatorio de forecast");

        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        validarEscopoFilial(request, filialFiltroId, consolidarFiliais, empresaId, filialId);
        String fmt = formato == null ? "CSV" : formato.trim().toUpperCase(Locale.ROOT);
        if (!"CSV".equals(fmt) && !"JSON".equals(fmt)) {
            throw new IllegalArgumentException(
                    "Formato de exportacao invalido (" + fmt + "). Utilize CSV ou JSON.");
        }

        if ("JSON".equals(fmt)) {
            ForecastDetalheResponseDTO dto = forecastService.exportarJsonAuditado(
                    id, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                    empresaId, filialId, request);
            try {
                byte[] payload = objectMapper.writeValueAsBytes(dto);
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"forecast-" + id + ".json\"");
                return ResponseEntity.ok().headers(headers).body(payload);
            } catch (JacksonException ex) {
                throw new IllegalStateException("Falha ao serializar JSON do forecast.", ex);
            }
        }

        String csv = forecastService.exportarCsv(
                id, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, filialId, request);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"forecast-" + id + ".csv\"");
        return ResponseEntity.ok().headers(headers).body(csv.getBytes(StandardCharsets.UTF_8));
    }

    private void requireForecastFeatures(HttpServletRequest request, String action) {
        tenantFeatureGuardService.requireFeature(request, ApexFeature.FINANCIAL_CORE, "Forecast", action);
        tenantFeatureGuardService.requireFeature(request, ApexFeature.ADVANCED_FINANCE, "Forecast", action);
    }

    private void requireForecastRead(HttpServletRequest request, String action) {
        requireForecastFeatures(request, action);
        authorizationService.require(request, ApexPermission.FORECAST_VIEW, "Forecast", action);
    }

    private void requireForecastManage(HttpServletRequest request, String action) {
        requireForecastFeatures(request, action);
        authorizationService.require(request, ApexPermission.FORECAST_MANAGE, "Forecast", action);
    }

    private void validarEscopoFilial(HttpServletRequest request, Long filialFiltroId, Boolean consolidarFiliais,
            Long empresaId, Long currentFilialId) {
        if (filialAccessGuardService != null) {
            filialAccessGuardService.resolverFiliaisEscopo(request, filialFiltroId, consolidarFiliais, empresaId, currentFilialId);
        }
    }
}
