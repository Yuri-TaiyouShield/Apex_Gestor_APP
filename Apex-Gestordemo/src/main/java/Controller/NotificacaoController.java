package Controller;

import Model.Notificacao;
import Repository.NotificacaoRepository;
import Service.AuthorizationService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/notificacoes", "/api/v1/notificacoes"})
public class NotificacaoController {

    @Autowired
    private NotificacaoRepository notificacaoRepository;
    @Autowired
    private TenantScopeService tenantScopeService;
    @Autowired
    private AuthorizationService authorizationService;

    @GetMapping("/pendentes")
    public List<NotificacaoResponseDTO> listarPendentes(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.PRODUCT_VIEW,
                "Notificacoes", "listar notificacoes pendentes");
        return notificacaoRepository.findByEmpresaIdAndFilialIdAndStatusOrderByCriadoEmDesc(
                        tenantScopeService.empresaId(request), tenantScopeService.filialId(request), "PENDENTE")
                .stream()
                .map(NotificacaoResponseDTO::from)
                .toList();
    }

    public record NotificacaoResponseDTO(
            Long idNotificacao,
            String tipo,
            String titulo,
            String mensagem,
            String status,
            String entidadeTipo,
            Long entidadeId,
            LocalDateTime criadoEm,
            LocalDateTime lidoEm) {
        public static NotificacaoResponseDTO from(Notificacao n) {
            return new NotificacaoResponseDTO(
                    n.getIdNotificacao(),
                    n.getTipo(),
                    n.getTitulo(),
                    n.getMensagem(),
                    n.getStatus(),
                    n.getEntidadeTipo(),
                    n.getEntidadeId(),
                    n.getCriadoEm(),
                    n.getLidoEm());
        }
    }
}
