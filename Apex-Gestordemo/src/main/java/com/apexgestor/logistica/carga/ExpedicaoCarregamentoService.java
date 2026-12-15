package com.apexgestor.logistica.carga;

import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotorista;
import com.apexgestor.logistica.cadastro.LogisticaMotoristaRepository;
import com.apexgestor.logistica.cadastro.LogisticaVeiculo;
import com.apexgestor.logistica.cadastro.LogisticaVeiculoRepository;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.*;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.custodia.CustodiaLogisticaService;
import com.apexgestor.logistica.ordem.LogisticaOrdemDocumento;
import com.apexgestor.logistica.ordem.LogisticaOrdemDocumentoRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemVolume;
import com.apexgestor.logistica.ordem.LogisticaOrdemVolumeRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.separacao.ConferenciaStatus;
import com.apexgestor.logistica.separacao.DivergenciaResolucaoStatus;
import com.apexgestor.logistica.separacao.LogisticaConferencia;
import com.apexgestor.logistica.separacao.LogisticaConferenciaRepository;
import com.apexgestor.logistica.separacao.LogisticaDivergenciaSeparacao;
import com.apexgestor.logistica.separacao.LogisticaDivergenciaSeparacaoRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLote;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLoteRepository;
import com.apexgestor.logistica.separacao.SeparacaoStatus;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExpedicaoCarregamentoService {

    private static final Set<String> STATUS_RECURSO_BLOQUEADO = Set.of("MANUTENCAO", "BLOQUEADO", "INATIVO", "AFASTADO");
    private static final Set<SeparacaoStatus> STATUS_SEPARACAO_OK = EnumSet.of(
            SeparacaoStatus.SEPARACAO_CONCLUIDA, SeparacaoStatus.AGUARDANDO_ORDEM_ENTREGA);

    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaCargaParadaRepository paradaRepository;
    private final LogisticaCarregamentoRegistroRepository carregamentoRepository;
    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository ordemItemRepository;
    private final LogisticaOrdemVolumeRepository volumeRepository;
    private final LogisticaOrdemDocumentoRepository documentoRepository;
    private final LogisticaSeparacaoLoteRepository separacaoLoteRepository;
    private final LogisticaConferenciaRepository conferenciaRepository;
    private final LogisticaDivergenciaSeparacaoRepository divergenciaRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaVeiculoRepository veiculoRepository;
    private final LogisticaMotoristaRepository motoristaRepository;
    private final LogisticaParametroFilialRepository parametroRepository;
    private final CustodiaLogisticaService custodiaService;
    private final CargaRomaneioService cargaRomaneioService;
    private final ComercialTenantSupport tenantSupport;

    public ExpedicaoCarregamentoService(
            LogisticaCargaRepository cargaRepository,
            LogisticaCargaParadaRepository paradaRepository,
            LogisticaCarregamentoRegistroRepository carregamentoRepository,
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository ordemItemRepository,
            LogisticaOrdemVolumeRepository volumeRepository,
            LogisticaOrdemDocumentoRepository documentoRepository,
            LogisticaSeparacaoLoteRepository separacaoLoteRepository,
            LogisticaConferenciaRepository conferenciaRepository,
            LogisticaDivergenciaSeparacaoRepository divergenciaRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaVeiculoRepository veiculoRepository,
            LogisticaMotoristaRepository motoristaRepository,
            LogisticaParametroFilialRepository parametroRepository,
            CustodiaLogisticaService custodiaService,
            CargaRomaneioService cargaRomaneioService,
            ComercialTenantSupport tenantSupport) {
        this.cargaRepository = cargaRepository;
        this.paradaRepository = paradaRepository;
        this.carregamentoRepository = carregamentoRepository;
        this.ordemRepository = ordemRepository;
        this.ordemItemRepository = ordemItemRepository;
        this.volumeRepository = volumeRepository;
        this.documentoRepository = documentoRepository;
        this.separacaoLoteRepository = separacaoLoteRepository;
        this.conferenciaRepository = conferenciaRepository;
        this.divergenciaRepository = divergenciaRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.veiculoRepository = veiculoRepository;
        this.motoristaRepository = motoristaRepository;
        this.parametroRepository = parametroRepository;
        this.custodiaService = custodiaService;
        this.cargaRomaneioService = cargaRomaneioService;
        this.tenantSupport = tenantSupport;
    }

    /**
     * Avalia os 9 itens obrigatorios do checklist de saida da expedicao.
     */
    @Transactional(readOnly = true)
    public ChecklistSaidaResponse avaliarChecklistSaida(Long cargaId, Long empresaId, Long filialId) {
        LogisticaCarga carga = cargaRomaneioService.requireCarga(cargaId, empresaId, filialId);
        return montarChecklist(carga, empresaId, filialId);
    }

    @Transactional
    public CargaResponse iniciarCarregamento(
            Long cargaId, Long empresaId, Long filialId, Long userId, HttpServletRequest httpRequest) {
        LogisticaCarga carga = cargaRomaneioService.requireCargaLocked(cargaId, empresaId, filialId);
        if (carga.getStatus() == CargaStatus.EM_CARREGAMENTO) {
            return cargaRomaneioService.toResponse(carga, empresaId, filialId);
        }
        if (carga.getStatus() != CargaStatus.PLANEJADA) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Carregamento so pode ser iniciado quando a carga esta PLANEJADA (atual: " + carga.getStatus() + ").");
        }
        List<LogisticaCargaParada> paradas = paradaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        if (paradas.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Vincule ao menos uma ordem de entrega antes de iniciar o carregamento.");
        }

        carga.setStatus(CargaStatus.EM_CARREGAMENTO);
        cargaRepository.save(carga);

        for (LogisticaCargaParada p : paradas) {
            if (p.getStatusParada() == ParadaStatus.PENDENTE) {
                p.setStatusParada(ParadaStatus.EM_CARREGAMENTO);
            }
        }
        // Lock Ordens em ordem ascendente (TreeSet) apos Carga
        Set<Long> ordemIdsAsc = paradas.stream()
                .map(LogisticaCargaParada::getOrdemEntregaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new));
        for (Long oeId : ordemIdsAsc) {
            ordemRepository.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(oeId, empresaId, filialId)
                    .ifPresent(oe -> {
                        if (oe.getStatus() == OrdemEntregaStatus.PENDENTE
                                || oe.getStatus() == OrdemEntregaStatus.AGENDADA
                                || oe.getStatus() == OrdemEntregaStatus.SEPARADA
                                || oe.getStatus() == OrdemEntregaStatus.REAGENDADA) {
                            oe.setStatus(OrdemEntregaStatus.AGUARDANDO_CARREGAMENTO);
                            ordemRepository.save(oe);
                        }
                    });
        }
        paradaRepository.saveAll(paradas);

        tenantSupport.audit(
                "INICIAR_CARREGAMENTO_CARGA",
                "LogisticaCarga",
                cargaId,
                "status=PLANEJADA",
                "status=EM_CARREGAMENTO,operadorId=" + userId,
                httpRequest,
                "Inicio do carregamento na expedicao");
        return cargaRomaneioService.toResponse(carga, empresaId, filialId);
    }

    /**
     * Cenario 10: Registro idempotente de carregamento por volume, etiqueta/codigo de barras, item ou ordem completa.
     */
    @Transactional
    public CargaResponse registrarCarregamento(
            Long cargaId,
            RegistrarCarregamentoRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            HttpServletRequest httpRequest) {
        String idempKey = trimToNull(request.idempotencyKey());
        if (idempKey != null) {
            Optional<LogisticaCarregamentoRegistro> existing = carregamentoRepository
                    .findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existing.isPresent()) {
                LogisticaCarregamentoRegistro found = existing.get();
                if (!Objects.equals(found.getCargaId(), cargaId) || !Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de carregamento ja utilizada em outra carga/filial.");
                }
                LogisticaCarga cargaAtual = cargaRomaneioService.requireCarga(cargaId, empresaId, filialId);
                return cargaRomaneioService.toResponse(cargaAtual, empresaId, filialId);
            }
        }

        LogisticaCarga carga = cargaRomaneioService.requireCargaLocked(cargaId, empresaId, filialId);
        // Re-check Idempotency-Key pos-lock da Carga para eliminar colisao concorrente na UK
        if (idempKey != null) {
            Optional<LogisticaCarregamentoRegistro> existingAfterLock = carregamentoRepository
                    .findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existingAfterLock.isPresent()) {
                LogisticaCarregamentoRegistro found = existingAfterLock.get();
                if (!Objects.equals(found.getCargaId(), cargaId) || !Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de carregamento ja utilizada em outra carga/filial.");
                }
                return cargaRomaneioService.toResponse(carga, empresaId, filialId);
            }
        }
        if (carga.getStatus() == CargaStatus.PLANEJADA) {
            carga.setStatus(CargaStatus.EM_CARREGAMENTO);
            cargaRepository.save(carga);
        } else if (carga.getStatus() != CargaStatus.EM_CARREGAMENTO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Carga em status " + carga.getStatus() + " nao aceita novos registros de carregamento.");
        }

        List<LogisticaCargaParada> paradas = paradaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        Map<Long, LogisticaCargaParada> paradaPorOrdem = paradas.stream()
                .collect(Collectors.toMap(LogisticaCargaParada::getOrdemEntregaId, p -> p, (a, b) -> a));

        LocalDateTime agora = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String barcode = trimToNull(request.codigoBarrasLido());

        LogisticaOrdemVolume volumeAlvo = resolverVolumeAlvo(request, barcode, paradaPorOrdem.keySet(), empresaId, filialId);
        Long ordemIdAlvo = request.ordemEntregaId() != null
                ? request.ordemEntregaId()
                : (volumeAlvo != null ? volumeAlvo.getOrdemEntregaId() : null);

        LogisticaOrdemEntregaItem itemAlvo = null;
        if (ordemIdAlvo == null && barcode != null) {
            // Busca item pelo codigo de barras dentro das ordens da carga
            List<LogisticaOrdemEntregaItem> itensCarga = ordemItemRepository
                    .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            paradaPorOrdem.keySet(), empresaId, filialId);
            itemAlvo = itensCarga.stream()
                    .filter(i -> barcode.equalsIgnoreCase(trimToNull(i.getCodigoBarras())))
                    .findFirst()
                    .orElse(null);
            if (itemAlvo != null) {
                ordemIdAlvo = itemAlvo.getOrdemEntregaId();
            }
        }

        if (ordemIdAlvo == null) {
            throw new IllegalArgumentException(
                    "Informe ordemEntregaId, volumeId ou um codigoBarrasLido correspondente a volume/item da carga.");
        }
        LogisticaCargaParada parada = paradaPorOrdem.get(ordemIdAlvo);
        if (parada == null) {
            throw new IllegalArgumentException(
                    "Ordem de entrega #" + ordemIdAlvo + " nao esta vinculada a carga #" + cargaId + ".");
        }

        final Long ordemIdFinal = ordemIdAlvo;
        LogisticaOrdemEntrega ordem = ordemRepository
                .findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(ordemIdFinal, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Ordem de entrega #" + ordemIdFinal + " nao encontrada."));

        BigDecimal qtdRegistrada = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        Long produtoIdRegistrado = request.produtoId();

        if (Boolean.TRUE.equals(request.carregarOrdemCompleta())) {
            List<LogisticaOrdemVolume> vols = volumeRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                            ordemIdAlvo, empresaId, filialId);
            for (LogisticaOrdemVolume v : vols) {
                if (!v.isCarregado()) {
                    v.setCarregado(true);
                    v.setCarregadoEm(agora);
                }
            }
            if (!vols.isEmpty()) {
                volumeRepository.saveAll(vols);
            }
            List<LogisticaOrdemEntregaItem> itens = ordemItemRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            ordemIdAlvo, empresaId, filialId);
            for (LogisticaOrdemEntregaItem it : itens) {
                BigDecimal falta = nvl(it.getQuantidadeProgramada()).subtract(nvl(it.getQuantidadeCarregada()))
                        .max(BigDecimal.ZERO);
                if (falta.signum() > 0) {
                    it.setQuantidadeCarregada(it.getQuantidadeProgramada());
                    qtdRegistrada = qtdRegistrada.add(falta);
                }
            }
            if (!itens.isEmpty()) {
                ordemItemRepository.saveAll(itens);
            }
            if (qtdRegistrada.signum() == 0) {
                qtdRegistrada = BigDecimal.ONE.setScale(4, RoundingMode.HALF_UP);
            }
        } else if (volumeAlvo != null) {
            volumeAlvo.setCarregado(true);
            volumeAlvo.setCarregadoEm(agora);
            volumeRepository.save(volumeAlvo);
            qtdRegistrada = request.quantidadeCarregada() != null
                    ? request.quantidadeCarregada().setScale(4, RoundingMode.HALF_UP)
                    : BigDecimal.ONE.setScale(4, RoundingMode.HALF_UP);
            // Se todos os volumes da ordem foram carregados, marca tambem itens como carregados
            List<LogisticaOrdemVolume> vols = volumeRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                            ordemIdAlvo, empresaId, filialId);
            if (!vols.isEmpty() && vols.stream().allMatch(LogisticaOrdemVolume::isCarregado)) {
                List<LogisticaOrdemEntregaItem> itens = ordemItemRepository
                        .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                                ordemIdAlvo, empresaId, filialId);
                for (LogisticaOrdemEntregaItem it : itens) {
                    if (nvl(it.getQuantidadeCarregada()).compareTo(nvl(it.getQuantidadeProgramada())) < 0) {
                        it.setQuantidadeCarregada(it.getQuantidadeProgramada());
                    }
                }
                ordemItemRepository.saveAll(itens);
            }
        } else {
            // Registro por item / produto
            List<LogisticaOrdemEntregaItem> itens = ordemItemRepository
                    .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            ordemIdAlvo, empresaId, filialId);
            if (itemAlvo == null && request.produtoId() != null) {
                itemAlvo = itens.stream()
                        .filter(i -> Objects.equals(i.getProdutoId(), request.produtoId()))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Produto #" + request.produtoId() + " nao encontrado na ordem #" + ordem.getNumeroOrdem() + "."));
            } else if (itemAlvo == null && barcode != null) {
                itemAlvo = itens.stream()
                        .filter(i -> barcode.equalsIgnoreCase(trimToNull(i.getCodigoBarras())))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Codigo de barras '" + barcode + "' nao encontrado na ordem #" + ordem.getNumeroOrdem() + "."));
            }
            if (itemAlvo == null) {
                throw new IllegalArgumentException(
                        "Informe volumeId, produtoId, codigoBarrasLido ou carregarOrdemCompleta=true.");
            }
            produtoIdRegistrado = itemAlvo.getProdutoId();
            BigDecimal incremento = request.quantidadeCarregada() != null
                    ? request.quantidadeCarregada().setScale(4, RoundingMode.HALF_UP)
                    : BigDecimal.ONE.setScale(4, RoundingMode.HALF_UP);
            BigDecimal novoTotal = nvl(itemAlvo.getQuantidadeCarregada()).add(incremento).setScale(4, RoundingMode.HALF_UP);
            if (novoTotal.compareTo(nvl(itemAlvo.getQuantidadeProgramada())) > 0 && trimToNull(request.divergencia()) == null) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Quantidade carregada (" + novoTotal + ") excede programada ("
                                + itemAlvo.getQuantidadeProgramada() + "). Informe divergencia para registrar excesso.");
            }
            itemAlvo.setQuantidadeCarregada(novoTotal);
            ordemItemRepository.save(itemAlvo);
            qtdRegistrada = incremento;
        }

        // Persiste registro de carregamento
        LogisticaCarregamentoRegistro reg = new LogisticaCarregamentoRegistro();
        reg.setEmpresaId(empresaId);
        reg.setFilialId(filialId);
        reg.setCargaId(cargaId);
        reg.setOrdemEntregaId(ordemIdAlvo);
        reg.setVolumeId(volumeAlvo != null ? volumeAlvo.getIdLogisticaOrdemVolume() : null);
        reg.setProdutoId(produtoIdRegistrado);
        reg.setCodigoBarrasLido(barcode);
        reg.setQuantidadeCarregada(qtdRegistrada);
        reg.setDivergencia(trimToNull(request.divergencia()));
        reg.setObservacao(trimToNull(request.observacao()));
        reg.setOperadorUsuarioId(userId);
        reg.setIniciadoEm(agora);
        reg.setConcluidoEm(agora);
        reg.setIdempotencyKey(idempKey);
        carregamentoRepository.save(reg);

        // Avalia se ordem/parada ficou totalmente carregada
        if (isOrdemTotalmenteCarregada(ordemIdAlvo, empresaId, filialId)) {
            parada.setCarregada(true);
            parada.setStatusParada(ParadaStatus.CARREGADA);
            paradaRepository.save(parada);
            ordem.setStatus(OrdemEntregaStatus.CARREGADA);
            ordemRepository.save(ordem);
        } else if (parada.getStatusParada() == ParadaStatus.PENDENTE) {
            parada.setStatusParada(ParadaStatus.EM_CARREGAMENTO);
            paradaRepository.save(parada);
        }

        return cargaRomaneioService.toResponse(carga, empresaId, filialId);
    }

    @Transactional
    public CargaResponse finalizarCarregamento(
            Long cargaId,
            FinalizarCarregamentoRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            HttpServletRequest httpRequest) {
        LogisticaCarga carga = cargaRomaneioService.requireCargaLocked(cargaId, empresaId, filialId);
        if (carga.getStatus() == CargaStatus.CARREGADA) {
            return cargaRomaneioService.toResponse(carga, empresaId, filialId);
        }
        if (carga.getStatus() != CargaStatus.EM_CARREGAMENTO && carga.getStatus() != CargaStatus.PLANEJADA) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel finalizar carregamento em carga com status " + carga.getStatus() + ".");
        }

        List<LogisticaCargaParada> paradas = paradaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        if (paradas.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Carga sem ordens vinculadas nao pode finalizar carregamento.");
        }

        boolean confirmarPendentes = request != null && Boolean.TRUE.equals(request.confirmarPendentes());
        LocalDateTime agora = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        List<Long> pendentes = new ArrayList<>();
        Map<Long, LogisticaCargaParada> paradaPendentePorOrdem = new LinkedHashMap<>();
        for (LogisticaCargaParada p : paradas) {
            if (!p.isCarregada()) {
                if (confirmarPendentes) {
                    paradaPendentePorOrdem.put(p.getOrdemEntregaId(), p);
                } else {
                    pendentes.add(p.getOrdemEntregaId());
                }
            }
        }
        if (!pendentes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Existem ordens nao carregadas na carga: " + pendentes
                            + ". Registre o carregamento ou envie confirmarPendentes=true.");
        }
        if (!paradaPendentePorOrdem.isEmpty()) {
            // Lock Ordens pendentes em ordem ascendente (TreeSet)
            for (Long oeId : new TreeSet<>(paradaPendentePorOrdem.keySet())) {
                marcarOrdemCarregada(paradaPendentePorOrdem.get(oeId), agora, empresaId, filialId);
            }
        }

        CargaStatus statusAnterior = carga.getStatus();
        paradaRepository.saveAll(paradas);
        carga.setStatus(CargaStatus.CARREGADA);
        cargaRepository.save(carga);

        tenantSupport.audit(
                "FINALIZAR_CARREGAMENTO_CARGA",
                "LogisticaCarga",
                cargaId,
                "status=" + statusAnterior,
                "status=CARREGADA,paradas=" + paradas.size() + ",operadorId=" + userId,
                httpRequest,
                request != null && trimToNull(request.observacao()) != null
                        ? request.observacao().trim()
                        : "Finalizacao do carregamento na expedicao");
        return cargaRomaneioService.toResponse(carga, empresaId, filialId);
    }

    /**
     * Cenario 10: Autorizacao de saida da carga (DISPATCH_AUTHORIZE) com idempotencia forte
     * e validacao integral dos 9 itens do checklist de saida.
     * Atualiza carga (EM_TRANSITO), ordens (EM_TRANSPORTE), agendamentos (EM_ROTA) e custodia (EM_TRANSITO)
     * sem duplicar eventos nem executar segunda baixa de estoque.
     */
    @Transactional
    public CargaResponse autorizarSaida(
            Long cargaId,
            AutorizarSaidaRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String idempKey = request != null ? trimToNull(request.idempotencyKey()) : null;
        if (idempKey != null) {
            Optional<LogisticaCarga> existing = cargaRepository.findBySaidaIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existing.isPresent()) {
                LogisticaCarga found = existing.get();
                if (!Objects.equals(found.getIdLogisticaCarga(), cargaId) || !Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de saida ja utilizada em outra carga/filial.");
                }
                return cargaRomaneioService.toResponse(found, empresaId, filialId);
            }
        }

        // Pre-leitura sem lock para impor ordem global de locks:
        // Agendamento asc -> Veiculo -> Motorista -> Carga -> Ordem asc
        LogisticaCarga cargaPreview = cargaRomaneioService.requireCarga(cargaId, empresaId, filialId);
        List<LogisticaCargaParada> paradasPreview = paradaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        Set<Long> ordemIdsPreview = paradasPreview.stream()
                .map(LogisticaCargaParada::getOrdemEntregaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new));
        Set<Long> agendamentoIdsAsc = new TreeSet<>();
        if (!ordemIdsPreview.isEmpty()) {
            for (LogisticaOrdemEntrega oePreview : ordemRepository
                    .findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordemIdsPreview, empresaId, filialId)) {
                if (oePreview.getAgendamentoId() != null) {
                    agendamentoIdsAsc.add(oePreview.getAgendamentoId());
                }
            }
            for (LogisticaOrdemEntregaItem itPreview : ordemItemRepository
                    .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            ordemIdsPreview, empresaId, filialId)) {
                if (itPreview.getAgendamentoId() != null) {
                    agendamentoIdsAsc.add(itPreview.getAgendamentoId());
                }
            }
        }

        // 1. Lock Agendamentos em ordem ascendente (TreeSet)
        Map<Long, LogisticaAgendamento> agendamentosLocked = new LinkedHashMap<>();
        for (Long agId : agendamentoIdsAsc) {
            agendamentoRepository.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(agId, empresaId, filialId)
                    .ifPresent(ag -> agendamentosLocked.put(agId, ag));
        }

        // 2. Lock Veiculo e Motorista antes da Carga (impede corrida EM_TRANSITO)
        if (cargaPreview.getVeiculoId() != null) {
            veiculoRepository.findLockedByIdLogisticaVeiculoAndEmpresaIdAndFilialId(
                    cargaPreview.getVeiculoId(), empresaId, filialId);
        }
        if (cargaPreview.getMotoristaId() != null) {
            motoristaRepository.findLockedByIdLogisticaMotoristaAndEmpresaIdAndFilialId(
                    cargaPreview.getMotoristaId(), empresaId, filialId);
        }

        // 3. Lock Carga
        LogisticaCarga carga = cargaRomaneioService.requireCargaLocked(cargaId, empresaId, filialId);
        if (carga.getStatus() == CargaStatus.EM_TRANSITO) {
            if (idempKey != null && Objects.equals(idempKey, carga.getSaidaIdempotencyKey())) {
                return cargaRomaneioService.toResponse(carga, empresaId, filialId);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Carga " + carga.getNumeroRomaneio() + " ja teve sua saida autorizada em " + carga.getSaidaEm() + ".");
        }
        if (carga.getStatus() == CargaStatus.CANCELADA
                || carga.getStatus() == CargaStatus.ENCERRADA
                || carga.getStatus() == CargaStatus.EM_CONFERENCIA_RETORNO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Carga em status " + carga.getStatus() + " nao pode receber autorizacao de saida.");
        }

        List<LogisticaCargaParada> paradas = paradaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        if (carga.getStatus() != CargaStatus.CARREGADA) {
            boolean todasCarregadas = carga.getStatus() == CargaStatus.EM_CARREGAMENTO
                    && !paradas.isEmpty()
                    && paradas.stream().allMatch(LogisticaCargaParada::isCarregada);
            if (!todasCarregadas) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Finalize o carregamento de todas as paradas antes de autorizar a saida da carga.");
            }
        }

        ChecklistSaidaResponse checklist = montarChecklist(carga, empresaId, filialId);
        if (!checklist.aptoParaSaida()) {
            String reprovados = checklist.itens().stream()
                    .filter(i -> !i.aprovado())
                    .map(i -> i.chave() + ": " + i.detalhe())
                    .collect(Collectors.joining(" | "));
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Checklist de saida reprovado: " + reprovados);
        }

        CargaStatus statusAnteriorSaida = carga.getStatus();
        LocalDateTime agora = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        carga.setStatus(CargaStatus.EM_TRANSITO);
        carga.setSaidaEm(agora);
        carga.setSaidaAutorizadaPorUsuarioId(userId);
        carga.setSaidaIdempotencyKey(idempKey);
        cargaRepository.save(carga);

        String resumoTransporte = montarResumoTransporte(carga, empresaId, filialId);

        // 4. Lock Ordens em ordem ascendente (TreeSet)
        Set<Long> ordemIdsAsc = paradas.stream()
                .map(LogisticaCargaParada::getOrdemEntregaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new));
        Map<Long, LogisticaOrdemEntrega> ordensLockedMap = new LinkedHashMap<>();
        for (Long oeId : ordemIdsAsc) {
            LogisticaOrdemEntrega oe = ordemRepository
                    .findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(oeId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalStateException("Ordem #" + oeId + " ausente."));
            ordensLockedMap.put(oeId, oe);
        }

        Map<Long, List<LogisticaOrdemEntregaItem>> itensByOrdem = ordemIdsAsc.isEmpty()
                ? Map.of()
                : ordemItemRepository.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordemIdsAsc, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaOrdemEntregaItem::getOrdemEntregaId));

        for (LogisticaCargaParada p : paradas) {
            p.setStatusParada(ParadaStatus.EM_TRANSITO);
            p.setCarregada(true);

            LogisticaOrdemEntrega oe = ordensLockedMap.get(p.getOrdemEntregaId());
            if (oe == null) {
                throw new IllegalStateException("Ordem #" + p.getOrdemEntregaId() + " ausente.");
            }
            oe.setStatus(OrdemEntregaStatus.EM_TRANSPORTE);
            if (resumoTransporte != null) {
                oe.setTransporteResumo(resumoTransporte);
            }
            ordemRepository.save(oe);

            // Agrega quantidade por (vendaId, produtoId) na ordem para que multiplas linhas/lotes
            // do mesmo produto nao colidam na chave de custodia DESPACHO_ROTA
            List<LogisticaOrdemEntregaItem> itens = itensByOrdem.getOrDefault(oe.getIdLogisticaOrdemEntrega(), List.of());
            Map<String, DespachoCustodiaAgg> despachoPorVendaProduto = new LinkedHashMap<>();
            for (LogisticaOrdemEntregaItem it : itens) {
                if (it.getVendaId() == null || it.getProdutoId() == null) {
                    continue;
                }
                BigDecimal qtdDespacho = nvl(it.getQuantidadeCarregada()).signum() > 0
                        ? it.getQuantidadeCarregada()
                        : nvl(it.getQuantidadeProgramada());
                if (qtdDespacho.signum() <= 0) {
                    continue;
                }
                String vpKey = it.getVendaId() + "|" + it.getProdutoId();
                Long agIdRef = it.getAgendamentoId() != null ? it.getAgendamentoId() : oe.getAgendamentoId();
                DespachoCustodiaAgg agg = despachoPorVendaProduto.computeIfAbsent(
                        vpKey, k -> new DespachoCustodiaAgg(it.getVendaId(), it.getProdutoId(), agIdRef));
                agg.quantidade = agg.quantidade.add(qtdDespacho);
            }
            for (DespachoCustodiaAgg agg : despachoPorVendaProduto.values()) {
                custodiaService.registrarDespachoTransito(
                        empresaId,
                        filialId,
                        cargaId,
                        oe.getIdLogisticaOrdemEntrega(),
                        agg.vendaId,
                        agg.agendamentoId,
                        agg.produtoId,
                        agg.quantidade,
                        carga.getNumeroRomaneio(),
                        userLogin);
            }
        }
        paradaRepository.saveAll(paradas);

        // Atualiza agendamentos ja travados previamente para EM_ROTA
        for (LogisticaAgendamento ag : agendamentosLocked.values()) {
            if (ag.getStatus() != AgendamentoStatus.CANCELADO && ag.getStatus() != AgendamentoStatus.CONCLUIDO) {
                ag.setStatus(AgendamentoStatus.EM_ROTA);
                agendamentoRepository.save(ag);
            }
        }

        tenantSupport.audit(
                "AUTORIZAR_SAIDA_CARGA",
                "LogisticaCarga",
                cargaId,
                "status=" + statusAnteriorSaida,
                "status=EM_TRANSITO,romaneio=" + carga.getNumeroRomaneio()
                        + ",ordens=" + paradas.size()
                        + ",agendamentos=" + agendamentosLocked.size()
                        + ",saidaEm=" + agora,
                httpRequest,
                request != null && trimToNull(request.observacao()) != null
                        ? request.observacao().trim()
                        : "Autorizacao de saida da expedicao");

        return cargaRomaneioService.toResponse(carga, empresaId, filialId);
    }

    // --- Checklist de 9 itens obrigatorios ---

    private ChecklistSaidaResponse montarChecklist(LogisticaCarga carga, Long empresaId, Long filialId) {
        Long cargaId = carga.getIdLogisticaCarga();
        List<LogisticaCargaParada> paradas = paradaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        List<Long> ordemIds = paradas.stream().map(LogisticaCargaParada::getOrdemEntregaId).toList();
        List<LogisticaOrdemEntrega> ordens = ordemIds.isEmpty()
                ? List.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordemIds, empresaId, filialId);

        List<ChecklistItemResponse> itens = new ArrayList<>(9);

        // 1. Existencia de ordens
        boolean item1 = !paradas.isEmpty() && ordens.size() == paradas.size();
        itens.add(new ChecklistItemResponse(
                1, "EXISTENCIA_ORDENS", "Existencia de ordens de entrega vinculadas",
                item1, item1 ? ordens.size() + " ordem(ns) vinculada(s)" : "Nenhuma ordem de entrega vinculada a carga"));

        // 2. Separacao concluida ou excecao autorizada (batch fetch divergencias - elimina N+1)
        Set<Long> loteIds = ordens.stream()
                .map(LogisticaOrdemEntrega::getSeparacaoLoteId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<LogisticaSeparacaoLote> lotes = loteIds.isEmpty()
                ? List.of()
                : separacaoLoteRepository.findByIdLogisticaSeparacaoLoteInAndEmpresaIdAndFilialId(loteIds, empresaId, filialId);
        Map<Long, List<LogisticaDivergenciaSeparacao>> divsByLote = loteIds.isEmpty()
                ? Map.of()
                : divergenciaRepository.findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(loteIds, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaDivergenciaSeparacao::getLoteId));
        List<String> sepPendencias = new ArrayList<>();
        for (LogisticaSeparacaoLote l : lotes) {
            if (!STATUS_SEPARACAO_OK.contains(l.getStatus())) {
                List<LogisticaDivergenciaSeparacao> divs = divsByLote.getOrDefault(l.getIdLogisticaSeparacaoLote(), List.of());
                boolean excecaoAutorizada = l.getStatus() == SeparacaoStatus.SEPARACAO_PARCIAL
                        && !divs.isEmpty()
                        && divs.stream().allMatch(d -> d.getStatusResolucao() != DivergenciaResolucaoStatus.PENDENTE);
                if (!excecaoAutorizada) {
                    sepPendencias.add(l.getCodigoLote() + " (" + l.getStatus() + ")");
                }
            }
        }
        boolean item2 = sepPendencias.isEmpty();
        itens.add(new ChecklistItemResponse(
                2, "SEPARACAO_CONCLUIDA", "Separacao concluida ou excecao autorizada",
                item2, item2 ? "Separacao validada" : "Lotes pendentes: " + String.join(", ", sepPendencias)));

        // 3. Conferencia concluida
        List<String> confPendencias = new ArrayList<>();
        if (!loteIds.isEmpty()) {
            Map<Long, List<LogisticaConferencia>> confsByLote = conferenciaRepository
                    .findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(loteIds, empresaId, filialId)
                    .stream().collect(Collectors.groupingBy(LogisticaConferencia::getLoteId));
            for (LogisticaSeparacaoLote l : lotes) {
                List<LogisticaConferencia> confs = confsByLote.getOrDefault(l.getIdLogisticaSeparacaoLote(), List.of());
                boolean ok = confs.stream().anyMatch(c -> c.getStatus() == ConferenciaStatus.CONCLUIDA);
                if (!ok) {
                    confPendencias.add(l.getCodigoLote());
                }
            }
        }
        boolean item3 = confPendencias.isEmpty();
        itens.add(new ChecklistItemResponse(
                3, "CONFERENCIA_CONCLUIDA", "Conferencia de expedicao concluida",
                item3, item3 ? "Conferencia concluida" : "Lotes sem conferencia concluida: " + String.join(", ", confPendencias)));

        // 4. Carga vinculada e ativa (bloqueia CANCELADA, ENCERRADA e EM_CONFERENCIA_RETORNO)
        boolean item4 = carga.getStatus() != CargaStatus.CANCELADA
                && carga.getStatus() != CargaStatus.ENCERRADA
                && carga.getStatus() != CargaStatus.EM_CONFERENCIA_RETORNO
                && !paradas.isEmpty();
        itens.add(new ChecklistItemResponse(
                4, "CARGA_VINCULADA", "Carga ativa com paradas vinculadas",
                item4, item4 ? "Carga " + carga.getNumeroRomaneio() + " (" + carga.getStatus() + ")" : "Carga inativa ou sem paradas"));

        // 5. Veiculo valido e sem conflito EM_TRANSITO em outra carga
        boolean item5 = false;
        String detalhe5 = "Nenhum veiculo vinculado a carga";
        if (carga.getVeiculoId() != null) {
            LogisticaVeiculo v = veiculoRepository
                    .findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(carga.getVeiculoId(), empresaId, filialId)
                    .orElse(null);
            if (v == null) {
                detalhe5 = "Veiculo #" + carga.getVeiculoId() + " nao encontrado";
            } else if (!v.isAtivo() || (v.getStatus() != null
                    && STATUS_RECURSO_BLOQUEADO.contains(v.getStatus().toUpperCase(Locale.ROOT)))) {
                detalhe5 = "Veiculo " + v.getPlaca() + " indisponivel (" + v.getStatus() + ")";
            } else {
                LogisticaCarga conflitoTransito = cargaRepository
                        .findByEmpresaIdAndFilialIdAndVeiculoIdAndStatusIn(
                                empresaId, filialId, carga.getVeiculoId(), List.of(CargaStatus.EM_TRANSITO))
                        .stream()
                        .filter(c -> !Objects.equals(c.getIdLogisticaCarga(), cargaId))
                        .findFirst()
                        .orElse(null);
                if (conflitoTransito != null) {
                    detalhe5 = "Veiculo " + v.getPlaca() + " ja esta EM_TRANSITO na carga "
                            + conflitoTransito.getNumeroRomaneio();
                } else {
                    item5 = true;
                    detalhe5 = "Veiculo " + v.getPlaca() + " (" + v.getModelo() + ") valido";
                }
            }
        }
        itens.add(new ChecklistItemResponse(
                5, "VEICULO_VALIDO", "Veiculo valido e disponivel", item5, detalhe5));

        // 6. Capacidade respeitada ou sobrecarga autorizada
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(LogisticaParametroFilial::new);
        CargaRomaneioService.AvaliacaoCapacidade avCap = CargaRomaneioService.avaliarCapacidade(carga, param);
        boolean item6 = !avCap.excedida()
                || (carga.isSobrecargaAutorizada() && trimToNull(carga.getSobrecargaJustificativa()) != null);
        String detalhe6 = !avCap.excedida()
                ? "Dentro da capacidade util (" + carga.getPesoTotalKg().stripTrailingZeros().toPlainString() + " kg)"
                : (item6 ? "Sobrecarga autorizada: " + carga.getSobrecargaJustificativa()
                        : "Sobrecarga nao autorizada: " + avCap.detalhe());
        itens.add(new ChecklistItemResponse(
                6, "CAPACIDADE_RESPEITADA", "Capacidade de peso/volume respeitada ou autorizada", item6, detalhe6));

        // 7. Motorista designado, CNH valida e sem conflito EM_TRANSITO em outra carga
        boolean item7 = false;
        String detalhe7 = "Nenhum motorista designado";
        if (carga.getMotoristaId() != null) {
            LogisticaMotorista m = motoristaRepository
                    .findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(carga.getMotoristaId(), empresaId, filialId)
                    .orElse(null);
            if (m == null) {
                detalhe7 = "Motorista #" + carga.getMotoristaId() + " nao encontrado";
            } else if (!m.isAtivo() || (m.getStatus() != null
                    && STATUS_RECURSO_BLOQUEADO.contains(m.getStatus().toUpperCase(Locale.ROOT)))) {
                detalhe7 = "Motorista " + m.getNome() + " indisponivel (" + m.getStatus() + ")";
            } else if (m.getValidadeCnh() != null && m.getValidadeCnh().isBefore(carga.getDataProgramada())) {
                detalhe7 = "CNH do motorista " + m.getNome() + " vencida em " + m.getValidadeCnh();
            } else {
                LogisticaCarga conflitoTransito = cargaRepository
                        .findByEmpresaIdAndFilialIdAndMotoristaIdAndStatusIn(
                                empresaId, filialId, carga.getMotoristaId(), List.of(CargaStatus.EM_TRANSITO))
                        .stream()
                        .filter(c -> !Objects.equals(c.getIdLogisticaCarga(), cargaId))
                        .findFirst()
                        .orElse(null);
                if (conflitoTransito != null) {
                    detalhe7 = "Motorista " + m.getNome() + " ja esta EM_TRANSITO na carga "
                            + conflitoTransito.getNumeroRomaneio();
                } else {
                    item7 = true;
                    detalhe7 = "Motorista " + m.getNome() + " (CNH " + m.getCategoriaCnh() + ")";
                }
            }
        }
        itens.add(new ChecklistItemResponse(
                7, "MOTORISTA_DESIGNADO", "Motorista designado com CNH valida", item7, detalhe7));

        // 8. Documentos fiscais/operacionais checados
        List<String> semDocs = new ArrayList<>();
        if (!ordemIds.isEmpty()) {
            Map<Long, List<LogisticaOrdemDocumento>> docsByOrdem = documentoRepository
                    .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemDocumentoAsc(
                            ordemIds, empresaId, filialId)
                    .stream().collect(Collectors.groupingBy(LogisticaOrdemDocumento::getOrdemEntregaId));
            for (LogisticaOrdemEntrega oe : ordens) {
                if (docsByOrdem.getOrDefault(oe.getIdLogisticaOrdemEntrega(), List.of()).isEmpty()) {
                    semDocs.add(oe.getNumeroOrdem());
                }
            }
        }
        boolean item8 = !ordemIds.isEmpty() && semDocs.isEmpty();
        itens.add(new ChecklistItemResponse(
                8, "DOCUMENTOS_CHECADOS", "Documentos fiscais/operacionais vinculados",
                item8, item8 ? "Todas as ordens possuem documento vinculado"
                        : (ordemIds.isEmpty() ? "Sem ordens para validar documentos"
                                : "Ordens sem documentos: " + String.join(", ", semDocs))));

        // 9. Ausencia de bloqueios (reaproveita divsByLote sem nova query)
        List<String> bloqueios = new ArrayList<>();
        for (LogisticaOrdemEntrega oe : ordens) {
            if (oe.getStatus() == OrdemEntregaStatus.CANCELADA) {
                bloqueios.add("Ordem cancelada " + oe.getNumeroOrdem());
            }
        }
        for (Long loteId : loteIds) {
            List<LogisticaDivergenciaSeparacao> divs = divsByLote.getOrDefault(loteId, List.of());
            long pendentesDiv = divs.stream()
                    .filter(d -> d.getStatusResolucao() == DivergenciaResolucaoStatus.PENDENTE)
                    .count();
            if (pendentesDiv > 0) {
                bloqueios.add(pendentesDiv + " divergencia(s) pendente(s) no lote #" + loteId);
            }
        }
        boolean item9 = bloqueios.isEmpty();
        itens.add(new ChecklistItemResponse(
                9, "AUSENCIA_BLOQUEIOS", "Ausencia de bloqueios ou divergencias pendentes",
                item9, item9 ? "Sem bloqueios operacionais" : String.join("; ", bloqueios)));

        boolean apto = itens.stream().allMatch(ChecklistItemResponse::aprovado);
        return new ChecklistSaidaResponse(cargaId, carga.getNumeroRomaneio(), carga.getStatus(), apto, itens);
    }

    private LogisticaOrdemVolume resolverVolumeAlvo(
            RegistrarCarregamentoRequest request,
            String barcode,
            Set<Long> ordensDaCarga,
            Long empresaId,
            Long filialId) {
        if (request.volumeId() != null && request.ordemEntregaId() != null) {
            return volumeRepository
                    .findLockedByIdLogisticaOrdemVolumeAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                            request.volumeId(), request.ordemEntregaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Volume #" + request.volumeId() + " nao pertence a ordem #" + request.ordemEntregaId() + "."));
        }
        if (request.volumeId() != null) {
            for (Long oeId : ordensDaCarga) {
                Optional<LogisticaOrdemVolume> found = volumeRepository
                        .findLockedByIdLogisticaOrdemVolumeAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                                request.volumeId(), oeId, empresaId, filialId);
                if (found.isPresent()) {
                    return found.get();
                }
            }
            throw new IllegalArgumentException("Volume #" + request.volumeId() + " nao pertence a nenhuma ordem desta carga.");
        }
        if (barcode != null) {
            Optional<LogisticaOrdemVolume> byCod = volumeRepository
                    .findByCodigoVolumeAndEmpresaIdAndFilialId(barcode, empresaId, filialId);
            if (byCod.isPresent() && ordensDaCarga.contains(byCod.get().getOrdemEntregaId())) {
                return byCod.get();
            }
            Optional<LogisticaOrdemVolume> byEtq = volumeRepository
                    .findByEtiquetaCodigoAndEmpresaIdAndFilialId(barcode, empresaId, filialId);
            if (byEtq.isPresent() && ordensDaCarga.contains(byEtq.get().getOrdemEntregaId())) {
                return byEtq.get();
            }
        }
        return null;
    }

    private boolean isOrdemTotalmenteCarregada(Long ordemId, Long empresaId, Long filialId) {
        List<LogisticaOrdemVolume> vols = volumeRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                        ordemId, empresaId, filialId);
        List<LogisticaOrdemEntregaItem> itens = ordemItemRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordemId, empresaId, filialId);
        boolean volsOk = !vols.isEmpty() && vols.stream().allMatch(LogisticaOrdemVolume::isCarregado);
        boolean itensOk = !itens.isEmpty() && itens.stream()
                .allMatch(i -> nvl(i.getQuantidadeCarregada()).compareTo(nvl(i.getQuantidadeProgramada())) >= 0);
        return volsOk || itensOk;
    }

    private void marcarOrdemCarregada(LogisticaCargaParada parada, LocalDateTime agora, Long empresaId, Long filialId) {
        Long oeId = parada.getOrdemEntregaId();
        List<LogisticaOrdemVolume> vols = volumeRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                        oeId, empresaId, filialId);
        for (LogisticaOrdemVolume v : vols) {
            if (!v.isCarregado()) {
                v.setCarregado(true);
                v.setCarregadoEm(agora);
            }
        }
        if (!vols.isEmpty()) {
            volumeRepository.saveAll(vols);
        }
        List<LogisticaOrdemEntregaItem> itens = ordemItemRepository
                .findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        oeId, empresaId, filialId);
        for (LogisticaOrdemEntregaItem it : itens) {
            if (nvl(it.getQuantidadeCarregada()).compareTo(nvl(it.getQuantidadeProgramada())) < 0) {
                it.setQuantidadeCarregada(it.getQuantidadeProgramada());
            }
        }
        if (!itens.isEmpty()) {
            ordemItemRepository.saveAll(itens);
        }
        parada.setCarregada(true);
        parada.setStatusParada(ParadaStatus.CARREGADA);
        ordemRepository.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(oeId, empresaId, filialId)
                .ifPresent(oe -> {
                    oe.setStatus(OrdemEntregaStatus.CARREGADA);
                    ordemRepository.save(oe);
                });
    }

    private String montarResumoTransporte(LogisticaCarga carga, Long empresaId, Long filialId) {
        StringBuilder sb = new StringBuilder();
        sb.append("Romaneio ").append(carga.getNumeroRomaneio());
        if (carga.getVeiculoId() != null) {
            veiculoRepository.findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(carga.getVeiculoId(), empresaId, filialId)
                    .ifPresent(v -> sb.append(" | Veiculo ").append(v.getPlaca()).append(" (").append(v.getModelo()).append(")"));
        }
        if (carga.getMotoristaId() != null) {
            motoristaRepository.findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(carga.getMotoristaId(), empresaId, filialId)
                    .ifPresent(m -> sb.append(" | Motorista ").append(m.getNome()));
        }
        String res = sb.toString();
        return res.length() > 255 ? res.substring(0, 255) : res;
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static final class DespachoCustodiaAgg {
        final Long vendaId;
        final Long produtoId;
        final Long agendamentoId;
        BigDecimal quantidade = BigDecimal.ZERO;

        DespachoCustodiaAgg(Long vendaId, Long produtoId, Long agendamentoId) {
            this.vendaId = vendaId;
            this.produtoId = produtoId;
            this.agendamentoId = agendamentoId;
        }
    }
}
