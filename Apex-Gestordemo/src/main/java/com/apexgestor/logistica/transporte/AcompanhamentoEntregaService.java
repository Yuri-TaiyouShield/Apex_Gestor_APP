package com.apexgestor.logistica.transporte;

import Service.PrivacyGuardService;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.config.ComercialTenantSupport.TenantScope;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotorista;
import com.apexgestor.logistica.cadastro.LogisticaMotoristaRepository;
import com.apexgestor.logistica.cadastro.LogisticaVeiculo;
import com.apexgestor.logistica.cadastro.LogisticaVeiculoRepository;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.LogisticaCargaParadaRepository;
import com.apexgestor.logistica.carga.LogisticaCargaRepository;
import com.apexgestor.logistica.carga.ParadaStatus;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.separacao.ConferenciaStatus;
import com.apexgestor.logistica.separacao.LogisticaConferencia;
import com.apexgestor.logistica.separacao.LogisticaConferenciaRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLote;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLoteRepository;
import com.apexgestor.logistica.transporte.TransporteDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AcompanhamentoEntregaService {

    private static final Set<CargaStatus> STATUS_CARGAS_MOTORISTA = EnumSet.of(
            CargaStatus.CARREGADA,
            CargaStatus.EM_TRANSITO,
            CargaStatus.EM_CONFERENCIA_RETORNO);

    private final LogisticaHistoricoEventoRepository historicoRepository;
    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository ordemItemRepository;
    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaCargaParadaRepository paradaRepository;
    private final LogisticaMotoristaRepository motoristaRepository;
    private final LogisticaVeiculoRepository veiculoRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaSeparacaoLoteRepository separacaoLoteRepository;
    private final LogisticaConferenciaRepository conferenciaRepository;
    private final LogisticaComprovanteEntregaRepository comprovanteRepository;
    private final LogisticaComprovanteItemRepository comprovanteItemRepository;
    private final LogisticaQuestionarioQualidadeRepository questionarioRepository;
    private final PrivacyGuardService privacyGuardService;
    private final ComercialTenantSupport tenantSupport;

    public AcompanhamentoEntregaService(
            LogisticaHistoricoEventoRepository historicoRepository,
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository ordemItemRepository,
            LogisticaCargaRepository cargaRepository,
            LogisticaCargaParadaRepository paradaRepository,
            LogisticaMotoristaRepository motoristaRepository,
            LogisticaVeiculoRepository veiculoRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaSeparacaoLoteRepository separacaoLoteRepository,
            LogisticaConferenciaRepository conferenciaRepository,
            LogisticaComprovanteEntregaRepository comprovanteRepository,
            LogisticaComprovanteItemRepository comprovanteItemRepository,
            LogisticaQuestionarioQualidadeRepository questionarioRepository,
            PrivacyGuardService privacyGuardService,
            ComercialTenantSupport tenantSupport) {
        this.historicoRepository = historicoRepository;
        this.ordemRepository = ordemRepository;
        this.ordemItemRepository = ordemItemRepository;
        this.cargaRepository = cargaRepository;
        this.paradaRepository = paradaRepository;
        this.motoristaRepository = motoristaRepository;
        this.veiculoRepository = veiculoRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.separacaoLoteRepository = separacaoLoteRepository;
        this.conferenciaRepository = conferenciaRepository;
        this.comprovanteRepository = comprovanteRepository;
        this.comprovanteItemRepository = comprovanteItemRepository;
        this.questionarioRepository = questionarioRepository;
        this.privacyGuardService = privacyGuardService;
        this.tenantSupport = tenantSupport;
    }

    @Transactional
    public LogisticaHistoricoEvento registrarEvento(
            Long empresaId,
            Long filialId,
            Long ordemEntregaId,
            Long cargaId,
            Long agendamentoId,
            Long vendaId,
            EtapaHistoricoLogistico etapa,
            String statusAnterior,
            String statusNovo,
            String descricao,
            Long atorUsuarioId,
            String atorNome,
            OrigemEventoLogistico origem,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal precisaoM,
            LocalDateTime capturedAtClient,
            String clientEventId,
            LocalDateTime ocorridoEm) {
        String normalizedClientEventId = trimToNull(clientEventId);
        if (normalizedClientEventId != null) {
            Optional<LogisticaHistoricoEvento> existing = historicoRepository
                    .findByEmpresaIdAndFilialIdAndClientEventIdAndEtapa(
                            empresaId, filialId, normalizedClientEventId, etapa);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        LogisticaHistoricoEvento ev = new LogisticaHistoricoEvento();
        ev.setEmpresaId(empresaId);
        ev.setFilialId(filialId);
        ev.setOrdemEntregaId(ordemEntregaId);
        ev.setCargaId(cargaId);
        ev.setAgendamentoId(agendamentoId);
        ev.setVendaId(vendaId);
        ev.setEtapa(etapa);
        ev.setStatusAnterior(truncate(statusAnterior, 40));
        ev.setStatusNovo(truncate(statusNovo, 40));
        ev.setDescricao(truncate(descricao, 500));
        ev.setAtorUsuarioId(atorUsuarioId);
        ev.setAtorNome(truncate(atorNome, 120));
        ev.setOrigem(origem != null ? origem : OrigemEventoLogistico.WEB);
        ev.setLatitude(latitude);
        ev.setLongitude(longitude);
        ev.setPrecisaoM(precisaoM);
        ev.setCapturedAtClient(capturedAtClient);
        ev.setClientEventId(truncate(normalizedClientEventId, 128));
        ev.setOcorridoEm(ocorridoEm != null ? ocorridoEm : LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        return historicoRepository.save(ev);
    }

    @Transactional(readOnly = true)
    public TimelineOrdemResponse obterTimelineOrdem(
            Long ordemId, Long empresaId, Long filialId, boolean podeVerPii) {
        LogisticaOrdemEntrega ordem = ordemRepository
                .findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(ordemId, empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ordem de entrega #" + ordemId + " nao encontrada."));

        List<LogisticaCargaParada> paradas = paradaRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialId(ordemId, empresaId, filialId);
        LogisticaCargaParada paradaAtual = paradas.stream()
                .max(Comparator.comparing(LogisticaCargaParada::getIdLogisticaCargaParada))
                .orElse(null);
        LogisticaCarga cargaAtual = paradaAtual == null
                ? null
                : cargaRepository.findByIdLogisticaCargaAndEmpresaIdAndFilialId(
                        paradaAtual.getCargaId(), empresaId, filialId).orElse(null);

        List<LogisticaHistoricoEvento> persistidos = historicoRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmAscIdLogisticaHistoricoEventoAsc(
                        ordemId, empresaId, filialId);

        List<HistoricoEventoResponse> eventos = montarEventosCronologicos(
                ordem, cargaAtual, persistidos, empresaId, filialId);

        List<LogisticaOrdemEntregaItem> ordemItens = ordemItemRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordemId, empresaId, filialId);
        Map<Long, LogisticaOrdemEntregaItem> itemPorId = ordemItens.stream()
                .collect(Collectors.toMap(LogisticaOrdemEntregaItem::getIdLogisticaOrdemEntregaItem, i -> i));

        List<LogisticaComprovanteEntrega> comprovantes = comprovanteRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByEntregueEmAscIdLogisticaComprovanteEntregaAsc(
                        ordemId, empresaId, filialId);
        List<Long> podIds = comprovantes.stream()
                .map(LogisticaComprovanteEntrega::getIdLogisticaComprovanteEntrega)
                .toList();
        Map<Long, List<LogisticaComprovanteItem>> itensPorPod = podIds.isEmpty()
                ? Map.of()
                : comprovanteItemRepository
                        .findByComprovanteIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaComprovanteItemAsc(
                                podIds, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaComprovanteItem::getComprovanteId));

        List<LogisticaQuestionarioQualidade> questionarios = questionarioRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByRespondidoEmDesc(ordemId, empresaId, filialId);
        Map<Long, QuestionarioQualidadeResponse> questPorPod = new HashMap<>();
        for (LogisticaQuestionarioQualidade q : questionarios) {
            if (q.getComprovanteId() != null) {
                questPorPod.putIfAbsent(q.getComprovanteId(), toQuestionarioResponse(q, podeVerPii));
            }
        }

        CargaStatus statusCarga = cargaAtual != null ? cargaAtual.getStatus() : null;
        boolean reqRetorno = statusCarga == CargaStatus.EM_CONFERENCIA_RETORNO;
        List<ComprovanteEntregaResponse> podResponses = comprovantes.stream()
                .map(pod -> toComprovanteResponse(
                        pod,
                        itensPorPod.getOrDefault(pod.getIdLogisticaComprovanteEntrega(), List.of()),
                        itemPorId,
                        ordem.getStatus(),
                        statusCarga,
                        reqRetorno,
                        questPorPod.get(pod.getIdLogisticaComprovanteEntrega()),
                        podeVerPii))
                .toList();

        List<QuestionarioQualidadeResponse> questResponses = questionarios.stream()
                .map(q -> toQuestionarioResponse(q, podeVerPii))
                .toList();

        String clienteNome = podeVerPii ? ordem.getClienteNome() : maskNameOrNull(ordem.getClienteNome());
        String destNome = podeVerPii ? ordem.getDestinatarioNome() : maskNameOrNull(ordem.getDestinatarioNome());
        String destTel = podeVerPii ? ordem.getDestinatarioTelefone() : maskPhoneOrNull(ordem.getDestinatarioTelefone());

        return new TimelineOrdemResponse(
                ordem.getIdLogisticaOrdemEntrega(),
                ordem.getNumeroOrdem(),
                ordem.getStatus(),
                clienteNome,
                destNome,
                destTel,
                ordem.getEnderecoEntregaResumo(),
                ordem.getDataProgramada(),
                cargaAtual != null ? cargaAtual.getIdLogisticaCarga() : null,
                cargaAtual != null ? cargaAtual.getNumeroRomaneio() : null,
                eventos,
                podResponses,
                questResponses);
    }

    @Transactional(readOnly = true)
    public List<MotoristaCargaResponse> listarMinhasCargas(
            Long empresaId, Long filialId, Long userId, boolean isGestor) {
        List<LogisticaCarga> cargas;
        if (isGestor) {
            Specification<LogisticaCarga> spec = TenantSpecificationUtils.combine(
                    TenantSpecificationUtils.byTenant(empresaId, filialId),
                    (root, query, cb) -> root.get("status").in(STATUS_CARGAS_MOTORISTA));
            cargas = cargaRepository.findAll(
                    spec, Sort.by(Sort.Order.asc("dataProgramada"), Sort.Order.asc("idLogisticaCarga")));
        } else {
            if (userId == null) {
                return List.of();
            }
            Specification<LogisticaMotorista> motSpec = TenantSpecificationUtils.combine(
                    TenantSpecificationUtils.byTenant(empresaId, filialId),
                    (root, query, cb) -> cb.equal(root.get("usuarioId"), userId),
                    (root, query, cb) -> cb.isTrue(root.get("ativo")));
            List<Long> motoristaIds = motoristaRepository.findAll(motSpec).stream()
                    .map(LogisticaMotorista::getIdLogisticaMotorista)
                    .toList();
            if (motoristaIds.isEmpty()) {
                return List.of();
            }
            Specification<LogisticaCarga> cargaSpec = TenantSpecificationUtils.combine(
                    TenantSpecificationUtils.byTenant(empresaId, filialId),
                    (root, query, cb) -> root.get("status").in(STATUS_CARGAS_MOTORISTA),
                    (root, query, cb) -> root.get("motoristaId").in(motoristaIds));
            cargas = cargaRepository.findAll(
                    cargaSpec, Sort.by(Sort.Order.asc("dataProgramada"), Sort.Order.asc("idLogisticaCarga")));
        }

        if (cargas.isEmpty()) {
            return List.of();
        }

        List<Long> cargaIds = cargas.stream().map(LogisticaCarga::getIdLogisticaCarga).toList();
        List<LogisticaCargaParada> todasParadas = paradaRepository
                .findByCargaIdInAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaIds, empresaId, filialId);
        Map<Long, List<LogisticaCargaParada>> paradasPorCarga = todasParadas.stream()
                .collect(Collectors.groupingBy(LogisticaCargaParada::getCargaId));

        Set<Long> ordemIds = todasParadas.stream()
                .map(LogisticaCargaParada::getOrdemEntregaId)
                .collect(Collectors.toSet());
        Map<Long, LogisticaOrdemEntrega> ordensPorId = ordemIds.isEmpty()
                ? Map.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordemIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega, o -> o));
        Map<Long, List<LogisticaOrdemEntregaItem>> itensPorOrdem = ordemIds.isEmpty()
                ? Map.of()
                : ordemItemRepository
                        .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                                ordemIds, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaOrdemEntregaItem::getOrdemEntregaId));

        Set<Long> veiculoIds = cargas.stream()
                .map(LogisticaCarga::getVeiculoId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, LogisticaVeiculo> veiculosPorId = veiculoIds.isEmpty()
                ? Map.of()
                : veiculoRepository.findAll(TenantSpecificationUtils.combine(
                        TenantSpecificationUtils.byTenant(empresaId, filialId),
                        (root, query, cb) -> root.get("idLogisticaVeiculo").in(veiculoIds)))
                        .stream().collect(Collectors.toMap(LogisticaVeiculo::getIdLogisticaVeiculo, v -> v));

        Set<Long> motoristaIdsCarga = cargas.stream()
                .map(LogisticaCarga::getMotoristaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, LogisticaMotorista> motoristasPorId = motoristaIdsCarga.isEmpty()
                ? Map.of()
                : motoristaRepository.findAll(TenantSpecificationUtils.combine(
                        TenantSpecificationUtils.byTenant(empresaId, filialId),
                        (root, query, cb) -> root.get("idLogisticaMotorista").in(motoristaIdsCarga)))
                        .stream().collect(Collectors.toMap(LogisticaMotorista::getIdLogisticaMotorista, m -> m));

        Map<Long, List<LogisticaComprovanteEntrega>> podsPorCarga = comprovanteRepository
                .findByCargaIdInAndEmpresaIdAndFilialIdOrderByEntregueEmAsc(cargaIds, empresaId, filialId)
                .stream()
                .filter(p -> p.getCargaId() != null)
                .collect(Collectors.groupingBy(LogisticaComprovanteEntrega::getCargaId));

        List<MotoristaCargaResponse> responses = new ArrayList<>(cargas.size());
        for (LogisticaCarga c : cargas) {
            List<LogisticaCargaParada> paradas = paradasPorCarga.getOrDefault(c.getIdLogisticaCarga(), List.of());
            Map<Long, List<LogisticaComprovanteEntrega>> podsPorOrdem = podsPorCarga
                    .getOrDefault(c.getIdLogisticaCarga(), List.of())
                    .stream().collect(Collectors.groupingBy(LogisticaComprovanteEntrega::getOrdemEntregaId));

            int concluidas = 0;
            List<MotoristaParadaResponse> paradaDtos = new ArrayList<>(paradas.size());
            for (LogisticaCargaParada p : paradas) {
                LogisticaOrdemEntrega oe = ordensPorId.get(p.getOrdemEntregaId());
                if (p.getStatusParada() == ParadaStatus.ENTREGUE
                        || p.getStatusParada() == ParadaStatus.PARCIAL
                        || p.getStatusParada() == ParadaStatus.NAO_REALIZADA
                        || p.getStatusParada() == ParadaStatus.CANCELADA) {
                    concluidas++;
                }
                List<LogisticaComprovanteEntrega> podsOrdem = podsPorOrdem.getOrDefault(p.getOrdemEntregaId(), List.of());
                TipoEntregaPod ultimoTipo = podsOrdem.isEmpty()
                        ? null
                        : podsOrdem.get(podsOrdem.size() - 1).getTipoEntrega();

                List<MotoristaItemResumo> itensResumo = itensPorOrdem
                        .getOrDefault(p.getOrdemEntregaId(), List.of())
                        .stream()
                        .map(it -> {
                            BigDecimal saldo = nvl(it.getQuantidadeProgramada())
                                    .subtract(nvl(it.getQuantidadeEntregue()))
                                    .subtract(nvl(it.getQuantidadeRetornada()))
                                    .max(BigDecimal.ZERO)
                                    .setScale(4, RoundingMode.HALF_UP);
                            return new MotoristaItemResumo(
                                    it.getIdLogisticaOrdemEntregaItem(),
                                    it.getProdutoId(),
                                    it.getDescricaoProduto(),
                                    it.getCodigoBarras(),
                                    it.getUnidadeMedida(),
                                    nvl(it.getQuantidadeProgramada()),
                                    nvl(it.getQuantidadeCarregada()),
                                    nvl(it.getQuantidadeEntregue()),
                                    nvl(it.getQuantidadeRetornada()),
                                    saldo,
                                    it.isFragil());
                        })
                        .toList();

                paradaDtos.add(new MotoristaParadaResponse(
                        p.getIdLogisticaCargaParada(),
                        p.getOrdemEntregaId(),
                        oe != null ? oe.getNumeroOrdem() : null,
                        p.getSequenciaEntregaFifo(),
                        p.getOrdemCarregamentoLifo(),
                        p.getStatusParada(),
                        oe != null ? oe.getStatus() : null,
                        p.getClienteId(),
                        oe != null ? oe.getClienteNome() : null,
                        oe != null ? oe.getDestinatarioNome() : null,
                        oe != null ? oe.getDestinatarioTelefone() : null,
                        p.getEnderecoResumo() != null ? p.getEnderecoResumo() : (oe != null ? oe.getEnderecoEntregaResumo() : null),
                        oe != null ? oe.getEnderecoReferencia() : null,
                        oe != null ? oe.getEnderecoInstrucoesAcesso() : null,
                        oe != null ? oe.getObservacaoMotorista() : null,
                        p.getHorarioPrevisto(),
                        p.getChegadaEm(),
                        p.getConcluidaEm(),
                        oe != null ? oe.getQuantidadeVolumes() : 0,
                        oe != null ? nvl(oe.getPesoTotalKg()) : BigDecimal.ZERO,
                        itensResumo,
                        !podsOrdem.isEmpty(),
                        ultimoTipo));
            }

            LogisticaVeiculo veiculo = c.getVeiculoId() != null ? veiculosPorId.get(c.getVeiculoId()) : null;
            LogisticaMotorista mot = c.getMotoristaId() != null ? motoristasPorId.get(c.getMotoristaId()) : null;
            int total = paradas.size();
            int pendentes = Math.max(0, total - concluidas);
            boolean reqRetorno = c.getStatus() == CargaStatus.EM_CONFERENCIA_RETORNO;

            responses.add(new MotoristaCargaResponse(
                    c.getIdLogisticaCarga(),
                    c.getNumeroRomaneio(),
                    c.getCodigoManifesto(),
                    c.getStatus(),
                    c.getDataProgramada(),
                    c.getHorarioPrevistoSaida(),
                    c.getSaidaEm(),
                    c.getVeiculoId(),
                    veiculo != null ? veiculo.getPlaca() : null,
                    veiculo != null ? veiculo.getModelo() : null,
                    c.getMotoristaId(),
                    mot != null ? mot.getNome() : null,
                    total,
                    concluidas,
                    pendentes,
                    reqRetorno,
                    paradaDtos));
        }
        return responses;
    }

    @Transactional
    public ChegadaResponse registrarChegada(
            Long ordemId,
            RegistrarChegadaRequest request,
            TenantScope scope,
            boolean isGestor,
            HttpServletRequest httpRequest) {
        Long empresaId = scope.empresaId();
        Long filialId = scope.filialId();

        String dedupKey = resolveDedupKey(
                request != null ? request.clientEventId() : null,
                request != null ? request.idempotencyKey() : null);

        LogisticaCargaParada paradaPreview = findParadaPrincipal(ordemId, empresaId, filialId);
        Long cargaIdPreview = paradaPreview != null ? paradaPreview.getCargaId() : null;
        validarAcessoMotoristaCarga(cargaIdPreview, empresaId, filialId, scope.userId(), isGestor);

        if (dedupKey != null) {
            Optional<LogisticaHistoricoEvento> existingEv = historicoRepository
                    .findByEmpresaIdAndFilialIdAndClientEventIdAndEtapa(
                            empresaId, filialId, dedupKey, EtapaHistoricoLogistico.CHEGADA_DESTINO);
            if (existingEv.isPresent()) {
                LogisticaHistoricoEvento ev = existingEv.get();
                if (!Objects.equals(ev.getOrdemEntregaId(), ordemId)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Idempotency-Key / clientEventId de chegada ja utilizada em outra ordem de entrega.");
                }
                LogisticaOrdemEntrega ordemAtual = ordemRepository
                        .findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(ordemId, empresaId, filialId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Ordem de entrega #" + ordemId + " nao encontrada."));
                LogisticaCargaParada paradaAtual = findParadaPrincipal(ordemId, empresaId, filialId);
                return new ChegadaResponse(
                        ordemAtual.getIdLogisticaOrdemEntrega(),
                        ordemAtual.getNumeroOrdem(),
                        ev.getCargaId(),
                        ordemAtual.getStatus(),
                        paradaAtual != null ? paradaAtual.getStatusParada() : ParadaStatus.CHEGADA,
                        ev.getOcorridoEm(),
                        ev.getIdLogisticaHistoricoEvento(),
                        true);
            }
        }

        // Lock global em ordem canonica: Carga -> OrdemEntrega
        LogisticaCargaParada parada = findParadaPrincipal(ordemId, empresaId, filialId);
        Long cargaId = parada != null ? parada.getCargaId() : null;
        if (cargaId != null) {
            cargaRepository.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(cargaId, empresaId, filialId);
        }

        LogisticaOrdemEntrega ordem = ordemRepository
                .findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(ordemId, empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ordem de entrega #" + ordemId + " nao encontrada."));

        // Re-check pos-lock para eliminar race de idempotencia concorrente
        if (dedupKey != null) {
            Optional<LogisticaHistoricoEvento> postLockEv = historicoRepository
                    .findByEmpresaIdAndFilialIdAndClientEventIdAndEtapa(
                            empresaId, filialId, dedupKey, EtapaHistoricoLogistico.CHEGADA_DESTINO);
            if (postLockEv.isPresent()) {
                LogisticaHistoricoEvento ev = postLockEv.get();
                if (!Objects.equals(ev.getOrdemEntregaId(), ordemId)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Idempotency-Key / clientEventId de chegada ja utilizada em outra ordem de entrega.");
                }
                return new ChegadaResponse(
                        ordem.getIdLogisticaOrdemEntrega(),
                        ordem.getNumeroOrdem(),
                        ev.getCargaId(),
                        ordem.getStatus(),
                        parada != null ? parada.getStatusParada() : ParadaStatus.CHEGADA,
                        ev.getOcorridoEm(),
                        ev.getIdLogisticaHistoricoEvento(),
                        true);
            }
        }

        validarAcessoMotoristaCarga(cargaId, empresaId, filialId, scope.userId(), isGestor);

        if (ordem.getStatus() != OrdemEntregaStatus.EM_TRANSPORTE) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Chegada no destino exige ordem em status EM_TRANSPORTE (atual: " + ordem.getStatus() + ").");
        }

        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        OrdemEntregaStatus statusAnterior = ordem.getStatus();
        ordem.setStatus(OrdemEntregaStatus.CHEGADA_DESTINO);
        ordemRepository.save(ordem);

        ParadaStatus statusParadaNovo = ParadaStatus.CHEGADA;
        if (parada != null) {
            parada.setStatusParada(ParadaStatus.CHEGADA);
            if (parada.getChegadaEm() == null) {
                parada.setChegadaEm(agora);
            }
            paradaRepository.save(parada);
            statusParadaNovo = parada.getStatusParada();
        }

        OrigemEventoLogistico origem = request != null && request.origem() != null
                ? request.origem()
                : OrigemEventoLogistico.MOBILE_MOTORISTA;
        String descricao = request != null && trimToNull(request.observacao()) != null
                ? request.observacao().trim()
                : "Chegada registrada no destino da ordem " + ordem.getNumeroOrdem();

        LogisticaHistoricoEvento evento = registrarEvento(
                empresaId,
                filialId,
                ordemId,
                cargaId,
                ordem.getAgendamentoId(),
                ordem.getVendaId(),
                EtapaHistoricoLogistico.CHEGADA_DESTINO,
                statusAnterior.name(),
                OrdemEntregaStatus.CHEGADA_DESTINO.name(),
                descricao,
                scope.userId(),
                scope.userLogin(),
                origem,
                request != null ? request.latitude() : null,
                request != null ? request.longitude() : null,
                request != null ? request.precisaoM() : null,
                request != null ? request.capturedAtClient() : null,
                dedupKey,
                agora);

        tenantSupport.audit(
                "REGISTRAR_CHEGADA_DESTINO",
                "LogisticaOrdemEntrega",
                ordemId,
                "status=" + statusAnterior.name(),
                "status=CHEGADA_DESTINO,cargaId=" + cargaId + ",chegadaEm=" + agora,
                httpRequest,
                descricao);

        return new ChegadaResponse(
                ordem.getIdLogisticaOrdemEntrega(),
                ordem.getNumeroOrdem(),
                cargaId,
                ordem.getStatus(),
                statusParadaNovo,
                agora,
                evento.getIdLogisticaHistoricoEvento(),
                false);
    }

    public void validarAcessoMotoristaCarga(
            Long cargaId, Long empresaId, Long filialId, Long userId, boolean isGestor) {
        if (isGestor || cargaId == null) {
            return;
        }
        LogisticaCarga carga = cargaRepository
                .findByIdLogisticaCargaAndEmpresaIdAndFilialId(cargaId, empresaId, filialId)
                .orElse(null);
        if (carga == null || carga.getMotoristaId() == null) {
            return;
        }
        motoristaRepository
                .findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(carga.getMotoristaId(), empresaId, filialId)
                .ifPresent(mot -> {
                    if (mot.getUsuarioId() != null && !Objects.equals(mot.getUsuarioId(), userId)) {
                        throw new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "Esta carga esta atribuida a outro motorista.");
                    }
                });
    }

    public LogisticaCargaParada findParadaPrincipal(Long ordemId, Long empresaId, Long filialId) {
        return paradaRepository.findByOrdemEntregaIdAndEmpresaIdAndFilialId(ordemId, empresaId, filialId)
                .stream()
                .max(Comparator.comparing(LogisticaCargaParada::getIdLogisticaCargaParada))
                .orElse(null);
    }

    private List<HistoricoEventoResponse> montarEventosCronologicos(
            LogisticaOrdemEntrega ordem,
            LogisticaCarga carga,
            List<LogisticaHistoricoEvento> persistidos,
            Long empresaId,
            Long filialId) {
        Set<EtapaHistoricoLogistico> etapasJaRegistradas = new HashSet<>();
        List<HistoricoEventoResponse> lista = new ArrayList<>();
        for (LogisticaHistoricoEvento ev : persistidos) {
            etapasJaRegistradas.add(ev.getEtapa());
            lista.add(toEventoResponse(ev));
        }

        // Enriquece a linha do tempo com marcos reais anteriores da ordem/agendamento/separacao/carga
        if (ordem.getAgendamentoId() != null && !etapasJaRegistradas.contains(EtapaHistoricoLogistico.ENTREGA_AGENDADA)) {
            agendamentoRepository.findByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(
                    ordem.getAgendamentoId(), empresaId, filialId).ifPresent(ag -> {
                        if (ag.getCriadoEm() != null) {
                            lista.add(syntheticEvent(
                                    ordem, carga != null ? carga.getIdLogisticaCarga() : null,
                                    EtapaHistoricoLogistico.ENTREGA_AGENDADA,
                                    null, ag.getStatus().name(),
                                    "Agendamento " + ag.getCodigoAgendamento() + " registrado",
                                    ag.getCriadoPor(), ag.getCriadoEm()));
                        }
                    });
        }

        if (ordem.getSeparacaoLoteId() != null) {
            separacaoLoteRepository.findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(
                    ordem.getSeparacaoLoteId(), empresaId, filialId).ifPresent(lote -> {
                        if (lote.getIniciadoEm() != null
                                && !etapasJaRegistradas.contains(EtapaHistoricoLogistico.EM_SEPARACAO)) {
                            lista.add(syntheticEvent(
                                    ordem, carga != null ? carga.getIdLogisticaCarga() : null,
                                    EtapaHistoricoLogistico.EM_SEPARACAO,
                                    null, "EM_SEPARACAO",
                                    "Separacao iniciada no lote " + lote.getCodigoLote(),
                                    lote.getCriadoPor(), lote.getIniciadoEm()));
                        }
                        if (lote.getConcluidoEm() != null
                                && !etapasJaRegistradas.contains(EtapaHistoricoLogistico.SEPARACAO_CONCLUIDA)) {
                            lista.add(syntheticEvent(
                                    ordem, carga != null ? carga.getIdLogisticaCarga() : null,
                                    EtapaHistoricoLogistico.SEPARACAO_CONCLUIDA,
                                    "EM_SEPARACAO", lote.getStatus().name(),
                                    "Separacao concluida no lote " + lote.getCodigoLote(),
                                    lote.getCriadoPor(), lote.getConcluidoEm()));
                        }
                    });

            if (!etapasJaRegistradas.contains(EtapaHistoricoLogistico.CONFERENCIA_CONCLUIDA)) {
                conferenciaRepository.findByLoteIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
                        ordem.getSeparacaoLoteId(), empresaId, filialId).stream()
                        .filter(c -> c.getStatus() == ConferenciaStatus.CONCLUIDA && c.getConcluidoEm() != null)
                        .findFirst()
                        .ifPresent(conf -> lista.add(syntheticEvent(
                                ordem, carga != null ? carga.getIdLogisticaCarga() : null,
                                EtapaHistoricoLogistico.CONFERENCIA_CONCLUIDA,
                                null, ConferenciaStatus.CONCLUIDA.name(),
                                "Conferencia de expedicao concluida",
                                null, conf.getConcluidoEm())));
            }
        }

        if (ordem.getEmitidaEm() != null && !etapasJaRegistradas.contains(EtapaHistoricoLogistico.ORDEM_EMITIDA)) {
            lista.add(syntheticEvent(
                    ordem, carga != null ? carga.getIdLogisticaCarga() : null,
                    EtapaHistoricoLogistico.ORDEM_EMITIDA,
                    null, "ORDEM_EMITIDA",
                    "Ordem de entrega " + ordem.getNumeroOrdem() + " emitida",
                    ordem.getEmitidaPor(), ordem.getEmitidaEm()));
        }

        if (carga != null && carga.getSaidaEm() != null
                && !etapasJaRegistradas.contains(EtapaHistoricoLogistico.EM_TRANSPORTE)) {
            lista.add(syntheticEvent(
                    ordem, carga.getIdLogisticaCarga(),
                    EtapaHistoricoLogistico.EM_TRANSPORTE,
                    "CARREGADA", "EM_TRANSPORTE",
                    "Saida da carga " + carga.getNumeroRomaneio() + " autorizada para transporte",
                    carga.getCriadoPor(), carga.getSaidaEm()));
        }

        lista.sort(Comparator.comparing(HistoricoEventoResponse::ocorridoEm, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(e -> e.etapa().ordinal())
                .thenComparing(HistoricoEventoResponse::id, Comparator.nullsFirst(Comparator.naturalOrder())));
        return lista;
    }

    private HistoricoEventoResponse syntheticEvent(
            LogisticaOrdemEntrega ordem,
            Long cargaId,
            EtapaHistoricoLogistico etapa,
            String statusAnterior,
            String statusNovo,
            String descricao,
            String atorNome,
            LocalDateTime ocorridoEm) {
        return new HistoricoEventoResponse(
                null,
                ordem.getIdLogisticaOrdemEntrega(),
                cargaId,
                ordem.getAgendamentoId(),
                ordem.getVendaId(),
                etapa,
                statusAnterior,
                statusNovo,
                descricao,
                null,
                atorNome,
                OrigemEventoLogistico.SISTEMA,
                null,
                null,
                null,
                null,
                null,
                ocorridoEm);
    }

    public HistoricoEventoResponse toEventoResponse(LogisticaHistoricoEvento ev) {
        return new HistoricoEventoResponse(
                ev.getIdLogisticaHistoricoEvento(),
                ev.getOrdemEntregaId(),
                ev.getCargaId(),
                ev.getAgendamentoId(),
                ev.getVendaId(),
                ev.getEtapa(),
                ev.getStatusAnterior(),
                ev.getStatusNovo(),
                ev.getDescricao(),
                ev.getAtorUsuarioId(),
                ev.getAtorNome(),
                ev.getOrigem(),
                ev.getLatitude(),
                ev.getLongitude(),
                ev.getPrecisaoM(),
                ev.getCapturedAtClient(),
                ev.getClientEventId(),
                ev.getOcorridoEm());
    }

    public ComprovanteEntregaResponse toComprovanteResponse(
            LogisticaComprovanteEntrega pod,
            List<LogisticaComprovanteItem> podItens,
            Map<Long, LogisticaOrdemEntregaItem> ordemItensById,
            OrdemEntregaStatus statusOrdem,
            CargaStatus statusCarga,
            boolean requerConferenciaRetorno,
            QuestionarioQualidadeResponse questionario,
            boolean podeVerPii) {
        boolean anonimizado = pod.getAnonimizadoEm() != null;
        String recebedorNome = (podeVerPii || anonimizado)
                ? pod.getRecebedorNome()
                : maskNameOrNull(pod.getRecebedorNome());
        String recebedorDoc = (podeVerPii || anonimizado)
                ? pod.getRecebedorDocumento()
                : maskDocOrNull(pod.getRecebedorDocumento());

        List<ComprovanteItemResponse> itemDtos = podItens.stream()
                .map(it -> {
                    LogisticaOrdemEntregaItem oeItem = ordemItensById.get(it.getOrdemEntregaItemId());
                    return new ComprovanteItemResponse(
                            it.getIdLogisticaComprovanteItem(),
                            it.getOrdemEntregaItemId(),
                            it.getProdutoId(),
                            oeItem != null ? oeItem.getDescricaoProduto() : null,
                            nvl(it.getQuantidadeProgramada()),
                            nvl(it.getQuantidadeEntregue()),
                            nvl(it.getQuantidadeNaoEntregue()),
                            it.getMotivoNaoEntrega());
                })
                .toList();

        return new ComprovanteEntregaResponse(
                pod.getIdLogisticaComprovanteEntrega(),
                pod.getOrdemEntregaId(),
                pod.getCargaId(),
                pod.getTipoEntrega(),
                recebedorNome,
                recebedorDoc,
                pod.getEntregueEm(),
                pod.getObservacoes(),
                pod.getAssinaturaEvidenciaId(),
                pod.getFotoEvidenciaId(),
                pod.getLatitude(),
                pod.getLongitude(),
                pod.getPrecisaoM(),
                pod.getCapturedAtClient(),
                pod.getClientEventId(),
                pod.getRegistradoPorUsuarioId(),
                pod.getAnonimizadoEm(),
                statusOrdem,
                statusCarga,
                requerConferenciaRetorno,
                itemDtos,
                questionario);
    }

    public QuestionarioQualidadeResponse toQuestionarioResponse(
            LogisticaQuestionarioQualidade q, boolean podeVerPii) {
        String respPor = podeVerPii ? q.getRespondidoPor() : maskNameOrNull(q.getRespondidoPor());
        return new QuestionarioQualidadeResponse(
                q.getIdLogisticaQuestionarioQualidade(),
                q.getOrdemEntregaId(),
                q.getComprovanteId(),
                q.getNotaGeral(),
                q.isPontualidadeOk(),
                q.isIntegridadeOk(),
                q.isAtendimentoOk(),
                q.getComentario(),
                respPor,
                q.getRespondidoEm());
    }

    private String maskNameOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return privacyGuardService.maskIdentifier(value);
    }

    private String maskDocOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return privacyGuardService.maskDocument(value);
    }

    private String maskPhoneOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return privacyGuardService.maskPhone(value);
    }

    private static String resolveDedupKey(String clientEventId, String idempotencyKey) {
        String c = trimToNull(clientEventId);
        return c != null ? c : trimToNull(idempotencyKey);
    }

    private static BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
