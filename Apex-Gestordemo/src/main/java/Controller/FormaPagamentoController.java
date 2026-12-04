package Controller;

import DTO.FormaPagamentoRequestDTO;
import DTO.FormaPagamentoResponseDTO;
import Model.FormaPagamento;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.FormaPagamentoService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Formas de Pagamento", description = "Cadastro e regras de formas de pagamento")
@RequestMapping({"/api/formaspagamento", "/api/v1/formaspagamento"})
public class FormaPagamentoController {

    private final FormaPagamentoService formaPagamentoService;
    private final AuthorizationService authorizationService;
    private final TenantScopeService tenantScopeService;
    private final AuditTrailService auditTrailService;

    @Autowired
    public FormaPagamentoController(
            FormaPagamentoService formaPagamentoService,
            AuthorizationService authorizationService,
            TenantScopeService tenantScopeService,
            AuditTrailService auditTrailService) {
        this.formaPagamentoService = formaPagamentoService;
        this.authorizationService = authorizationService;
        this.tenantScopeService = tenantScopeService;
        this.auditTrailService = auditTrailService;
    }

    @GetMapping
    @Operation(summary = "Listar formas de pagamento visiveis no tenant")
    public List<FormaPagamentoResponseDTO> listarTodos(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PAYMENT_CONDITION_VIEW, "Financeiro",
                "listar formas de pagamento");
        return formaPagamentoService.listarTodos(empresaId(request), filialId(request)).stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar forma de pagamento por ID")
    public ResponseEntity<FormaPagamentoResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PAYMENT_CONDITION_VIEW, "Financeiro",
                "consultar forma de pagamento");
        FormaPagamento forma = formaPagamentoService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Forma de pagamento nao encontrada."));
        return ResponseEntity.ok(toResponse(forma));
    }

    @PostMapping
    public ResponseEntity<FormaPagamentoResponseDTO> criar(@Valid @RequestBody FormaPagamentoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PAYMENT_CONDITION_MANAGE, "Financeiro",
                "criar forma de pagamento");
        FormaPagamento salva = formaPagamentoService.salvar(toEntity(null, body, 1), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("FORMA_PAGAMENTO_CRIADA", "FormaPagamento", salva.getIdFormaPagamento(),
                "Financeiro", null, resumo(salva), request, "Forma de pagamento criada.");
        return new ResponseEntity<>(toResponse(salva), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<FormaPagamentoResponseDTO> atualizar(@PathVariable Long id,
            @Valid @RequestBody FormaPagamentoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PAYMENT_CONDITION_MANAGE, "Financeiro",
                "atualizar forma de pagamento");
        FormaPagamento existente = formaPagamentoService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Forma de pagamento nao encontrada."));
        String anterior = resumo(existente);
        FormaPagamento salva = formaPagamentoService.salvar(toEntity(id, body, existente.getStatus()), empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("FORMA_PAGAMENTO_ATUALIZADA", "FormaPagamento",
                salva.getIdFormaPagamento(), "Financeiro", anterior, resumo(salva), request,
                "Forma de pagamento atualizada.");
        return ResponseEntity.ok(toResponse(salva));
    }

    @PatchMapping("/{id}/desativar")
    @Operation(summary = "Desativar forma de pagamento")
    public ResponseEntity<FormaPagamentoResponseDTO> desativar(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PAYMENT_CONDITION_MANAGE, "Financeiro",
                "desativar forma de pagamento");
        FormaPagamento existente = formaPagamentoService.buscarPorId(id, empresaId(request), filialId(request))
                .orElseThrow(() -> new EntityNotFoundException("Forma de pagamento nao encontrada."));
        String anterior = resumo(existente);
        FormaPagamento salva = formaPagamentoService.desativar(id, empresaId(request), filialId(request));
        auditTrailService.registrarPrivacidade("FORMA_PAGAMENTO_DESATIVADA", "FormaPagamento",
                salva.getIdFormaPagamento(), "Financeiro", anterior, resumo(salva), request,
                "Forma de pagamento desativada.");
        return ResponseEntity.ok(toResponse(salva));
    }

    private FormaPagamento toEntity(Long id, FormaPagamentoRequestDTO body, int fallbackStatus) {
        FormaPagamento formaPagamento = new FormaPagamento();
        formaPagamento.setIdFormaPagamento(id);
        formaPagamento.setNome(body.nome());
        formaPagamento.setDescricao(body.descricao());
        formaPagamento.setTipoPagamento(body.tipoPagamento());
        formaPagamento.setStatus(body.status() == null ? fallbackStatus : body.status());
        String modalidade = body.modalidadePadrao() != null && !body.modalidadePadrao().isBlank()
                ? body.modalidadePadrao().trim().toUpperCase(java.util.Locale.ROOT)
                : inferirModalidade(body.nome(), body.tipoPagamento());
        formaPagamento.setModalidadePadrao(modalidade);
        formaPagamento.setAceitaTroco(body.aceitaTroco() != null ? body.aceitaTroco() : "DINHEIRO".equals(modalidade));
        formaPagamento.setGeraRecebivel(body.geraRecebivel() != null ? body.geraRecebivel()
                : java.util.Set.of("CARTAO_CREDITO", "CARTAO_DEBITO", "CREDIARIO", "BOLETO").contains(modalidade));
        formaPagamento.setBaixaAutomatica(body.baixaAutomatica() != null ? body.baixaAutomatica()
                : !formaPagamento.isGeraRecebivel());
        formaPagamento.setPermiteParcelamento(body.permiteParcelamento() != null ? body.permiteParcelamento()
                : java.util.Set.of("CARTAO_CREDITO", "CREDIARIO").contains(modalidade));
        formaPagamento.setMaxParcelas(body.maxParcelas() != null ? body.maxParcelas()
                : (formaPagamento.isPermiteParcelamento() ? 12 : 1));
        formaPagamento.setPrazoRepasseDias(body.prazoRepasseDias() != null ? body.prazoRepasseDias()
                : ("CARTAO_DEBITO".equals(modalidade) ? 1
                        : (java.util.Set.of("CARTAO_CREDITO", "CREDIARIO").contains(modalidade) ? 30 : 0)));
        formaPagamento.setTaxaPercentualPadrao(body.taxaPercentualPadrao() != null
                ? body.taxaPercentualPadrao()
                : java.math.BigDecimal.ZERO);
        return formaPagamento;
    }

    private String inferirModalidade(String nome, Integer tipoPagamento) {
        String upper = nome == null ? "" : nome.toUpperCase(java.util.Locale.ROOT);
        if (upper.contains("DINHEIRO") || Integer.valueOf(1).equals(tipoPagamento)) return "DINHEIRO";
        if (upper.contains("PIX") || Integer.valueOf(2).equals(tipoPagamento)) return "PIX";
        if (upper.contains("DEBITO") || upper.contains("DÉBITO")) return "CARTAO_DEBITO";
        if (upper.contains("VALE") || Integer.valueOf(4).equals(tipoPagamento)) return "CREDITO_VALE";
        if (upper.contains("CREDIARIO") || upper.contains("PRAZO") || upper.contains("BOLETO")) return "CREDIARIO";
        if (upper.contains("CART") || Integer.valueOf(3).equals(tipoPagamento)) return "CARTAO_CREDITO";
        return "DIRETO";
    }

    private FormaPagamentoResponseDTO toResponse(FormaPagamento formaPagamento) {
        return new FormaPagamentoResponseDTO(
                formaPagamento.getIdFormaPagamento(),
                formaPagamento.getNome(),
                formaPagamento.getDescricao(),
                formaPagamento.getTipoPagamento(),
                formaPagamento.getStatus(),
                formaPagamento.getEmpresaId(),
                formaPagamento.getFilialId(),
                formaPagamento.isGeraRecebivel(),
                formaPagamento.isBaixaAutomatica(),
                formaPagamento.isPermiteParcelamento(),
                formaPagamento.getMaxParcelas(),
                formaPagamento.getPrazoRepasseDias(),
                formaPagamento.getTaxaPercentualPadrao(),
                formaPagamento.isAceitaTroco(),
                formaPagamento.getModalidadePadrao());
    }

    private Long empresaId(HttpServletRequest request) {
        return tenantScopeService.empresaId(request);
    }

    private Long filialId(HttpServletRequest request) {
        return tenantScopeService.filialId(request);
    }

    private String resumo(FormaPagamento formaPagamento) {
        return "nome=" + formaPagamento.getNome()
                + ";tipoPagamento=" + formaPagamento.getTipoPagamento()
                + ";status=" + formaPagamento.getStatus();
    }
}
