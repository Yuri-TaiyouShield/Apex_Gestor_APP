package com.apexgestor.comercial.entrega;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Hooks de integracao de entregas com modulos de vendas e estoque (despacho, confirmacao, devolucao/cancelamento).
 */
public interface EntregaIntegracaoHook {

    record EntregaEventoIntegracao(
            String evento,
            Long empresaId,
            Long filialId,
            Long entregaId,
            Long vendaId,
            List<EntregaPedidoItem> itens) {
    }

    void onEntregaDespachada(EntregaPedido entrega, List<EntregaPedidoItem> itens);

    void onEntregaConcluida(EntregaPedido entrega, List<EntregaPedidoItem> itens);

    void onEntregaCancelada(EntregaPedido entrega, List<EntregaPedidoItem> itens);

    @Component
    class EventPublisherEntregaIntegracaoHook implements EntregaIntegracaoHook {

        private static final Logger log = LoggerFactory.getLogger(EventPublisherEntregaIntegracaoHook.class);
        private final ApplicationEventPublisher eventPublisher;

        public EventPublisherEntregaIntegracaoHook(ApplicationEventPublisher eventPublisher) {
            this.eventPublisher = eventPublisher;
        }

        @Override
        public void onEntregaDespachada(EntregaPedido entrega, List<EntregaPedidoItem> itens) {
            log.info("entrega_hook_despacho empresaId={} filialId={} entregaId={} vendaId={} itens={}",
                    entrega.getEmpresaId(), entrega.getFilialId(), entrega.getIdEntregaPedido(),
                    entrega.getVendaId(), itens.size());
            eventPublisher.publishEvent(new EntregaEventoIntegracao(
                    "ENTREGA_DESPACHADA", entrega.getEmpresaId(), entrega.getFilialId(),
                    entrega.getIdEntregaPedido(), entrega.getVendaId(), itens));
        }

        @Override
        public void onEntregaConcluida(EntregaPedido entrega, List<EntregaPedidoItem> itens) {
            log.info("entrega_hook_concluida empresaId={} filialId={} entregaId={} vendaId={}",
                    entrega.getEmpresaId(), entrega.getFilialId(), entrega.getIdEntregaPedido(), entrega.getVendaId());
            eventPublisher.publishEvent(new EntregaEventoIntegracao(
                    "ENTREGA_CONCLUIDA", entrega.getEmpresaId(), entrega.getFilialId(),
                    entrega.getIdEntregaPedido(), entrega.getVendaId(), itens));
        }

        @Override
        public void onEntregaCancelada(EntregaPedido entrega, List<EntregaPedidoItem> itens) {
            log.info("entrega_hook_cancelada empresaId={} filialId={} entregaId={} vendaId={}",
                    entrega.getEmpresaId(), entrega.getFilialId(), entrega.getIdEntregaPedido(), entrega.getVendaId());
            eventPublisher.publishEvent(new EntregaEventoIntegracao(
                    "ENTREGA_CANCELADA", entrega.getEmpresaId(), entrega.getFilialId(),
                    entrega.getIdEntregaPedido(), entrega.getVendaId(), itens));
        }
    }
}
