package com.apexgestor.comercial.documentos;

import Model.Empresa;
import Model.Filial;
import Model.Venda;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Service.AuthorizationService;
import Service.PrivacyGuardService;
import Service.VendaService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.documentos.CommercialReceiptPdfGenerator.EmitenteComprovante;
import com.apexgestor.comercial.documentos.CommercialReceiptPdfGenerator.FormatoComprovante;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.repository.ConfiguracaoFiscalFilialRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/vendas", "/api/vendas"})
@Tag(name = "Documentos Comerciais", description = "Comprovantes comerciais de venda em PDF (A4, 80mm, 58mm) e 2a via")
public class CommercialDocumentsController {

    private final VendaService vendaService;
    private final CommercialReceiptPdfGenerator receiptPdfGenerator;
    private final ComercialTenantSupport tenantSupport;
    private final AuthorizationService authorizationService;
    private final PrivacyGuardService privacyGuardService;
    private final EmpresaRepository empresaRepository;
    private final FilialRepository filialRepository;
    private final ConfiguracaoFiscalFilialRepository configFiscalRepository;

    public CommercialDocumentsController(
            VendaService vendaService,
            CommercialReceiptPdfGenerator receiptPdfGenerator,
            ComercialTenantSupport tenantSupport,
            AuthorizationService authorizationService,
            PrivacyGuardService privacyGuardService,
            EmpresaRepository empresaRepository,
            FilialRepository filialRepository,
            ConfiguracaoFiscalFilialRepository configFiscalRepository) {
        this.vendaService = vendaService;
        this.receiptPdfGenerator = receiptPdfGenerator;
        this.tenantSupport = tenantSupport;
        this.authorizationService = authorizationService;
        this.privacyGuardService = privacyGuardService;
        this.empresaRepository = empresaRepository;
        this.filialRepository = filialRepository;
        this.configFiscalRepository = configFiscalRepository;
    }

    @GetMapping(value = "/{id}/comprovante.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Gerar comprovante comercial de venda em PDF (A4, 80MM ou 58MM)")
    public ResponseEntity<byte[]> gerarComprovanteVenda(
            @PathVariable Long id,
            @RequestParam(value = "formato", defaultValue = "A4") String formato,
            @RequestParam(value = "segundaVia", defaultValue = "false") boolean segundaVia,
            HttpServletRequest request) {
        tenantSupport.requirePermission(
                request, ApexPermission.SALE_HISTORY_VIEW, "DocumentosComerciais", "gerar comprovante de venda");
        var scope = tenantSupport.requireScope(request);
        FormatoComprovante fmt = FormatoComprovante.parse(formato);

        Venda venda = vendaService.buscarPorId(id, scope.empresaId(), scope.filialId())
                .orElseThrow(() -> new EntityNotFoundException("Venda nao encontrada."));
        requireOwnerIfSeller(venda, request);

        EmitenteComprovante emitente = resolverEmitente(scope.empresaId(), scope.filialId());
        byte[] pdf = receiptPdfGenerator.gerarComprovante(venda, emitente, fmt, segundaVia);

        if (segundaVia) {
            tenantSupport.audit(
                    "VENDA_COMPROVANTE_SEGUNDA_VIA",
                    "Venda",
                    venda.getIdVenda(),
                    null,
                    "formato=" + fmt.name(),
                    request,
                    "Emissao de 2a via de comprovante comercial PDF.");
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"comprovante-venda-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    private void requireOwnerIfSeller(Venda venda, HttpServletRequest request) {
        boolean vendedorPuro = privacyGuardService.currentRoles(request).contains("ROLE_VENDEDOR")
                && !authorizationService.can(request, ApexPermission.SALE_CANCEL);
        Long usuarioId = privacyGuardService.currentUserId(request);
        if (vendedorPuro && (usuarioId == null || venda.getUsuario() == null
                || !usuarioId.equals(venda.getUsuario().getIdUsuario()))) {
            throw new AccessDeniedException("Vendedor so pode acessar comprovante das proprias vendas.");
        }
    }

    private EmitenteComprovante resolverEmitente(Long empresaId, Long filialId) {
        Optional<Empresa> empresaOpt = empresaRepository.findById(empresaId);
        Optional<Filial> filialOpt = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId);
        Optional<ConfiguracaoFiscalFilial> cfgOpt = configFiscalRepository.findByEmpresaIdAndFilialId(empresaId, filialId);

        String razao = filialOpt.map(Filial::getRazaoSocial).filter(s -> s != null && !s.isBlank())
                .orElseGet(() -> empresaOpt.map(Empresa::getRazaoSocial).orElse("APEX GESTOR"));
        String cnpj = filialOpt.map(Filial::getCnpj).filter(s -> s != null && !s.isBlank())
                .orElseGet(() -> empresaOpt.map(Empresa::getCnpj).orElse(null));
        String filialNome = filialOpt.map(Filial::getNome).orElse(null);
        String endereco = cfgOpt.map(this::formatEndereco).orElse(null);
        return new EmitenteComprovante(razao, cnpj, filialNome, endereco);
    }

    private String formatEndereco(ConfiguracaoFiscalFilial cfg) {
        List<String> parts = new ArrayList<>();
        if (cfg.getLogradouro() != null && !cfg.getLogradouro().isBlank()) {
            String log = cfg.getLogradouro().trim();
            if (cfg.getNumero() != null && !cfg.getNumero().isBlank()) {
                log += ", " + cfg.getNumero().trim();
            }
            parts.add(log);
        }
        if (cfg.getBairro() != null && !cfg.getBairro().isBlank()) {
            parts.add(cfg.getBairro().trim());
        }
        if (cfg.getCidade() != null && !cfg.getCidade().isBlank()) {
            String cid = cfg.getCidade().trim();
            if (cfg.getUf() != null && !cfg.getUf().isBlank()) {
                cid += "/" + cfg.getUf().trim().toUpperCase(Locale.ROOT);
            }
            parts.add(cid);
        }
        if (cfg.getCep() != null && !cfg.getCep().isBlank()) {
            parts.add("CEP " + cfg.getCep().trim());
        }
        return parts.isEmpty() ? null : String.join(" - ", parts);
    }
}
