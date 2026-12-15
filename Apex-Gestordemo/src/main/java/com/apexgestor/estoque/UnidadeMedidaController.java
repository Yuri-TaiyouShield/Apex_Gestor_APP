package com.apexgestor.estoque;

import Model.Produto;
import Model.ProdutoUnidadeConversao;
import Model.UnidadeMedida;
import Repository.ProdutoRepository;
import Repository.ProdutoUnidadeConversaoRepository;
import Repository.UnidadeMedidaRepository;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping({"/api/v1", "/api"})
@Tag(name = "Unidades de Medida e Conversoes", description = "Catalogo de unidades de medida fracionadas e conversoes multi-contexto por produto")
public class UnidadeMedidaController {

    private static final Set<String> CONTEXTOS_VALIDOS = Set.of("COMPRA", "VENDA", "ARMAZENAMENTO");

    private final UnidadeMedidaRepository unidadeMedidaRepository;
    private final ProdutoUnidadeConversaoRepository conversaoRepository;
    private final ProdutoRepository produtoRepository;
    private final ComercialTenantSupport tenantSupport;

    public UnidadeMedidaController(
            UnidadeMedidaRepository unidadeMedidaRepository,
            ProdutoUnidadeConversaoRepository conversaoRepository,
            ProdutoRepository produtoRepository,
            ComercialTenantSupport tenantSupport) {
        this.unidadeMedidaRepository = unidadeMedidaRepository;
        this.conversaoRepository = conversaoRepository;
        this.produtoRepository = produtoRepository;
        this.tenantSupport = tenantSupport;
    }

    public record UnidadeMedidaRequest(
            @NotBlank @Size(max = 10) String codigo,
            @NotBlank @Size(max = 60) String descricao,
            @Size(max = 10) String codigoSefaz,
            boolean permiteFracionado,
            @Min(0) @Max(4) int casasDecimais) {
    }

    public record UnidadeMedidaResponse(
            Long id,
            Long empresaId,
            Long filialId,
            String codigo,
            String descricao,
            String codigoSefaz,
            boolean permiteFracionado,
            int casasDecimais,
            boolean global,
            boolean ativo) {

        static UnidadeMedidaResponse from(UnidadeMedida u) {
            return new UnidadeMedidaResponse(
                    u.getIdUnidadeMedida(),
                    u.getEmpresaId(),
                    u.getFilialId(),
                    u.getCodigo(),
                    u.getDescricao(),
                    u.getCodigoSefaz(),
                    u.isPermiteFracionado(),
                    u.getCasasDecimais(),
                    u.getEmpresaId() == null && u.getFilialId() == null,
                    u.isAtivo());
        }
    }

    public record ProdutoConversaoRequest(
            @NotBlank @Size(max = 10) String unidadeOrigem,
            @Size(max = 10) String unidadeDestino,
            @NotBlank @Size(max = 20) String contexto,
            @NotNull @DecimalMin("0.000001") BigDecimal fatorConversao,
            @Size(max = 32) String codigoBarrasEmbalagem,
            @DecimalMin("0.00") BigDecimal precoVendaEspecifico,
            boolean padraoContexto) {
    }

    public record ProdutoConversaoResponse(
            Long id,
            Long produtoId,
            String unidadeOrigem,
            String unidadeDestino,
            String contexto,
            BigDecimal fatorConversao,
            String codigoBarrasEmbalagem,
            BigDecimal precoVendaEspecifico,
            boolean padraoContexto,
            boolean ativo) {

        static ProdutoConversaoResponse from(ProdutoUnidadeConversao c) {
            return new ProdutoConversaoResponse(
                    c.getIdProdutoUnidadeConversao(),
                    c.getProduto().getIdProduto(),
                    c.getUnidadeOrigem(),
                    c.getUnidadeDestino(),
                    c.getContexto(),
                    c.getFatorConversao(),
                    c.getCodigoBarrasEmbalagem(),
                    c.getPrecoVendaEspecifico(),
                    c.isPadraoContexto(),
                    c.isAtivo());
        }
    }

    @GetMapping("/unidades-medida")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','FINANCEIRO','FINANCAS','ESTOQUISTA','DESPACHANTE','AUDITOR','CONTADOR','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar unidades de medida globais e da filial")
    @Transactional(readOnly = true)
    public List<UnidadeMedidaResponse> listarUnidades(HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.PRODUCT_VIEW, "UnidadesMedida", "listar unidades");
        var scope = tenantSupport.requireScope(request);
        return unidadeMedidaRepository.findByAtivoTrueOrderByCodigoAsc().stream()
                .filter(u -> (u.getEmpresaId() == null && u.getFilialId() == null)
                        || (scope.empresaId().equals(u.getEmpresaId()) && scope.filialId().equals(u.getFilialId())))
                .map(UnidadeMedidaResponse::from)
                .toList();
    }

    @PostMapping("/unidades-medida")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Cadastrar unidade de medida personalizada da filial")
    @Transactional
    public ResponseEntity<UnidadeMedidaResponse> criarUnidade(
            @Valid @RequestBody UnidadeMedidaRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.STOCK_ADJUST, "UnidadesMedida", "criar unidade");
        var scope = tenantSupport.requireScope(request);
        String codigo = body.codigo().trim().toUpperCase(Locale.ROOT);
        if (unidadeMedidaRepository.findFirstByEmpresaIdAndFilialIdAndCodigoIgnoreCaseAndAtivoTrue(
                scope.empresaId(), scope.filialId(), codigo).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Unidade '" + codigo + "' ja cadastrada na filial.");
        }

        UnidadeMedida entity = new UnidadeMedida();
        entity.setEmpresaId(scope.empresaId());
        entity.setFilialId(scope.filialId());
        entity.setCodigo(codigo);
        entity.setDescricao(body.descricao().trim());
        entity.setCodigoSefaz(trimUpper(body.codigoSefaz()));
        entity.setPermiteFracionado(body.permiteFracionado());
        entity.setCasasDecimais(body.permiteFracionado() ? body.casasDecimais() : 0);
        entity.setAtivo(true);
        UnidadeMedida saved = unidadeMedidaRepository.save(entity);

        tenantSupport.audit(
                "UNIDADE_MEDIDA_CRIADA",
                "UnidadeMedida",
                saved.getIdUnidadeMedida(),
                null,
                "codigo=" + saved.getCodigo() + ";fracionado=" + saved.isPermiteFracionado(),
                request,
                "Cadastro de unidade de medida no tenant.");
        return ResponseEntity.status(HttpStatus.CREATED).body(UnidadeMedidaResponse.from(saved));
    }

    @PutMapping("/unidades-medida/{id}")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Atualizar unidade de medida personalizada da filial")
    @Transactional
    public UnidadeMedidaResponse atualizarUnidade(
            @PathVariable Long id,
            @Valid @RequestBody UnidadeMedidaRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.STOCK_ADJUST, "UnidadesMedida", "atualizar unidade");
        var scope = tenantSupport.requireScope(request);
        UnidadeMedida entity = unidadeMedidaRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Unidade de medida nao encontrada."));
        if (entity.getEmpresaId() == null || entity.getFilialId() == null) {
            throw new AccessDeniedException("Unidades globais padrao nao podem ser alteradas pelo tenant.");
        }
        if (!scope.empresaId().equals(entity.getEmpresaId()) || !scope.filialId().equals(entity.getFilialId())) {
            throw new EntityNotFoundException("Unidade de medida nao encontrada no escopo da filial.");
        }

        entity.setCodigo(body.codigo().trim().toUpperCase(Locale.ROOT));
        entity.setDescricao(body.descricao().trim());
        entity.setCodigoSefaz(trimUpper(body.codigoSefaz()));
        entity.setPermiteFracionado(body.permiteFracionado());
        entity.setCasasDecimais(body.permiteFracionado() ? body.casasDecimais() : 0);
        UnidadeMedida saved = unidadeMedidaRepository.save(entity);
        return UnidadeMedidaResponse.from(saved);
    }

    @DeleteMapping("/unidades-medida/{id}")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Desativar unidade de medida personalizada da filial")
    @Transactional
    public ResponseEntity<Void> desativarUnidade(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.STOCK_ADJUST, "UnidadesMedida", "desativar unidade");
        var scope = tenantSupport.requireScope(request);
        UnidadeMedida entity = unidadeMedidaRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Unidade de medida nao encontrada."));
        if (entity.getEmpresaId() == null || entity.getFilialId() == null) {
            throw new AccessDeniedException("Unidades globais padrao nao podem ser removidas pelo tenant.");
        }
        if (!scope.empresaId().equals(entity.getEmpresaId()) || !scope.filialId().equals(entity.getFilialId())) {
            throw new EntityNotFoundException("Unidade de medida nao encontrada no escopo da filial.");
        }
        entity.setAtivo(false);
        unidadeMedidaRepository.save(entity);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/produtos/{produtoId}/conversoes-unidade")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','FINANCEIRO','FINANCAS','ESTOQUISTA','DESPACHANTE','AUDITOR','CONTADOR','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar conversoes de unidade configuradas para o produto na filial")
    @Transactional(readOnly = true)
    public List<ProdutoConversaoResponse> listarConversoes(
            @PathVariable Long produtoId,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.PRODUCT_VIEW, "UnidadesMedida", "listar conversoes produto");
        var scope = tenantSupport.requireScope(request);
        requireProdutoTenant(produtoId, scope.empresaId(), scope.filialId());
        return conversaoRepository
                .findByEmpresaIdAndFilialIdAndProdutoIdProdutoAndAtivoTrueOrderByContextoAscUnidadeOrigemAsc(
                        scope.empresaId(), scope.filialId(), produtoId)
                .stream()
                .map(ProdutoConversaoResponse::from)
                .toList();
    }

    @PostMapping("/produtos/{produtoId}/conversoes-unidade")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Criar conversao de unidade multi-contexto para produto")
    @Transactional
    public ResponseEntity<ProdutoConversaoResponse> criarConversao(
            @PathVariable Long produtoId,
            @Valid @RequestBody ProdutoConversaoRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.STOCK_ADJUST, "UnidadesMedida", "criar conversao produto");
        var scope = tenantSupport.requireScope(request);
        Produto produto = requireProdutoTenant(produtoId, scope.empresaId(), scope.filialId());

        String origem = body.unidadeOrigem().trim().toUpperCase(Locale.ROOT);
        String contexto = normalizarContexto(body.contexto());
        String destino = body.unidadeDestino() != null && !body.unidadeDestino().isBlank()
                ? body.unidadeDestino().trim().toUpperCase(Locale.ROOT)
                : (produto.getUnidadeMedida() != null ? produto.getUnidadeMedida().trim().toUpperCase(Locale.ROOT) : "UN");

        if (conversaoRepository
                .findFirstByEmpresaIdAndFilialIdAndProdutoIdProdutoAndUnidadeOrigemIgnoreCaseAndContextoIgnoreCaseAndAtivoTrue(
                        scope.empresaId(), scope.filialId(), produtoId, origem, contexto)
                .isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversao de " + origem + " no contexto " + contexto + " ja existe para este produto.");
        }

        ProdutoUnidadeConversao conv = new ProdutoUnidadeConversao();
        conv.setEmpresaId(scope.empresaId());
        conv.setFilialId(scope.filialId());
        conv.setProduto(produto);
        conv.setUnidadeOrigem(origem);
        conv.setUnidadeDestino(destino);
        conv.setContexto(contexto);
        conv.setFatorConversao(body.fatorConversao().setScale(6, RoundingMode.HALF_UP));
        conv.setCodigoBarrasEmbalagem(trimOrNull(body.codigoBarrasEmbalagem()));
        conv.setPrecoVendaEspecifico(body.precoVendaEspecifico() != null
                ? body.precoVendaEspecifico().setScale(2, RoundingMode.HALF_UP)
                : null);
        conv.setPadraoContexto(body.padraoContexto());
        conv.setAtivo(true);
        ProdutoUnidadeConversao saved = conversaoRepository.save(conv);

        tenantSupport.audit(
                "PRODUTO_CONVERSAO_CRIADA",
                "ProdutoUnidadeConversao",
                saved.getIdProdutoUnidadeConversao(),
                null,
                "produtoId=" + produtoId + ";origem=" + origem + ";destino=" + destino + ";fator=" + saved.getFatorConversao(),
                request,
                "Cadastro de conversao de unidade para produto.");
        return ResponseEntity.status(HttpStatus.CREATED).body(ProdutoConversaoResponse.from(saved));
    }

    @PutMapping("/produtos/{produtoId}/conversoes-unidade/{conversaoId}")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Atualizar conversao de unidade de produto")
    @Transactional
    public ProdutoConversaoResponse atualizarConversao(
            @PathVariable Long produtoId,
            @PathVariable Long conversaoId,
            @Valid @RequestBody ProdutoConversaoRequest body,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.STOCK_ADJUST, "UnidadesMedida", "atualizar conversao produto");
        var scope = tenantSupport.requireScope(request);
        Produto produto = requireProdutoTenant(produtoId, scope.empresaId(), scope.filialId());
        ProdutoUnidadeConversao conv = conversaoRepository.findById(conversaoId)
                .filter(c -> scope.empresaId().equals(c.getEmpresaId())
                        && scope.filialId().equals(c.getFilialId())
                        && produtoId.equals(c.getProduto().getIdProduto()))
                .orElseThrow(() -> new EntityNotFoundException("Conversao de unidade nao encontrada para este produto."));

        String destino = body.unidadeDestino() != null && !body.unidadeDestino().isBlank()
                ? body.unidadeDestino().trim().toUpperCase(Locale.ROOT)
                : (produto.getUnidadeMedida() != null ? produto.getUnidadeMedida().trim().toUpperCase(Locale.ROOT) : "UN");
        conv.setUnidadeOrigem(body.unidadeOrigem().trim().toUpperCase(Locale.ROOT));
        conv.setUnidadeDestino(destino);
        conv.setContexto(normalizarContexto(body.contexto()));
        conv.setFatorConversao(body.fatorConversao().setScale(6, RoundingMode.HALF_UP));
        conv.setCodigoBarrasEmbalagem(trimOrNull(body.codigoBarrasEmbalagem()));
        conv.setPrecoVendaEspecifico(body.precoVendaEspecifico() != null
                ? body.precoVendaEspecifico().setScale(2, RoundingMode.HALF_UP)
                : null);
        conv.setPadraoContexto(body.padraoContexto());
        return ProdutoConversaoResponse.from(conversaoRepository.save(conv));
    }

    @DeleteMapping("/produtos/{produtoId}/conversoes-unidade/{conversaoId}")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Desativar conversao de unidade de produto")
    @Transactional
    public ResponseEntity<Void> desativarConversao(
            @PathVariable Long produtoId,
            @PathVariable Long conversaoId,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.STOCK_ADJUST, "UnidadesMedida", "desativar conversao produto");
        var scope = tenantSupport.requireScope(request);
        requireProdutoTenant(produtoId, scope.empresaId(), scope.filialId());
        ProdutoUnidadeConversao conv = conversaoRepository.findById(conversaoId)
                .filter(c -> scope.empresaId().equals(c.getEmpresaId())
                        && scope.filialId().equals(c.getFilialId())
                        && produtoId.equals(c.getProduto().getIdProduto()))
                .orElseThrow(() -> new EntityNotFoundException("Conversao de unidade nao encontrada para este produto."));
        conv.setAtivo(false);
        conversaoRepository.save(conv);
        return ResponseEntity.noContent().build();
    }

    private Produto requireProdutoTenant(Long produtoId, Long empresaId, Long filialId) {
        return produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(produtoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado no escopo da empresa/filial."));
    }

    private String normalizarContexto(String contexto) {
        String norm = contexto.trim().toUpperCase(Locale.ROOT);
        if (!CONTEXTOS_VALIDOS.contains(norm)) {
            throw new IllegalArgumentException(
                    "Contexto de conversao invalido: '" + contexto + "'. Use COMPRA, VENDA ou ARMAZENAMENTO.");
        }
        return norm;
    }

    private String trimUpper(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
