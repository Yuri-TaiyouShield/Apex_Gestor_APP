package com.apexgestor.logistica.ordem;

import Model.Cliente;
import Model.Endereco;
import Model.ModalidadeEntrega;
import Model.Produto;
import Model.ProdutoVenda;
import Model.Venda;
import Model.VendaStatus;
import Repository.ClienteRepository;
import Repository.EnderecoRepository;
import Repository.ProdutoRepository;
import Repository.ProdutoVendaRepository;
import Repository.VendaRepository;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.StatusNotaFiscal;
import com.apexgestor.fiscal.repository.NotaFiscalSaidaRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItem;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItemRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaJanelaAtendimento;
import com.apexgestor.logistica.cadastro.LogisticaJanelaAtendimentoRepository;
import com.apexgestor.logistica.carga.CargaRomaneioService;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.LogisticaCargaParadaRepository;
import com.apexgestor.logistica.carga.LogisticaCargaRepository;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.*;
import com.apexgestor.logistica.separacao.ConferenciaStatus;
import com.apexgestor.logistica.separacao.LogisticaConferencia;
import com.apexgestor.logistica.separacao.LogisticaConferenciaRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItem;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItemRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLote;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLoteRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoRateio;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoRateioRepository;
import com.apexgestor.logistica.separacao.SeparacaoStatus;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrdemEntregaService {

    private static final Set<VendaStatus> STATUS_VENDA_BLOQUEADOS = EnumSet.of(
            VendaStatus.CANCELADA, VendaStatus.DEVOLVIDA, VendaStatus.TROCA_TOTAL, VendaStatus.RASCUNHO);

    private static final Set<OrdemEntregaStatus> STATUS_ORDEM_BLOQUEADOS_EDICAO = EnumSet.of(
            OrdemEntregaStatus.EM_TRANSPORTE,
            OrdemEntregaStatus.CHEGADA_DESTINO,
            OrdemEntregaStatus.PARCIALMENTE_ENTREGUE,
            OrdemEntregaStatus.ENTREGUE,
            OrdemEntregaStatus.CANCELADA);

    private static final Set<CargaStatus> STATUS_CARGA_ATIVAS = EnumSet.of(
            CargaStatus.PLANEJADA,
            CargaStatus.EM_CARREGAMENTO,
            CargaStatus.CARREGADA,
            CargaStatus.EM_TRANSITO);

    private static final Set<SeparacaoStatus> STATUS_LOTE_BLOQUEADOS_ORDEM = EnumSet.of(
            SeparacaoStatus.CANCELADA,
            SeparacaoStatus.COM_DIVERGENCIA,
            SeparacaoStatus.AGUARDANDO_LIBERACAO);

    private static final Set<ModalidadeEntrega> MODALIDADES_RETIRADA = EnumSet.of(
            ModalidadeEntrega.RETIRADA_IMEDIATA,
            ModalidadeEntrega.RETIRADA_EXPEDICAO);

    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository itemRepository;
    private final LogisticaOrdemVolumeRepository volumeRepository;
    private final LogisticaOrdemDocumentoRepository documentoRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaAgendamentoItemRepository agendamentoItemRepository;
    private final LogisticaSeparacaoLoteRepository separacaoLoteRepository;
    private final LogisticaSeparacaoItemRepository separacaoItemRepository;
    private final LogisticaSeparacaoRateioRepository separacaoRateioRepository;
    private final LogisticaConferenciaRepository conferenciaRepository;
    private final LogisticaJanelaAtendimentoRepository janelaRepository;
    private final LogisticaCargaParadaRepository cargaParadaRepository;
    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaParametroFilialRepository parametroRepository;
    private final VendaRepository vendaRepository;
    private final ProdutoVendaRepository produtoVendaRepository;
    private final ProdutoRepository produtoRepository;
    private final ClienteRepository clienteRepository;
    private final EnderecoRepository enderecoRepository;
    private final NotaFiscalSaidaRepository notaFiscalRepository;
    private final OrdemEntregaQrSupport qrSupport;
    private final ComercialTenantSupport tenantSupport;

    public OrdemEntregaService(
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository itemRepository,
            LogisticaOrdemVolumeRepository volumeRepository,
            LogisticaOrdemDocumentoRepository documentoRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaAgendamentoItemRepository agendamentoItemRepository,
            LogisticaSeparacaoLoteRepository separacaoLoteRepository,
            LogisticaSeparacaoItemRepository separacaoItemRepository,
            LogisticaSeparacaoRateioRepository separacaoRateioRepository,
            LogisticaConferenciaRepository conferenciaRepository,
            LogisticaJanelaAtendimentoRepository janelaRepository,
            LogisticaCargaParadaRepository cargaParadaRepository,
            LogisticaCargaRepository cargaRepository,
            LogisticaParametroFilialRepository parametroRepository,
            VendaRepository vendaRepository,
            ProdutoVendaRepository produtoVendaRepository,
            ProdutoRepository produtoRepository,
            ClienteRepository clienteRepository,
            EnderecoRepository enderecoRepository,
            NotaFiscalSaidaRepository notaFiscalRepository,
            OrdemEntregaQrSupport qrSupport,
            ComercialTenantSupport tenantSupport) {
        this.ordemRepository = ordemRepository;
        this.itemRepository = itemRepository;
        this.volumeRepository = volumeRepository;
        this.documentoRepository = documentoRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.agendamentoItemRepository = agendamentoItemRepository;
        this.separacaoLoteRepository = separacaoLoteRepository;
        this.separacaoItemRepository = separacaoItemRepository;
        this.separacaoRateioRepository = separacaoRateioRepository;
        this.conferenciaRepository = conferenciaRepository;
        this.janelaRepository = janelaRepository;
        this.cargaParadaRepository = cargaParadaRepository;
        this.cargaRepository = cargaRepository;
        this.parametroRepository = parametroRepository;
        this.vendaRepository = vendaRepository;
        this.produtoVendaRepository = produtoVendaRepository;
        this.produtoRepository = produtoRepository;
        this.clienteRepository = clienteRepository;
        this.enderecoRepository = enderecoRepository;
        this.notaFiscalRepository = notaFiscalRepository;
        this.qrSupport = qrSupport;
        this.tenantSupport = tenantSupport;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrdemEntregaResponse> listar(
            OrdemEntregaStatus status,
            Long clienteId,
            Long vendaId,
            Long agendamentoId,
            LocalDate dataInicio,
            LocalDate dataFim,
            String q,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Set<Long> ordemIdsPorVenda = null;
        if (vendaId != null) {
            ordemIdsPorVenda = itemRepository.findByVendaIdInAndEmpresaIdAndFilialId(List.of(vendaId), empresaId, filialId)
                    .stream().map(LogisticaOrdemEntregaItem::getOrdemEntregaId).collect(Collectors.toSet());
            if (ordemIdsPorVenda.isEmpty()) {
                return PageResponse.from(Page.empty(pageable), o -> null);
            }
        }
        Set<Long> filtroVendaIds = ordemIdsPorVenda;
        Specification<LogisticaOrdemEntrega> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                status != null ? (root, query, cb) -> cb.equal(root.get("status"), status) : null,
                clienteId != null ? (root, query, cb) -> cb.equal(root.get("clienteId"), clienteId) : null,
                agendamentoId != null ? (root, query, cb) -> cb.equal(root.get("agendamentoId"), agendamentoId) : null,
                dataInicio != null ? (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("dataProgramada"), dataInicio) : null,
                dataFim != null ? (root, query, cb) -> cb.lessThanOrEqualTo(root.get("dataProgramada"), dataFim) : null,
                filtroVendaIds != null ? (root, query, cb) -> root.get("idLogisticaOrdemEntrega").in(filtroVendaIds) : null,
                TenantSpecificationUtils.textSearch(q, "numeroOrdem", "clienteNome", "destinatarioNome", "enderecoEntregaResumo"));

        Page<LogisticaOrdemEntrega> page = ordemRepository.findAll(spec, pageable);
        Map<Long, OrdemEntregaResponse> respMap = toResponses(page.getContent(), empresaId, filialId);
        return PageResponse.from(page, o -> respMap.get(o.getIdLogisticaOrdemEntrega()));
    }

    @Transactional(readOnly = true)
    public OrdemEntregaResponse obter(Long id, Long empresaId, Long filialId) {
        LogisticaOrdemEntrega ordem = requireOrdem(id, empresaId, filialId);
        return toResponse(ordem, empresaId, filialId, null);
    }

    @Transactional(readOnly = true)
    public OrdemEntregaResponse obterPorQrToken(String token, Long empresaId, Long filialId) {
        String trimmed = trimToNull(token);
        if (trimmed == null) {
            throw new IllegalArgumentException("QR token da ordem de entrega e obrigatorio.");
        }
        String hash = qrSupport.sha256Hex(trimmed);
        LogisticaOrdemEntrega ordem = ordemRepository.findByQrTokenHashAndEmpresaIdAndFilialId(hash, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ordem de entrega nao encontrada para o QR informado."));
        return toResponse(ordem, empresaId, filialId, null);
    }

    @Transactional
    public OrdemEntregaResponse gerarOrdem(
            CriarOrdemEntregaRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String idempKey = trimToNull(request.idempotencyKey());
        if (idempKey != null) {
            Optional<LogisticaOrdemEntrega> existing = ordemRepository.findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existing.isPresent()) {
                LogisticaOrdemEntrega found = existing.get();
                if (!Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada em outra filial.");
                }
                return toResponse(found, empresaId, filialId, null);
            }
        }

        // Coleta origens sem lock primeiro para impor ordem global de locks:
        // Venda asc -> Agendamento asc -> Lote -> Carga -> Ordem asc
        Set<Long> agendamentoIds = new TreeSet<>();
        if (request.agendamentoId() != null) {
            agendamentoIds.add(request.agendamentoId());
        }
        if (request.agendamentoIds() != null) {
            request.agendamentoIds().stream().filter(Objects::nonNull).forEach(agendamentoIds::add);
        }

        Set<Long> vendaIdsInput = new TreeSet<>();
        if (request.vendaId() != null) {
            vendaIdsInput.add(request.vendaId());
        }
        if (request.vendaIds() != null) {
            request.vendaIds().stream().filter(Objects::nonNull).forEach(vendaIdsInput::add);
        }

        if (request.separacaoLoteId() != null) {
            LogisticaSeparacaoLote sepPreview = separacaoLoteRepository
                    .findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(request.separacaoLoteId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Lote de separacao #" + request.separacaoLoteId() + " nao encontrado."));
            if (sepPreview.getAgendamentoId() != null) {
                agendamentoIds.add(sepPreview.getAgendamentoId());
            }
            List<LogisticaSeparacaoItem> sepItensPreview = separacaoItemRepository
                    .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                            sepPreview.getIdLogisticaSeparacaoLote(), empresaId, filialId);
            List<Long> sepItemIdsPreview = sepItensPreview.stream()
                    .map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
            if (!sepItemIdsPreview.isEmpty()) {
                for (LogisticaSeparacaoRateio r : separacaoRateioRepository
                        .findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                                sepItemIdsPreview, empresaId, filialId)) {
                    if (r.getAgendamentoId() != null) {
                        agendamentoIds.add(r.getAgendamentoId());
                    }
                }
            }
        }

        if (agendamentoIds.isEmpty() && vendaIdsInput.isEmpty()) {
            throw new IllegalArgumentException(
                    "Informe ao menos um agendamentoId(s), separacaoLoteId ou vendaId(s) para gerar a ordem de entrega.");
        }

        if (!agendamentoIds.isEmpty()) {
            for (LogisticaAgendamento agPreview : agendamentoRepository
                    .findByIdLogisticaAgendamentoInAndEmpresaIdAndFilialId(agendamentoIds, empresaId, filialId)) {
                if (agPreview.getVendaId() != null) {
                    vendaIdsInput.add(agPreview.getVendaId());
                }
            }
        }

        // 1. Lock Vendas em ordem ascendente (TreeSet)
        Map<Long, Venda> vendasMap = new LinkedHashMap<>();
        for (Long vId : vendaIdsInput) {
            Venda v = vendaRepository.findLockedByIdVendaAndEmpresaIdAndFilialId(vId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Venda #" + vId + " nao encontrada no escopo da filial."));
            if (v.getStatusOperacional() != null && STATUS_VENDA_BLOQUEADOS.contains(v.getStatusOperacional())) {
                throw new IllegalStateException(
                        "Venda #" + vId + " possui status " + v.getStatusOperacional() + " invalido para ordem de entrega.");
            }
            vendasMap.put(vId, v);
        }

        // 2. Lock Agendamentos em ordem ascendente (TreeSet)
        List<LogisticaAgendamento> agendamentos = new ArrayList<>();
        for (Long agId : agendamentoIds) {
            LogisticaAgendamento ag = agendamentoRepository
                    .findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Agendamento #" + agId + " nao encontrado."));
            if (ag.getStatus() == AgendamentoStatus.CANCELADO || ag.getStatus() == AgendamentoStatus.CONCLUIDO) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Agendamento #" + agId + " com status " + ag.getStatus()
                                + " nao e elegivel para emissao de ordem de entrega.");
            }
            if (ag.getModalidade() != null && MODALIDADES_RETIRADA.contains(ag.getModalidade())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Agendamento #" + agId + " com modalidade " + ag.getModalidade()
                                + " nao permite emissao de ordem de entrega em domicilio.");
            }
            agendamentos.add(ag);
            if (ag.getVendaId() != null && !vendasMap.containsKey(ag.getVendaId())) {
                Venda v = vendaRepository.findLockedByIdVendaAndEmpresaIdAndFilialId(ag.getVendaId(), empresaId, filialId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Venda #" + ag.getVendaId() + " nao encontrada no escopo da filial."));
                if (v.getStatusOperacional() != null && STATUS_VENDA_BLOQUEADOS.contains(v.getStatusOperacional())) {
                    throw new IllegalStateException("Venda #" + ag.getVendaId() + " possui status "
                            + v.getStatusOperacional() + " invalido para ordem de entrega.");
                }
                vendasMap.put(ag.getVendaId(), v);
            }
        }

        // 3. Lock Lote de separacao apos Vendas e Agendamentos
        LogisticaSeparacaoLote sepLote = null;
        Map<Long, LogisticaSeparacaoItem> sepItemPorAgItem = new LinkedHashMap<>();
        Map<Long, BigDecimal> sepQtdPorAgItem = new LinkedHashMap<>();
        if (request.separacaoLoteId() != null) {
            sepLote = separacaoLoteRepository
                    .findLockedByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(request.separacaoLoteId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Lote de separacao #" + request.separacaoLoteId() + " nao encontrado."));
            if (STATUS_LOTE_BLOQUEADOS_ORDEM.contains(sepLote.getStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Lote de separacao #" + sepLote.getIdLogisticaSeparacaoLote()
                                + " com status " + sepLote.getStatus()
                                + " nao e elegivel para gerar ordem de entrega.");
            }
            boolean confConcluida = conferenciaRepository
                    .findFirstByLoteIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmDesc(
                            sepLote.getIdLogisticaSeparacaoLote(), empresaId, filialId, ConferenciaStatus.CANCELADA)
                    .map(c -> c.getStatus() == ConferenciaStatus.CONCLUIDA)
                    .orElse(false);

            List<LogisticaSeparacaoItem> sepItens = separacaoItemRepository
                    .findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                            sepLote.getIdLogisticaSeparacaoLote(), empresaId, filialId);
            List<Long> sepItemIds = sepItens.stream().map(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem).toList();
            List<LogisticaSeparacaoRateio> rateios = sepItemIds.isEmpty()
                    ? List.of()
                    : separacaoRateioRepository.findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
                            sepItemIds, empresaId, filialId);
            Map<Long, LogisticaSeparacaoItem> sepItemById = sepItens.stream()
                    .collect(Collectors.toMap(LogisticaSeparacaoItem::getIdLogisticaSeparacaoItem, i -> i, (a, b) -> a));
            for (LogisticaSeparacaoRateio r : rateios) {
                if (r.getAgendamentoItemId() != null) {
                    LogisticaSeparacaoItem si = sepItemById.get(r.getSeparacaoItemId());
                    if (si != null) {
                        sepItemPorAgItem.put(r.getAgendamentoItemId(), si);
                    }
                    BigDecimal qtdEfetiva = confConcluida
                            ? nvl(r.getQuantidadeConferidaRateada())
                            : (r.getQuantidadeSeparadaRateada().signum() > 0
                                    ? r.getQuantidadeSeparadaRateada()
                                    : r.getQuantidadeRateada());
                    sepQtdPorAgItem.merge(r.getAgendamentoItemId(), nvl(qtdEfetiva), BigDecimal::add);
                }
            }
            for (LogisticaSeparacaoItem si : sepItens) {
                if (si.getAgendamentoItemId() != null && !sepItemPorAgItem.containsKey(si.getAgendamentoItemId())) {
                    sepItemPorAgItem.put(si.getAgendamentoItemId(), si);
                    BigDecimal qtdEfetiva = confConcluida
                            ? nvl(si.getQuantidadeConferida())
                            : (si.getQuantidadeSeparada().signum() > 0
                                    ? si.getQuantidadeSeparada()
                                    : si.getQuantidadeSolicitada());
                    sepQtdPorAgItem.merge(si.getAgendamentoItemId(), nvl(qtdEfetiva), BigDecimal::add);
                }
            }
        }

        // Re-check Idempotency-Key pos-lock para eliminar corrida concorrente na UK
        if (idempKey != null) {
            Optional<LogisticaOrdemEntrega> existingAfterLock = ordemRepository.findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existingAfterLock.isPresent()) {
                LogisticaOrdemEntrega found = existingAfterLock.get();
                if (!Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada em outra filial.");
                }
                return toResponse(found, empresaId, filialId, null);
            }
        }

        // Valida cliente unico (Cenario 4: permite agrupar multiplos pedidos do mesmo cliente/destino)
        Long clienteId = resolverClienteUnico(agendamentos, vendasMap.values());
        Cliente cliente = clienteId != null && clienteId > 0
                ? clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(clienteId, empresaId, filialId).orElse(null)
                : null;

        LogisticaAgendamento agRef = agendamentos.isEmpty() ? null : agendamentos.get(0);
        Venda vendaRef = vendasMap.values().iterator().next();

        Long enderecoId = request.enderecoEntregaId() != null
                ? request.enderecoEntregaId()
                : (agRef != null && agRef.getEnderecoEntregaId() != null
                        ? agRef.getEnderecoEntregaId()
                        : vendaRef.getEnderecoEntregaId());
        Endereco endereco = enderecoId != null
                ? enderecoRepository.findByIdEnderecoAndEmpresaIdAndFilialId(enderecoId, empresaId, filialId)
                        .orElseThrow(() -> new IllegalArgumentException("Endereco #" + enderecoId + " nao encontrado."))
                : null;

        Long regiaoId = request.regiaoId() != null
                ? request.regiaoId()
                : (agRef != null && agRef.getRegiaoId() != null
                        ? agRef.getRegiaoId()
                        : (endereco != null ? endereco.getRegiaoEntregaId() : null));
        Long rotaId = request.rotaId() != null ? request.rotaId() : (agRef != null ? agRef.getRotaId() : null);
        Long janelaId = request.janelaId() != null ? request.janelaId() : (agRef != null ? agRef.getJanelaId() : null);
        LogisticaJanelaAtendimento janela = janelaId != null
                ? janelaRepository.findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(janelaId, empresaId, filialId)
                        .orElseThrow(() -> new IllegalArgumentException("Janela #" + janelaId + " nao encontrada."))
                : null;

        // Monta itens da ordem respeitando entregas parciais e rastreio de vendaId
        List<ItemDraft> itemDrafts = montarItensOrdem(
                request, agendamentos, vendasMap, sepItemPorAgItem, sepQtdPorAgItem, empresaId, filialId);
        if (itemDrafts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao ha saldo disponivel nos agendamentos/pedidos selecionados para emitir nova ordem de entrega.");
        }

        BigDecimal pesoTotal = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal volTotal = BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        for (ItemDraft d : itemDrafts) {
            pesoTotal = pesoTotal.add(d.pesoBrutoKg);
            volTotal = volTotal.add(d.volumeM3);
        }

        BigDecimal valorFreteTotal = vendasMap.values().stream()
                .map(v -> nvl(v.getValorFrete()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        int qtdVolumes = request.volumes() != null && !request.volumes().isEmpty()
                ? request.volumes().size()
                : (request.quantidadeVolumes() != null ? request.quantidadeVolumes() : 1);

        String numeroOrdem = gerarNumeroOrdem();
        String qrSalt = qrSupport.newSalt();
        String qrToken = qrSupport.deriveOpaqueToken(empresaId, filialId, numeroOrdem, qrSalt);
        String qrHash = qrSupport.sha256Hex(qrToken);

        OrdemEntregaStatus statusInicial = resolverStatusInicial(sepLote, agendamentos, empresaId, filialId);

        LogisticaOrdemEntrega ordem = new LogisticaOrdemEntrega();
        ordem.setEmpresaId(empresaId);
        ordem.setFilialId(filialId);
        ordem.setNumeroOrdem(numeroOrdem);
        ordem.setQrTokenSalt(qrSalt);
        ordem.setQrTokenHash(qrHash);
        ordem.setVendaId(vendasMap.size() == 1 ? vendasMap.keySet().iterator().next() : null);
        ordem.setAgendamentoId(agendamentos.size() == 1 ? agendamentos.get(0).getIdLogisticaAgendamento() : null);
        ordem.setSeparacaoLoteId(sepLote != null ? sepLote.getIdLogisticaSeparacaoLote() : null);
        ordem.setClienteId(clienteId != null ? clienteId : 0L);
        ordem.setEnderecoEntregaId(enderecoId);
        ordem.setRegiaoId(regiaoId);
        ordem.setRotaId(rotaId);
        ordem.setJanelaId(janelaId);
        ordem.setJanelaNome(janela != null ? janela.getNome() : null);
        ordem.setStatus(statusInicial);
        ordem.setClienteNome(cliente != null ? cliente.getNomeRazao()
                : (agRef != null ? agRef.getDestinatarioNome() : "Consumidor"));
        ordem.setClienteDocumento(cliente != null ? cliente.getCpfCnpj() : null);
        ordem.setDestinatarioNome(firstNonBlank(
                request.destinatarioNome(),
                agRef != null ? agRef.getDestinatarioNome() : null,
                ordem.getClienteNome()));
        ordem.setDestinatarioTelefone(firstNonBlank(
                request.destinatarioTelefone(),
                agRef != null ? agRef.getDestinatarioTelefone() : null,
                cliente != null ? cliente.getTelefone() : null));
        ordem.setEnderecoEntregaResumo(firstNonBlank(
                request.enderecoEntregaResumo(),
                endereco != null ? formatarEndereco(endereco) : null,
                agRef != null ? agRef.getEnderecoResumo() : null));
        ordem.setEnderecoReferencia(firstNonBlank(
                request.enderecoReferencia(),
                endereco != null ? endereco.getReferencia() : null,
                null));
        ordem.setEnderecoInstrucoesAcesso(firstNonBlank(
                request.enderecoInstrucoesAcesso(),
                endereco != null ? endereco.getInstrucoesAcesso() : null,
                null));
        ordem.setTransporteResumo(trimToNull(request.transporteResumo()));
        ordem.setPesoTotalKg(pesoTotal);
        ordem.setVolumeTotalM3(volTotal);
        ordem.setQuantidadeVolumes(qtdVolumes);
        ordem.setValorFrete(valorFreteTotal);
        ordem.setDataProgramada(request.dataProgramada() != null
                ? request.dataProgramada()
                : (agRef != null && agRef.getDataAgendada() != null ? agRef.getDataAgendada() : LocalDate.now()));
        ordem.setObservacaoMotorista(trimToNull(request.observacaoMotorista()));
        ordem.setInstrucoesManuseio(trimToNull(request.instrucoesManuseio()));
        ordem.setObservacoesInternas(trimToNull(request.observacoesInternas()));
        ordem.setEmitidaEm(LocalDateTime.now());
        ordem.setEmitidaPorUsuarioId(userId);
        ordem.setEmitidaPor(userLogin);
        ordem.setIdempotencyKey(idempKey);

        LogisticaOrdemEntrega saved = ordemRepository.save(ordem);

        List<LogisticaOrdemEntregaItem> itensEntities = new ArrayList<>(itemDrafts.size());
        for (ItemDraft d : itemDrafts) {
            LogisticaOrdemEntregaItem it = new LogisticaOrdemEntregaItem();
            it.setEmpresaId(empresaId);
            it.setFilialId(filialId);
            it.setOrdemEntregaId(saved.getIdLogisticaOrdemEntrega());
            it.setVendaId(d.vendaId);
            it.setAgendamentoId(d.agendamentoId);
            it.setAgendamentoItemId(d.agendamentoItemId);
            it.setProdutoId(d.produtoId);
            it.setDescricaoProduto(d.descricaoProduto);
            it.setCodigoBarras(d.codigoBarras);
            it.setUnidadeMedida(d.unidadeMedida);
            it.setQuantidadeProgramada(d.quantidadeProgramada);
            it.setPesoBrutoKg(d.pesoBrutoKg);
            it.setVolumeM3(d.volumeM3);
            it.setLoteProduto(d.loteProduto);
            it.setNumeroSerie(d.numeroSerie);
            it.setValidadeProduto(d.validadeProduto);
            it.setFragil(d.fragil);
            itensEntities.add(it);
        }
        itemRepository.saveAll(itensEntities);

        // Volumes
        List<LogisticaOrdemVolume> volumes = criarVolumesIniciais(saved, request.volumes(), qtdVolumes);
        volumeRepository.saveAll(volumes);

        // Documentos automaticos (Vendas + NF-e/NFC-e existentes sem duplicar emissao fiscal)
        vincularDocumentosAutomaticos(saved, vendasMap, empresaId, filialId);

        // Atualiza lote de separacao se estava AGUARDANDO_ORDEM_ENTREGA
        if (sepLote != null && sepLote.getStatus() == SeparacaoStatus.AGUARDANDO_ORDEM_ENTREGA) {
            sepLote.setStatus(SeparacaoStatus.SEPARACAO_CONCLUIDA);
            separacaoLoteRepository.save(sepLote);
        }

        tenantSupport.audit(
                "EMITIR_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                saved.getIdLogisticaOrdemEntrega(),
                null,
                "numero=" + saved.getNumeroOrdem()
                        + ",status=" + saved.getStatus()
                        + ",vendas=" + vendasMap.keySet()
                        + ",volumes=" + saved.getQuantidadeVolumes(),
                httpRequest,
                "Emissao de ordem de entrega");

        return toResponse(saved, empresaId, filialId, null);
    }

    @Transactional
    public OrdemEntregaResponse gerarVolumes(
            Long ordemId,
            GerarVolumesRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        // Ordem global de locks: Carga asc -> Ordem
        List<LogisticaCarga> cargasLocked = lockCargasDaOrdemEmOrdemAsc(ordemId, empresaId, filialId);
        LogisticaOrdemEntrega ordem = requireOrdemLocked(ordemId, empresaId, filialId);
        validarEditavelPreTransporte(ordem, "regerar volumes");

        List<LogisticaOrdemVolume> atuais = volumeRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                        ordemId, empresaId, filialId);
        if (atuais.stream().anyMatch(LogisticaOrdemVolume::isCarregado)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel regerar volumes pois ja existem volumes carregados.");
        }
        if (!atuais.isEmpty()) {
            volumeRepository.deleteAll(atuais);
            volumeRepository.flush();
        }
        int qtd = request.quantidadeVolumes();
        List<LogisticaOrdemVolume> novos = criarVolumesPadrao(ordem, qtd, trimToNull(request.descricaoPadrao()));
        volumeRepository.saveAll(novos);

        ordem.setQuantidadeVolumes(qtd);
        ordemRepository.save(ordem);
        sincronizarTotaisCargaSeAlocada(cargasLocked, empresaId, filialId);

        tenantSupport.audit(
                "GERAR_VOLUMES_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                ordemId,
                "volumes=" + atuais.size(),
                "volumes=" + qtd,
                httpRequest,
                "Geracao de volumes com etiqueta");
        return toResponse(ordem, empresaId, filialId, null);
    }

    @Transactional
    public OrdemEntregaResponse adicionarVolume(
            Long ordemId,
            CriarVolumeRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        // Ordem global de locks: Carga asc -> Ordem
        List<LogisticaCarga> cargasLocked = lockCargasDaOrdemEmOrdemAsc(ordemId, empresaId, filialId);
        LogisticaOrdemEntrega ordem = requireOrdemLocked(ordemId, empresaId, filialId);
        validarEditavelPreTransporte(ordem, "adicionar volume");

        List<LogisticaOrdemVolume> existentes = new ArrayList<>(volumeRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                        ordemId, empresaId, filialId));
        int novoTotal = existentes.size() + 1;
        for (int i = 0; i < existentes.size(); i++) {
            LogisticaOrdemVolume v = existentes.get(i);
            v.setNumeroSequencia(i + 1);
            v.setTotalVolumes(novoTotal);
            v.setEtiquetaCodigo(formatarEtiqueta(ordem.getNumeroOrdem(), i + 1, novoTotal));
        }

        LogisticaOrdemVolume novo = new LogisticaOrdemVolume();
        novo.setEmpresaId(empresaId);
        novo.setFilialId(filialId);
        novo.setOrdemEntregaId(ordemId);
        novo.setNumeroSequencia(novoTotal);
        novo.setTotalVolumes(novoTotal);
        novo.setCodigoVolume(gerarCodigoVolume(ordem.getNumeroOrdem(), novoTotal));
        novo.setEtiquetaCodigo(formatarEtiqueta(ordem.getNumeroOrdem(), novoTotal, novoTotal));
        novo.setPesoKg(nvl(request.pesoKg()).setScale(4, RoundingMode.HALF_UP));
        novo.setVolumeM3(nvl(request.volumeM3()).setScale(6, RoundingMode.HALF_UP));
        novo.setDescricao(trimToNull(request.descricao()));
        existentes.add(novo);

        volumeRepository.saveAll(existentes);
        ordem.setQuantidadeVolumes(novoTotal);
        ordemRepository.save(ordem);
        sincronizarTotaisCargaSeAlocada(cargasLocked, empresaId, filialId);

        tenantSupport.audit(
                "ADICIONAR_VOLUME_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                ordemId,
                "volumes=" + (novoTotal - 1),
                "volumes=" + novoTotal + ",codigo=" + novo.getCodigoVolume(),
                httpRequest,
                "Inclusao manual de volume");
        return toResponse(ordem, empresaId, filialId, null);
    }

    @Transactional
    public OrdemEntregaResponse removerVolume(
            Long ordemId,
            Long volumeId,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        // Ordem global de locks: Carga asc -> Ordem
        List<LogisticaCarga> cargasLocked = lockCargasDaOrdemEmOrdemAsc(ordemId, empresaId, filialId);
        LogisticaOrdemEntrega ordem = requireOrdemLocked(ordemId, empresaId, filialId);
        validarEditavelPreTransporte(ordem, "remover volume");

        LogisticaOrdemVolume alvo = volumeRepository
                .findLockedByIdLogisticaOrdemVolumeAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                        volumeId, ordemId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Volume nao encontrado para esta ordem."));
        if (alvo.isCarregado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Volume ja carregado nao pode ser removido.");
        }
        volumeRepository.delete(alvo);
        volumeRepository.flush();

        List<LogisticaOrdemVolume> restantes = volumeRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                        ordemId, empresaId, filialId);
        int total = restantes.size();
        for (int i = 0; i < total; i++) {
            LogisticaOrdemVolume v = restantes.get(i);
            v.setNumeroSequencia(i + 1);
            v.setTotalVolumes(total);
            v.setEtiquetaCodigo(formatarEtiqueta(ordem.getNumeroOrdem(), i + 1, total));
        }
        if (!restantes.isEmpty()) {
            volumeRepository.saveAll(restantes);
        }
        ordem.setQuantidadeVolumes(Math.max(1, total));
        ordemRepository.save(ordem);
        sincronizarTotaisCargaSeAlocada(cargasLocked, empresaId, filialId);

        tenantSupport.audit(
                "REMOVER_VOLUME_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                ordemId,
                "volumeId=" + volumeId,
                "volumesRestantes=" + total,
                httpRequest,
                "Remocao de volume da ordem");
        return toResponse(ordem, empresaId, filialId, null);
    }

    @Transactional
    public OrdemEntregaResponse vincularDocumento(
            Long ordemId,
            VincularDocumentoRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        LogisticaOrdemEntrega ordem = requireOrdemLocked(ordemId, empresaId, filialId);
        if (ordem.getStatus() == OrdemEntregaStatus.CANCELADA) {
            throw new IllegalStateException("Nao e possivel vincular documentos a ordem cancelada.");
        }
        if (request.referenciaId() != null && documentoRepository
                .existsByOrdemEntregaIdAndTipoDocumentoAndReferenciaIdAndEmpresaIdAndFilialId(
                        ordemId, request.tipoDocumento(), request.referenciaId(), empresaId, filialId)) {
            return toResponse(ordem, empresaId, filialId, null);
        }
        LogisticaOrdemDocumento doc = new LogisticaOrdemDocumento();
        doc.setEmpresaId(empresaId);
        doc.setFilialId(filialId);
        doc.setOrdemEntregaId(ordemId);
        doc.setTipoDocumento(request.tipoDocumento());
        doc.setReferenciaId(request.referenciaId());
        doc.setNumeroDocumento(request.numeroDocumento().trim());
        doc.setChaveAcesso(trimToNull(request.chaveAcesso()));
        doc.setObservacao(trimToNull(request.observacao()));
        documentoRepository.save(doc);

        tenantSupport.audit(
                "VINCULAR_DOCUMENTO_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                ordemId,
                null,
                "tipo=" + doc.getTipoDocumento() + ",numero=" + doc.getNumeroDocumento(),
                httpRequest,
                "Vinculo de documento a ordem de entrega");
        return toResponse(ordem, empresaId, filialId, null);
    }

    @Transactional
    public OrdemEntregaResponse removerDocumento(
            Long ordemId,
            Long docId,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        LogisticaOrdemEntrega ordem = requireOrdemLocked(ordemId, empresaId, filialId);
        validarEditavelPreTransporte(ordem, "remover documento");
        LogisticaOrdemDocumento doc = documentoRepository
                .findByIdLogisticaOrdemDocumentoAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                        docId, ordemId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Documento nao encontrado nesta ordem."));
        documentoRepository.delete(doc);
        tenantSupport.audit(
                "REMOVER_DOCUMENTO_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                ordemId,
                "tipo=" + doc.getTipoDocumento() + ",numero=" + doc.getNumeroDocumento(),
                null,
                httpRequest,
                "Remocao de documento da ordem de entrega");
        return toResponse(ordem, empresaId, filialId, null);
    }

    /**
     * Cenario 11: Alteracao de data, janela ou endereco apos emissao da ordem.
     * Valida impacto em carga/transito, exige DISPATCH_AUTHORIZE se ja estiver em carga ativa,
     * registra historico detalhado valorAnterior -> valorNovo no AuditTrailService e sincroniza agendamentos.
     */
    @Transactional
    public OrdemEntregaResponse reagendarDestino(
            Long ordemId,
            ReagendarDestinoOrdemRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        // Leitura previa sem lock para impor ordem global: Agendamento asc -> Carga asc -> Ordem
        LogisticaOrdemEntrega ordemPreview = requireOrdem(ordemId, empresaId, filialId);
        Set<Long> agIdsSinc = new TreeSet<>();
        if (ordemPreview.getAgendamentoId() != null) {
            agIdsSinc.add(ordemPreview.getAgendamentoId());
        }
        List<LogisticaOrdemEntregaItem> itensPreview = itemRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordemId, empresaId, filialId);
        for (LogisticaOrdemEntregaItem it : itensPreview) {
            if (it.getAgendamentoId() != null) {
                agIdsSinc.add(it.getAgendamentoId());
            }
        }
        List<LogisticaAgendamento> agendamentosLocked = new ArrayList<>();
        for (Long agId : agIdsSinc) {
            agendamentoRepository.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .ifPresent(agendamentosLocked::add);
        }

        List<LogisticaCarga> cargasLocked = lockCargasDaOrdemEmOrdemAsc(ordemId, empresaId, filialId);
        Map<Long, LogisticaCarga> cargasMap = cargasLocked.stream()
                .collect(Collectors.toMap(LogisticaCarga::getIdLogisticaCarga, c -> c, (a, b) -> a));

        LogisticaOrdemEntrega ordem = requireOrdemLocked(ordemId, empresaId, filialId);
        if (STATUS_ORDEM_BLOQUEADOS_EDICAO.contains(ordem.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ordem #" + ordem.getNumeroOrdem() + " com status " + ordem.getStatus()
                            + " nao permite reagendamento/alteracao de destino direta.");
        }

        // Calcula impacto em carga ativa / transito (com Carga ja travada antes da Ordem)
        List<LogisticaCargaParada> paradas = cargaParadaRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialId(ordemId, empresaId, filialId);
        LogisticaCarga cargaAtiva = null;
        LogisticaCargaParada paradaAtiva = null;
        for (LogisticaCargaParada p : paradas) {
            LogisticaCarga c = cargasMap.get(p.getCargaId());
            if (c != null && STATUS_CARGA_ATIVAS.contains(c.getStatus())) {
                cargaAtiva = c;
                paradaAtiva = p;
                break;
            }
        }

        if (cargaAtiva != null && cargaAtiva.getStatus() == CargaStatus.EM_TRANSITO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ordem #" + ordem.getNumeroOrdem() + " ja esta em transito na carga "
                            + cargaAtiva.getNumeroRomaneio() + ". Utilize registro de ocorrencia/retorno.");
        }

        boolean emCargaAtiva = cargaAtiva != null;
        if (emCargaAtiva) {
            tenantSupport.requirePermission(
                    httpRequest,
                    ApexPermission.DISPATCH_AUTHORIZE,
                    "Logistica",
                    "alterar data/destino de ordem ja alocada em carga");
        }

        String valorAnterior = snapshotAlteracao(ordem);

        boolean mudouData = false;
        if (request.novaDataProgramada() != null && !Objects.equals(request.novaDataProgramada(), ordem.getDataProgramada())) {
            ordem.setDataProgramada(request.novaDataProgramada());
            mudouData = true;
        }
        if (request.novaJanelaId() != null) {
            LogisticaJanelaAtendimento novaJanela = janelaRepository
                    .findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(request.novaJanelaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Janela #" + request.novaJanelaId() + " nao encontrada."));
            ordem.setJanelaId(novaJanela.getIdLogisticaJanelaAtendimento());
            ordem.setJanelaNome(novaJanela.getNome());
        }
        if (request.novoEnderecoEntregaId() != null) {
            Endereco novoEnd = enderecoRepository
                    .findByIdEnderecoAndEmpresaIdAndFilialId(request.novoEnderecoEntregaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Endereco #" + request.novoEnderecoEntregaId() + " nao encontrado."));
            ordem.setEnderecoEntregaId(novoEnd.getIdEndereco());
            ordem.setEnderecoEntregaResumo(firstNonBlank(request.novoEnderecoResumo(), formatarEndereco(novoEnd), null));
            ordem.setEnderecoReferencia(firstNonBlank(request.novaReferencia(), novoEnd.getReferencia(), null));
            ordem.setEnderecoInstrucoesAcesso(firstNonBlank(
                    request.novasInstrucoesAcesso(), novoEnd.getInstrucoesAcesso(), null));
            if (novoEnd.getRegiaoEntregaId() != null) {
                ordem.setRegiaoId(novoEnd.getRegiaoEntregaId());
            }
        } else if (trimToNull(request.novoEnderecoResumo()) != null) {
            ordem.setEnderecoEntregaResumo(request.novoEnderecoResumo().trim());
        }
        if (trimToNull(request.novaReferencia()) != null) {
            ordem.setEnderecoReferencia(request.novaReferencia().trim());
        }
        if (trimToNull(request.novasInstrucoesAcesso()) != null) {
            ordem.setEnderecoInstrucoesAcesso(request.novasInstrucoesAcesso().trim());
        }
        if (trimToNull(request.novoDestinatarioNome()) != null) {
            ordem.setDestinatarioNome(request.novoDestinatarioNome().trim());
        }
        if (trimToNull(request.novoDestinatarioTelefone()) != null) {
            ordem.setDestinatarioTelefone(request.novoDestinatarioTelefone().trim());
        }
        if (trimToNull(request.observacaoMotorista()) != null) {
            ordem.setObservacaoMotorista(request.observacaoMotorista().trim());
        }

        if (mudouData && !emCargaAtiva && ordem.getStatus() != OrdemEntregaStatus.CARREGADA) {
            ordem.setStatus(OrdemEntregaStatus.REAGENDADA);
        }
        ordemRepository.save(ordem);

        // Atualiza parada na carga ativa se houver
        if (paradaAtiva != null) {
            paradaAtiva.setEnderecoResumo(ordem.getEnderecoEntregaResumo());
            cargaParadaRepository.save(paradaAtiva);
        }

        // Sincroniza todos os agendamentos ja travados previamente (ordem global respeitada)
        for (LogisticaAgendamento ag : agendamentosLocked) {
            if (ag.getStatus() != AgendamentoStatus.CANCELADO && ag.getStatus() != AgendamentoStatus.CONCLUIDO) {
                if (ordem.getDataProgramada() != null) {
                    ag.setDataAgendada(ordem.getDataProgramada());
                }
                if (ordem.getJanelaId() != null) {
                    ag.setJanelaId(ordem.getJanelaId());
                }
                if (ordem.getEnderecoEntregaId() != null) {
                    ag.setEnderecoEntregaId(ordem.getEnderecoEntregaId());
                }
                if (ordem.getEnderecoEntregaResumo() != null) {
                    ag.setEnderecoResumo(ordem.getEnderecoEntregaResumo());
                }
                if (ordem.getDestinatarioNome() != null) {
                    ag.setDestinatarioNome(ordem.getDestinatarioNome());
                }
                if (ordem.getDestinatarioTelefone() != null) {
                    ag.setDestinatarioTelefone(ordem.getDestinatarioTelefone());
                }
                ag.setMotivoReagendamento(request.motivo().trim());
                if (mudouData && (ag.getStatus() == AgendamentoStatus.AGENDADO
                        || ag.getStatus() == AgendamentoStatus.REAGENDADO)) {
                    ag.setStatus(AgendamentoStatus.REAGENDADO);
                }
                agendamentoRepository.save(ag);
            }
        }

        String valorNovo = snapshotAlteracao(ordem);
        boolean requerReplanejamento = emCargaAtiva
                && (mudouData || !Objects.equals(cargaAtiva.getDataProgramada(), ordem.getDataProgramada()));
        String msgImpacto = emCargaAtiva
                ? "Ordem alocada na carga " + cargaAtiva.getNumeroRomaneio() + " (" + cargaAtiva.getStatus() + ")."
                        + (requerReplanejamento ? " Replanejamento de carga recomendado." : " Endereco/parada sincronizado.")
                : "Ordem fora de carga; agendamento(s) sincronizado(s) sem impacto em frota.";

        ImpactoAlteracaoOrdemResponse impacto = new ImpactoAlteracaoOrdemResponse(
                emCargaAtiva,
                cargaAtiva != null ? cargaAtiva.getIdLogisticaCarga() : null,
                cargaAtiva != null ? cargaAtiva.getNumeroRomaneio() : null,
                false,
                requerReplanejamento,
                msgImpacto);

        tenantSupport.audit(
                "REAGENDAR_DESTINO_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                ordemId,
                valorAnterior,
                valorNovo + " | impacto=" + msgImpacto,
                httpRequest,
                request.motivo().trim());

        return toResponse(ordem, empresaId, filialId, impacto);
    }

    @Transactional
    public OrdemEntregaResponse cancelar(
            Long ordemId,
            CancelarOrdemEntregaRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        // Ordem global de locks: Carga asc -> Ordem
        List<LogisticaCarga> cargasLocked = lockCargasDaOrdemEmOrdemAsc(ordemId, empresaId, filialId);
        LogisticaOrdemEntrega ordem = requireOrdemLocked(ordemId, empresaId, filialId);
        if (ordem.getStatus() == OrdemEntregaStatus.CANCELADA) {
            return toResponse(ordem, empresaId, filialId, null);
        }
        if (STATUS_ORDEM_BLOQUEADOS_EDICAO.contains(ordem.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ordem em status " + ordem.getStatus() + " nao pode ser cancelada diretamente.");
        }
        boolean emCargaAtiva = cargasLocked.stream().anyMatch(c -> STATUS_CARGA_ATIVAS.contains(c.getStatus()));
        if (!emCargaAtiva) {
            List<LogisticaCargaParada> paradas = cargaParadaRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialId(ordemId, empresaId, filialId);
            if (!paradas.isEmpty()) {
                Set<Long> cargaIds = paradas.stream().map(LogisticaCargaParada::getCargaId).collect(Collectors.toSet());
                emCargaAtiva = cargaRepository.findByIdLogisticaCargaInAndEmpresaIdAndFilialId(cargaIds, empresaId, filialId)
                        .stream().anyMatch(c -> STATUS_CARGA_ATIVAS.contains(c.getStatus()));
            }
        }
        if (emCargaAtiva) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Remova a ordem da carga ativa antes de cancelar.");
        }
        OrdemEntregaStatus anterior = ordem.getStatus();
        ordem.setStatus(OrdemEntregaStatus.CANCELADA);
        ordem.setObservacoesInternas(appendObs(ordem.getObservacoesInternas(), "Cancelada: " + request.motivo().trim()));
        ordemRepository.save(ordem);

        tenantSupport.audit(
                "CANCELAR_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                ordemId,
                "status=" + anterior,
                "status=CANCELADA",
                httpRequest,
                request.motivo().trim());
        return toResponse(ordem, empresaId, filialId, null);
    }

    @Transactional
    public OrdemEntregaResponse registrarReimpressaoPdf(
            Long ordemId,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        LogisticaOrdemEntrega ordem = requireOrdemLocked(ordemId, empresaId, filialId);
        int anterior = ordem.getReimpressoesCount();
        ordem.setReimpressoesCount(anterior + 1);
        ordemRepository.save(ordem);

        tenantSupport.audit(
                "REIMPRESSAO_ORDEM_ENTREGA",
                "LogisticaOrdemEntrega",
                ordemId,
                "reimpressoesCount=" + anterior,
                "reimpressoesCount=" + ordem.getReimpressoesCount(),
                httpRequest,
                "Emissao/reimpressao de PDF da Ordem de Entrega " + ordem.getNumeroOrdem());
        return toResponse(ordem, empresaId, filialId, null);
    }

    // --- Metodos internos auxiliares ---

    private List<ItemDraft> montarItensOrdem(
            CriarOrdemEntregaRequest request,
            List<LogisticaAgendamento> agendamentos,
            Map<Long, Venda> vendasMap,
            Map<Long, LogisticaSeparacaoItem> sepItemPorAgItem,
            Map<Long, BigDecimal> sepQtdPorAgItem,
            Long empresaId,
            Long filialId) {
        List<ItemDraft> drafts = new ArrayList<>();
        Map<Long, Produto> produtosCache = new LinkedHashMap<>();

        if (!agendamentos.isEmpty()) {
            List<Long> agIds = agendamentos.stream().map(LogisticaAgendamento::getIdLogisticaAgendamento).toList();
            List<LogisticaAgendamentoItem> agItens = agendamentoItemRepository
                    .findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                            agIds, empresaId, filialId);
            List<Long> agItemIds = agItens.stream().map(LogisticaAgendamentoItem::getIdLogisticaAgendamentoItem).toList();
            Map<Long, BigDecimal> jaEmitidoPorAgItem = calcularJaEmitidoPorAgItem(agItemIds, empresaId, filialId);

            Set<Long> prodIds = agItens.stream().map(LogisticaAgendamentoItem::getProdutoId).collect(Collectors.toSet());
            carregarProdutos(prodIds, empresaId, filialId, produtosCache);

            Map<Long, CriarOrdemItemRequest> overridePorAgItem = new LinkedHashMap<>();
            Map<String, CriarOrdemItemRequest> overridePorVendaProd = new LinkedHashMap<>();
            boolean filtroParcial = request.itens() != null && !request.itens().isEmpty();
            if (filtroParcial) {
                for (CriarOrdemItemRequest ir : request.itens()) {
                    if (ir.agendamentoItemId() != null) {
                        overridePorAgItem.put(ir.agendamentoItemId(), ir);
                    } else {
                        overridePorVendaProd.put((ir.vendaId() != null ? ir.vendaId() : 0L) + "|" + ir.produtoId(), ir);
                    }
                }
            }

            for (LogisticaAgendamentoItem ai : agItens) {
                BigDecimal baseDisponivel = sepQtdPorAgItem.containsKey(ai.getIdLogisticaAgendamentoItem())
                        ? sepQtdPorAgItem.get(ai.getIdLogisticaAgendamentoItem())
                        : nvl(ai.getQuantidadeSolicitada());
                BigDecimal jaEmitido = nvl(jaEmitidoPorAgItem.get(ai.getIdLogisticaAgendamentoItem()));
                BigDecimal saldo = baseDisponivel.subtract(jaEmitido).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
                if (saldo.signum() <= 0) {
                    continue;
                }

                CriarOrdemItemRequest ov = overridePorAgItem.get(ai.getIdLogisticaAgendamentoItem());
                if (ov == null) {
                    ov = overridePorVendaProd.get(ai.getVendaId() + "|" + ai.getProdutoId());
                }
                if (ov == null) {
                    ov = overridePorVendaProd.get("0|" + ai.getProdutoId());
                }
                if (filtroParcial && ov == null) {
                    continue;
                }

                BigDecimal qtdProgramada = ov != null
                        ? ov.quantidadeProgramada().setScale(4, RoundingMode.HALF_UP)
                        : saldo;
                if (qtdProgramada.compareTo(saldo) > 0) {
                    throw new IllegalArgumentException(
                            "Quantidade programada (" + qtdProgramada + ") excede saldo disponivel (" + saldo
                                    + ") para o produto " + ai.getDescricaoProduto() + ".");
                }

                Produto prod = produtosCache.get(ai.getProdutoId());
                LogisticaSeparacaoItem si = sepItemPorAgItem.get(ai.getIdLogisticaAgendamentoItem());

                BigDecimal pesoUnit = prod != null ? nvl(prod.getPesoBrutoKg()) : BigDecimal.ZERO;
                BigDecimal volUnit = prod != null ? nvl(prod.getVolumeM3()) : BigDecimal.ZERO;
                BigDecimal pesoItem = pesoUnit.multiply(qtdProgramada).setScale(4, RoundingMode.HALF_UP);
                BigDecimal volItem = volUnit.multiply(qtdProgramada).setScale(6, RoundingMode.HALF_UP);

                drafts.add(new ItemDraft(
                        ai.getVendaId(),
                        ai.getAgendamentoId(),
                        ai.getIdLogisticaAgendamentoItem(),
                        ai.getProdutoId(),
                        ai.getDescricaoProduto(),
                        prod != null ? prod.getCodigoBarras() : null,
                        defaultStr(ai.getUnidadeMedida(), "UN"),
                        qtdProgramada,
                        pesoItem,
                        volItem,
                        ov != null && trimToNull(ov.loteProduto()) != null
                                ? ov.loteProduto().trim() : (si != null ? si.getLoteProduto() : null),
                        ov != null && trimToNull(ov.numeroSerie()) != null
                                ? ov.numeroSerie().trim() : (si != null ? si.getNumeroSerie() : null),
                        ov != null && ov.validadeProduto() != null
                                ? ov.validadeProduto() : (si != null ? si.getValidadeProduto() : null),
                        (si != null && si.isFragil()) || (prod != null && prod.isFragil())));
            }
            return drafts;
        }

        // Origem direta de Venda(s)/PDV
        List<Long> vendaIds = new ArrayList<>(vendasMap.keySet());
        List<ProdutoVenda> itensVenda = produtoVendaRepository
                .findByVendaIdVendaInAndVendaEmpresaIdAndVendaFilialId(vendaIds, empresaId, filialId);
        Map<String, BigDecimal> jaEmitidoPorVendaProd = calcularJaEmitidoPorVendaProduto(vendaIds, empresaId, filialId);

        Set<Long> prodIds = itensVenda.stream()
                .filter(pv -> pv.getProduto() != null && pv.getProduto().getIdProduto() != null)
                .map(pv -> pv.getProduto().getIdProduto())
                .collect(Collectors.toSet());
        carregarProdutos(prodIds, empresaId, filialId, produtosCache);

        Map<String, CriarOrdemItemRequest> overrideMap = new LinkedHashMap<>();
        boolean filtroParcial = request.itens() != null && !request.itens().isEmpty();
        if (filtroParcial) {
            for (CriarOrdemItemRequest ir : request.itens()) {
                overrideMap.put((ir.vendaId() != null ? ir.vendaId() : vendaIds.get(0)) + "|" + ir.produtoId(), ir);
            }
        }

        for (ProdutoVenda pv : itensVenda) {
            if (pv.getProduto() == null || pv.getProduto().getIdProduto() == null) {
                continue;
            }
            Long vId = pv.getVenda().getIdVenda();
            Long pId = pv.getProduto().getIdProduto();
            BigDecimal qtdVenda = pv.getQtdEntregaDomicilio() != null && pv.getQtdEntregaDomicilio().signum() > 0
                    ? pv.getQtdEntregaDomicilio()
                    : nvl(pv.getQuantidade());
            BigDecimal jaEmitido = nvl(jaEmitidoPorVendaProd.get(vId + "|" + pId));
            BigDecimal saldo = qtdVenda.subtract(jaEmitido).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            if (saldo.signum() <= 0) {
                continue;
            }
            CriarOrdemItemRequest ov = overrideMap.get(vId + "|" + pId);
            if (filtroParcial && ov == null) {
                continue;
            }
            BigDecimal qtdProgramada = ov != null
                    ? ov.quantidadeProgramada().setScale(4, RoundingMode.HALF_UP)
                    : saldo;
            if (qtdProgramada.compareTo(saldo) > 0) {
                throw new IllegalArgumentException(
                        "Quantidade programada (" + qtdProgramada + ") excede saldo disponivel (" + saldo + ") na venda #" + vId + ".");
            }
            Produto prod = produtosCache.getOrDefault(pId, pv.getProduto());
            BigDecimal pesoItem = nvl(prod.getPesoBrutoKg()).multiply(qtdProgramada).setScale(4, RoundingMode.HALF_UP);
            BigDecimal volItem = nvl(prod.getVolumeM3()).multiply(qtdProgramada).setScale(6, RoundingMode.HALF_UP);

            drafts.add(new ItemDraft(
                    vId,
                    null,
                    null,
                    pId,
                    defaultStr(prod.getDescricao(), "Produto #" + pId),
                    prod.getCodigoBarras(),
                    defaultStr(pv.getUnidadeVenda(), defaultStr(prod.getUnidadeMedida(), "UN")),
                    qtdProgramada,
                    pesoItem,
                    volItem,
                    ov != null ? trimToNull(ov.loteProduto()) : null,
                    ov != null ? trimToNull(ov.numeroSerie()) : null,
                    ov != null ? ov.validadeProduto() : null,
                    prod.isFragil()));
        }
        return drafts;
    }

    private Map<Long, BigDecimal> calcularJaEmitidoPorAgItem(List<Long> agItemIds, Long empresaId, Long filialId) {
        if (agItemIds.isEmpty()) {
            return Map.of();
        }
        List<LogisticaOrdemEntregaItem> itensExistentes = itemRepository
                .findByAgendamentoItemIdInAndEmpresaIdAndFilialId(agItemIds, empresaId, filialId);
        if (itensExistentes.isEmpty()) {
            return Map.of();
        }
        Set<Long> ordIds = itensExistentes.stream().map(LogisticaOrdemEntregaItem::getOrdemEntregaId).collect(Collectors.toSet());
        Set<Long> ordAtivas = ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordIds, empresaId, filialId)
                .stream()
                .filter(o -> o.getStatus() != OrdemEntregaStatus.CANCELADA)
                .map(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega)
                .collect(Collectors.toSet());
        Map<Long, BigDecimal> map = new LinkedHashMap<>();
        for (LogisticaOrdemEntregaItem it : itensExistentes) {
            if (it.getAgendamentoItemId() != null && ordAtivas.contains(it.getOrdemEntregaId())) {
                map.merge(it.getAgendamentoItemId(), nvl(it.getQuantidadeProgramada()), BigDecimal::add);
            }
        }
        return map;
    }

    private Map<String, BigDecimal> calcularJaEmitidoPorVendaProduto(List<Long> vendaIds, Long empresaId, Long filialId) {
        List<LogisticaOrdemEntregaItem> itensExistentes = itemRepository
                .findByVendaIdInAndEmpresaIdAndFilialId(vendaIds, empresaId, filialId);
        if (itensExistentes.isEmpty()) {
            return Map.of();
        }
        Set<Long> ordIds = itensExistentes.stream().map(LogisticaOrdemEntregaItem::getOrdemEntregaId).collect(Collectors.toSet());
        Set<Long> ordAtivas = ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordIds, empresaId, filialId)
                .stream()
                .filter(o -> o.getStatus() != OrdemEntregaStatus.CANCELADA)
                .map(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega)
                .collect(Collectors.toSet());
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        for (LogisticaOrdemEntregaItem it : itensExistentes) {
            if (ordAtivas.contains(it.getOrdemEntregaId())) {
                map.merge(it.getVendaId() + "|" + it.getProdutoId(), nvl(it.getQuantidadeProgramada()), BigDecimal::add);
            }
        }
        return map;
    }

    private OrdemEntregaStatus resolverStatusInicial(
            LogisticaSeparacaoLote sepLote,
            List<LogisticaAgendamento> agendamentos,
            Long empresaId,
            Long filialId) {
        if (sepLote != null) {
            boolean confConcluida = conferenciaRepository
                    .findFirstByLoteIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmDesc(
                            sepLote.getIdLogisticaSeparacaoLote(), empresaId, filialId, ConferenciaStatus.CANCELADA)
                    .map(c -> c.getStatus() == ConferenciaStatus.CONCLUIDA)
                    .orElse(false);
            if (confConcluida
                    || sepLote.getStatus() == SeparacaoStatus.SEPARACAO_CONCLUIDA
                    || sepLote.getStatus() == SeparacaoStatus.AGUARDANDO_ORDEM_ENTREGA) {
                return OrdemEntregaStatus.AGUARDANDO_CARREGAMENTO;
            }
            if (sepLote.getStatus() == SeparacaoStatus.AGUARDANDO_CONFERENCIA
                    || sepLote.getStatus() == SeparacaoStatus.SEPARACAO_PARCIAL) {
                return OrdemEntregaStatus.SEPARADA;
            }
            return OrdemEntregaStatus.EM_SEPARACAO;
        }
        return agendamentos.isEmpty() ? OrdemEntregaStatus.PENDENTE : OrdemEntregaStatus.AGENDADA;
    }

    private Long resolverClienteUnico(List<LogisticaAgendamento> agendamentos, Collection<Venda> vendas) {
        Set<Long> clienteIds = new LinkedHashSet<>();
        for (LogisticaAgendamento ag : agendamentos) {
            if (ag.getClienteId() != null && ag.getClienteId() > 0) {
                clienteIds.add(ag.getClienteId());
            }
        }
        for (Venda v : vendas) {
            if (v.getCliente() != null && v.getCliente().getIdCliente() != null) {
                clienteIds.add(v.getCliente().getIdCliente());
            }
        }
        if (clienteIds.size() > 1) {
            throw new IllegalArgumentException(
                    "Nao e permitido agrupar pedidos de clientes distintos na mesma ordem de entrega.");
        }
        return clienteIds.isEmpty() ? 0L : clienteIds.iterator().next();
    }

    private List<LogisticaOrdemVolume> criarVolumesIniciais(
            LogisticaOrdemEntrega ordem, List<CriarVolumeRequest> volumesReq, int qtdPadrao) {
        if (volumesReq == null || volumesReq.isEmpty()) {
            return criarVolumesPadrao(ordem, qtdPadrao, null);
        }
        int total = volumesReq.size();
        List<LogisticaOrdemVolume> result = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            CriarVolumeRequest vr = volumesReq.get(i);
            LogisticaOrdemVolume vol = new LogisticaOrdemVolume();
            vol.setEmpresaId(ordem.getEmpresaId());
            vol.setFilialId(ordem.getFilialId());
            vol.setOrdemEntregaId(ordem.getIdLogisticaOrdemEntrega());
            vol.setNumeroSequencia(i + 1);
            vol.setTotalVolumes(total);
            vol.setCodigoVolume(gerarCodigoVolume(ordem.getNumeroOrdem(), i + 1));
            vol.setEtiquetaCodigo(formatarEtiqueta(ordem.getNumeroOrdem(), i + 1, total));
            vol.setPesoKg(nvl(vr.pesoKg()).setScale(4, RoundingMode.HALF_UP));
            vol.setVolumeM3(nvl(vr.volumeM3()).setScale(6, RoundingMode.HALF_UP));
            vol.setDescricao(trimToNull(vr.descricao()));
            result.add(vol);
        }
        return result;
    }

    private List<LogisticaOrdemVolume> criarVolumesPadrao(LogisticaOrdemEntrega ordem, int total, String descPadrao) {
        BigDecimal divisor = BigDecimal.valueOf(Math.max(1, total));
        BigDecimal pesoPorVol = nvl(ordem.getPesoTotalKg()).divide(divisor, 4, RoundingMode.HALF_UP);
        BigDecimal volPorVol = nvl(ordem.getVolumeTotalM3()).divide(divisor, 6, RoundingMode.HALF_UP);
        List<LogisticaOrdemVolume> result = new ArrayList<>(total);
        for (int i = 1; i <= total; i++) {
            LogisticaOrdemVolume vol = new LogisticaOrdemVolume();
            vol.setEmpresaId(ordem.getEmpresaId());
            vol.setFilialId(ordem.getFilialId());
            vol.setOrdemEntregaId(ordem.getIdLogisticaOrdemEntrega());
            vol.setNumeroSequencia(i);
            vol.setTotalVolumes(total);
            vol.setCodigoVolume(gerarCodigoVolume(ordem.getNumeroOrdem(), i));
            vol.setEtiquetaCodigo(formatarEtiqueta(ordem.getNumeroOrdem(), i, total));
            vol.setPesoKg(pesoPorVol);
            vol.setVolumeM3(volPorVol);
            vol.setDescricao(descPadrao != null ? descPadrao + " (" + i + "/" + total + ")" : "Volume " + i + " de " + total);
            result.add(vol);
        }
        return result;
    }

    private void vincularDocumentosAutomaticos(
            LogisticaOrdemEntrega ordem, Map<Long, Venda> vendasMap, Long empresaId, Long filialId) {
        List<LogisticaOrdemDocumento> docs = new ArrayList<>();
        for (Venda v : vendasMap.values()) {
            LogisticaOrdemDocumento dv = new LogisticaOrdemDocumento();
            dv.setEmpresaId(empresaId);
            dv.setFilialId(filialId);
            dv.setOrdemEntregaId(ordem.getIdLogisticaOrdemEntrega());
            dv.setTipoDocumento(TipoDocumentoOrdem.VENDA);
            dv.setReferenciaId(v.getIdVenda());
            dv.setNumeroDocumento(defaultStr(v.getNumeroVenda(), "VENDA-" + v.getIdVenda()));
            dv.setObservacao("Vinculo automatico do pedido de origem");
            docs.add(dv);
        }
        if (!vendasMap.isEmpty()) {
            List<NotaFiscalSaida> notas = notaFiscalRepository
                    .findByVendaIdInAndEmpresaIdAndFilialIdOrderByDataEmissaoDescIdNfSaidaDesc(
                            vendasMap.keySet(), empresaId, filialId);
            for (NotaFiscalSaida nf : notas) {
                if (nf.getStatusSefaz() == StatusNotaFiscal.CANCELADA || nf.getStatusSefaz() == StatusNotaFiscal.REJEITADA) {
                    continue;
                }
                LogisticaOrdemDocumento dnf = new LogisticaOrdemDocumento();
                dnf.setEmpresaId(empresaId);
                dnf.setFilialId(filialId);
                dnf.setOrdemEntregaId(ordem.getIdLogisticaOrdemEntrega());
                dnf.setTipoDocumento(ModeloDocumentoFiscal.NFCE.getCodigo().equals(nf.getModelo())
                        ? TipoDocumentoOrdem.NFCE : TipoDocumentoOrdem.NFE);
                dnf.setReferenciaId(nf.getIdNfSaida());
                dnf.setNumeroDocumento(nf.getSerie() + "/" + nf.getNumero());
                dnf.setChaveAcesso(nf.getChaveAcesso());
                dnf.setObservacao("Vinculo automatico de documento fiscal existente (" + nf.getStatusSefaz() + ")");
                docs.add(dnf);
            }
        }
        if (!docs.isEmpty()) {
            documentoRepository.saveAll(docs);
        }
    }

    private List<LogisticaCarga> lockCargasDaOrdemEmOrdemAsc(Long ordemId, Long empresaId, Long filialId) {
        List<LogisticaCargaParada> paradas = cargaParadaRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialId(ordemId, empresaId, filialId);
        if (paradas.isEmpty()) {
            return List.of();
        }
        Set<Long> cargaIdsAsc = paradas.stream()
                .map(LogisticaCargaParada::getCargaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new));
        List<LogisticaCarga> locked = new ArrayList<>(cargaIdsAsc.size());
        for (Long cargaId : cargaIdsAsc) {
            cargaRepository.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(cargaId, empresaId, filialId)
                    .ifPresent(locked::add);
        }
        return locked;
    }

    private void sincronizarTotaisCargaSeAlocada(List<LogisticaCarga> cargasLocked, Long empresaId, Long filialId) {
        if (cargasLocked == null || cargasLocked.isEmpty()) {
            return;
        }
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(LogisticaParametroFilial::new);
        for (LogisticaCarga carga : cargasLocked) {
            if (carga.getStatus() == CargaStatus.PLANEJADA || carga.getStatus() == CargaStatus.EM_CARREGAMENTO) {
                List<LogisticaCargaParada> todas = cargaParadaRepository
                        .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                                carga.getIdLogisticaCarga(), empresaId, filialId);
                Set<Long> ordIds = todas.stream().map(LogisticaCargaParada::getOrdemEntregaId).collect(Collectors.toSet());
                List<LogisticaOrdemEntrega> ords = ordIds.isEmpty()
                        ? List.of()
                        : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordIds, empresaId, filialId);
                BigDecimal peso = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                BigDecimal vol = BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
                int totalVols = 0;
                for (LogisticaOrdemEntrega o : ords) {
                    peso = peso.add(nvl(o.getPesoTotalKg()));
                    vol = vol.add(nvl(o.getVolumeTotalM3()));
                    totalVols += o.getQuantidadeVolumes();
                }
                carga.setPesoTotalKg(peso.setScale(4, RoundingMode.HALF_UP));
                carga.setVolumeTotalM3(vol.setScale(6, RoundingMode.HALF_UP));
                carga.setVolumesTotais(totalVols);

                CargaRomaneioService.AvaliacaoCapacidade av = CargaRomaneioService.avaliarCapacidade(carga, param);
                if (av.excedida()) {
                    carga.setSobrecargaAutorizada(false);
                    carga.setSobrecargaJustificativa(null);
                    carga.setSobrecargaAutorizadaPorUsuarioId(null);
                    cargaRepository.save(carga);
                    if (param.isBloquearSobrecargaVeiculo()) {
                        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                                "Alteracao de volumes excede a capacidade da carga " + carga.getNumeroRomaneio()
                                        + ": " + av.detalhe()
                                        + ". Rebalanceie a carga ou autorize sobrecarga explicitamente na carga.");
                    }
                } else {
                    if (carga.isSobrecargaAutorizada()) {
                        carga.setSobrecargaAutorizada(false);
                        carga.setSobrecargaJustificativa(null);
                        carga.setSobrecargaAutorizadaPorUsuarioId(null);
                    }
                    cargaRepository.save(carga);
                }
            }
        }
    }

    private void carregarProdutos(Set<Long> prodIds, Long empresaId, Long filialId, Map<Long, Produto> cache) {
        if (prodIds.isEmpty()) {
            return;
        }
        for (Produto p : produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)) {
            cache.put(p.getIdProduto(), p);
        }
    }

    private void validarEditavelPreTransporte(LogisticaOrdemEntrega ordem, String acao) {
        if (STATUS_ORDEM_BLOQUEADOS_EDICAO.contains(ordem.getStatus()) || ordem.getStatus() == OrdemEntregaStatus.CARREGADA) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel " + acao + " com a ordem em status " + ordem.getStatus() + ".");
        }
    }

    private LogisticaOrdemEntrega requireOrdem(Long id, Long empresaId, Long filialId) {
        return ordemRepository.findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ordem de entrega nao encontrada."));
    }

    private LogisticaOrdemEntrega requireOrdemLocked(Long id, Long empresaId, Long filialId) {
        return ordemRepository.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ordem de entrega nao encontrada."));
    }

    public Map<Long, OrdemEntregaResponse> toResponses(
            List<LogisticaOrdemEntrega> ordens, Long empresaId, Long filialId) {
        if (ordens == null || ordens.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = ordens.stream().map(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega).toList();
        Map<Long, List<LogisticaOrdemEntregaItem>> itensByOrdem = itemRepository
                .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(ids, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(LogisticaOrdemEntregaItem::getOrdemEntregaId));
        Map<Long, List<LogisticaOrdemVolume>> volsByOrdem = volumeRepository
                .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                        ids, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(LogisticaOrdemVolume::getOrdemEntregaId));
        Map<Long, List<LogisticaOrdemDocumento>> docsByOrdem = documentoRepository
                .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemDocumentoAsc(ids, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(LogisticaOrdemDocumento::getOrdemEntregaId));

        Set<Long> vendaIds = itensByOrdem.values().stream()
                .flatMap(List::stream)
                .map(LogisticaOrdemEntregaItem::getVendaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> numeroVendaMap = new LinkedHashMap<>();
        if (!vendaIds.isEmpty()) {
            for (Venda v : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(vendaIds, empresaId, filialId)) {
                numeroVendaMap.put(v.getIdVenda(), defaultStr(v.getNumeroVenda(), "#" + v.getIdVenda()));
            }
        }

        Map<Long, OrdemEntregaResponse> result = new LinkedHashMap<>();
        for (LogisticaOrdemEntrega o : ordens) {
            Long id = o.getIdLogisticaOrdemEntrega();
            result.put(id, buildResponse(
                    o,
                    itensByOrdem.getOrDefault(id, List.of()),
                    volsByOrdem.getOrDefault(id, List.of()),
                    docsByOrdem.getOrDefault(id, List.of()),
                    numeroVendaMap,
                    null));
        }
        return result;
    }

    public OrdemEntregaResponse toResponse(
            LogisticaOrdemEntrega ordem,
            Long empresaId,
            Long filialId,
            ImpactoAlteracaoOrdemResponse impacto) {
        Long id = ordem.getIdLogisticaOrdemEntrega();
        List<LogisticaOrdemEntregaItem> itens = itemRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(id, empresaId, filialId);
        List<LogisticaOrdemVolume> vols = volumeRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                        id, empresaId, filialId);
        List<LogisticaOrdemDocumento> docs = documentoRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemDocumentoAsc(id, empresaId, filialId);

        Set<Long> vendaIds = itens.stream().map(LogisticaOrdemEntregaItem::getVendaId).filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, String> numeroVendaMap = new LinkedHashMap<>();
        if (!vendaIds.isEmpty()) {
            for (Venda v : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(vendaIds, empresaId, filialId)) {
                numeroVendaMap.put(v.getIdVenda(), defaultStr(v.getNumeroVenda(), "#" + v.getIdVenda()));
            }
        }
        return buildResponse(ordem, itens, vols, docs, numeroVendaMap, impacto);
    }

    private OrdemEntregaResponse buildResponse(
            LogisticaOrdemEntrega o,
            List<LogisticaOrdemEntregaItem> itens,
            List<LogisticaOrdemVolume> vols,
            List<LogisticaOrdemDocumento> docs,
            Map<Long, String> numeroVendaMap,
            ImpactoAlteracaoOrdemResponse impacto) {
        String qrToken = qrSupport.deriveOpaqueToken(
                o.getEmpresaId(), o.getFilialId(), o.getNumeroOrdem(), o.getQrTokenSalt());
        List<Long> vendaIds = itens.stream()
                .map(LogisticaOrdemEntregaItem::getVendaId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<OrdemEntregaItemResponse> itensResp = itens.stream()
                .map(i -> new OrdemEntregaItemResponse(
                        i.getIdLogisticaOrdemEntregaItem(),
                        i.getVendaId(),
                        numeroVendaMap.getOrDefault(i.getVendaId(), "#" + i.getVendaId()),
                        i.getAgendamentoId(),
                        i.getAgendamentoItemId(),
                        i.getProdutoId(),
                        i.getDescricaoProduto(),
                        i.getCodigoBarras(),
                        i.getUnidadeMedida(),
                        i.getQuantidadeProgramada(),
                        i.getQuantidadeCarregada(),
                        i.getQuantidadeEntregue(),
                        i.getQuantidadeRetornada(),
                        i.getPesoBrutoKg(),
                        i.getVolumeM3(),
                        i.getLoteProduto(),
                        i.getNumeroSerie(),
                        i.getValidadeProduto(),
                        i.isFragil()))
                .toList();
        List<OrdemVolumeResponse> volsResp = vols.stream()
                .map(v -> new OrdemVolumeResponse(
                        v.getIdLogisticaOrdemVolume(),
                        v.getCodigoVolume(),
                        v.getEtiquetaCodigo(),
                        v.getNumeroSequencia(),
                        v.getTotalVolumes(),
                        v.getPesoKg(),
                        v.getVolumeM3(),
                        v.getDescricao(),
                        v.isCarregado(),
                        v.getCarregadoEm()))
                .toList();
        List<OrdemDocumentoResponse> docsResp = docs.stream()
                .map(d -> new OrdemDocumentoResponse(
                        d.getIdLogisticaOrdemDocumento(),
                        d.getTipoDocumento(),
                        d.getReferenciaId(),
                        d.getNumeroDocumento(),
                        d.getChaveAcesso(),
                        d.getObservacao(),
                        d.getCriadoEm()))
                .toList();

        return new OrdemEntregaResponse(
                o.getIdLogisticaOrdemEntrega(),
                o.getEmpresaId(),
                o.getFilialId(),
                o.getNumeroOrdem(),
                qrToken,
                o.getVendaId(),
                vendaIds,
                o.getAgendamentoId(),
                o.getSeparacaoLoteId(),
                o.getClienteId(),
                o.getClienteNome(),
                o.getClienteDocumento(),
                o.getEnderecoEntregaId(),
                o.getRegiaoId(),
                o.getRotaId(),
                o.getJanelaId(),
                o.getJanelaNome(),
                o.getStatus(),
                o.getDestinatarioNome(),
                o.getDestinatarioTelefone(),
                o.getEnderecoEntregaResumo(),
                o.getEnderecoReferencia(),
                o.getEnderecoInstrucoesAcesso(),
                o.getTransporteResumo(),
                o.getPesoTotalKg(),
                o.getVolumeTotalM3(),
                o.getQuantidadeVolumes(),
                o.getValorFrete(),
                o.getDataProgramada(),
                o.getObservacaoMotorista(),
                o.getInstrucoesManuseio(),
                o.getObservacoesInternas(),
                o.getReimpressoesCount(),
                o.getEmitidaEm(),
                o.getEmitidaPorUsuarioId(),
                o.getEmitidaPor(),
                o.getVersion(),
                itensResp,
                volsResp,
                docsResp,
                impacto);
    }

    private String snapshotAlteracao(LogisticaOrdemEntrega o) {
        return "data=" + o.getDataProgramada()
                + ",janelaId=" + o.getJanelaId()
                + ",janela=" + defaultStr(o.getJanelaNome(), "-")
                + ",enderecoId=" + o.getEnderecoEntregaId()
                + ",endereco=" + defaultStr(o.getEnderecoEntregaResumo(), "-")
                + ",destinatario=" + defaultStr(o.getDestinatarioNome(), "-");
    }

    private String formatarEndereco(Endereco e) {
        StringBuilder sb = new StringBuilder();
        if (e.getLogradouro() != null) sb.append(e.getLogradouro());
        if (e.getNumero() != null && !e.getNumero().isBlank()) sb.append(", ").append(e.getNumero());
        if (e.getComplemento() != null && !e.getComplemento().isBlank()) sb.append(" - ").append(e.getComplemento());
        if (e.getBairro() != null && !e.getBairro().isBlank()) sb.append(" - ").append(e.getBairro());
        if (e.getCidade() != null && !e.getCidade().isBlank()) sb.append(", ").append(e.getCidade());
        if (e.getUf() != null && !e.getUf().isBlank()) sb.append("/").append(e.getUf());
        if (e.getCep() != null && !e.getCep().isBlank()) sb.append(" CEP ").append(e.getCep());
        return sb.toString().trim();
    }

    private String gerarNumeroOrdem() {
        return "OE-" + LocalDate.now().toString().replace("-", "") + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String gerarCodigoVolume(String numeroOrdem, int seq) {
        return numeroOrdem + "-V" + String.format("%02d", seq) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 4).toUpperCase(Locale.ROOT);
    }

    private String formatarEtiqueta(String numeroOrdem, int seq, int total) {
        return numeroOrdem + " [" + String.format("%02d/%02d", seq, Math.max(1, total)) + "]";
    }

    private String appendObs(String atual, String extra) {
        if (atual == null || atual.isBlank()) {
            return extra.length() > 500 ? extra.substring(0, 500) : extra;
        }
        String joined = atual + " | " + extra;
        return joined.length() > 500 ? joined.substring(0, 500) : joined;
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

    private String firstNonBlank(String a, String b, String c) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        if (c != null && !c.isBlank()) return c.trim();
        return null;
    }

    private record ItemDraft(
            Long vendaId,
            Long agendamentoId,
            Long agendamentoItemId,
            Long produtoId,
            String descricaoProduto,
            String codigoBarras,
            String unidadeMedida,
            BigDecimal quantidadeProgramada,
            BigDecimal pesoBrutoKg,
            BigDecimal volumeM3,
            String loteProduto,
            String numeroSerie,
            LocalDate validadeProduto,
            boolean fragil) {
    }
}
