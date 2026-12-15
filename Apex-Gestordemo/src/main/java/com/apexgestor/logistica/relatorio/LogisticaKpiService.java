package com.apexgestor.logistica.relatorio;

import Model.Filial;
import Model.Usuario;
import Model.Venda;
import Repository.FilialRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotorista;
import com.apexgestor.logistica.cadastro.LogisticaMotoristaRepository;
import com.apexgestor.logistica.cadastro.LogisticaRegiaoEntrega;
import com.apexgestor.logistica.cadastro.LogisticaRegiaoEntregaRepository;
import com.apexgestor.logistica.cadastro.LogisticaVeiculo;
import com.apexgestor.logistica.cadastro.LogisticaVeiculoRepository;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.LogisticaCargaParadaRepository;
import com.apexgestor.logistica.carga.LogisticaCargaRepository;
import com.apexgestor.logistica.carga.LogisticaCarregamentoRegistro;
import com.apexgestor.logistica.carga.LogisticaCarregamentoRegistroRepository;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.ocorrencia.LogisticaOcorrencia;
import com.apexgestor.logistica.ocorrencia.LogisticaOcorrenciaRepository;
import com.apexgestor.logistica.ocorrencia.StatusOcorrenciaLogistica;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos.*;
import com.apexgestor.logistica.separacao.ConferenciaStatus;
import com.apexgestor.logistica.separacao.LogisticaConferencia;
import com.apexgestor.logistica.separacao.LogisticaConferenciaRepository;
import com.apexgestor.logistica.separacao.LogisticaDivergenciaSeparacao;
import com.apexgestor.logistica.separacao.LogisticaDivergenciaSeparacaoRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItem;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItemRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLote;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLoteRepository;
import com.apexgestor.logistica.separacao.SeparacaoStatus;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntrega;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntregaRepository;
import com.apexgestor.logistica.transporte.TipoEntregaPod;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogisticaKpiService {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final Set<OrdemEntregaStatus> STATUS_FINAIS_ORDEM = EnumSet.of(
            OrdemEntregaStatus.ENTREGUE,
            OrdemEntregaStatus.CANCELADA);

    private final LogisticaAnaliticoRepository analiticoRepository;
    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository ordemItemRepository;
    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaCargaParadaRepository paradaRepository;
    private final LogisticaCarregamentoRegistroRepository carregamentoRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaSeparacaoLoteRepository separacaoLoteRepository;
    private final LogisticaSeparacaoItemRepository separacaoItemRepository;
    private final LogisticaConferenciaRepository conferenciaRepository;
    private final LogisticaDivergenciaSeparacaoRepository divergenciaRepository;
    private final LogisticaComprovanteEntregaRepository comprovanteRepository;
    private final LogisticaOcorrenciaRepository ocorrenciaRepository;
    private final LogisticaMotoristaRepository motoristaRepository;
    private final LogisticaVeiculoRepository veiculoRepository;
    private final LogisticaRegiaoEntregaRepository regiaoRepository;
    private final VendaRepository vendaRepository;
    private final FilialRepository filialRepository;
    private final UsuarioRepository usuarioRepository;

    public LogisticaKpiService(
            LogisticaAnaliticoRepository analiticoRepository,
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository ordemItemRepository,
            LogisticaCargaRepository cargaRepository,
            LogisticaCargaParadaRepository paradaRepository,
            LogisticaCarregamentoRegistroRepository carregamentoRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaSeparacaoLoteRepository separacaoLoteRepository,
            LogisticaSeparacaoItemRepository separacaoItemRepository,
            LogisticaConferenciaRepository conferenciaRepository,
            LogisticaDivergenciaSeparacaoRepository divergenciaRepository,
            LogisticaComprovanteEntregaRepository comprovanteRepository,
            LogisticaOcorrenciaRepository ocorrenciaRepository,
            LogisticaMotoristaRepository motoristaRepository,
            LogisticaVeiculoRepository veiculoRepository,
            LogisticaRegiaoEntregaRepository regiaoRepository,
            VendaRepository vendaRepository,
            FilialRepository filialRepository,
            UsuarioRepository usuarioRepository) {
        this.analiticoRepository = analiticoRepository;
        this.ordemRepository = ordemRepository;
        this.ordemItemRepository = ordemItemRepository;
        this.cargaRepository = cargaRepository;
        this.paradaRepository = paradaRepository;
        this.carregamentoRepository = carregamentoRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.separacaoLoteRepository = separacaoLoteRepository;
        this.separacaoItemRepository = separacaoItemRepository;
        this.conferenciaRepository = conferenciaRepository;
        this.divergenciaRepository = divergenciaRepository;
        this.comprovanteRepository = comprovanteRepository;
        this.ocorrenciaRepository = ocorrenciaRepository;
        this.motoristaRepository = motoristaRepository;
        this.veiculoRepository = veiculoRepository;
        this.regiaoRepository = regiaoRepository;
        this.vendaRepository = vendaRepository;
        this.filialRepository = filialRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public DashboardLogisticaResponse gerarDashboard(
            LocalDate dataInicioParam,
            LocalDate dataFimParam,
            Long empresaId,
            Long filialId) {
        LocalDate hoje = LocalDate.now();
        LocalDate dataInicio = dataInicioParam != null ? dataInicioParam : hoje.minusDays(30);
        LocalDate dataFim = dataFimParam != null ? dataFimParam : hoje.plusDays(7);
        LocalDateTime inicioDt = dataInicio.atStartOfDay();
        LocalDateTime fimDt = dataFim.atTime(23, 59, 59);

        List<LogisticaOrdemEntrega> ordens = buscarOrdensPeriodo(empresaId, filialId, dataInicio, dataFim);
        List<LogisticaCarga> cargas = buscarCargasPeriodo(empresaId, filialId, dataInicio, dataFim);
        List<LogisticaSeparacaoLote> lotes = buscarLotesPeriodo(empresaId, filialId, inicioDt, fimDt);
        List<LogisticaAgendamento> agendamentos = agendamentoRepository
                .findByEmpresaIdAndFilialIdAndDataAgendadaBetweenOrderByDataAgendadaAscCriadoEmAsc(
                        empresaId, filialId, dataInicio, dataFim);
        List<LogisticaOcorrencia> ocorrencias = buscarOcorrenciasPeriodo(empresaId, filialId, inicioDt, fimDt);

        List<Long> ordemIds = ordens.stream().map(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega).toList();
        Map<Long, LogisticaComprovanteEntrega> podPorOrdem = carregarUltimoPodPorOrdem(ordemIds, empresaId, filialId);

        long cntHoje = 0;
        long cntProximosDias = 0;
        long cntAtrasadas = 0;
        long cntAguardandoCarregamento = 0;
        long cntProntasExpedicao = 0;
        long cntEmTransito = 0;
        long cntConcluidas = 0;
        long cntParciais = 0;
        long cntCanceladas = 0;
        long cntIntegrais = 0;
        long cntNaoCanceladas = 0;
        long cntEmSeparacaoOrdens = 0;

        for (LogisticaOrdemEntrega o : ordens) {
            OrdemEntregaStatus st = o.getStatus();
            if (st == OrdemEntregaStatus.CANCELADA) {
                cntCanceladas++;
                continue;
            }
            cntNaoCanceladas++;
            if (hoje.equals(o.getDataProgramada())) {
                cntHoje++;
            } else if (o.getDataProgramada() != null && o.getDataProgramada().isAfter(hoje) && !STATUS_FINAIS_ORDEM.contains(st)) {
                cntProximosDias++;
            }

            LogisticaComprovanteEntrega pod = podPorOrdem.get(o.getIdLogisticaOrdemEntrega());
            boolean atrasada = isOrdemAtrasada(o, pod, hoje);
            if (atrasada) {
                cntAtrasadas++;
            }

            switch (st) {
                case EM_SEPARACAO -> cntEmSeparacaoOrdens++;
                case SEPARADA, AGUARDANDO_CARREGAMENTO -> cntAguardandoCarregamento++;
                case CARREGADA -> cntProntasExpedicao++;
                case EM_TRANSPORTE, CHEGADA_DESTINO -> cntEmTransito++;
                case ENTREGUE -> {
                    cntConcluidas++;
                    if (pod == null || pod.getTipoEntrega() == TipoEntregaPod.INTEGRAL) {
                        cntIntegrais++;
                    }
                }
                case PARCIALMENTE_ENTREGUE -> cntParciais++;
                default -> {
                }
            }
        }

        long cntAguardandoSeparacao = agendamentos.stream()
                .filter(a -> a.getStatus() == AgendamentoStatus.AGENDADO
                        || a.getStatus() == AgendamentoStatus.REAGENDADO)
                .count();
        long cntLotesAguardando = lotes.stream()
                .filter(l -> l.getStatus() == SeparacaoStatus.AGUARDANDO_SEPARACAO
                        || l.getStatus() == SeparacaoStatus.AGUARDANDO_LIBERACAO)
                .count();
        cntAguardandoSeparacao = Math.max(cntAguardandoSeparacao, cntLotesAguardando);

        long cntEmSeparacao = Math.max(
                cntEmSeparacaoOrdens,
                lotes.stream().filter(l -> l.getStatus() == SeparacaoStatus.EM_SEPARACAO
                        || l.getStatus() == SeparacaoStatus.SEPARACAO_PARCIAL).count());

        long cntAguardandoConferencia = lotes.stream()
                .filter(l -> l.getStatus() == SeparacaoStatus.AGUARDANDO_CONFERENCIA)
                .count();

        long cntComOcorrencia = ocorrencias.stream()
                .filter(oc -> oc.getStatus() == StatusOcorrenciaLogistica.ABERTA
                        || oc.getStatus() == StatusOcorrenciaLogistica.EM_TRATAMENTO)
                .count();

        long cntPedidosSemAgendamento = analiticoRepository
                .contarPedidosSemAgendamento(empresaId, filialId, inicioDt, fimDt)
                .total();

        long cntPrioritariasLotes = lotes.stream()
                .filter(l -> l.getStatus() != SeparacaoStatus.CANCELADA && l.getPrioridade() < 100)
                .count();
        List<Long> cargaIds = cargas.stream().map(LogisticaCarga::getIdLogisticaCarga).toList();
        List<LogisticaCargaParada> paradasCargas = cargaIds.isEmpty()
                ? List.of()
                : paradaRepository.findByCargaIdInAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaIds, empresaId, filialId);
        long cntPrioritariasParadas = paradasCargas.stream().filter(p -> p.getPrioridade() < 100).count();
        long cntPrioritarias = cntPrioritariasLotes + cntPrioritariasParadas;

        ContadoresDashboardDto contadores = new ContadoresDashboardDto(
                cntHoje,
                cntProximosDias,
                cntAtrasadas,
                cntAguardandoSeparacao,
                cntEmSeparacao,
                cntAguardandoConferencia,
                cntAguardandoCarregamento,
                cntProntasExpedicao,
                cntEmTransito,
                cntConcluidas,
                cntParciais,
                cntComOcorrencia,
                cntCanceladas,
                cntPedidosSemAgendamento,
                cntPrioritarias);

        // Series graficas via LogisticaAnaliticoRepository
        List<SeriePontoDto> porDia = analiticoRepository
                .contarOrdensPorDia(empresaId, filialId, dataInicio, dataFim, OrdemEntregaStatus.CANCELADA)
                .stream()
                .map(d -> new SeriePontoDto(
                        d.data() != null ? d.data().toString() : "SEM_DATA",
                        d.data() != null ? d.data().toString() : "Sem data",
                        d.quantidade()))
                .toList();

        List<SeriePontoDto> porPeriodo = analiticoRepository
                .contarOrdensPorPeriodoJanela(empresaId, filialId, dataInicio, dataFim, OrdemEntregaStatus.CANCELADA)
                .stream()
                .map(r -> new SeriePontoDto(r.chave(), r.chave(), r.quantidade()))
                .toList();

        List<IdContagemResumo> filialCounts = analiticoRepository
                .contarOrdensPorFilial(empresaId, dataInicio, dataFim, OrdemEntregaStatus.CANCELADA);
        Map<Long, String> filialNomes = filialCounts.isEmpty()
                ? Map.of()
                : filialRepository.findAllById(filialCounts.stream().map(IdContagemResumo::id).toList())
                        .stream().collect(Collectors.toMap(Filial::getIdFilial, Filial::getNome, (a, b) -> a));
        List<SeriePontoDto> porFilial = filialCounts.stream()
                .map(r -> new SeriePontoDto(String.valueOf(r.id()),
                        filialNomes.getOrDefault(r.id(), "Filial #" + r.id()), r.quantidade()))
                .toList();

        List<IdContagemResumo> motCounts = analiticoRepository
                .contarEntregasPorMotorista(empresaId, filialId, dataInicio, dataFim, CargaStatus.CANCELADA);
        Map<Long, String> motNomes = motCounts.isEmpty()
                ? Map.of()
                : motoristaRepository.findByIdLogisticaMotoristaInAndEmpresaIdAndFilialId(
                        motCounts.stream().map(IdContagemResumo::id).toList(), empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaMotorista::getIdLogisticaMotorista, LogisticaMotorista::getNome, (a, b) -> a));
        List<SeriePontoDto> porMotorista = motCounts.stream()
                .map(r -> new SeriePontoDto(String.valueOf(r.id()),
                        motNomes.getOrDefault(r.id(), "Motorista #" + r.id()), r.quantidade()))
                .toList();

        List<IdContagemResumo> veicCounts = analiticoRepository
                .contarEntregasPorVeiculo(empresaId, filialId, dataInicio, dataFim, CargaStatus.CANCELADA);
        Map<Long, String> veicPlacas = veicCounts.isEmpty()
                ? Map.of()
                : veiculoRepository.findByIdLogisticaVeiculoInAndEmpresaIdAndFilialId(
                        veicCounts.stream().map(IdContagemResumo::id).toList(), empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaVeiculo::getIdLogisticaVeiculo, LogisticaVeiculo::getPlaca, (a, b) -> a));
        List<SeriePontoDto> porVeiculo = veicCounts.stream()
                .map(r -> new SeriePontoDto(String.valueOf(r.id()),
                        veicPlacas.getOrDefault(r.id(), "Veiculo #" + r.id()), r.quantidade()))
                .toList();

        List<IdContagemResumo> regCounts = analiticoRepository
                .contarOrdensPorRegiao(empresaId, filialId, dataInicio, dataFim, OrdemEntregaStatus.CANCELADA);
        Map<Long, String> regNomes = regCounts.isEmpty()
                ? Map.of()
                : regiaoRepository.findByIdLogisticaRegiaoEntregaInAndEmpresaIdAndFilialId(
                        regCounts.stream().map(IdContagemResumo::id).toList(), empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaRegiaoEntrega::getIdLogisticaRegiaoEntrega, LogisticaRegiaoEntrega::getNome, (a, b) -> a));
        List<SeriePontoDto> porRegiao = regCounts.stream()
                .map(r -> new SeriePontoDto(String.valueOf(r.id()),
                        regNomes.getOrDefault(r.id(), "Regiao #" + r.id()), r.quantidade()))
                .toList();

        SeriesDashboardDto series = new SeriesDashboardDto(
                porDia, porPeriodo, porFilial, porMotorista, porVeiculo, porRegiao);

        PercentuaisDashboardDto percentuais = new PercentuaisDashboardDto(
                percentual(cntConcluidas, cntNaoCanceladas),
                percentual(cntAtrasadas, cntNaoCanceladas),
                percentual(cntIntegrais, cntNaoCanceladas),
                percentual(cntParciais, cntNaoCanceladas));

        // Tempos medios
        TemposMediosDashboardDto temposMedios = calcularTemposMediosDashboard(
                ordens, podPorOrdem, lotes, cargas, cargaIds, empresaId, filialId);

        return new DashboardLogisticaResponse(dataInicio, dataFim, contadores, series, percentuais, temposMedios);
    }

    @Transactional(readOnly = true)
    public IndicadoresLogisticaResponse calcularIndicadores(
            LocalDate dataInicioParam,
            LocalDate dataFimParam,
            Long empresaId,
            Long filialId) {
        LocalDate hoje = LocalDate.now();
        LocalDate dataInicio = dataInicioParam != null ? dataInicioParam : hoje.minusDays(30);
        LocalDate dataFim = dataFimParam != null ? dataFimParam : hoje;
        LocalDateTime inicioDt = dataInicio.atStartOfDay();
        LocalDateTime fimDt = dataFim.atTime(23, 59, 59);

        List<LogisticaOrdemEntrega> todasOrdens = buscarOrdensPeriodo(empresaId, filialId, dataInicio, dataFim);
        long canceladasExcluidas = todasOrdens.stream()
                .filter(o -> o.getStatus() == OrdemEntregaStatus.CANCELADA)
                .count();
        List<LogisticaOrdemEntrega> ordensConsideradas = todasOrdens.stream()
                .filter(o -> o.getStatus() != OrdemEntregaStatus.CANCELADA)
                .toList();
        long totalConsideradas = ordensConsideradas.size();

        List<Long> ordIds = ordensConsideradas.stream().map(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega).toList();
        Map<Long, List<LogisticaOrdemEntregaItem>> itensByOrdem = ordIds.isEmpty()
                ? Map.of()
                : ordemItemRepository.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
                        ordIds, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaOrdemEntregaItem::getOrdemEntregaId));
        Map<Long, LogisticaComprovanteEntrega> podPorOrdem = carregarUltimoPodPorOrdem(ordIds, empresaId, filialId);

        // Vendas e Agendamentos e Cargas para tempos por etapa e Lead Time
        Set<Long> vendaIds = new HashSet<>();
        Set<Long> agIds = new HashSet<>();
        Set<Long> loteIdsOrdens = new HashSet<>();
        for (LogisticaOrdemEntrega o : ordensConsideradas) {
            if (o.getVendaId() != null) vendaIds.add(o.getVendaId());
            if (o.getAgendamentoId() != null) agIds.add(o.getAgendamentoId());
            if (o.getSeparacaoLoteId() != null) loteIdsOrdens.add(o.getSeparacaoLoteId());
            for (LogisticaOrdemEntregaItem it : itensByOrdem.getOrDefault(o.getIdLogisticaOrdemEntrega(), List.of())) {
                if (it.getVendaId() != null) vendaIds.add(it.getVendaId());
                if (it.getAgendamentoId() != null) agIds.add(it.getAgendamentoId());
            }
        }
        Map<Long, Venda> vendasMap = vendaIds.isEmpty()
                ? Map.of()
                : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(vendaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Venda::getIdVenda, v -> v, (a, b) -> a));
        Map<Long, LogisticaAgendamento> agMap = agIds.isEmpty()
                ? Map.of()
                : agendamentoRepository.findByIdLogisticaAgendamentoInAndEmpresaIdAndFilialId(agIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaAgendamento::getIdLogisticaAgendamento, a -> a, (x, y) -> x));

        List<LogisticaCargaParada> paradasOrdens = ordIds.isEmpty()
                ? List.of()
                : paradaRepository.findByOrdemEntregaIdInAndEmpresaIdAndFilialId(ordIds, empresaId, filialId);
        Map<Long, Long> cargaIdPorOrdem = new HashMap<>();
        for (LogisticaCargaParada p : paradasOrdens) {
            cargaIdPorOrdem.put(p.getOrdemEntregaId(), p.getCargaId());
        }
        Set<Long> cargaIdsOrdens = new HashSet<>(cargaIdPorOrdem.values());
        Map<Long, LogisticaCarga> cargaPorId = cargaIdsOrdens.isEmpty()
                ? Map.of()
                : cargaRepository.findByIdLogisticaCargaInAndEmpresaIdAndFilialId(cargaIdsOrdens, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaCarga::getIdLogisticaCarga, c -> c, (a, b) -> a));

        Map<Long, LogisticaConferencia> confPorLote = loteIdsOrdens.isEmpty()
                ? Map.of()
                : conferenciaRepository.findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
                        loteIdsOrdens, empresaId, filialId)
                        .stream()
                        .filter(c -> c.getStatus() == ConferenciaStatus.CONCLUIDA && c.getConcluidoEm() != null)
                        .collect(Collectors.toMap(LogisticaConferencia::getLoteId, c -> c, (a, b) -> a));

        // 1. OTIF, On-Time, In-Full, Fill Rates, Lead Time, Tempos por Etapa, Taxas e Custo
        long onTimeCount = 0;
        long inFullCount = 0;
        long otifCount = 0;
        long orderFillCount = 0;
        long totalLinhas = 0;
        long linhasCompletas = 0;
        BigDecimal totalUnidadesProg = BigDecimal.ZERO;
        BigDecimal totalUnidadesEntregues = BigDecimal.ZERO;
        long parciaisCount = 0;
        long insucessoCount = 0;
        BigDecimal freteTotal = BigDecimal.ZERO;

        List<BigDecimal> leadTimesHoras = new ArrayList<>();
        List<BigDecimal> filaLiberacaoMins = new ArrayList<>();
        List<BigDecimal> docaEsperaMins = new ArrayList<>();
        List<BigDecimal> transitoMins = new ArrayList<>();

        for (LogisticaOrdemEntrega o : ordensConsideradas) {
            freteTotal = freteTotal.add(nvl(o.getValorFrete()));
            List<LogisticaOrdemEntregaItem> itens = itensByOrdem.getOrDefault(o.getIdLogisticaOrdemEntrega(), List.of());
            LogisticaComprovanteEntrega pod = podPorOrdem.get(o.getIdLogisticaOrdemEntrega());

            boolean ordemFull = !itens.isEmpty();
            for (LogisticaOrdemEntregaItem it : itens) {
                totalLinhas++;
                BigDecimal prog = nvl(it.getQuantidadeProgramada());
                BigDecimal entr = nvl(it.getQuantidadeEntregue());
                totalUnidadesProg = totalUnidadesProg.add(prog);
                totalUnidadesEntregues = totalUnidadesEntregues.add(entr.min(prog));
                if (prog.signum() > 0 && entr.compareTo(prog) >= 0) {
                    linhasCompletas++;
                } else if (prog.signum() > 0) {
                    ordemFull = false;
                }
            }
            if (itens.isEmpty()) {
                ordemFull = o.getStatus() == OrdemEntregaStatus.ENTREGUE;
            }
            if (ordemFull) {
                orderFillCount++;
            }

            boolean isInFull = ordemFull
                    && (o.getStatus() == OrdemEntregaStatus.ENTREGUE)
                    && (pod == null || pod.getTipoEntrega() == TipoEntregaPod.INTEGRAL);
            boolean isOnTime = false;
            if (o.getStatus() == OrdemEntregaStatus.ENTREGUE || o.getStatus() == OrdemEntregaStatus.PARCIALMENTE_ENTREGUE) {
                if (pod != null && pod.getEntregueEm() != null && o.getDataProgramada() != null) {
                    isOnTime = !pod.getEntregueEm().toLocalDate().isAfter(o.getDataProgramada());
                } else if (o.getStatus() == OrdemEntregaStatus.ENTREGUE) {
                    isOnTime = true;
                }
            }
            if (isOnTime) onTimeCount++;
            if (isInFull) inFullCount++;
            if (isOnTime && isInFull) otifCount++;

            if (o.getStatus() == OrdemEntregaStatus.PARCIALMENTE_ENTREGUE) {
                parciaisCount++;
            }
            if (o.getStatus() == OrdemEntregaStatus.NAO_REALIZADA || o.getStatus() == OrdemEntregaStatus.EM_RETORNO) {
                insucessoCount++;
            }

            // Tempos
            Long vId = o.getVendaId();
            if (vId == null && !itens.isEmpty()) vId = itens.get(0).getVendaId();
            Venda venda = vId != null ? vendasMap.get(vId) : null;
            LocalDateTime inicioVenda = venda != null && venda.getDataVenda() != null ? venda.getDataVenda() : o.getEmitidaEm();

            if (pod != null && pod.getEntregueEm() != null && inicioVenda != null && !pod.getEntregueEm().isBefore(inicioVenda)) {
                BigDecimal horas = BigDecimal.valueOf(Duration.between(inicioVenda, pod.getEntregueEm()).toMinutes())
                        .divide(new BigDecimal("60"), 4, RoundingMode.HALF_UP);
                leadTimesHoras.add(horas);
            }

            LogisticaAgendamento ag = o.getAgendamentoId() != null ? agMap.get(o.getAgendamentoId()) : null;
            if (venda != null && venda.getDataVenda() != null && ag != null && ag.getCriadoEm() != null
                    && !ag.getCriadoEm().isBefore(venda.getDataVenda())) {
                filaLiberacaoMins.add(BigDecimal.valueOf(Duration.between(venda.getDataVenda(), ag.getCriadoEm()).toMinutes()));
            }

            Long cid = cargaIdPorOrdem.get(o.getIdLogisticaOrdemEntrega());
            LogisticaCarga carga = cid != null ? cargaPorId.get(cid) : null;
            if (carga != null && carga.getSaidaEm() != null) {
                LogisticaConferencia conf = o.getSeparacaoLoteId() != null ? confPorLote.get(o.getSeparacaoLoteId()) : null;
                LocalDateTime inicioDoca = conf != null && conf.getConcluidoEm() != null
                        ? conf.getConcluidoEm()
                        : o.getEmitidaEm();
                if (inicioDoca != null && !carga.getSaidaEm().isBefore(inicioDoca)) {
                    docaEsperaMins.add(BigDecimal.valueOf(Duration.between(inicioDoca, carga.getSaidaEm()).toMinutes()));
                }
                if (pod != null && pod.getEntregueEm() != null && !pod.getEntregueEm().isBefore(carga.getSaidaEm())) {
                    transitoMins.add(BigDecimal.valueOf(Duration.between(carga.getSaidaEm(), pod.getEntregueEm()).toMinutes()));
                }
            }
        }

        // 2. Picking/Packing & Produtividade por Funcionario
        List<LogisticaSeparacaoLote> lotesPeriodo = buscarLotesPeriodo(empresaId, filialId, inicioDt, fimDt);
        List<BigDecimal> pickingMins = new ArrayList<>();
        for (LogisticaSeparacaoLote l : lotesPeriodo) {
            if (l.getIniciadoEm() != null && l.getConcluidoEm() != null && !l.getConcluidoEm().isBefore(l.getIniciadoEm())) {
                pickingMins.add(BigDecimal.valueOf(Duration.between(l.getIniciadoEm(), l.getConcluidoEm()).toMinutes()));
            }
        }
        List<ProdutividadeFuncionarioDto> produtividade = calcularProdutividadePorFuncionario(lotesPeriodo, empresaId, filialId);

        // 3. Ocupacao de Frota (Peso, Cubagem, Efetiva = max(peso, cubagem))
        List<CargaOcupacaoResumo> cargasOcup = analiticoRepository.listarCargasParaOcupacao(
                empresaId, filialId, dataInicio, dataFim, List.of(CargaStatus.CANCELADA));
        OcupacaoAgregada ocup = calcularOcupacaoMedia(cargasOcup);

        BigDecimal custoMedio = totalConsideradas == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : freteTotal.divide(BigDecimal.valueOf(totalConsideradas), 2, RoundingMode.HALF_UP);

        return new IndicadoresLogisticaResponse(
                dataInicio,
                dataFim,
                percentual(otifCount, totalConsideradas),
                percentual(onTimeCount, totalConsideradas),
                percentual(inFullCount, totalConsideradas),
                percentual(orderFillCount, totalConsideradas),
                percentual(linhasCompletas, totalLinhas),
                percentualBigDecimal(totalUnidadesEntregues, totalUnidadesProg),
                media(leadTimesHoras),
                calcularPercentil(leadTimesHoras, 50),
                calcularPercentil(leadTimesHoras, 90),
                media(filaLiberacaoMins),
                media(pickingMins),
                media(docaEsperaMins),
                media(transitoMins),
                percentual(parciaisCount, totalConsideradas),
                percentual(insucessoCount, totalConsideradas),
                ocup.pesoMedia(),
                ocup.volumeMedia(),
                ocup.efetivaMedia(),
                custoMedio,
                produtividade,
                totalConsideradas,
                canceladasExcluidas);
    }

    // --- Funcoes matematicas puras (publicas estaticas para testes unitarios diretos) ---

    public static BigDecimal calcularPercentil(List<BigDecimal> valores, int percentil) {
        if (valores == null || valores.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        List<BigDecimal> ordenados = new ArrayList<>(valores);
        Collections.sort(ordenados);
        if (ordenados.size() == 1) {
            return ordenados.get(0).setScale(2, RoundingMode.HALF_UP);
        }
        double rank = (percentil / 100.0) * (ordenados.size() - 1);
        int lower = (int) Math.floor(rank);
        int upper = (int) Math.ceil(rank);
        if (lower == upper) {
            return ordenados.get(lower).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal frac = BigDecimal.valueOf(rank - lower);
        BigDecimal diff = ordenados.get(upper).subtract(ordenados.get(lower));
        return ordenados.get(lower).add(diff.multiply(frac)).setScale(2, RoundingMode.HALF_UP);
    }

    public static OcupacaoAgregada calcularOcupacaoMedia(List<CargaOcupacaoResumo> cargas) {
        if (cargas == null || cargas.isEmpty()) {
            BigDecimal z = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            return new OcupacaoAgregada(z, z, z);
        }
        List<BigDecimal> pesos = new ArrayList<>();
        List<BigDecimal> vols = new ArrayList<>();
        List<BigDecimal> efetivas = new ArrayList<>();
        for (CargaOcupacaoResumo c : cargas) {
            BigDecimal pPct = null;
            BigDecimal vPct = null;
            if (c.capacidadePesoUtilKg() != null && c.capacidadePesoUtilKg().signum() > 0) {
                pPct = percentualBigDecimal(nvlStatic(c.pesoTotalKg()), c.capacidadePesoUtilKg());
                pesos.add(pPct);
            }
            if (c.capacidadeVolumeM3() != null && c.capacidadeVolumeM3().signum() > 0) {
                vPct = percentualBigDecimal(nvlStatic(c.volumeTotalM3()), c.capacidadeVolumeM3());
                vols.add(vPct);
            }
            if (pPct != null && vPct != null) {
                efetivas.add(pPct.max(vPct));
            } else if (pPct != null) {
                efetivas.add(pPct);
            } else if (vPct != null) {
                efetivas.add(vPct);
            }
        }
        return new OcupacaoAgregada(media(pesos), media(vols), media(efetivas));
    }

    public static BigDecimal percentual(long numerador, long denominador) {
        if (denominador <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(numerador)
                .multiply(CEM)
                .divide(BigDecimal.valueOf(denominador), 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal percentualBigDecimal(BigDecimal numerador, BigDecimal denominador) {
        if (denominador == null || denominador.signum() <= 0 || numerador == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return numerador.multiply(CEM).divide(denominador, 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal media(List<BigDecimal> valores) {
        if (valores == null || valores.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal soma = BigDecimal.ZERO;
        for (BigDecimal v : valores) {
            if (v != null) soma = soma.add(v);
        }
        return soma.divide(BigDecimal.valueOf(valores.size()), 2, RoundingMode.HALF_UP);
    }

    // --- Auxiliares internos ---

    private List<ProdutividadeFuncionarioDto> calcularProdutividadePorFuncionario(
            List<LogisticaSeparacaoLote> lotes, Long empresaId, Long filialId) {
        List<LogisticaSeparacaoLote> comSeparador = lotes.stream()
                .filter(l -> l.getSeparadorUsuarioId() != null && l.getStatus() != SeparacaoStatus.CANCELADA)
                .toList();
        if (comSeparador.isEmpty()) {
            return List.of();
        }
        List<Long> loteIds = comSeparador.stream().map(LogisticaSeparacaoLote::getIdLogisticaSeparacaoLote).toList();
        Map<Long, List<LogisticaSeparacaoItem>> itensByLote = separacaoItemRepository
                .findByLoteIdInAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
                        loteIds, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(LogisticaSeparacaoItem::getLoteId));
        Map<Long, List<LogisticaDivergenciaSeparacao>> divsByLote = divergenciaRepository
                .findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(loteIds, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(LogisticaDivergenciaSeparacao::getLoteId));

        Set<Long> userIds = comSeparador.stream().map(LogisticaSeparacaoLote::getSeparadorUsuarioId).collect(Collectors.toSet());
        Map<Long, String> nomesUsuarios = usuarioRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(Usuario::getIdUsuario, Usuario::getNome, (a, b) -> a));

        Map<Long, ProdAcc> accMap = new LinkedHashMap<>();
        for (LogisticaSeparacaoLote l : comSeparador) {
            Long uid = l.getSeparadorUsuarioId();
            ProdAcc acc = accMap.computeIfAbsent(uid, k -> new ProdAcc(uid, nomesUsuarios.getOrDefault(uid, "Operador #" + uid)));
            if (l.getConcluidoEm() != null) {
                acc.lotesConcluidos++;
            }
            if (l.getIniciadoEm() != null && l.getConcluidoEm() != null && !l.getConcluidoEm().isBefore(l.getIniciadoEm())) {
                long secs = Math.max(60L, Duration.between(l.getIniciadoEm(), l.getConcluidoEm()).toSeconds());
                acc.segundos += secs;
            }
            List<LogisticaSeparacaoItem> itens = itensByLote.getOrDefault(l.getIdLogisticaSeparacaoLote(), List.of());
            acc.linhas += itens.size();
            for (LogisticaSeparacaoItem it : itens) {
                acc.unidades = acc.unidades.add(nvl(it.getQuantidadeSeparada()));
            }
            acc.divergencias += divsByLote.getOrDefault(l.getIdLogisticaSeparacaoLote(), List.of()).size();
        }

        return accMap.values().stream()
                .map(a -> {
                    BigDecimal horas = a.segundos > 0
                            ? BigDecimal.valueOf(a.segundos).divide(new BigDecimal("3600"), 4, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    BigDecimal lph = horas.signum() > 0
                            ? BigDecimal.valueOf(a.linhas).divide(horas, 2, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    BigDecimal uph = horas.signum() > 0
                            ? a.unidades.divide(horas, 2, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    long linhasCorretas = Math.max(0L, a.linhas - a.divergencias);
                    BigDecimal acuracidade = a.linhas == 0
                            ? new BigDecimal("100.00")
                            : percentual(linhasCorretas, a.linhas);
                    return new ProdutividadeFuncionarioDto(
                            a.usuarioId,
                            a.nome,
                            a.lotesConcluidos,
                            a.linhas,
                            a.unidades.setScale(2, RoundingMode.HALF_UP),
                            horas.setScale(2, RoundingMode.HALF_UP),
                            lph,
                            uph,
                            acuracidade);
                })
                .sorted(Comparator.comparing(ProdutividadeFuncionarioDto::unidadesPorHora).reversed())
                .toList();
    }

    private TemposMediosDashboardDto calcularTemposMediosDashboard(
            List<LogisticaOrdemEntrega> ordens,
            Map<Long, LogisticaComprovanteEntrega> podPorOrdem,
            List<LogisticaSeparacaoLote> lotes,
            List<LogisticaCarga> cargas,
            List<Long> cargaIds,
            Long empresaId,
            Long filialId) {
        Set<Long> vendaIds = ordens.stream()
                .map(LogisticaOrdemEntrega::getVendaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Venda> vendasMap = vendaIds.isEmpty()
                ? Map.of()
                : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(vendaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Venda::getIdVenda, v -> v, (a, b) -> a));

        List<BigDecimal> vendaEntregaMins = new ArrayList<>();
        for (LogisticaOrdemEntrega o : ordens) {
            LogisticaComprovanteEntrega pod = podPorOrdem.get(o.getIdLogisticaOrdemEntrega());
            if (pod == null || pod.getEntregueEm() == null) continue;
            Venda v = o.getVendaId() != null ? vendasMap.get(o.getVendaId()) : null;
            LocalDateTime start = v != null && v.getDataVenda() != null ? v.getDataVenda() : o.getEmitidaEm();
            if (start != null && !pod.getEntregueEm().isBefore(start)) {
                vendaEntregaMins.add(BigDecimal.valueOf(Duration.between(start, pod.getEntregueEm()).toMinutes()));
            }
        }

        List<BigDecimal> sepMins = new ArrayList<>();
        for (LogisticaSeparacaoLote l : lotes) {
            if (l.getIniciadoEm() != null && l.getConcluidoEm() != null && !l.getConcluidoEm().isBefore(l.getIniciadoEm())) {
                sepMins.add(BigDecimal.valueOf(Duration.between(l.getIniciadoEm(), l.getConcluidoEm()).toMinutes()));
            }
        }

        List<BigDecimal> carregMins = new ArrayList<>();
        if (!cargaIds.isEmpty()) {
            Map<Long, List<LogisticaCarregamentoRegistro>> regsByCarga = carregamentoRepository
                    .findByCargaIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAscIdLogisticaCarregamentoRegistroAsc(
                            cargaIds, empresaId, filialId)
                    .stream().collect(Collectors.groupingBy(LogisticaCarregamentoRegistro::getCargaId));
            for (LogisticaCarga c : cargas) {
                List<LogisticaCarregamentoRegistro> regs = regsByCarga.getOrDefault(c.getIdLogisticaCarga(), List.of());
                if (regs.isEmpty()) continue;
                LocalDateTime inicioCarreg = regs.get(0).getIniciadoEm();
                LocalDateTime fimCarreg = c.getSaidaEm() != null
                        ? c.getSaidaEm()
                        : regs.get(regs.size() - 1).getConcluidoEm();
                if (inicioCarreg != null && fimCarreg != null && !fimCarreg.isBefore(inicioCarreg)) {
                    carregMins.add(BigDecimal.valueOf(Duration.between(inicioCarreg, fimCarreg).toMinutes()));
                }
            }
        }

        return new TemposMediosDashboardDto(media(vendaEntregaMins), media(sepMins), media(carregMins));
    }

    private boolean isOrdemAtrasada(LogisticaOrdemEntrega o, LogisticaComprovanteEntrega pod, LocalDate hoje) {
        if (o.getDataProgramada() == null || o.getStatus() == OrdemEntregaStatus.CANCELADA) {
            return false;
        }
        if (o.getStatus() == OrdemEntregaStatus.ENTREGUE || o.getStatus() == OrdemEntregaStatus.PARCIALMENTE_ENTREGUE) {
            return pod != null && pod.getEntregueEm() != null && pod.getEntregueEm().toLocalDate().isAfter(o.getDataProgramada());
        }
        return o.getDataProgramada().isBefore(hoje);
    }

    private List<LogisticaOrdemEntrega> buscarOrdensPeriodo(Long empresaId, Long filialId, LocalDate inicio, LocalDate fim) {
        Specification<LogisticaOrdemEntrega> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("dataProgramada"), inicio),
                (root, q, cb) -> cb.lessThanOrEqualTo(root.get("dataProgramada"), fim));
        return ordemRepository.findAll(spec);
    }

    private List<LogisticaCarga> buscarCargasPeriodo(Long empresaId, Long filialId, LocalDate inicio, LocalDate fim) {
        Specification<LogisticaCarga> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("dataProgramada"), inicio),
                (root, q, cb) -> cb.lessThanOrEqualTo(root.get("dataProgramada"), fim));
        return cargaRepository.findAll(spec);
    }

    private List<LogisticaSeparacaoLote> buscarLotesPeriodo(Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim) {
        Specification<LogisticaSeparacaoLote> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("criadoEm"), inicio),
                (root, q, cb) -> cb.lessThanOrEqualTo(root.get("criadoEm"), fim));
        return separacaoLoteRepository.findAll(spec);
    }

    private List<LogisticaOcorrencia> buscarOcorrenciasPeriodo(Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim) {
        Specification<LogisticaOcorrencia> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("ocorridoEm"), inicio),
                (root, q, cb) -> cb.lessThanOrEqualTo(root.get("ocorridoEm"), fim));
        return ocorrenciaRepository.findAll(spec);
    }

    private Map<Long, LogisticaComprovanteEntrega> carregarUltimoPodPorOrdem(
            List<Long> ordemIds, Long empresaId, Long filialId) {
        if (ordemIds == null || ordemIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, LogisticaComprovanteEntrega> map = new HashMap<>();
        for (LogisticaComprovanteEntrega pod : comprovanteRepository
                .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByEntregueEmAsc(ordemIds, empresaId, filialId)) {
            map.put(pod.getOrdemEntregaId(), pod);
        }
        return map;
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal nvlStatic(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    public record OcupacaoAgregada(BigDecimal pesoMedia, BigDecimal volumeMedia, BigDecimal efetivaMedia) {
    }

    private static final class ProdAcc {
        final Long usuarioId;
        final String nome;
        long lotesConcluidos = 0;
        long linhas = 0;
        BigDecimal unidades = BigDecimal.ZERO;
        long segundos = 0;
        long divergencias = 0;

        ProdAcc(Long usuarioId, String nome) {
            this.usuarioId = usuarioId;
            this.nome = nome;
        }
    }
}
