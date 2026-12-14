package com.apexgestor.logistica.separacao;

import Model.ModalidadeEntrega;
import Model.Produto;
import Model.ProdutoUnidadeConversao;
import Repository.ProdutoRepository;
import Repository.ProdutoUnidadeConversaoRepository;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.Apex.Apex_Gestordemo.security.SegregationOfDutiesViolationException;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoDtos.*;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ConferenciaService {

    private final LogisticaSeparacaoLoteRepository loteRepository;
    private final LogisticaSeparacaoItemRepository itemRepository;
    private final LogisticaSeparacaoRateioRepository rateioRepository;
    private final LogisticaConferenciaRepository conferenciaRepository;
    private final LogisticaDivergenciaSeparacaoRepository divergenciaRepository;
    private final LogisticaParametroFilialRepository parametroRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final ProdutoRepository produtoRepository;
    private final ProdutoUnidadeConversaoRepository unidadeConversaoRepository;
    private final SeparacaoResponseAssembler assembler;
    private final ComercialTenantSupport tenantSupport;
    private final SeparacaoService separacaoService;

    public ConferenciaService(
            LogisticaSeparacaoLoteRepository loteRepository,
            LogisticaSeparacaoItemRepository itemRepository,
            LogisticaSeparacaoRateioRepository rateioRepository,
            LogisticaConferenciaRepository conferenciaRepository,
            LogisticaDivergenciaSeparacaoRepository divergenciaRepository,
            LogisticaParametroFilialRepository parametroRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            ProdutoRepository produtoRepository,
            ProdutoUnidadeConversaoRepository unidadeConversaoRepository,
            SeparacaoResponseAssembler assembler,
            ComercialTenantSupport tenantSupport) {
        this(loteRepository, itemRepository, rateioRepository, conferenciaRepository, divergenciaRepository,
                parametroRepository, agendamentoRepository, produtoRepository, unidadeConversaoRepository,
                assembler, tenantSupport, null);
    }

    @Autowired
    public ConferenciaService(
            LogisticaSeparacaoLoteRepository loteRepository,
            LogisticaSeparacaoItemRepository itemRepository,
            LogisticaSeparacaoRateioRepository rateioRepository,
            LogisticaConferenciaRepository conferenciaRepository,
            LogisticaDivergenciaSeparacaoRepository divergenciaRepository,
            LogisticaParametroFilialRepository parametroRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            ProdutoRepository produtoRepository,
            ProdutoUnidadeConversaoRepository unidadeConversaoRepository,
            SeparacaoResponseAssembler assembler,
            ComercialTenantSupport tenantSupport,
            SeparacaoService separacaoService) {
        this.loteRepository = loteRepository;
        this.itemRepository = itemRepository;
        this.rateioRepository = rateioRepository;
        this.conferenciaRepository = conferenciaRepository;
        this.divergenciaRepository = divergenciaRepository;
        this.parametroRepository = parametroRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.produtoRepository = produtoRepository;
        this.unidadeConversaoRepository = unidadeConversaoRepository;
        this.assembler = assembler;
        this.tenantSupport = tenantSupport;
        this.separacaoService = separacaoService;
    }

    @Transactional
    public ConferenciaResponse iniciarConferencia(
            Long loteId,
            IniciarConferenciaRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        SeparacaoResponseAssembler.ViewContext viewCtx = viewContext(http, actorUserId);
        LogisticaSeparacaoLote lote = loteRepository
                .findLockedByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(loteId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));

        List<LogisticaSeparacaoItem> itens = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteId, empresaId, filialId);
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(LogisticaParametroFilial::new);

        // Valida SoD ANTES de qualquer replay de idempotencia (LOW-2 & MEDIUM-2)
        validarSod(lote, itens, actorUserId, userLogin, param);

        String idempKey = request != null ? trimToNull(request.idempotencyKey()) : null;
        if (idempKey != null) {
            Optional<LogisticaConferencia> prev = conferenciaRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(idempKey, empresaId, filialId);
            if (prev.isPresent()) {
                LogisticaSeparacaoLote lotePrev = Objects.equals(prev.get().getLoteId(), loteId)
                        ? lote
                        : loteRepository.findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(
                                        prev.get().getLoteId(), empresaId, filialId)
                                .orElseThrow(() -> new EntityNotFoundException("Lote nao encontrado."));
                if (!Objects.equals(lotePrev.getIdLogisticaSeparacaoLote(), loteId)) {
                    List<LogisticaSeparacaoItem> itensPrev = itemRepository
                            .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                                    lotePrev.getIdLogisticaSeparacaoLote(), empresaId, filialId);
                    validarSod(lotePrev, itensPrev, actorUserId, userLogin, param);
                }
                return assembler.montarConferenciaResponse(prev.get(), lotePrev, empresaId, filialId, viewCtx);
            }
        }

        if (lote.getRetiradaEntregueEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lote ja entregue no balcao nao pode iniciar conferencia.");
        }
        if (lote.getStatus() != SeparacaoStatus.AGUARDANDO_CONFERENCIA
                && lote.getStatus() != SeparacaoStatus.SEPARACAO_PARCIAL
                && lote.getStatus() != SeparacaoStatus.EM_SEPARACAO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lote em status " + lote.getStatus() + " nao pode iniciar conferencia.");
        }
        if (lote.getStatus() == SeparacaoStatus.EM_SEPARACAO
                && itens.stream().noneMatch(i -> nvl(i.getQuantidadeSeparada()).signum() > 0)) {
            throw new IllegalStateException("Nenhum item foi separado ainda neste lote.");
        }

        Optional<LogisticaConferencia> ultimaAtiva = conferenciaRepository
                .findFirstByLoteIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmDesc(
                        loteId, empresaId, filialId, ConferenciaStatus.CANCELADA);
        if (ultimaAtiva.isPresent()) {
            if (ultimaAtiva.get().getStatus() == ConferenciaStatus.EM_CONFERENCIA) {
                return assembler.montarConferenciaResponse(ultimaAtiva.get(), lote, empresaId, filialId, viewCtx);
            }
            if (ultimaAtiva.get().getStatus() == ConferenciaStatus.COM_DIVERGENCIA) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Existe conferencia em divergencia aguardando resolucao gerencial.");
            }
        }

        LogisticaConferencia conf = new LogisticaConferencia();
        conf.setEmpresaId(empresaId);
        conf.setFilialId(filialId);
        conf.setLoteId(loteId);
        conf.setConferenteUsuarioId(actorUserId);
        conf.setConferenciaCega(param.isExigirConferenciaCega());
        conf.setStatus(ConferenciaStatus.EM_CONFERENCIA);
        conf.setVolumesEsperados(request != null ? request.volumesEsperados() : null);
        conf.setObservacoes(request != null ? trimToNull(request.observacoes()) : null);
        conf.setIdempotencyKey(idempKey);
        conf.setCriadoPor(userLogin);
        LogisticaConferencia saved = conferenciaRepository.save(conf);

        if (lote.getStatus() == SeparacaoStatus.EM_SEPARACAO) {
            lote.setStatus(SeparacaoStatus.AGUARDANDO_CONFERENCIA);
            loteRepository.save(lote);
        }

        tenantSupport.audit("LOGISTICA_CONFERENCIA_INICIADA", "LogisticaConferencia",
                saved.getIdLogisticaConferencia(), null,
                "loteId=" + loteId + ";cega=" + saved.isConferenciaCega(),
                http, "Inicio de conferencia logistica.");
        return assembler.montarConferenciaResponse(saved, lote, empresaId, filialId, viewCtx);
    }

    @Transactional(readOnly = true)
    public ConferenciaResponse obterConferencia(
            Long conferenciaId, Long empresaId, Long filialId, Long actorUserId, HttpServletRequest http) {
        LogisticaConferencia conf = conferenciaRepository
                .findByIdLogisticaConferenciaAndEmpresaIdAndFilialId(conferenciaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conferencia nao encontrada."));
        LogisticaSeparacaoLote lote = loteRepository
                .findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(conf.getLoteId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));
        return assembler.montarConferenciaResponse(conf, lote, empresaId, filialId, viewContext(http, actorUserId));
    }

    @Transactional(readOnly = true)
    public ConferenciaResponse obterConferenciaPorLote(
            Long loteId, Long empresaId, Long filialId, Long actorUserId, HttpServletRequest http) {
        LogisticaSeparacaoLote lote = loteRepository
                .findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(loteId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));
        LogisticaConferencia conf = conferenciaRepository
                .findFirstByLoteIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmDesc(
                        loteId, empresaId, filialId, ConferenciaStatus.CANCELADA)
                .orElseThrow(() -> new EntityNotFoundException("Nenhuma conferencia ativa encontrada para o lote."));
        return assembler.montarConferenciaResponse(conf, lote, empresaId, filialId, viewContext(http, actorUserId));
    }

    @Transactional
    public ConferenciaResponse registrarConferencia(
            Long conferenciaId,
            RegistrarConferenciaRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        LogisticaConferencia confRef = conferenciaRepository
                .findByIdLogisticaConferenciaAndEmpresaIdAndFilialId(conferenciaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conferencia nao encontrada."));

        // Ordem global deterministica: Lote -> Conferencia
        LogisticaSeparacaoLote lote = loteRepository
                .findLockedByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(confRef.getLoteId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));
        LogisticaConferencia conf = conferenciaRepository
                .findLockedByIdLogisticaConferenciaAndEmpresaIdAndFilialId(conferenciaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conferencia nao encontrada."));

        if (lote.getRetiradaEntregueEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lote ja entregue no balcao nao aceita novos registros de conferencia.");
        }
        if (lote.getStatus() == SeparacaoStatus.CANCELADA
                || lote.getStatus() == SeparacaoStatus.SEPARACAO_CONCLUIDA
                || lote.getStatus() == SeparacaoStatus.AGUARDANDO_ORDEM_ENTREGA) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lote em status " + lote.getStatus() + " nao aceita registros de conferencia.");
        }
        if (conf.getStatus() != ConferenciaStatus.EM_CONFERENCIA) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Conferencia em status " + conf.getStatus() + " nao aceita novos registros.");
        }

        List<LogisticaSeparacaoItem> itensLote = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        lote.getIdLogisticaSeparacaoLote(), empresaId, filialId);
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(LogisticaParametroFilial::new);
        validarSod(lote, itensLote, actorUserId, userLogin, param);

        Map<Long, LogisticaSeparacaoItem> itensPorId = itensLote.stream()
                .collect(Collectors.toMap(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem, i -> i));
        Set<Long> prodIds = itensLote.stream().map(LogisticaSeparacaoItem::getProdutoId).collect(Collectors.toSet());
        Map<Long, Produto> produtosMap = prodIds.isEmpty() ? Map.of()
                : produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Produto::getIdProduto, p -> p, (a, b) -> a));

        boolean houveNovaDivergencia = false;
        Set<Long> itensConferidosNoRequest = new HashSet<>();

        for (RegistrarConferenciaItemRequest reqItem : request.itens()) {
            LogisticaSeparacaoItem alvo = reqItem.separacaoItemId() != null
                    ? itensPorId.get(reqItem.separacaoItemId())
                    : null;

            BigDecimal fatorEmbalagem = BigDecimal.ONE;
            String barcode = trimToNull(reqItem.codigoBarrasLido());

            if (barcode != null) {
                BarcodeResolved resolved = resolverCodigoBarras(barcode, produtosMap, empresaId, filialId);
                if (alvo != null) {
                    if (resolved == null || !Objects.equals(resolved.produtoId(), alvo.getProdutoId())) {
                        houveNovaDivergencia = true;
                        alvo.setStatus(SeparacaoItemStatus.DIVERGENTE);
                        criarDivergencia(
                                empresaId, filialId, lote.getIdLogisticaSeparacaoLote(),
                                alvo.getIdLogisticaSeparacaoItem(), conf.getIdLogisticaConferencia(),
                                alvo.getProdutoId(), "PRODUTO_INCORRETO",
                                nvl(alvo.getQuantidadeSeparada()), reqItem.quantidadeConferida(),
                                nvl(reqItem.quantidadeConferida()).subtract(nvl(alvo.getQuantidadeSeparada())),
                                reqItem.encaminhamento() != null
                                        ? reqItem.encaminhamento() : EncaminhamentoDivergencia.ANALISE_GESTOR,
                                defaultStr(reqItem.motivoDivergencia(),
                                        "Codigo de barras lido (" + barcode + ") nao corresponde ao produto esperado."),
                                barcode, userLogin);
                        continue;
                    }
                    fatorEmbalagem = resolved.fator();
                } else {
                    if (resolved == null || !prodIds.contains(resolved.produtoId())) {
                        LogisticaSeparacaoItem fallbackItem = itensLote.get(0);
                        houveNovaDivergencia = true;
                        fallbackItem.setStatus(SeparacaoItemStatus.DIVERGENTE);
                        criarDivergencia(
                                empresaId, filialId, lote.getIdLogisticaSeparacaoLote(),
                                fallbackItem.getIdLogisticaSeparacaoItem(), conf.getIdLogisticaConferencia(),
                                resolved != null ? resolved.produtoId() : fallbackItem.getProdutoId(),
                                "PRODUTO_INCORRETO",
                                BigDecimal.ZERO, reqItem.quantidadeConferida(), reqItem.quantidadeConferida(),
                                reqItem.encaminhamento() != null
                                        ? reqItem.encaminhamento() : EncaminhamentoDivergencia.ANALISE_GESTOR,
                                defaultStr(reqItem.motivoDivergencia(),
                                        "Produto bipado (" + barcode + ") nao faz parte deste lote."),
                                barcode, userLogin);
                        continue;
                    }
                    fatorEmbalagem = resolved.fator();
                    alvo = itensLote.stream()
                            .filter(i -> Objects.equals(i.getProdutoId(), resolved.produtoId())
                                    && i.getStatus() != SeparacaoItemStatus.CANCELADO)
                            .findFirst()
                            .orElseThrow();
                }
            }

            if (alvo == null) {
                throw new IllegalArgumentException(
                        "Informe separacaoItemId ou codigoBarrasLido valido para conferir o item.");
            }
            if (alvo.getStatus() == SeparacaoItemStatus.CANCELADO) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Item #" + alvo.getIdLogisticaSeparacaoItem() + " cancelado nao pode ser conferido.");
            }

            itensConferidosNoRequest.add(alvo.getIdLogisticaSeparacaoItem());
            BigDecimal qtdConferida = reqItem.quantidadeConferida().multiply(fatorEmbalagem)
                    .setScale(4, RoundingMode.HALF_UP);
            BigDecimal esperada = nvl(alvo.getQuantidadeSeparada()).setScale(4, RoundingMode.HALF_UP);
            boolean danificado = Boolean.TRUE.equals(reqItem.danificado());

            alvo.setQuantidadeConferida(qtdConferida);
            distribuirRateioConferido(alvo, qtdConferida, empresaId, filialId);

            if (danificado || qtdConferida.compareTo(esperada) != 0) {
                houveNovaDivergencia = true;
                alvo.setStatus(SeparacaoItemStatus.DIVERGENTE);
                String tipo = danificado ? "AVARIA" : "QUANTIDADE_DIVERGENTE";
                BigDecimal dif = qtdConferida.subtract(esperada).setScale(4, RoundingMode.HALF_UP);
                criarDivergencia(
                        empresaId, filialId, lote.getIdLogisticaSeparacaoLote(),
                        alvo.getIdLogisticaSeparacaoItem(), conf.getIdLogisticaConferencia(),
                        alvo.getProdutoId(), tipo, esperada, qtdConferida, dif,
                        reqItem.encaminhamento() != null
                                ? reqItem.encaminhamento() : EncaminhamentoDivergencia.ANALISE_GESTOR,
                        defaultStr(reqItem.motivoDivergencia(),
                                danificado ? "Item identificado com avaria na conferencia."
                                        : "Divergencia entre quantidade separada e conferida."),
                        barcode, userLogin);
            } else {
                alvo.setStatus(nvl(alvo.getQuantidadeFaltante()).signum() > 0
                        ? SeparacaoItemStatus.PARCIAL : SeparacaoItemStatus.CONFERIDO);
            }
        }
        itemRepository.saveAll(itensLote);

        if (request.volumesConferidos() != null) {
            conf.setVolumesConferidos(request.volumesConferidos());
            if (conf.getVolumesEsperados() != null
                    && !Objects.equals(conf.getVolumesEsperados(), request.volumesConferidos())) {
                houveNovaDivergencia = true;
                LogisticaSeparacaoItem ref = itensLote.get(0);
                criarDivergencia(
                        empresaId, filialId, lote.getIdLogisticaSeparacaoLote(),
                        ref.getIdLogisticaSeparacaoItem(), conf.getIdLogisticaConferencia(),
                        ref.getProdutoId(), "VOLUME_DIVERGENTE",
                        BigDecimal.valueOf(conf.getVolumesEsperados()),
                        BigDecimal.valueOf(request.volumesConferidos()),
                        BigDecimal.valueOf(request.volumesConferidos() - conf.getVolumesEsperados()),
                        EncaminhamentoDivergencia.ANALISE_GESTOR,
                        "Quantidade de volumes conferidos diverge do esperado.",
                        null, userLogin);
            }
        }
        if (trimToNull(request.observacoes()) != null) {
            conf.setObservacoes(request.observacoes().trim());
        }
        if (actorUserId != null && conf.getConferenteUsuarioId() == null) {
            conf.setConferenteUsuarioId(actorUserId);
        }

        long divsAbertas = divergenciaRepository
                .findByLoteIdAndEmpresaIdAndFilialIdAndStatusResolucao(
                        lote.getIdLogisticaSeparacaoLote(), empresaId, filialId, DivergenciaResolucaoStatus.PENDENTE)
                .size();
        if (houveNovaDivergencia || divsAbertas > 0) {
            conf.setStatus(ConferenciaStatus.COM_DIVERGENCIA);
            lote.setStatus(SeparacaoStatus.COM_DIVERGENCIA);
        } else {
            // HIGH-1: exige que TODOS os itens nao CANCELADO tenham sido conferidos antes de concluir o lote
            boolean faltamItensConferir = itensLote.stream()
                    .filter(i -> i.getStatus() != SeparacaoItemStatus.CANCELADO)
                    .anyMatch(i -> !itensConferidosNoRequest.contains(i.getIdLogisticaSeparacaoItem())
                            && (i.getStatus() != SeparacaoItemStatus.CONFERIDO || i.getQuantidadeConferida() == null));
            if (faltamItensConferir) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Todos os itens ativos do lote devem ser conferidos antes de concluir a conferencia.");
            }
            concluirConferenciaELote(conf, lote, empresaId, filialId);
        }

        conferenciaRepository.save(conf);
        loteRepository.save(lote);

        tenantSupport.audit("LOGISTICA_CONFERENCIA_REGISTRADA", "LogisticaConferencia",
                conf.getIdLogisticaConferencia(), null,
                "status=" + conf.getStatus() + ";loteStatus=" + lote.getStatus(),
                http, "Registro de conferencia fisica.");
        return assembler.montarConferenciaResponse(conf, lote, empresaId, filialId, viewContext(http, actorUserId));
    }

    @Transactional
    public DivergenciaSeparacaoResponse aprovarDivergencia(
            Long divergenciaId,
            AprovarDivergenciaRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        LogisticaDivergenciaSeparacao ref = divergenciaRepository
                .findByIdLogisticaDivergenciaSeparacaoAndEmpresaIdAndFilialId(divergenciaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Divergencia de separacao nao encontrada."));

        EncaminhamentoDivergencia enc = request.encaminhamento() != null
                ? request.encaminhamento() : ref.getEncaminhamento();

        // Ordem global deterministica: para CANCELAMENTO_AUTORIZADO trava Venda -> Agendamento -> Lote -> Divergencia -> Conferencia
        SeparacaoService.CancelamentoLocks cancelLocks = null;
        LogisticaSeparacaoLote lote;
        if (enc == EncaminhamentoDivergencia.CANCELAMENTO_AUTORIZADO && separacaoService != null) {
            cancelLocks = separacaoService.adquirirLocksCancelamentoEmOrdemGlobal(
                    ref.getLoteId(), true, empresaId, filialId);
            lote = cancelLocks.lote();
        } else {
            lote = loteRepository
                    .findLockedByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(ref.getLoteId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));
        }

        LogisticaDivergenciaSeparacao div = divergenciaRepository
                .findLockedByIdLogisticaDivergenciaSeparacaoAndEmpresaIdAndFilialId(divergenciaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Divergencia de separacao nao encontrada."));

        if (div.getStatusResolucao() != DivergenciaResolucaoStatus.PENDENTE) {
            throw new IllegalStateException("Divergencia ja resolvida com status " + div.getStatusResolucao() + ".");
        }

        LogisticaConferencia conf = div.getConferenciaId() != null
                ? conferenciaRepository.findLockedByIdLogisticaConferenciaAndEmpresaIdAndFilialId(
                        div.getConferenciaId(), empresaId, filialId).orElse(null)
                : null;

        // MEDIUM-2 SoD: aprovador nao pode ser o mesmo usuario que executou a conferencia
        if (conf != null
                && conf.getConferenteUsuarioId() != null
                && actorUserId != null
                && Objects.equals(conf.getConferenteUsuarioId(), actorUserId)) {
            throw new SegregationOfDutiesViolationException(
                    "LOGISTICA_APROVACAO_DIVERGENCIA",
                    "Segregacao de funcoes: o aprovador da divergencia nao pode ser o mesmo usuario que executou a conferencia.");
        }

        div.setStatusResolucao(DivergenciaResolucaoStatus.APROVADA);
        div.setEncaminhamento(enc);
        div.setJustificativaResolucao(request.justificativa().trim());
        div.setResolvidoPor(userLogin);
        div.setResolvidoEm(LocalDateTime.now());
        LogisticaDivergenciaSeparacao savedDiv = divergenciaRepository.save(div);

        // Atualiza item associado se estava DIVERGENTE
        itemRepository.findLockedByIdLogisticaSeparacaoItemAndLoteIdAndEmpresaIdAndFilialId(
                        div.getSeparacaoItemId(), lote.getIdLogisticaSeparacaoLote(), empresaId, filialId)
                .ifPresent(item -> {
                    if (item.getStatus() == SeparacaoItemStatus.DIVERGENTE) {
                        item.setStatus(nvl(item.getQuantidadeFaltante()).signum() > 0
                                ? SeparacaoItemStatus.PARCIAL : SeparacaoItemStatus.CONFERIDO);
                        itemRepository.save(item);
                    }
                });

        long restantes = divergenciaRepository
                .findByLoteIdAndEmpresaIdAndFilialIdAndStatusResolucao(
                        lote.getIdLogisticaSeparacaoLote(), empresaId, filialId, DivergenciaResolucaoStatus.PENDENTE)
                .size();
        if (restantes == 0) {
            if (enc == EncaminhamentoDivergencia.NOVA_SEPARACAO) {
                lote.setStatus(SeparacaoStatus.SEPARACAO_PARCIAL);
                if (conf != null && conf.getStatus() == ConferenciaStatus.COM_DIVERGENCIA) {
                    conf.setStatus(ConferenciaStatus.CONCLUIDA);
                    conf.setConcluidoEm(LocalDateTime.now());
                    conferenciaRepository.save(conf);
                }
                loteRepository.save(lote);
            } else if (enc == EncaminhamentoDivergencia.CANCELAMENTO_AUTORIZADO) {
                String motivoCancel = "Cancelamento autorizado via divergencia #" + divergenciaId
                        + ": " + request.justificativa().trim();
                if (cancelLocks != null && separacaoService != null) {
                    boolean cancelarAg = cancelLocks.agendamentosLocked().size() == 1;
                    separacaoService.executarCancelamentoPosLocks(
                            cancelLocks, motivoCancel, cancelarAg, empresaId, filialId, userLogin, http);
                } else {
                    lote.setStatus(SeparacaoStatus.CANCELADA);
                    lote.setCanceladoEm(LocalDateTime.now());
                    lote.setMotivoCancelamento(motivoCancel);
                    if (conf != null) {
                        conf.setStatus(ConferenciaStatus.CANCELADA);
                        conferenciaRepository.save(conf);
                    }
                    loteRepository.save(lote);
                }
            } else {
                if (conf == null) {
                    conf = new LogisticaConferencia();
                }
                concluirConferenciaELote(conf, lote, empresaId, filialId);
                if (conf.getIdLogisticaConferencia() != null) {
                    conferenciaRepository.save(conf);
                }
                loteRepository.save(lote);
            }
        }

        tenantSupport.audit("LOGISTICA_DIVERGENCIA_APROVADA", "LogisticaDivergenciaSeparacao", divergenciaId,
                "PENDENTE", "APROVADA;encaminhamento=" + enc + ";justificativa=" + request.justificativa().trim(),
                http, "Aprovacao de divergencia na separacao/conferencia.");

        Produto prod = produtoRepository.findFirstByIdProdutoAndEmpresaIdAndFilialId(
                savedDiv.getProdutoId(), empresaId, filialId).orElse(null);
        return new DivergenciaSeparacaoResponse(
                savedDiv.getIdLogisticaDivergenciaSeparacao(),
                savedDiv.getLoteId(),
                savedDiv.getSeparacaoItemId(),
                savedDiv.getConferenciaId(),
                savedDiv.getProdutoId(),
                prod != null ? prod.getDescricao() : "Produto #" + savedDiv.getProdutoId(),
                savedDiv.getTipoDivergencia(),
                savedDiv.getQuantidadeEsperada(),
                savedDiv.getQuantidadeEncontrada(),
                savedDiv.getQuantidadeDiferenca(),
                savedDiv.getStatusResolucao(),
                savedDiv.getEncaminhamento(),
                savedDiv.getMotivo(),
                savedDiv.getJustificativaResolucao(),
                savedDiv.getCodigoBarrasLido(),
                savedDiv.getResolvidoPor(),
                savedDiv.getResolvidoEm(),
                savedDiv.getCriadoPor(),
                savedDiv.getCriadoEm());
    }

    private void concluirConferenciaELote(
            LogisticaConferencia conf, LogisticaSeparacaoLote lote, Long empresaId, Long filialId) {
        conf.setStatus(ConferenciaStatus.CONCLUIDA);
        conf.setConcluidoEm(LocalDateTime.now());

        boolean retiradaExp = "RETIRADA_EXPEDICAO".equalsIgnoreCase(lote.getModalidadeCanal());
        lote.setStatus(retiradaExp ? SeparacaoStatus.SEPARACAO_CONCLUIDA : SeparacaoStatus.AGUARDANDO_ORDEM_ENTREGA);
        if (lote.getConcluidoEm() == null) {
            lote.setConcluidoEm(LocalDateTime.now());
        }

        if (retiradaExp) {
            Set<Long> agIds = new TreeSet<>();
            if (lote.getAgendamentoId() != null) agIds.add(lote.getAgendamentoId());
            List<LogisticaSeparacaoItem> itens = itemRepository
                    .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                            lote.getIdLogisticaSeparacaoLote(), empresaId, filialId);
            List<Long> itemIds = itens.stream().map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
            if (!itemIds.isEmpty()) {
                rateioRepository.findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                                itemIds, empresaId, filialId)
                        .stream().map(LogisticaSeparacaoRateio::getAgendamentoId).filter(Objects::nonNull).forEach(agIds::add);
            }
            if (!agIds.isEmpty()) {
                List<LogisticaAgendamento> ags = agendamentoRepository
                        .findByIdLogisticaAgendamentoInAndEmpresaIdAndFilialId(agIds, empresaId, filialId);
                for (LogisticaAgendamento ag : ags) {
                    if (ag.getModalidade() == ModalidadeEntrega.RETIRADA_EXPEDICAO
                            && ag.getStatus() != AgendamentoStatus.CANCELADO
                            && ag.getStatus() != AgendamentoStatus.CONCLUIDO) {
                        ag.setStatus(AgendamentoStatus.PRONTO_RETIRADA);
                    }
                }
                agendamentoRepository.saveAll(ags);
            }
        }
    }

    private void distribuirRateioConferido(
            LogisticaSeparacaoItem item, BigDecimal totalConferido, Long empresaId, Long filialId) {
        List<LogisticaSeparacaoRateio> rateios = rateioRepository
                .findBySeparacaoItemIdAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                        item.getIdLogisticaSeparacaoItem(), empresaId, filialId);
        // Passada 1: respeita estritamente a quantidadeSeparadaRateada (nao usa quantidadeRateada quando separada == 0)
        BigDecimal restante = nvl(totalConferido).setScale(4, RoundingMode.HALF_UP);
        for (LogisticaSeparacaoRateio r : rateios) {
            BigDecimal baseSeparada = nvl(r.getQuantidadeSeparadaRateada()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal conf = baseSeparada.min(restante).setScale(4, RoundingMode.HALF_UP);
            r.setQuantidadeConferidaRateada(conf);
            restante = restante.subtract(conf).max(BigDecimal.ZERO);
        }
        // Passada 2 (apenas se conferente encontrou excedente acima do separado): aloca ate quantidadeRateada
        if (restante.signum() > 0) {
            for (LogisticaSeparacaoRateio r : rateios) {
                BigDecimal jaConf = nvl(r.getQuantidadeConferidaRateada()).setScale(4, RoundingMode.HALF_UP);
                BigDecimal capacidadeExtra = nvl(r.getQuantidadeRateada()).subtract(jaConf).max(BigDecimal.ZERO);
                BigDecimal extra = capacidadeExtra.min(restante).setScale(4, RoundingMode.HALF_UP);
                if (extra.signum() > 0) {
                    r.setQuantidadeConferidaRateada(jaConf.add(extra).setScale(4, RoundingMode.HALF_UP));
                    restante = restante.subtract(extra).max(BigDecimal.ZERO);
                }
            }
        }
        rateioRepository.saveAll(rateios);
    }

    private BarcodeResolved resolverCodigoBarras(
            String barcode, Map<Long, Produto> produtosLote, Long empresaId, Long filialId) {
        for (Produto p : produtosLote.values()) {
            if (barcode.equalsIgnoreCase(trimToNull(p.getCodigoBarras()))
                    || barcode.equalsIgnoreCase(trimToNull(p.getCodigoInterno()))) {
                return new BarcodeResolved(p.getIdProduto(), BigDecimal.ONE);
            }
        }
        Optional<ProdutoUnidadeConversao> convOpt = unidadeConversaoRepository
                .findFirstByEmpresaIdAndFilialIdAndCodigoBarrasEmbalagemAndAtivoTrue(empresaId, filialId, barcode);
        if (convOpt.isPresent()) {
            return new BarcodeResolved(convOpt.get().getProduto().getIdProduto(), convOpt.get().getFatorConversao());
        }
        Produto outside = produtoRepository.findByCodigoBarrasAndEmpresaIdAndFilialId(barcode, empresaId, filialId)
                .orElse(null);
        return outside != null ? new BarcodeResolved(outside.getIdProduto(), BigDecimal.ONE) : null;
    }

    private void criarDivergencia(
            Long empresaId,
            Long filialId,
            Long loteId,
            Long itemId,
            Long conferenciaId,
            Long produtoId,
            String tipo,
            BigDecimal esperada,
            BigDecimal encontrada,
            BigDecimal diferenca,
            EncaminhamentoDivergencia encaminhamento,
            String motivo,
            String barcode,
            String userLogin) {
        LogisticaDivergenciaSeparacao div = new LogisticaDivergenciaSeparacao();
        div.setEmpresaId(empresaId);
        div.setFilialId(filialId);
        div.setLoteId(loteId);
        div.setSeparacaoItemId(itemId);
        div.setConferenciaId(conferenciaId);
        div.setProdutoId(produtoId);
        div.setTipoDivergencia(tipo);
        div.setQuantidadeEsperada(nvl(esperada).setScale(4, RoundingMode.HALF_UP));
        div.setQuantidadeEncontrada(nvl(encontrada).setScale(4, RoundingMode.HALF_UP));
        div.setQuantidadeDiferenca(nvl(diferenca).setScale(4, RoundingMode.HALF_UP));
        div.setStatusResolucao(DivergenciaResolucaoStatus.PENDENTE);
        div.setEncaminhamento(encaminhamento);
        div.setMotivo(motivo);
        div.setCodigoBarrasLido(barcode);
        div.setCriadoPor(userLogin);
        divergenciaRepository.save(div);
    }

    private void validarSod(
            LogisticaSeparacaoLote lote,
            List<LogisticaSeparacaoItem> itens,
            Long actorUserId,
            String userLogin,
            LogisticaParametroFilial param) {
        if (!param.isExigirSodSeparacaoConferencia()) {
            return;
        }
        boolean mesmoSeparadorLote = lote.getSeparadorUsuarioId() != null
                && actorUserId != null
                && Objects.equals(lote.getSeparadorUsuarioId(), actorUserId);
        boolean mesmoSeparadorItem = userLogin != null && !userLogin.isBlank() && itens != null
                && itens.stream()
                        .map(LogisticaSeparacaoItem::getSeparadoPor)
                        .filter(Objects::nonNull)
                        .anyMatch(sep -> sep.equalsIgnoreCase(userLogin.trim()));
        if (mesmoSeparadorLote || mesmoSeparadorItem) {
            throw new SegregationOfDutiesViolationException(
                    "LOGISTICA_CONFERENCIA",
                    "Segregacao de funcoes: o conferente nao pode ser o mesmo usuario que separou o lote.");
        }
    }

    private SeparacaoResponseAssembler.ViewContext viewContext(HttpServletRequest http, Long actorUserId) {
        return new SeparacaoResponseAssembler.ViewContext(
                tenantSupport.can(http, ApexPermission.CONFERENCE_APPROVE_DIVERGENCE),
                tenantSupport.can(http, ApexPermission.PICKING_EXECUTE),
                tenantSupport.can(http, ApexPermission.LOADING_CONFIRM),
                actorUserId);
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private String defaultStr(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s.trim();
    }

    private record BarcodeResolved(Long produtoId, BigDecimal fator) {
    }
}
