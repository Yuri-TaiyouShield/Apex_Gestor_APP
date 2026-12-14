package com.apexgestor.logistica.separacao;

import Model.Cliente;
import Model.Produto;
import Model.Usuario;
import Model.Venda;
import Repository.ClienteRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoDtos.*;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class SeparacaoResponseAssembler {

    public record ViewContext(
            boolean canApproveDivergence,
            boolean canExecutePicking,
            boolean canConfirmLoading,
            Long actorUserId) {
        public static final ViewContext RESTRICTED = new ViewContext(false, false, false, null);
    }

    private final LogisticaSeparacaoItemRepository itemRepository;
    private final LogisticaSeparacaoRateioRepository rateioRepository;
    private final LogisticaConferenciaRepository conferenciaRepository;
    private final LogisticaDivergenciaSeparacaoRepository divergenciaRepository;
    private final LogisticaParametroFilialRepository parametroRepository;
    private final ProdutoRepository produtoRepository;
    private final UsuarioRepository usuarioRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final VendaRepository vendaRepository;
    private final ClienteRepository clienteRepository;

    public SeparacaoResponseAssembler(
            LogisticaSeparacaoItemRepository itemRepository,
            LogisticaSeparacaoRateioRepository rateioRepository,
            LogisticaConferenciaRepository conferenciaRepository,
            LogisticaDivergenciaSeparacaoRepository divergenciaRepository,
            LogisticaParametroFilialRepository parametroRepository,
            ProdutoRepository produtoRepository,
            UsuarioRepository usuarioRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            VendaRepository vendaRepository,
            ClienteRepository clienteRepository) {
        this.itemRepository = itemRepository;
        this.rateioRepository = rateioRepository;
        this.conferenciaRepository = conferenciaRepository;
        this.divergenciaRepository = divergenciaRepository;
        this.parametroRepository = parametroRepository;
        this.produtoRepository = produtoRepository;
        this.usuarioRepository = usuarioRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.vendaRepository = vendaRepository;
        this.clienteRepository = clienteRepository;
    }

    public SeparacaoLoteResponse toLoteResponse(LogisticaSeparacaoLote lote, Long empresaId, Long filialId) {
        return toLoteResponse(lote, empresaId, filialId, ViewContext.RESTRICTED);
    }

    public SeparacaoLoteResponse toLoteResponse(
            LogisticaSeparacaoLote lote, Long empresaId, Long filialId, ViewContext ctx) {
        return toLoteResponses(List.of(lote), empresaId, filialId, ctx).get(lote.getIdLogisticaSeparacaoLote());
    }

    public Map<Long, SeparacaoLoteResponse> toLoteResponses(
            List<LogisticaSeparacaoLote> lotes, Long empresaId, Long filialId) {
        return toLoteResponses(lotes, empresaId, filialId, ViewContext.RESTRICTED);
    }

    public Map<Long, SeparacaoLoteResponse> toLoteResponses(
            List<LogisticaSeparacaoLote> lotes, Long empresaId, Long filialId, ViewContext viewCtx) {
        if (lotes == null || lotes.isEmpty()) {
            return Map.of();
        }
        ViewContext ctx = viewCtx != null ? viewCtx : ViewContext.RESTRICTED;
        boolean filialExigeCega = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .map(LogisticaParametroFilial::isExigirConferenciaCega)
                .orElse(false);

        List<Long> loteIds = lotes.stream().map(LogisticaSeparacaoLote::getIdLogisticaSeparacaoLote).toList();

        List<LogisticaSeparacaoItem> allItens = itemRepository
                .findByLoteIdInAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteIds, empresaId, filialId);
        Map<Long, List<LogisticaSeparacaoItem>> itensPorLote = allItens.stream()
                .collect(Collectors.groupingBy(LogisticaSeparacaoItem::getLoteId));

        List<Long> itemIds = allItens.stream().map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
        List<LogisticaSeparacaoRateio> allRateios = itemIds.isEmpty()
                ? List.of()
                : rateioRepository
                        .findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                                itemIds, empresaId, filialId);
        Map<Long, List<LogisticaSeparacaoRateio>> rateiosPorItem = allRateios.stream()
                .collect(Collectors.groupingBy(LogisticaSeparacaoRateio::getSeparacaoItemId));

        List<LogisticaConferencia> allConfs = conferenciaRepository
                .findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(loteIds, empresaId, filialId);
        Map<Long, LogisticaConferencia> confAtualPorLote = new LinkedHashMap<>();
        for (LogisticaConferencia c : allConfs) {
            if (c.getStatus() != ConferenciaStatus.CANCELADA) {
                confAtualPorLote.putIfAbsent(c.getLoteId(), c);
            }
        }
        for (LogisticaConferencia c : allConfs) {
            confAtualPorLote.putIfAbsent(c.getLoteId(), c);
        }

        List<LogisticaDivergenciaSeparacao> allDivs = divergenciaRepository
                .findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(loteIds, empresaId, filialId);
        Map<Long, List<LogisticaDivergenciaSeparacao>> divsPorLote = allDivs.stream()
                .collect(Collectors.groupingBy(LogisticaDivergenciaSeparacao::getLoteId));

        BatchLookup lookup = carregarLookup(lotes, allItens, allRateios, allConfs, empresaId, filialId);

        Map<Long, SeparacaoLoteResponse> out = new LinkedHashMap<>();
        for (LogisticaSeparacaoLote lote : lotes) {
            Long lid = lote.getIdLogisticaSeparacaoLote();
            List<LogisticaSeparacaoItem> itens = itensPorLote.getOrDefault(lid, List.of());
            LogisticaConferencia conf = confAtualPorLote.get(lid);
            boolean blindMask = deveOcultarEsperado(lote, conf, filialExigeCega, ctx);

            List<SeparacaoItemResponse> itemDtos = itens.stream()
                    .map(it -> toItemResponse(it, rateiosPorItem.getOrDefault(it.getIdLogisticaSeparacaoItem(), List.of()), lookup, blindMask))
                    .toList();
            List<DivergenciaSeparacaoResponse> divDtos = divsPorLote.getOrDefault(lid, List.of()).stream()
                    .map(d -> toDivergenciaResponse(d, lookup, blindMask))
                    .toList();
            ConferenciaResponse confDto = conf == null
                    ? null
                    : toConferenciaResponse(conf, lote, itens, rateiosPorItem, divsPorLote.getOrDefault(lid, List.of()), lookup, blindMask);

            long divsAbertas = divsPorLote.getOrDefault(lid, List.of()).stream()
                    .filter(d -> d.getStatusResolucao() == DivergenciaResolucaoStatus.PENDENTE)
                    .count();
            String codigoRetirada = ctx.canConfirmLoading()
                    ? resolverCodigoRetirada(lote, itens, rateiosPorItem, lookup)
                    : null;
            String sepNome = lote.getSeparadorUsuarioId() != null ? lookup.usuarios().get(lote.getSeparadorUsuarioId()) : null;

            out.put(lid, new SeparacaoLoteResponse(
                    lid,
                    lote.getEmpresaId(),
                    lote.getFilialId(),
                    lote.getCodigoLote(),
                    lote.getTipoLote(),
                    lote.getModalidadeCanal(),
                    lote.getAgendamentoId(),
                    lote.getSeparadorUsuarioId(),
                    sepNome,
                    lote.getStatus(),
                    lote.getPrioridade(),
                    lote.getSlaLimiteEm(),
                    lote.getIniciadoEm(),
                    lote.getConcluidoEm(),
                    lote.getObservacoes(),
                    lote.getRetiradaEntregueEm(),
                    lote.getRetiradaRecebedorNome(),
                    lote.getRetiradaRecebedorDoc(),
                    lote.getRetiradaObservacoes(),
                    lote.getCanceladoEm(),
                    lote.getMotivoCancelamento(),
                    lote.getCriadoPor(),
                    lote.getCriadoEm(),
                    lote.getAtualizadoEm(),
                    itemDtos.size(),
                    divsAbertas,
                    codigoRetirada,
                    itemDtos,
                    confDto,
                    divDtos));
        }
        return out;
    }

    public ConferenciaResponse montarConferenciaResponse(
            LogisticaConferencia conf, LogisticaSeparacaoLote lote, Long empresaId, Long filialId) {
        return montarConferenciaResponse(conf, lote, empresaId, filialId, ViewContext.RESTRICTED);
    }

    public ConferenciaResponse montarConferenciaResponse(
            LogisticaConferencia conf, LogisticaSeparacaoLote lote, Long empresaId, Long filialId, ViewContext viewCtx) {
        ViewContext ctx = viewCtx != null ? viewCtx : ViewContext.RESTRICTED;
        List<LogisticaSeparacaoItem> itens = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        lote.getIdLogisticaSeparacaoLote(), empresaId, filialId);
        List<Long> itemIds = itens.stream().map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
        Map<Long, List<LogisticaSeparacaoRateio>> rateiosPorItem = itemIds.isEmpty()
                ? Map.of()
                : rateioRepository
                        .findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                                itemIds, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaSeparacaoRateio::getSeparacaoItemId));
        List<LogisticaDivergenciaSeparacao> divs = divergenciaRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
                        lote.getIdLogisticaSeparacaoLote(), empresaId, filialId);
        BatchLookup lookup = carregarLookup(List.of(lote), itens,
                rateiosPorItem.values().stream().flatMap(Collection::stream).toList(), List.of(conf), empresaId, filialId);
        boolean blindMask = deveOcultarEsperado(lote, conf, conf.isConferenciaCega(), ctx);
        return toConferenciaResponse(conf, lote, itens, rateiosPorItem, divs, lookup, blindMask);
    }

    private boolean deveOcultarEsperado(
            LogisticaSeparacaoLote lote, LogisticaConferencia conf, boolean filialExigeCega, ViewContext ctx) {
        if (conf != null && conf.isConferenciaCega()) {
            if (conf.getStatus() == ConferenciaStatus.EM_CONFERENCIA) {
                return true;
            }
            if (conf.getStatus() == ConferenciaStatus.COM_DIVERGENCIA) {
                boolean gestorIndependente = ctx.canApproveDivergence()
                        && (ctx.actorUserId() == null || !Objects.equals(ctx.actorUserId(), conf.getConferenteUsuarioId()));
                return !gestorIndependente;
            }
            return false;
        }
        if (conf == null && filialExigeCega) {
            boolean loteFinalizado = lote.getStatus() == SeparacaoStatus.SEPARACAO_CONCLUIDA
                    || lote.getStatus() == SeparacaoStatus.AGUARDANDO_ORDEM_ENTREGA
                    || lote.getStatus() == SeparacaoStatus.CANCELADA;
            return !loteFinalizado && !ctx.canExecutePicking() && !ctx.canApproveDivergence();
        }
        return false;
    }

    private ConferenciaResponse toConferenciaResponse(
            LogisticaConferencia conf,
            LogisticaSeparacaoLote lote,
            List<LogisticaSeparacaoItem> itens,
            Map<Long, List<LogisticaSeparacaoRateio>> rateiosPorItem,
            List<LogisticaDivergenciaSeparacao> divs,
            BatchLookup lookup,
            boolean ocultarEsperado) {
        List<SeparacaoItemResponse> itemDtos = itens.stream()
                .map(it -> toItemResponse(it, rateiosPorItem.getOrDefault(it.getIdLogisticaSeparacaoItem(), List.of()),
                        lookup, ocultarEsperado))
                .toList();
        List<DivergenciaSeparacaoResponse> divDtos = divs.stream()
                .filter(d -> d.getConferenciaId() == null
                        || Objects.equals(d.getConferenciaId(), conf.getIdLogisticaConferencia()))
                .map(d -> toDivergenciaResponse(d, lookup, ocultarEsperado))
                .toList();
        return new ConferenciaResponse(
                conf.getIdLogisticaConferencia(),
                conf.getLoteId(),
                lote.getCodigoLote(),
                conf.getConferenteUsuarioId(),
                conf.getConferenteUsuarioId() != null ? lookup.usuarios().get(conf.getConferenteUsuarioId()) : null,
                conf.isConferenciaCega(),
                conf.getStatus(),
                ocultarEsperado ? null : conf.getVolumesEsperados(),
                conf.getVolumesConferidos(),
                conf.getObservacoes(),
                conf.getIniciadoEm(),
                conf.getConcluidoEm(),
                conf.getCriadoPor(),
                conf.getCriadoEm(),
                itemDtos,
                divDtos);
    }

    private SeparacaoItemResponse toItemResponse(
            LogisticaSeparacaoItem it,
            List<LogisticaSeparacaoRateio> rateios,
            BatchLookup lookup,
            boolean blindMask) {
        Produto prod = lookup.produtos().get(it.getProdutoId());
        List<SeparacaoRateioResponse> rateioDtos = rateios.stream().map(r -> {
            LogisticaAgendamento ag = lookup.agendamentos().get(r.getAgendamentoId());
            Venda v = lookup.vendas().get(r.getVendaId());
            String cliNome = ag != null && lookup.clientes().containsKey(ag.getClienteId())
                    ? lookup.clientes().get(ag.getClienteId())
                    : (v != null && v.getCliente() != null ? lookup.clientes().get(v.getCliente().getIdCliente()) : null);
            return new SeparacaoRateioResponse(
                    r.getIdLogisticaSeparacaoRateio(),
                    r.getAgendamentoId(),
                    r.getAgendamentoItemId(),
                    ag != null ? ag.getCodigoAgendamento() : null,
                    r.getVendaId(),
                    v != null ? v.getNumeroVenda() : null,
                    cliNome,
                    blindMask ? null : r.getQuantidadeRateada(),
                    blindMask ? null : r.getQuantidadeSeparadaRateada(),
                    blindMask ? null : r.getQuantidadeFaltanteRateada(),
                    r.getQuantidadeConferidaRateada());
        }).toList();

        return new SeparacaoItemResponse(
                it.getIdLogisticaSeparacaoItem(),
                it.getLoteId(),
                it.getAgendamentoItemId(),
                it.getProdutoId(),
                prod != null ? prod.getCodigoInterno() : null,
                prod != null ? prod.getCodigoBarras() : null,
                prod != null ? prod.getDescricao() : "Produto #" + it.getProdutoId(),
                it.getUnidadeMedida(),
                it.getDepositoEnderecoId(),
                it.getLocalizacaoCodigo(),
                it.getOrdemPicking(),
                it.getLoteProduto(),
                it.getValidadeProduto(),
                it.getNumeroSerie(),
                it.getCodigoBarrasLido(),
                blindMask ? null : it.getQuantidadeSolicitada(),
                blindMask ? null : it.getQuantidadeSeparada(),
                blindMask ? null : it.getQuantidadeFaltante(),
                it.getQuantidadeConferida(),
                it.isFragil(),
                it.getCuidadosEspeciais(),
                it.getMotivoDivergencia(),
                it.getEncaminhamento(),
                it.getSeparadoPor(),
                it.getSeparadoEm(),
                it.getObservacoes(),
                it.getStatus(),
                rateioDtos);
    }

    private DivergenciaSeparacaoResponse toDivergenciaResponse(
            LogisticaDivergenciaSeparacao d, BatchLookup lookup, boolean blindMask) {
        Produto prod = lookup.produtos().get(d.getProdutoId());
        return new DivergenciaSeparacaoResponse(
                d.getIdLogisticaDivergenciaSeparacao(),
                d.getLoteId(),
                d.getSeparacaoItemId(),
                d.getConferenciaId(),
                d.getProdutoId(),
                prod != null ? prod.getDescricao() : "Produto #" + d.getProdutoId(),
                d.getTipoDivergencia(),
                blindMask ? null : d.getQuantidadeEsperada(),
                d.getQuantidadeEncontrada(),
                blindMask ? null : d.getQuantidadeDiferenca(),
                d.getStatusResolucao(),
                d.getEncaminhamento(),
                d.getMotivo(),
                d.getJustificativaResolucao(),
                d.getCodigoBarrasLido(),
                d.getResolvidoPor(),
                d.getResolvidoEm(),
                d.getCriadoPor(),
                d.getCriadoEm());
    }

    private String resolverCodigoRetirada(
            LogisticaSeparacaoLote lote,
            List<LogisticaSeparacaoItem> itens,
            Map<Long, List<LogisticaSeparacaoRateio>> rateiosPorItem,
            BatchLookup lookup) {
        if (lote.getAgendamentoId() != null && lookup.agendamentos().containsKey(lote.getAgendamentoId())) {
            String cod = lookup.agendamentos().get(lote.getAgendamentoId()).getCodigoRetirada();
            if (cod != null) {
                return cod;
            }
        }
        for (LogisticaSeparacaoItem it : itens) {
            for (LogisticaSeparacaoRateio r : rateiosPorItem.getOrDefault(it.getIdLogisticaSeparacaoItem(), List.of())) {
                LogisticaAgendamento ag = lookup.agendamentos().get(r.getAgendamentoId());
                if (ag != null && ag.getCodigoRetirada() != null) {
                    return ag.getCodigoRetirada();
                }
            }
        }
        return null;
    }

    private BatchLookup carregarLookup(
            List<LogisticaSeparacaoLote> lotes,
            List<LogisticaSeparacaoItem> itens,
            List<LogisticaSeparacaoRateio> rateios,
            List<LogisticaConferencia> confs,
            Long empresaId,
            Long filialId) {
        Set<Long> prodIds = itens.stream().map(LogisticaSeparacaoItem::getProdutoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> userIds = lotes.stream().map(LogisticaSeparacaoLote::getSeparadorUsuarioId).filter(Objects::nonNull).collect(Collectors.toSet());
        confs.stream().map(LogisticaConferencia::getConferenteUsuarioId).filter(Objects::nonNull).forEach(userIds::add);
        Set<Long> agIds = rateios.stream().map(LogisticaSeparacaoRateio::getAgendamentoId).filter(Objects::nonNull).collect(Collectors.toSet());
        lotes.stream().map(LogisticaSeparacaoLote::getAgendamentoId).filter(Objects::nonNull).forEach(agIds::add);
        Set<Long> vendaIds = rateios.stream().map(LogisticaSeparacaoRateio::getVendaId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, Produto> produtos = prodIds.isEmpty() ? Map.of()
                : produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Produto::getIdProduto, p -> p, (a, b) -> a));
        Map<Long, String> usuarios = userIds.isEmpty() ? Map.of()
                : usuarioRepository.findByIdUsuarioInAndEmpresaIdAndFilialId(userIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Usuario::getIdUsuario, Usuario::getNome, (a, b) -> a));
        Map<Long, LogisticaAgendamento> agendamentos = agIds.isEmpty() ? Map.of()
                : agendamentoRepository.findByIdLogisticaAgendamentoInAndEmpresaIdAndFilialId(agIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaAgendamento::getIdLogisticaAgendamento, a -> a, (a, b) -> a));
        Map<Long, Venda> vendas = vendaIds.isEmpty() ? Map.of()
                : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(vendaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Venda::getIdVenda, v -> v, (a, b) -> a));
        Set<Long> cliIds = agendamentos.values().stream().map(LogisticaAgendamento::getClienteId).filter(Objects::nonNull).collect(Collectors.toSet());
        vendas.values().stream()
                .map(v -> v.getCliente() != null ? v.getCliente().getIdCliente() : null)
                .filter(Objects::nonNull).forEach(cliIds::add);
        Map<Long, String> clientes = cliIds.isEmpty() ? Map.of()
                : clienteRepository.findByIdClienteInAndEmpresaIdAndFilialId(cliIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Cliente::getIdCliente, Cliente::getNomeRazao, (a, b) -> a));

        return new BatchLookup(produtos, usuarios, agendamentos, vendas, clientes);
    }

    private record BatchLookup(
            Map<Long, Produto> produtos,
            Map<Long, String> usuarios,
            Map<Long, LogisticaAgendamento> agendamentos,
            Map<Long, Venda> vendas,
            Map<Long, String> clientes) {
    }
}
