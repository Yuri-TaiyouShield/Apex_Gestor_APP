package Controller;

import DTO.CaixaAbrirSessaoRequestDTO;
import DTO.CaixaFecharSessaoRequestDTO;
import DTO.CaixaOperacaoAbrirRequestDTO;
import DTO.CaixaOperacaoConferenciaResponseDTO;
import DTO.CaixaOperacaoFecharRequestDTO;
import DTO.CaixaOperacaoRequestDTO;
import DTO.CaixaSessaoResponseDTO;
import DTO.CaixaTerminalRequestDTO;
import DTO.CaixaTerminalResponseDTO;
import DTO.CreditoClienteResponseDTO;
import DTO.MotivoOperacaoRequestDTO;
import DTO.RecebimentoVendaRequestDTO;
import DTO.VendaResponseDTO;
import Service.AuthorizationService;
import Service.CaixaService;
import Service.CreditoClienteService;
import Service.TenantScopeService;
import Service.VendaService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/caixa")
public class CaixaController {

    @Autowired
    private CaixaService caixaService;
    @Autowired
    private AuthorizationService authorizationService;
    @Autowired
    private VendaController vendaController;
    @Autowired
    private VendaService vendaService;
    @Autowired
    private TenantScopeService tenantScopeService;
    @Autowired
    private CreditoClienteService creditoClienteService;

    @GetMapping("/operacao/atual")
    public ResponseEntity<CaixaOperacaoConferenciaResponseDTO> operacaoAtual(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "consultar operacao geral da filial");
        CaixaOperacaoConferenciaResponseDTO atual = caixaService.operacaoAtual(request);
        return atual == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(atual);
    }

    @PostMapping("/operacao/abrir")
    public ResponseEntity<CaixaOperacaoConferenciaResponseDTO> abrirOperacao(
            @RequestBody(required = false) @Valid CaixaOperacaoAbrirRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_OPEN, "Caixa", "abrir operacao geral de caixa da filial");
        return ResponseEntity.status(HttpStatus.CREATED).body(caixaService.abrirOperacaoFilial(body, request));
    }

    @GetMapping("/operacao/{id}/conferencia")
    public ResponseEntity<CaixaOperacaoConferenciaResponseDTO> conferenciaOperacao(
            @PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "consultar conferencia consolidada de caixa");
        return ResponseEntity.ok(caixaService.conferenciaOperacao(id, request));
    }

    @PostMapping("/operacao/{id}/fechar")
    public ResponseEntity<CaixaOperacaoConferenciaResponseDTO> fecharOperacao(
            @PathVariable Long id,
            @Valid @RequestBody CaixaOperacaoFecharRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_CLOSE, "Caixa", "fechar operacao geral de caixa da filial");
        return ResponseEntity.ok(caixaService.fecharOperacaoFilial(id, body, request));
    }

    @GetMapping("/terminais")
    public List<CaixaTerminalResponseDTO> listarTerminais(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "listar terminais de caixa");
        return caixaService.listarTerminais(request);
    }

    @PostMapping("/terminais")
    public ResponseEntity<CaixaTerminalResponseDTO> criarTerminal(
            @Valid @RequestBody CaixaTerminalRequestDTO body, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_OPEN, "Caixa", "cadastrar terminal de caixa");
        return ResponseEntity.status(HttpStatus.CREATED).body(caixaService.criarTerminal(body, request));
    }

    @GetMapping("/sessoes-abertas")
    public List<CaixaSessaoResponseDTO> sessoesAbertas(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "listar caixas abertos na filial");
        return caixaService.sessoesAbertas(request);
    }

    @GetMapping("/atual")
    public ResponseEntity<CaixaSessaoResponseDTO> atual(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "consultar caixa atual");
        CaixaSessaoResponseDTO atual = caixaService.statusAtual(request);
        return atual == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(atual);
    }

    @GetMapping("/historico")
    public List<CaixaSessaoResponseDTO> historico(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_VIEW, "Caixa", "consultar historico de caixa");
        return caixaService.historico(request);
    }

    @PostMapping("/abrir")
    public ResponseEntity<CaixaSessaoResponseDTO> abrir(@Valid @RequestBody CaixaAbrirSessaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_OPEN, "Caixa", "abrir caixa");
        return ResponseEntity.ok(caixaService.abrir(body, request));
    }

    @PostMapping("/{id}/suprimento")
    public ResponseEntity<CaixaSessaoResponseDTO> suprimento(@PathVariable Long id,
            @Valid @RequestBody CaixaOperacaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_SUPPLY, "Caixa", "registrar suprimento");
        return ResponseEntity.ok(caixaService.suprimento(id, body.valor(), body.observacao(), request));
    }

    @PostMapping("/{id}/sangria")
    public ResponseEntity<CaixaSessaoResponseDTO> sangria(@PathVariable Long id,
            @Valid @RequestBody CaixaOperacaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_WITHDRAW, "Caixa", "registrar sangria");
        return ResponseEntity.ok(caixaService.sangria(id, body.valor(), body.observacao(), request));
    }

    @PostMapping("/{id}/fechar")
    public ResponseEntity<CaixaSessaoResponseDTO> fechar(@PathVariable Long id,
            @Valid @RequestBody CaixaFecharSessaoRequestDTO body, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.CASHIER_CLOSE, "Caixa", "fechar caixa");
        return ResponseEntity.ok(caixaService.fecharComConferencia(id, body, request));
    }

    @GetMapping("/vendas-pendentes")
    public List<VendaResponseDTO> pendentes(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_RECEIVE, "Caixa", "listar fila de recebimento");
        return vendaService.filaCaixa(tenantScopeService.empresaId(request), tenantScopeService.filialId(request))
                .stream().map(vendaController::toPublicResponse).toList();
    }

    @PostMapping("/vendas/{id}/receber")
    public VendaResponseDTO receber(@PathVariable Long id, @Valid @RequestBody RecebimentoVendaRequestDTO body,
            HttpServletRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        authorizationService.require(request, ApexPermission.SALE_RECEIVE, "Caixa", "receber venda");
        return vendaController.toPublicResponse(vendaService.receberNoCaixa(id, body,
                tenantScopeService.empresaId(request), tenantScopeService.filialId(request), request, idempotencyKey));
    }

    @PostMapping("/vendas/{id}/recusar")
    public VendaResponseDTO recusar(@PathVariable Long id, @Valid @RequestBody MotivoOperacaoRequestDTO body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_RECEIVE, "Caixa", "devolver venda para ajuste");
        return vendaController.toPublicResponse(vendaService.recusarNoCaixa(id, body.motivo(),
                tenantScopeService.empresaId(request), tenantScopeService.filialId(request), request));
    }

    @GetMapping("/clientes/{clienteId}/creditos")
    public List<CreditoClienteResponseDTO> creditos(@PathVariable Long clienteId, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_RECEIVE, "Caixa", "consultar credito do cliente");
        return creditoClienteService.listarDisponiveis(clienteId, tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request)).stream().map(c -> new CreditoClienteResponseDTO(
                        c.getIdCredito(), c.getClienteId(), c.getVendaOrigemId(), c.getDevolucaoId(),
                        c.getValorOriginal(), c.getSaldo(), c.getStatus().name(), c.getEmpresaId(),
                        c.getFilialId(), c.getCriadoEm())).toList();
    }
}
