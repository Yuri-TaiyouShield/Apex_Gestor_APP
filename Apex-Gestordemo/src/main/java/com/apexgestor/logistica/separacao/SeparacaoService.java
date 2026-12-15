package com.apexgestor.logistica.separacao;

import Model.Cliente;
import Model.ModalidadeEntrega;
import Model.Produto;
import Model.ProdutoUnidadeConversao;
import Model.ProdutoVenda;
import Model.Venda;
import Model.VendaStatus;
import Repository.ClienteRepository;
import Repository.ProdutoRepository;
import Repository.ProdutoUnidadeConversaoRepository;
import Repository.ProdutoVendaRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.estoque.UnidadeMedidaConversaoService;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItem;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItemRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaDepositoEndereco;
import com.apexgestor.logistica.cadastro.LogisticaDepositoEnderecoRepository;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.custodia.CustodiaLogisticaService;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoDtos.*;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SeparacaoService {

    private static final Set<AgendamentoStatus> STATUS_AGENDAMENTO_ELEGIVEIS = Set.of(
            AgendamentoStatus.AGENDADO,
            AgendamentoStatus.REAGENDADO,
            AgendamentoStatus.PRONTO_RETIRADA,
            AgendamentoStatus.EM_SEPARACAO);

    private final LogisticaSeparacaoLoteRepository loteRepository;
    private final LogisticaSeparacaoItemRepository itemRepository;
    private final LogisticaSeparacaoRateioRepository rateioRepository;
    private final LogisticaConferenciaRepository conferenciaRepository;
    private final LogisticaDivergenciaSeparacaoRepository divergenciaRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaAgendamentoItemRepository agendamentoItemRepository;
    private final LogisticaDepositoEnderecoRepository depositoEnderecoRepository;
    private final LogisticaParametroFilialRepository parametroRepository;
    private final ProdutoRepository produtoRepository;
    private final ProdutoUnidadeConversaoRepository unidadeConversaoRepository;
    private final UnidadeMedidaConversaoService unidadeMedidaConversaoService;
    private final VendaRepository vendaRepository;
    private final ProdutoVendaRepository produtoVendaRepository;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final CustodiaLogisticaService custodiaService;
    private final SeparacaoResponseAssembler assembler;
    private final ComercialTenantSupport tenantSupport;

    public SeparacaoService(
            LogisticaSeparacaoLoteRepository loteRepository,
            LogisticaSeparacaoItemRepository itemRepository,
            LogisticaSeparacaoRateioRepository rateioRepository,
            LogisticaConferenciaRepository conferenciaRepository,
            LogisticaDivergenciaSeparacaoRepository divergenciaRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaAgendamentoItemRepository agendamentoItemRepository,
            LogisticaDepositoEnderecoRepository depositoEnderecoRepository,
            LogisticaParametroFilialRepository parametroRepository,
            ProdutoRepository produtoRepository,
            ProdutoUnidadeConversaoRepository unidadeConversaoRepository,
            UnidadeMedidaConversaoService unidadeMedidaConversaoService,
            VendaRepository vendaRepository,
            ProdutoVendaRepository produtoVendaRepository,
            ClienteRepository clienteRepository,
            UsuarioRepository usuarioRepository,
            CustodiaLogisticaService custodiaService,
            SeparacaoResponseAssembler assembler,
            ComercialTenantSupport tenantSupport) {
        this.loteRepository = loteRepository;
        this.itemRepository = itemRepository;
        this.rateioRepository = rateioRepository;
        this.conferenciaRepository = conferenciaRepository;
        this.divergenciaRepository = divergenciaRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.agendamentoItemRepository = agendamentoItemRepository;
        this.depositoEnderecoRepository = depositoEnderecoRepository;
        this.parametroRepository = parametroRepository;
        this.produtoRepository = produtoRepository;
        this.unidadeConversaoRepository = unidadeConversaoRepository;
        this.unidadeMedidaConversaoService = unidadeMedidaConversaoService;
        this.vendaRepository = vendaRepository;
        this.produtoVendaRepository = produtoVendaRepository;
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.custodiaService = custodiaService;
        this.assembler = assembler;
        this.tenantSupport = tenantSupport;
    }

    @Transactional(readOnly = true)
    public List<SeparacaoFilaResumoResponse> listarFilas(Long empresaId, Long filialId) {
        List<SeparacaoFilaResumoResponse> res = new ArrayList<>();
        for (SeparacaoStatus st : SeparacaoStatus.values()) {
            long total = loteRepository.countByEmpresaIdAndFilialIdAndStatus(empresaId, filialId, st);
            long expressas = total == 0L ? 0L
                    : loteRepository.countByEmpresaIdAndFilialIdAndStatusAndModalidadeCanal(
                            empresaId, filialId, st, "RETIRADA_EXPEDICAO");
            long domicilio = total == 0L ? 0L
                    : loteRepository.countByEmpresaIdAndFilialIdAndStatusAndModalidadeCanal(
                            empresaId, filialId, st, "ENTREGA_DOMICILIO");
            res.add(new SeparacaoFilaResumoResponse(st, total, expressas, domicilio));
        }
        return res;
    }

    @Transactional(readOnly = true)
    public PageResponse<SeparacaoLoteResponse> listar(
            SeparacaoStatus status,
            String modalidadeCanal,
            TipoLoteSeparacao tipoLote,
            Long separadorId,
            Integer prioridade,
            Long vendaId,
            String numeroPedido,
            Long clienteId,
            String clienteNome,
            Long produtoId,
            String codigoBarras,
            LocalDate dataVendaInicio,
            LocalDate dataVendaFim,
            LocalDate dataEntregaInicio,
            LocalDate dataEntregaFim,
            String localizacao,
            String q,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            HttpServletRequest http,
            Pageable pageable) {
        String canalNorm = trimToNull(modalidadeCanal) != null
                ? modalidadeCanal.trim().toUpperCase(Locale.ROOT) : null;
        Specification<LogisticaSeparacaoLote> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                status != null ? (root, query, cb) -> cb.equal(root.get("status"), status) : null,
                canalNorm != null ? (root, query, cb) -> cb.equal(root.get("modalidadeCanal"), canalNorm) : null,
                tipoLote != null ? (root, query, cb) -> cb.equal(root.get("tipoLote"), tipoLote) : null,
                separadorId != null ? (root, query, cb) -> cb.equal(root.get("separadorUsuarioId"), separadorId) : null,
                prioridade != null ? (root, query, cb) -> cb.equal(root.get("prioridade"), prioridade) : null,
                specFiltroItens(produtoId, codigoBarras, localizacao, empresaId, filialId),
                specFiltroPedidos(vendaId, numeroPedido, clienteId, clienteNome,
                        dataVendaInicio, dataVendaFim, dataEntregaInicio, dataEntregaFim, empresaId, filialId),
                TenantSpecificationUtils.textSearch(q, "codigoLote", "observacoes", "retiradaRecebedorNome"));

        Page<LogisticaSeparacaoLote> page = loteRepository.findAll(spec, pageable);
        Map<Long, SeparacaoLoteResponse> respMap = assembler.toLoteResponses(
                page.getContent(), empresaId, filialId, viewContext(http, actorUserId));
        return PageResponse.from(page, l -> respMap.get(l.getIdLogisticaSeparacaoLote()));
    }

    @Transactional(readOnly = true)
    public SeparacaoLoteResponse obter(Long id, Long empresaId, Long filialId, Long actorUserId, HttpServletRequest http) {
        LogisticaSeparacaoLote lote = loteRepository
                .findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));
        return assembler.toLoteResponse(lote, empresaId, filialId, viewContext(http, actorUserId));
    }

    @Transactional
    public SeparacaoLoteResponse criarLote(
            CriarSeparacaoRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        SeparacaoResponseAssembler.ViewContext viewCtx = viewContext(http, actorUserId);
        String idempKey = trimToNull(request.idempotencyKey());
        if (idempKey != null) {
            Optional<LogisticaSeparacaoLote> existente = loteRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(idempKey, empresaId, filialId);
            if (existente.isPresent()) {
                return assembler.toLoteResponse(existente.get(), empresaId, filialId, viewCtx);
            }
        }

        if (request.separadorUsuarioId() != null) {
            if (actorUserId != null && !Objects.equals(request.separadorUsuarioId(), actorUserId)
                    && !podeReatribuirSeparador(http)) {
                throw new AccessDeniedException(
                        "Apenas gestores podem atribuir o lote de separacao a outro usuario.");
            }
            usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(request.separadorUsuarioId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Separador #" + request.separadorUsuarioId() + " nao encontrado no escopo da empresa/filial."));
        }

        // Lock deterministico em ordem crescente de agendamentoId evita picking concorrente duplicado (Cenario 8)
        List<Long> agIdsOrdenados = new ArrayList<>(new TreeSet<>(request.agendamentoIds()));
        List<LogisticaAgendamento> agendamentos = new ArrayList<>(agIdsOrdenados.size());
        Set<ModalidadeEntrega> modalidadesEnvolvidas = new HashSet<>();
        for (Long agId : agIdsOrdenados) {
            LogisticaAgendamento ag = agendamentoRepository
                    .findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Agendamento #" + agId + " nao encontrado no escopo da empresa/filial."));
            if (!STATUS_AGENDAMENTO_ELEGIVEIS.contains(ag.getStatus())
                    || ag.getModalidade() == ModalidadeEntrega.RETIRADA_IMEDIATA) {
                throw new IllegalStateException(
                        "Agendamento #" + agId + " (" + ag.getModalidade() + "/" + ag.getStatus()
                                + ") nao e elegivel para separacao.");
            }
            agendamentos.add(ag);
            modalidadesEnvolvidas.add(ag.getModalidade());
        }

        // Re-check de idempotencia apos adquirir locks deterministicos (evita 409 em chamadas concorrentes com mesma chave)
        if (idempKey != null) {
            Optional<LogisticaSeparacaoLote> existentePosLock = loteRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(idempKey, empresaId, filialId);
            if (existentePosLock.isPresent()) {
                return assembler.toLoteResponse(existentePosLock.get(), empresaId, filialId, viewCtx);
            }
        }

        List<LogisticaAgendamentoItem> agItens = agendamentoItemRepository
                .findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                        agIdsOrdenados, empresaId, filialId);
        if (agItens.isEmpty()) {
            throw new IllegalArgumentException("Agendamentos selecionados nao possuem itens para separacao.");
        }

        // Calcula saldo ja alocado em lotes nao cancelados (liberando saldo faltante de itens PARCIAL para nova separacao)
        Map<Long, BigDecimal> comprometidoPorAgItem = calcularComprometidoPorAgendamentoItem(
                agIdsOrdenados, empresaId, filialId);

        List<AlocacaoAgItem> alocacoes = new ArrayList<>();
        for (LogisticaAgendamentoItem ai : agItens) {
            BigDecimal solicitado = nvl(ai.getQuantidadeSolicitada()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal jaAlocado = nvl(comprometidoPorAgItem.get(ai.getIdLogisticaAgendamentoItem()));
            BigDecimal disponivel = solicitado.subtract(jaAlocado).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            if (disponivel.signum() > 0) {
                alocacoes.add(new AlocacaoAgItem(ai, disponivel));
            }
        }
        if (alocacoes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Agendamentos selecionados ja estao totalmente alocados em lotes de separacao ativos.");
        }

        Set<Long> prodIds = alocacoes.stream().map(a -> a.item().getProdutoId()).collect(Collectors.toSet());
        Map<Long, Produto> produtosMap = produtoRepository
                .findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)
                .stream().collect(Collectors.toMap(Produto::getIdProduto, p -> p, (a, b) -> a));

        Map<String, LogisticaDepositoEndereco> enderecosPorCodigo = depositoEnderecoRepository
                .findByEmpresaIdAndFilialIdAndAtivoTrueOrderByOrdemPickingAscCodigoAsc(empresaId, filialId)
                .stream().collect(Collectors.toMap(
                        e -> e.getCodigo().toUpperCase(Locale.ROOT), e -> e, (a, b) -> a));

        TipoLoteSeparacao tipoLote = request.tipoLote() != null
                ? request.tipoLote()
                : (agIdsOrdenados.size() > 1 ? TipoLoteSeparacao.AGRUPADA : TipoLoteSeparacao.INDIVIDUAL);
        String canal = modalidadesEnvolvidas.size() == 1
                ? modalidadesEnvolvidas.iterator().next().name()
                : "MISTO";
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(LogisticaParametroFilial::new);

        LogisticaSeparacaoLote lote = new LogisticaSeparacaoLote();
        lote.setEmpresaId(empresaId);
        lote.setFilialId(filialId);
        lote.setCodigoLote(gerarCodigoLote(tipoLote));
        lote.setTipoLote(tipoLote);
        lote.setModalidadeCanal(canal);
        lote.setAgendamentoId(agIdsOrdenados.size() == 1 ? agIdsOrdenados.get(0) : null);
        lote.setSeparadorUsuarioId(request.separadorUsuarioId());
        lote.setStatus(Boolean.TRUE.equals(request.aguardarLiberacao())
                ? SeparacaoStatus.AGUARDANDO_LIBERACAO
                : SeparacaoStatus.AGUARDANDO_SEPARACAO);
        lote.setPrioridade(request.prioridade() != null ? request.prioridade() : 100);
        lote.setSlaLimiteEm(LocalDateTime.now().plusMinutes(Math.max(5, param.getSlaSeparacaoMinutos())));
        lote.setObservacoes(trimToNull(request.observacoes()));
        lote.setIdempotencyKey(idempKey);
        lote.setCriadoPor(userLogin);
        LogisticaSeparacaoLote savedLote = loteRepository.save(lote);

        // Consolida por SKU quando AGRUPADA ou POR_LOCALIZACAO; individual caso contrario
        boolean consolidar = tipoLote == TipoLoteSeparacao.AGRUPADA || tipoLote == TipoLoteSeparacao.POR_LOCALIZACAO;
        Map<String, List<AlocacaoAgItem>> grupos = new LinkedHashMap<>();
        for (AlocacaoAgItem al : alocacoes) {
            String key = consolidar
                    ? al.item().getProdutoId() + "|" + defaultStr(al.item().getUnidadeMedida(), "UN")
                    : "AG-" + al.item().getIdLogisticaAgendamentoItem();
            grupos.computeIfAbsent(key, k -> new ArrayList<>()).add(al);
        }

        List<ItemComRateioDraft> drafts = new ArrayList<>();
        for (List<AlocacaoAgItem> grp : grupos.values()) {
            LogisticaAgendamentoItem refItem = grp.get(0).item();
            Produto prod = produtosMap.get(refItem.getProdutoId());
            if (prod == null) {
                throw new IllegalArgumentException("Produto #" + refItem.getProdutoId() + " nao encontrado.");
            }
            String locProd = trimToNull(prod.getLocalizacao());
            LogisticaDepositoEndereco depEnd = locProd != null
                    ? enderecosPorCodigo.get(locProd.toUpperCase(Locale.ROOT))
                    : null;
            int ordem = depEnd != null ? depEnd.getOrdemPicking() : 100;
            String locCodigo = depEnd != null ? depEnd.getCodigo() : locProd;

            BigDecimal qtdTotal = grp.stream().map(AlocacaoAgItem::quantidade)
                    .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);

            LogisticaSeparacaoItem sepItem = new LogisticaSeparacaoItem();
            sepItem.setLoteId(savedLote.getIdLogisticaSeparacaoLote());
            sepItem.setEmpresaId(empresaId);
            sepItem.setFilialId(filialId);
            sepItem.setAgendamentoItemId(grp.size() == 1 ? refItem.getIdLogisticaAgendamentoItem() : null);
            sepItem.setProdutoId(prod.getIdProduto());
            sepItem.setUnidadeMedida(defaultStr(refItem.getUnidadeMedida(), "UN"));
            sepItem.setDepositoEnderecoId(depEnd != null ? depEnd.getIdLogisticaDepositoEndereco() : null);
            sepItem.setLocalizacaoCodigo(locCodigo);
            sepItem.setOrdemPicking(ordem);
            sepItem.setQuantidadeSolicitada(qtdTotal);
            sepItem.setFragil(prod.isFragil());
            sepItem.setCuidadosEspeciais(trimToNull(prod.getCuidadosEspeciais()));
            sepItem.setStatus(SeparacaoItemStatus.PENDENTE);
            drafts.add(new ItemComRateioDraft(sepItem, grp));
        }

        // Ordena por ordemPicking -> localizacaoCodigo -> produtoId (fundamental para POR_LOCALIZACAO e PDF)
        drafts.sort(Comparator
                .comparingInt((ItemComRateioDraft d) -> d.item().getOrdemPicking())
                .thenComparing(d -> d.item().getLocalizacaoCodigo() != null ? d.item().getLocalizacaoCodigo() : "ZZZ")
                .thenComparingLong(d -> d.item().getProdutoId()));

        List<LogisticaSeparacaoItem> savedItems = itemRepository.saveAll(
                drafts.stream().map(ItemComRateioDraft::item).toList());
        List<LogisticaSeparacaoRateio> rateios = new ArrayList<>();
        for (int i = 0; i < drafts.size(); i++) {
            LogisticaSeparacaoItem savedItem = savedItems.get(i);
            for (AlocacaoAgItem al : drafts.get(i).alocacoes()) {
                LogisticaSeparacaoRateio rat = new LogisticaSeparacaoRateio();
                rat.setSeparacaoItemId(savedItem.getIdLogisticaSeparacaoItem());
                rat.setEmpresaId(empresaId);
                rat.setFilialId(filialId);
                rat.setAgendamentoId(al.item().getAgendamentoId());
                rat.setAgendamentoItemId(al.item().getIdLogisticaAgendamentoItem());
                rat.setVendaId(al.item().getVendaId());
                rat.setQuantidadeRateada(al.quantidade());
                rateios.add(rat);
            }
        }
        rateioRepository.saveAll(rateios);

        tenantSupport.audit(
                "LOGISTICA_SEPARACAO_CRIADA",
                "LogisticaSeparacaoLote",
                savedLote.getIdLogisticaSeparacaoLote(),
                null,
                "codigo=" + savedLote.getCodigoLote() + ";tipo=" + tipoLote + ";canal=" + canal,
                http,
                "Criacao de lote de separacao.");
        return assembler.toLoteResponse(savedLote, empresaId, filialId, viewCtx);
    }

    @Transactional
    public SeparacaoLoteResponse liberarLote(
            Long id, Long empresaId, Long filialId, Long actorUserId, HttpServletRequest http) {
        LogisticaSeparacaoLote lote = lockLote(id, empresaId, filialId);
        if (lote.getStatus() != SeparacaoStatus.AGUARDANDO_LIBERACAO) {
            throw new IllegalStateException("Apenas lotes AGUARDANDO_LIBERACAO podem ser liberados.");
        }
        lote.setStatus(SeparacaoStatus.AGUARDANDO_SEPARACAO);
        LogisticaSeparacaoLote saved = loteRepository.save(lote);
        tenantSupport.audit("LOGISTICA_SEPARACAO_LIBERADA", "LogisticaSeparacaoLote", id,
                "AGUARDANDO_LIBERACAO", "AGUARDANDO_SEPARACAO", http, "Liberacao do lote para separacao.");
        return assembler.toLoteResponse(saved, empresaId, filialId, viewContext(http, actorUserId));
    }

    @Transactional
    public SeparacaoLoteResponse iniciarSeparacao(
            Long id, Long separadorUsuarioIdOverride, Long empresaId, Long filialId, Long actorUserId, HttpServletRequest http) {
        LogisticaSeparacaoLote lote = lockLote(id, empresaId, filialId);
        if (lote.getStatus() != SeparacaoStatus.AGUARDANDO_SEPARACAO
                && lote.getStatus() != SeparacaoStatus.SEPARACAO_PARCIAL
                && lote.getStatus() != SeparacaoStatus.EM_SEPARACAO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lote em status " + lote.getStatus() + " nao pode iniciar separacao.");
        }
        if (separadorUsuarioIdOverride != null
                && !Objects.equals(separadorUsuarioIdOverride, actorUserId)
                && !podeReatribuirSeparador(http)) {
            throw new AccessDeniedException(
                    "Apenas gestores podem reatribuir o separador do lote.");
        }
        Long separadorEfetivo = separadorUsuarioIdOverride != null ? separadorUsuarioIdOverride
                : (lote.getSeparadorUsuarioId() != null ? lote.getSeparadorUsuarioId() : actorUserId);
        if (separadorEfetivo != null) {
            usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(separadorEfetivo, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Separador nao encontrado no escopo da empresa/filial."));
            lote.setSeparadorUsuarioId(separadorEfetivo);
        }
        lote.setStatus(SeparacaoStatus.EM_SEPARACAO);
        if (lote.getIniciadoEm() == null) {
            lote.setIniciadoEm(LocalDateTime.now());
        }
        LogisticaSeparacaoLote saved = loteRepository.save(lote);
        atualizarStatusAgendamentosDoLote(saved, AgendamentoStatus.EM_SEPARACAO, empresaId, filialId);

        tenantSupport.audit("LOGISTICA_SEPARACAO_INICIADA", "LogisticaSeparacaoLote", id,
                null, "status=EM_SEPARACAO;separadorId=" + separadorEfetivo, http, "Inicio da separacao fisica.");
        return assembler.toLoteResponse(saved, empresaId, filialId, viewContext(http, actorUserId));
    }

    @Transactional
    public SeparacaoLoteResponse separarItem(
            Long loteId,
            Long itemId,
            SepararItemRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        LogisticaSeparacaoLote lote = lockLote(loteId, empresaId, filialId);
        validarLoteEmSeparacaoOuIniciar(lote, actorUserId, empresaId, filialId);

        LogisticaSeparacaoItem item = itemRepository
                .findLockedByIdLogisticaSeparacaoItemAndLoteIdAndEmpresaIdAndFilialId(
                        itemId, loteId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Item de separacao nao encontrado no lote."));
        validarItemAceitaPicking(item);

        Produto prod = produtoRepository.findFirstByIdProdutoAndEmpresaIdAndFilialId(
                        item.getProdutoId(), empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Produto do item nao encontrado."));

        if (request.codigoBarrasLido() != null && !request.codigoBarrasLido().isBlank()) {
            validarCodigoBarrasItem(request.codigoBarrasLido().trim(), prod, empresaId, filialId);
            item.setCodigoBarrasLido(request.codigoBarrasLido().trim());
        }

        BigDecimal qtdSeparada = request.quantidadeSeparada().setScale(4, RoundingMode.HALF_UP);
        return aplicarSeparacaoNoItem(
                lote, item, prod, qtdSeparada,
                request.loteProduto(), request.validadeProduto(), request.numeroSerie(),
                request.depositoEnderecoId(), request.motivoDivergencia(),
                request.encaminhamento(), request.observacoes(),
                false, empresaId, filialId, actorUserId, userLogin, http);
    }

    @Transactional
    public SeparacaoLoteResponse biparProduto(
            Long loteId,
            BiparSeparacaoRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        LogisticaSeparacaoLote lote = lockLote(loteId, empresaId, filialId);
        validarLoteEmSeparacaoOuIniciar(lote, actorUserId, empresaId, filialId);

        List<LogisticaSeparacaoItem> itensLote = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteId, empresaId, filialId);
        Set<Long> prodIds = itensLote.stream().map(LogisticaSeparacaoItem::getProdutoId).collect(Collectors.toSet());
        Map<Long, Produto> produtos = prodIds.isEmpty() ? Map.of()
                : produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Produto::getIdProduto, p -> p, (a, b) -> a));

        String barcode = request.codigoBarras().trim();
        BigDecimal fator = BigDecimal.ONE;
        Long produtoAlvoId = null;

        for (LogisticaSeparacaoItem candidate : itensLote) {
            Produto p = produtos.get(candidate.getProdutoId());
            if (p != null && (barcode.equalsIgnoreCase(trimToNull(p.getCodigoBarras()))
                    || barcode.equalsIgnoreCase(trimToNull(p.getCodigoInterno())))) {
                produtoAlvoId = p.getIdProduto();
                break;
            }
        }
        if (produtoAlvoId == null) {
            Optional<ProdutoUnidadeConversao> convOpt = unidadeConversaoRepository
                    .findFirstByEmpresaIdAndFilialIdAndCodigoBarrasEmbalagemAndAtivoTrue(empresaId, filialId, barcode);
            if (convOpt.isPresent() && prodIds.contains(convOpt.get().getProduto().getIdProduto())) {
                produtoAlvoId = convOpt.get().getProduto().getIdProduto();
                fator = convOpt.get().getFatorConversao();
            }
        }
        if (produtoAlvoId == null) {
            throw new IllegalArgumentException(
                    "Codigo de barras " + barcode + " nao corresponde a nenhum produto deste lote.");
        }

        final Long pidFinal = produtoAlvoId;
        LogisticaSeparacaoItem alvo = itensLote.stream()
                .filter(i -> Objects.equals(i.getProdutoId(), pidFinal)
                        && isItemElegivelPicking(i)
                        && nvl(i.getQuantidadeSeparada()).compareTo(nvl(i.getQuantidadeSolicitada())) < 0)
                .findFirst()
                .orElseGet(() -> itensLote.stream()
                        .filter(i -> Objects.equals(i.getProdutoId(), pidFinal))
                        .findFirst()
                        .orElseThrow());

        LogisticaSeparacaoItem itemLocked = itemRepository
                .findLockedByIdLogisticaSeparacaoItemAndLoteIdAndEmpresaIdAndFilialId(
                        alvo.getIdLogisticaSeparacaoItem(), loteId, empresaId, filialId)
                .orElseThrow();
        validarItemAceitaPicking(itemLocked);

        BigDecimal qtdLida = request.quantidadeLida() != null ? request.quantidadeLida() : BigDecimal.ONE;
        BigDecimal delta = qtdLida.multiply(fator).setScale(4, RoundingMode.HALF_UP);
        BigDecimal novaQtdSeparada = nvl(itemLocked.getQuantidadeSeparada()).add(delta).setScale(4, RoundingMode.HALF_UP);
        if (novaQtdSeparada.compareTo(nvl(itemLocked.getQuantidadeSolicitada())) > 0) {
            throw new IllegalArgumentException(
                    "Quantidade bipada (" + novaQtdSeparada + ") excede a quantidade solicitada ("
                            + itemLocked.getQuantidadeSolicitada() + ").");
        }
        itemLocked.setCodigoBarrasLido(barcode);
        Produto prod = produtos.get(pidFinal);
        return aplicarSeparacaoNoItem(
                lote, itemLocked, prod, novaQtdSeparada,
                request.loteProduto(), request.validadeProduto(), request.numeroSerie(),
                request.depositoEnderecoId(), null, null, request.observacoes(),
                true, empresaId, filialId, actorUserId, userLogin, http);
    }

    @Transactional
    public SeparacaoLoteResponse finalizarSeparacao(
            Long loteId,
            FinalizarSeparacaoRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        LogisticaSeparacaoLote lote = lockLote(loteId, empresaId, filialId);
        if (lote.getStatus() != SeparacaoStatus.EM_SEPARACAO
                && lote.getStatus() != SeparacaoStatus.SEPARACAO_PARCIAL
                && lote.getStatus() != SeparacaoStatus.AGUARDANDO_SEPARACAO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lote em status " + lote.getStatus() + " nao pode finalizar separacao.");
        }
        List<LogisticaSeparacaoItem> itens = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteId, empresaId, filialId);
        boolean temPendente = itens.stream().anyMatch(i -> i.getStatus() == SeparacaoItemStatus.PENDENTE);
        if (temPendente) {
            throw new IllegalStateException("Existem itens pendentes de separacao neste lote.");
        }

        // Itens deixados PARCIAL via bipagem incremental exigem motivo ao finalizar
        String obsFinal = request != null ? trimToNull(request.observacoes()) : null;
        for (LogisticaSeparacaoItem it : itens) {
            if (it.getStatus() == SeparacaoItemStatus.PARCIAL
                    && nvl(it.getQuantidadeFaltante()).signum() > 0
                    && trimToNull(it.getMotivoDivergencia()) == null) {
                if (obsFinal == null) {
                    throw new IllegalArgumentException(
                            "Item #" + it.getIdLogisticaSeparacaoItem()
                                    + " com separacao parcial exige motivo da divergencia antes de finalizar.");
                }
                it.setMotivoDivergencia(obsFinal);
                if (it.getEncaminhamento() == null) {
                    it.setEncaminhamento(EncaminhamentoDivergencia.NOVA_SEPARACAO);
                }
                itemRepository.save(it);

                LogisticaDivergenciaSeparacao div = new LogisticaDivergenciaSeparacao();
                div.setEmpresaId(empresaId);
                div.setFilialId(filialId);
                div.setLoteId(lote.getIdLogisticaSeparacaoLote());
                div.setSeparacaoItemId(it.getIdLogisticaSeparacaoItem());
                div.setProdutoId(it.getProdutoId());
                div.setTipoDivergencia("FALTANTE_SEPARACAO");
                div.setQuantidadeEsperada(nvl(it.getQuantidadeSolicitada()).setScale(4, RoundingMode.HALF_UP));
                div.setQuantidadeEncontrada(nvl(it.getQuantidadeSeparada()).setScale(4, RoundingMode.HALF_UP));
                div.setQuantidadeDiferenca(nvl(it.getQuantidadeFaltante()).negate().setScale(4, RoundingMode.HALF_UP));
                div.setStatusResolucao(DivergenciaResolucaoStatus.PENDENTE);
                div.setEncaminhamento(it.getEncaminhamento());
                div.setMotivo(obsFinal);
                div.setCodigoBarrasLido(it.getCodigoBarrasLido());
                div.setCriadoPor(userLogin);
                divergenciaRepository.save(div);
            }
        }

        boolean parcial = itens.stream().anyMatch(i -> nvl(i.getQuantidadeFaltante()).signum() > 0);
        lote.setStatus(parcial ? SeparacaoStatus.SEPARACAO_PARCIAL : SeparacaoStatus.AGUARDANDO_CONFERENCIA);
        lote.setConcluidoEm(LocalDateTime.now());
        if (obsFinal != null) {
            lote.setObservacoes(obsFinal);
        }
        LogisticaSeparacaoLote saved = loteRepository.save(lote);
        tenantSupport.audit("LOGISTICA_SEPARACAO_FINALIZADA", "LogisticaSeparacaoLote", loteId,
                null, "status=" + saved.getStatus(), http, "Conclusao da etapa de separacao.");
        return assembler.toLoteResponse(saved, empresaId, filialId, viewContext(http, actorUserId));
    }

    @Transactional
    public SeparacaoLoteResponse cancelarSeparacao(
            Long loteId,
            CancelarSeparacaoRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        boolean cancelarAgendamento = Boolean.TRUE.equals(request.cancelarAgendamento());
        CancelamentoLocks locks = adquirirLocksCancelamentoEmOrdemGlobal(loteId, cancelarAgendamento, empresaId, filialId);
        LogisticaSeparacaoLote lote = locks.lote();
        SeparacaoResponseAssembler.ViewContext viewCtx = viewContext(http, actorUserId);
        if (lote.getStatus() == SeparacaoStatus.CANCELADA) {
            return assembler.toLoteResponse(lote, empresaId, filialId, viewCtx);
        }
        if (lote.getRetiradaEntregueEm() != null) {
            throw new IllegalStateException("Separacao ja entregue no balcao de expedicao nao pode ser cancelada.");
        }

        LogisticaSeparacaoLote saved = executarCancelamentoPosLocks(
                locks, request.motivo().trim(), cancelarAgendamento, empresaId, filialId, userLogin, http);
        return assembler.toLoteResponse(saved, empresaId, filialId, viewCtx);
    }

    /**
     * Adquire locks na ordem global deterministica do Lote 1 (Venda asc -> Agendamento asc -> Lote)
     * para eliminar qualquer risco de deadlock AB-BA com cancelamento de agendamento/venda.
     */
    CancelamentoLocks adquirirLocksCancelamentoEmOrdemGlobal(
            Long loteId, boolean travarVendas, Long empresaId, Long filialId) {
        LogisticaSeparacaoLote loteRef = loteRepository
                .findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(loteId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));

        List<LogisticaSeparacaoItem> itensRef = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteId, empresaId, filialId);
        List<Long> itemIdsRef = itensRef.stream().map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
        List<LogisticaSeparacaoRateio> rateiosRef = itemIdsRef.isEmpty() ? List.of()
                : rateioRepository.findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                        itemIdsRef, empresaId, filialId);

        Set<Long> agIds = new TreeSet<>();
        if (loteRef.getAgendamentoId() != null) {
            agIds.add(loteRef.getAgendamentoId());
        }
        rateiosRef.stream().map(LogisticaSeparacaoRateio::getAgendamentoId).filter(Objects::nonNull).forEach(agIds::add);

        Set<Long> vendaIds = new TreeSet<>();
        if (!agIds.isEmpty()) {
            agendamentoRepository.findByIdLogisticaAgendamentoInAndEmpresaIdAndFilialId(agIds, empresaId, filialId)
                    .stream().map(LogisticaAgendamento::getVendaId).filter(Objects::nonNull).forEach(vendaIds::add);
        }
        rateiosRef.stream().map(LogisticaSeparacaoRateio::getVendaId).filter(Objects::nonNull).forEach(vendaIds::add);

        // 1. Trava Vendas em ordem crescente de id
        Map<Long, Venda> vendasLocked = new LinkedHashMap<>();
        if (travarVendas) {
            for (Long vid : vendaIds) {
                vendaRepository.findLockedByIdVendaAndEmpresaIdAndFilialId(vid, empresaId, filialId)
                        .ifPresent(v -> vendasLocked.put(v.getIdVenda(), v));
            }
        }

        // 2. Trava Agendamentos em ordem crescente de id
        List<LogisticaAgendamento> agsLocked = new ArrayList<>();
        for (Long agId : agIds) {
            agendamentoRepository.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .ifPresent(agsLocked::add);
        }

        // 3. Trava o Lote
        LogisticaSeparacaoLote loteLocked = lockLote(loteId, empresaId, filialId);
        return new CancelamentoLocks(loteLocked, agIds, agsLocked, vendasLocked);
    }

    LogisticaSeparacaoLote executarCancelamentoPosLocks(
            CancelamentoLocks locks,
            String motivo,
            boolean cancelarAgendamento,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest http) {
        LogisticaSeparacaoLote lote = locks.lote();
        Long loteId = lote.getIdLogisticaSeparacaoLote();
        if (lote.getStatus() == SeparacaoStatus.CANCELADA) {
            return lote;
        }
        if (lote.getRetiradaEntregueEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Separacao ja entregue no balcao de expedicao nao pode ser cancelada.");
        }

        List<LogisticaSeparacaoItem> itens = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteId, empresaId, filialId);

        // Cancela conferencias abertas e resolve divergencias pendentes do lote
        for (LogisticaConferencia conf : conferenciaRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(loteId, empresaId, filialId)) {
            if (conf.getStatus() != ConferenciaStatus.CANCELADA) {
                conf.setStatus(ConferenciaStatus.CANCELADA);
                conferenciaRepository.save(conf);
            }
        }
        for (LogisticaDivergenciaSeparacao div : divergenciaRepository
                .findByLoteIdAndEmpresaIdAndFilialIdAndStatusResolucao(
                        loteId, empresaId, filialId, DivergenciaResolucaoStatus.PENDENTE)) {
            div.setStatusResolucao(DivergenciaResolucaoStatus.RESOLVIDA);
            div.setJustificativaResolucao("Lote cancelado: " + motivo);
            div.setResolvidoPor(userLogin);
            div.setResolvidoEm(LocalDateTime.now());
            divergenciaRepository.save(div);
        }

        for (LogisticaSeparacaoItem it : itens) {
            it.setStatus(SeparacaoItemStatus.CANCELADO);
        }
        itemRepository.saveAll(itens);

        String statusAnterior = lote.getStatus().name();
        lote.setStatus(SeparacaoStatus.CANCELADA);
        lote.setCanceladoEm(LocalDateTime.now());
        lote.setMotivoCancelamento(motivo);
        LogisticaSeparacaoLote saved = loteRepository.save(lote);

        // Reverte agendamentos e libera reserva pre-caixa/capacidade quando solicitado
        Set<Long> agIds = locks.agIds();
        Map<Long, List<LogisticaAgendamentoItem>> agItensPorAg = agIds.isEmpty() ? Map.of()
                : agendamentoItemRepository
                        .findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                                agIds, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaAgendamentoItem::getAgendamentoId));

        for (LogisticaAgendamento ag : locks.agendamentosLocked()) {
            if (ag.getStatus() == AgendamentoStatus.CANCELADO || ag.getStatus() == AgendamentoStatus.CONCLUIDO) {
                continue;
            }
            if (cancelarAgendamento) {
                ag.setStatus(AgendamentoStatus.CANCELADO);
                ag.setMotivoCancelamento("Cancelamento pos-separacao: " + motivo);
                ag.setCanceladoEm(LocalDateTime.now());
                agendamentoRepository.save(ag);
                Venda venda = ag.getVendaId() != null ? locks.vendasLocked().get(ag.getVendaId()) : null;
                if (venda != null && !venda.isEstoqueMovimentado()) {
                    List<ProdutoVenda> itensVenda = produtoVendaRepository
                            .findByVendaIdVendaInAndVendaEmpresaIdAndVendaFilialId(
                                    List.of(venda.getIdVenda()), empresaId, filialId);
                    custodiaService.recalcularOuLiberarReservaPreCaixaAoCancelarAgendamento(
                            venda, itensVenda, ag, agItensPorAg.getOrDefault(ag.getIdLogisticaAgendamento(), List.of()),
                            userLogin);
                }
                custodiaService.liberarSlotCapacidade(ag);
            } else if (ag.getStatus() == AgendamentoStatus.EM_SEPARACAO
                    || ag.getStatus() == AgendamentoStatus.PRONTO_RETIRADA) {
                ag.setStatus(ag.getModalidade() == ModalidadeEntrega.RETIRADA_EXPEDICAO
                        ? AgendamentoStatus.PRONTO_RETIRADA : AgendamentoStatus.AGENDADO);
                agendamentoRepository.save(ag);
            }
        }

        tenantSupport.audit("LOGISTICA_SEPARACAO_CANCELADA", "LogisticaSeparacaoLote", loteId,
                statusAnterior, "CANCELADA;cancelarAgendamento=" + cancelarAgendamento + ";motivo=" + motivo,
                http, "Cancelamento de separacao pos-picking pre-despacho.");
        return saved;
    }

    @Transactional
    public SeparacaoLoteResponse entregarBalcaoExpedicao(
            Long loteId,
            EntregarBalcaoRequest request,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        SeparacaoResponseAssembler.ViewContext viewCtx = viewContext(http, actorUserId);
        // Ordem deterministica: le agIds -> trava Agendamentos (asc) -> trava Lote
        LogisticaSeparacaoLote loteRef = loteRepository
                .findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(loteId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));
        List<LogisticaSeparacaoItem> itensRef = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteId, empresaId, filialId);
        List<Long> itemIdsRef = itensRef.stream().map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
        List<LogisticaSeparacaoRateio> rateiosRef = itemIdsRef.isEmpty() ? List.of()
                : rateioRepository.findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                        itemIdsRef, empresaId, filialId);

        Set<Long> agIds = new TreeSet<>();
        if (loteRef.getAgendamentoId() != null) agIds.add(loteRef.getAgendamentoId());
        rateiosRef.stream().map(LogisticaSeparacaoRateio::getAgendamentoId).filter(Objects::nonNull).forEach(agIds::add);
        if (agIds.isEmpty()) {
            throw new IllegalStateException("Nenhum agendamento vinculado ao lote para retirada.");
        }

        List<LogisticaAgendamento> ags = new ArrayList<>();
        for (Long agId : agIds) {
            LogisticaAgendamento ag = agendamentoRepository
                    .findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Agendamento #" + agId + " nao encontrado."));
            ags.add(ag);
        }

        LogisticaSeparacaoLote lote = lockLote(loteId, empresaId, filialId);
        String idempKey = trimToNull(request.idempotencyKey());
        if (idempKey != null && idempKey.equals(lote.getRetiradaIdempotencyKey())) {
            return assembler.toLoteResponse(lote, empresaId, filialId, viewCtx);
        }
        if (lote.getRetiradaEntregueEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Retirada na expedicao ja registrada para este lote.");
        }
        if (lote.getStatus() != SeparacaoStatus.SEPARACAO_CONCLUIDA) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Entrega no balcao exige status SEPARACAO_CONCLUIDA (atual: " + lote.getStatus() + ").");
        }
        long divsAbertas = divergenciaRepository
                .findByLoteIdAndEmpresaIdAndFilialIdAndStatusResolucao(
                        loteId, empresaId, filialId, DivergenciaResolucaoStatus.PENDENTE)
                .size();
        if (divsAbertas > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Existem divergencias pendentes impedindo a entrega no balcao.");
        }

        Set<Long> clientesDistintos = new HashSet<>();
        Set<String> codigosDistintos = new HashSet<>();
        Set<Long> vendaIds = new TreeSet<>();
        for (LogisticaAgendamento ag : ags) {
            if (ag.getStatus() == AgendamentoStatus.CANCELADO || ag.getStatus() == AgendamentoStatus.CONCLUIDO) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Agendamento #" + ag.getIdLogisticaAgendamento() + " esta " + ag.getStatus()
                                + " e nao pode ser entregue no balcao.");
            }
            if (ag.getModalidade() != ModalidadeEntrega.RETIRADA_EXPEDICAO) {
                throw new IllegalStateException(
                        "Entrega no balcao e exclusiva para modalidade RETIRADA_EXPEDICAO (agendamento #"
                                + ag.getIdLogisticaAgendamento() + " e " + ag.getModalidade() + ").");
            }
            if (ag.getClienteId() != null) {
                clientesDistintos.add(ag.getClienteId());
            }
            if (trimToNull(ag.getCodigoRetirada()) != null) {
                codigosDistintos.add(ag.getCodigoRetirada().trim().toUpperCase(Locale.ROOT));
            }
            if (ag.getVendaId() != null) {
                vendaIds.add(ag.getVendaId());
            }
        }
        rateiosRef.stream().map(LogisticaSeparacaoRateio::getVendaId).filter(Objects::nonNull).forEach(vendaIds::add);

        // Bloqueia entrega em balcao de lote agrupado multi-cliente ou com multiplos codigos de retirada
        if ((lote.getTipoLote() == TipoLoteSeparacao.AGRUPADA && clientesDistintos.size() > 1)
                || clientesDistintos.size() > 1
                || codigosDistintos.size() > 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Entrega no balcao nao permitida em lote agrupado multi-cliente ou com multiplos codigos de retirada.");
        }

        // Valida que todas as vendas vinculadas foram liquidadas antes da saida no balcao
        Map<Long, Venda> vendasMap = vendaIds.isEmpty() ? Map.of()
                : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(vendaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Venda::getIdVenda, v -> v, (a, b) -> a));
        for (Long vid : vendaIds) {
            Venda v = vendasMap.get(vid);
            if (v == null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Venda #" + vid + " vinculada ao lote nao encontrada para liberacao no balcao.");
            }
            if (v.getStatusOperacional() == VendaStatus.CANCELADA || v.getStatusOperacional() == VendaStatus.DEVOLVIDA) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Venda #" + vid + " esta " + v.getStatusOperacional() + " e nao pode ser entregue no balcao.");
            }
            boolean liquidada = v.isEstoqueMovimentado()
                    || v.getStatusOperacional() == VendaStatus.PAGA
                    || v.getStatusOperacional() == VendaStatus.FINALIZADA;
            if (!liquidada) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Venda #" + vid + " ainda nao foi liquidada no caixa; pagamento obrigatorio antes da entrega no balcao.");
            }
        }

        String codigoInformado = extrairCodigoRetirada(request.codigoRetirada());
        boolean codigoValido = !ags.isEmpty() && ags.stream()
                .allMatch(ag -> ag.getCodigoRetirada() != null && ag.getCodigoRetirada().equalsIgnoreCase(codigoInformado));
        if (!codigoValido) {
            throw new IllegalArgumentException("Codigo de retirada invalido para o lote " + lote.getCodigoLote() + ".");
        }

        // Rele rateios sob lock e utiliza ESTRITAMENTE a quantidade conferida (0 conferido = 0 entregue)
        List<LogisticaSeparacaoItem> itens = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteId, empresaId, filialId);
        List<Long> itemIds = itens.stream().map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
        List<LogisticaSeparacaoRateio> rateios = itemIds.isEmpty() ? List.of()
                : rateioRepository.findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                        itemIds, empresaId, filialId);

        Map<Long, Map<Long, BigDecimal>> qtdPorAgProd = new LinkedHashMap<>();
        Map<Long, BigDecimal> totalPorAgItem = new LinkedHashMap<>();
        for (LogisticaSeparacaoRateio rat : rateios) {
            BigDecimal qAtendida = nvl(rat.getQuantidadeConferidaRateada()).setScale(4, RoundingMode.HALF_UP);
            if (rat.getAgendamentoItemId() != null) {
                totalPorAgItem.merge(rat.getAgendamentoItemId(), qAtendida, BigDecimal::add);
            }
        }
        List<LogisticaAgendamentoItem> agItens = agendamentoItemRepository
                .findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                        agIds, empresaId, filialId);
        for (LogisticaAgendamentoItem ai : agItens) {
            BigDecimal atendida = nvl(totalPorAgItem.get(ai.getIdLogisticaAgendamentoItem())).setScale(4, RoundingMode.HALF_UP);
            ai.setQuantidadeAtendida(nvl(ai.getQuantidadeAtendida()).add(atendida).min(nvl(ai.getQuantidadeSolicitada())));
            qtdPorAgProd.computeIfAbsent(ai.getAgendamentoId(), k -> new LinkedHashMap<>())
                    .merge(ai.getProdutoId(), atendida, BigDecimal::add);
        }
        agendamentoItemRepository.saveAll(agItens);

        for (LogisticaAgendamento ag : ags) {
            ag.setStatus(AgendamentoStatus.CONCLUIDO);
            agendamentoRepository.save(ag);
            custodiaService.registrarBaixaRetiradaExpedicao(
                    ag,
                    qtdPorAgProd.getOrDefault(ag.getIdLogisticaAgendamento(), Map.of()),
                    codigoInformado,
                    request.recebedorNome().trim(),
                    userLogin);
        }

        lote.setRetiradaEntregueEm(LocalDateTime.now());
        lote.setRetiradaRecebedorNome(request.recebedorNome().trim());
        lote.setRetiradaRecebedorDoc(trimToNull(request.recebedorDocumento()));
        lote.setRetiradaObservacoes(trimToNull(request.observacoes()));
        lote.setRetiradaIdempotencyKey(idempKey);
        LogisticaSeparacaoLote saved = loteRepository.save(lote);

        tenantSupport.audit("LOGISTICA_RETIRADA_EXPEDICAO_ENTREGUE", "LogisticaSeparacaoLote", loteId,
                null, "recebedor=" + saved.getRetiradaRecebedorNome() + ";codigo=" + codigoInformado,
                http, "Entrega no balcao da expedicao com baixa de custodia.");
        return assembler.toLoteResponse(saved, empresaId, filialId, viewCtx);
    }

    private SeparacaoLoteResponse aplicarSeparacaoNoItem(
            LogisticaSeparacaoLote lote,
            LogisticaSeparacaoItem item,
            Produto prod,
            BigDecimal qtdSeparada,
            String loteProduto,
            LocalDate validadeProduto,
            String numeroSerie,
            Long depositoEnderecoId,
            String motivoDivergencia,
            EncaminhamentoDivergencia encaminhamento,
            String observacoes,
            boolean incrementalBip,
            Long empresaId,
            Long filialId,
            Long actorUserId,
            String userLogin,
            HttpServletRequest http) {
        validarItemAceitaPicking(item);

        BigDecimal solicitada = nvl(item.getQuantidadeSolicitada()).setScale(4, RoundingMode.HALF_UP);
        if (qtdSeparada.compareTo(solicitada) > 0) {
            throw new IllegalArgumentException(
                    "Quantidade separada (" + qtdSeparada + ") excede a quantidade solicitada (" + solicitada + ").");
        }
        if (qtdSeparada.signum() > 0 && unidadeMedidaConversaoService != null) {
            unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                    empresaId, filialId, prod, item.getUnidadeMedida(), qtdSeparada);
        }

        String loteEfetivo = trimToNull(loteProduto) != null ? loteProduto.trim() : trimToNull(item.getLoteProduto());
        LocalDate valEfetiva = validadeProduto != null ? validadeProduto : item.getValidadeProduto();
        String serieEfetiva = trimToNull(numeroSerie) != null ? numeroSerie.trim() : trimToNull(item.getNumeroSerie());

        if (qtdSeparada.signum() > 0) {
            if (prod.isControlaLote() && loteEfetivo == null) {
                throw new IllegalArgumentException("Produto " + prod.getDescricao() + " exige informacao de lote.");
            }
            if (prod.isControlaSerie() && serieEfetiva == null) {
                throw new IllegalArgumentException("Produto " + prod.getDescricao() + " exige informacao de numero de serie.");
            }
            if (prod.isExigeValidade() && valEfetiva == null) {
                throw new IllegalArgumentException("Produto " + prod.getDescricao() + " exige data de validade.");
            }
        }

        if (depositoEnderecoId != null) {
            LogisticaDepositoEndereco dep = depositoEnderecoRepository
                    .findByIdLogisticaDepositoEnderecoAndEmpresaIdAndFilialId(depositoEnderecoId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Endereco de deposito #" + depositoEnderecoId + " nao encontrado."));
            item.setDepositoEnderecoId(dep.getIdLogisticaDepositoEndereco());
            item.setLocalizacaoCodigo(dep.getCodigo());
            item.setOrdemPicking(dep.getOrdemPicking());
        }

        BigDecimal faltante = solicitada.subtract(qtdSeparada).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        boolean parcial = faltante.signum() > 0;
        if (parcial && !incrementalBip && trimToNull(motivoDivergencia) == null) {
            throw new IllegalArgumentException("Separacao parcial exige motivo da divergencia.");
        }

        item.setLoteProduto(loteEfetivo);
        item.setValidadeProduto(valEfetiva);
        item.setNumeroSerie(serieEfetiva);
        item.setQuantidadeSeparada(qtdSeparada);
        item.setQuantidadeFaltante(faltante);
        item.setMotivoDivergencia(parcial ? trimToNull(motivoDivergencia) : null);
        item.setEncaminhamento(encaminhamento);
        item.setObservacoes(trimToNull(observacoes));
        item.setSeparadoPor(userLogin);
        item.setSeparadoEm(LocalDateTime.now());
        item.setStatus(parcial ? SeparacaoItemStatus.PARCIAL : SeparacaoItemStatus.SEPARADO);
        itemRepository.save(item);

        // Rateia quantidade separada e faltante exatamente entre os pedidos vinculados (Cenario 2 + Agrupada)
        distribuirRateioSeparado(item, qtdSeparada, empresaId, filialId);

        // Em bipagem incremental unitaria nao cria divergencia nem rebaixa lote enquanto ainda falta bipar
        if (parcial && !incrementalBip) {
            lote.setStatus(SeparacaoStatus.SEPARACAO_PARCIAL);
            loteRepository.save(lote);

            LogisticaDivergenciaSeparacao div = new LogisticaDivergenciaSeparacao();
            div.setEmpresaId(empresaId);
            div.setFilialId(filialId);
            div.setLoteId(lote.getIdLogisticaSeparacaoLote());
            div.setSeparacaoItemId(item.getIdLogisticaSeparacaoItem());
            div.setProdutoId(item.getProdutoId());
            div.setTipoDivergencia("FALTANTE_SEPARACAO");
            div.setQuantidadeEsperada(solicitada);
            div.setQuantidadeEncontrada(qtdSeparada);
            div.setQuantidadeDiferenca(faltante.negate());
            div.setStatusResolucao(DivergenciaResolucaoStatus.PENDENTE);
            div.setEncaminhamento(encaminhamento != null ? encaminhamento : EncaminhamentoDivergencia.NOVA_SEPARACAO);
            div.setMotivo(motivoDivergencia.trim());
            div.setCodigoBarrasLido(item.getCodigoBarrasLido());
            div.setCriadoPor(userLogin);
            divergenciaRepository.save(div);
        }

        tenantSupport.audit("LOGISTICA_SEPARACAO_ITEM_REGISTRADO", "LogisticaSeparacaoItem",
                item.getIdLogisticaSeparacaoItem(), null,
                "separada=" + qtdSeparada + ";faltante=" + faltante + ";enc=" + encaminhamento + ";bip=" + incrementalBip,
                http, "Registro de picking do item.");
        return assembler.toLoteResponse(lote, empresaId, filialId, viewContext(http, actorUserId));
    }

    private void distribuirRateioSeparado(
            LogisticaSeparacaoItem item, BigDecimal totalSeparado, Long empresaId, Long filialId) {
        List<LogisticaSeparacaoRateio> rateios = rateioRepository
                .findBySeparacaoItemIdAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                        item.getIdLogisticaSeparacaoItem(), empresaId, filialId);
        BigDecimal restanteParaAlocar = totalSeparado;
        for (LogisticaSeparacaoRateio r : rateios) {
            BigDecimal qRat = nvl(r.getQuantidadeRateada()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal sep = qRat.min(restanteParaAlocar).setScale(4, RoundingMode.HALF_UP);
            BigDecimal falt = qRat.subtract(sep).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            r.setQuantidadeSeparadaRateada(sep);
            r.setQuantidadeFaltanteRateada(falt);
            restanteParaAlocar = restanteParaAlocar.subtract(sep).max(BigDecimal.ZERO);
        }
        rateioRepository.saveAll(rateios);
    }

    private void validarCodigoBarrasItem(String barcode, Produto prod, Long empresaId, Long filialId) {
        if (barcode.equalsIgnoreCase(trimToNull(prod.getCodigoBarras()))
                || barcode.equalsIgnoreCase(trimToNull(prod.getCodigoInterno()))) {
            return;
        }
        Optional<ProdutoUnidadeConversao> convOpt = unidadeConversaoRepository
                .findFirstByEmpresaIdAndFilialIdAndCodigoBarrasEmbalagemAndAtivoTrue(empresaId, filialId, barcode);
        if (convOpt.isPresent() && Objects.equals(convOpt.get().getProduto().getIdProduto(), prod.getIdProduto())) {
            return;
        }
        throw new IllegalArgumentException(
                "Codigo de barras " + barcode + " nao pertence ao produto " + prod.getDescricao() + ".");
    }

    private void validarLoteEmSeparacaoOuIniciar(
            LogisticaSeparacaoLote lote, Long actorUserId, Long empresaId, Long filialId) {
        if (lote.getRetiradaEntregueEm() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lote ja entregue no balcao nao aceita picking.");
        }
        if (lote.getStatus() != SeparacaoStatus.AGUARDANDO_SEPARACAO
                && lote.getStatus() != SeparacaoStatus.EM_SEPARACAO
                && lote.getStatus() != SeparacaoStatus.SEPARACAO_PARCIAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lote em status " + lote.getStatus() + " nao aceita picking.");
        }
        if (lote.getStatus() == SeparacaoStatus.AGUARDANDO_SEPARACAO) {
            lote.setStatus(SeparacaoStatus.EM_SEPARACAO);
            if (lote.getIniciadoEm() == null) {
                lote.setIniciadoEm(LocalDateTime.now());
            }
            if (lote.getSeparadorUsuarioId() == null && actorUserId != null) {
                lote.setSeparadorUsuarioId(actorUserId);
            }
            loteRepository.save(lote);
            atualizarStatusAgendamentosDoLote(lote, AgendamentoStatus.EM_SEPARACAO, empresaId, filialId);
        } else if (lote.getSeparadorUsuarioId() == null && actorUserId != null) {
            lote.setSeparadorUsuarioId(actorUserId);
            loteRepository.save(lote);
        }
    }

    private boolean isItemElegivelPicking(LogisticaSeparacaoItem item) {
        return item.getStatus() == SeparacaoItemStatus.PENDENTE
                || item.getStatus() == SeparacaoItemStatus.EM_SEPARACAO
                || item.getStatus() == SeparacaoItemStatus.PARCIAL;
    }

    private void validarItemAceitaPicking(LogisticaSeparacaoItem item) {
        if (!isItemElegivelPicking(item)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Item em status " + item.getStatus() + " nao aceita picking.");
        }
    }

    private void atualizarStatusAgendamentosDoLote(
            LogisticaSeparacaoLote lote, AgendamentoStatus novoStatus, Long empresaId, Long filialId) {
        List<LogisticaSeparacaoItem> itens = itemRepository
                .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        lote.getIdLogisticaSeparacaoLote(), empresaId, filialId);
        List<Long> itemIds = itens.stream().map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
        Set<Long> agIds = new TreeSet<>();
        if (lote.getAgendamentoId() != null) agIds.add(lote.getAgendamentoId());
        if (!itemIds.isEmpty()) {
            rateioRepository.findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                            itemIds, empresaId, filialId)
                    .stream().map(LogisticaSeparacaoRateio::getAgendamentoId).filter(Objects::nonNull).forEach(agIds::add);
        }
        if (agIds.isEmpty()) return;
        List<LogisticaAgendamento> ags = agendamentoRepository
                .findByIdLogisticaAgendamentoInAndEmpresaIdAndFilialId(agIds, empresaId, filialId);
        for (LogisticaAgendamento ag : ags) {
            if (ag.getStatus() != AgendamentoStatus.CANCELADO && ag.getStatus() != AgendamentoStatus.CONCLUIDO) {
                ag.setStatus(novoStatus);
            }
        }
        agendamentoRepository.saveAll(ags);
    }

    private Map<Long, BigDecimal> calcularComprometidoPorAgendamentoItem(
            List<Long> agIds, Long empresaId, Long filialId) {
        List<LogisticaSeparacaoRateio> rateios = rateioRepository
                .findByAgendamentoIdInAndEmpresaIdAndFilialId(agIds, empresaId, filialId);
        if (rateios.isEmpty()) {
            return Map.of();
        }
        Set<Long> sepItemIds = rateios.stream().map(LogisticaSeparacaoRateio::getSeparacaoItemId).collect(Collectors.toSet());
        Map<Long, LogisticaSeparacaoItem> sepItems = itemRepository
                .findByIdLogisticaSeparacaoItemInAndEmpresaIdAndFilialId(sepItemIds, empresaId, filialId)
                .stream().collect(Collectors.toMap(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem, i -> i));
        Set<Long> loteIds = sepItems.values().stream().map(LogisticaSeparacaoItem::getLoteId).collect(Collectors.toSet());
        Map<Long, LogisticaSeparacaoLote> lotes = loteIds.isEmpty() ? Map.of()
                : loteRepository.findByIdLogisticaSeparacaoLoteInAndEmpresaIdAndFilialId(loteIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaSeparacaoLote::getIdLogisticaSeparacaoLote, l -> l));

        Map<Long, BigDecimal> comprometido = new LinkedHashMap<>();
        for (LogisticaSeparacaoRateio r : rateios) {
            if (r.getAgendamentoItemId() == null) continue;
            LogisticaSeparacaoItem sepIt = sepItems.get(r.getSeparacaoItemId());
            if (sepIt == null || sepIt.getStatus() == SeparacaoItemStatus.CANCELADO) continue;
            LogisticaSeparacaoLote lote = lotes.get(sepIt.getLoteId());
            if (lote == null || lote.getStatus() == SeparacaoStatus.CANCELADA) continue;

            BigDecimal qtd = (sepIt.getStatus() == SeparacaoItemStatus.PARCIAL
                    || sepIt.getStatus() == SeparacaoItemStatus.CONFERIDO
                    || sepIt.getStatus() == SeparacaoItemStatus.SEPARADO)
                    ? nvl(r.getQuantidadeSeparadaRateada())
                    : nvl(r.getQuantidadeRateada());
            comprometido.merge(r.getAgendamentoItemId(), qtd, BigDecimal::add);
        }
        return comprometido;
    }

    private Specification<LogisticaSeparacaoLote> specFiltroItens(
            Long produtoId, String codigoBarras, String localizacao, Long empresaId, Long filialId) {
        String cbTerm = trimToNull(codigoBarras) != null ? codigoBarras.trim().toLowerCase(Locale.ROOT) : null;
        String locTerm = trimToNull(localizacao) != null ? localizacao.trim().toLowerCase(Locale.ROOT) : null;
        if (produtoId == null && cbTerm == null && locTerm == null) {
            return null;
        }
        return (root, query, cb) -> {
            Subquery<Long> sq = query.subquery(Long.class);
            Root<LogisticaSeparacaoItem> it = sq.from(LogisticaSeparacaoItem.class);
            sq.select(cb.literal(1L));

            List<Predicate> preds = new ArrayList<>();
            preds.add(cb.equal(it.get("loteId"), root.get("idLogisticaSeparacaoLote")));
            preds.add(cb.equal(it.get("empresaId"), empresaId));
            preds.add(cb.equal(it.get("filialId"), filialId));
            if (produtoId != null) {
                preds.add(cb.equal(it.get("produtoId"), produtoId));
            }
            if (locTerm != null) {
                preds.add(cb.like(cb.lower(it.get("localizacaoCodigo")), "%" + locTerm + "%"));
            }
            if (cbTerm != null) {
                Predicate matchLido = cb.like(cb.lower(it.get("codigoBarrasLido")), "%" + cbTerm + "%");
                Subquery<Long> pSq = query.subquery(Long.class);
                Root<Produto> p = pSq.from(Produto.class);
                pSq.select(cb.literal(1L));
                pSq.where(
                        cb.equal(p.get("idProduto"), it.get("produtoId")),
                        cb.equal(p.get("empresaId"), empresaId),
                        cb.equal(p.get("filialId"), filialId),
                        cb.or(
                                cb.like(cb.lower(p.get("codigoBarras")), "%" + cbTerm + "%"),
                                cb.like(cb.lower(p.get("codigoInterno")), "%" + cbTerm + "%")));
                preds.add(cb.or(matchLido, cb.exists(pSq)));
            }
            sq.where(preds.toArray(Predicate[]::new));
            return cb.exists(sq);
        };
    }

    private Specification<LogisticaSeparacaoLote> specFiltroPedidos(
            Long vendaId, String numeroPedido, Long clienteId, String clienteNome,
            LocalDate dataVendaInicio, LocalDate dataVendaFim,
            LocalDate dataEntregaInicio, LocalDate dataEntregaFim,
            Long empresaId, Long filialId) {
        String numTerm = trimToNull(numeroPedido) != null ? numeroPedido.trim().toLowerCase(Locale.ROOT) : null;
        String cliTerm = trimToNull(clienteNome) != null ? clienteNome.trim().toLowerCase(Locale.ROOT) : null;
        boolean temFiltroPedido = vendaId != null || numTerm != null || clienteId != null || cliTerm != null
                || dataVendaInicio != null || dataVendaFim != null
                || dataEntregaInicio != null || dataEntregaFim != null;
        if (!temFiltroPedido) {
            return null;
        }
        return (root, query, cb) -> {
            Subquery<Long> sq = query.subquery(Long.class);
            Root<LogisticaSeparacaoItem> it = sq.from(LogisticaSeparacaoItem.class);
            Root<LogisticaSeparacaoRateio> r = sq.from(LogisticaSeparacaoRateio.class);
            sq.select(cb.literal(1L));

            List<Predicate> preds = new ArrayList<>();
            preds.add(cb.equal(it.get("loteId"), root.get("idLogisticaSeparacaoLote")));
            preds.add(cb.equal(r.get("separacaoItemId"), it.get("idLogisticaSeparacaoItem")));
            preds.add(cb.equal(it.get("empresaId"), empresaId));
            preds.add(cb.equal(it.get("filialId"), filialId));
            preds.add(cb.equal(r.get("empresaId"), empresaId));
            preds.add(cb.equal(r.get("filialId"), filialId));

            if (vendaId != null) {
                preds.add(cb.equal(r.get("vendaId"), vendaId));
            }
            if (numTerm != null || dataVendaInicio != null || dataVendaFim != null) {
                Root<Venda> v = sq.from(Venda.class);
                preds.add(cb.equal(v.get("idVenda"), r.get("vendaId")));
                preds.add(cb.equal(v.get("empresaId"), empresaId));
                preds.add(cb.equal(v.get("filialId"), filialId));
                if (numTerm != null) {
                    preds.add(cb.like(cb.lower(v.get("numeroVenda")), "%" + numTerm + "%"));
                }
                if (dataVendaInicio != null) {
                    preds.add(cb.greaterThanOrEqualTo(v.get("dataVenda"), dataVendaInicio.atStartOfDay()));
                }
                if (dataVendaFim != null) {
                    preds.add(cb.lessThanOrEqualTo(v.get("dataVenda"), dataVendaFim.atTime(LocalTime.MAX)));
                }
            }
            if (clienteId != null || cliTerm != null || dataEntregaInicio != null || dataEntregaFim != null) {
                Root<LogisticaAgendamento> ag = sq.from(LogisticaAgendamento.class);
                preds.add(cb.equal(ag.get("idLogisticaAgendamento"), r.get("agendamentoId")));
                preds.add(cb.equal(ag.get("empresaId"), empresaId));
                preds.add(cb.equal(ag.get("filialId"), filialId));
                if (clienteId != null) {
                    preds.add(cb.equal(ag.get("clienteId"), clienteId));
                }
                if (dataEntregaInicio != null) {
                    preds.add(cb.greaterThanOrEqualTo(ag.get("dataAgendada"), dataEntregaInicio));
                }
                if (dataEntregaFim != null) {
                    preds.add(cb.lessThanOrEqualTo(ag.get("dataAgendada"), dataEntregaFim));
                }
                if (cliTerm != null) {
                    Root<Cliente> c = sq.from(Cliente.class);
                    preds.add(cb.equal(c.get("idCliente"), ag.get("clienteId")));
                    preds.add(cb.equal(c.get("empresaId"), empresaId));
                    preds.add(cb.equal(c.get("filialId"), filialId));
                    preds.add(cb.like(cb.lower(c.get("nomeRazao")), "%" + cliTerm + "%"));
                }
            }

            sq.where(preds.toArray(Predicate[]::new));
            return cb.exists(sq);
        };
    }

    private boolean podeReatribuirSeparador(HttpServletRequest http) {
        return tenantSupport.can(http, ApexPermission.DELIVERY_SCHEDULE_MANAGE)
                || tenantSupport.can(http, ApexPermission.CONFERENCE_APPROVE_DIVERGENCE);
    }

    private SeparacaoResponseAssembler.ViewContext viewContext(HttpServletRequest http, Long actorUserId) {
        return new SeparacaoResponseAssembler.ViewContext(
                tenantSupport.can(http, ApexPermission.CONFERENCE_APPROVE_DIVERGENCE),
                tenantSupport.can(http, ApexPermission.PICKING_EXECUTE),
                tenantSupport.can(http, ApexPermission.LOADING_CONFIRM),
                actorUserId);
    }

    private LogisticaSeparacaoLote lockLote(Long id, Long empresaId, Long filialId) {
        return loteRepository.findLockedByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Lote de separacao nao encontrado."));
    }

    private String extrairCodigoRetirada(String raw) {
        String trimmed = raw.trim();
        if (trimmed.contains("RET:")) {
            for (String part : trimmed.split("\\|")) {
                if (part.startsWith("RET:") && part.length() > 4) {
                    return part.substring(4).trim();
                }
            }
        }
        return trimmed;
    }

    private String gerarCodigoLote(TipoLoteSeparacao tipo) {
        String prefix = switch (tipo) {
            case AGRUPADA -> "ONDA-";
            case POR_LOCALIZACAO -> "LOC-";
            case INDIVIDUAL -> "SEP-";
        };
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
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

    record CancelamentoLocks(
            LogisticaSeparacaoLote lote,
            Set<Long> agIds,
            List<LogisticaAgendamento> agendamentosLocked,
            Map<Long, Venda> vendasLocked) {
    }

    private record AlocacaoAgItem(LogisticaAgendamentoItem item, BigDecimal quantidade) {
    }

    private record ItemComRateioDraft(LogisticaSeparacaoItem item, List<AlocacaoAgItem> alocacoes) {
    }
}
