package com.apexgestor.logistica.ocorrencia;

import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaJanelaAtendimentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotivoOcorrencia;
import com.apexgestor.logistica.cadastro.LogisticaMotivoOcorrenciaRepository;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.LogisticaCargaParadaRepository;
import com.apexgestor.logistica.carga.LogisticaCargaRepository;
import com.apexgestor.logistica.carga.ParadaStatus;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.integracao.LogisticsNotificationOutboxService;
import com.apexgestor.logistica.integracao.NotificacaoLogisticaEventoTipo;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.EnfileirarNotificacaoCommand;
import com.apexgestor.logistica.ocorrencia.OcorrenciaRetornoDtos.*;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.transporte.AcompanhamentoEntregaService;
import com.apexgestor.logistica.transporte.EtapaHistoricoLogistico;
import com.apexgestor.logistica.transporte.LogisticaEvidenciaArquivoRepository;
import com.apexgestor.logistica.transporte.OrigemEventoLogistico;
import com.apexgestor.shared.pagination.PageResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OcorrenciaLogisticaService {

    private static final TypeReference<List<OcorrenciaItemInput>> ITENS_TYPE = new TypeReference<>() {};

    private final LogisticaOcorrenciaRepository ocorrenciaRepository;
    private final LogisticaRetornoMercadoriaRepository retornoRepository;
    private final LogisticaMotivoOcorrenciaRepository motivoRepository;
    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository ordemItemRepository;
    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaCargaParadaRepository paradaRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaJanelaAtendimentoRepository janelaRepository;
    private final LogisticaEvidenciaArquivoRepository evidenciaRepository;
    private final RetornoMercadoriaService retornoService;
    private final AcompanhamentoEntregaService acompanhamentoService;
    private final LogisticsNotificationOutboxService notificationOutboxService;
    private final ComercialTenantSupport tenantSupport;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public OcorrenciaLogisticaService(
            LogisticaOcorrenciaRepository ocorrenciaRepository,
            LogisticaRetornoMercadoriaRepository retornoRepository,
            LogisticaMotivoOcorrenciaRepository motivoRepository,
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository ordemItemRepository,
            LogisticaCargaRepository cargaRepository,
            LogisticaCargaParadaRepository paradaRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaJanelaAtendimentoRepository janelaRepository,
            LogisticaEvidenciaArquivoRepository evidenciaRepository,
            RetornoMercadoriaService retornoService,
            AcompanhamentoEntregaService acompanhamentoService,
            LogisticsNotificationOutboxService notificationOutboxService,
            ComercialTenantSupport tenantSupport) {
        this.ocorrenciaRepository = ocorrenciaRepository;
        this.retornoRepository = retornoRepository;
        this.motivoRepository = motivoRepository;
        this.ordemRepository = ordemRepository;
        this.ordemItemRepository = ordemItemRepository;
        this.cargaRepository = cargaRepository;
        this.paradaRepository = paradaRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.janelaRepository = janelaRepository;
        this.evidenciaRepository = evidenciaRepository;
        this.retornoService = retornoService;
        this.acompanhamentoService = acompanhamentoService;
        this.notificationOutboxService = notificationOutboxService;
        this.tenantSupport = tenantSupport;
    }

    @Transactional(readOnly = true)
    public PageResponse<OcorrenciaResponse> listar(
            StatusOcorrenciaLogistica status,
            String tipoCodigo,
            EncaminhamentoOcorrencia encaminhamento,
            Long ordemEntregaId,
            Long cargaId,
            LocalDate dataInicio,
            LocalDate dataFim,
            String q,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Specification<LogisticaOcorrencia> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                status != null ? (root, query, cb) -> cb.equal(root.get("status"), status) : null,
                trimToNull(tipoCodigo) != null
                        ? (root, query, cb) -> cb.equal(cb.upper(root.get("tipoCodigo")), tipoCodigo.trim().toUpperCase(Locale.ROOT))
                        : null,
                encaminhamento != null ? (root, query, cb) -> cb.equal(root.get("encaminhamento"), encaminhamento) : null,
                ordemEntregaId != null ? (root, query, cb) -> cb.equal(root.get("ordemEntregaId"), ordemEntregaId) : null,
                cargaId != null ? (root, query, cb) -> cb.equal(root.get("cargaId"), cargaId) : null,
                dataInicio != null ? (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("ocorridoEm"), dataInicio.atStartOfDay()) : null,
                dataFim != null ? (root, query, cb) -> cb.lessThanOrEqualTo(root.get("ocorridoEm"), dataFim.atTime(23, 59, 59)) : null,
                TenantSpecificationUtils.textSearch(q, "tipoCodigo", "descricao", "resolucaoObservacao"));
        Page<LogisticaOcorrencia> page = ocorrenciaRepository.findAll(spec, pageable);
        Map<Long, OcorrenciaResponse> map = toResponses(page.getContent(), empresaId, filialId);
        return PageResponse.from(page, o -> map.get(o.getIdLogisticaOcorrencia()));
    }

    @Transactional(readOnly = true)
    public OcorrenciaResponse obter(Long id, Long empresaId, Long filialId) {
        LogisticaOcorrencia oc = ocorrenciaRepository
                .findByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ocorrencia logistica #" + id + " nao encontrada."));
        return toResponses(List.of(oc), empresaId, filialId).get(id);
    }

    @Transactional
    public OcorrenciaResponse criarOcorrencia(
            CriarOcorrenciaRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String idempKey = trimToNull(request.idempotencyKey());
        if (idempKey != null) {
            Optional<LogisticaOcorrencia> existing = ocorrenciaRepository
                    .findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existing.isPresent()) {
                LogisticaOcorrencia found = existing.get();
                if (!Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de ocorrencia ja utilizada em outra filial.");
                }
                return toResponses(List.of(found), empresaId, filialId).get(found.getIdLogisticaOcorrencia());
            }
        }

        if (request.ordemEntregaId() == null && request.cargaId() == null && request.vendaId() == null) {
            throw new IllegalArgumentException("Informe ao menos ordemEntregaId, cargaId ou vendaId.");
        }

        if (request.encaminhamento() == EncaminhamentoOcorrencia.CANCELAR_ORDEM) {
            tenantSupport.requirePermission(
                    httpRequest,
                    ApexPermission.LOGISTICS_CANCEL_AUTHORIZE,
                    "Logistica",
                    "cancelar ordem de entrega via ocorrencia");
        }

        LogisticaMotivoOcorrencia motivo = null;
        if (request.motivoId() != null) {
            motivo = motivoRepository
                    .findByIdLogisticaMotivoOcorrenciaAndEmpresaIdAndFilialId(request.motivoId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Motivo de ocorrencia #" + request.motivoId() + " nao encontrado."));
            if (motivo.isExigeFoto() && request.evidenciaId() == null) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "O motivo '" + motivo.getDescricao() + "' exige evidencia fotografica obrigatoria.");
            }
        }
        String tipoCodigo = trimToNull(request.tipoCodigo());
        if (tipoCodigo == null && motivo != null) {
            tipoCodigo = motivo.getCodigo();
        }
        if (tipoCodigo == null) {
            throw new IllegalArgumentException("Informe tipoCodigo ou motivoId para a ocorrencia.");
        }
        tipoCodigo = tipoCodigo.toUpperCase(Locale.ROOT);

        if (request.evidenciaId() != null && evidenciaRepository
                .findByIdLogisticaEvidenciaArquivoAndEmpresaIdAndFilialId(request.evidenciaId(), empresaId, filialId)
                .isEmpty()) {
            throw new IllegalArgumentException("Evidencia #" + request.evidenciaId() + " nao encontrada.");
        }

        // Pre-leitura para impor ordem global de locks: Agendamento asc -> Carga -> Ordem
        Long cargaIdResolvido = request.cargaId();
        Set<Long> agIdsAsc = new TreeSet<>();
        if (request.ordemEntregaId() != null) {
            LogisticaOrdemEntrega oePreview = ordemRepository
                    .findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(request.ordemEntregaId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Ordem de entrega #" + request.ordemEntregaId() + " nao encontrada."));
            if (oePreview.getAgendamentoId() != null) {
                agIdsAsc.add(oePreview.getAgendamentoId());
            }
            for (LogisticaOrdemEntregaItem oi : ordemItemRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            request.ordemEntregaId(), empresaId, filialId)) {
                if (oi.getAgendamentoId() != null) {
                    agIdsAsc.add(oi.getAgendamentoId());
                }
            }
            if (cargaIdResolvido == null) {
                cargaIdResolvido = paradaRepository
                        .findByOrdemEntregaIdAndEmpresaIdAndFilialId(request.ordemEntregaId(), empresaId, filialId)
                        .stream()
                        .max(Comparator.comparing(LogisticaCargaParada::getIdLogisticaCargaParada))
                        .map(LogisticaCargaParada::getCargaId)
                        .orElse(null);
            }
        }

        // 1. Lock Agendamentos asc
        List<LogisticaAgendamento> agendamentosLocked = new ArrayList<>();
        for (Long agId : agIdsAsc) {
            agendamentoRepository.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .ifPresent(agendamentosLocked::add);
        }

        // 2. Lock Carga
        final Long cargaIdFinal = cargaIdResolvido;
        LogisticaCarga cargaLocked = cargaIdFinal != null
                ? cargaRepository.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(cargaIdFinal, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Carga #" + cargaIdFinal + " nao encontrada."))
                : null;

        // 3. Lock Ordem
        LogisticaOrdemEntrega ordemLocked = request.ordemEntregaId() != null
                ? ordemRepository.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(
                        request.ordemEntregaId(), empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Ordem de entrega #" + request.ordemEntregaId() + " nao encontrada."))
                : null;

        // Re-check Idempotency-Key pos-lock
        if (idempKey != null) {
            Optional<LogisticaOcorrencia> existingAfterLock = ocorrenciaRepository
                    .findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existingAfterLock.isPresent()) {
                LogisticaOcorrencia found = existingAfterLock.get();
                if (!Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de ocorrencia ja utilizada em outra filial.");
                }
                return toResponses(List.of(found), empresaId, filialId).get(found.getIdLogisticaOcorrencia());
            }
        }

        Long vendaIdResolvido = request.vendaId() != null
                ? request.vendaId()
                : (ordemLocked != null ? ordemLocked.getVendaId() : null);
        LocalDateTime ocorridoEm = request.ocorridoEm() != null
                ? request.ocorridoEm().truncatedTo(ChronoUnit.SECONDS)
                : LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

        LogisticaOcorrencia oc = new LogisticaOcorrencia();
        oc.setEmpresaId(empresaId);
        oc.setFilialId(filialId);
        oc.setOrdemEntregaId(ordemLocked != null ? ordemLocked.getIdLogisticaOrdemEntrega() : null);
        oc.setCargaId(cargaLocked != null ? cargaLocked.getIdLogisticaCarga() : null);
        oc.setVendaId(vendaIdResolvido);
        oc.setMotivoId(motivo != null ? motivo.getIdLogisticaMotivoOcorrencia() : null);
        oc.setTipoCodigo(tipoCodigo);
        oc.setDescricao(request.descricao().trim());
        oc.setEncaminhamento(request.encaminhamento());
        oc.setStatus(request.encaminhamento() == EncaminhamentoOcorrencia.RESOLVIDA_NO_LOCAL
                ? StatusOcorrenciaLogistica.RESOLVIDA
                : StatusOcorrenciaLogistica.ABERTA);
        oc.setEvidenciaId(request.evidenciaId());
        oc.setResponsavelUsuarioId(userId);
        oc.setOcorridoEm(ocorridoEm);
        if (oc.getStatus() == StatusOcorrenciaLogistica.RESOLVIDA) {
            oc.setResolvidoEm(ocorridoEm);
            oc.setResolucaoObservacao("Resolvida no local no ato do registro.");
        }
        oc.setItensJson(serializeItens(request.itens()));
        oc.setIdempotencyKey(idempKey);

        LogisticaOcorrencia saved = ocorrenciaRepository.save(oc);

        // Executa efeitos operacionais do encaminhamento
        Long retornoGeradoId = aplicarEncaminhamento(
                saved,
                request.encaminhamento(),
                request.novaDataReagendamento(),
                request.novaJanelaId(),
                request.itens(),
                ordemLocked,
                cargaLocked,
                agendamentosLocked,
                true,
                empresaId,
                filialId,
                userId,
                userLogin,
                httpRequest);

        // Enfileira notificacao no outbox se houver ordem
        if (ordemLocked != null) {
            NotificacaoLogisticaEventoTipo eventoNotif = request.encaminhamento() == EncaminhamentoOcorrencia.REAGENDAR
                    ? NotificacaoLogisticaEventoTipo.REAGENDAMENTO
                    : NotificacaoLogisticaEventoTipo.ENTREGA_NAO_REALIZADA;
            notificationOutboxService.enfileirar(new EnfileirarNotificacaoCommand(
                    empresaId,
                    filialId,
                    eventoNotif,
                    "LogisticaOcorrencia",
                    saved.getIdLogisticaOcorrencia(),
                    null,
                    ordemLocked.getDestinatarioTelefone(),
                    "Ocorrencia na entrega " + ordemLocked.getNumeroOrdem() + " (" + tipoCodigo + ")",
                    saved.getDescricao(),
                    Map.of(
                            "ocorrenciaId", saved.getIdLogisticaOcorrencia(),
                            "ordemEntregaId", ordemLocked.getIdLogisticaOrdemEntrega(),
                            "numeroOrdem", ordemLocked.getNumeroOrdem(),
                            "tipoCodigo", tipoCodigo,
                            "encaminhamento", request.encaminhamento().name()),
                    "OCORR-" + saved.getIdLogisticaOcorrencia()));
        }

        tenantSupport.audit(
                "REGISTRAR_OCORRENCIA_LOGISTICA",
                "LogisticaOcorrencia",
                saved.getIdLogisticaOcorrencia(),
                null,
                "tipo=" + tipoCodigo + ",encaminhamento=" + request.encaminhamento()
                        + ",ordemId=" + saved.getOrdemEntregaId()
                        + ",cargaId=" + saved.getCargaId()
                        + (retornoGeradoId != null ? ",retornoId=" + retornoGeradoId : ""),
                httpRequest,
                saved.getDescricao());

        return toResponses(List.of(saved), empresaId, filialId).get(saved.getIdLogisticaOcorrencia());
    }

    @Transactional
    public OcorrenciaResponse tratarOcorrencia(
            Long ocorrenciaId,
            TratarOcorrenciaRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        LogisticaOcorrencia preview = ocorrenciaRepository
                .findByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(ocorrenciaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ocorrencia #" + ocorrenciaId + " nao encontrada."));

        EncaminhamentoOcorrencia encAlvo = request.encaminhamento() != null
                ? request.encaminhamento()
                : preview.getEncaminhamento();
        if (encAlvo == EncaminhamentoOcorrencia.CANCELAR_ORDEM) {
            tenantSupport.requirePermission(
                    httpRequest,
                    ApexPermission.LOGISTICS_CANCEL_AUTHORIZE,
                    "Logistica",
                    "cancelar ordem de entrega ao tratar ocorrencia");
        }

        // Pre-leitura para ordem global de locks: Agendamento asc -> Carga -> Ordem -> Ocorrencia
        Set<Long> agIdsAsc = new TreeSet<>();
        if (preview.getOrdemEntregaId() != null) {
            ordemRepository.findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(
                    preview.getOrdemEntregaId(), empresaId, filialId).ifPresent(oe -> {
                if (oe.getAgendamentoId() != null) agIdsAsc.add(oe.getAgendamentoId());
            });
            for (LogisticaOrdemEntregaItem oi : ordemItemRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            preview.getOrdemEntregaId(), empresaId, filialId)) {
                if (oi.getAgendamentoId() != null) agIdsAsc.add(oi.getAgendamentoId());
            }
        }

        List<LogisticaAgendamento> agendamentosLocked = new ArrayList<>();
        for (Long agId : agIdsAsc) {
            agendamentoRepository.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .ifPresent(agendamentosLocked::add);
        }
        LogisticaCarga cargaLocked = preview.getCargaId() != null
                ? cargaRepository.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(
                        preview.getCargaId(), empresaId, filialId).orElse(null)
                : null;
        LogisticaOrdemEntrega ordemLocked = preview.getOrdemEntregaId() != null
                ? ordemRepository.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(
                        preview.getOrdemEntregaId(), empresaId, filialId).orElse(null)
                : null;
        LogisticaOcorrencia oc = ocorrenciaRepository
                .findLockedByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(ocorrenciaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ocorrencia #" + ocorrenciaId + " nao encontrada."));

        StatusOcorrenciaLogistica statusAntes = oc.getStatus();
        oc.setStatus(request.novoStatus());
        oc.setEncaminhamento(encAlvo);
        oc.setResponsavelUsuarioId(userId);
        oc.setResolucaoObservacao(request.resolucaoObservacao().trim());
        if (request.novoStatus() == StatusOcorrenciaLogistica.RESOLVIDA
                || request.novoStatus() == StatusOcorrenciaLogistica.CANCELADA) {
            oc.setResolvidoEm(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        }
        ocorrenciaRepository.save(oc);

        boolean abrirRetorno = Boolean.TRUE.equals(request.abrirRetornoAutomatico())
                || (request.encaminhamento() != null
                        && (encAlvo == EncaminhamentoOcorrencia.RETORNAR_FILIAL
                                || encAlvo == EncaminhamentoOcorrencia.ABRIR_DEVOLUCAO));

        if (request.encaminhamento() != null || Boolean.TRUE.equals(request.abrirRetornoAutomatico())) {
            aplicarEncaminhamento(
                    oc,
                    encAlvo,
                    request.novaDataReagendamento(),
                    request.novaJanelaId(),
                    deserializeItens(oc.getItensJson()),
                    ordemLocked,
                    cargaLocked,
                    agendamentosLocked,
                    abrirRetorno,
                    empresaId,
                    filialId,
                    userId,
                    userLogin,
                    httpRequest);
        }

        tenantSupport.audit(
                "TRATAR_OCORRENCIA_LOGISTICA",
                "LogisticaOcorrencia",
                ocorrenciaId,
                "status=" + statusAntes,
                "status=" + oc.getStatus() + ",encaminhamento=" + oc.getEncaminhamento(),
                httpRequest,
                oc.getResolucaoObservacao());

        return toResponses(List.of(oc), empresaId, filialId).get(ocorrenciaId);
    }

    private Long aplicarEncaminhamento(
            LogisticaOcorrencia oc,
            EncaminhamentoOcorrencia encaminhamento,
            LocalDate novaData,
            Long novaJanelaId,
            List<OcorrenciaItemInput> itensInput,
            LogisticaOrdemEntrega ordem,
            LogisticaCarga carga,
            List<LogisticaAgendamento> agendamentos,
            boolean permitirAberturaRetorno,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        Long retornoGeradoId = null;

        if (novaJanelaId != null && ordem != null) {
            janelaRepository.findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(novaJanelaId, empresaId, filialId)
                    .ifPresent(j -> {
                        ordem.setJanelaId(j.getIdLogisticaJanelaAtendimento());
                        ordem.setJanelaNome(j.getNome());
                    });
        }

        switch (encaminhamento) {
            case REAGENDAR -> {
                if (ordem != null && ordem.getStatus() == OrdemEntregaStatus.ENTREGUE) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ordem de entrega #" + ordem.getIdLogisticaOrdemEntrega()
                                    + " ja esta ENTREGUE e nao pode ser reagendada.");
                }
                if (ordem != null && ordem.getStatus() != OrdemEntregaStatus.CANCELADA) {
                    OrdemEntregaStatus antes = ordem.getStatus();
                    ordem.setStatus(OrdemEntregaStatus.REAGENDADA);
                    if (novaData != null) {
                        ordem.setDataProgramada(novaData);
                    }
                    ordemRepository.save(ordem);
                    atualizarParadaSeHouver(carga, ordem, ParadaStatus.NAO_REALIZADA, agora, empresaId, filialId);
                    acompanhamentoService.registrarEvento(
                            empresaId, filialId, ordem.getIdLogisticaOrdemEntrega(),
                            carga != null ? carga.getIdLogisticaCarga() : null,
                            ordem.getAgendamentoId(), ordem.getVendaId(),
                            EtapaHistoricoLogistico.REAGENDADA, antes.name(), OrdemEntregaStatus.REAGENDADA.name(),
                            "Ocorrencia #" + oc.getIdLogisticaOcorrencia() + " (" + oc.getTipoCodigo() + "): reagendada.",
                            userId, userLogin, OrigemEventoLogistico.WEB, null, null, null, null, null, agora);
                }
                for (LogisticaAgendamento ag : agendamentos) {
                    if (ag.getStatus() != AgendamentoStatus.CANCELADO && ag.getStatus() != AgendamentoStatus.CONCLUIDO) {
                        ag.setStatus(AgendamentoStatus.REAGENDADO);
                        if (novaData != null) {
                            ag.setDataAgendada(novaData);
                        }
                        if (novaJanelaId != null) {
                            ag.setJanelaId(novaJanelaId);
                        }
                        ag.setMotivoReagendamento("Ocorrencia #" + oc.getIdLogisticaOcorrencia() + ": " + oc.getTipoCodigo());
                        agendamentoRepository.save(ag);
                    }
                }
            }
            case RETORNAR_FILIAL, ABRIR_DEVOLUCAO -> {
                if (ordem != null && ordem.getStatus() != OrdemEntregaStatus.CANCELADA
                        && ordem.getStatus() != OrdemEntregaStatus.ENTREGUE) {
                    OrdemEntregaStatus antes = ordem.getStatus();
                    ordem.setStatus(OrdemEntregaStatus.EM_RETORNO);
                    ordemRepository.save(ordem);
                    atualizarParadaSeHouver(carga, ordem, ParadaStatus.NAO_REALIZADA, agora, empresaId, filialId);
                    acompanhamentoService.registrarEvento(
                            empresaId, filialId, ordem.getIdLogisticaOrdemEntrega(),
                            carga != null ? carga.getIdLogisticaCarga() : null,
                            ordem.getAgendamentoId(), ordem.getVendaId(),
                            EtapaHistoricoLogistico.ENTREGA_NAO_REALIZADA, antes.name(), OrdemEntregaStatus.EM_RETORNO.name(),
                            "Ocorrencia #" + oc.getIdLogisticaOcorrencia() + " (" + oc.getTipoCodigo() + "): encaminhada para retorno a filial.",
                            userId, userLogin, OrigemEventoLogistico.WEB, null, null, null, null, null, agora);
                }
                if (permitirAberturaRetorno && carga != null) {
                    List<LogisticaRetornoMercadoria> jaExistentes = retornoRepository
                            .findByOcorrenciaIdInAndEmpresaIdAndFilialId(
                                    List.of(oc.getIdLogisticaOcorrencia()), empresaId, filialId);
                    if (jaExistentes.isEmpty()) {
                        List<RetornoItemInput> retItens = itensInput == null ? List.of()
                                : itensInput.stream()
                                        .map(i -> new RetornoItemInput(
                                                i.ordemEntregaItemId(), i.produtoId(), i.quantidade(), i.observacao()))
                                        .toList();
                        RetornoMercadoriaResponse retResp = retornoService.abrirRetorno(
                                new AbrirRetornoRequest(
                                        carga.getIdLogisticaCarga(),
                                        ordem != null ? ordem.getIdLogisticaOrdemEntrega() : null,
                                        oc.getIdLogisticaOcorrencia(),
                                        "Retorno gerado pela ocorrencia #" + oc.getIdLogisticaOcorrencia() + " (" + oc.getTipoCodigo() + ")",
                                        retItens,
                                        "RET-OCORR-" + oc.getIdLogisticaOcorrencia()),
                                empresaId, filialId, userId, userLogin, httpRequest);
                        retornoGeradoId = retResp.id();
                    } else {
                        retornoGeradoId = jaExistentes.get(0).getIdLogisticaRetornoMercadoria();
                    }
                }
            }
            case NOVA_SEPARACAO -> {
                if (ordem != null && ordem.getStatus() == OrdemEntregaStatus.ENTREGUE) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ordem de entrega #" + ordem.getIdLogisticaOrdemEntrega()
                                    + " ja esta ENTREGUE e nao pode ir para nova separacao.");
                }
                if (ordem != null && ordem.getStatus() != OrdemEntregaStatus.CANCELADA) {
                    OrdemEntregaStatus antes = ordem.getStatus();
                    ordem.setStatus(OrdemEntregaStatus.REAGENDADA);
                    ordemRepository.save(ordem);
                    acompanhamentoService.registrarEvento(
                            empresaId, filialId, ordem.getIdLogisticaOrdemEntrega(),
                            carga != null ? carga.getIdLogisticaCarga() : null,
                            ordem.getAgendamentoId(), ordem.getVendaId(),
                            EtapaHistoricoLogistico.AGUARDANDO_SEPARACAO, antes.name(), OrdemEntregaStatus.REAGENDADA.name(),
                            "Ocorrencia #" + oc.getIdLogisticaOcorrencia() + ": encaminhada para nova separacao.",
                            userId, userLogin, OrigemEventoLogistico.WEB, null, null, null, null, null, agora);
                }
                for (LogisticaAgendamento ag : agendamentos) {
                    if (ag.getStatus() != AgendamentoStatus.CANCELADO && ag.getStatus() != AgendamentoStatus.CONCLUIDO) {
                        ag.setStatus(AgendamentoStatus.REAGENDADO);
                        agendamentoRepository.save(ag);
                    }
                }
            }
            case CANCELAR_ORDEM -> {
                if (ordem != null && ordem.getStatus() == OrdemEntregaStatus.ENTREGUE) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ordem de entrega #" + ordem.getIdLogisticaOrdemEntrega()
                                    + " ja esta ENTREGUE e nao pode ser cancelada.");
                }
                if (ordem != null && ordem.getStatus() != OrdemEntregaStatus.CANCELADA) {
                    OrdemEntregaStatus antes = ordem.getStatus();
                    ordem.setStatus(OrdemEntregaStatus.CANCELADA);
                    ordemRepository.save(ordem);
                    atualizarParadaSeHouver(carga, ordem, ParadaStatus.CANCELADA, agora, empresaId, filialId);
                    acompanhamentoService.registrarEvento(
                            empresaId, filialId, ordem.getIdLogisticaOrdemEntrega(),
                            carga != null ? carga.getIdLogisticaCarga() : null,
                            ordem.getAgendamentoId(), ordem.getVendaId(),
                            EtapaHistoricoLogistico.CANCELADA, antes.name(), OrdemEntregaStatus.CANCELADA.name(),
                            "Ordem cancelada via ocorrencia #" + oc.getIdLogisticaOcorrencia() + " (" + oc.getTipoCodigo() + ").",
                            userId, userLogin, OrigemEventoLogistico.WEB, null, null, null, null, null, agora);
                }
            }
            case ANALISE_GESTOR, RESOLVIDA_NO_LOCAL -> {
                if (ordem != null) {
                    acompanhamentoService.registrarEvento(
                            empresaId, filialId, ordem.getIdLogisticaOrdemEntrega(),
                            carga != null ? carga.getIdLogisticaCarga() : null,
                            ordem.getAgendamentoId(), ordem.getVendaId(),
                            EtapaHistoricoLogistico.ENTREGA_NAO_REALIZADA,
                            ordem.getStatus().name(), ordem.getStatus().name(),
                            "Ocorrencia #" + oc.getIdLogisticaOcorrencia() + " (" + oc.getTipoCodigo()
                                    + ") - encaminhamento: " + encaminhamento.name(),
                            userId, userLogin, OrigemEventoLogistico.WEB, null, null, null, null, null, agora);
                }
            }
        }
        return retornoGeradoId;
    }

    private void atualizarParadaSeHouver(
            LogisticaCarga carga,
            LogisticaOrdemEntrega ordem,
            ParadaStatus novoStatus,
            LocalDateTime agora,
            Long empresaId,
            Long filialId) {
        if (carga == null || ordem == null) {
            return;
        }
        paradaRepository.findByCargaIdAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                        carga.getIdLogisticaCarga(), ordem.getIdLogisticaOrdemEntrega(), empresaId, filialId)
                .ifPresent(parada -> {
                    parada.setStatusParada(novoStatus);
                    parada.setConcluidaEm(agora);
                    paradaRepository.save(parada);
                });
    }

    public Map<Long, OcorrenciaResponse> toResponses(
            List<LogisticaOcorrencia> ocorrencias, Long empresaId, Long filialId) {
        if (ocorrencias == null || ocorrencias.isEmpty()) {
            return Map.of();
        }
        List<Long> ocIds = ocorrencias.stream().map(LogisticaOcorrencia::getIdLogisticaOcorrencia).toList();
        Set<Long> ordemIds = ocorrencias.stream().map(LogisticaOcorrencia::getOrdemEntregaId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> cargaIds = ocorrencias.stream().map(LogisticaOcorrencia::getCargaId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> motivoIds = ocorrencias.stream().map(LogisticaOcorrencia::getMotivoId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, LogisticaOrdemEntrega> ordensMap = ordemIds.isEmpty()
                ? Map.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordemIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega, o -> o, (a, b) -> a));
        Map<Long, LogisticaCarga> cargasMap = cargaIds.isEmpty()
                ? Map.of()
                : cargaRepository.findByIdLogisticaCargaInAndEmpresaIdAndFilialId(cargaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaCarga::getIdLogisticaCarga, c -> c, (a, b) -> a));
        Map<Long, LogisticaMotivoOcorrencia> motivosMap = motivoIds.isEmpty()
                ? Map.of()
                : motivoRepository.findByIdLogisticaMotivoOcorrenciaInAndEmpresaIdAndFilialId(motivoIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaMotivoOcorrencia::getIdLogisticaMotivoOcorrencia, m -> m, (a, b) -> a));
        Map<Long, Long> retornoByOcorrencia = retornoRepository
                .findByOcorrenciaIdInAndEmpresaIdAndFilialId(ocIds, empresaId, filialId)
                .stream()
                .filter(r -> r.getOcorrenciaId() != null)
                .collect(Collectors.toMap(
                        LogisticaRetornoMercadoria::getOcorrenciaId,
                        LogisticaRetornoMercadoria::getIdLogisticaRetornoMercadoria,
                        (a, b) -> a));

        Map<Long, OcorrenciaResponse> result = new LinkedHashMap<>();
        for (LogisticaOcorrencia oc : ocorrencias) {
            LogisticaOrdemEntrega oe = oc.getOrdemEntregaId() != null ? ordensMap.get(oc.getOrdemEntregaId()) : null;
            LogisticaCarga carga = oc.getCargaId() != null ? cargasMap.get(oc.getCargaId()) : null;
            LogisticaMotivoOcorrencia mot = oc.getMotivoId() != null ? motivosMap.get(oc.getMotivoId()) : null;
            result.put(oc.getIdLogisticaOcorrencia(), new OcorrenciaResponse(
                    oc.getIdLogisticaOcorrencia(),
                    oc.getEmpresaId(),
                    oc.getFilialId(),
                    oc.getOrdemEntregaId(),
                    oe != null ? oe.getNumeroOrdem() : null,
                    oc.getCargaId(),
                    carga != null ? carga.getNumeroRomaneio() : null,
                    oc.getVendaId(),
                    oc.getMotivoId(),
                    mot != null ? mot.getCodigo() : null,
                    mot != null ? mot.getDescricao() : null,
                    oc.getTipoCodigo(),
                    oc.getDescricao(),
                    oc.getEncaminhamento(),
                    oc.getStatus(),
                    oc.getEvidenciaId(),
                    oc.getResponsavelUsuarioId(),
                    oc.getOcorridoEm(),
                    oc.getResolvidoEm(),
                    oc.getResolucaoObservacao(),
                    deserializeItens(oc.getItensJson()),
                    retornoByOcorrencia.get(oc.getIdLogisticaOcorrencia()),
                    oc.getVersion(),
                    oc.getCriadoEm()));
        }
        return result;
    }

    private String serializeItens(List<OcorrenciaItemInput> itens) {
        if (itens == null || itens.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(itens);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Falha ao serializar itens da ocorrencia.", ex);
        }
    }

    private List<OcorrenciaItemInput> deserializeItens(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, ITENS_TYPE);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
