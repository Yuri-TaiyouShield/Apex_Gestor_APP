package com.apexgestor.fiscal.controller;

import Service.PrivacyGuardService;
import Service.TenantScopeService;
import com.apexgestor.fiscal.dto.FiscalDtos.AtivarContingenciaRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.ConfiguracaoFiscalRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.ConfiguracaoFiscalResponse;
import com.apexgestor.fiscal.dto.FiscalDtos.ContingenciaOutboxResponse;
import com.apexgestor.fiscal.dto.FiscalDtos.EmitirNotaFiscalRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.EventoCancelamentoRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.EventoCartaCorrecaoRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.InutilizarNumeracaoRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.NotaFiscalEventoResponse;
import com.apexgestor.fiscal.dto.FiscalDtos.NotaFiscalResponse;
import com.apexgestor.fiscal.dto.FiscalDtos.ProdutoFiscalPerfilRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.RegraTributariaRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.RelatorioValidacaoContabil;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.ExportacaoContabilLote;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalInutilizacao;
import com.apexgestor.fiscal.model.ProdutoFiscalPerfil;
import com.apexgestor.fiscal.model.RegraTributariaFiscal;
import com.apexgestor.fiscal.provider.FiscalProviderPort.StatusServicoResponse;
import com.apexgestor.fiscal.provider.FiscalProviderRouter;
import com.apexgestor.fiscal.service.ConfiguracaoFiscalService;
import com.apexgestor.fiscal.service.ContingenciaFiscalService;
import com.apexgestor.fiscal.service.EmissaoFiscalService;
import com.apexgestor.fiscal.sped.ObrigacoesAcessoriasService;
import com.apexgestor.fiscal.sped.ObrigacoesAcessoriasService.ExportacaoResult;
import com.apexgestor.fiscal.vault.CertificadoDigitalService;
import com.apexgestor.fiscal.vault.CertificadoDigitalService.CertificadoResumo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * API REST do Nucleo Fiscal Brasileiro (NF-e 55, NFC-e 65, Cofre A1, DANFE,
 * Contingencia, Matriz Tributaria RTC e SPED/Sintegra/Portal do Contador).
 * Todos os endpoints aplicam isolamento estrito por tenant/filial e RBAC.
 */
@RestController
@RequestMapping({"/api/v1/fiscal", "/api/fiscal"})
@Tag(name = "Fiscal Brasileiro", description = "Emissao NF-e/NFC-e 4.00, Certificados A1, DANFE, Contingencia e Obrigacoes Acessorias")
public class FiscalController {

    private static final String ADMIN_RBAC = "hasAnyRole('SYSADMIN','DONO_GERENTE','DONO','ADMIN_MASTER','ADMIN','ADMINISTRACAO','GESTOR','GERENTE')";
    private static final String EMISSION_RBAC = "hasAnyRole('VENDEDOR','CAIXA','ESTOQUISTA','DESPACHANTE','FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')";
    private static final String FISCAL_MANAGER_RBAC = "hasAnyRole('FINANCEIRO','FINANCAS','CONTADOR','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')";
    private static final String ACCOUNTANT_READ_RBAC = "hasAnyRole('CONTADOR','AUDITOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')";

    private final TenantScopeService tenantScope;
    private final PrivacyGuardService privacyGuard;
    private final ConfiguracaoFiscalService configService;
    private final CertificadoDigitalService certificadoService;
    private final EmissaoFiscalService emissaoService;
    private final ContingenciaFiscalService contingenciaService;
    private final ObrigacoesAcessoriasService obrigacoesService;
    private final FiscalProviderRouter providerRouter;

    public FiscalController(
            TenantScopeService tenantScope,
            PrivacyGuardService privacyGuard,
            ConfiguracaoFiscalService configService,
            CertificadoDigitalService certificadoService,
            EmissaoFiscalService emissaoService,
            ContingenciaFiscalService contingenciaService,
            ObrigacoesAcessoriasService obrigacoesService,
            FiscalProviderRouter providerRouter) {
        this.tenantScope = tenantScope;
        this.privacyGuard = privacyGuard;
        this.configService = configService;
        this.certificadoService = certificadoService;
        this.emissaoService = emissaoService;
        this.contingenciaService = contingenciaService;
        this.obrigacoesService = obrigacoesService;
        this.providerRouter = providerRouter;
    }

    // --- Configuracao Fiscal da Filial ---

    @GetMapping("/configuracao")
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    @Operation(summary = "Consulta configuracao fiscal da filial ativa")
    public ConfiguracaoFiscalResponse buscarConfiguracao(HttpServletRequest request) {
        return configService.buscarConfiguracao(tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    @PutMapping("/configuracao")
    @PreAuthorize(ADMIN_RBAC)
    @Operation(summary = "Atualiza configuracao fiscal da filial (CRT, series, CSC, provedor, RTC)")
    public ConfiguracaoFiscalResponse salvarConfiguracao(
            @Valid @RequestBody ConfiguracaoFiscalRequest body,
            HttpServletRequest request) {
        return configService.salvarConfiguracao(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                body,
                privacyGuard.currentUserLogin(request));
    }

    // --- Cofre de Certificados Digitais A1 ---

    @GetMapping("/certificados")
    @PreAuthorize(ADMIN_RBAC)
    @Operation(summary = "Lista certificados digitais A1 cadastrados na filial")
    public List<CertificadoResumo> listarCertificados(HttpServletRequest request) {
        return certificadoService.listarPorFilial(tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    @GetMapping("/certificados/ativo")
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    @Operation(summary = "Retorna metadados do certificado digital A1 ativo na filial")
    public ResponseEntity<CertificadoResumo> buscarCertificadoAtivo(HttpServletRequest request) {
        return certificadoService.buscarAtivo(tenantScope.empresaId(request), tenantScope.filialId(request))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping(value = "/certificados/a1", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ADMIN_RBAC)
    @Operation(summary = "Faz upload de certificado digital A1 (.pfx/.p12) para o cofre AES-256-GCM")
    public ResponseEntity<CertificadoResumo> uploadCertificadoA1(
            @RequestParam("file") MultipartFile file,
            @RequestParam("senha") String senha,
            HttpServletRequest request) throws IOException {
        CertificadoResumo resumo = certificadoService.uploadCertificadoA1(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                file.getBytes(),
                senha,
                privacyGuard.currentUserLogin(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(resumo);
    }

    @DeleteMapping("/certificados/{idCertificado}")
    @PreAuthorize(ADMIN_RBAC)
    @Operation(summary = "Revoga certificado digital A1 da filial")
    public CertificadoResumo revogarCertificado(
            @PathVariable Long idCertificado,
            HttpServletRequest request) {
        return certificadoService.revogar(
                idCertificado,
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                privacyGuard.currentUserLogin(request));
    }

    // --- Regras Tributarias, Perfil Fiscal de Produto e IBPT ---

    @GetMapping("/regras-tributarias")
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    public List<RegraTributariaFiscal> listarRegras(HttpServletRequest request) {
        return configService.listarRegras(tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    @PostMapping("/regras-tributarias")
    @PreAuthorize(ADMIN_RBAC)
    public ResponseEntity<RegraTributariaFiscal> criarRegra(
            @Valid @RequestBody RegraTributariaRequest body,
            HttpServletRequest request) {
        RegraTributariaFiscal saved = configService.salvarRegraTributaria(
                tenantScope.empresaId(request), tenantScope.filialId(request), null, body);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/regras-tributarias/{idRegra}")
    @PreAuthorize(ADMIN_RBAC)
    public RegraTributariaFiscal atualizarRegra(
            @PathVariable Long idRegra,
            @Valid @RequestBody RegraTributariaRequest body,
            HttpServletRequest request) {
        return configService.salvarRegraTributaria(
                tenantScope.empresaId(request), tenantScope.filialId(request), idRegra, body);
    }

    @PutMapping("/produtos/perfil-fiscal")
    @PreAuthorize(FISCAL_MANAGER_RBAC)
    public ProdutoFiscalPerfil salvarPerfilProduto(
            @Valid @RequestBody ProdutoFiscalPerfilRequest body,
            HttpServletRequest request) {
        return configService.salvarPerfilProduto(
                tenantScope.empresaId(request), tenantScope.filialId(request), body);
    }

    @PostMapping(value = "/ibpt/importar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(FISCAL_MANAGER_RBAC)
    public Map<String, Object> importarIbpt(
            @RequestParam("uf") String uf,
            @RequestParam(value = "versao", defaultValue = "IBPT") String versao,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request) throws IOException {
        tenantScope.empresaId(request);
        tenantScope.filialId(request);
        int count = obrigacoesService.importarIbptCsv(
                uf, versao, new String(file.getBytes(), StandardCharsets.UTF_8));
        return Map.of("uf", uf.toUpperCase(), "versao", versao, "registrosImportados", count);
    }

    // --- Emissao, Consulta, Eventos, Inutilizacao e DANFE ---

    @PostMapping("/notas/emitir")
    @PreAuthorize(EMISSION_RBAC)
    @Operation(summary = "Emite NF-e (55) ou NFC-e (65) com idempotencia, assinatura XMLDSig e DANFE")
    public ResponseEntity<NotaFiscalResponse> emitirNota(
            @Valid @RequestBody EmitirNotaFiscalRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyHeader,
            HttpServletRequest request) {
        String effectiveIdemp = (idempotencyHeader != null && !idempotencyHeader.isBlank())
                ? idempotencyHeader.trim()
                : body.idempotencyKey();
        EmitirNotaFiscalRequest normalized = new EmitirNotaFiscalRequest(
                body.vendaId(), body.modelo(), body.finalidade(), body.naturezaOperacao(),
                body.tipoEmissao(), body.justificativaContingencia(), body.informacoesComplementares(),
                effectiveIdemp, body.destinatario(), body.itens(), body.pagamentos());
        NotaFiscalResponse resp = emissaoService.emitirNotaFiscal(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                normalized,
                privacyGuard.currentUserLogin(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(resp);
    }

    @GetMapping("/notas")
    @PreAuthorize(EMISSION_RBAC)
    public List<NotaFiscalResponse> listarNotas(HttpServletRequest request) {
        return emissaoService.listarNotas(tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    @GetMapping("/notas/{idNfSaida}")
    @PreAuthorize(EMISSION_RBAC)
    public NotaFiscalResponse buscarNota(@PathVariable Long idNfSaida, HttpServletRequest request) {
        return emissaoService.buscarPorId(
                idNfSaida, tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    @GetMapping("/notas/{idNfSaida}/eventos")
    @PreAuthorize(EMISSION_RBAC)
    public List<NotaFiscalEventoResponse> listarEventos(@PathVariable Long idNfSaida, HttpServletRequest request) {
        return emissaoService.listarEventos(
                idNfSaida, tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    @PostMapping("/notas/{idNfSaida}/consultar")
    @PreAuthorize(EMISSION_RBAC)
    public NotaFiscalResponse consultarProtocolo(@PathVariable Long idNfSaida, HttpServletRequest request) {
        return emissaoService.consultarProtocolo(
                idNfSaida, tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    @PostMapping("/notas/{idNfSaida}/cancelar")
    @PreAuthorize(FISCAL_MANAGER_RBAC)
    public NotaFiscalEventoResponse cancelarNota(
            @PathVariable Long idNfSaida,
            @Valid @RequestBody EventoCancelamentoRequest body,
            HttpServletRequest request) {
        return emissaoService.cancelarNota(
                idNfSaida,
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                body.justificativa(),
                privacyGuard.currentUserLogin(request));
    }

    @PostMapping("/notas/{idNfSaida}/carta-correcao")
    @PreAuthorize(FISCAL_MANAGER_RBAC)
    public NotaFiscalEventoResponse enviarCartaCorrecao(
            @PathVariable Long idNfSaida,
            @Valid @RequestBody EventoCartaCorrecaoRequest body,
            HttpServletRequest request) {
        return emissaoService.enviarCartaCorrecao(
                idNfSaida,
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                body.correcao(),
                privacyGuard.currentUserLogin(request));
    }

    @PostMapping("/inutilizar")
    @PreAuthorize(FISCAL_MANAGER_RBAC)
    public ResponseEntity<NotaFiscalInutilizacao> inutilizarNumeracao(
            @Valid @RequestBody InutilizarNumeracaoRequest body,
            HttpServletRequest request) {
        NotaFiscalInutilizacao inut = emissaoService.inutilizarNumeracao(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                body,
                privacyGuard.currentUserLogin(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(inut);
    }

    @GetMapping(value = "/notas/{idNfSaida}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    public ResponseEntity<String> downloadXml(@PathVariable Long idNfSaida, HttpServletRequest request) {
        String xml = emissaoService.obterXml(
                idNfSaida, tenantScope.empresaId(request), tenantScope.filialId(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"nf-" + idNfSaida + ".xml\"")
                .contentType(MediaType.APPLICATION_XML)
                .body(xml);
    }

    @GetMapping(value = "/notas/{idNfSaida}/danfe", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize(EMISSION_RBAC)
    public ResponseEntity<byte[]> downloadDanfePdf(
            @PathVariable Long idNfSaida,
            @RequestParam(value = "larguraMm", required = false) Integer larguraMm,
            HttpServletRequest request) {
        byte[] pdf = emissaoService.gerarDanfePdf(
                idNfSaida, tenantScope.empresaId(request), tenantScope.filialId(request), larguraMm);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"danfe-" + idNfSaida + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping(value = "/notas/{idNfSaida}/escpos", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @PreAuthorize(EMISSION_RBAC)
    public ResponseEntity<byte[]> downloadDanfeEscPos(@PathVariable Long idNfSaida, HttpServletRequest request) {
        byte[] escpos = emissaoService.gerarDanfeEscPos(
                idNfSaida, tenantScope.empresaId(request), tenantScope.filialId(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"nfce-" + idNfSaida + ".escpos\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(escpos);
    }

    // --- Status SEFAZ e Contingencia ---

    @GetMapping("/sefaz/status")
    @PreAuthorize(EMISSION_RBAC)
    public StatusServicoResponse consultarStatusSefaz(
            @RequestParam(value = "modelo", defaultValue = "55") String modelo,
            HttpServletRequest request) {
        Long empresaId = tenantScope.empresaId(request);
        Long filialId = tenantScope.filialId(request);
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);
        return providerRouter.resolve(cfg.getProvedorFiscal(), cfg.getAmbienteFiscal())
                .consultarStatusServico(
                        cfg.getUf(),
                        ModeloDocumentoFiscal.fromCodigo(modelo),
                        cfg.getAmbienteFiscal(),
                        empresaId,
                        filialId,
                        cfg.getProvedorEndpoint(),
                        configService.decryptProvedorToken(cfg));
    }

    @GetMapping("/contingencia/outbox")
    @PreAuthorize(EMISSION_RBAC)
    public List<ContingenciaOutboxResponse> listarOutboxContingencia(HttpServletRequest request) {
        return contingenciaService.listarOutbox(tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    @PostMapping("/contingencia/ativar")
    @PreAuthorize(ADMIN_RBAC)
    public Map<String, Object> ativarContingencia(
            @Valid @RequestBody AtivarContingenciaRequest body,
            HttpServletRequest request) {
        contingenciaService.ativarContingencia(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                body.tipoContingencia(),
                body.motivo(),
                privacyGuard.currentUserLogin(request));
        return Map.of("contingenciaAtiva", true, "modoContingencia", body.tipoContingencia());
    }

    @PostMapping("/contingencia/desativar")
    @PreAuthorize(ADMIN_RBAC)
    public Map<String, Object> desativarContingencia(HttpServletRequest request) {
        contingenciaService.desativarContingencia(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                privacyGuard.currentUserLogin(request));
        return Map.of("contingenciaAtiva", false);
    }

    @PostMapping("/contingencia/outbox/{idNfSaida}/reenviar")
    @PreAuthorize(FISCAL_MANAGER_RBAC)
    public ContingenciaOutboxResponse reenviarContingencia(
            @PathVariable Long idNfSaida,
            HttpServletRequest request) {
        return contingenciaService.reenviarNotaContingencia(
                idNfSaida,
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                privacyGuard.currentUserLogin(request));
    }

    // --- SPED, Sintegra e Portal do Contador ---

    @GetMapping("/obrigacoes/validar")
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    public RelatorioValidacaoContabil validarCompetencia(
            @RequestParam("competencia") String competencia,
            HttpServletRequest request) {
        return obrigacoesService.validarCompetencia(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                YearMonth.parse(competencia));
    }

    @GetMapping(value = "/obrigacoes/sped-efd-icms-ipi", produces = MediaType.TEXT_PLAIN_VALUE)
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    public ResponseEntity<byte[]> exportarSpedIcmsIpi(
            @RequestParam("competencia") String competencia,
            HttpServletRequest request) {
        ExportacaoResult res = obrigacoesService.gerarSpedEfdIcmsIpi(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                YearMonth.parse(competencia),
                privacyGuard.currentUserLogin(request));
        return downloadResponse(res, MediaType.TEXT_PLAIN);
    }

    @GetMapping(value = "/obrigacoes/sped-efd-contribuicoes", produces = MediaType.TEXT_PLAIN_VALUE)
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    public ResponseEntity<byte[]> exportarSpedContribuicoes(
            @RequestParam("competencia") String competencia,
            HttpServletRequest request) {
        ExportacaoResult res = obrigacoesService.gerarSpedEfdContribuicoes(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                YearMonth.parse(competencia),
                privacyGuard.currentUserLogin(request));
        return downloadResponse(res, MediaType.TEXT_PLAIN);
    }

    @GetMapping(value = "/obrigacoes/sintegra", produces = MediaType.TEXT_PLAIN_VALUE)
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    public ResponseEntity<byte[]> exportarSintegra(
            @RequestParam("competencia") String competencia,
            HttpServletRequest request) {
        ExportacaoResult res = obrigacoesService.gerarSintegra(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                YearMonth.parse(competencia),
                privacyGuard.currentUserLogin(request));
        return downloadResponse(res, MediaType.TEXT_PLAIN);
    }

    @GetMapping(value = "/portal-contador/pacote", produces = "application/zip")
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    @Operation(summary = "Gera pacote mensal ZIP do Portal do Contador com XMLs, SPED, Sintegra e manifesto SHA-256")
    public ResponseEntity<byte[]> exportarPacoteContador(
            @RequestParam("competencia") String competencia,
            HttpServletRequest request) {
        ExportacaoResult res = obrigacoesService.gerarPacoteContadorZip(
                tenantScope.empresaId(request),
                tenantScope.filialId(request),
                YearMonth.parse(competencia),
                privacyGuard.currentUserLogin(request));
        return downloadResponse(res, MediaType.parseMediaType("application/zip"));
    }

    @GetMapping("/obrigacoes/lotes")
    @PreAuthorize(ACCOUNTANT_READ_RBAC)
    public List<ExportacaoContabilLote> listarLotesExportacao(HttpServletRequest request) {
        return obrigacoesService.listarLotes(tenantScope.empresaId(request), tenantScope.filialId(request));
    }

    private ResponseEntity<byte[]> downloadResponse(ExportacaoResult res, MediaType contentType) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + res.nomeArquivo() + "\"")
                .header("X-Apex-File-Sha256", res.sha256())
                .contentType(contentType)
                .body(res.conteudoBytes());
    }
}
