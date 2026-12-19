package com.apexgestor.comercial.entrega;

import Model.Venda;
import Model.VendaEvento;
import Repository.VendaEventoRepository;
import Repository.VendaRepository;
import Service.AuditTrailService;
import com.apexgestor.comercial.entrega.EntregaIntegracaoHook.EntregaEventoIntegracao;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Listener de eventos de entrega que registra trilha de auditoria e historico na venda vinculada.
 */
@Component
public class EntregaIntegracaoListener {

    private static final Logger log = LoggerFactory.getLogger(EntregaIntegracaoListener.class);

    private final AuditTrailService auditTrailService;
    private final VendaRepository vendaRepository;
    private final VendaEventoRepository vendaEventoRepository;

    public EntregaIntegracaoListener(
            AuditTrailService auditTrailService,
            VendaRepository vendaRepository,
            VendaEventoRepository vendaEventoRepository) {
        this.auditTrailService = auditTrailService;
        this.vendaRepository = vendaRepository;
        this.vendaEventoRepository = vendaEventoRepository;
    }

    @EventListener
    public void onEntregaEvento(EntregaEventoIntegracao evento) {
        if (evento == null) {
            return;
        }
        BigDecimal totalQtd = evento.itens() == null
                ? BigDecimal.ZERO
                : evento.itens().stream()
                        .map(i -> i.getQuantidade() == null ? BigDecimal.ZERO : i.getQuantidade())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);

        String resumo = "empresaId=" + evento.empresaId()
                + ";filialId=" + evento.filialId()
                + ";vendaId=" + evento.vendaId()
                + ";itens=" + (evento.itens() != null ? evento.itens().size() : 0)
                + ";qtdTotal=" + totalQtd.toPlainString();

        log.info("entrega_listener_audit evento={} entregaId={} {}", evento.evento(), evento.entregaId(), resumo);
        auditTrailService.registrarSistema(
                evento.evento() + "_INTEGRACAO",
                "EntregaPedido",
                evento.entregaId(),
                null,
                resumo);

        if (evento.vendaId() != null && evento.empresaId() != null && evento.filialId() != null) {
            Optional<Venda> vendaOpt = vendaRepository.findById(evento.vendaId())
                    .filter(v -> evento.empresaId().equals(v.getEmpresaId())
                            && evento.filialId().equals(v.getFilialId()));
            if (vendaOpt.isPresent()) {
                Venda venda = vendaOpt.get();
                VendaEvento ve = new VendaEvento();
                ve.setVendaId(venda.getIdVenda());
                ve.setEmpresaId(evento.empresaId());
                ve.setFilialId(evento.filialId());
                ve.setEvento(truncate(evento.evento(), 40));
                ve.setStatusAnterior(venda.getStatusOperacional() != null ? venda.getStatusOperacional().name() : null);
                ve.setStatusNovo(venda.getStatusOperacional() != null ? venda.getStatusOperacional().name() : null);
                ve.setMotivo("Entrega #" + evento.entregaId() + " (" + (evento.itens() != null ? evento.itens().size() : 0) + " item(ns))");
                ve.setUsuarioLogin("entrega-integracao");
                ve.setCriadoEm(LocalDateTime.now());
                vendaEventoRepository.save(ve);
            }
        }
    }

    private static String truncate(String val, int max) {
        if (val == null) {
            return null;
        }
        return val.length() <= max ? val : val.substring(0, max);
    }
}
