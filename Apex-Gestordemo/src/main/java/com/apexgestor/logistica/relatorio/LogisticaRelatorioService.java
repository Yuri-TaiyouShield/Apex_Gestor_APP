package com.apexgestor.logistica.relatorio;

import Model.Produto;
import Model.Venda;
import Repository.ProdutoRepository;
import Repository.VendaRepository;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotivoOcorrencia;
import com.apexgestor.logistica.cadastro.LogisticaMotivoOcorrenciaRepository;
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
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimento;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimentoRepository;
import com.apexgestor.logistica.ocorrencia.AcaoDestinoRetorno;
import com.apexgestor.logistica.ocorrencia.CondicaoFisicaRetorno;
import com.apexgestor.logistica.ocorrencia.LogisticaOcorrencia;
import com.apexgestor.logistica.ocorrencia.LogisticaOcorrenciaRepository;
import com.apexgestor.logistica.ocorrencia.LogisticaRetornoItem;
import com.apexgestor.logistica.ocorrencia.LogisticaRetornoItemRepository;
import com.apexgestor.logistica.ocorrencia.LogisticaRetornoMercadoria;
import com.apexgestor.logistica.ocorrencia.LogisticaRetornoMercadoriaRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos.*;
import com.apexgestor.logistica.separacao.LogisticaDivergenciaSeparacao;
import com.apexgestor.logistica.separacao.LogisticaDivergenciaSeparacaoRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLote;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLoteRepository;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntrega;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntregaRepository;
import com.apexgestor.logistica.transporte.LogisticaQuestionarioQualidade;
import com.apexgestor.logistica.transporte.LogisticaQuestionarioQualidadeRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogisticaRelatorioService {

    private final LogisticaKpiService kpiService;
    private final LogisticaOrdemEntregaRepository ordemRepository;
    private final LogisticaOrdemEntregaItemRepository ordemItemRepository;
    private final LogisticaCargaRepository cargaRepository;
    private final LogisticaCargaParadaRepository paradaRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaSeparacaoLoteRepository separacaoLoteRepository;
    private final LogisticaDivergenciaSeparacaoRepository divergenciaRepository;
    private final LogisticaComprovanteEntregaRepository comprovanteRepository;
    private final LogisticaQuestionarioQualidadeRepository questionarioRepository;
    private final LogisticaOcorrenciaRepository ocorrenciaRepository;
    private final LogisticaRetornoMercadoriaRepository retornoRepository;
    private final LogisticaRetornoItemRepository retornoItemRepository;
    private final LogisticaCustodiaMovimentoRepository custodiaRepository;
    private final LogisticaMotoristaRepository motoristaRepository;
    private final LogisticaVeiculoRepository veiculoRepository;
    private final LogisticaRegiaoEntregaRepository regiaoRepository;
    private final LogisticaMotivoOcorrenciaRepository motivoRepository;
    private final VendaRepository vendaRepository;
    private final ProdutoRepository produtoRepository;

    public LogisticaRelatorioService(
            LogisticaKpiService kpiService,
            LogisticaOrdemEntregaRepository ordemRepository,
            LogisticaOrdemEntregaItemRepository ordemItemRepository,
            LogisticaCargaRepository cargaRepository,
            LogisticaCargaParadaRepository paradaRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaSeparacaoLoteRepository separacaoLoteRepository,
            LogisticaDivergenciaSeparacaoRepository divergenciaRepository,
            LogisticaComprovanteEntregaRepository comprovanteRepository,
            LogisticaQuestionarioQualidadeRepository questionarioRepository,
            LogisticaOcorrenciaRepository ocorrenciaRepository,
            LogisticaRetornoMercadoriaRepository retornoRepository,
            LogisticaRetornoItemRepository retornoItemRepository,
            LogisticaCustodiaMovimentoRepository custodiaRepository,
            LogisticaMotoristaRepository motoristaRepository,
            LogisticaVeiculoRepository veiculoRepository,
            LogisticaRegiaoEntregaRepository regiaoRepository,
            LogisticaMotivoOcorrenciaRepository motivoRepository,
            VendaRepository vendaRepository,
            ProdutoRepository produtoRepository) {
        this.kpiService = kpiService;
        this.ordemRepository = ordemRepository;
        this.ordemItemRepository = ordemItemRepository;
        this.cargaRepository = cargaRepository;
        this.paradaRepository = paradaRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.separacaoLoteRepository = separacaoLoteRepository;
        this.divergenciaRepository = divergenciaRepository;
        this.comprovanteRepository = comprovanteRepository;
        this.questionarioRepository = questionarioRepository;
        this.ocorrenciaRepository = ocorrenciaRepository;
        this.retornoRepository = retornoRepository;
        this.retornoItemRepository = retornoItemRepository;
        this.custodiaRepository = custodiaRepository;
        this.motoristaRepository = motoristaRepository;
        this.veiculoRepository = veiculoRepository;
        this.regiaoRepository = regiaoRepository;
        this.motivoRepository = motivoRepository;
        this.vendaRepository = vendaRepository;
        this.produtoRepository = produtoRepository;
    }

    public List<CatalogoRelatorioItemDto> listarCatalogo() {
        return Arrays.stream(TipoRelatorioLogistico.values())
                .map(t -> new CatalogoRelatorioItemDto(t, t.getTitulo(), t.getDescricao()))
                .toList();
    }

    @Transactional(readOnly = true)
    public RelatorioLogisticoResponse gerarRelatorio(
            TipoRelatorioLogistico tipo,
            FiltroRelatorioLogistico filtroInput,
            Long empresaId,
            Long filialId) {
        LocalDate hoje = LocalDate.now();
        LocalDate dataInicio = filtroInput != null && filtroInput.dataInicio() != null
                ? filtroInput.dataInicio()
                : hoje.minusDays(30);
        LocalDate dataFim = filtroInput != null && filtroInput.dataFim() != null
                ? filtroInput.dataFim()
                : hoje.plusDays(7);
        FiltroRelatorioLogistico filtro = new FiltroRelatorioLogistico(
                dataInicio,
                dataFim,
                filtroInput != null ? filtroInput.clienteId() : null,
                filtroInput != null ? filtroInput.motoristaId() : null,
                filtroInput != null ? filtroInput.veiculoId() : null,
                filtroInput != null ? filtroInput.regiaoId() : null,
                filtroInput != null && filtroInput.status() != null && !filtroInput.status().isBlank()
                        ? filtroInput.status().trim().toUpperCase(Locale.ROOT)
                        : null);

        return switch (tipo) {
            case ENTREGAS_PERIODO -> relatorioEntregas(tipo, filtro, empresaId, filialId, null, false);
            case ENTREGAS_ATRASADAS -> relatorioEntregas(tipo, filtro, empresaId, filialId, null, true);
            case ENTREGAS_PARCIAIS -> relatorioEntregas(tipo, filtro, empresaId, filialId, OrdemEntregaStatus.PARCIALMENTE_ENTREGUE, false);
            case ENTREGAS_CANCELADAS -> relatorioEntregas(tipo, filtro, empresaId, filialId, OrdemEntregaStatus.CANCELADA, false);
            case ENTREGAS_POR_MOTORISTA -> relatorioPorMotorista(filtro, empresaId, filialId);
            case ENTREGAS_POR_VEICULO -> relatorioPorVeiculo(filtro, empresaId, filialId);
            case ENTREGAS_POR_REGIAO -> relatorioPorRegiao(filtro, empresaId, filialId);
            case ENTREGAS_POR_CLIENTE -> relatorioPorCliente(filtro, empresaId, filialId);
            case PEDIDOS_SEM_AGENDAMENTO -> relatorioPedidosSemAgendamento(filtro, empresaId, filialId);
            case AGENDAMENTOS_CAPACIDADE -> relatorioAgendamentos(filtro, empresaId, filialId);
            case SEPARACAO_PRODUTIVIDADE -> relatorioSeparacaoProdutividade(filtro, empresaId, filialId);
            case DIVERGENCIAS_SEPARACAO -> relatorioDivergenciasSeparacao(filtro, empresaId, filialId);
            case CARGAS_ROMANEIOS -> relatorioCargasRomaneios(filtro, empresaId, filialId);
            case OCORRENCIAS_POR_MOTIVO -> relatorioOcorrencias(filtro, empresaId, filialId);
            case RETORNOS_DEVOLUCOES -> relatorioRetornosDevolucoes(filtro, empresaId, filialId);
            case AVARIAS_PERDAS_TRANSPORTE -> relatorioAvariasPerdas(filtro, empresaId, filialId);
            case COMPROVANTES_POD -> relatorioComprovantesPod(filtro, empresaId, filialId);
            case CUSTO_FRETE_LOGISTICO -> relatorioCustoFrete(filtro, empresaId, filialId);
            case SLA_OTIF_PERIODO -> relatorioSlaOtif(filtro, empresaId, filialId);
            case CUSTODIA_ESTOQUE_LOGISTICO -> relatorioCustodia(filtro, empresaId, filialId);
        };
    }

    // 1..4: Entregas (Periodo, Atrasadas, Parciais, Canceladas)
    private RelatorioLogisticoResponse relatorioEntregas(
            TipoRelatorioLogistico tipo,
            FiltroRelatorioLogistico f,
            Long empresaId,
            Long filialId,
            OrdemEntregaStatus statusFixo,
            boolean somenteAtrasadas) {
        List<LogisticaOrdemEntrega> ordens = buscarOrdensFiltradas(f, statusFixo, empresaId, filialId);
        List<Long> ids = ordens.stream().map(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega).toList();
        Map<Long, LogisticaComprovanteEntrega> pods = mapUltimoPodPorOrdem(ids, empresaId, filialId);
        LocalDate hoje = LocalDate.now();

        List<ColunaRelatorioDto> colunas = List.of(
                col("numeroOrdem", "Ordem"),
                col("dataProgramada", "Data Programada"),
                col("clienteNome", "Cliente"),
                col("status", "Status"),
                col("quantidadeVolumes", "Volumes"),
                col("pesoTotalKg", "Peso (kg)"),
                col("valorFrete", "Frete (R$)"),
                col("entregueEm", "Entregue Em"),
                col("atrasada", "Atrasada"));

        List<Map<String, Object>> linhas = new ArrayList<>();
        BigDecimal totalFrete = BigDecimal.ZERO;
        BigDecimal totalPeso = BigDecimal.ZERO;
        for (LogisticaOrdemEntrega o : ordens) {
            LogisticaComprovanteEntrega pod = pods.get(o.getIdLogisticaOrdemEntrega());
            boolean atrasada = isAtrasada(o, pod, hoje);
            if (somenteAtrasadas && !atrasada) {
                continue;
            }
            totalFrete = totalFrete.add(nvl(o.getValorFrete()));
            totalPeso = totalPeso.add(nvl(o.getPesoTotalKg()));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("numeroOrdem", o.getNumeroOrdem());
            row.put("dataProgramada", str(o.getDataProgramada()));
            row.put("clienteNome", safe(o.getClienteNome()));
            row.put("status", o.getStatus().name());
            row.put("quantidadeVolumes", o.getQuantidadeVolumes());
            row.put("pesoTotalKg", nvl(o.getPesoTotalKg()).setScale(2, RoundingMode.HALF_UP));
            row.put("valorFrete", nvl(o.getValorFrete()).setScale(2, RoundingMode.HALF_UP));
            row.put("entregueEm", pod != null && pod.getEntregueEm() != null ? pod.getEntregueEm().toString() : "-");
            row.put("atrasada", atrasada ? "SIM" : "NAO");
            linhas.add(row);
        }
        Map<String, Object> resumo = new LinkedHashMap<>();
        resumo.put("totalOrdens", linhas.size());
        resumo.put("pesoTotalKg", totalPeso.setScale(2, RoundingMode.HALF_UP));
        resumo.put("freteTotal", totalFrete.setScale(2, RoundingMode.HALF_UP));
        return build(tipo, f, resumo, colunas, linhas);
    }

    // 5: Entregas por Motorista
    private RelatorioLogisticoResponse relatorioPorMotorista(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaCarga> cargas = buscarCargasFiltradas(f, empresaId, filialId);
        List<Long> cargaIds = cargas.stream().map(LogisticaCarga::getIdLogisticaCarga).toList();
        Map<Long, List<LogisticaCargaParada>> paradasByCarga = cargaIds.isEmpty()
                ? Map.of()
                : paradaRepository.findByCargaIdInAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                        cargaIds, empresaId, filialId).stream().collect(Collectors.groupingBy(LogisticaCargaParada::getCargaId));
        Set<Long> motIds = cargas.stream().map(LogisticaCarga::getMotoristaId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> motNomes = motIds.isEmpty()
                ? Map.of()
                : motoristaRepository.findByIdLogisticaMotoristaInAndEmpresaIdAndFilialId(motIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaMotorista::getIdLogisticaMotorista, LogisticaMotorista::getNome, (a, b) -> a));

        Map<Long, long[]> stats = new LinkedHashMap<>(); // [cargas, paradas, entregues]
        for (LogisticaCarga c : cargas) {
            if (c.getMotoristaId() == null) continue;
            long[] st = stats.computeIfAbsent(c.getMotoristaId(), k -> new long[3]);
            st[0]++;
            List<LogisticaCargaParada> ps = paradasByCarga.getOrDefault(c.getIdLogisticaCarga(), List.of());
            st[1] += ps.size();
            st[2] += ps.stream().filter(p -> p.getConcluidaEm() != null).count();
        }

        List<ColunaRelatorioDto> colunas = List.of(
                col("motoristaId", "ID"),
                col("motorista", "Motorista"),
                col("totalCargas", "Cargas"),
                col("totalParadas", "Paradas"),
                col("paradasConcluidas", "Concluidas"),
                col("taxaConclusaoPct", "Conclusao (%)"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (var e : stats.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("motoristaId", e.getKey());
            row.put("motorista", motNomes.getOrDefault(e.getKey(), "Motorista #" + e.getKey()));
            row.put("totalCargas", e.getValue()[0]);
            row.put("totalParadas", e.getValue()[1]);
            row.put("paradasConcluidas", e.getValue()[2]);
            row.put("taxaConclusaoPct", LogisticaKpiService.percentual(e.getValue()[2], e.getValue()[1]));
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.ENTREGAS_POR_MOTORISTA, f, Map.of("totalMotoristas", linhas.size()), colunas, linhas);
    }

    // 6: Entregas por Veiculo
    private RelatorioLogisticoResponse relatorioPorVeiculo(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaCarga> cargas = buscarCargasFiltradas(f, empresaId, filialId);
        Set<Long> veicIds = cargas.stream().map(LogisticaCarga::getVeiculoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, LogisticaVeiculo> veics = veicIds.isEmpty()
                ? Map.of()
                : veiculoRepository.findByIdLogisticaVeiculoInAndEmpresaIdAndFilialId(veicIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaVeiculo::getIdLogisticaVeiculo, v -> v, (a, b) -> a));

        Map<Long, List<LogisticaCarga>> byVeic = cargas.stream()
                .filter(c -> c.getVeiculoId() != null)
                .collect(Collectors.groupingBy(LogisticaCarga::getVeiculoId));

        List<ColunaRelatorioDto> colunas = List.of(
                col("placa", "Placa"),
                col("modelo", "Modelo"),
                col("viagens", "Viagens"),
                col("pesoTotalKg", "Peso Total (kg)"),
                col("ocupacaoPesoMediaPct", "Ocup. Peso (%)"),
                col("ocupacaoVolumeMediaPct", "Ocup. Cubagem (%)"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (var e : byVeic.entrySet()) {
            LogisticaVeiculo v = veics.get(e.getKey());
            List<CargaOcupacaoResumo> resumos = e.getValue().stream()
                    .map(c -> new CargaOcupacaoResumo(c.getIdLogisticaCarga(), c.getVeiculoId(), c.getMotoristaId(),
                            c.getRegiaoId(), c.getDataProgramada(), c.getPesoTotalKg(), c.getCapacidadePesoUtilKg(),
                            c.getVolumeTotalM3(), c.getCapacidadeVolumeM3(), c.getSaidaEm(), c.getEncerradaEm()))
                    .toList();
            var ocup = LogisticaKpiService.calcularOcupacaoMedia(resumos);
            BigDecimal pesoSoma = e.getValue().stream().map(c -> nvl(c.getPesoTotalKg())).reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("placa", v != null ? v.getPlaca() : "Veic #" + e.getKey());
            row.put("modelo", v != null ? safe(v.getModelo()) : "-");
            row.put("viagens", e.getValue().size());
            row.put("pesoTotalKg", pesoSoma.setScale(2, RoundingMode.HALF_UP));
            row.put("ocupacaoPesoMediaPct", ocup.pesoMedia());
            row.put("ocupacaoVolumeMediaPct", ocup.volumeMedia());
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.ENTREGAS_POR_VEICULO, f, Map.of("totalVeiculos", linhas.size()), colunas, linhas);
    }

    // 7: Entregas por Regiao
    private RelatorioLogisticoResponse relatorioPorRegiao(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaOrdemEntrega> ordens = buscarOrdensFiltradas(f, null, empresaId, filialId);
        Set<Long> regIds = ordens.stream().map(LogisticaOrdemEntrega::getRegiaoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> regNomes = regIds.isEmpty()
                ? Map.of()
                : regiaoRepository.findByIdLogisticaRegiaoEntregaInAndEmpresaIdAndFilialId(regIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaRegiaoEntrega::getIdLogisticaRegiaoEntrega, LogisticaRegiaoEntrega::getNome, (a, b) -> a));

        Map<Long, List<LogisticaOrdemEntrega>> byReg = new LinkedHashMap<>();
        for (LogisticaOrdemEntrega o : ordens) {
            byReg.computeIfAbsent(o.getRegiaoId() != null ? o.getRegiaoId() : 0L, k -> new ArrayList<>()).add(o);
        }
        List<ColunaRelatorioDto> colunas = List.of(
                col("regiao", "Regiao"),
                col("totalOrdens", "Ordens"),
                col("concluidas", "Concluidas"),
                col("freteTotal", "Frete (R$)"),
                col("pesoTotalKg", "Peso (kg)"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (var e : byReg.entrySet()) {
            long concl = e.getValue().stream().filter(o -> o.getStatus() == OrdemEntregaStatus.ENTREGUE).count();
            BigDecimal frete = e.getValue().stream().map(o -> nvl(o.getValorFrete())).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal peso = e.getValue().stream().map(o -> nvl(o.getPesoTotalKg())).reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("regiao", e.getKey() == 0L ? "Sem Regiao" : regNomes.getOrDefault(e.getKey(), "Regiao #" + e.getKey()));
            row.put("totalOrdens", e.getValue().size());
            row.put("concluidas", concl);
            row.put("freteTotal", frete.setScale(2, RoundingMode.HALF_UP));
            row.put("pesoTotalKg", peso.setScale(2, RoundingMode.HALF_UP));
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.ENTREGAS_POR_REGIAO, f, Map.of("totalRegioes", linhas.size()), colunas, linhas);
    }

    // 8: Entregas por Cliente
    private RelatorioLogisticoResponse relatorioPorCliente(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaOrdemEntrega> ordens = buscarOrdensFiltradas(f, null, empresaId, filialId);
        Map<Long, List<LogisticaOrdemEntrega>> byCli = new LinkedHashMap<>();
        for (LogisticaOrdemEntrega o : ordens) {
            byCli.computeIfAbsent(o.getClienteId() != null ? o.getClienteId() : 0L, k -> new ArrayList<>()).add(o);
        }
        List<ColunaRelatorioDto> colunas = List.of(
                col("clienteId", "Cliente ID"),
                col("clienteNome", "Cliente"),
                col("totalOrdens", "Ordens"),
                col("concluidas", "Concluidas"),
                col("pesoTotalKg", "Peso (kg)"),
                col("freteTotal", "Frete (R$)"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (var e : byCli.entrySet()) {
            String nome = safe(e.getValue().get(0).getClienteNome());
            long concl = e.getValue().stream().filter(o -> o.getStatus() == OrdemEntregaStatus.ENTREGUE).count();
            BigDecimal peso = e.getValue().stream().map(o -> nvl(o.getPesoTotalKg())).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal frete = e.getValue().stream().map(o -> nvl(o.getValorFrete())).reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("clienteId", e.getKey());
            row.put("clienteNome", nome);
            row.put("totalOrdens", e.getValue().size());
            row.put("concluidas", concl);
            row.put("pesoTotalKg", peso.setScale(2, RoundingMode.HALF_UP));
            row.put("freteTotal", frete.setScale(2, RoundingMode.HALF_UP));
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.ENTREGAS_POR_CLIENTE, f, Map.of("totalClientes", linhas.size()), colunas, linhas);
    }

    // 9: Pedidos sem Agendamento
    private RelatorioLogisticoResponse relatorioPedidosSemAgendamento(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        LocalDateTime inicio = f.dataInicio().atStartOfDay();
        LocalDateTime fim = f.dataFim().atTime(23, 59, 59);
        List<Venda> vendas = vendaRepository.findByEmpresaIdAndFilialIdAndDataVendaBetweenAndStatus(
                empresaId, filialId, inicio, fim, 1)
                .stream()
                .filter(v -> "ENTREGA_DOMICILIO".equalsIgnoreCase(v.getTipoEntrega()))
                .filter(v -> f.clienteId() == null || (v.getCliente() != null && Objects.equals(v.getCliente().getIdCliente(), f.clienteId())))
                .toList();
        List<Long> vendaIds = vendas.stream().map(Venda::getIdVenda).toList();
        Set<Long> agendadas = vendaIds.isEmpty()
                ? Set.of()
                : agendamentoRepository.findByVendaIdInAndEmpresaIdAndFilialIdAndStatusNot(
                        vendaIds, empresaId, filialId, AgendamentoStatus.CANCELADO)
                        .stream().map(LogisticaAgendamento::getVendaId).collect(Collectors.toSet());

        List<ColunaRelatorioDto> colunas = List.of(
                col("vendaId", "Venda ID"),
                col("numeroVenda", "Numero Venda"),
                col("dataVenda", "Data Venda"),
                col("cliente", "Cliente"),
                col("valorTotal", "Valor Total (R$)"),
                col("valorFrete", "Frete (R$)"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (Venda v : vendas) {
            if (agendadas.contains(v.getIdVenda())) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("vendaId", v.getIdVenda());
            row.put("numeroVenda", safe(v.getNumeroVenda()));
            row.put("dataVenda", str(v.getDataVenda()));
            row.put("cliente", v.getCliente() != null ? safe(v.getCliente().getNomeRazao()) : "Consumidor");
            row.put("valorTotal", nvl(v.getValorTotal()).setScale(2, RoundingMode.HALF_UP));
            row.put("valorFrete", nvl(v.getValorFrete()).setScale(2, RoundingMode.HALF_UP));
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.PEDIDOS_SEM_AGENDAMENTO, f, Map.of("pendentesAgendamento", linhas.size()), colunas, linhas);
    }

    // 10: Agendamentos e Capacidade
    private RelatorioLogisticoResponse relatorioAgendamentos(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaAgendamento> ags = agendamentoRepository
                .findByEmpresaIdAndFilialIdAndDataAgendadaBetweenOrderByDataAgendadaAscCriadoEmAsc(
                        empresaId, filialId, f.dataInicio(), f.dataFim())
                .stream()
                .filter(a -> f.clienteId() == null || Objects.equals(a.getClienteId(), f.clienteId()))
                .filter(a -> f.regiaoId() == null || Objects.equals(a.getRegiaoId(), f.regiaoId()))
                .filter(a -> f.status() == null || a.getStatus().name().equalsIgnoreCase(f.status()))
                .toList();
        List<ColunaRelatorioDto> colunas = List.of(
                col("codigo", "Codigo"),
                col("dataAgendada", "Data"),
                col("modalidade", "Modalidade"),
                col("status", "Status"),
                col("destinatario", "Destinatario"),
                col("pesoTotalKg", "Peso (kg)"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (LogisticaAgendamento a : ags) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("codigo", a.getCodigoAgendamento());
            row.put("dataAgendada", str(a.getDataAgendada()));
            row.put("modalidade", a.getModalidade().name());
            row.put("status", a.getStatus().name());
            row.put("destinatario", safe(a.getDestinatarioNome()));
            row.put("pesoTotalKg", nvl(a.getPesoTotalKg()).setScale(2, RoundingMode.HALF_UP));
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.AGENDAMENTOS_CAPACIDADE, f, Map.of("totalAgendamentos", linhas.size()), colunas, linhas);
    }

    // 11: Separacao Produtividade
    private RelatorioLogisticoResponse relatorioSeparacaoProdutividade(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        IndicadoresLogisticaResponse ind = kpiService.calcularIndicadores(f.dataInicio(), f.dataFim(), empresaId, filialId);
        List<ColunaRelatorioDto> colunas = List.of(
                col("usuarioId", "Operador ID"),
                col("nome", "Operador"),
                col("lotesConcluidos", "Lotes"),
                col("linhasSeparadas", "Linhas"),
                col("unidadesSeparadas", "Unidades"),
                col("linhasPorHora", "Linhas/h"),
                col("unidadesPorHora", "UPH"),
                col("acuracidadePercent", "Acuracidade (%)"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (ProdutividadeFuncionarioDto p : ind.produtividadePorFuncionario()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("usuarioId", p.usuarioId());
            row.put("nome", p.nome());
            row.put("lotesConcluidos", p.lotesConcluidos());
            row.put("linhasSeparadas", p.linhasSeparadas());
            row.put("unidadesSeparadas", p.unidadesSeparadas());
            row.put("linhasPorHora", p.linhasPorHora());
            row.put("unidadesPorHora", p.unidadesPorHora());
            row.put("acuracidadePercent", p.acuracidadePercent());
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.SEPARACAO_PRODUTIVIDADE, f, Map.of("totalOperadores", linhas.size()), colunas, linhas);
    }

    // 12: Divergencias Separacao
    private RelatorioLogisticoResponse relatorioDivergenciasSeparacao(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaDivergenciaSeparacao> divs = divergenciaRepository
                .findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
                        empresaId, filialId, f.dataInicio().atStartOfDay(), f.dataFim().atTime(23, 59, 59))
                .stream()
                .filter(d -> f.status() == null || d.getStatusResolucao().name().equalsIgnoreCase(f.status()))
                .toList();
        Set<Long> loteIds = divs.stream().map(LogisticaDivergenciaSeparacao::getLoteId).collect(Collectors.toSet());
        Map<Long, String> codLotes = loteIds.isEmpty()
                ? Map.of()
                : separacaoLoteRepository.findByIdLogisticaSeparacaoLoteInAndEmpresaIdAndFilialId(loteIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaSeparacaoLote::getIdLogisticaSeparacaoLote, LogisticaSeparacaoLote::getCodigoLote, (a, b) -> a));

        List<ColunaRelatorioDto> colunas = List.of(
                col("lote", "Lote"),
                col("produtoId", "Produto ID"),
                col("tipo", "Tipo"),
                col("qtdEsperada", "Esperada"),
                col("qtdEncontrada", "Encontrada"),
                col("status", "Resolucao"),
                col("motivo", "Motivo"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (LogisticaDivergenciaSeparacao d : divs) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("lote", codLotes.getOrDefault(d.getLoteId(), "#" + d.getLoteId()));
            row.put("produtoId", d.getProdutoId());
            row.put("tipo", safe(d.getTipoDivergencia()));
            row.put("qtdEsperada", nvl(d.getQuantidadeEsperada()).setScale(2, RoundingMode.HALF_UP));
            row.put("qtdEncontrada", nvl(d.getQuantidadeEncontrada()).setScale(2, RoundingMode.HALF_UP));
            row.put("status", d.getStatusResolucao().name());
            row.put("motivo", safe(d.getMotivo()));
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.DIVERGENCIAS_SEPARACAO, f, Map.of("totalDivergencias", linhas.size()), colunas, linhas);
    }

    // 13: Cargas e Romaneios
    private RelatorioLogisticoResponse relatorioCargasRomaneios(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaCarga> cargas = buscarCargasFiltradas(f, empresaId, filialId);
        List<ColunaRelatorioDto> colunas = List.of(
                col("romaneio", "Romaneio"),
                col("manifesto", "Manifesto"),
                col("dataProgramada", "Data"),
                col("status", "Status"),
                col("pesoTotalKg", "Peso (kg)"),
                col("volumeTotalM3", "Cubagem (m3)"),
                col("volumesTotais", "Volumes"),
                col("sobrecarga", "Sobrecarga"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (LogisticaCarga c : cargas) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("romaneio", c.getNumeroRomaneio());
            row.put("manifesto", c.getCodigoManifesto());
            row.put("dataProgramada", str(c.getDataProgramada()));
            row.put("status", c.getStatus().name());
            row.put("pesoTotalKg", nvl(c.getPesoTotalKg()).setScale(2, RoundingMode.HALF_UP));
            row.put("volumeTotalM3", nvl(c.getVolumeTotalM3()).setScale(3, RoundingMode.HALF_UP));
            row.put("volumesTotais", c.getVolumesTotais());
            row.put("sobrecarga", c.isSobrecargaAutorizada() ? "AUTORIZADA" : "NAO");
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.CARGAS_ROMANEIOS, f, Map.of("totalCargas", linhas.size()), colunas, linhas);
    }

    // 14: Ocorrencias por Motivo
    private RelatorioLogisticoResponse relatorioOcorrencias(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        Specification<LogisticaOcorrencia> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("ocorridoEm"), f.dataInicio().atStartOfDay()),
                (root, q, cb) -> cb.lessThanOrEqualTo(root.get("ocorridoEm"), f.dataFim().atTime(23, 59, 59)),
                f.status() != null ? (root, q, cb) -> cb.equal(cb.upper(root.get("status").as(String.class)), f.status()) : null);
        List<LogisticaOcorrencia> ocorrencias = ocorrenciaRepository.findAll(spec);
        Set<Long> motIds = ocorrencias.stream().map(LogisticaOcorrencia::getMotivoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> motDesc = motIds.isEmpty()
                ? Map.of()
                : motivoRepository.findByIdLogisticaMotivoOcorrenciaInAndEmpresaIdAndFilialId(motIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaMotivoOcorrencia::getIdLogisticaMotivoOcorrencia, LogisticaMotivoOcorrencia::getDescricao, (a, b) -> a));

        List<ColunaRelatorioDto> colunas = List.of(
                col("id", "ID"),
                col("ocorridoEm", "Ocorrido Em"),
                col("tipoCodigo", "Tipo"),
                col("motivo", "Motivo"),
                col("encaminhamento", "Encaminhamento"),
                col("status", "Status"),
                col("descricao", "Descricao"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (LogisticaOcorrencia oc : ocorrencias) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", oc.getIdLogisticaOcorrencia());
            row.put("ocorridoEm", str(oc.getOcorridoEm()));
            row.put("tipoCodigo", oc.getTipoCodigo());
            row.put("motivo", oc.getMotivoId() != null ? motDesc.getOrDefault(oc.getMotivoId(), "-") : "-");
            row.put("encaminhamento", oc.getEncaminhamento().name());
            row.put("status", oc.getStatus().name());
            row.put("descricao", oc.getDescricao());
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.OCORRENCIAS_POR_MOTIVO, f, Map.of("totalOcorrencias", linhas.size()), colunas, linhas);
    }

    // 15: Retornos e Devolucoes
    private RelatorioLogisticoResponse relatorioRetornosDevolucoes(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaRetornoMercadoria> retornos = buscarRetornosPeriodo(f, empresaId, filialId);
        List<Long> retIds = retornos.stream().map(LogisticaRetornoMercadoria::getIdLogisticaRetornoMercadoria).toList();
        List<LogisticaRetornoItem> itens = retIds.isEmpty()
                ? List.of()
                : retornoItemRepository.findByRetornoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(
                        retIds, empresaId, filialId);
        Map<Long, LogisticaRetornoMercadoria> retMap = retornos.stream()
                .collect(Collectors.toMap(LogisticaRetornoMercadoria::getIdLogisticaRetornoMercadoria, r -> r, (a, b) -> a));
        Map<Long, String> prodNomes = carregarNomesProdutos(itens.stream().map(LogisticaRetornoItem::getProdutoId).collect(Collectors.toSet()), empresaId, filialId);

        List<ColunaRelatorioDto> colunas = List.of(
                col("retornoId", "Retorno ID"),
                col("cargaId", "Carga ID"),
                col("status", "Status Retorno"),
                col("produto", "Produto"),
                col("quantidade", "Qtd Retornada"),
                col("condicaoFisica", "Condicao Fisica"),
                col("acaoDestino", "Acao Destino"),
                col("estoqueMovId", "Mov. Estoque"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (LogisticaRetornoItem it : itens) {
            LogisticaRetornoMercadoria r = retMap.get(it.getRetornoId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("retornoId", it.getRetornoId());
            row.put("cargaId", r != null ? r.getCargaId() : null);
            row.put("status", r != null ? r.getStatus().name() : "-");
            row.put("produto", prodNomes.getOrDefault(it.getProdutoId(), "Produto #" + it.getProdutoId()));
            row.put("quantidade", nvl(it.getQuantidadeRetornada()).setScale(2, RoundingMode.HALF_UP));
            row.put("condicaoFisica", it.getCondicaoFisica().name());
            row.put("acaoDestino", it.getAcaoDestino().name());
            row.put("estoqueMovId", it.getEstoqueMovimentacaoId() != null ? it.getEstoqueMovimentacaoId() : "-");
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.RETORNOS_DEVOLUCOES, f, Map.of("totalItensRetornados", linhas.size()), colunas, linhas);
    }

    // 16: Avarias e Perdas no Transporte
    private RelatorioLogisticoResponse relatorioAvariasPerdas(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaRetornoMercadoria> retornos = buscarRetornosPeriodo(f, empresaId, filialId);
        List<Long> retIds = retornos.stream().map(LogisticaRetornoMercadoria::getIdLogisticaRetornoMercadoria).toList();
        List<LogisticaRetornoItem> avarias = retIds.isEmpty()
                ? List.of()
                : retornoItemRepository.findByRetornoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(
                        retIds, empresaId, filialId)
                        .stream()
                        .filter(i -> i.getCondicaoFisica() == CondicaoFisicaRetorno.AVARIADO
                                || i.getAcaoDestino() == AcaoDestinoRetorno.REGISTRAR_AVARIA
                                || i.getAcaoDestino() == AcaoDestinoRetorno.REGISTRAR_PERDA)
                        .toList();
        Set<Long> prodIds = avarias.stream().map(LogisticaRetornoItem::getProdutoId).collect(Collectors.toSet());
        Map<Long, Produto> prods = prodIds.isEmpty()
                ? Map.of()
                : produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Produto::getIdProduto, p -> p, (a, b) -> a));

        List<ColunaRelatorioDto> colunas = List.of(
                col("retornoId", "Retorno ID"),
                col("produto", "Produto"),
                col("quantidade", "Qtd"),
                col("condicaoFisica", "Condicao"),
                col("acaoDestino", "Acao"),
                col("custoEstimado", "Custo Estimado (R$)"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        BigDecimal custoTotal = BigDecimal.ZERO;
        for (LogisticaRetornoItem it : avarias) {
            Produto p = prods.get(it.getProdutoId());
            BigDecimal custo = p != null ? nvl(p.getCusto()).multiply(nvl(it.getQuantidadeRetornada())).setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
            custoTotal = custoTotal.add(custo);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("retornoId", it.getRetornoId());
            row.put("produto", p != null ? p.getDescricao() : "Produto #" + it.getProdutoId());
            row.put("quantidade", nvl(it.getQuantidadeRetornada()).setScale(2, RoundingMode.HALF_UP));
            row.put("condicaoFisica", it.getCondicaoFisica().name());
            row.put("acaoDestino", it.getAcaoDestino().name());
            row.put("custoEstimado", custo);
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.AVARIAS_PERDAS_TRANSPORTE, f,
                Map.of("totalItensAvariaPerda", linhas.size(), "custoTotalEstimado", custoTotal.setScale(2, RoundingMode.HALF_UP)),
                colunas, linhas);
    }

    // 17: Comprovantes POD e Qualidade
    private RelatorioLogisticoResponse relatorioComprovantesPod(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaComprovanteEntrega> pods = comprovanteRepository
                .findByEmpresaIdAndFilialIdAndEntregueEmBetweenOrderByEntregueEmDesc(
                        empresaId, filialId, f.dataInicio().atStartOfDay(), f.dataFim().atTime(23, 59, 59));
        Set<Long> ordIds = pods.stream().map(LogisticaComprovanteEntrega::getOrdemEntregaId).collect(Collectors.toSet());
        Map<Long, LogisticaOrdemEntrega> ordens = ordIds.isEmpty()
                ? Map.of()
                : ordemRepository.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(ordIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(LogisticaOrdemEntrega::getIdLogisticaOrdemEntrega, o -> o, (a, b) -> a));
        Map<Long, LogisticaQuestionarioQualidade> questByPod = ordIds.isEmpty()
                ? Map.of()
                : questionarioRepository.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByRespondidoEmDesc(ordIds, empresaId, filialId)
                        .stream()
                        .filter(q -> q.getComprovanteId() != null)
                        .collect(Collectors.toMap(LogisticaQuestionarioQualidade::getComprovanteId, q -> q, (a, b) -> a));

        List<ColunaRelatorioDto> colunas = List.of(
                col("podId", "POD ID"),
                col("numeroOrdem", "Ordem"),
                col("tipoEntrega", "Tipo Entrega"),
                col("recebedor", "Recebedor"),
                col("entregueEm", "Entregue Em"),
                col("notaQualidade", "Nota Qualidade"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (LogisticaComprovanteEntrega pod : pods) {
            LogisticaOrdemEntrega o = ordens.get(pod.getOrdemEntregaId());
            if (f.clienteId() != null && (o == null || !Objects.equals(o.getClienteId(), f.clienteId()))) continue;
            LogisticaQuestionarioQualidade q = questByPod.get(pod.getIdLogisticaComprovanteEntrega());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("podId", pod.getIdLogisticaComprovanteEntrega());
            row.put("numeroOrdem", o != null ? o.getNumeroOrdem() : "#" + pod.getOrdemEntregaId());
            row.put("tipoEntrega", pod.getTipoEntrega().name());
            row.put("recebedor", pod.getRecebedorNome());
            row.put("entregueEm", str(pod.getEntregueEm()));
            row.put("notaQualidade", q != null ? q.getNotaGeral() : "-");
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.COMPROVANTES_POD, f, Map.of("totalComprovantes", linhas.size()), colunas, linhas);
    }

    // 18: Custo Logistico e Frete
    private RelatorioLogisticoResponse relatorioCustoFrete(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaOrdemEntrega> ordens = buscarOrdensFiltradas(f, null, empresaId, filialId).stream()
                .filter(o -> o.getStatus() != OrdemEntregaStatus.CANCELADA)
                .toList();
        List<ColunaRelatorioDto> colunas = List.of(
                col("numeroOrdem", "Ordem"),
                col("dataProgramada", "Data"),
                col("clienteNome", "Cliente"),
                col("pesoTotalKg", "Peso (kg)"),
                col("valorFrete", "Frete (R$)"),
                col("custoPorKg", "R$/kg"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        BigDecimal totalFrete = BigDecimal.ZERO;
        for (LogisticaOrdemEntrega o : ordens) {
            BigDecimal frete = nvl(o.getValorFrete());
            BigDecimal peso = nvl(o.getPesoTotalKg());
            totalFrete = totalFrete.add(frete);
            BigDecimal porKg = peso.signum() > 0 ? frete.divide(peso, 2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("numeroOrdem", o.getNumeroOrdem());
            row.put("dataProgramada", str(o.getDataProgramada()));
            row.put("clienteNome", safe(o.getClienteNome()));
            row.put("pesoTotalKg", peso.setScale(2, RoundingMode.HALF_UP));
            row.put("valorFrete", frete.setScale(2, RoundingMode.HALF_UP));
            row.put("custoPorKg", porKg);
            linhas.add(row);
        }
        BigDecimal medio = linhas.isEmpty()
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : totalFrete.divide(BigDecimal.valueOf(linhas.size()), 2, RoundingMode.HALF_UP);
        return build(TipoRelatorioLogistico.CUSTO_FRETE_LOGISTICO, f,
                Map.of("freteTotal", totalFrete.setScale(2, RoundingMode.HALF_UP), "custoMedioPorEntrega", medio),
                colunas, linhas);
    }

    // 19: SLA, OTIF e Lead Time
    private RelatorioLogisticoResponse relatorioSlaOtif(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        IndicadoresLogisticaResponse ind = kpiService.calcularIndicadores(f.dataInicio(), f.dataFim(), empresaId, filialId);
        List<ColunaRelatorioDto> colunas = List.of(
                col("indicador", "Indicador"),
                col("valor", "Valor"),
                col("unidade", "Unidade"));
        List<Map<String, Object>> linhas = List.of(
                kpiRow("OTIF", ind.otifPercent(), "%"),
                kpiRow("On-Time", ind.onTimePercent(), "%"),
                kpiRow("In-Full", ind.inFullPercent(), "%"),
                kpiRow("Order Fill Rate", ind.orderFillRatePercent(), "%"),
                kpiRow("Line Fill Rate", ind.lineFillRatePercent(), "%"),
                kpiRow("Unit Fill Rate", ind.unitFillRatePercent(), "%"),
                kpiRow("Lead Time Medio", ind.leadTimeMediaHoras(), "horas"),
                kpiRow("Lead Time P50", ind.leadTimeP50Horas(), "horas"),
                kpiRow("Lead Time P90", ind.leadTimeP90Horas(), "horas"),
                kpiRow("Ocupacao Efetiva Media", ind.ocupacaoEfetivaMediaPercent(), "%"),
                kpiRow("Custo Medio por Entrega", ind.custoLogisticoMedioPorEntrega(), "R$"));
        return build(TipoRelatorioLogistico.SLA_OTIF_PERIODO, f,
                Map.of("entregasConsideradas", ind.totalEntregasConsideradas(),
                        "canceladasExcluidas", ind.totalCanceladasExcluidasDenominador()),
                colunas, linhas);
    }

    // 20: Custodia Logistica de Estoque
    private RelatorioLogisticoResponse relatorioCustodia(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        List<LogisticaCustodiaMovimento> movs = custodiaRepository
                .findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
                        empresaId, filialId, f.dataInicio().atStartOfDay(), f.dataFim().atTime(23, 59, 59));
        Map<Long, String> prodNomes = carregarNomesProdutos(
                movs.stream().map(LogisticaCustodiaMovimento::getProdutoId).collect(Collectors.toSet()), empresaId, filialId);
        List<ColunaRelatorioDto> colunas = List.of(
                col("criadoEm", "Data/Hora"),
                col("vendaId", "Venda ID"),
                col("produto", "Produto"),
                col("tipoMovimento", "Tipo Movimento"),
                col("statusCustodia", "Status Custodia"),
                col("quantidade", "Quantidade"),
                col("observacao", "Observacao"));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (LogisticaCustodiaMovimento m : movs) {
            if (f.status() != null && !m.getStatusCustodia().name().equalsIgnoreCase(f.status())) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("criadoEm", str(m.getCriadoEm()));
            row.put("vendaId", m.getVendaId());
            row.put("produto", prodNomes.getOrDefault(m.getProdutoId(), "Produto #" + m.getProdutoId()));
            row.put("tipoMovimento", m.getTipoMovimento().name());
            row.put("statusCustodia", m.getStatusCustodia().name());
            row.put("quantidade", nvl(m.getQuantidade()).setScale(2, RoundingMode.HALF_UP));
            row.put("observacao", safe(m.getObservacao()));
            linhas.add(row);
        }
        return build(TipoRelatorioLogistico.CUSTODIA_ESTOQUE_LOGISTICO, f, Map.of("totalMovimentos", linhas.size()), colunas, linhas);
    }

    // --- Helpers de busca e formatacao ---

    private List<LogisticaOrdemEntrega> buscarOrdensFiltradas(
            FiltroRelatorioLogistico f, OrdemEntregaStatus statusFixo, Long empresaId, Long filialId) {
        Set<Long> ordensFiltroFrota = null;
        if (f.motoristaId() != null || f.veiculoId() != null) {
            List<LogisticaCarga> cargasFrota = buscarCargasFiltradas(f, empresaId, filialId);
            List<Long> cids = cargasFrota.stream().map(LogisticaCarga::getIdLogisticaCarga).toList();
            ordensFiltroFrota = cids.isEmpty()
                    ? Set.of()
                    : paradaRepository.findByCargaIdInAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
                            cids, empresaId, filialId).stream().map(LogisticaCargaParada::getOrdemEntregaId).collect(Collectors.toSet());
            if (ordensFiltroFrota.isEmpty()) {
                return List.of();
            }
        }
        Set<Long> finalOrdIds = ordensFiltroFrota;
        OrdemEntregaStatus stAlvo = statusFixo != null ? statusFixo : parseOrdemStatus(f.status());
        Specification<LogisticaOrdemEntrega> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("dataProgramada"), f.dataInicio()),
                (root, q, cb) -> cb.lessThanOrEqualTo(root.get("dataProgramada"), f.dataFim()),
                f.clienteId() != null ? (root, q, cb) -> cb.equal(root.get("clienteId"), f.clienteId()) : null,
                f.regiaoId() != null ? (root, q, cb) -> cb.equal(root.get("regiaoId"), f.regiaoId()) : null,
                stAlvo != null ? (root, q, cb) -> cb.equal(root.get("status"), stAlvo) : null,
                finalOrdIds != null ? (root, q, cb) -> root.get("idLogisticaOrdemEntrega").in(finalOrdIds) : null);
        return ordemRepository.findAll(spec);
    }

    private List<LogisticaCarga> buscarCargasFiltradas(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        CargaStatus st = parseCargaStatus(f.status());
        Specification<LogisticaCarga> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("dataProgramada"), f.dataInicio()),
                (root, q, cb) -> cb.lessThanOrEqualTo(root.get("dataProgramada"), f.dataFim()),
                f.motoristaId() != null ? (root, q, cb) -> cb.equal(root.get("motoristaId"), f.motoristaId()) : null,
                f.veiculoId() != null ? (root, q, cb) -> cb.equal(root.get("veiculoId"), f.veiculoId()) : null,
                f.regiaoId() != null ? (root, q, cb) -> cb.equal(root.get("regiaoId"), f.regiaoId()) : null,
                st != null ? (root, q, cb) -> cb.equal(root.get("status"), st) : null);
        return cargaRepository.findAll(spec);
    }

    private List<LogisticaRetornoMercadoria> buscarRetornosPeriodo(FiltroRelatorioLogistico f, Long empresaId, Long filialId) {
        Specification<LogisticaRetornoMercadoria> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("criadoEm"), f.dataInicio().atStartOfDay()),
                (root, q, cb) -> cb.lessThanOrEqualTo(root.get("criadoEm"), f.dataFim().atTime(23, 59, 59)));
        return retornoRepository.findAll(spec);
    }

    private Map<Long, LogisticaComprovanteEntrega> mapUltimoPodPorOrdem(List<Long> ordemIds, Long empresaId, Long filialId) {
        if (ordemIds.isEmpty()) return Map.of();
        Map<Long, LogisticaComprovanteEntrega> map = new HashMap<>();
        for (LogisticaComprovanteEntrega pod : comprovanteRepository
                .findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByEntregueEmAsc(ordemIds, empresaId, filialId)) {
            map.put(pod.getOrdemEntregaId(), pod);
        }
        return map;
    }

    private Map<Long, String> carregarNomesProdutos(Set<Long> prodIds, Long empresaId, Long filialId) {
        if (prodIds.isEmpty()) return Map.of();
        return produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(prodIds, empresaId, filialId)
                .stream().collect(Collectors.toMap(Produto::getIdProduto, Produto::getDescricao, (a, b) -> a));
    }

    private boolean isAtrasada(LogisticaOrdemEntrega o, LogisticaComprovanteEntrega pod, LocalDate hoje) {
        if (o.getDataProgramada() == null || o.getStatus() == OrdemEntregaStatus.CANCELADA) return false;
        if (o.getStatus() == OrdemEntregaStatus.ENTREGUE || o.getStatus() == OrdemEntregaStatus.PARCIALMENTE_ENTREGUE) {
            return pod != null && pod.getEntregueEm() != null && pod.getEntregueEm().toLocalDate().isAfter(o.getDataProgramada());
        }
        return o.getDataProgramada().isBefore(hoje);
    }

    private RelatorioLogisticoResponse build(
            TipoRelatorioLogistico tipo,
            FiltroRelatorioLogistico f,
            Map<String, Object> resumo,
            List<ColunaRelatorioDto> colunas,
            List<Map<String, Object>> linhas) {
        return new RelatorioLogisticoResponse(
                tipo,
                tipo.getTitulo(),
                tipo.getDescricao(),
                f.dataInicio(),
                f.dataFim(),
                LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS),
                linhas.size(),
                resumo,
                colunas,
                linhas);
    }

    private static ColunaRelatorioDto col(String chave, String titulo) {
        return new ColunaRelatorioDto(chave, titulo);
    }

    private static Map<String, Object> kpiRow(String indicador, Object valor, String unidade) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("indicador", indicador);
        m.put("valor", valor);
        m.put("unidade", unidade);
        return m;
    }

    private OrdemEntregaStatus parseOrdemStatus(String s) {
        if (s == null) return null;
        try {
            return OrdemEntregaStatus.valueOf(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private CargaStatus parseCargaStatus(String s) {
        if (s == null) return null;
        try {
            return CargaStatus.valueOf(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String safe(String s) {
        return s == null || s.isBlank() ? "-" : s.trim();
    }

    private String str(Object o) {
        return o == null ? "-" : o.toString();
    }
}
