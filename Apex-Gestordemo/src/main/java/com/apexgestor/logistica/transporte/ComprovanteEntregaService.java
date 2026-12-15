package com.apexgestor.logistica.transporte;

import Model.Cliente;
import Model.ModalidadeEntrega;
import Repository.ClienteRepository;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.config.ComercialTenantSupport.TenantScope;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.LogisticaCargaParadaRepository;
import com.apexgestor.logistica.carga.LogisticaCargaRepository;
import com.apexgestor.logistica.carga.ParadaStatus;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.custodia.CustodiaStatus;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimento;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimentoRepository;
import com.apexgestor.logistica.custodia.TipoMovimentoCustodia;
import com.apexgestor.logistica.integracao.LogisticsNotificationOutboxService;
import com.apexgestor.logistica.integracao.NotificacaoLogisticaEventoTipo;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.EnfileirarNotificacaoCommand;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.ports.BinaryStoragePort;
import com.apexgestor.logistica.ports.BinaryStoragePort.StoredBinary;
import com.apexgestor.logistica.transporte.TransporteDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ComprovanteEntregaService {

    private static final Set<OrdemEntregaStatus> STATUS_ORDEM_ELEGIVEIS_POD = EnumSet.of(
            OrdemEntregaStatus.EM_TRANSPORTE,
            OrdemEntregaStatus.CHEGADA_DESTINO,
            OrdemEntregaStatus.PARCIALMENTE_ENTREGUE);

    public record EvidenciaDownload(LogisticaEvidenciaArquivo metadata, byte[] bytes) {
    }

    private final LogisticaComprovanteEntregaRepository comprovanteRepository;
    private final LogisticaComprovanteItemRepository comprovanteItemRepository;
    private final LogisticaEvidenciaArquivoRepository evidenciaRepository;
    private final LogisticaQuestionarioQualidadeRepository questionarioRepository;
    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository ordemItemRepository;
    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaCargaParadaRepository paradaRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaCustodiaMovimentoRepository custodiaRepository;
    private final ClienteRepository clienteRepository;
    private final BinaryStoragePort binaryStoragePort;
    private final AcompanhamentoEntregaService acompanhamentoService;
    private final LogisticsNotificationOutboxService notificationOutboxService;
    private final ComercialTenantSupport tenantSupport;

    @Value("${apex.logistica.lgpd.evidencia-retention-days:1825}")
    private long defaultEvidenciaRetentionDays = 1825L;

    public ComprovanteEntregaService(
            LogisticaComprovanteEntregaRepository comprovanteRepository,
            LogisticaComprovanteItemRepository comprovanteItemRepository,
            LogisticaEvidenciaArquivoRepository evidenciaRepository,
            LogisticaQuestionarioQualidadeRepository questionarioRepository,
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository ordemItemRepository,
            LogisticaCargaRepository cargaRepository,
            LogisticaCargaParadaRepository paradaRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaCustodiaMovimentoRepository custodiaRepository,
            ClienteRepository clienteRepository,
            BinaryStoragePort binaryStoragePort,
            AcompanhamentoEntregaService acompanhamentoService,
            LogisticsNotificationOutboxService notificationOutboxService,
            ComercialTenantSupport tenantSupport) {
        this.comprovanteRepository = comprovanteRepository;
        this.comprovanteItemRepository = comprovanteItemRepository;
        this.evidenciaRepository = evidenciaRepository;
        this.questionarioRepository = questionarioRepository;
        this.ordemRepository = ordemRepository;
        this.ordemItemRepository = ordemItemRepository;
        this.cargaRepository = cargaRepository;
        this.paradaRepository = paradaRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.custodiaRepository = custodiaRepository;
        this.clienteRepository = clienteRepository;
        this.binaryStoragePort = binaryStoragePort;
        this.acompanhamentoService = acompanhamentoService;
        this.notificationOutboxService = notificationOutboxService;
        this.tenantSupport = tenantSupport;
    }

    @Transactional
    public EvidenciaArquivoResponse uploadEvidenciaMultipart(
            TipoEvidenciaArquivo tipoEvidencia,
            String referenciaTipo,
            Long referenciaId,
            Integer retencaoDias,
            MultipartFile file,
            TenantScope scope,
            HttpServletRequest httpRequest) {
        if (tipoEvidencia == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tipoEvidencia e obrigatorio.");
        }
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Arquivo obrigatorio.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falha ao ler bytes do arquivo enviado.");
        }
        return persistirEvidencia(
                tipoEvidencia,
                referenciaTipo,
                referenciaId,
                file.getOriginalFilename(),
                file.getContentType(),
                bytes,
                retencaoDias,
                scope,
                httpRequest);
    }

    @Transactional
    public EvidenciaArquivoResponse uploadEvidenciaBase64(
            UploadEvidenciaBase64Request request,
            TenantScope scope,
            HttpServletRequest httpRequest) {
        if (request == null || request.tipoEvidencia() == null || request.conteudoBase64() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payload de evidencia base64 invalido.");
        }
        String raw = request.conteudoBase64().trim();
        String declaredMime = request.mimeType();
        if (raw.startsWith("data:") && raw.contains(",")) {
            int comma = raw.indexOf(',');
            String header = raw.substring(5, comma);
            if ((declaredMime == null || declaredMime.isBlank()) && header.contains(";")) {
                declaredMime = header.substring(0, header.indexOf(';'));
            }
            raw = raw.substring(comma + 1);
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(raw.replaceAll("\\s+", ""));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Conteudo base64 malformado.");
        }
        return persistirEvidencia(
                request.tipoEvidencia(),
                request.referenciaTipo(),
                request.referenciaId(),
                request.nomeOriginal(),
                declaredMime,
                bytes,
                request.retencaoDias(),
                scope,
                httpRequest);
    }

    @Transactional(readOnly = true)
    public EvidenciaDownload carregarConteudoEvidencia(Long evidenciaId, Long empresaId, Long filialId) {
        LogisticaEvidenciaArquivo ev = evidenciaRepository
                .findByIdLogisticaEvidenciaArquivoAndEmpresaIdAndFilialId(evidenciaId, empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Evidencia #" + evidenciaId + " nao encontrada."));
        if (ev.getExpurgadoEm() != null) {
            throw new ResponseStatusException(
                    HttpStatus.GONE, "Arquivo de evidencia ja foi expurgado conforme politica de retencao LGPD.");
        }
        byte[] bytes = binaryStoragePort.load(empresaId, filialId, ev.getStorageKey());
        return new EvidenciaDownload(ev, bytes);
    }

    @Transactional
    public ComprovanteEntregaResponse registrarPod(
            Long ordemId,
            RegistrarPodRequest request,
            TenantScope scope,
            boolean isGestor,
            boolean podeVerPii,
            HttpServletRequest httpRequest) {
        Long empresaId = scope.empresaId();
        Long filialId = scope.filialId();

        String idempKey = trimToNull(request.idempotencyKey());
        String clientEventId = trimToNull(request.clientEventId());

        LogisticaCargaParada paradaPreview = acompanhamentoService.findParadaPrincipal(ordemId, empresaId, filialId);
        Long cargaIdPreview = paradaPreview != null ? paradaPreview.getCargaId() : null;
        acompanhamentoService.validarAcessoMotoristaCarga(cargaIdPreview, empresaId, filialId, scope.userId(), isGestor);

        // 1. Replay idempotente por Idempotency-Key ou clientEventId
        Optional<LogisticaComprovanteEntrega> replay = Optional.empty();
        if (idempKey != null) {
            replay = comprovanteRepository.findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (replay.isPresent()
                    && (!Objects.equals(replay.get().getOrdemEntregaId(), ordemId)
                            || !Objects.equals(replay.get().getFilialId(), filialId))) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Idempotency-Key de POD ja utilizada em outra ordem/filial.");
            }
        }
        if (replay.isEmpty() && clientEventId != null) {
            replay = comprovanteRepository.findByClientEventIdAndEmpresaIdAndFilialId(
                    clientEventId, empresaId, filialId);
            if (replay.isPresent() && !Objects.equals(replay.get().getOrdemEntregaId(), ordemId)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "clientEventId de POD ja utilizado em outra ordem de entrega.");
            }
        }
        if (replay.isPresent()) {
            return montarResponsePorComprovante(replay.get(), empresaId, filialId, podeVerPii);
        }

        // 2. Descoberta previa de chaves e lock na ordem global canonica: Agendamento asc -> Carga -> Ordem
        LogisticaOrdemEntrega ordemPreview = ordemRepository
                .findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(ordemId, empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ordem de entrega #" + ordemId + " nao encontrada."));

        List<LogisticaOrdemEntregaItem> itensPreview = ordemItemRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordemId, empresaId, filialId);

        java.util.TreeSet<Long> agendamentoIdsOrdenados = new java.util.TreeSet<>();
        if (ordemPreview.getAgendamentoId() != null) {
            agendamentoIdsOrdenados.add(ordemPreview.getAgendamentoId());
        }
        for (LogisticaOrdemEntregaItem it : itensPreview) {
            if (it.getAgendamentoId() != null) {
                agendamentoIdsOrdenados.add(it.getAgendamentoId());
            }
        }
        for (Long agId : agendamentoIdsOrdenados) {
            agendamentoRepository.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId);
        }

        LogisticaCargaParada parada = acompanhamentoService.findParadaPrincipal(ordemId, empresaId, filialId);
        Long cargaId = parada != null ? parada.getCargaId() : null;
        LogisticaCarga cargaLocked = cargaId == null
                ? null
                : cargaRepository.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(cargaId, empresaId, filialId)
                        .orElse(null);

        LogisticaOrdemEntrega ordem = ordemRepository
                .findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(ordemId, empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ordem de entrega #" + ordemId + " nao encontrada."));

        // Re-check pos-lock para idempotencia forte sob concorrencia
        if (idempKey != null) {
            Optional<LogisticaComprovanteEntrega> postLockReplay = comprovanteRepository
                    .findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (postLockReplay.isPresent()) {
                if (!Objects.equals(postLockReplay.get().getOrdemEntregaId(), ordemId)
                        || !Objects.equals(postLockReplay.get().getFilialId(), filialId)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Idempotency-Key de POD ja utilizada em outra ordem/filial.");
                }
                return montarResponsePorComprovante(postLockReplay.get(), empresaId, filialId, podeVerPii);
            }
        }
        if (clientEventId != null) {
            Optional<LogisticaComprovanteEntrega> postLockClient = comprovanteRepository
                    .findByClientEventIdAndEmpresaIdAndFilialId(clientEventId, empresaId, filialId);
            if (postLockClient.isPresent()) {
                if (!Objects.equals(postLockClient.get().getOrdemEntregaId(), ordemId)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "clientEventId de POD ja utilizado em outra ordem de entrega.");
                }
                return montarResponsePorComprovante(postLockClient.get(), empresaId, filialId, podeVerPii);
            }
        }

        if (!STATUS_ORDEM_ELEGIVEIS_POD.contains(ordem.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ordem em status " + ordem.getStatus() + " nao permite registro de POD.");
        }

        acompanhamentoService.validarAcessoMotoristaCarga(cargaId, empresaId, filialId, scope.userId(), isGestor);

        LogisticaEvidenciaArquivo assinaturaEv = validarEvidenciaTenant(
                request.assinaturaEvidenciaId(), empresaId, filialId, "assinaturaEvidenciaId");
        LogisticaEvidenciaArquivo fotoEv = validarEvidenciaTenant(
                request.fotoEvidenciaId(), empresaId, filialId, "fotoEvidenciaId");

        // 3. Validacao dos itens entregues vs nao entregues contra saldo pendente
        List<LogisticaOrdemEntregaItem> ordemItens = ordemItemRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordemId, empresaId, filialId);
        if (ordemItens.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Ordem de entrega nao possui itens para comprovacao.");
        }
        Map<Long, LogisticaOrdemEntregaItem> itemPorId = ordemItens.stream()
                .collect(Collectors.toMap(LogisticaOrdemEntregaItem::getIdLogisticaOrdemEntregaItem, i -> i));

        List<ItemCalculado> calculados = calcularEValidarItensPod(ordemItens, itemPorId, request.itens());

        BigDecimal totalEntregueNestePod = calculados.stream()
                .map(ItemCalculado::qtdEntregue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalEntregueNestePod.signum() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Informe ao menos uma quantidade entregue maior que zero no comprovante de entrega (para entrega nao realizada, abra ocorrencia).");
        }

        // 4. Aplica quantidades entregues nos itens da ordem (ZERO segunda baixa fisica de estoque!)
        boolean teveNaoEntregueNestePod = false;
        for (ItemCalculado calc : calculados) {
            if (calc.qtdEntregue().signum() > 0) {
                BigDecimal novoEntregue = nvl(calc.ordemItem().getQuantidadeEntregue())
                        .add(calc.qtdEntregue())
                        .setScale(4, RoundingMode.HALF_UP);
                calc.ordemItem().setQuantidadeEntregue(novoEntregue);
            }
            if (calc.qtdNaoEntregue().signum() > 0) {
                teveNaoEntregueNestePod = true;
            }
        }
        ordemItemRepository.saveAll(ordemItens);

        boolean todosItensIntegralmenteEntregues = !teveNaoEntregueNestePod
                && ordemItens.stream().allMatch(it ->
                        nvl(it.getQuantidadeEntregue()).compareTo(nvl(it.getQuantidadeProgramada())) >= 0);

        TipoEntregaPod tipoEntrega = todosItensIntegralmenteEntregues
                ? TipoEntregaPod.INTEGRAL
                : TipoEntregaPod.PARCIAL;

        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime entregueEm = request.entregueEm() != null ? request.entregueEm() : agora;

        // 5. Persiste ComprovanteEntrega e ComprovanteItem
        LogisticaComprovanteEntrega pod = new LogisticaComprovanteEntrega();
        pod.setEmpresaId(empresaId);
        pod.setFilialId(filialId);
        pod.setOrdemEntregaId(ordemId);
        pod.setCargaId(cargaId);
        pod.setTipoEntrega(tipoEntrega);
        pod.setRecebedorNome(request.recebedorNome().trim());
        pod.setRecebedorDocumento(trimToNull(request.recebedorDocumento()));
        pod.setEntregueEm(entregueEm);
        pod.setObservacoes(trimToNull(request.observacoes()));
        pod.setAssinaturaEvidenciaId(assinaturaEv != null ? assinaturaEv.getIdLogisticaEvidenciaArquivo() : null);
        pod.setFotoEvidenciaId(fotoEv != null ? fotoEv.getIdLogisticaEvidenciaArquivo() : null);
        pod.setLatitude(request.latitude());
        pod.setLongitude(request.longitude());
        pod.setPrecisaoM(request.precisaoM());
        pod.setCapturedAtClient(request.capturedAtClient());
        pod.setClientEventId(clientEventId);
        pod.setRegistradoPorUsuarioId(scope.userId());
        pod.setIdempotencyKey(idempKey);
        pod = comprovanteRepository.save(pod);

        // Vincula evidencias ao comprovante
        if (assinaturaEv != null && assinaturaEv.getReferenciaId() == null) {
            assinaturaEv.setReferenciaTipo("COMPROVANTE_ENTREGA");
            assinaturaEv.setReferenciaId(pod.getIdLogisticaComprovanteEntrega());
            evidenciaRepository.save(assinaturaEv);
        }
        if (fotoEv != null && fotoEv.getReferenciaId() == null) {
            fotoEv.setReferenciaTipo("COMPROVANTE_ENTREGA");
            fotoEv.setReferenciaId(pod.getIdLogisticaComprovanteEntrega());
            evidenciaRepository.save(fotoEv);
        }

        List<LogisticaComprovanteItem> podItens = new ArrayList<>(calculados.size());
        Set<Long> agendamentoIdsAfetados = new LinkedHashSet<>();
        if (ordem.getAgendamentoId() != null) {
            agendamentoIdsAfetados.add(ordem.getAgendamentoId());
        }

        for (ItemCalculado calc : calculados) {
            LogisticaOrdemEntregaItem oeItem = calc.ordemItem();
            if (oeItem.getAgendamentoId() != null) {
                agendamentoIdsAfetados.add(oeItem.getAgendamentoId());
            }
            LogisticaComprovanteItem pi = new LogisticaComprovanteItem();
            pi.setEmpresaId(empresaId);
            pi.setFilialId(filialId);
            pi.setComprovanteId(pod.getIdLogisticaComprovanteEntrega());
            pi.setOrdemEntregaItemId(oeItem.getIdLogisticaOrdemEntregaItem());
            pi.setProdutoId(oeItem.getProdutoId());
            pi.setQuantidadeProgramada(nvl(oeItem.getQuantidadeProgramada()).setScale(4, RoundingMode.HALF_UP));
            pi.setQuantidadeEntregue(calc.qtdEntregue());
            pi.setQuantidadeNaoEntregue(calc.qtdNaoEntregue());
            pi.setMotivoNaoEntrega(trimToNull(calc.motivoNaoEntrega()));
            podItens.add(pi);

            // 6. Registra baixa logica de custodia (ENTREGUE) SEM mexer no estoque fisico!
            if (calc.qtdEntregue().signum() > 0) {
                registrarBaixaCustodiaEntrega(
                        empresaId,
                        filialId,
                        pod.getIdLogisticaComprovanteEntrega(),
                        oeItem,
                        ordem.getAgendamentoId(),
                        calc.qtdEntregue(),
                        ordem.getNumeroOrdem(),
                        scope.userLogin());
            }
        }
        podItens = comprovanteItemRepository.saveAll(podItens);

        // 7. Atualiza status da Ordem, Parada, Carga e Agendamentos
        OrdemEntregaStatus statusOrdemAnterior = ordem.getStatus();
        OrdemEntregaStatus statusOrdemNovo = (tipoEntrega == TipoEntregaPod.INTEGRAL)
                ? OrdemEntregaStatus.ENTREGUE
                : OrdemEntregaStatus.PARCIALMENTE_ENTREGUE;
        ordem.setStatus(statusOrdemNovo);
        ordemRepository.save(ordem);

        if (parada != null) {
            parada.setStatusParada(tipoEntrega == TipoEntregaPod.INTEGRAL
                    ? ParadaStatus.ENTREGUE
                    : ParadaStatus.PARCIAL);
            if (parada.getChegadaEm() == null) {
                parada.setChegadaEm(entregueEm);
            }
            parada.setConcluidaEm(entregueEm);
            paradaRepository.save(parada);
        }

        CargaStatus statusCargaAtual = null;
        if (cargaLocked != null) {
            if (tipoEntrega == TipoEntregaPod.PARCIAL
                    && cargaLocked.getStatus() != CargaStatus.CANCELADA
                    && cargaLocked.getStatus() != CargaStatus.ENCERRADA) {
                cargaLocked.setStatus(CargaStatus.EM_CONFERENCIA_RETORNO);
                cargaRepository.save(cargaLocked);
            }
            statusCargaAtual = cargaLocked.getStatus();
        }

        if (tipoEntrega == TipoEntregaPod.INTEGRAL) {
            for (Long agId : agendamentoIdsOrdenados) {
                agendamentoRepository.findByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                        .ifPresent(ag -> {
                            if (ag.getStatus() != AgendamentoStatus.CANCELADO) {
                                ag.setStatus(AgendamentoStatus.CONCLUIDO);
                                agendamentoRepository.save(ag);
                            }
                        });
            }
        }

        // 8. Questionario de qualidade inline opcional
        QuestionarioQualidadeResponse questResponse = null;
        if (request.questionario() != null) {
            LogisticaQuestionarioQualidade q = salvarQuestionarioEntity(
                    empresaId,
                    filialId,
                    ordemId,
                    pod.getIdLogisticaComprovanteEntrega(),
                    request.questionario().notaGeral(),
                    request.questionario().pontualidadeOk(),
                    request.questionario().integridadeOk(),
                    request.questionario().atendimentoOk(),
                    request.questionario().comentario(),
                    request.questionario().respondidoPor() != null
                            ? request.questionario().respondidoPor()
                            : pod.getRecebedorNome());
            questResponse = acompanhamentoService.toQuestionarioResponse(q, podeVerPii);
        }

        // 9. Evento cronologico + Outbox de notificacoes + Auditoria
        EtapaHistoricoLogistico etapaEv = (tipoEntrega == TipoEntregaPod.INTEGRAL)
                ? EtapaHistoricoLogistico.ENTREGA_CONCLUIDA
                : EtapaHistoricoLogistico.ENTREGA_PARCIAL;
        String descEv = (tipoEntrega == TipoEntregaPod.INTEGRAL)
                ? "Entrega integral comprovada (POD #" + pod.getIdLogisticaComprovanteEntrega() + ")"
                : "Entrega parcial comprovada (POD #" + pod.getIdLogisticaComprovanteEntrega()
                        + "); itens pendentes exigem conferencia de retorno";

        acompanhamentoService.registrarEvento(
                empresaId,
                filialId,
                ordemId,
                cargaId,
                ordem.getAgendamentoId(),
                ordem.getVendaId(),
                etapaEv,
                statusOrdemAnterior.name(),
                statusOrdemNovo.name(),
                descEv,
                scope.userId(),
                scope.userLogin(),
                request.origem() != null ? request.origem() : OrigemEventoLogistico.MOBILE_MOTORISTA,
                request.latitude(),
                request.longitude(),
                request.precisaoM(),
                request.capturedAtClient(),
                clientEventId,
                entregueEm);

        enfileirarNotificacaoPod(ordem, pod, tipoEntrega, empresaId, filialId);

        tenantSupport.audit(
                "REGISTRAR_POD_ENTREGA",
                "LogisticaComprovanteEntrega",
                pod.getIdLogisticaComprovanteEntrega(),
                "ordemId=" + ordemId + ",status=" + statusOrdemAnterior.name(),
                "tipo=" + tipoEntrega.name() + ",statusOrdem=" + statusOrdemNovo.name()
                        + ",statusCarga=" + statusCargaAtual,
                httpRequest,
                descEv);

        return acompanhamentoService.toComprovanteResponse(
                pod,
                podItens,
                itemPorId,
                ordem.getStatus(),
                statusCargaAtual,
                statusCargaAtual == CargaStatus.EM_CONFERENCIA_RETORNO,
                questResponse,
                podeVerPii);
    }

    @Transactional
    public QuestionarioQualidadeResponse registrarQuestionario(
            Long ordemId,
            RegistrarQuestionarioRequest request,
            TenantScope scope,
            boolean podeVerPii,
            HttpServletRequest httpRequest) {
        Long empresaId = scope.empresaId();
        Long filialId = scope.filialId();

        LogisticaOrdemEntrega ordem = ordemRepository
                .findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(ordemId, empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Ordem de entrega #" + ordemId + " nao encontrada."));

        Long comprovanteId = request.comprovanteId();
        if (comprovanteId != null) {
            LogisticaComprovanteEntrega pod = comprovanteRepository
                    .findByIdLogisticaComprovanteEntregaAndEmpresaIdAndFilialId(comprovanteId, empresaId, filialId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Comprovante #" + comprovanteId + " nao encontrado."));
            if (!Objects.equals(pod.getOrdemEntregaId(), ordemId)) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Comprovante #" + comprovanteId + " nao pertence a ordem #" + ordemId + ".");
            }
        }

        LogisticaQuestionarioQualidade saved = salvarQuestionarioEntity(
                empresaId,
                filialId,
                ordem.getIdLogisticaOrdemEntrega(),
                comprovanteId,
                request.notaGeral(),
                request.pontualidadeOk(),
                request.integridadeOk(),
                request.atendimentoOk(),
                request.comentario(),
                request.respondidoPor());

        tenantSupport.audit(
                "REGISTRAR_QUESTIONARIO_QUALIDADE",
                "LogisticaQuestionarioQualidade",
                saved.getIdLogisticaQuestionarioQualidade(),
                null,
                "ordemId=" + ordemId + ",notaGeral=" + saved.getNotaGeral(),
                httpRequest,
                "Questionario de qualidade pos-entrega");

        return acompanhamentoService.toQuestionarioResponse(saved, podeVerPii);
    }

    @Transactional
    public EncerrarCargaResponse encerrarCarga(
            Long cargaId,
            EncerrarCargaRequest request,
            TenantScope scope,
            HttpServletRequest httpRequest) {
        Long empresaId = scope.empresaId();
        Long filialId = scope.filialId();

        LogisticaCarga carga = cargaRepository
                .findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(cargaId, empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Carga #" + cargaId + " nao encontrada."));

        List<LogisticaCargaParada> paradas = paradaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);

        if (carga.getStatus() == CargaStatus.ENCERRADA) {
            return new EncerrarCargaResponse(
                    carga.getIdLogisticaCarga(),
                    carga.getNumeroRomaneio(),
                    carga.getStatus(),
                    carga.getEncerradaEm(),
                    paradas.size(),
                    (int) paradas.stream().filter(p -> p.getStatusParada() == ParadaStatus.ENTREGUE).count(),
                    carga.getObservacoes());
        }

        if (carga.getStatus() == CargaStatus.CANCELADA
                || carga.getStatus() == CargaStatus.PLANEJADA
                || carga.getStatus() == CargaStatus.EM_CARREGAMENTO
                || carga.getStatus() == CargaStatus.CARREGADA) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Carga em status " + carga.getStatus() + " nao pode ser encerrada.");
        }

        Set<Long> ordemIds = paradas.stream()
                .map(LogisticaCargaParada::getOrdemEntregaId)
                .collect(Collectors.toSet());
        Map<Long, LogisticaOrdemEntrega> ordensPorId = ordemIds.isEmpty()
                ? Map.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordemIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega, o -> o));

        List<String> pendencias = new ArrayList<>();
        for (LogisticaCargaParada p : paradas) {
            LogisticaOrdemEntrega oe = ordensPorId.get(p.getOrdemEntregaId());
            if (p.getStatusParada() != ParadaStatus.ENTREGUE
                    || oe == null
                    || oe.getStatus() != OrdemEntregaStatus.ENTREGUE) {
                String label = oe != null ? oe.getNumeroOrdem() : "#" + p.getOrdemEntregaId();
                pendencias.add(label + " (parada=" + p.getStatusParada()
                        + ", ordem=" + (oe != null ? oe.getStatus() : "AUSENTE") + ")");
            }
        }
        if (!pendencias.isEmpty()) {
            if (carga.getStatus() != CargaStatus.EM_CONFERENCIA_RETORNO
                    && paradas.stream().anyMatch(p ->
                            p.getStatusParada() == ParadaStatus.PARCIAL
                                    || p.getStatusParada() == ParadaStatus.NAO_REALIZADA)) {
                carga.setStatus(CargaStatus.EM_CONFERENCIA_RETORNO);
                cargaRepository.save(carga);
            }
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Nao e possivel encerrar a carga antes de concluir todas as paradas ou realizar a conferencia de retorno: "
                            + String.join(", ", pendencias));
        }

        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        CargaStatus anterior = carga.getStatus();
        carga.setStatus(CargaStatus.ENCERRADA);
        carga.setEncerradaEm(agora);
        String obs = request != null ? trimToNull(request.observacao()) : null;
        if (obs != null) {
            carga.setObservacoes(obs);
        }
        cargaRepository.save(carga);

        tenantSupport.audit(
                "ENCERRAR_CARGA_LOGISTICA",
                "LogisticaCarga",
                cargaId,
                "status=" + anterior.name(),
                "status=ENCERRADA,paradasEntregues=" + paradas.size() + ",encerradaEm=" + agora,
                httpRequest,
                obs != null ? obs : "Encerramento da carga com 100% das entregas concluidas");

        return new EncerrarCargaResponse(
                carga.getIdLogisticaCarga(),
                carga.getNumeroRomaneio(),
                carga.getStatus(),
                agora,
                paradas.size(),
                paradas.size(),
                obs);
    }

    private EvidenciaArquivoResponse persistirEvidencia(
            TipoEvidenciaArquivo tipoEvidencia,
            String referenciaTipo,
            Long referenciaId,
            String originalFilename,
            String declaredMime,
            byte[] bytes,
            Integer retencaoDias,
            TenantScope scope,
            HttpServletRequest httpRequest) {
        StoredBinary stored = binaryStoragePort.store(
                scope.empresaId(),
                scope.filialId(),
                tipoEvidencia.name(),
                originalFilename,
                declaredMime,
                bytes);

        long days = retencaoDias != null ? retencaoDias.longValue() : Math.max(1L, defaultEvidenciaRetentionDays);
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

        LogisticaEvidenciaArquivo ev = new LogisticaEvidenciaArquivo();
        ev.setEmpresaId(scope.empresaId());
        ev.setFilialId(scope.filialId());
        ev.setTipoEvidencia(tipoEvidencia);
        ev.setReferenciaTipo(trimToNull(referenciaTipo));
        ev.setReferenciaId(referenciaId);
        ev.setStorageKey(stored.storageKey());
        ev.setNomeOriginal(stored.nomeOriginalSanitizado());
        ev.setMimeType(stored.mimeType());
        ev.setTamanhoBytes(stored.tamanhoBytes());
        ev.setSha256(stored.sha256());
        ev.setRetencaoAte(now.plusDays(days));
        ev.setCriadoPorUsuarioId(scope.userId());
        ev = evidenciaRepository.save(ev);

        tenantSupport.audit(
                "UPLOAD_EVIDENCIA_LOGISTICA",
                "LogisticaEvidenciaArquivo",
                ev.getIdLogisticaEvidenciaArquivo(),
                null,
                "tipo=" + tipoEvidencia.name() + ",mime=" + ev.getMimeType()
                        + ",bytes=" + ev.getTamanhoBytes() + ",sha256=" + ev.getSha256(),
                httpRequest,
                "Upload de evidencia logistica");

        return toEvidenciaResponse(ev);
    }

    private LogisticaEvidenciaArquivo validarEvidenciaTenant(
            Long evidenciaId, Long empresaId, Long filialId, String fieldName) {
        if (evidenciaId == null) {
            return null;
        }
        LogisticaEvidenciaArquivo ev = evidenciaRepository
                .findByIdLogisticaEvidenciaArquivoAndEmpresaIdAndFilialId(evidenciaId, empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Evidencia informada em " + fieldName + " (#" + evidenciaId + ") nao encontrada no escopo da filial."));
        if (ev.getExpurgadoEm() != null) {
            throw new ResponseStatusException(
                    HttpStatus.GONE,
                    "Evidencia #" + evidenciaId + " ja foi expurgada.");
        }
        return ev;
    }

    private List<ItemCalculado> calcularEValidarItensPod(
            List<LogisticaOrdemEntregaItem> ordemItens,
            Map<Long, LogisticaOrdemEntregaItem> itemPorId,
            List<PodItemRequest> reqItens) {
        List<ItemCalculado> result = new ArrayList<>();
        if (reqItens == null || reqItens.isEmpty()) {
            for (LogisticaOrdemEntregaItem it : ordemItens) {
                BigDecimal saldo = saldoPendente(it);
                if (saldo.signum() > 0) {
                    result.add(new ItemCalculado(it, saldo, BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP), null));
                }
            }
            return result;
        }

        Set<Long> vistos = new HashSet<>();
        for (PodItemRequest req : reqItens) {
            if (!vistos.add(req.ordemEntregaItemId())) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Item #" + req.ordemEntregaItemId() + " duplicado no comprovante de entrega.");
            }
            LogisticaOrdemEntregaItem oeItem = itemPorId.get(req.ordemEntregaItemId());
            if (oeItem == null) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Item #" + req.ordemEntregaItemId() + " nao pertence a ordem de entrega.");
            }
            BigDecimal entregue = nvl(req.quantidadeEntregue()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal naoEntregue = nvl(req.quantidadeNaoEntregue()).setScale(4, RoundingMode.HALF_UP);
            if (entregue.signum() < 0 || naoEntregue.signum() < 0) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Quantidades do comprovante nao podem ser negativas.");
            }
            BigDecimal saldo = saldoPendente(oeItem);
            if (entregue.add(naoEntregue).compareTo(saldo) > 0) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Soma entregue + nao entregue (" + entregue.add(naoEntregue)
                                + ") excede o saldo pendente (" + saldo + ") do item "
                                + oeItem.getDescricaoProduto() + ".");
            }
            result.add(new ItemCalculado(oeItem, entregue, naoEntregue, req.motivoNaoEntrega()));
        }
        return result;
    }

    private void registrarBaixaCustodiaEntrega(
            Long empresaId,
            Long filialId,
            Long comprovanteId,
            LogisticaOrdemEntregaItem oeItem,
            Long agendamentoFallbackId,
            BigDecimal qtdEntregue,
            String numeroOrdem,
            String userLogin) {
        if (oeItem.getVendaId() == null || oeItem.getProdutoId() == null || qtdEntregue.signum() <= 0) {
            return;
        }
        String key = "POD-" + comprovanteId + "-OEI-" + oeItem.getIdLogisticaOrdemEntregaItem();
        if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(empresaId, key).isPresent()) {
            return;
        }
        LogisticaCustodiaMovimento mov = new LogisticaCustodiaMovimento();
        mov.setEmpresaId(empresaId);
        mov.setFilialId(filialId);
        mov.setVendaId(oeItem.getVendaId());
        mov.setAgendamentoId(oeItem.getAgendamentoId() != null ? oeItem.getAgendamentoId() : agendamentoFallbackId);
        mov.setProdutoId(oeItem.getProdutoId());
        mov.setModalidade(ModalidadeEntrega.ENTREGA_DOMICILIO);
        mov.setTipoMovimento(TipoMovimentoCustodia.BAIXA_ENTREGA);
        mov.setStatusCustodia(CustodiaStatus.ENTREGUE);
        mov.setQuantidade(qtdEntregue.setScale(4, RoundingMode.HALF_UP));
        mov.setObservacao("Entrega comprovada via POD #" + comprovanteId + " (" + numeroOrdem + ") - sem segunda baixa fisica");
        mov.setIdempotencyKey(key);
        mov.setCriadoPor(userLogin);
        custodiaRepository.save(mov);
    }

    private void enfileirarNotificacaoPod(
            LogisticaOrdemEntrega ordem,
            LogisticaComprovanteEntrega pod,
            TipoEntregaPod tipoEntrega,
            Long empresaId,
            Long filialId) {
        String emailCliente = null;
        String telefoneCliente = ordem.getDestinatarioTelefone();
        if (ordem.getClienteId() != null && ordem.getClienteId() > 0) {
            Cliente cli = clienteRepository
                    .findByIdClienteAndEmpresaIdAndFilialId(ordem.getClienteId(), empresaId, filialId)
                    .orElse(null);
            if (cli != null) {
                emailCliente = trimToNull(cli.getEmail());
                if (telefoneCliente == null || telefoneCliente.isBlank()) {
                    telefoneCliente = trimToNull(cli.getCelular() != null ? cli.getCelular() : cli.getTelefone());
                }
            }
        }

        NotificacaoLogisticaEventoTipo eventoTipo = (tipoEntrega == TipoEntregaPod.INTEGRAL)
                ? NotificacaoLogisticaEventoTipo.ENTREGA_CONCLUIDA
                : NotificacaoLogisticaEventoTipo.ENTREGA_NAO_REALIZADA;
        String assunto = (tipoEntrega == TipoEntregaPod.INTEGRAL)
                ? "Entrega concluida - Ordem " + ordem.getNumeroOrdem()
                : "Entrega parcial com pendencia - Ordem " + ordem.getNumeroOrdem();
        String mensagem = (tipoEntrega == TipoEntregaPod.INTEGRAL)
                ? "Ordem " + ordem.getNumeroOrdem() + " entregue integralmente (POD #" + pod.getIdLogisticaComprovanteEntrega() + ")."
                : "Ordem " + ordem.getNumeroOrdem() + " entregue parcialmente (POD #" + pod.getIdLogisticaComprovanteEntrega()
                        + "); conferencia de retorno pendente.";

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ordemEntregaId", ordem.getIdLogisticaOrdemEntrega());
        payload.put("numeroOrdem", ordem.getNumeroOrdem());
        payload.put("comprovanteId", pod.getIdLogisticaComprovanteEntrega());
        payload.put("tipoEntrega", tipoEntrega.name());
        payload.put("mensagem", mensagem);

        notificationOutboxService.enfileirar(new EnfileirarNotificacaoCommand(
                empresaId,
                filialId,
                eventoTipo,
                "COMPROVANTE_ENTREGA",
                pod.getIdLogisticaComprovanteEntrega(),
                emailCliente,
                telefoneCliente,
                assunto,
                mensagem,
                payload,
                "POD-" + pod.getIdLogisticaComprovanteEntrega() + "-" + eventoTipo.name()));
    }

    private ComprovanteEntregaResponse montarResponsePorComprovante(
            LogisticaComprovanteEntrega pod, Long empresaId, Long filialId, boolean podeVerPii) {
        LogisticaOrdemEntrega ordem = ordemRepository
                .findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(pod.getOrdemEntregaId(), empresaId, filialId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ordem do comprovante nao encontrada."));
        CargaStatus statusCarga = pod.getCargaId() == null
                ? null
                : cargaRepository.findByIdLogisticaCargaAndEmpresaIdAndFilialId(pod.getCargaId(), empresaId, filialId)
                        .map(LogisticaCarga::getStatus).orElse(null);
        List<LogisticaComprovanteItem> podItens = comprovanteItemRepository
                .findByComprovanteIdAndEmpresaIdAndFilialIdOrderByIdLogisticaComprovanteItemAsc(
                        pod.getIdLogisticaComprovanteEntrega(), empresaId, filialId);
        Map<Long, LogisticaOrdemEntregaItem> ordemItensById = ordemItemRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        pod.getOrdemEntregaId(), empresaId, filialId)
                .stream().collect(Collectors.toMap(LogisticaOrdemEntregaItem::getIdLogisticaOrdemEntregaItem, i -> i));
        QuestionarioQualidadeResponse quest = questionarioRepository
                .findByComprovanteIdAndEmpresaIdAndFilialIdOrderByRespondidoEmDesc(
                        pod.getIdLogisticaComprovanteEntrega(), empresaId, filialId)
                .stream().findFirst()
                .map(q -> acompanhamentoService.toQuestionarioResponse(q, podeVerPii))
                .orElse(null);

        return acompanhamentoService.toComprovanteResponse(
                pod,
                podItens,
                ordemItensById,
                ordem.getStatus(),
                statusCarga,
                statusCarga == CargaStatus.EM_CONFERENCIA_RETORNO,
                quest,
                podeVerPii);
    }

    private LogisticaQuestionarioQualidade salvarQuestionarioEntity(
            Long empresaId,
            Long filialId,
            Long ordemEntregaId,
            Long comprovanteId,
            Integer notaGeral,
            Boolean pontualidadeOk,
            Boolean integridadeOk,
            Boolean atendimentoOk,
            String comentario,
            String respondidoPor) {
        if (notaGeral == null || notaGeral < 1 || notaGeral > 5) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "notaGeral deve estar entre 1 e 5.");
        }
        LogisticaQuestionarioQualidade q = new LogisticaQuestionarioQualidade();
        q.setEmpresaId(empresaId);
        q.setFilialId(filialId);
        q.setOrdemEntregaId(ordemEntregaId);
        q.setComprovanteId(comprovanteId);
        q.setNotaGeral(notaGeral);
        q.setPontualidadeOk(pontualidadeOk == null || pontualidadeOk);
        q.setIntegridadeOk(integridadeOk == null || integridadeOk);
        q.setAtendimentoOk(atendimentoOk == null || atendimentoOk);
        q.setComentario(trimToNull(comentario));
        q.setRespondidoPor(trimToNull(respondidoPor));
        q.setRespondidoEm(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        return questionarioRepository.save(q);
    }

    private EvidenciaArquivoResponse toEvidenciaResponse(LogisticaEvidenciaArquivo ev) {
        return new EvidenciaArquivoResponse(
                ev.getIdLogisticaEvidenciaArquivo(),
                ev.getTipoEvidencia(),
                ev.getReferenciaTipo(),
                ev.getReferenciaId(),
                ev.getNomeOriginal(),
                ev.getMimeType(),
                ev.getTamanhoBytes(),
                ev.getSha256(),
                ev.getRetencaoAte(),
                ev.getAnonimizadoEm(),
                ev.getExpurgadoEm(),
                ev.getCriadoPorUsuarioId(),
                ev.getCriadoEm(),
                "/api/v1/logistica/transporte/evidencias/" + ev.getIdLogisticaEvidenciaArquivo() + "/conteudo");
    }

    private static BigDecimal saldoPendente(LogisticaOrdemEntregaItem it) {
        return nvl(it.getQuantidadeProgramada())
                .subtract(nvl(it.getQuantidadeEntregue()))
                .subtract(nvl(it.getQuantidadeRetornada()))
                .max(BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private record ItemCalculado(
            LogisticaOrdemEntregaItem ordemItem,
            BigDecimal qtdEntregue,
            BigDecimal qtdNaoEntregue,
            String motivoNaoEntrega) {
    }
}
