package com.apexgestor.financeiro.forecast;

import DTO.CalcularForecastPreviaRequestDTO;
import DTO.CentroCustoResponseDTO;
import DTO.ForecastAcuraciaLinhaDTO;
import DTO.ForecastAcuraciaResponseDTO;
import DTO.ForecastAcuraciaVersaoDTO;
import DTO.ForecastCelulaMensalDTO;
import DTO.ForecastComparativoCenariosResponseDTO;
import DTO.ForecastComparativoExercicioResponseDTO;
import DTO.ForecastDetalheResponseDTO;
import DTO.ForecastDreLinhaDTO;
import DTO.ForecastOpcoesResponseDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastResumoDTO;
import DTO.OrcamentoFilialOpcaoDTO;
import DTO.OrcamentoResumoDTO;
import DTO.PlanoContasResponseDTO;
import Model.ForecastLinhaDreMensal;
import Model.ForecastPlanejamento;
import Model.ForecastPremissa;
import Model.ForecastVersao;
import Model.StatusConfiabilidadeIndicador;
import Model.StatusVersaoForecast;
import Model.TipoCenarioForecast;
import Repository.ForecastLinhaDreMensalRepository;
import Repository.ForecastPlanejamentoRepository;
import Repository.ForecastPremissaRepository;
import Repository.ForecastVersaoRepository;
import Service.AuthorizationService;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.EstrategiaContextoFinanceiroService;
import Service.EstrategiaContextoFinanceiroService.ContextoCapitalGiroECiclos;
import Service.EstrategiaContextoFinanceiroService.ContextoDreMes;
import Service.EstrategiaContextoFinanceiroService.ContextoFluxoCaixaEstendido;
import Service.EstrategiaContextoFinanceiroService.ContextoOrcamentoAprovado;
import Service.ForecastCalculoEngine;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.shared.security.CsvSanitizer;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Consultas, simulacao previa, comparativos multi-cenario/exercicio, acuracia
 * e exportacao auditada (JSON/CSV com sanitizacao anti-injection) do Forecast.
 */
@Component
public class ForecastConsultaExportService {

    private final ForecastPlanejamentoRepository planejamentoRepository;
    private final ForecastVersaoRepository versaoRepository;
    private final ForecastPremissaRepository premissaRepository;
    private final ForecastLinhaDreMensalRepository linhaDreRepository;
    private final EstrategiaContextoFinanceiroService contextoService;
    private final ForecastCalculoEngine calculoEngine;
    private final AuthorizationService authorizationService;
    private final ForecastSupport support;

    public ForecastConsultaExportService(
            ForecastPlanejamentoRepository planejamentoRepository,
            ForecastVersaoRepository versaoRepository,
            ForecastPremissaRepository premissaRepository,
            ForecastLinhaDreMensalRepository linhaDreRepository,
            EstrategiaContextoFinanceiroService contextoService,
            ForecastCalculoEngine calculoEngine,
            AuthorizationService authorizationService,
            ForecastSupport support) {
        this.planejamentoRepository = planejamentoRepository;
        this.versaoRepository = versaoRepository;
        this.premissaRepository = premissaRepository;
        this.linhaDreRepository = linhaDreRepository;
        this.contextoService = contextoService;
        this.calculoEngine = calculoEngine;
        this.authorizationService = authorizationService;
        this.support = support;
    }

    public ForecastOpcoesResponseDTO obterOpcoes(
            Integer anoExercicio,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        int ano = anoExercicio == null ? YearMonth.now().getYear() : anoExercicio;
        List<OrcamentoFilialOpcaoDTO> filiais = contextoService.listarFiliaisAtivas(empresaId, currentFilialId);
        List<PlanoContasResponseDTO> plano = contextoService.listarArvorePlanoContas(empresaId, currentFilialId);
        List<CentroCustoResponseDTO> centros = contextoService.listarCentrosCustoEmpresa(empresaId, currentFilialId);
        List<OrcamentoResumoDTO> orcamentosAprovados = contextoService.listarOrcamentosAprovados(
                empresaId, currentFilialId, support.podeConsolidar(request));

        YearMonth fimHist = YearMonth.now().minusMonths(1);
        YearMonth iniHist = fimHist.minusMonths(11);
        List<ContextoDreMes> hist = contextoService.apurarSerieHistoricaDreMensal(
                empresaId, currentFilialId, null, false, null, iniHist, fimHist);
        int mesesComMov = (int) hist.stream().filter(ContextoDreMes::possuiHistoricoOperacional).count();

        Set<ApexPermission> perms = authorizationService.currentPermissions(request);
        boolean podeGerenciar = perms.contains(ApexPermission.FORECAST_MANAGE);
        boolean podeExportar = perms.contains(ApexPermission.REPORT_EXPORT);

        return new ForecastOpcoesResponseDTO(
                ano,
                YearMonth.now().toString(),
                filiais,
                plano,
                centros,
                orcamentosAprovados,
                support.catalogoMetodos(),
                support.catalogoCenarios(),
                contextoService.consultarParametros(empresaId, currentFilialId),
                mesesComMov,
                podeGerenciar,
                podeExportar);
    }

    public List<ForecastResumoDTO> listar(
            Integer anoExercicio,
            TipoCenarioForecast tipoCenario,
            StatusVersaoForecast status,
            Long filialFiltroId,
            Boolean somenteAtivos,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        if (filialFiltroId != null) {
            contextoService.validarFilialDoTenant(empresaId, filialFiltroId);
        }
        List<ForecastPlanejamento> lista = anoExercicio != null
                ? planejamentoRepository.findByEmpresaIdAndAnoReferenciaOrderByCriadoEmDesc(empresaId, anoExercicio)
                : planejamentoRepository.findByEmpresaIdOrderByAnoReferenciaDescCriadoEmDesc(empresaId);

        boolean podeConsolidar = support.podeConsolidar(request);

        List<ForecastResumoDTO> saida = new ArrayList<>();
        for (ForecastPlanejamento p : lista) {
            if (p.isEscopoMultifilial() && !podeConsolidar) {
                continue;
            }
            if (!p.isEscopoMultifilial() && !Objects.equals(p.getFilialId(), currentFilialId)) {
                continue;
            }
            if (Boolean.TRUE.equals(somenteAtivos) && !p.isAtivo()) {
                continue;
            }
            if (filialFiltroId != null && !p.isEscopoMultifilial() && !Objects.equals(p.getFilialId(), filialFiltroId)) {
                continue;
            }
            Optional<ForecastVersao> vVigOpt = support.resolverVersaoVigente(p, empresaId);
            if (vVigOpt.isPresent()) {
                ForecastVersao v = vVigOpt.get();
                if (tipoCenario != null && v.getCenario() != tipoCenario) {
                    continue;
                }
                if (status != null && v.getStatus() != status) {
                    continue;
                }
            } else if (tipoCenario != null || status != null) {
                continue;
            }
            saida.add(support.toResumoDto(p, vVigOpt.orElse(null)));
        }
        return saida;
    }

    public ForecastDetalheResponseDTO detalhar(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        ForecastVersao selecionada = versaoId != null
                ? support.carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId)
                : support.resolverVersaoVigente(plan, empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de forecast nao encontrada."));

        boolean filtroAdHoc = filialFiltroId != null || consolidarFiliais != null || centroCustoFiltroId != null;
        if (filtroAdHoc) {
            support.validarEscopoConsulta(plan, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId);
        }

        List<ForecastPremissa> premissasEnt = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        selecionada.getIdForecastVersao(), empresaId);
        ForecastProjecaoCalculadaDTO projecao = (!filtroAdHoc
                && selecionada.getStatus() == StatusVersaoForecast.PUBLICADO
                && selecionada.getSnapshotJson() != null
                && !selecionada.getSnapshotJson().isBlank())
                ? support.desserializarSnapshot(selecionada.getSnapshotJson())
                : support.calcularProjecaoParaVersao(plan, selecionada, premissasEnt,
                        filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId,
                        support.podeConsolidar(request));

        return support.montarDetalheDto(plan, selecionada, versoes, premissasEnt, projecao, request);
    }

    public ForecastProjecaoCalculadaDTO simularPrevia(
            CalcularForecastPreviaRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        boolean consol = Boolean.TRUE.equals(body.consolidarFiliais());
        boolean permitirReb = Boolean.TRUE.equals(body.permitirRebaixamentoMetodo());
        if (!consol && body.filialFiltroId() != null) {
            contextoService.validarFilialDoTenant(empresaId, body.filialFiltroId());
        }
        Long filialAlvo = consol
                ? currentFilialId
                : (body.filialFiltroId() != null ? body.filialFiltroId() : currentFilialId);
        contextoService.validarCentroCustoDoTenant(
                empresaId, currentFilialId, filialAlvo, consol, body.centroCustoFiltroId());
        support.validarPremissasCenario(body.premissasCenario());
        support.validarRegrasInput(body.regrasLinhas(), empresaId, currentFilialId, filialAlvo, consol);

        YearMonth inicioProj = support.resolverCompetenciaInicio(body.competenciaInicio(), body.anoReferencia());
        YearMonth dataBaseCorte = support.resolverDataBaseCorte(inicioProj);
        int janelaHist = body.janelaHistoricaMeses() == null ? ForecastSupport.DEFAULT_HISTORICO_MESES : body.janelaHistoricaMeses();
        int lookback = Math.max(janelaHist, 12);

        List<ContextoDreMes> historico = contextoService.apurarSerieHistoricaDreMensal(
                empresaId,
                currentFilialId,
                body.filialFiltroId(),
                consol,
                body.centroCustoFiltroId(),
                dataBaseCorte.minusMonths(lookback - 1L),
                YearMonth.now().isAfter(dataBaseCorte) ? YearMonth.now() : dataBaseCorte);

        Optional<ContextoOrcamentoAprovado> orcAprov = contextoService.buscarOrcamentoAprovadoExercicio(
                empresaId,
                currentFilialId,
                body.filialFiltroId(),
                consol,
                body.centroCustoFiltroId(),
                body.orcamentoReferenciaId(),
                body.versaoOrcamentoRefId(),
                body.anoReferencia(),
                support.podeConsolidar(request));

        ContextoCapitalGiroECiclos cg = contextoService.consultarCapitalGiroECiclos(
                empresaId, currentFilialId, body.filialFiltroId(), consol, dataBaseCorte.toString());

        LocalDate dataFimEst = inicioProj.plusMonths(body.horizonteMeses() - 1L).atEndOfMonth();
        ContextoFluxoCaixaEstendido fluxo = contextoService.consultarFluxoCaixaEstendido(
                empresaId,
                currentFilialId,
                body.filialFiltroId(),
                consol,
                body.centroCustoFiltroId(),
                LocalDate.now(),
                dataFimEst);

        Collection<Model.PlanoContasGerencial> contasEscopo = support.carregarContasEscopo(
                empresaId, currentFilialId, body.filialFiltroId(), consol);

        return calculoEngine.calcularProjecaoCompleta(
                contextoService.getEstruturaDre17Linhas(),
                body.anoReferencia(),
                inicioProj,
                dataBaseCorte,
                body.horizonteMeses(),
                janelaHist,
                body.tipoCenario() == null ? TipoCenarioForecast.REALISTA : body.tipoCenario(),
                body.metodoPrincipal() == null ? Model.MetodoForecast.MEDIA_MOVEL : body.metodoPrincipal(),
                permitirReb,
                body.premissasCenario(),
                body.regrasLinhas(),
                historico,
                orcAprov,
                cg,
                fluxo,
                contasEscopo);
    }

    public ForecastComparativoCenariosResponseDTO compararCenarios(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = versaoId != null
                ? support.carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId)
                : support.resolverVersaoVigente(plan, empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de forecast nao encontrada."));
        support.validarEscopoConsulta(plan, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId);

        boolean consol = consolidarFiliais != null ? consolidarFiliais : plan.isEscopoMultifilial();
        Long filialSlice = consol ? null : (filialFiltroId != null ? filialFiltroId : plan.getFilialId());
        Long ccSlice = centroCustoFiltroId != null ? centroCustoFiltroId : plan.getCentroCustoPadraoId();

        List<ForecastPremissa> premissas = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);

        YearMonth inicioProj = support.parseYm(versao.getCompetenciaInicio());
        YearMonth corte = support.parseYm(versao.getDataBaseCorte());
        int lookback = Math.max(versao.getMesesHistoricoAnalisados(), 12);

        List<ContextoDreMes> historico = contextoService.apurarSerieHistoricaDreMensal(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                corte.minusMonths(lookback - 1L),
                YearMonth.now().isAfter(corte) ? YearMonth.now() : corte);
        Optional<ContextoOrcamentoAprovado> orcAprov = contextoService.buscarOrcamentoAprovadoExercicio(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                plan.getOrcamentoReferenciaId(), versao.getOrcamentoVersaoRefId(), plan.getAnoReferencia(),
                support.podeConsolidar(request));
        ContextoCapitalGiroECiclos cg = contextoService.consultarCapitalGiroECiclos(
                empresaId, currentFilialId, filialSlice, consol, corte.toString());
        ContextoFluxoCaixaEstendido fluxo = contextoService.consultarFluxoCaixaEstendido(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                LocalDate.now(), support.parseYm(versao.getCompetenciaFim()).atEndOfMonth());

        return calculoEngine.construirComparativoCenarios(
                plan.getIdForecastPlanejamento(),
                versao.getIdForecastVersao(),
                contextoService.getEstruturaDre17Linhas(),
                plan.getAnoReferencia(),
                inicioProj,
                corte,
                versao.getHorizonteMeses(),
                versao.getMesesHistoricoAnalisados(),
                versao.getMetodoPrincipal(),
                versao.isPermitirRebaixamentoMetodo(),
                support.desserializarPremissasCenario(versao.getPremissasCenarioJson()),
                support.extrairRegrasDePremissas(premissas),
                historico,
                orcAprov,
                cg,
                fluxo,
                support.carregarContasEscopo(empresaId, currentFilialId, filialSlice, consol));
    }

    public ForecastComparativoExercicioResponseDTO compararExercicio(
            Long forecastId,
            Long versaoId,
            Long orcamentoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = versaoId != null
                ? support.carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId)
                : support.resolverVersaoVigente(plan, empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de forecast nao encontrada."));
        support.validarEscopoConsulta(plan, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId);

        boolean filtroAdHoc = filialFiltroId != null || consolidarFiliais != null || centroCustoFiltroId != null;
        boolean consol = consolidarFiliais != null ? consolidarFiliais : plan.isEscopoMultifilial();
        Long filialSlice = consol ? null : (filialFiltroId != null ? filialFiltroId : plan.getFilialId());
        Long ccSlice = centroCustoFiltroId != null ? centroCustoFiltroId : plan.getCentroCustoPadraoId();

        ForecastProjecaoCalculadaDTO proj;
        if (!filtroAdHoc
                && versao.getStatus() == StatusVersaoForecast.PUBLICADO
                && versao.getSnapshotJson() != null
                && !versao.getSnapshotJson().isBlank()) {
            proj = support.desserializarSnapshot(versao.getSnapshotJson());
        } else {
            List<ForecastPremissa> premissas = premissaRepository
                    .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                            versao.getIdForecastVersao(), empresaId);
            proj = support.calcularProjecaoParaVersao(
                    plan, versao, premissas, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                    empresaId, currentFilialId, support.podeConsolidar(request));
        }

        Map<YearMonth, Map<Integer, BigDecimal>> fcPorMesLinha = new LinkedHashMap<>();
        for (ForecastDreLinhaDTO linha : proj.dreProjetada17Linhas()) {
            for (ForecastCelulaMensalDTO c : linha.meses()) {
                YearMonth ym = YearMonth.parse(c.competenciaAnoMes());
                BigDecimal val = switch (versao.getCenario()) {
                    case OTIMISTA -> c.valorOtimista();
                    case PESSIMISTA -> c.valorPessimista();
                    case PERSONALIZADO -> c.valorPersonalizado();
                    default -> c.valorRealista();
                };
                fcPorMesLinha.computeIfAbsent(ym, ignored -> new LinkedHashMap<>()).put(linha.numeroLinha(), val);
            }
        }

        int ano = plan.getAnoReferencia();
        List<ContextoDreMes> dreAno = contextoService.apurarSerieHistoricaDreMensal(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                YearMonth.of(ano, 1), YearMonth.of(ano, 12));

        Long orcTarget = orcamentoId != null ? orcamentoId : plan.getOrcamentoReferenciaId();
        Long orcVerTarget = orcamentoId != null ? null : versao.getOrcamentoVersaoRefId();
        Optional<ContextoOrcamentoAprovado> orcAprov = contextoService.buscarOrcamentoAprovadoExercicio(
                empresaId, currentFilialId, filialSlice, consol, ccSlice, orcTarget, orcVerTarget, ano,
                support.podeConsolidar(request));

        return calculoEngine.construirComparativoExercicio(
                plan.getIdForecastPlanejamento(),
                versao.getIdForecastVersao(),
                ano,
                contextoService.getEstruturaDre17Linhas(),
                versao.getCenario(),
                fcPorMesLinha,
                proj.fluxoCaixaMensal(),
                proj.ncgMensal(),
                dreAno,
                orcAprov,
                contextoService.consultarParametros(empresaId, currentFilialId));
    }

    public ForecastAcuraciaResponseDTO consultarAcuracia(
            Long forecastId,
            Long versaoId,
            Integer linhaDre,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        if (linhaDre != null && (linhaDre < 1 || linhaDre > 17)) {
            throw new IllegalArgumentException("linhaDre deve estar entre 1 e 17.");
        }
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        if (versoes.isEmpty()) {
            throw new EntityNotFoundException("Nenhuma versao encontrada para o forecast.");
        }
        ForecastVersao alvo = versaoId != null
                ? support.carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId)
                : support.resolverVersaoVigente(plan, empresaId).orElse(versoes.get(0));

        YearMonth minComp = YearMonth.parse(alvo.getCompetenciaInicio());
        YearMonth maxComp = YearMonth.parse(alvo.getCompetenciaFim());
        for (ForecastVersao v : versoes) {
            YearMonth vi = YearMonth.parse(v.getCompetenciaInicio());
            YearMonth vf = YearMonth.parse(v.getCompetenciaFim());
            if (vi.isBefore(minComp)) {
                minComp = vi;
            }
            if (vf.isAfter(maxComp)) {
                maxComp = vf;
            }
        }
        YearMonth maxFechado = YearMonth.now().minusMonths(1);
        YearMonth fimReal = maxComp.isAfter(maxFechado) ? maxFechado : maxComp;
        Map<YearMonth, ContextoDreMes> realizadoPorMes = new LinkedHashMap<>();
        if (!fimReal.isBefore(minComp)) {
            List<ContextoDreMes> realList = contextoService.apurarSerieHistoricaDreMensal(
                    empresaId, currentFilialId, plan.isEscopoMultifilial() ? null : plan.getFilialId(),
                    plan.isEscopoMultifilial(), plan.getCentroCustoPadraoId(), minComp, fimReal);
            for (ContextoDreMes dm : realList) {
                realizadoPorMes.put(dm.competencia(), dm);
            }
        }

        List<DefinicaoLinhaDre> estrutura = contextoService.getEstruturaDre17Linhas();
        List<ForecastAcuraciaLinhaDTO> linhasAcuracia = avaliarAcuraciaVersao(alvo, estrutura, linhaDre, realizadoPorMes, empresaId);

        List<ForecastAcuraciaVersaoDTO> comparativoVersoes = new ArrayList<>();
        for (ForecastVersao v : versoes) {
            List<ForecastAcuraciaLinhaDTO> accV = (Objects.equals(v.getIdForecastVersao(), alvo.getIdForecastVersao()) && linhaDre == null)
                    ? linhasAcuracia
                    : avaliarAcuraciaVersao(v, estrutura, null, realizadoPorMes, empresaId);
            ForecastAcuraciaLinhaDTO l5 = accV.stream().filter(a -> a.numeroLinha() == 5).findFirst().orElse(null);
            ForecastAcuraciaLinhaDTO l17 = accV.stream().filter(a -> a.numeroLinha() == 17).findFirst().orElse(null);
            StatusConfiabilidadeIndicador stV = (l5 != null && l5.qtdCompetenciasAvaliadas() > 0)
                    ? l5.statusConfiabilidadeMape()
                    : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
            comparativoVersoes.add(new ForecastAcuraciaVersaoDTO(
                    v.getIdForecastVersao(),
                    v.getNumeroVersao(),
                    v.getRotuloVersao(),
                    v.getStatus(),
                    v.getDataBaseCorte(),
                    l5 != null ? l5.qtdCompetenciasAvaliadas() : 0,
                    l5 != null ? l5.mae() : null,
                    l5 != null ? l5.mapePercentual() : null,
                    l17 != null ? l17.mae() : null,
                    l17 != null ? l17.viesMedio() : null,
                    stV));
        }

        List<String> compsAvaliadas = linhasAcuracia.stream()
                .flatMap(l -> l.serieMensal().stream())
                .map(c -> c.competencia())
                .distinct()
                .sorted()
                .toList();
        StatusConfiabilidadeIndicador stGeral = compsAvaliadas.isEmpty()
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.CALCULADO;
        List<String> lims = compsAvaliadas.isEmpty()
                ? List.of("Ainda nao existem competencias encerradas posteriores a data base de corte ("
                        + alvo.getDataBaseCorte() + ") para medir acuracia.")
                : List.of();

        return new ForecastAcuraciaResponseDTO(
                plan.getIdForecastPlanejamento(),
                alvo.getIdForecastVersao(),
                alvo.getDataBaseCorte(),
                compsAvaliadas,
                linhasAcuracia,
                comparativoVersoes,
                stGeral,
                lims);
    }

    public ForecastDetalheResponseDTO exportarJsonAuditado(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastDetalheResponseDTO detalhe = detalhar(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, request);
        support.auditPair("EXPORTACAO_FORECAST_JSON", "ForecastVersao", detalhe.versaoSelecionada().idForecastVersao(),
                support.actorLogin(request), null, "JSON",
                support.orderedMap("forecastId", forecastId), empresaId, currentFilialId, request, "Exportacao JSON do forecast");
        return detalhe;
    }

    public String exportarCsv(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastDetalheResponseDTO detalhe = detalhar(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, request);
        support.auditPair("EXPORTACAO_FORECAST_CSV", "ForecastVersao", detalhe.versaoSelecionada().idForecastVersao(),
                support.actorLogin(request), null, "CSV",
                support.orderedMap("forecastId", forecastId), empresaId, currentFilialId, request, "Exportacao CSV do forecast");

        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Planejamento;Versao;Cenario;MetodoPrincipal;LinhaDRE;Titulo;Competencia;Realista;Otimista;Pessimista;Personalizado;OrcadoAprovado;RealizadoRef;Confiabilidade\n");
        for (ForecastDreLinhaDTO linha : detalhe.projecao().dreProjetada17Linhas()) {
            for (ForecastCelulaMensalDTO m : linha.meses()) {
                sb.append(csvSafe(detalhe.planejamento().codigo())).append(';')
                        .append(csvSafe("v" + detalhe.versaoSelecionada().numeroVersao())).append(';')
                        .append(csvSafe(detalhe.versaoSelecionada().cenario().name())).append(';')
                        .append(csvSafe(linha.metodoAplicado().name())).append(';')
                        .append(linha.numeroLinha()).append(';')
                        .append(csvSafe(linha.titulo())).append(';')
                        .append(csvSafe(m.competenciaAnoMes())).append(';')
                        .append(fmtNumCsv(m.valorRealista())).append(';')
                        .append(fmtNumCsv(m.valorOtimista())).append(';')
                        .append(fmtNumCsv(m.valorPessimista())).append(';')
                        .append(fmtNumCsv(m.valorPersonalizado())).append(';')
                        .append(fmtNumCsv(m.valorOrcadoRef())).append(';')
                        .append(fmtNumCsv(m.valorRealizadoRef())).append(';')
                        .append(csvSafe(m.confiabilidade().name())).append('\n');
            }
        }
        return sb.toString();
    }

    private List<ForecastAcuraciaLinhaDTO> avaliarAcuraciaVersao(
            ForecastVersao versao,
            List<DefinicaoLinhaDre> estrutura,
            Integer linhaFiltro,
            Map<YearMonth, ContextoDreMes> realizadoPorMes,
            Long empresaId) {
        List<ForecastLinhaDreMensal> linhasSalvas = linhaDreRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscNumeroLinhaAsc(
                        versao.getIdForecastVersao(), empresaId);
        Map<Integer, Map<YearMonth, BigDecimal>> mapa = new LinkedHashMap<>();
        for (ForecastLinhaDreMensal item : linhasSalvas) {
            BigDecimal val = switch (versao.getCenario()) {
                case OTIMISTA -> item.getValorOtimista();
                case PESSIMISTA -> item.getValorPessimista();
                case PERSONALIZADO -> item.getValorPersonalizado();
                default -> item.getValorRealista();
            };
            mapa.computeIfAbsent(item.getNumeroLinha(), ignored -> new LinkedHashMap<>())
                    .put(YearMonth.parse(item.getCompetenciaAnoMes()), val);
        }
        YearMonth corte = support.parseYm(versao.getDataBaseCorte());
        List<ForecastAcuraciaLinhaDTO> lista = new ArrayList<>();
        for (DefinicaoLinhaDre def : estrutura) {
            if (linhaFiltro != null && def.numero() != linhaFiltro) {
                continue;
            }
            Map<YearMonth, BigDecimal> mapLinha = mapa.getOrDefault(def.numero(), Map.of());
            lista.add(calculoEngine.calcularAcuraciaLinha(def, corte, mapLinha, realizadoPorMes));
        }
        return lista;
    }

    private String csvSafe(String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = raw.replace('\r', ' ').replace('\n', ' ');
        String sanitized = CsvSanitizer.sanitizeCell(normalized);
        return "\"" + sanitized.replace("\"", "\"\"") + "\"";
    }

    private String fmtNumCsv(BigDecimal val) {
        return val == null ? "DADOS_INSUFICIENTES" : val.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
