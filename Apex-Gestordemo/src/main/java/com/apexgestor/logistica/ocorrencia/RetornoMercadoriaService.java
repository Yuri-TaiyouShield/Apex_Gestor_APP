package com.apexgestor.logistica.ocorrencia;

import Model.ModalidadeEntrega;
import Model.Produto;
import Model.ProdutoVenda;
import Model.TipoMovimentacaoEstoque;
import Model.Venda;
import Repository.ProdutoRepository;
import Repository.ProdutoVendaRepository;
import Repository.VendaRepository;
import Service.EstoqueMovimentacaoService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.LogisticaCargaParadaRepository;
import com.apexgestor.logistica.carga.LogisticaCargaRepository;
import com.apexgestor.logistica.carga.ParadaStatus;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.custodia.CustodiaLogisticaService;
import com.apexgestor.logistica.custodia.CustodiaStatus;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimento;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimentoRepository;
import com.apexgestor.logistica.custodia.TipoMovimentoCustodia;
import com.apexgestor.logistica.ocorrencia.OcorrenciaRetornoDtos.*;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.transporte.AcompanhamentoEntregaService;
import com.apexgestor.logistica.transporte.EtapaHistoricoLogistico;
import com.apexgestor.logistica.transporte.LogisticaHistoricoEventoRepository;
import com.apexgestor.logistica.transporte.OrigemEventoLogistico;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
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
public class RetornoMercadoriaService {

    private static final Set<StatusRetornoMercadoria> STATUS_RETORNO_PENDENTES = EnumSet.of(
            StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA,
            StatusRetornoMercadoria.EM_CONFERENCIA);

    private static final Set<ParadaStatus> STATUS_PARADA_ABERTOS = EnumSet.of(
            ParadaStatus.PENDENTE,
            ParadaStatus.EM_CARREGAMENTO,
            ParadaStatus.CARREGADA,
            ParadaStatus.EM_TRANSITO,
            ParadaStatus.CHEGADA);

    private final LogisticaRetornoMercadoriaRepository retornoRepository;
    private final LogisticaRetornoItemRepository retornoItemRepository;
    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaCargaParadaRepository paradaRepository;
    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository ordemItemRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaCustodiaMovimentoRepository custodiaRepository;
    private final LogisticaHistoricoEventoRepository historicoRepository;
    private final ProdutoRepository produtoRepository;
    private final VendaRepository vendaRepository;
    private final ProdutoVendaRepository produtoVendaRepository;
    private final CustodiaLogisticaService custodiaService;
    private final EstoqueMovimentacaoService estoqueMovimentacaoService;
    private final AcompanhamentoEntregaService acompanhamentoService;
    private final ComercialTenantSupport tenantSupport;

    public RetornoMercadoriaService(
            LogisticaRetornoMercadoriaRepository retornoRepository,
            LogisticaRetornoItemRepository retornoItemRepository,
            LogisticaCargaRepository cargaRepository,
            LogisticaCargaParadaRepository paradaRepository,
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository ordemItemRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaCustodiaMovimentoRepository custodiaRepository,
            LogisticaHistoricoEventoRepository historicoRepository,
            ProdutoRepository produtoRepository,
            VendaRepository vendaRepository,
            ProdutoVendaRepository produtoVendaRepository,
            CustodiaLogisticaService custodiaService,
            EstoqueMovimentacaoService estoqueMovimentacaoService,
            AcompanhamentoEntregaService acompanhamentoService,
            ComercialTenantSupport tenantSupport) {
        this.retornoRepository = retornoRepository;
        this.retornoItemRepository = retornoItemRepository;
        this.cargaRepository = cargaRepository;
        this.paradaRepository = paradaRepository;
        this.ordemRepository = ordemRepository;
        this.ordemItemRepository = ordemItemRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.custodiaRepository = custodiaRepository;
        this.historicoRepository = historicoRepository;
        this.produtoRepository = produtoRepository;
        this.vendaRepository = vendaRepository;
        this.produtoVendaRepository = produtoVendaRepository;
        this.custodiaService = custodiaService;
        this.estoqueMovimentacaoService = estoqueMovimentacaoService;
        this.acompanhamentoService = acompanhamentoService;
        this.tenantSupport = tenantSupport;
    }

    @Transactional(readOnly = true)
    public PageResponse<RetornoMercadoriaResponse> listar(
            StatusRetornoMercadoria status,
            Long cargaId,
            Long ordemEntregaId,
            LocalDate dataInicio,
            LocalDate dataFim,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Specification<LogisticaRetornoMercadoria> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                status != null ? (root, q, cb) -> cb.equal(root.get("status"), status) : null,
                cargaId != null ? (root, q, cb) -> cb.equal(root.get("cargaId"), cargaId) : null,
                ordemEntregaId != null ? (root, q, cb) -> cb.equal(root.get("ordemEntregaId"), ordemEntregaId) : null,
                dataInicio != null ? (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("criadoEm"), dataInicio.atStartOfDay()) : null,
                dataFim != null ? (root, q, cb) -> cb.lessThanOrEqualTo(root.get("criadoEm"), dataFim.atTime(23, 59, 59)) : null);
        Page<LogisticaRetornoMercadoria> page = retornoRepository.findAll(spec, pageable);
        Map<Long, RetornoMercadoriaResponse> map = toResponses(page.getContent(), empresaId, filialId);
        return PageResponse.from(page, r -> map.get(r.getIdLogisticaRetornoMercadoria()));
    }

    @Transactional(readOnly = true)
    public RetornoMercadoriaResponse obter(Long retornoId, Long empresaId, Long filialId) {
        LogisticaRetornoMercadoria retorno = retornoRepository
                .findByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(retornoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Retorno de mercadoria #" + retornoId + " nao encontrado."));
        return toResponses(List.of(retorno), empresaId, filialId).get(retornoId);
    }

    @Transactional
    public RetornoMercadoriaResponse abrirRetorno(
            AbrirRetornoRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String idempKey = trimToNull(request.idempotencyKey());
        if (idempKey != null) {
            Optional<LogisticaRetornoMercadoria> existing = retornoRepository
                    .findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existing.isPresent()) {
                LogisticaRetornoMercadoria found = existing.get();
                if (!Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de retorno ja utilizada em outra filial.");
                }
                return toResponses(List.of(found), empresaId, filialId).get(found.getIdLogisticaRetornoMercadoria());
            }
        }

        // Ordem global de locks: Carga -> Ordem
        LogisticaCarga carga = cargaRepository
                .findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(request.cargaId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Carga #" + request.cargaId() + " nao encontrada."));
        if (carga.getStatus() == CargaStatus.CANCELADA) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel abrir retorno para carga cancelada.");
        }

        // Re-check Idempotency-Key pos-lock da Carga
        if (idempKey != null) {
            Optional<LogisticaRetornoMercadoria> existingAfterLock = retornoRepository
                    .findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existingAfterLock.isPresent()) {
                LogisticaRetornoMercadoria found = existingAfterLock.get();
                if (!Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de retorno ja utilizada em outra filial.");
                }
                return toResponses(List.of(found), empresaId, filialId).get(found.getIdLogisticaRetornoMercadoria());
            }
        }

        LogisticaOrdemEntrega ordem = null;
        List<LogisticaOrdemEntregaItem> ordemItens = List.of();
        if (request.ordemEntregaId() != null) {
            ordem = ordemRepository
                    .findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(
                            request.ordemEntregaId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Ordem de entrega #" + request.ordemEntregaId() + " nao encontrada."));
            if (ordem.getStatus() == OrdemEntregaStatus.ENTREGUE
                    || ordem.getStatus() == OrdemEntregaStatus.CANCELADA) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Ordem de entrega #" + ordem.getIdLogisticaOrdemEntrega()
                                + " em status " + ordem.getStatus() + " nao permite abertura de retorno.");
            }
            Long ordemIdVal = ordem.getIdLogisticaOrdemEntrega();
            paradaRepository.findByCargaIdAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                            carga.getIdLogisticaCarga(), ordemIdVal, empresaId, filialId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                            "Ordem de entrega #" + ordemIdVal
                                    + " nao esta vinculada a carga #" + carga.getIdLogisticaCarga() + "."));
            ordemItens = ordemItemRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            ordem.getIdLogisticaOrdemEntrega(), empresaId, filialId);
        }

        List<RetornoItemDraft> drafts = resolverItensRetorno(request, ordem, ordemItens, empresaId, filialId);
        if (drafts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Informe ao menos um item retornado ou vincule uma ordem com saldo retornavel.");
        }

        CargaStatus cargaStatusAntes = carga.getStatus();
        if (carga.getStatus() == CargaStatus.EM_TRANSITO || carga.getStatus() == CargaStatus.CARREGADA) {
            carga.setStatus(CargaStatus.EM_CONFERENCIA_RETORNO);
            cargaRepository.save(carga);
        }

        LogisticaRetornoMercadoria retorno = new LogisticaRetornoMercadoria();
        retorno.setEmpresaId(empresaId);
        retorno.setFilialId(filialId);
        retorno.setCargaId(carga.getIdLogisticaCarga());
        retorno.setOrdemEntregaId(ordem != null ? ordem.getIdLogisticaOrdemEntrega() : null);
        retorno.setOcorrenciaId(request.ocorrenciaId());
        retorno.setStatus(StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA);
        retorno.setObservacoes(trimToNull(request.observacoes()));
        retorno.setIdempotencyKey(idempKey);
        LogisticaRetornoMercadoria saved = retornoRepository.save(retorno);

        Map<Long, LogisticaOrdemEntregaItem> ordemItemMap = ordemItens.stream()
                .collect(Collectors.toMap(LogisticaOrdemEntregaItem::getIdLogisticaOrdemEntregaItem, i -> i, (a, b) -> a));
        List<LogisticaRetornoItem> itensEntities = new ArrayList<>(drafts.size());
        List<LogisticaOrdemEntregaItem> ordemItensAtualizados = new ArrayList<>();
        for (RetornoItemDraft d : drafts) {
            LogisticaRetornoItem ri = new LogisticaRetornoItem();
            ri.setEmpresaId(empresaId);
            ri.setFilialId(filialId);
            ri.setRetornoId(saved.getIdLogisticaRetornoMercadoria());
            ri.setOrdemEntregaItemId(d.ordemEntregaItemId);
            ri.setProdutoId(d.produtoId);
            ri.setQuantidadeRetornada(d.quantidade.setScale(4, RoundingMode.HALF_UP));
            ri.setCondicaoFisica(CondicaoFisicaRetorno.AGUARDANDO_AVALIACAO);
            ri.setAcaoDestino(AcaoDestinoRetorno.AGUARDANDO_AVALIACAO);
            ri.setObservacao(d.observacao);
            itensEntities.add(ri);

            if (d.ordemEntregaItemId != null && ordemItemMap.containsKey(d.ordemEntregaItemId)) {
                LogisticaOrdemEntregaItem oi = ordemItemMap.get(d.ordemEntregaItemId);
                oi.setQuantidadeRetornada(nvl(oi.getQuantidadeRetornada()).add(d.quantidade).setScale(4, RoundingMode.HALF_UP));
                ordemItensAtualizados.add(oi);
            }
        }
        retornoItemRepository.saveAll(itensEntities);
        if (!ordemItensAtualizados.isEmpty()) {
            ordemItemRepository.saveAll(ordemItensAtualizados);
        }

        if (ordem != null && ordem.getStatus() != OrdemEntregaStatus.CANCELADA
                && ordem.getStatus() != OrdemEntregaStatus.ENTREGUE) {
            OrdemEntregaStatus ordemAntes = ordem.getStatus();
            ordem.setStatus(OrdemEntregaStatus.EM_RETORNO);
            ordemRepository.save(ordem);

            paradaRepository.findByCargaIdAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                            carga.getIdLogisticaCarga(), ordem.getIdLogisticaOrdemEntrega(), empresaId, filialId)
                    .ifPresent(parada -> {
                        if (STATUS_PARADA_ABERTOS.contains(parada.getStatusParada())) {
                            parada.setStatusParada(ParadaStatus.NAO_REALIZADA);
                            paradaRepository.save(parada);
                        }
                    });

            acompanhamentoService.registrarEvento(
                    empresaId,
                    filialId,
                    ordem.getIdLogisticaOrdemEntrega(),
                    carga.getIdLogisticaCarga(),
                    ordem.getAgendamentoId(),
                    ordem.getVendaId(),
                    EtapaHistoricoLogistico.EM_RETORNO,
                    ordemAntes.name(),
                    OrdemEntregaStatus.EM_RETORNO.name(),
                    "Retorno de mercadoria #" + saved.getIdLogisticaRetornoMercadoria() + " aberto para triagem fisica.",
                    userId,
                    userLogin,
                    OrigemEventoLogistico.WEB,
                    null, null, null, null, null, null);
        }

        tenantSupport.audit(
                "ABRIR_RETORNO_MERCADORIA",
                "LogisticaRetornoMercadoria",
                saved.getIdLogisticaRetornoMercadoria(),
                "cargaStatus=" + cargaStatusAntes,
                "cargaStatus=" + carga.getStatus() + ",itens=" + itensEntities.size(),
                httpRequest,
                firstNonBlank(request.observacoes(), "Abertura de retorno de mercadoria"));

        return toResponses(List.of(saved), empresaId, filialId).get(saved.getIdLogisticaRetornoMercadoria());
    }

    /**
     * Conferencia e triagem fisica de retorno de manifesto.
     * - REAGENDAR: mantem custodia (0 movimentacao fisica de estoque) e marca ordem/agendamento REAGENDADA.
     * - DEVOLVER_ESTOQUE: somente INTEGRO_COMERCIALIZAVEL com autorizacao; registra entrada controlada via
     *   EstoqueMovimentacaoService (DEVOLUCAO, referencia Venda original, idempotente) SEM disparar estorno financeiro automatico.
     * - REGISTRAR_AVARIA / REGISTRAR_PERDA: registra movimentacao de auditoria (AVARIA/PERDA) sem inflar estoque vendavel.
     * - Ao concluir todos os retornos pendentes de uma Carga em EM_CONFERENCIA_RETORNO, encerra a carga (ENCERRADA).
     */
    @Transactional
    public RetornoMercadoriaResponse conferirRetorno(
            Long retornoId,
            ConferirRetornoRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String idempKey = trimToNull(request.idempotencyKey());
        String clientEventKey = idempKey != null ? "RET-CONF-" + retornoId + "-" + idempKey : null;

        // Pre-leitura para impor ordem global de locks: Agendamento asc -> Carga -> Ordem -> Retorno
        LogisticaRetornoMercadoria preview = retornoRepository
                .findByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(retornoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Retorno de mercadoria #" + retornoId + " nao encontrado."));

        Set<Long> agIdsAsc = new TreeSet<>();
        if (preview.getOrdemEntregaId() != null) {
            ordemRepository.findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(
                    preview.getOrdemEntregaId(), empresaId, filialId).ifPresent(oe -> {
                if (oe.getAgendamentoId() != null) {
                    agIdsAsc.add(oe.getAgendamentoId());
                }
            });
            for (LogisticaOrdemEntregaItem oi : ordemItemRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            preview.getOrdemEntregaId(), empresaId, filialId)) {
                if (oi.getAgendamentoId() != null) {
                    agIdsAsc.add(oi.getAgendamentoId());
                }
            }
        }

        // 1. Lock Agendamentos asc
        List<LogisticaAgendamento> agendamentosLocked = new ArrayList<>();
        for (Long agId : agIdsAsc) {
            agendamentoRepository.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .ifPresent(agendamentosLocked::add);
        }

        // 2. Lock Carga
        LogisticaCarga carga = cargaRepository
                .findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(preview.getCargaId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Carga #" + preview.getCargaId() + " nao encontrada."));

        // 3. Lock Ordem (se vinculada)
        LogisticaOrdemEntrega ordem = preview.getOrdemEntregaId() != null
                ? ordemRepository.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(
                        preview.getOrdemEntregaId(), empresaId, filialId).orElse(null)
                : null;

        // 4. Lock Retorno
        LogisticaRetornoMercadoria retorno = retornoRepository
                .findLockedByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(retornoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Retorno de mercadoria #" + retornoId + " nao encontrado."));

        // Idempotencia forte pos-lock
        if (retorno.getStatus() == StatusRetornoMercadoria.CONCLUIDO) {
            if (clientEventKey != null && historicoRepository.findByEmpresaIdAndFilialIdAndClientEventIdAndEtapa(
                    empresaId, filialId, clientEventKey, EtapaHistoricoLogistico.EM_RETORNO).isPresent()) {
                return toResponses(List.of(retorno), empresaId, filialId).get(retornoId);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Retorno #" + retornoId + " ja foi conferido e concluido.");
        }
        if (retorno.getStatus() == StatusRetornoMercadoria.CANCELADO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Retorno #" + retornoId + " esta cancelado.");
        }

        List<LogisticaRetornoItem> itensRetorno = retornoItemRepository
                .findByRetornoIdAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(retornoId, empresaId, filialId);
        Map<Long, LogisticaRetornoItem> itemPorId = itensRetorno.stream()
                .collect(Collectors.toMap(LogisticaRetornoItem::getIdLogisticaRetornoItem, i -> i, (a, b) -> a));

        Map<Long, LogisticaOrdemEntregaItem> ordemItemPorId = ordem == null
                ? Map.of()
                : ordemItemRepository
                        .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                                ordem.getIdLogisticaOrdemEntrega(), empresaId, filialId)
                        .stream()
                        .collect(Collectors.toMap(LogisticaOrdemEntregaItem::getIdLogisticaOrdemEntregaItem, i -> i, (a, b) -> a));

        // Valida se ha algum item DEVOLVER_ESTOQUE -> exige autorizacao de devolucao ao estoque
        boolean possuiDevolucaoEstoque = request.itens().stream()
                .anyMatch(i -> i.acaoDestino() == AcaoDestinoRetorno.DEVOLVER_ESTOQUE);
        if (possuiDevolucaoEstoque && httpRequest != null) {
            boolean autorizado = tenantSupport.can(httpRequest, ApexPermission.DISPATCH_AUTHORIZE)
                    || tenantSupport.can(httpRequest, ApexPermission.CONFERENCE_APPROVE_DIVERGENCE)
                    || tenantSupport.can(httpRequest, ApexPermission.LOGISTICS_CANCEL_AUTHORIZE)
                    || tenantSupport.can(httpRequest, ApexPermission.STOCK_ADJUST);
            if (!autorizado) {
                throw new AccessDeniedException(
                        "Permissao insuficiente para autorizar retorno de mercadoria ao estoque vendavel.");
            }
        }

        // Valida todos os inputs antes de aplicar efeitos colaterais
        Set<Long> processados = new TreeSet<>();
        for (ConferirRetornoItemInput input : request.itens()) {
            LogisticaRetornoItem ri = itemPorId.get(input.retornoItemId());
            if (ri == null) {
                throw new IllegalArgumentException(
                        "Item de retorno #" + input.retornoItemId() + " nao pertence ao retorno #" + retornoId + ".");
            }
            if (!processados.add(input.retornoItemId())) {
                throw new IllegalArgumentException(
                        "Item de retorno #" + input.retornoItemId() + " informado em duplicidade.");
            }
            if (input.acaoDestino() == AcaoDestinoRetorno.DEVOLVER_ESTOQUE
                    && input.condicaoFisica() != CondicaoFisicaRetorno.INTEGRO_COMERCIALIZAVEL) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Somente itens classificados como INTEGRO_COMERCIALIZAVEL podem ser devolvidos ao estoque vendavel.");
            }
        }
        if (processados.size() < itensRetorno.size()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Todos os " + itensRetorno.size() + " itens do retorno devem ser triados para concluir a conferencia.");
        }

        boolean houveReagendamento = false;
        boolean houvePendenciaFinanceira = false;
        Long vendaFallback = ordem != null ? ordem.getVendaId() : null;
        if (vendaFallback == null && !ordemItemPorId.isEmpty()) {
            vendaFallback = ordemItemPorId.values().iterator().next().getVendaId();
        }

        Set<Long> vendaIdsDevolucao = new TreeSet<>();
        for (ConferirRetornoItemInput input : request.itens()) {
            if (input.acaoDestino() == AcaoDestinoRetorno.DEVOLVER_ESTOQUE) {
                LogisticaRetornoItem ri = itemPorId.get(input.retornoItemId());
                Long vRef = resolverVendaRef(ri, ordemItemPorId, vendaFallback);
                if (vRef != null) {
                    vendaIdsDevolucao.add(vRef);
                }
            }
        }
        Map<Long, Venda> vendasDevolucao = vendaIdsDevolucao.isEmpty()
                ? Map.of()
                : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(vendaIdsDevolucao, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Venda::getIdVenda, v -> v, (a, b) -> a));
        Map<Long, Map<Long, BigDecimal>> fatoresPorVendaProd = new LinkedHashMap<>();
        if (!vendaIdsDevolucao.isEmpty()) {
            for (ProdutoVenda pv : produtoVendaRepository
                    .findByVendaIdVendaInAndVendaEmpresaIdAndVendaFilialId(vendaIdsDevolucao, empresaId, filialId)) {
                if (pv.getVenda() != null && pv.getProduto() != null && pv.getProduto().getIdProduto() != null) {
                    BigDecimal fator = pv.getFatorConversaoVenda() != null && pv.getFatorConversaoVenda().signum() > 0
                            ? pv.getFatorConversaoVenda() : BigDecimal.ONE;
                    fatoresPorVendaProd
                            .computeIfAbsent(pv.getVenda().getIdVenda(), k -> new LinkedHashMap<>())
                            .put(pv.getProduto().getIdProduto(), fator);
                }
            }
        }

        for (ConferirRetornoItemInput input : request.itens()) {
            LogisticaRetornoItem ri = itemPorId.get(input.retornoItemId());
            ri.setCondicaoFisica(input.condicaoFisica());
            ri.setAcaoDestino(input.acaoDestino());
            if (trimToNull(input.observacao()) != null) {
                ri.setObservacao(input.observacao().trim());
            }

            Long vendaRef = resolverVendaRef(ri, ordemItemPorId, vendaFallback);

            switch (input.acaoDestino()) {
                case REAGENDAR -> {
                    houveReagendamento = true;
                    // Mantem custodia ativa sem reentrada em estoque vendavel
                    if (vendaRef != null) {
                        String custKey = "RET-CUST-" + retornoId + "-I-" + ri.getIdLogisticaRetornoItem();
                        if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(empresaId, custKey).isEmpty()) {
                            LogisticaCustodiaMovimento mov = new LogisticaCustodiaMovimento();
                            mov.setEmpresaId(empresaId);
                            mov.setFilialId(filialId);
                            mov.setVendaId(vendaRef);
                            mov.setAgendamentoId(ordem != null ? ordem.getAgendamentoId() : null);
                            mov.setProdutoId(ri.getProdutoId());
                            mov.setModalidade(ModalidadeEntrega.ENTREGA_DOMICILIO);
                            mov.setTipoMovimento(TipoMovimentoCustodia.RETORNO_CUSTODIA);
                            mov.setStatusCustodia(CustodiaStatus.EM_CUSTODIA);
                            mov.setQuantidade(ri.getQuantidadeRetornada());
                            mov.setObservacao("Retorno #" + retornoId + " mantido em custodia para reagendamento");
                            mov.setIdempotencyKey(custKey);
                            mov.setCriadoPor(userLogin);
                            custodiaRepository.save(mov);
                        }
                    }
                }
                case DEVOLVER_ESTOQUE -> {
                    Venda venda = vendaRef != null ? vendasDevolucao.get(vendaRef) : null;
                    if (venda != null && !venda.isEstoqueMovimentado()) {
                        BigDecimal fator = fatoresPorVendaProd
                                .getOrDefault(vendaRef, Map.of())
                                .getOrDefault(ri.getProdutoId(), BigDecimal.ONE);
                        custodiaService.liberarReservaECustodiaRetornoPreCaixa(
                                venda,
                                retornoId,
                                ri.getIdLogisticaRetornoItem(),
                                ordem != null ? ordem.getAgendamentoId() : null,
                                ri.getProdutoId(),
                                ri.getQuantidadeRetornada(),
                                fator,
                                userLogin);
                        ri.setDevolucaoAutorizadaPorUsuarioId(userId);
                    } else {
                        houvePendenciaFinanceira = true;
                        if (ri.getEstoqueMovimentacaoId() == null) {
                            String motivo = "Retorno logistico #" + retornoId + " (item integro comercializavel - sem estorno financeiro automatico)";
                            var mov = estoqueMovimentacaoService.aplicar(
                                    ri.getProdutoId(),
                                    TipoMovimentacaoEstoque.DEVOLUCAO,
                                    ri.getQuantidadeRetornada(),
                                    null,
                                    "Venda",
                                    vendaRef != null ? vendaRef : retornoId,
                                    motivo,
                                    empresaId,
                                    filialId,
                                    userId);
                            ri.setEstoqueMovimentacaoId(mov.getIdMovimentacao());
                            ri.setDevolucaoAutorizadaPorUsuarioId(userId);
                        }
                    }
                }
                case REGISTRAR_AVARIA, REGISTRAR_PERDA -> {
                    if (ri.getEstoqueMovimentacaoId() == null) {
                        Produto prod = produtoRepository
                                .findByIdProdutoAndEmpresaIdAndFilialId(ri.getProdutoId(), empresaId, filialId)
                                .orElseThrow(() -> new EntityNotFoundException("Produto #" + ri.getProdutoId() + " nao encontrado."));
                        BigDecimal saldoAtual = nvl(prod.getQuantidadeEstoque()).setScale(4, RoundingMode.HALF_UP);
                        TipoMovimentacaoEstoque tipoMov = input.acaoDestino() == AcaoDestinoRetorno.REGISTRAR_AVARIA
                                ? TipoMovimentacaoEstoque.AVARIA
                                : TipoMovimentacaoEstoque.PERDA;
                        BigDecimal custoUnit = nvl(prod.getCusto());
                        BigDecimal valorTotalCusto = custoUnit.multiply(ri.getQuantidadeRetornada()).setScale(2, RoundingMode.HALF_UP);
                        String motivo = "Triagem retorno logistico #" + retornoId + " (" + input.condicaoFisica()
                                + " / " + input.acaoDestino() + ") - auditoria sem inflar estoque vendavel";
                        // Registra movimentacao de auditoria mantendo saldo vendavel inalterado (ja baixado no caixa)
                        var mov = estoqueMovimentacaoService.registrar(
                                prod,
                                tipoMov,
                                ri.getQuantidadeRetornada(),
                                saldoAtual,
                                saldoAtual,
                                "LogisticaRetorno",
                                retornoId,
                                motivo,
                                userId,
                                custoUnit,
                                custoUnit,
                                custoUnit,
                                valorTotalCusto);
                        ri.setEstoqueMovimentacaoId(mov.getIdMovimentacao());
                    }
                }
                case QUARENTENA, AGUARDANDO_AVALIACAO -> {
                    // Sem movimentacao de estoque vendavel ate definicao final
                }
            }
        }
        retornoItemRepository.saveAll(itensRetorno);

        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        retorno.setStatus(StatusRetornoMercadoria.CONCLUIDO);
        retorno.setConferenteUsuarioId(userId);
        retorno.setConferidoEm(agora);
        if (trimToNull(request.observacoes()) != null) {
            retorno.setObservacoes(appendObs(retorno.getObservacoes(), request.observacoes().trim()));
        }
        retornoRepository.save(retorno);

        // Atualiza Ordem e Agendamentos
        if (ordem != null) {
            OrdemEntregaStatus ordemAntes = ordem.getStatus();
            boolean entregaParcial = ordemAntes == OrdemEntregaStatus.PARCIALMENTE_ENTREGUE
                    || ordemItemPorId.values().stream()
                            .anyMatch(oi -> nvl(oi.getQuantidadeEntregue()).signum() > 0);
            if (houveReagendamento) {
                ordem.setStatus(OrdemEntregaStatus.REAGENDADA);
                if (request.novaDataReagendamento() != null) {
                    ordem.setDataProgramada(request.novaDataReagendamento());
                }
                ordemRepository.save(ordem);
                for (LogisticaAgendamento ag : agendamentosLocked) {
                    if (ag.getStatus() != AgendamentoStatus.CANCELADO && ag.getStatus() != AgendamentoStatus.CONCLUIDO) {
                        ag.setStatus(AgendamentoStatus.REAGENDADO);
                        if (request.novaDataReagendamento() != null) {
                            ag.setDataAgendada(request.novaDataReagendamento());
                        }
                        ag.setMotivoReagendamento("Retorno #" + retornoId + " reagendado apos triagem fisica");
                        agendamentoRepository.save(ag);
                    }
                }
            } else if (ordem.getStatus() == OrdemEntregaStatus.EM_RETORNO) {
                ordem.setStatus(entregaParcial
                        ? OrdemEntregaStatus.PARCIALMENTE_ENTREGUE
                        : OrdemEntregaStatus.NAO_REALIZADA);
                ordemRepository.save(ordem);
            }

            paradaRepository.findByCargaIdAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                            carga.getIdLogisticaCarga(), ordem.getIdLogisticaOrdemEntrega(), empresaId, filialId)
                    .ifPresent(parada -> {
                        if (parada.getStatusParada() == ParadaStatus.PARCIAL
                                || ordem.getStatus() == OrdemEntregaStatus.PARCIALMENTE_ENTREGUE
                                || entregaParcial) {
                            parada.setStatusParada(ParadaStatus.PARCIAL);
                        } else {
                            parada.setStatusParada(ParadaStatus.NAO_REALIZADA);
                        }
                        if (parada.getConcluidaEm() == null) {
                            parada.setConcluidaEm(agora);
                        }
                        paradaRepository.save(parada);
                    });

            acompanhamentoService.registrarEvento(
                    empresaId,
                    filialId,
                    ordem.getIdLogisticaOrdemEntrega(),
                    carga.getIdLogisticaCarga(),
                    ordem.getAgendamentoId(),
                    ordem.getVendaId(),
                    houveReagendamento ? EtapaHistoricoLogistico.REAGENDADA : EtapaHistoricoLogistico.EM_RETORNO,
                    ordemAntes.name(),
                    ordem.getStatus().name(),
                    "Triagem fisica do retorno #" + retornoId + " concluida"
                            + (houvePendenciaFinanceira ? " (pendencia financeira indicada para fluxo autorizado)" : ""),
                    userId,
                    userLogin,
                    OrigemEventoLogistico.WEB,
                    null, null, null, null, clientEventKey, agora);
        } else if (clientEventKey != null) {
            acompanhamentoService.registrarEvento(
                    empresaId,
                    filialId,
                    null,
                    carga.getIdLogisticaCarga(),
                    null,
                    null,
                    EtapaHistoricoLogistico.EM_RETORNO,
                    StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA.name(),
                    StatusRetornoMercadoria.CONCLUIDO.name(),
                    "Triagem fisica do retorno #" + retornoId + " concluida",
                    userId,
                    userLogin,
                    OrigemEventoLogistico.WEB,
                    null, null, null, null, clientEventKey, agora);
        }

        if (houvePendenciaFinanceira) {
            tenantSupport.audit(
                    "PENDENCIA_FINANCEIRA_DEVOLUCAO_LOGISTICA",
                    "LogisticaRetornoMercadoria",
                    retornoId,
                    null,
                    "vendaId=" + vendaFallback + ",estornoFinanceiroAutomatico=false,acao=AGUARDAR_FLUXO_FINANCEIRO_AUTORIZADO",
                    httpRequest,
                    "Mercadoria integra retornada ao estoque; pendencia sinalizada para estorno/credito no modulo financeiro autorizado");
        }

        // Encerra carga automaticamente se estava em EM_CONFERENCIA_RETORNO e nao ha retornos pendentes
        boolean encerrarSePossivel = request.encerrarCargaSeConcluido() == null || Boolean.TRUE.equals(request.encerrarCargaSeConcluido());
        if (encerrarSePossivel && carga.getStatus() == CargaStatus.EM_CONFERENCIA_RETORNO) {
            tentarEncerrarCargaPosRetorno(carga, agora, empresaId, filialId, userId, httpRequest);
        }

        tenantSupport.audit(
                "CONFERIR_RETORNO_MERCADORIA",
                "LogisticaRetornoMercadoria",
                retornoId,
                "status=AGUARDANDO_CONFERENCIA",
                "status=CONCLUIDO,cargaStatus=" + carga.getStatus() + ",pendenciaFinanceira=" + houvePendenciaFinanceira,
                httpRequest,
                firstNonBlank(request.observacoes(), "Conferencia e triagem fisica de retorno"));

        return toResponses(List.of(retorno), empresaId, filialId).get(retornoId);
    }

    @Transactional
    public RetornoMercadoriaResponse encerrarCargaRetorno(
            Long cargaId,
            Long empresaId,
            Long filialId,
            Long userId,
            HttpServletRequest httpRequest) {
        LogisticaCarga carga = cargaRepository
                .findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(cargaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Carga #" + cargaId + " nao encontrada."));
        if (carga.getStatus() == CargaStatus.ENCERRADA) {
            List<LogisticaRetornoMercadoria> rets = retornoRepository
                    .findByCargaIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(cargaId, empresaId, filialId);
            if (!rets.isEmpty()) {
                return toResponses(List.of(rets.get(0)), empresaId, filialId).get(rets.get(0).getIdLogisticaRetornoMercadoria());
            }
            return new RetornoMercadoriaResponse(
                    null, empresaId, filialId, cargaId, carga.getNumeroRomaneio(), carga.getStatus(),
                    null, null, null, StatusRetornoMercadoria.CONCLUIDO, userId, carga.getEncerradaEm(),
                    "Carga ja encerrada", true, false, List.of(), carga.getVersion(), carga.getCriadoEm());
        }
        if (carga.getStatus() != CargaStatus.EM_CONFERENCIA_RETORNO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Carga em status " + carga.getStatus() + " nao pode ser encerrada pelo fluxo de conferencia de retorno.");
        }
        List<String> pendencias = verificarPendenciasEncerramentoCarga(cargaId, empresaId, filialId);
        if (!pendencias.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel encerrar a carga #" + cargaId + ": " + String.join("; ", pendencias) + ".");
        }
        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        carga.setStatus(CargaStatus.ENCERRADA);
        carga.setEncerradaEm(agora);
        cargaRepository.save(carga);

        tenantSupport.audit(
                "ENCERRAR_CARGA_POS_RETORNO",
                "LogisticaCarga",
                cargaId,
                "status=EM_CONFERENCIA_RETORNO",
                "status=ENCERRADA,operadorId=" + userId,
                httpRequest,
                "Encerramento da carga apos conclusao de todos os retornos");

        List<LogisticaRetornoMercadoria> rets = retornoRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(cargaId, empresaId, filialId);
        if (!rets.isEmpty()) {
            return toResponses(List.of(rets.get(0)), empresaId, filialId).get(rets.get(0).getIdLogisticaRetornoMercadoria());
        }
        return new RetornoMercadoriaResponse(
                null, empresaId, filialId, cargaId, carga.getNumeroRomaneio(), carga.getStatus(),
                null, null, null, StatusRetornoMercadoria.CONCLUIDO, userId, agora,
                "Carga encerrada sem retornos pendentes", true, false, List.of(), carga.getVersion(), carga.getCriadoEm());
    }

    private void tentarEncerrarCargaPosRetorno(
            LogisticaCarga carga,
            LocalDateTime agora,
            Long empresaId,
            Long filialId,
            Long userId,
            HttpServletRequest httpRequest) {
        if (!verificarPendenciasEncerramentoCarga(carga.getIdLogisticaCarga(), empresaId, filialId).isEmpty()) {
            return;
        }
        carga.setStatus(CargaStatus.ENCERRADA);
        carga.setEncerradaEm(agora);
        cargaRepository.save(carga);

        tenantSupport.audit(
                "ENCERRAR_CARGA_POS_RETORNO",
                "LogisticaCarga",
                carga.getIdLogisticaCarga(),
                "status=EM_CONFERENCIA_RETORNO",
                "status=ENCERRADA,operadorId=" + userId,
                httpRequest,
                "Encerramento automatico da carga apos triagem de todos os retornos");
    }

    private List<String> verificarPendenciasEncerramentoCarga(Long cargaId, Long empresaId, Long filialId) {
        List<String> pendencias = new ArrayList<>();
        long pendentes = retornoRepository.countByCargaIdAndEmpresaIdAndFilialIdAndStatusIn(
                cargaId, empresaId, filialId, STATUS_RETORNO_PENDENTES);
        if (pendentes > 0) {
            pendencias.add("existem " + pendentes + " retorno(s) pendente(s) de conferencia nesta carga");
        }

        List<LogisticaCargaParada> paradas = paradaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        if (paradas.isEmpty()) {
            return pendencias;
        }

        Set<Long> ordensParaValidarRetorno = new TreeSet<>();
        for (LogisticaCargaParada p : paradas) {
            if (STATUS_PARADA_ABERTOS.contains(p.getStatusParada())) {
                pendencias.add("parada da ordem #" + p.getOrdemEntregaId()
                        + " ainda esta em status " + p.getStatusParada());
            } else if (p.getStatusParada() == ParadaStatus.PARCIAL
                    || p.getStatusParada() == ParadaStatus.NAO_REALIZADA) {
                ordensParaValidarRetorno.add(p.getOrdemEntregaId());
            }
        }

        Set<Long> todasOrdensIds = paradas.stream()
                .map(LogisticaCargaParada::getOrdemEntregaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, LogisticaOrdemEntrega> ordensMap = todasOrdensIds.isEmpty()
                ? Map.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(
                                todasOrdensIds, empresaId, filialId)
                        .stream()
                        .collect(Collectors.toMap(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega, o -> o, (a, b) -> a));

        for (LogisticaOrdemEntrega oe : ordensMap.values()) {
            if (oe.getStatus() == OrdemEntregaStatus.EM_RETORNO) {
                ordensParaValidarRetorno.add(oe.getIdLogisticaOrdemEntrega());
            }
        }

        if (ordensParaValidarRetorno.isEmpty()) {
            return pendencias;
        }

        List<LogisticaRetornoMercadoria> retornosConcluidos = retornoRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(cargaId, empresaId, filialId)
                .stream()
                .filter(r -> r.getStatus() == StatusRetornoMercadoria.CONCLUIDO)
                .toList();
        List<Long> retConcluidosIds = retornosConcluidos.stream()
                .map(LogisticaRetornoMercadoria::getIdLogisticaRetornoMercadoria)
                .toList();
        Map<Long, Long> ordemPorRetornoId = retornosConcluidos.stream()
                .filter(r -> r.getOrdemEntregaId() != null)
                .collect(Collectors.toMap(
                        LogisticaRetornoMercadoria::getIdLogisticaRetornoMercadoria,
                        LogisticaRetornoMercadoria::getOrdemEntregaId,
                        (a, b) -> a));
        Set<Long> ordensComRetornoConcluido = new TreeSet<>(ordemPorRetornoId.values());

        List<LogisticaRetornoItem> itensConcluidos = retConcluidosIds.isEmpty()
                ? List.of()
                : retornoItemRepository.findByRetornoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(
                        retConcluidosIds, empresaId, filialId);
        Map<Long, BigDecimal> concluidoPorOeItemId = new LinkedHashMap<>();
        Map<Long, Map<Long, BigDecimal>> concluidoPorOrdemEProd = new LinkedHashMap<>();
        for (LogisticaRetornoItem ri : itensConcluidos) {
            BigDecimal qtd = nvl(ri.getQuantidadeRetornada()).setScale(4, RoundingMode.HALF_UP);
            if (ri.getOrdemEntregaItemId() != null) {
                concluidoPorOeItemId.merge(ri.getOrdemEntregaItemId(), qtd, BigDecimal::add);
            } else {
                Long oeId = ordemPorRetornoId.get(ri.getRetornoId());
                if (oeId != null && ri.getProdutoId() != null) {
                    concluidoPorOrdemEProd
                            .computeIfAbsent(oeId, k -> new LinkedHashMap<>())
                            .merge(ri.getProdutoId(), qtd, BigDecimal::add);
                }
            }
        }

        Map<Long, List<LogisticaOrdemEntregaItem>> itensPorOrdem = ordemItemRepository
                .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordensParaValidarRetorno, empresaId, filialId)
                .stream()
                .collect(Collectors.groupingBy(LogisticaOrdemEntregaItem::getOrdemEntregaId));

        for (Long oeId : ordensParaValidarRetorno) {
            LogisticaOrdemEntrega oe = ordensMap.get(oeId);
            if (oe != null && oe.getStatus() == OrdemEntregaStatus.EM_RETORNO) {
                pendencias.add("ordem #" + oeId + " ainda em status EM_RETORNO");
                continue;
            }
            List<LogisticaOrdemEntregaItem> oeItens = itensPorOrdem.getOrDefault(oeId, List.of());
            boolean faltaTriagem = false;
            boolean teveSaldoNaoEntregue = false;
            for (LogisticaOrdemEntregaItem oi : oeItens) {
                BigDecimal naoEntregue = nvl(oi.getQuantidadeProgramada())
                        .subtract(nvl(oi.getQuantidadeEntregue()))
                        .max(BigDecimal.ZERO)
                        .setScale(4, RoundingMode.HALF_UP);
                if (naoEntregue.signum() > 0) {
                    teveSaldoNaoEntregue = true;
                    BigDecimal retConcluido = concluidoPorOeItemId.getOrDefault(
                            oi.getIdLogisticaOrdemEntregaItem(), BigDecimal.ZERO);
                    if (retConcluido.signum() == 0) {
                        retConcluido = concluidoPorOrdemEProd
                                .getOrDefault(oeId, Map.of())
                                .getOrDefault(oi.getProdutoId(), BigDecimal.ZERO);
                    }
                    if (retConcluido.compareTo(naoEntregue) < 0) {
                        faltaTriagem = true;
                        break;
                    }
                }
            }
            if (!teveSaldoNaoEntregue && !ordensComRetornoConcluido.contains(oeId)) {
                faltaTriagem = true;
            }
            if (faltaTriagem) {
                pendencias.add("ordem #" + oeId + " possui saldo nao entregue sem retorno CONCLUIDO");
            }
        }

        return pendencias;
    }

    private List<RetornoItemDraft> resolverItensRetorno(
            AbrirRetornoRequest request,
            LogisticaOrdemEntrega ordem,
            List<LogisticaOrdemEntregaItem> ordemItens,
            Long empresaId,
            Long filialId) {
        List<RetornoItemDraft> drafts = new ArrayList<>();
        if (request.itens() != null && !request.itens().isEmpty()) {
            Set<Long> prodIds = request.itens().stream()
                    .map(RetornoItemInput::produtoId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            Map<Long, Produto> prods = prodIds.isEmpty()
                    ? Map.of()
                    : produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)
                            .stream().collect(Collectors.toMap(Produto::getIdProduto, p -> p, (a, b) -> a));

            Map<Long, LogisticaOrdemEntregaItem> ordemItemPorId = new LinkedHashMap<>();
            Map<Long, List<LogisticaOrdemEntregaItem>> ordemItensPorProd = new LinkedHashMap<>();
            for (LogisticaOrdemEntregaItem oi : ordemItens) {
                ordemItemPorId.put(oi.getIdLogisticaOrdemEntregaItem(), oi);
                ordemItensPorProd.computeIfAbsent(oi.getProdutoId(), k -> new ArrayList<>()).add(oi);
            }
            Map<Long, BigDecimal> solicitadoPorOeItem = new LinkedHashMap<>();

            for (RetornoItemInput in : request.itens()) {
                if (in.quantidadeRetornada() == null || in.quantidadeRetornada().signum() <= 0) {
                    throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                            "Quantidade retornada deve ser maior que zero.");
                }
                if (!prods.containsKey(in.produtoId())) {
                    throw new IllegalArgumentException("Produto #" + in.produtoId() + " nao encontrado na filial.");
                }
                BigDecimal qtd = in.quantidadeRetornada().setScale(4, RoundingMode.HALF_UP);
                Long oeItemId = in.ordemEntregaItemId();

                if (ordem != null) {
                    LogisticaOrdemEntregaItem oi = null;
                    if (oeItemId != null) {
                        oi = ordemItemPorId.get(oeItemId);
                        if (oi == null) {
                            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                                    "Item #" + oeItemId + " nao pertence a ordem de entrega #"
                                            + ordem.getIdLogisticaOrdemEntrega() + ".");
                        }
                        if (!Objects.equals(oi.getProdutoId(), in.produtoId())) {
                            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                                    "Produto #" + in.produtoId() + " diverge do produto do item #" + oeItemId + ".");
                        }
                    } else {
                        List<LogisticaOrdemEntregaItem> candidatos = ordemItensPorProd.get(in.produtoId());
                        if (candidatos == null || candidatos.isEmpty()) {
                            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                                    "Produto #" + in.produtoId() + " nao pertence a ordem de entrega #"
                                            + ordem.getIdLogisticaOrdemEntrega() + ".");
                        }
                        for (LogisticaOrdemEntregaItem cand : candidatos) {
                            BigDecimal jaAlocado = solicitadoPorOeItem.getOrDefault(
                                    cand.getIdLogisticaOrdemEntregaItem(), BigDecimal.ZERO);
                            if (calcularSaldoRetornavel(cand).subtract(jaAlocado).compareTo(qtd) >= 0) {
                                oi = cand;
                                break;
                            }
                        }
                        if (oi == null) {
                            oi = candidatos.get(0);
                        }
                        oeItemId = oi.getIdLogisticaOrdemEntregaItem();
                    }

                    BigDecimal saldoRetornavel = calcularSaldoRetornavel(oi);
                    BigDecimal novoSolicitado = solicitadoPorOeItem
                            .getOrDefault(oeItemId, BigDecimal.ZERO)
                            .add(qtd)
                            .setScale(4, RoundingMode.HALF_UP);
                    if (saldoRetornavel.signum() <= 0 || novoSolicitado.compareTo(saldoRetornavel) > 0) {
                        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                                "Quantidade retornada (" + novoSolicitado
                                        + ") excede o saldo retornavel (" + saldoRetornavel
                                        + ") do item #" + oeItemId + ".");
                    }
                    solicitadoPorOeItem.put(oeItemId, novoSolicitado);
                } else if (oeItemId != null) {
                    throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                            "Informe ordemEntregaId ao referenciar item #" + oeItemId + " da ordem de entrega.");
                }

                drafts.add(new RetornoItemDraft(
                        oeItemId,
                        in.produtoId(),
                        qtd,
                        trimToNull(in.observacao())));
            }
            return drafts;
        }

        for (LogisticaOrdemEntregaItem oi : ordemItens) {
            BigDecimal saldoRetornavel = calcularSaldoRetornavel(oi);
            if (saldoRetornavel.signum() > 0) {
                drafts.add(new RetornoItemDraft(
                        oi.getIdLogisticaOrdemEntregaItem(),
                        oi.getProdutoId(),
                        saldoRetornavel,
                        "Item nao entregue na rota"));
            }
        }
        return drafts;
    }

    private BigDecimal calcularSaldoRetornavel(LogisticaOrdemEntregaItem oi) {
        return nvl(oi.getQuantidadeProgramada())
                .subtract(nvl(oi.getQuantidadeEntregue()))
                .subtract(nvl(oi.getQuantidadeRetornada()))
                .max(BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);
    }

    private Long resolverVendaRef(
            LogisticaRetornoItem ri,
            Map<Long, LogisticaOrdemEntregaItem> ordemItemPorId,
            Long vendaFallback) {
        if (ri.getOrdemEntregaItemId() != null && ordemItemPorId.containsKey(ri.getOrdemEntregaItemId())) {
            Long oiVenda = ordemItemPorId.get(ri.getOrdemEntregaItemId()).getVendaId();
            if (oiVenda != null) {
                return oiVenda;
            }
        }
        return vendaFallback;
    }

    public Map<Long, RetornoMercadoriaResponse> toResponses(
            List<LogisticaRetornoMercadoria> retornos, Long empresaId, Long filialId) {
        if (retornos == null || retornos.isEmpty()) {
            return Map.of();
        }
        List<Long> retIds = retornos.stream().map(LogisticaRetornoMercadoria::getIdLogisticaRetornoMercadoria).toList();
        Set<Long> cargaIds = retornos.stream().map(LogisticaRetornoMercadoria::getCargaId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> ordemIds = retornos.stream().map(LogisticaRetornoMercadoria::getOrdemEntregaId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, LogisticaCarga> cargasMap = cargaIds.isEmpty()
                ? Map.of()
                : cargaRepository.findByIdLogisticaCargaInAndEmpresaIdAndFilialId(cargaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaCarga::getIdLogisticaCarga, c -> c, (a, b) -> a));
        Map<Long, LogisticaOrdemEntrega> ordensMap = ordemIds.isEmpty()
                ? Map.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordemIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega, o -> o, (a, b) -> a));

        List<LogisticaRetornoItem> allItems = retornoItemRepository
                .findByRetornoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(retIds, empresaId, filialId);
        Map<Long, List<LogisticaRetornoItem>> itemsByRet = allItems.stream()
                .collect(Collectors.groupingBy(LogisticaRetornoItem::getRetornoId));

        Set<Long> prodIds = allItems.stream().map(LogisticaRetornoItem::getProdutoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> prodDescMap = prodIds.isEmpty()
                ? Map.of()
                : produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Produto::getIdProduto, Produto::getDescricao, (a, b) -> a));

        Map<Long, RetornoMercadoriaResponse> result = new LinkedHashMap<>();
        for (LogisticaRetornoMercadoria r : retornos) {
            LogisticaCarga carga = cargasMap.get(r.getCargaId());
            LogisticaOrdemEntrega ordem = r.getOrdemEntregaId() != null ? ordensMap.get(r.getOrdemEntregaId()) : null;
            List<LogisticaRetornoItem> items = itemsByRet.getOrDefault(r.getIdLogisticaRetornoMercadoria(), List.of());

            boolean pendenciaFin = false;
            List<RetornoItemResponse> itemResps = new ArrayList<>(items.size());
            for (LogisticaRetornoItem it : items) {
                boolean itemPendFin = it.getAcaoDestino() == AcaoDestinoRetorno.DEVOLVER_ESTOQUE
                        && it.getEstoqueMovimentacaoId() != null;
                if (itemPendFin) {
                    pendenciaFin = true;
                }
                itemResps.add(new RetornoItemResponse(
                        it.getIdLogisticaRetornoItem(),
                        it.getOrdemEntregaItemId(),
                        it.getProdutoId(),
                        prodDescMap.getOrDefault(it.getProdutoId(), "Produto #" + it.getProdutoId()),
                        it.getQuantidadeRetornada(),
                        it.getCondicaoFisica(),
                        it.getAcaoDestino(),
                        it.getEstoqueMovimentacaoId(),
                        it.getDevolucaoAutorizadaPorUsuarioId(),
                        itemPendFin,
                        it.getObservacao()));
            }

            result.put(r.getIdLogisticaRetornoMercadoria(), new RetornoMercadoriaResponse(
                    r.getIdLogisticaRetornoMercadoria(),
                    r.getEmpresaId(),
                    r.getFilialId(),
                    r.getCargaId(),
                    carga != null ? carga.getNumeroRomaneio() : null,
                    carga != null ? carga.getStatus() : null,
                    r.getOrdemEntregaId(),
                    ordem != null ? ordem.getNumeroOrdem() : null,
                    r.getOcorrenciaId(),
                    r.getStatus(),
                    r.getConferenteUsuarioId(),
                    r.getConferidoEm(),
                    r.getObservacoes(),
                    carga != null && carga.getStatus() == CargaStatus.ENCERRADA,
                    pendenciaFin,
                    itemResps,
                    r.getVersion(),
                    r.getCriadoEm()));
        }
        return result;
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        return b;
    }

    private String appendObs(String atual, String extra) {
        if (atual == null || atual.isBlank()) {
            return extra.length() > 500 ? extra.substring(0, 500) : extra;
        }
        String joined = atual + " | " + extra;
        return joined.length() > 500 ? joined.substring(0, 500) : joined;
    }

    private record RetornoItemDraft(Long ordemEntregaItemId, Long produtoId, BigDecimal quantidade, String observacao) {
    }
}
