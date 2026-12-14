package com.apexgestor.logistica.carga;

import Model.Venda;
import Repository.VendaRepository;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.cadastro.LogisticaAjudante;
import com.apexgestor.logistica.cadastro.LogisticaAjudanteRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotorista;
import com.apexgestor.logistica.cadastro.LogisticaMotoristaRepository;
import com.apexgestor.logistica.cadastro.LogisticaRegiaoEntrega;
import com.apexgestor.logistica.cadastro.LogisticaRegiaoEntregaRepository;
import com.apexgestor.logistica.cadastro.LogisticaRota;
import com.apexgestor.logistica.cadastro.LogisticaRotaRepository;
import com.apexgestor.logistica.cadastro.LogisticaVeiculo;
import com.apexgestor.logistica.cadastro.LogisticaVeiculoRepository;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.*;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemDocumento;
import com.apexgestor.logistica.ordem.LogisticaOrdemDocumentoRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemVolume;
import com.apexgestor.logistica.ordem.LogisticaOrdemVolumeRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.ordem.TipoDocumentoOrdem;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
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
public class CargaRomaneioService {

    public static final Set<CargaStatus> STATUS_ATIVOS = EnumSet.of(
            CargaStatus.PLANEJADA,
            CargaStatus.EM_CARREGAMENTO,
            CargaStatus.CARREGADA,
            CargaStatus.EM_TRANSITO);

    private static final Set<OrdemEntregaStatus> STATUS_ORDEM_INELEGIVEIS_CARGA = EnumSet.of(
            OrdemEntregaStatus.EM_TRANSPORTE,
            OrdemEntregaStatus.CHEGADA_DESTINO,
            OrdemEntregaStatus.PARCIALMENTE_ENTREGUE,
            OrdemEntregaStatus.ENTREGUE,
            OrdemEntregaStatus.CANCELADA);

    private static final Set<String> STATUS_RECURSO_BLOQUEADO = Set.of("MANUTENCAO", "BLOQUEADO", "INATIVO", "AFASTADO");

    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaCargaAjudanteRepository cargaAjudanteRepository;
    private final LogisticaCargaParadaRepository cargaParadaRepository;
    private final LogisticaCarregamentoRegistroRepository carregamentoRepository;
    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository ordemItemRepository;
    private final LogisticaOrdemVolumeRepository ordemVolumeRepository;
    private final LogisticaOrdemDocumentoRepository ordemDocumentoRepository;
    private final LogisticaVeiculoRepository veiculoRepository;
    private final LogisticaMotoristaRepository motoristaRepository;
    private final LogisticaAjudanteRepository ajudanteRepository;
    private final LogisticaRotaRepository rotaRepository;
    private final LogisticaRegiaoEntregaRepository regiaoRepository;
    private final LogisticaParametroFilialRepository parametroRepository;
    private final VendaRepository vendaRepository;
    private final ComercialTenantSupport tenantSupport;

    public CargaRomaneioService(
            LogisticaCargaRepository cargaRepository,
            LogisticaCargaAjudanteRepository cargaAjudanteRepository,
            LogisticaCargaParadaRepository cargaParadaRepository,
            LogisticaCarregamentoRegistroRepository carregamentoRepository,
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository ordemItemRepository,
            LogisticaOrdemVolumeRepository ordemVolumeRepository,
            LogisticaOrdemDocumentoRepository ordemDocumentoRepository,
            LogisticaVeiculoRepository veiculoRepository,
            LogisticaMotoristaRepository motoristaRepository,
            LogisticaAjudanteRepository ajudanteRepository,
            LogisticaRotaRepository rotaRepository,
            LogisticaRegiaoEntregaRepository regiaoRepository,
            LogisticaParametroFilialRepository parametroRepository,
            VendaRepository vendaRepository,
            ComercialTenantSupport tenantSupport) {
        this.cargaRepository = cargaRepository;
        this.cargaAjudanteRepository = cargaAjudanteRepository;
        this.cargaParadaRepository = cargaParadaRepository;
        this.carregamentoRepository = carregamentoRepository;
        this.ordemRepository = ordemRepository;
        this.ordemItemRepository = ordemItemRepository;
        this.ordemVolumeRepository = ordemVolumeRepository;
        this.ordemDocumentoRepository = ordemDocumentoRepository;
        this.veiculoRepository = veiculoRepository;
        this.motoristaRepository = motoristaRepository;
        this.ajudanteRepository = ajudanteRepository;
        this.rotaRepository = rotaRepository;
        this.regiaoRepository = regiaoRepository;
        this.parametroRepository = parametroRepository;
        this.vendaRepository = vendaRepository;
        this.tenantSupport = tenantSupport;
    }

    @Transactional(readOnly = true)
    public PageResponse<CargaResponse> listar(
            CargaStatus status,
            Long veiculoId,
            Long motoristaId,
            Long rotaId,
            LocalDate dataInicio,
            LocalDate dataFim,
            String q,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Specification<LogisticaCarga> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                status != null ? (root, query, cb) -> cb.equal(root.get("status"), status) : null,
                veiculoId != null ? (root, query, cb) -> cb.equal(root.get("veiculoId"), veiculoId) : null,
                motoristaId != null ? (root, query, cb) -> cb.equal(root.get("motoristaId"), motoristaId) : null,
                rotaId != null ? (root, query, cb) -> cb.equal(root.get("rotaId"), rotaId) : null,
                dataInicio != null ? (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("dataProgramada"), dataInicio) : null,
                dataFim != null ? (root, query, cb) -> cb.lessThanOrEqualTo(root.get("dataProgramada"), dataFim) : null,
                TenantSpecificationUtils.textSearch(q, "numeroRomaneio", "codigoManifesto", "observacoes"));
        Page<LogisticaCarga> page = cargaRepository.findAll(spec, pageable);
        Map<Long, CargaResponse> map = toResponses(page.getContent(), empresaId, filialId);
        return PageResponse.from(page, c -> map.get(c.getIdLogisticaCarga()));
    }

    @Transactional(readOnly = true)
    public CargaResponse obter(Long cargaId, Long empresaId, Long filialId) {
        LogisticaCarga carga = requireCarga(cargaId, empresaId, filialId);
        return toResponse(carga, empresaId, filialId);
    }

    @Transactional
    public CargaResponse criarCarga(
            CriarCargaRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String idempKey = trimToNull(request.idempotencyKey());
        if (idempKey != null) {
            Optional<LogisticaCarga> existing = cargaRepository.findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existing.isPresent()) {
                LogisticaCarga found = existing.get();
                if (!Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de carga ja utilizada em outra filial.");
                }
                return toResponse(found, empresaId, filialId);
            }
        }

        // Lock pessimista em veiculo e motorista antes de checar conflitos (elimina TOCTOU)
        LogisticaVeiculo veiculo = validarEObterVeiculo(request.veiculoId(), null, request.dataProgramada(), empresaId, filialId);
        LogisticaMotorista motorista = validarEObterMotorista(
                request.motoristaId(), null, request.dataProgramada(), empresaId, filialId);

        // Re-check Idempotency-Key pos-lock para eliminar colisao concorrente na UK
        if (idempKey != null) {
            Optional<LogisticaCarga> existingAfterLock = cargaRepository.findByIdempotencyKeyAndEmpresaId(idempKey, empresaId);
            if (existingAfterLock.isPresent()) {
                LogisticaCarga found = existingAfterLock.get();
                if (!Objects.equals(found.getFilialId(), filialId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key de carga ja utilizada em outra filial.");
                }
                return toResponse(found, empresaId, filialId);
            }
        }

        validarRotaERegiao(request.rotaId(), request.regiaoId(), empresaId, filialId);
        List<LogisticaAjudante> ajudantes = validarEObterAjudantes(request.ajudanteIds(), empresaId, filialId);

        LogisticaCarga carga = new LogisticaCarga();
        carga.setEmpresaId(empresaId);
        carga.setFilialId(filialId);
        carga.setNumeroRomaneio(gerarCodigo("ROM"));
        carga.setCodigoManifesto(gerarCodigo("MAN"));
        carga.setStatus(CargaStatus.PLANEJADA);
        carga.setVeiculoId(veiculo != null ? veiculo.getIdLogisticaVeiculo() : null);
        carga.setMotoristaId(motorista != null ? motorista.getIdLogisticaMotorista() : null);
        carga.setRotaId(request.rotaId());
        carga.setRegiaoId(request.regiaoId());
        carga.setDataProgramada(request.dataProgramada());
        carga.setHorarioPrevistoSaida(request.horarioPrevistoSaida());
        aplicarCapacidadeDoVeiculo(carga, veiculo, request.capacidadeVolumesMax());
        carga.setObservacoes(trimToNull(request.observacoes()));
        carga.setIdempotencyKey(idempKey);
        carga.setCriadoPor(userLogin);

        LogisticaCarga saved = cargaRepository.save(carga);

        if (!ajudantes.isEmpty()) {
            salvarAjudantes(saved, ajudantes);
        }

        if (request.ordemEntregaIds() != null && !request.ordemEntregaIds().isEmpty()) {
            vincularOrdensNaCarga(saved, request.ordemEntregaIds(), empresaId, filialId);
        }

        recalcularEValidarCapacidade(
                saved,
                veiculo,
                Boolean.TRUE.equals(request.autorizarSobrecarga()),
                request.sobrecargaJustificativa(),
                empresaId,
                filialId,
                userId,
                httpRequest);

        tenantSupport.audit(
                "CRIAR_CARGA_ROMANEIO",
                "LogisticaCarga",
                saved.getIdLogisticaCarga(),
                null,
                "romaneio=" + saved.getNumeroRomaneio()
                        + ",veiculoId=" + saved.getVeiculoId()
                        + ",motoristaId=" + saved.getMotoristaId()
                        + ",pesoKg=" + saved.getPesoTotalKg()
                        + ",sobrecargaAutorizada=" + saved.isSobrecargaAutorizada(),
                httpRequest,
                "Planejamento de carga/romaneio");
        return toResponse(saved, empresaId, filialId);
    }

    @Transactional
    public CargaResponse atualizarCarga(
            Long cargaId,
            AtualizarCargaRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            HttpServletRequest httpRequest) {
        // Ordem global de locks: Veiculo -> Motorista -> Carga
        LogisticaCarga cargaPreview = requireCarga(cargaId, empresaId, filialId);
        LocalDate dataAlvo = request.dataProgramada() != null ? request.dataProgramada() : cargaPreview.getDataProgramada();
        Long veiculoAlvoId = request.veiculoId() != null ? request.veiculoId() : cargaPreview.getVeiculoId();
        Long motoristaAlvoId = request.motoristaId() != null ? request.motoristaId() : cargaPreview.getMotoristaId();

        LogisticaVeiculo veiculo = validarEObterVeiculo(veiculoAlvoId, cargaId, dataAlvo, empresaId, filialId);
        validarEObterMotorista(motoristaAlvoId, cargaId, dataAlvo, empresaId, filialId);

        LogisticaCarga carga = requireCargaLocked(cargaId, empresaId, filialId);
        validarEditavelPreSaida(carga, "editar carga");

        Long rotaAlvoId = request.rotaId() != null ? request.rotaId() : carga.getRotaId();
        Long regiaoAlvoId = request.regiaoId() != null ? request.regiaoId() : carga.getRegiaoId();
        validarRotaERegiao(rotaAlvoId, regiaoAlvoId, empresaId, filialId);

        String antes = "data=" + carga.getDataProgramada()
                + ",veiculo=" + carga.getVeiculoId()
                + ",motorista=" + carga.getMotoristaId();

        carga.setDataProgramada(dataAlvo);
        if (request.horarioPrevistoSaida() != null) {
            carga.setHorarioPrevistoSaida(request.horarioPrevistoSaida());
        }
        carga.setVeiculoId(veiculoAlvoId);
        carga.setMotoristaId(motoristaAlvoId);
        carga.setRotaId(rotaAlvoId);
        carga.setRegiaoId(regiaoAlvoId);
        aplicarCapacidadeDoVeiculo(carga, veiculo, request.capacidadeVolumesMax());
        if (request.observacoes() != null) {
            carga.setObservacoes(trimToNull(request.observacoes()));
        }

        if (request.ajudanteIds() != null) {
            List<LogisticaAjudante> ajudantes = validarEObterAjudantes(request.ajudanteIds(), empresaId, filialId);
            cargaAjudanteRepository.deleteByCargaIdAndEmpresaIdAndFilialId(cargaId, empresaId, filialId);
            cargaAjudanteRepository.flush();
            salvarAjudantes(carga, ajudantes);
        }

        // Exige autorizarSobrecarga=true explicito + DISPATCH_AUTHORIZE + justificativa se exceder capacidade
        recalcularEValidarCapacidade(
                carga,
                veiculo,
                Boolean.TRUE.equals(request.autorizarSobrecarga()),
                request.sobrecargaJustificativa(),
                empresaId,
                filialId,
                userId,
                httpRequest);

        tenantSupport.audit(
                "ATUALIZAR_CARGA_ROMANEIO",
                "LogisticaCarga",
                cargaId,
                antes,
                "data=" + carga.getDataProgramada()
                        + ",veiculo=" + carga.getVeiculoId()
                        + ",motorista=" + carga.getMotoristaId()
                        + ",pesoKg=" + carga.getPesoTotalKg(),
                httpRequest,
                "Atualizacao de planejamento da carga");
        return toResponse(carga, empresaId, filialId);
    }

    @Transactional
    public CargaResponse adicionarOrdens(
            Long cargaId,
            AdicionarOrdensCargaRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            HttpServletRequest httpRequest) {
        LogisticaCarga carga = requireCargaLocked(cargaId, empresaId, filialId);
        validarEditavelPreSaida(carga, "adicionar ordens a carga");

        vincularOrdensNaCarga(carga, request.ordemEntregaIds(), empresaId, filialId);

        LogisticaVeiculo veiculo = carga.getVeiculoId() != null
                ? veiculoRepository.findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(carga.getVeiculoId(), empresaId, filialId)
                        .orElse(null)
                : null;
        // Exige autorizarSobrecarga=true explicito + DISPATCH_AUTHORIZE + justificativa se exceder capacidade
        recalcularEValidarCapacidade(
                carga,
                veiculo,
                Boolean.TRUE.equals(request.autorizarSobrecarga()),
                request.sobrecargaJustificativa(),
                empresaId,
                filialId,
                userId,
                httpRequest);

        tenantSupport.audit(
                "ADICIONAR_ORDENS_CARGA",
                "LogisticaCarga",
                cargaId,
                null,
                "ordensAdicionadas=" + request.ordemEntregaIds() + ",pesoTotalKg=" + carga.getPesoTotalKg(),
                httpRequest,
                "Inclusao de ordens de entrega na carga");
        return toResponse(carga, empresaId, filialId);
    }

    @Transactional
    public CargaResponse removerOrdem(
            Long cargaId,
            Long ordemEntregaId,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        LogisticaCarga carga = requireCargaLocked(cargaId, empresaId, filialId);
        validarEditavelPreSaida(carga, "remover ordem da carga");

        LogisticaCargaParada parada = cargaParadaRepository
                .findByCargaIdAndOrdemEntregaIdAndEmpresaIdAndFilialId(cargaId, ordemEntregaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ordem de entrega nao vinculada a esta carga."));
        if (parada.isCarregada()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel remover ordem ja carregada no veiculo.");
        }
        cargaParadaRepository.delete(parada);
        cargaParadaRepository.flush();

        // Recalcula FIFO/LIFO das paradas restantes
        List<LogisticaCargaParada> restantes = cargaParadaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        aplicarSequenciaFifoELifo(restantes);
        if (!restantes.isEmpty()) {
            cargaParadaRepository.saveAll(restantes);
        }

        recalcularTotaisSemBloqueio(carga, restantes, empresaId, filialId);

        tenantSupport.audit(
                "REMOVER_ORDEM_CARGA",
                "LogisticaCarga",
                cargaId,
                "ordemEntregaId=" + ordemEntregaId,
                "paradasRestantes=" + restantes.size() + ",pesoTotalKg=" + carga.getPesoTotalKg(),
                httpRequest,
                "Remocao de ordem da carga");
        return toResponse(carga, empresaId, filialId);
    }

    @Transactional
    public CargaResponse reordenarParadas(
            Long cargaId,
            ReordenarParadasRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        LogisticaCarga carga = requireCargaLocked(cargaId, empresaId, filialId);
        validarEditavelPreSaida(carga, "reordenar paradas");

        List<LogisticaCargaParada> atuais = cargaParadaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        Map<Long, LogisticaCargaParada> byOrdemId = atuais.stream()
                .collect(Collectors.toMap(LogisticaCargaParada::getOrdemEntregaId, p -> p, (a, b) -> a));

        if (request.paradas().size() != atuais.size()) {
            throw new IllegalArgumentException(
                    "Informe exatamente todas as " + atuais.size() + " ordens da carga para reordenacao.");
        }

        List<LogisticaCargaParada> ordenadas = new ArrayList<>(atuais.size());
        Set<Long> vistos = new LinkedHashSet<>();
        for (ParadaOrdemInput input : request.paradas()) {
            if (!vistos.add(input.ordemEntregaId())) {
                throw new IllegalArgumentException("Ordem de entrega duplicada na lista de paradas: #" + input.ordemEntregaId());
            }
            LogisticaCargaParada p = byOrdemId.get(input.ordemEntregaId());
            if (p == null) {
                throw new IllegalArgumentException("Ordem #" + input.ordemEntregaId() + " nao pertence a esta carga.");
            }
            if (input.horarioPrevisto() != null) {
                p.setHorarioPrevisto(input.horarioPrevisto());
            }
            if (input.prioridade() != null) {
                p.setPrioridade(input.prioridade());
            }
            ordenadas.add(p);
        }

        aplicarSequenciaFifoELifo(ordenadas);
        cargaParadaRepository.saveAll(ordenadas);

        tenantSupport.audit(
                "REORDENAR_PARADAS_CARGA",
                "LogisticaCarga",
                cargaId,
                null,
                "fifo=" + ordenadas.stream().map(p -> p.getOrdemEntregaId() + "(F" + p.getSequenciaEntregaFifo()
                        + "/L" + p.getOrdemCarregamentoLifo() + ")").toList(),
                httpRequest,
                "Reordenacao de paradas FIFO e plano LIFO");
        return toResponse(carga, empresaId, filialId);
    }

    @Transactional
    public CargaResponse cancelarCarga(
            Long cargaId,
            CancelarCargaRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        LogisticaCarga carga = requireCargaLocked(cargaId, empresaId, filialId);
        if (carga.getStatus() == CargaStatus.CANCELADA) {
            return toResponse(carga, empresaId, filialId);
        }
        if (carga.getStatus() == CargaStatus.EM_TRANSITO
                || carga.getStatus() == CargaStatus.EM_CONFERENCIA_RETORNO
                || carga.getStatus() == CargaStatus.ENCERRADA) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Carga em status " + carga.getStatus() + " nao pode ser cancelada.");
        }
        CargaStatus anterior = carga.getStatus();
        carga.setStatus(CargaStatus.CANCELADA);
        carga.setObservacoes(appendObs(carga.getObservacoes(), "Cancelada: " + request.motivo().trim()));
        cargaRepository.save(carga);

        List<LogisticaCargaParada> paradas = cargaParadaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);
        // Lock Ordens em ordem ascendente (TreeSet) apos Carga e limpa estado de carregamento (volumes e itens)
        Set<Long> ordemIdsAsc = paradas.stream()
                .map(LogisticaCargaParada::getOrdemEntregaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new));
        for (Long oeId : ordemIdsAsc) {
            ordemRepository.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(oeId, empresaId, filialId)
                    .ifPresent(oe -> {
                        if (oe.getStatus() == OrdemEntregaStatus.CARREGADA) {
                            oe.setStatus(OrdemEntregaStatus.AGUARDANDO_CARREGAMENTO);
                            ordemRepository.save(oe);
                        }
                    });
        }
        if (!ordemIdsAsc.isEmpty()) {
            List<LogisticaOrdemVolume> volumes = ordemVolumeRepository
                    .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                            ordemIdsAsc, empresaId, filialId);
            List<LogisticaOrdemVolume> volsAtualizados = new ArrayList<>();
            for (LogisticaOrdemVolume v : volumes) {
                if (v.isCarregado() || v.getCarregadoEm() != null) {
                    v.setCarregado(false);
                    v.setCarregadoEm(null);
                    volsAtualizados.add(v);
                }
            }
            if (!volsAtualizados.isEmpty()) {
                ordemVolumeRepository.saveAll(volsAtualizados);
            }
            List<LogisticaOrdemEntregaItem> itens = ordemItemRepository
                    .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                            ordemIdsAsc, empresaId, filialId);
            List<LogisticaOrdemEntregaItem> itensAtualizados = new ArrayList<>();
            BigDecimal zero4 = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            for (LogisticaOrdemEntregaItem it : itens) {
                if (nvl(it.getQuantidadeCarregada()).signum() > 0) {
                    it.setQuantidadeCarregada(zero4);
                    itensAtualizados.add(it);
                }
            }
            if (!itensAtualizados.isEmpty()) {
                ordemItemRepository.saveAll(itensAtualizados);
            }
        }
        for (LogisticaCargaParada p : paradas) {
            p.setStatusParada(ParadaStatus.CANCELADA);
            p.setCarregada(false);
        }
        if (!paradas.isEmpty()) {
            cargaParadaRepository.saveAll(paradas);
        }

        tenantSupport.audit(
                "CANCELAR_CARGA_ROMANEIO",
                "LogisticaCarga",
                cargaId,
                "status=" + anterior,
                "status=CANCELADA",
                httpRequest,
                request.motivo().trim());
        return toResponse(carga, empresaId, filialId);
    }

    /**
     * Cenario 4: Romaneio consolidado por cliente (agrupa multi-pedidos/multi-ordens do mesmo cliente
     * preservando rastreio individual de vendaId/numeroVenda e documentos fiscais).
     */
    @Transactional(readOnly = true)
    public RomaneioConsolidadoClientesResponse gerarRomaneioConsolidadoClientes(
            Long cargaId, Long empresaId, Long filialId) {
        LogisticaCarga carga = requireCarga(cargaId, empresaId, filialId);
        List<LogisticaCargaParada> paradas = cargaParadaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaId, empresaId, filialId);

        List<Long> ordemIds = paradas.stream().map(LogisticaCargaParada::getOrdemEntregaId).toList();
        Map<Long, LogisticaOrdemEntrega> ordensMap = ordemIds.isEmpty()
                ? Map.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordemIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega, o -> o, (a, b) -> a));
        Map<Long, List<LogisticaOrdemEntregaItem>> itensByOrdem = ordemIds.isEmpty()
                ? Map.of()
                : ordemItemRepository.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordemIds, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaOrdemEntregaItem::getOrdemEntregaId));
        Map<Long, List<LogisticaOrdemDocumento>> docsByOrdem = ordemIds.isEmpty()
                ? Map.of()
                : ordemDocumentoRepository.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemDocumentoAsc(
                        ordemIds, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaOrdemDocumento::getOrdemEntregaId));

        Set<Long> allVendaIds = itensByOrdem.values().stream()
                .flatMap(List::stream)
                .map(LogisticaOrdemEntregaItem::getVendaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, String> numVendaMap = new LinkedHashMap<>();
        if (!allVendaIds.isEmpty()) {
            for (Venda v : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(allVendaIds, empresaId, filialId)) {
                numVendaMap.put(v.getIdVenda(), defaultStr(v.getNumeroVenda(), "#" + v.getIdVenda()));
            }
        }

        // Agrupa paradas por clienteId mantendo a ordem FIFO da primeira aparicao
        Map<Long, List<LogisticaCargaParada>> paradasPorCliente = new LinkedHashMap<>();
        for (LogisticaCargaParada p : paradas) {
            paradasPorCliente.computeIfAbsent(p.getClienteId(), k -> new ArrayList<>()).add(p);
        }

        List<RomaneioClienteGrupoResponse> grupos = new ArrayList<>();
        Set<Long> pedidosGlobais = new LinkedHashSet<>();

        for (Map.Entry<Long, List<LogisticaCargaParada>> entry : paradasPorCliente.entrySet()) {
            Long cliId = entry.getKey();
            List<LogisticaCargaParada> cliParadas = entry.getValue();
            LogisticaCargaParada primeira = cliParadas.get(0);
            LogisticaOrdemEntrega primeiraOrdem = ordensMap.get(primeira.getOrdemEntregaId());

            List<Long> cliOrdemIds = new ArrayList<>();
            List<String> cliNumOrdens = new ArrayList<>();
            Set<Long> cliVendaIds = new LinkedHashSet<>();
            Set<String> cliNumVendas = new LinkedHashSet<>();
            Set<String> cliDocsFiscais = new LinkedHashSet<>();
            BigDecimal cliPeso = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            BigDecimal cliVol = BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
            int cliVols = 0;

            Map<String, ItemConsolidadoAcc> itensAcc = new LinkedHashMap<>();

            for (LogisticaCargaParada p : cliParadas) {
                LogisticaOrdemEntrega oe = ordensMap.get(p.getOrdemEntregaId());
                if (oe == null) continue;
                cliOrdemIds.add(oe.getIdLogisticaOrdemEntrega());
                cliNumOrdens.add(oe.getNumeroOrdem());
                cliPeso = cliPeso.add(nvl(oe.getPesoTotalKg()));
                cliVol = cliVol.add(nvl(oe.getVolumeTotalM3()));
                cliVols += oe.getQuantidadeVolumes();

                for (LogisticaOrdemEntregaItem it : itensByOrdem.getOrDefault(oe.getIdLogisticaOrdemEntrega(), List.of())) {
                    String numV = numVendaMap.getOrDefault(it.getVendaId(), "#" + it.getVendaId());
                    cliVendaIds.add(it.getVendaId());
                    cliNumVendas.add(numV);
                    pedidosGlobais.add(it.getVendaId());

                    String key = it.getProdutoId() + "|" + defaultStr(it.getUnidadeMedida(), "UN");
                    ItemConsolidadoAcc acc = itensAcc.computeIfAbsent(key, k -> new ItemConsolidadoAcc(
                            it.getProdutoId(), it.getDescricaoProduto(), defaultStr(it.getUnidadeMedida(), "UN")));
                    acc.quantidade = acc.quantidade.add(nvl(it.getQuantidadeProgramada()));
                    acc.vendaIds.add(it.getVendaId());
                    acc.numerosVenda.add(numV);
                    if (it.isFragil()) acc.fragil = true;
                }

                for (LogisticaOrdemDocumento doc : docsByOrdem.getOrDefault(oe.getIdLogisticaOrdemEntrega(), List.of())) {
                    if (doc.getTipoDocumento() == TipoDocumentoOrdem.NFE
                            || doc.getTipoDocumento() == TipoDocumentoOrdem.NFCE
                            || doc.getTipoDocumento() == TipoDocumentoOrdem.DANFE) {
                        cliDocsFiscais.add(doc.getTipoDocumento() + " " + defaultStr(doc.getNumeroDocumento(), "-"));
                    }
                }
            }

            List<RomaneioClienteItemResponse> itensConsolidados = itensAcc.values().stream()
                    .map(a -> new RomaneioClienteItemResponse(
                            a.produtoId,
                            a.descricao,
                            a.unidade,
                            a.quantidade.setScale(4, RoundingMode.HALF_UP),
                            new ArrayList<>(a.vendaIds),
                            new ArrayList<>(a.numerosVenda),
                            a.fragil))
                    .toList();

            grupos.add(new RomaneioClienteGrupoResponse(
                    cliId,
                    primeiraOrdem != null ? defaultStr(primeiraOrdem.getClienteNome(), "Cliente #" + cliId) : "Cliente #" + cliId,
                    firstNonBlank(primeira.getEnderecoResumo(),
                            primeiraOrdem != null ? primeiraOrdem.getEnderecoEntregaResumo() : null),
                    primeira.getSequenciaEntregaFifo(),
                    cliOrdemIds,
                    cliNumOrdens,
                    new ArrayList<>(cliVendaIds),
                    new ArrayList<>(cliNumVendas),
                    new ArrayList<>(cliDocsFiscais),
                    cliPeso,
                    cliVol,
                    cliVols,
                    itensConsolidados));
        }

        String placa = carga.getVeiculoId() != null
                ? veiculoRepository.findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(carga.getVeiculoId(), empresaId, filialId)
                        .map(LogisticaVeiculo::getPlaca).orElse(null)
                : null;
        String motNome = carga.getMotoristaId() != null
                ? motoristaRepository.findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(carga.getMotoristaId(), empresaId, filialId)
                        .map(LogisticaMotorista::getNome).orElse(null)
                : null;

        return new RomaneioConsolidadoClientesResponse(
                carga.getIdLogisticaCarga(),
                carga.getNumeroRomaneio(),
                carga.getCodigoManifesto(),
                carga.getDataProgramada(),
                placa,
                motNome,
                grupos.size(),
                ordemIds.size(),
                pedidosGlobais.size(),
                carga.getPesoTotalKg(),
                carga.getVolumeTotalM3(),
                carga.getVolumesTotais(),
                grupos);
    }

    @Transactional
    public CargaResponse registrarReimpressaoPdf(
            Long cargaId,
            String tipoDocumento,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        LogisticaCarga carga = requireCargaLocked(cargaId, empresaId, filialId);
        int anterior = carga.getReimpressoesCount();
        carga.setReimpressoesCount(anterior + 1);
        cargaRepository.save(carga);

        tenantSupport.audit(
                "REIMPRESSAO_" + tipoDocumento,
                "LogisticaCarga",
                cargaId,
                "reimpressoesCount=" + anterior,
                "reimpressoesCount=" + carga.getReimpressoesCount(),
                httpRequest,
                "Emissao/reimpressao de PDF (" + tipoDocumento + ") da carga " + carga.getNumeroRomaneio());
        return toResponse(carga, empresaId, filialId);
    }

    // --- Regras de capacidade, conflitos e sequenciamento ---

    private void vincularOrdensNaCarga(
            LogisticaCarga carga,
            List<Long> ordemIdsInput,
            Long empresaId,
            Long filialId) {
        List<Long> idsUnicos = new ArrayList<>(new LinkedHashSet<>(ordemIdsInput));
        List<LogisticaCargaParada> existentes = new ArrayList<>(cargaParadaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        carga.getIdLogisticaCarga(), empresaId, filialId));
        Set<Long> jaNaCarga = existentes.stream().map(LogisticaCargaParada::getOrdemEntregaId).collect(Collectors.toSet());

        // 1. Lock ordenado por ordemId (TreeSet) ANTES de checar conflitos (elimina TOCTOU + deadlock)
        List<Long> novosOrdenados = new ArrayList<>(new TreeSet<>(idsUnicos));
        Map<Long, LogisticaOrdemEntrega> ordensLocked = new LinkedHashMap<>();
        for (Long oeId : novosOrdenados) {
            if (jaNaCarga.contains(oeId)) {
                continue;
            }
            LogisticaOrdemEntrega oe = ordemRepository
                    .findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(oeId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Ordem de entrega #" + oeId + " nao encontrada."));
            if (STATUS_ORDEM_INELEGIVEIS_CARGA.contains(oe.getStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Ordem #" + oe.getNumeroOrdem() + " com status " + oe.getStatus()
                                + " nao pode ser vinculada a uma carga.");
            }
            ordensLocked.put(oeId, oe);
        }

        // 2. Re-verifica conflito em outras cargas ativas APOS travar todas as Ordens
        if (!ordensLocked.isEmpty()) {
            List<LogisticaCargaParada> paradasOutras = cargaParadaRepository
                    .findByOrdemEntregaIdInAndEmpresaIdAndFilialId(ordensLocked.keySet(), empresaId, filialId);
            Set<Long> outrasCargaIds = paradasOutras.stream()
                    .map(LogisticaCargaParada::getCargaId)
                    .filter(cid -> !Objects.equals(cid, carga.getIdLogisticaCarga()))
                    .collect(Collectors.toSet());
            Map<Long, LogisticaCarga> outrasCargasAtivas = outrasCargaIds.isEmpty()
                    ? Map.of()
                    : cargaRepository.findByIdLogisticaCargaInAndEmpresaIdAndFilialId(outrasCargaIds, empresaId, filialId)
                            .stream()
                            .filter(c -> STATUS_ATIVOS.contains(c.getStatus()))
                            .collect(Collectors.toMap(LogisticaCarga::getIdLogisticaCarga, c -> c, (a, b) -> a));

            for (LogisticaCargaParada p : paradasOutras) {
                LogisticaCarga outra = outrasCargasAtivas.get(p.getCargaId());
                if (outra != null) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ordem de entrega #" + p.getOrdemEntregaId() + " ja esta alocada na carga ativa "
                                    + outra.getNumeroRomaneio() + ".");
                }
            }
        }

        // Mantem a ordem solicitada pelo usuario para sequencia FIFO inicial
        for (Long oeId : idsUnicos) {
            LogisticaOrdemEntrega oe = ordensLocked.get(oeId);
            if (oe == null) continue;
            LogisticaCargaParada p = new LogisticaCargaParada();
            p.setEmpresaId(empresaId);
            p.setFilialId(filialId);
            p.setCargaId(carga.getIdLogisticaCarga());
            p.setOrdemEntregaId(oeId);
            p.setClienteId(oe.getClienteId());
            p.setEnderecoResumo(oe.getEnderecoEntregaResumo());
            p.setPrioridade(100);
            p.setStatusParada(ParadaStatus.PENDENTE);
            p.setCarregada(false);
            existentes.add(p);
        }

        aplicarSequenciaFifoELifo(existentes);
        cargaParadaRepository.saveAll(existentes);
    }

    public static void aplicarSequenciaFifoELifo(List<LogisticaCargaParada> paradasEmOrdemFifo) {
        int total = paradasEmOrdemFifo.size();
        for (int i = 0; i < total; i++) {
            int fifo = i + 1;
            int lifo = total - fifo + 1;
            paradasEmOrdemFifo.get(i).setSequenciaEntregaFifo(fifo);
            paradasEmOrdemFifo.get(i).setOrdemCarregamentoLifo(lifo);
        }
    }

    private void recalcularEValidarCapacidade(
            LogisticaCarga carga,
            LogisticaVeiculo veiculo,
            boolean autorizarSobrecarga,
            String justificativaSobrecarga,
            Long empresaId,
            Long filialId,
            Long userId,
            HttpServletRequest httpRequest) {
        List<LogisticaCargaParada> paradas = cargaParadaRepository
                .findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        carga.getIdLogisticaCarga(), empresaId, filialId);
        recalcularTotaisSemBloqueio(carga, paradas, empresaId, filialId);

        if (veiculo == null) {
            return;
        }
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(LogisticaParametroFilial::new);

        AvaliacaoCapacidade av = avaliarCapacidade(carga, param);
        if (!av.excedida()) {
            carga.setSobrecargaAutorizada(false);
            carga.setSobrecargaJustificativa(null);
            carga.setSobrecargaAutorizadaPorUsuarioId(null);
            cargaRepository.save(carga);
            return;
        }

        if (!param.isBloquearSobrecargaVeiculo()) {
            carga.setSobrecargaAutorizada(true);
            carga.setSobrecargaJustificativa(firstNonBlank(justificativaSobrecarga, "Tolerancia habilitada por parametro filial"));
            carga.setSobrecargaAutorizadaPorUsuarioId(userId);
            cargaRepository.save(carga);
            return;
        }

        if (autorizarSobrecarga) {
            String just = trimToNull(justificativaSobrecarga);
            if (just == null || just.length() < 5) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Justificativa (minimo 5 caracteres) e obrigatoria para autorizar sobrecarga do veiculo.");
            }
            tenantSupport.requirePermission(
                    httpRequest,
                    ApexPermission.DISPATCH_AUTHORIZE,
                    "Logistica",
                    "autorizar sobrecarga de veiculo na carga");
            carga.setSobrecargaAutorizada(true);
            carga.setSobrecargaJustificativa(just);
            carga.setSobrecargaAutorizadaPorUsuarioId(userId);
            cargaRepository.save(carga);

            tenantSupport.audit(
                    "AUTORIZAR_SOBRECARGA_CARGA",
                    "LogisticaCarga",
                    carga.getIdLogisticaCarga(),
                    "capacidadePeso=" + carga.getCapacidadePesoUtilKg() + ",capacidadeVol=" + carga.getCapacidadeVolumeM3(),
                    "pesoAlocado=" + carga.getPesoTotalKg() + ",volAlocado=" + carga.getVolumeTotalM3()
                            + ",volumes=" + carga.getVolumesTotais() + ",motivo=" + av.detalhe(),
                    httpRequest,
                    just);
            return;
        }

        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Capacidade do veiculo " + veiculo.getPlaca() + " excedida: " + av.detalhe()
                        + ". Rebalanceie a carga ou informe autorizarSobrecarga=true com justificativa (requer DISPATCH_AUTHORIZE).");
    }

    private void recalcularTotaisSemBloqueio(
            LogisticaCarga carga, List<LogisticaCargaParada> paradas, Long empresaId, Long filialId) {
        if (paradas.isEmpty()) {
            carga.setPesoTotalKg(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
            carga.setVolumeTotalM3(BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP));
            carga.setVolumesTotais(0);
            cargaRepository.save(carga);
            return;
        }
        Set<Long> ordIds = paradas.stream().map(LogisticaCargaParada::getOrdemEntregaId).collect(Collectors.toSet());
        List<LogisticaOrdemEntrega> ordens = ordemRepository
                .findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordIds, empresaId, filialId);
        BigDecimal peso = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal vol = BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        int vols = 0;
        for (LogisticaOrdemEntrega o : ordens) {
            peso = peso.add(nvl(o.getPesoTotalKg()));
            vol = vol.add(nvl(o.getVolumeTotalM3()));
            vols += o.getQuantidadeVolumes();
        }
        carga.setPesoTotalKg(peso.setScale(4, RoundingMode.HALF_UP));
        carga.setVolumeTotalM3(vol.setScale(6, RoundingMode.HALF_UP));
        carga.setVolumesTotais(vols);
        cargaRepository.save(carga);
    }

    public static AvaliacaoCapacidade avaliarCapacidade(LogisticaCarga carga, LogisticaParametroFilial param) {
        BigDecimal tolPct = param != null && param.getToleranciaSobrecargaPct() != null
                ? param.getToleranciaSobrecargaPct().max(BigDecimal.ZERO)
                : BigDecimal.ZERO;
        BigDecimal fator = BigDecimal.ONE.add(tolPct.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP));

        List<String> excessos = new ArrayList<>();
        if (carga.getCapacidadePesoUtilKg() != null && carga.getCapacidadePesoUtilKg().signum() > 0) {
            BigDecimal limitePeso = carga.getCapacidadePesoUtilKg().multiply(fator).setScale(4, RoundingMode.HALF_UP);
            if (nvlStatic(carga.getPesoTotalKg()).compareTo(limitePeso) > 0) {
                excessos.add("peso " + carga.getPesoTotalKg().stripTrailingZeros().toPlainString()
                        + " kg > limite " + limitePeso.stripTrailingZeros().toPlainString() + " kg");
            }
        }
        if (carga.getCapacidadeVolumeM3() != null && carga.getCapacidadeVolumeM3().signum() > 0) {
            BigDecimal limiteVol = carga.getCapacidadeVolumeM3().multiply(fator).setScale(6, RoundingMode.HALF_UP);
            if (nvlStatic(carga.getVolumeTotalM3()).compareTo(limiteVol) > 0) {
                excessos.add("cubagem " + carga.getVolumeTotalM3().stripTrailingZeros().toPlainString()
                        + " m3 > limite " + limiteVol.stripTrailingZeros().toPlainString() + " m3");
            }
        }
        if (carga.getCapacidadeVolumesMax() > 0 && carga.getVolumesTotais() > carga.getCapacidadeVolumesMax()) {
            excessos.add("volumes " + carga.getVolumesTotais() + " > maximo " + carga.getCapacidadeVolumesMax());
        }
        return new AvaliacaoCapacidade(!excessos.isEmpty(), String.join("; ", excessos));
    }

    private void aplicarCapacidadeDoVeiculo(
            LogisticaCarga carga, LogisticaVeiculo veiculo, Integer overrideVolumesMax) {
        if (veiculo != null) {
            carga.setCapacidadePesoUtilKg(nvl(veiculo.getCapacidadePesoKg()).setScale(4, RoundingMode.HALF_UP));
            carga.setCapacidadeVolumeM3(nvl(veiculo.getCapacidadeVolumeM3()).setScale(6, RoundingMode.HALF_UP));
            int capVols = overrideVolumesMax != null && overrideVolumesMax >= 0
                    ? overrideVolumesMax
                    : Math.max(0, veiculo.getCapacidadePaletes());
            carga.setCapacidadeVolumesMax(capVols);
        } else if (overrideVolumesMax != null && overrideVolumesMax >= 0) {
            carga.setCapacidadeVolumesMax(overrideVolumesMax);
        }
    }

    private LogisticaVeiculo validarEObterVeiculo(
            Long veiculoId, Long ignorarCargaId, LocalDate dataProgramada, Long empresaId, Long filialId) {
        if (veiculoId == null) {
            return null;
        }
        LogisticaVeiculo v = veiculoRepository
                .findLockedByIdLogisticaVeiculoAndEmpresaIdAndFilialId(veiculoId, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Veiculo #" + veiculoId + " nao encontrado."));
        if (!v.isAtivo() || (v.getStatus() != null && STATUS_RECURSO_BLOQUEADO.contains(v.getStatus().toUpperCase(Locale.ROOT)))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Veiculo " + v.getPlaca() + " esta indisponivel (ativo=" + v.isAtivo() + ", status=" + v.getStatus() + ").");
        }
        // Anti-conflito simultaneo: mesma data ativa OU em transito
        List<LogisticaCarga> conflitosData = cargaRepository
                .findByEmpresaIdAndFilialIdAndVeiculoIdAndDataProgramadaAndStatusIn(
                        empresaId, filialId, veiculoId, dataProgramada, STATUS_ATIVOS);
        for (LogisticaCarga c : conflitosData) {
            if (!Objects.equals(c.getIdLogisticaCarga(), ignorarCargaId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Veiculo " + v.getPlaca() + " ja alocado na carga ativa " + c.getNumeroRomaneio()
                                + " para a data " + dataProgramada + ".");
            }
        }
        List<LogisticaCarga> emTransito = cargaRepository
                .findByEmpresaIdAndFilialIdAndVeiculoIdAndStatusIn(
                        empresaId, filialId, veiculoId, List.of(CargaStatus.EM_TRANSITO));
        for (LogisticaCarga c : emTransito) {
            if (!Objects.equals(c.getIdLogisticaCarga(), ignorarCargaId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Veiculo " + v.getPlaca() + " encontra-se EM_TRANSITO na carga " + c.getNumeroRomaneio() + ".");
            }
        }
        return v;
    }

    private LogisticaMotorista validarEObterMotorista(
            Long motoristaId, Long ignorarCargaId, LocalDate dataProgramada, Long empresaId, Long filialId) {
        if (motoristaId == null) {
            return null;
        }
        LogisticaMotorista m = motoristaRepository
                .findLockedByIdLogisticaMotoristaAndEmpresaIdAndFilialId(motoristaId, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Motorista #" + motoristaId + " nao encontrado."));
        if (!m.isAtivo() || (m.getStatus() != null && STATUS_RECURSO_BLOQUEADO.contains(m.getStatus().toUpperCase(Locale.ROOT)))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Motorista " + m.getNome() + " esta indisponivel (status=" + m.getStatus() + ").");
        }
        if (m.getValidadeCnh() != null && m.getValidadeCnh().isBefore(dataProgramada)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "CNH do motorista " + m.getNome() + " vencida em " + m.getValidadeCnh() + ".");
        }
        List<LogisticaCarga> conflitosData = cargaRepository
                .findByEmpresaIdAndFilialIdAndMotoristaIdAndDataProgramadaAndStatusIn(
                        empresaId, filialId, motoristaId, dataProgramada, STATUS_ATIVOS);
        for (LogisticaCarga c : conflitosData) {
            if (!Objects.equals(c.getIdLogisticaCarga(), ignorarCargaId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Motorista " + m.getNome() + " ja alocado na carga ativa " + c.getNumeroRomaneio()
                                + " para a data " + dataProgramada + ".");
            }
        }
        List<LogisticaCarga> emTransito = cargaRepository
                .findByEmpresaIdAndFilialIdAndMotoristaIdAndStatusIn(
                        empresaId, filialId, motoristaId, List.of(CargaStatus.EM_TRANSITO));
        for (LogisticaCarga c : emTransito) {
            if (!Objects.equals(c.getIdLogisticaCarga(), ignorarCargaId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Motorista " + m.getNome() + " encontra-se EM_TRANSITO na carga " + c.getNumeroRomaneio() + ".");
            }
        }
        return m;
    }

    private void validarRotaERegiao(Long rotaId, Long regiaoId, Long empresaId, Long filialId) {
        if (rotaId != null) {
            rotaRepository.findByIdLogisticaRotaAndEmpresaIdAndFilialId(rotaId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Rota #" + rotaId + " nao encontrada."));
        }
        if (regiaoId != null) {
            regiaoRepository.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(regiaoId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Regiao #" + regiaoId + " nao encontrada."));
        }
    }

    private List<LogisticaAjudante> validarEObterAjudantes(List<Long> ajudanteIds, Long empresaId, Long filialId) {
        if (ajudanteIds == null || ajudanteIds.isEmpty()) {
            return List.of();
        }
        List<LogisticaAjudante> result = new ArrayList<>();
        Set<Long> unicos = new LinkedHashSet<>(ajudanteIds);
        for (Long id : unicos) {
            if (id == null) continue;
            LogisticaAjudante aj = ajudanteRepository
                    .findByIdLogisticaAjudanteAndEmpresaIdAndFilialId(id, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Ajudante #" + id + " nao encontrado."));
            if (!aj.isAtivo()) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Ajudante " + aj.getNome() + " esta inativo.");
            }
            result.add(aj);
        }
        return result;
    }

    private void salvarAjudantes(LogisticaCarga carga, List<LogisticaAjudante> ajudantes) {
        List<LogisticaCargaAjudante> links = new ArrayList<>(ajudantes.size());
        for (LogisticaAjudante aj : ajudantes) {
            LogisticaCargaAjudante link = new LogisticaCargaAjudante();
            link.setEmpresaId(carga.getEmpresaId());
            link.setFilialId(carga.getFilialId());
            link.setCargaId(carga.getIdLogisticaCarga());
            link.setAjudanteId(aj.getIdLogisticaAjudante());
            links.add(link);
        }
        if (!links.isEmpty()) {
            cargaAjudanteRepository.saveAll(links);
        }
    }

    private void validarEditavelPreSaida(LogisticaCarga carga, String acao) {
        if (carga.getStatus() != CargaStatus.PLANEJADA && carga.getStatus() != CargaStatus.EM_CARREGAMENTO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel " + acao + " quando a carga esta em status " + carga.getStatus() + ".");
        }
    }

    public LogisticaCarga requireCarga(Long id, Long empresaId, Long filialId) {
        return cargaRepository.findByIdLogisticaCargaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Carga/romaneio nao encontrado."));
    }

    public LogisticaCarga requireCargaLocked(Long id, Long empresaId, Long filialId) {
        return cargaRepository.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Carga/romaneio nao encontrado."));
    }

    public Map<Long, CargaResponse> toResponses(List<LogisticaCarga> cargas, Long empresaId, Long filialId) {
        if (cargas == null || cargas.isEmpty()) {
            return Map.of();
        }
        List<Long> cargaIds = cargas.stream().map(LogisticaCarga::getIdLogisticaCarga).toList();
        Set<Long> veicIds = cargas.stream().map(LogisticaCarga::getVeiculoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> motIds = cargas.stream().map(LogisticaCarga::getMotoristaId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> rotaIds = cargas.stream().map(LogisticaCarga::getRotaId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> regIds = cargas.stream().map(LogisticaCarga::getRegiaoId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, LogisticaVeiculo> veicMap = veicIds.isEmpty()
                ? Map.of()
                : veiculoRepository.findByIdLogisticaVeiculoInAndEmpresaIdAndFilialId(veicIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaVeiculo::getIdLogisticaVeiculo, v -> v, (a, b) -> a));
        Map<Long, LogisticaMotorista> motMap = motIds.isEmpty()
                ? Map.of()
                : motoristaRepository.findByIdLogisticaMotoristaInAndEmpresaIdAndFilialId(motIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaMotorista::getIdLogisticaMotorista, m -> m, (a, b) -> a));
        Map<Long, LogisticaRota> rotaMap = rotaIds.isEmpty()
                ? Map.of()
                : rotaRepository.findByIdLogisticaRotaInAndEmpresaIdAndFilialId(rotaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaRota::getIdLogisticaRota, r -> r, (a, b) -> a));
        Map<Long, LogisticaRegiaoEntrega> regMap = regIds.isEmpty()
                ? Map.of()
                : regiaoRepository.findByIdLogisticaRegiaoEntregaInAndEmpresaIdAndFilialId(regIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaRegiaoEntrega::getIdLogisticaRegiaoEntrega, r -> r, (a, b) -> a));

        List<LogisticaCargaAjudante> allAjLinks = cargaAjudanteRepository
                .findByCargaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaCargaAjudanteAsc(cargaIds, empresaId, filialId);
        Map<Long, List<LogisticaCargaAjudante>> ajLinksByCarga = allAjLinks.stream()
                .collect(Collectors.groupingBy(LogisticaCargaAjudante::getCargaId));
        Set<Long> ajIds = allAjLinks.stream().map(LogisticaCargaAjudante::getAjudanteId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, LogisticaAjudante> ajMap = ajIds.isEmpty()
                ? Map.of()
                : ajudanteRepository.findByIdLogisticaAjudanteInAndEmpresaIdAndFilialId(ajIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaAjudante::getIdLogisticaAjudante, a -> a, (a, b) -> a));

        List<LogisticaCargaParada> allParadas = cargaParadaRepository
                .findByCargaIdInAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaIds, empresaId, filialId);
        Map<Long, List<LogisticaCargaParada>> paradasByCarga = allParadas.stream()
                .collect(Collectors.groupingBy(LogisticaCargaParada::getCargaId));
        Set<Long> allOrdemIds = allParadas.stream().map(LogisticaCargaParada::getOrdemEntregaId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, LogisticaOrdemEntrega> ordensMap = allOrdemIds.isEmpty()
                ? Map.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(allOrdemIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega, o -> o, (a, b) -> a));
        Map<Long, List<Long>> vendasByOrdem = allOrdemIds.isEmpty()
                ? Map.of()
                : ordemItemRepository.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        allOrdemIds, empresaId, filialId)
                        .stream()
                        .collect(Collectors.groupingBy(
                                LogisticaOrdemEntregaItem::getOrdemEntregaId,
                                Collectors.mapping(LogisticaOrdemEntregaItem::getVendaId,
                                        Collectors.collectingAndThen(Collectors.toCollection(LinkedHashSet::new), ArrayList::new))));

        Map<Long, List<LogisticaCarregamentoRegistro>> regsByCarga = carregamentoRepository
                .findByCargaIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAscIdLogisticaCarregamentoRegistroAsc(
                        cargaIds, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(LogisticaCarregamentoRegistro::getCargaId));

        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(LogisticaParametroFilial::new);

        Map<Long, CargaResponse> map = new LinkedHashMap<>();
        for (LogisticaCarga c : cargas) {
            Long cid = c.getIdLogisticaCarga();
            map.put(cid, buildCargaResponse(
                    c,
                    c.getVeiculoId() != null ? veicMap.get(c.getVeiculoId()) : null,
                    c.getMotoristaId() != null ? motMap.get(c.getMotoristaId()) : null,
                    c.getRotaId() != null ? rotaMap.get(c.getRotaId()) : null,
                    c.getRegiaoId() != null ? regMap.get(c.getRegiaoId()) : null,
                    ajLinksByCarga.getOrDefault(cid, List.of()),
                    ajMap,
                    paradasByCarga.getOrDefault(cid, List.of()),
                    ordensMap,
                    vendasByOrdem,
                    regsByCarga.getOrDefault(cid, List.of()),
                    param));
        }
        return map;
    }

    public CargaResponse toResponse(LogisticaCarga c, Long empresaId, Long filialId) {
        return toResponses(List.of(c), empresaId, filialId).get(c.getIdLogisticaCarga());
    }

    private CargaResponse buildCargaResponse(
            LogisticaCarga c,
            LogisticaVeiculo veic,
            LogisticaMotorista mot,
            LogisticaRota rota,
            LogisticaRegiaoEntrega reg,
            List<LogisticaCargaAjudante> ajLinks,
            Map<Long, LogisticaAjudante> ajMap,
            List<LogisticaCargaParada> paradas,
            Map<Long, LogisticaOrdemEntrega> ordensMap,
            Map<Long, List<Long>> vendasByOrdem,
            List<LogisticaCarregamentoRegistro> regs,
            LogisticaParametroFilial param) {
        Long cargaId = c.getIdLogisticaCarga();
        List<CargaAjudanteResponse> ajudantesResp = new ArrayList<>(ajLinks.size());
        for (LogisticaCargaAjudante l : ajLinks) {
            LogisticaAjudante aj = ajMap.get(l.getAjudanteId());
            ajudantesResp.add(new CargaAjudanteResponse(
                    l.getIdLogisticaCargaAjudante(),
                    l.getAjudanteId(),
                    aj != null ? aj.getNome() : "Ajudante #" + l.getAjudanteId(),
                    aj != null ? aj.getTelefone() : null));
        }

        List<CargaParadaResponse> paradasResp = paradas.stream()
                .map(p -> {
                    LogisticaOrdemEntrega oe = ordensMap.get(p.getOrdemEntregaId());
                    return new CargaParadaResponse(
                            p.getIdLogisticaCargaParada(),
                            p.getOrdemEntregaId(),
                            oe != null ? oe.getNumeroOrdem() : "#" + p.getOrdemEntregaId(),
                            oe != null ? oe.getStatus() : null,
                            p.getSequenciaEntregaFifo(),
                            p.getOrdemCarregamentoLifo(),
                            p.getClienteId(),
                            oe != null ? oe.getClienteNome() : null,
                            p.getEnderecoResumo(),
                            p.getHorarioPrevisto(),
                            p.getPrioridade(),
                            p.getStatusParada(),
                            p.isCarregada(),
                            oe != null ? oe.getPesoTotalKg() : BigDecimal.ZERO,
                            oe != null ? oe.getVolumeTotalM3() : BigDecimal.ZERO,
                            oe != null ? oe.getQuantidadeVolumes() : 0,
                            vendasByOrdem.getOrDefault(p.getOrdemEntregaId(), List.of()),
                            p.getChegadaEm(),
                            p.getConcluidaEm());
                })
                .toList();

        List<CarregamentoRegistroResponse> regsResp = regs.stream()
                .map(r -> new CarregamentoRegistroResponse(
                        r.getIdLogisticaCarregamentoRegistro(),
                        r.getOrdemEntregaId(),
                        r.getVolumeId(),
                        r.getProdutoId(),
                        r.getCodigoBarrasLido(),
                        r.getQuantidadeCarregada(),
                        r.getDivergencia(),
                        r.getObservacao(),
                        r.getOperadorUsuarioId(),
                        r.getIniciadoEm(),
                        r.getConcluidoEm(),
                        r.getIdempotencyKey()))
                .toList();

        AvaliacaoCapacidade av = avaliarCapacidade(c, param);

        CapacidadeResumoResponse capResp = new CapacidadeResumoResponse(
                c.getPesoTotalKg(),
                c.getCapacidadePesoUtilKg(),
                calcularPercentual(c.getPesoTotalKg(), c.getCapacidadePesoUtilKg()),
                c.getVolumeTotalM3(),
                c.getCapacidadeVolumeM3(),
                calcularPercentual(c.getVolumeTotalM3(), c.getCapacidadeVolumeM3()),
                c.getVolumesTotais(),
                c.getCapacidadeVolumesMax(),
                av.excedida(),
                c.isSobrecargaAutorizada(),
                c.getSobrecargaJustificativa(),
                c.getSobrecargaAutorizadaPorUsuarioId());

        return new CargaResponse(
                cargaId,
                c.getEmpresaId(),
                c.getFilialId(),
                c.getNumeroRomaneio(),
                c.getCodigoManifesto(),
                c.getStatus(),
                c.getVeiculoId(),
                veic != null ? veic.getPlaca() : null,
                veic != null ? veic.getModelo() : null,
                c.getMotoristaId(),
                mot != null ? mot.getNome() : null,
                mot != null ? mot.getCnh() : null,
                c.getRotaId(),
                rota != null ? rota.getNome() : null,
                c.getRegiaoId(),
                reg != null ? reg.getNome() : null,
                c.getDataProgramada(),
                c.getHorarioPrevistoSaida(),
                capResp,
                c.getReimpressoesCount(),
                c.getSaidaEm(),
                c.getSaidaAutorizadaPorUsuarioId(),
                c.getEncerradaEm(),
                c.getObservacoes(),
                c.getCriadoPor(),
                c.getCriadoEm(),
                c.getVersion(),
                ajudantesResp,
                paradasResp,
                regsResp);
    }

    private BigDecimal calcularPercentual(BigDecimal usado, BigDecimal cap) {
        if (cap == null || cap.signum() <= 0 || usado == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return usado.multiply(new BigDecimal("100")).divide(cap, 2, RoundingMode.HALF_UP);
    }

    private String gerarCodigo(String prefix) {
        return prefix + "-" + LocalDate.now().toString().replace("-", "") + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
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

    private static BigDecimal nvlStatic(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private String defaultStr(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s.trim();
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return null;
    }

    public record AvaliacaoCapacidade(boolean excedida, String detalhe) {
    }

    private static final class ItemConsolidadoAcc {
        final Long produtoId;
        final String descricao;
        final String unidade;
        BigDecimal quantidade = BigDecimal.ZERO;
        final Set<Long> vendaIds = new LinkedHashSet<>();
        final Set<String> numerosVenda = new LinkedHashSet<>();
        boolean fragil = false;

        ItemConsolidadoAcc(Long produtoId, String descricao, String unidade) {
            this.produtoId = produtoId;
            this.descricao = descricao;
            this.unidade = unidade;
        }
    }
}
