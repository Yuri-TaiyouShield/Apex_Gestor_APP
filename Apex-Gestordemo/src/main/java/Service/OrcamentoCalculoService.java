package Service;

import DTO.DreContaDetalheDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLinhaDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.FluxoCaixaPrevistoItemDTO;
import DTO.OrcamentoComparativoLinhaDTO;
import DTO.OrcamentoComparativoResponseDTO;
import DTO.OrcamentoDimensaoResumoDTO;
import DTO.OrcamentoIndicadoresExecucaoDTO;
import DTO.OrcamentoSerieMensalDTO;
import Model.CentroCusto;
import Model.GrupoDreGerencial;
import Model.NaturezaContaGerencial;
import Model.OrcamentoEmpresarial;
import Model.OrcamentoItem;
import Model.OrcamentoVersao;
import Model.PlanoContasGerencial;
import Model.TipoContaGerencial;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Motor deterministico de consolidacao hierarquica, realizacao por competencia,
 * comprometimento de caixa, projecao de encerramento e analise de desvios orçamentarios.
 */
@Service
public class OrcamentoCalculoService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal CEM = new BigDecimal("100");
    private static final MathContext MC = MathContext.DECIMAL64;
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter MES_ROTULO = DateTimeFormatter.ofPattern("MMM/yy", PT_BR);

    public record TotaisVersao(
            BigDecimal totalReceitasOrcadas,
            BigDecimal totalDeducoesOrcadas,
            BigDecimal totalCmvOrcado,
            BigDecimal totalDespesasOrcadas,
            BigDecimal totalInvestimentosOrcados,
            BigDecimal resultadoLiquidoOrcado,
            BigDecimal margemLiquidaOrcadaPct) {
    }

    public TotaisVersao calcularTotaisVersao(
            List<OrcamentoItem> itens,
            Map<Long, PlanoContasGerencial> contasPorId) {
        BigDecimal receitaBruta = BigDecimal.ZERO;
        BigDecimal receitaNaoOperacional = BigDecimal.ZERO;
        BigDecimal deducoes = BigDecimal.ZERO;
        BigDecimal cmv = BigDecimal.ZERO;
        BigDecimal despesasGerenciais = BigDecimal.ZERO;
        BigDecimal investimentos = BigDecimal.ZERO;

        for (OrcamentoItem item : itens) {
            PlanoContasGerencial conta = contasPorId.get(item.getPlanoContaId());
            if (conta == null) {
                continue;
            }
            BigDecimal val = scale2(item.getValorOrcado());
            switch (conta.getTipoConta()) {
                case RECEITA -> receitaBruta = receitaBruta.add(val);
                case DEDUCAO -> deducoes = deducoes.add(val);
                case CMV -> cmv = cmv.add(val);
                case INVESTIMENTO -> investimentos = investimentos.add(val);
                case DESPESA, TRIBUTO_LUCRO -> despesasGerenciais = despesasGerenciais.add(val);
                case FINANCEIRO, OUTRAS -> {
                    if (conta.getNatureza() == NaturezaContaGerencial.CREDITO) {
                        receitaNaoOperacional = receitaNaoOperacional.add(val);
                    } else {
                        despesasGerenciais = despesasGerenciais.add(val);
                    }
                }
            }
        }

        BigDecimal totalReceitas = scale2(receitaBruta.add(receitaNaoOperacional));
        BigDecimal receitaLiquida = receitaBruta.subtract(deducoes);
        BigDecimal resultadoLiquido = scale2(
                receitaLiquida.add(receitaNaoOperacional).subtract(cmv).subtract(despesasGerenciais));
        BigDecimal margemPct = percentualSeguro(resultadoLiquido, receitaLiquida.compareTo(BigDecimal.ZERO) > 0
                ? receitaLiquida
                : totalReceitas);

        return new TotaisVersao(
                totalReceitas,
                scale2(deducoes),
                scale2(cmv),
                scale2(despesasGerenciais),
                scale2(investimentos),
                resultadoLiquido,
                margemPct);
    }

    public OrcamentoComparativoResponseDTO calcularComparativo(
            OrcamentoEmpresarial orcamento,
            OrcamentoVersao versao,
            List<OrcamentoItem> itensVersao,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoFiltroId,
            EstrategiaContextoFinanceiroService contexto) {
        Long empresaId = orcamento.getEmpresaId();
        boolean consolidadoEfetivo = orcamento.isEscopoMultifilial()
                && (consolidarFiliais || filialFiltroId == null);
        Long filialEscopoCalculo = orcamento.isEscopoMultifilial()
                ? (consolidadoEfetivo ? null : filialFiltroId)
                : orcamento.getFilialId();

        List<OrcamentoFilialMeta> filiaisMetas = resolverFiliaisMetas(empresaId, currentFilialId, contexto);
        Set<Long> todasFiliaisIds = new LinkedHashSet<>();
        todasFiliaisIds.add(orcamento.getFilialId());
        for (OrcamentoFilialMeta fm : filiaisMetas) {
            todasFiliaisIds.add(fm.id());
        }
        Map<Long, String> nomesFiliais = contexto.mapaNomesFiliais(empresaId, currentFilialId);
        Map<Long, PlanoContasGerencial> contasPorId = contexto.carregarContasPorId(empresaId, todasFiliaisIds);
        Map<Long, CentroCusto> centrosPorId = contexto.carregarCentrosCustoPorId(empresaId, todasFiliaisIds);
        Map<Long, Set<String>> confirmadasPorFilial = contexto.carregarCompetenciasConfirmadasPorFilial(
                empresaId, todasFiliaisIds);

        List<OrcamentoItem> itensFiltrados = filtrarItens(
                itensVersao,
                orcamento.getFilialId(),
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId);

        LocalDate inicio = orcamento.getDataInicio();
        LocalDate fim = orcamento.getDataFim();

        DreGerencialResponseDTO drePeriodo = contexto.apurarDrePeriodo(
                empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, centroCustoFiltroId, inicio, fim);
        FluxoCaixaPainelResponseDTO fluxoPeriodo = contexto.consultarFluxoCaixaPeriodo(
                empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, centroCustoFiltroId, inicio, fim);

        LocalDate hoje = LocalDate.now();
        boolean periodoFuturo = hoje.isBefore(inicio);
        boolean periodoEncerrado = hoje.isAfter(fim);
        BigDecimal fracaoDecorrida = calcularFracaoDecorrida(inicio, fim, hoje);
        String premissaProjecao = resolverPremissaProjecao(inicio, fim, hoje, fracaoDecorrida);

        Map<Long, BigDecimal> realizadoPorContaId = extrairRealizadoPorContaDaDre(drePeriodo);
        Map<String, BigDecimal> realizadoPorCodigoConta = extrairRealizadoPorCodigoDaDre(drePeriodo);
        Map<Long, BigDecimal> comprometidoEmAbertoPorContaId = extrairComprometidoAbertoPorConta(
                fluxoPeriodo, inicio, fim, centroCustoFiltroId);
        Map<Long, BigDecimal> comprometidoExtraCompetenciaPorContaId = extrairComprometidoExtraCompetenciaPorConta(
                fluxoPeriodo, inicio, fim, centroCustoFiltroId);
        Map<String, BigDecimal> comprometidoEmAbertoPorCodigo = indexarPorCodigoConta(
                comprometidoEmAbertoPorContaId, contasPorId);
        Map<String, BigDecimal> comprometidoExtraCompetenciaPorCodigo = indexarPorCodigoConta(
                comprometidoExtraCompetenciaPorContaId, contasPorId);

        Map<Long, BigDecimal> orcadoPorConta = new LinkedHashMap<>();
        Map<String, BigDecimal> orcadoPorCodigo = new LinkedHashMap<>();
        for (OrcamentoItem item : itensFiltrados) {
            BigDecimal val = scale2(item.getValorOrcado());
            orcadoPorConta.merge(item.getPlanoContaId(), val, BigDecimal::add);
            PlanoContasGerencial contaItem = contasPorId.get(item.getPlanoContaId());
            if (contaItem != null && contaItem.getCodigo() != null) {
                orcadoPorCodigo.merge(contaItem.getCodigo(), val, BigDecimal::add);
            }
        }

        List<PlanoContasGerencial> planoReferencia = resolverPlanoReferencia(
                contasPorId,
                filialEscopoCalculo != null ? filialEscopoCalculo : orcamento.getFilialId());
        Map<Long, PlanoContasGerencial> planoRefPorId = new LinkedHashMap<>();
        for (PlanoContasGerencial c : planoReferencia) {
            planoRefPorId.put(c.getIdPlanoConta(), c);
        }

        // Consolidacao hierarquica bottom-up: apenas analiticas possuem base direta, sinteticas somam as filhas.
        List<OrcamentoComparativoLinhaDTO> linhasHierarquicas = construirArvoreComparativa(
                planoReferencia,
                orcadoPorConta,
                orcadoPorCodigo,
                realizadoPorContaId,
                realizadoPorCodigoConta,
                comprometidoEmAbertoPorContaId,
                comprometidoEmAbertoPorCodigo,
                comprometidoExtraCompetenciaPorContaId,
                comprometidoExtraCompetenciaPorCodigo,
                periodoFuturo,
                periodoEncerrado,
                fracaoDecorrida);

        List<OrcamentoComparativoLinhaDTO> folhasAnaliticas = coletarFolhasAnaliticas(linhasHierarquicas);

        OrcamentoIndicadoresExecucaoDTO indicadores = montarIndicadoresExecucao(
                itensFiltrados,
                planoRefPorId,
                contasPorId,
                drePeriodo,
                comprometidoEmAbertoPorContaId,
                comprometidoExtraCompetenciaPorContaId,
                linhasHierarquicas,
                periodoFuturo,
                periodoEncerrado,
                fracaoDecorrida,
                premissaProjecao);

        List<OrcamentoDimensaoResumoDTO> porGrupoDre = calcularResumoPorGrupoDre(
                folhasAnaliticas);
        List<OrcamentoDimensaoResumoDTO> porCentroCusto = calcularResumoPorCentroCusto(
                itensFiltrados,
                centrosPorId,
                contasPorId,
                empresaId,
                currentFilialId,
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId,
                inicio,
                fim,
                hoje,
                periodoFuturo,
                periodoEncerrado,
                fracaoDecorrida,
                contexto);
        List<OrcamentoDimensaoResumoDTO> porFilial = calcularResumoPorFilial(
                orcamento,
                itensVersao,
                nomesFiliais,
                contasPorId,
                centrosPorId,
                empresaId,
                currentFilialId,
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId,
                inicio,
                fim,
                hoje,
                periodoFuturo,
                periodoEncerrado,
                fracaoDecorrida,
                contexto);

        List<OrcamentoSerieMensalDTO> serieMensal = calcularSerieMensal(
                orcamento,
                itensFiltrados,
                contasPorId,
                confirmadasPorFilial,
                fluxoPeriodo,
                empresaId,
                currentFilialId,
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId,
                hoje,
                contexto);

        List<String> alertas = construirAlertas(drePeriodo, indicadores, linhasHierarquicas);

        return new OrcamentoComparativoResponseDTO(
                orcamento.getIdOrcamento(),
                versao.getIdOrcamentoVersao(),
                versao.getNumeroVersao(),
                versao.getRotuloVersao(),
                versao.getStatus(),
                orcamento.getCodigo(),
                orcamento.getNome(),
                orcamento.getPeriodicidade(),
                inicio,
                fim,
                empresaId,
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId,
                indicadores,
                linhasHierarquicas,
                porGrupoDre,
                porCentroCusto,
                porFilial,
                serieMensal,
                alertas);
    }

    public List<OrcamentoComparativoLinhaDTO> coletarFolhasAnaliticas(List<OrcamentoComparativoLinhaDTO> arvore) {
        List<OrcamentoComparativoLinhaDTO> folhas = new ArrayList<>();
        for (OrcamentoComparativoLinhaDTO no : arvore) {
            coletarFolhasRecursivo(no, folhas);
        }
        return folhas;
    }

    private void coletarFolhasRecursivo(OrcamentoComparativoLinhaDTO no, List<OrcamentoComparativoLinhaDTO> out) {
        if (!no.sintetica() || no.filhas() == null || no.filhas().isEmpty()) {
            out.add(no);
            return;
        }
        for (OrcamentoComparativoLinhaDTO filha : no.filhas()) {
            coletarFolhasRecursivo(filha, out);
        }
    }

    public String classificarDesvioPorNatureza(
            boolean isReceitaOuLucro,
            BigDecimal orcado,
            BigDecimal realizado) {
        BigDecimal orc = nvl(orcado);
        BigDecimal real = nvl(realizado);
        BigDecimal diff = real.subtract(orc);
        if (diff.abs().compareTo(new BigDecimal("0.01")) <= 0) {
            return "NO_ALVO";
        }
        if (isReceitaOuLucro) {
            return diff.compareTo(BigDecimal.ZERO) > 0 ? "FAVORAVEL" : "DESFAVORAVEL";
        }
        return diff.compareTo(BigDecimal.ZERO) < 0 ? "FAVORAVEL" : "DESFAVORAVEL";
    }

    public boolean isContaNaturezaReceita(PlanoContasGerencial conta) {
        if (conta == null) {
            return false;
        }
        if (conta.getTipoConta() == TipoContaGerencial.RECEITA) {
            return true;
        }
        if (conta.getGrupoDre() == GrupoDreGerencial.RECEITA_FINANCEIRA
                || conta.getGrupoDre() == GrupoDreGerencial.OUTRAS_RECEITAS) {
            return true;
        }
        return (conta.getTipoConta() == TipoContaGerencial.FINANCEIRO
                || conta.getTipoConta() == TipoContaGerencial.OUTRAS)
                && conta.getNatureza() == NaturezaContaGerencial.CREDITO;
    }

    private List<OrcamentoComparativoLinhaDTO> construirArvoreComparativa(
            List<PlanoContasGerencial> planoReferencia,
            Map<Long, BigDecimal> orcadoPorConta,
            Map<String, BigDecimal> orcadoPorCodigo,
            Map<Long, BigDecimal> realizadoPorContaId,
            Map<String, BigDecimal> realizadoPorCodigo,
            Map<Long, BigDecimal> comprometidoEmAbertoPorContaId,
            Map<String, BigDecimal> comprometidoEmAbertoPorCodigo,
            Map<Long, BigDecimal> comprometidoExtraCompetenciaPorContaId,
            Map<String, BigDecimal> comprometidoExtraCompetenciaPorCodigo,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida) {
        Map<Long, List<PlanoContasGerencial>> filhasPorPai = new LinkedHashMap<>();
        List<PlanoContasGerencial> raizes = new ArrayList<>();
        for (PlanoContasGerencial c : planoReferencia) {
            if (c.getContaPaiId() == null) {
                raizes.add(c);
            } else {
                filhasPorPai.computeIfAbsent(c.getContaPaiId(), ignored -> new ArrayList<>()).add(c);
            }
        }
        List<OrcamentoComparativoLinhaDTO> arvore = new ArrayList<>();
        for (PlanoContasGerencial raiz : raizes) {
            arvore.add(construirNoComparativo(
                    raiz,
                    filhasPorPai,
                    orcadoPorConta,
                    orcadoPorCodigo,
                    realizadoPorContaId,
                    realizadoPorCodigo,
                    comprometidoEmAbertoPorContaId,
                    comprometidoEmAbertoPorCodigo,
                    comprometidoExtraCompetenciaPorContaId,
                    comprometidoExtraCompetenciaPorCodigo,
                    periodoFuturo,
                    periodoEncerrado,
                    fracaoDecorrida));
        }
        return arvore;
    }

    private OrcamentoComparativoLinhaDTO construirNoComparativo(
            PlanoContasGerencial conta,
            Map<Long, List<PlanoContasGerencial>> filhasPorPai,
            Map<Long, BigDecimal> orcadoPorConta,
            Map<String, BigDecimal> orcadoPorCodigo,
            Map<Long, BigDecimal> realizadoPorContaId,
            Map<String, BigDecimal> realizadoPorCodigo,
            Map<Long, BigDecimal> comprometidoEmAbertoPorContaId,
            Map<String, BigDecimal> comprometidoEmAbertoPorCodigo,
            Map<Long, BigDecimal> comprometidoExtraCompetenciaPorContaId,
            Map<String, BigDecimal> comprometidoExtraCompetenciaPorCodigo,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida) {
        List<PlanoContasGerencial> filhasEnt = filhasPorPai.getOrDefault(conta.getIdPlanoConta(), List.of());
        boolean sintetica = !conta.isAceitaLancamento() || !filhasEnt.isEmpty();
        boolean receitaNatureza = isContaNaturezaReceita(conta);

        if (sintetica && !filhasEnt.isEmpty()) {
            List<OrcamentoComparativoLinhaDTO> filhasDto = new ArrayList<>();
            BigDecimal somaOrcado = BigDecimal.ZERO;
            BigDecimal somaRealizado = BigDecimal.ZERO;
            BigDecimal somaCompAberto = BigDecimal.ZERO;
            BigDecimal somaCompTotal = BigDecimal.ZERO;
            BigDecimal somaProjetado = BigDecimal.ZERO;

            for (PlanoContasGerencial f : filhasEnt) {
                OrcamentoComparativoLinhaDTO filhaDto = construirNoComparativo(
                        f,
                        filhasPorPai,
                        orcadoPorConta,
                        orcadoPorCodigo,
                        realizadoPorContaId,
                        realizadoPorCodigo,
                        comprometidoEmAbertoPorContaId,
                        comprometidoEmAbertoPorCodigo,
                        comprometidoExtraCompetenciaPorContaId,
                        comprometidoExtraCompetenciaPorCodigo,
                        periodoFuturo,
                        periodoEncerrado,
                        fracaoDecorrida);
                filhasDto.add(filhaDto);
                somaOrcado = somaOrcado.add(filhaDto.valorOrcado());
                somaRealizado = somaRealizado.add(filhaDto.valorRealizado());
                somaCompAberto = somaCompAberto.add(filhaDto.valorComprometidoEmAberto());
                somaCompTotal = somaCompTotal.add(filhaDto.valorComprometidoTotal());
                somaProjetado = somaProjetado.add(filhaDto.valorProjetado());
            }

            return finalizarLinhaComparativa(
                    conta,
                    true,
                    receitaNatureza,
                    scale2(somaOrcado),
                    scale2(somaRealizado),
                    scale2(somaCompAberto),
                    scale2(somaCompTotal),
                    scale2(somaProjetado),
                    filhasDto);
        }

        BigDecimal orcado = scale2(orcadoPorCodigo.getOrDefault(
                conta.getCodigo(),
                orcadoPorConta.getOrDefault(conta.getIdPlanoConta(), BigDecimal.ZERO)));
        BigDecimal realizado = scale2(realizadoPorCodigo.getOrDefault(
                conta.getCodigo(),
                realizadoPorContaId.getOrDefault(conta.getIdPlanoConta(), BigDecimal.ZERO)));
        BigDecimal compAberto = scale2(comprometidoEmAbertoPorCodigo.getOrDefault(
                conta.getCodigo(),
                comprometidoEmAbertoPorContaId.getOrDefault(conta.getIdPlanoConta(), BigDecimal.ZERO)));
        BigDecimal compExtra = scale2(comprometidoExtraCompetenciaPorCodigo.getOrDefault(
                conta.getCodigo(),
                comprometidoExtraCompetenciaPorContaId.getOrDefault(conta.getIdPlanoConta(), BigDecimal.ZERO)));
        // Titulos ja contabilizados na DRE por competencia nao sao somados em duplicidade; apenas compromissos extra-competencia acrescem ao realizado.
        BigDecimal compTotal = scale2(realizado.add(compExtra));
        BigDecimal projetado = calcularValorProjetado(
                orcado, realizado, compExtra, receitaNatureza, periodoFuturo, periodoEncerrado, fracaoDecorrida);

        return finalizarLinhaComparativa(
                conta,
                !conta.isAceitaLancamento(),
                receitaNatureza,
                orcado,
                realizado,
                compAberto,
                compTotal,
                projetado,
                List.of());
    }

    private OrcamentoComparativoLinhaDTO finalizarLinhaComparativa(
            PlanoContasGerencial conta,
            boolean sintetica,
            boolean receitaNatureza,
            BigDecimal orcado,
            BigDecimal realizado,
            BigDecimal compAberto,
            BigDecimal compTotal,
            BigDecimal projetado,
            List<OrcamentoComparativoLinhaDTO> filhas) {
        BigDecimal desvioAbs = scale2(realizado.subtract(orcado));
        BigDecimal desvioPct = percentualVariacao(realizado, orcado);
        BigDecimal saldo = scale2(receitaNatureza ? realizado.subtract(orcado) : orcado.subtract(realizado));
        BigDecimal pctExec = percentualSeguro(realizado, orcado);
        BigDecimal pctComp = percentualSeguro(compTotal, orcado);
        String classificacao = classificarDesvioPorNatureza(receitaNatureza, orcado, realizado);
        String semaforo = resolverSemaforo(receitaNatureza, orcado, realizado, compTotal, pctExec);

        return new OrcamentoComparativoLinhaDTO(
                conta.getIdPlanoConta(),
                conta.getContaPaiId(),
                conta.getCodigo(),
                conta.getNome(),
                conta.getTipoConta(),
                conta.getNatureza(),
                conta.getClassificacaoCusto(),
                conta.getGrupoDre(),
                sintetica,
                orcado,
                realizado,
                compAberto,
                compTotal,
                projetado,
                desvioAbs,
                desvioPct,
                saldo,
                pctExec,
                pctComp,
                classificacao,
                semaforo,
                filhas);
    }

    private OrcamentoIndicadoresExecucaoDTO montarIndicadoresExecucao(
            List<OrcamentoItem> itens,
            Map<Long, PlanoContasGerencial> planoRefPorId,
            Map<Long, PlanoContasGerencial> contasPorId,
            DreGerencialResponseDTO dre,
            Map<Long, BigDecimal> comprometidoEmAbertoPorContaId,
            Map<Long, BigDecimal> comprometidoExtraCompetenciaPorContaId,
            List<OrcamentoComparativoLinhaDTO> arvore,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida,
            String premissaProjecao) {
        OrcamentoBuckets buckets = somarBuckets(itens, contasPorId, planoRefPorId);
        BigDecimal recBrutaOrc = buckets.recBrutaOrc();
        BigDecimal dedOrc = buckets.dedOrc();
        BigDecimal cmvOrc = buckets.cmvOrc();
        BigDecimal recFinOrc = buckets.recFinOrc();
        BigDecimal outRecOrc = buckets.outRecOrc();
        BigDecimal invOrc = buckets.invOrc();

        BigDecimal recLiqOrc = scale2(buckets.recLiqOrc());
        BigDecimal lucroBrutoOrc = scale2(recLiqOrc.subtract(cmvOrc));
        BigDecimal totalDespesasOrc = scale2(buckets.totalDespesasOrc());
        BigDecimal lucroOrc = scale2(buckets.lucroOrc());
        BigDecimal margemOrcPct = percentualSeguro(lucroOrc, recLiqOrc);

        var indDre = dre.indicadores();
        BigDecimal recBrutaReal = scale2(indDre.receitaBruta());
        BigDecimal dedReal = scale2(indDre.deducoesTotais());
        BigDecimal recLiqReal = scale2(indDre.receitaLiquida());
        BigDecimal cmvReal = scale2(indDre.cmv());
        BigDecimal lucroBrutoReal = scale2(indDre.lucroBruto());
        BigDecimal recFinReal = extrairValorPorGrupoDre(dre, GrupoDreGerencial.RECEITA_FINANCEIRA);
        BigDecimal outRecReal = extrairValorPorGrupoDre(dre, GrupoDreGerencial.OUTRAS_RECEITAS);
        BigDecimal totalDespesasReal = scale2(somarDespesasReaisDre(dre));
        BigDecimal lucroReal = scale2(indDre.resultadoLiquidoGerencial());
        BigDecimal margemRealPct = scale2(indDre.margemLiquidaPercentual());

        // Comprometimento em aberto exclusivo de despesas/custos sem duplicar competencia ja reconhecida na DRE nem vazar INVESTIMENTO
        BigDecimal compAbertoDespesas = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> entry : comprometidoEmAbertoPorContaId.entrySet()) {
            PlanoContasGerencial c = contasPorId.get(entry.getKey());
            if (!isContaExcluidaComprometimentoDespesa(c)) {
                compAbertoDespesas = compAbertoDespesas.add(entry.getValue());
            }
        }
        BigDecimal compExtraDespesas = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> entry : comprometidoExtraCompetenciaPorContaId.entrySet()) {
            PlanoContasGerencial c = contasPorId.get(entry.getKey());
            if (!isContaExcluidaComprometimentoDespesa(c)) {
                compExtraDespesas = compExtraDespesas.add(entry.getValue());
            }
        }
        compAbertoDespesas = scale2(compAbertoDespesas);
        BigDecimal compTotalDespesas = scale2(totalDespesasReal.add(compExtraDespesas));

        BigDecimal recLiqProj = calcularValorProjetado(
                recLiqOrc, recLiqReal, BigDecimal.ZERO, true, periodoFuturo, periodoEncerrado, fracaoDecorrida);
        BigDecimal cmvProj = calcularValorProjetado(
                cmvOrc, cmvReal, BigDecimal.ZERO, false, periodoFuturo, periodoEncerrado, fracaoDecorrida);
        BigDecimal despProj = calcularValorProjetado(
                totalDespesasOrc, totalDespesasReal, compExtraDespesas, false, periodoFuturo, periodoEncerrado, fracaoDecorrida);
        BigDecimal outRecBase = recFinOrc.add(outRecOrc);
        BigDecimal outRecRealTotal = recFinReal.add(outRecReal);
        BigDecimal outRecProj = periodoEncerrado
                ? scale2(outRecRealTotal)
                : calcularValorProjetado(
                        outRecBase, outRecRealTotal, BigDecimal.ZERO, true, periodoFuturo, false, fracaoDecorrida);
        BigDecimal lucroProj = scale2(recLiqProj.subtract(cmvProj).subtract(despProj).add(outRecProj));
        BigDecimal margemProjPct = percentualSeguro(lucroProj, recLiqProj);

        // Execucao consolidada geral ponderada sobre orcamento (receita liquida + despesas)
        BigDecimal baseOrcGeral = recLiqOrc.add(totalDespesasOrc).add(cmvOrc);
        BigDecimal baseRealGeral = recLiqReal.add(totalDespesasReal).add(cmvReal);
        BigDecimal pctExecGeral = percentualSeguro(baseRealGeral, baseOrcGeral);

        return new OrcamentoIndicadoresExecucaoDTO(
                scale2(recBrutaOrc),
                recBrutaReal,
                recLiqOrc,
                recLiqReal,
                scale2(dedOrc),
                dedReal,
                scale2(cmvOrc),
                cmvReal,
                lucroBrutoOrc,
                lucroBrutoReal,
                totalDespesasOrc,
                totalDespesasReal,
                lucroOrc,
                lucroReal,
                margemOrcPct,
                margemRealPct,
                scale2(invOrc),
                scale2(recLiqReal.subtract(recLiqOrc)),
                percentualVariacao(recLiqReal, recLiqOrc),
                scale2(totalDespesasReal.subtract(totalDespesasOrc)),
                percentualVariacao(totalDespesasReal, totalDespesasOrc),
                scale2(lucroReal.subtract(lucroOrc)),
                percentualVariacao(lucroReal, lucroOrc),
                scale2(recLiqReal.subtract(recLiqOrc)),
                scale2(totalDespesasOrc.subtract(totalDespesasReal)),
                scale2(lucroReal.subtract(lucroOrc)),
                percentualSeguro(recLiqReal, recLiqOrc),
                percentualSeguro(totalDespesasReal, totalDespesasOrc),
                pctExecGeral,
                compAbertoDespesas,
                compTotalDespesas,
                percentualSeguro(compTotalDespesas, totalDespesasOrc),
                recLiqProj,
                despProj,
                lucroProj,
                margemProjPct,
                classificarDesvioPorNatureza(true, recLiqOrc, recLiqReal),
                classificarDesvioPorNatureza(false, totalDespesasOrc, totalDespesasReal),
                classificarDesvioPorNatureza(true, lucroOrc, lucroReal),
                dre.lancamentosSemClassificacao(),
                scale2(dre.valorSemClassificacao()),
                premissaProjecao);
    }

    private List<OrcamentoDimensaoResumoDTO> calcularResumoPorGrupoDre(
            List<OrcamentoComparativoLinhaDTO> folhas) {
        Map<GrupoDreGerencial, List<OrcamentoComparativoLinhaDTO>> porGrupo = new EnumMap<>(GrupoDreGerencial.class);
        for (OrcamentoComparativoLinhaDTO f : folhas) {
            if (f.valorOrcado().compareTo(BigDecimal.ZERO) == 0
                    && f.valorRealizado().compareTo(BigDecimal.ZERO) == 0
                    && f.valorComprometidoEmAberto().compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            porGrupo.computeIfAbsent(f.grupoDre(), ignored -> new ArrayList<>()).add(f);
        }

        List<OrcamentoDimensaoResumoDTO> lista = new ArrayList<>();
        for (Map.Entry<GrupoDreGerencial, List<OrcamentoComparativoLinhaDTO>> entry : porGrupo.entrySet()) {
            GrupoDreGerencial grupo = entry.getKey();
            boolean isReceita = grupo == GrupoDreGerencial.RECEITA_BRUTA
                    || grupo == GrupoDreGerencial.RECEITA_FINANCEIRA
                    || grupo == GrupoDreGerencial.OUTRAS_RECEITAS;

            BigDecimal orc = BigDecimal.ZERO;
            BigDecimal real = BigDecimal.ZERO;
            BigDecimal comp = BigDecimal.ZERO;
            BigDecimal proj = BigDecimal.ZERO;
            for (OrcamentoComparativoLinhaDTO l : entry.getValue()) {
                orc = orc.add(l.valorOrcado());
                real = real.add(l.valorRealizado());
                comp = comp.add(l.valorComprometidoTotal());
                proj = proj.add(l.valorProjetado());
            }
            lista.add(montarDimensaoResumo(
                    null,
                    grupo.name(),
                    rotuloGrupoDre(grupo),
                    isReceita ? "RECEITA" : "DESPESA",
                    scale2(orc),
                    scale2(real),
                    scale2(comp),
                    scale2(proj),
                    isReceita));
        }
        return lista;
    }

    private List<OrcamentoDimensaoResumoDTO> calcularResumoPorCentroCusto(
            List<OrcamentoItem> itensFiltrados,
            Map<Long, CentroCusto> centrosPorId,
            Map<Long, PlanoContasGerencial> contasPorId,
            Long empresaId,
            Long currentFilialId,
            Long filialEscopoCalculo,
            boolean consolidadoEfetivo,
            Long centroCustoFiltroId,
            LocalDate inicio,
            LocalDate fim,
            LocalDate hoje,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida,
            EstrategiaContextoFinanceiroService contexto) {
        Map<Long, List<OrcamentoItem>> itensPorCc = new LinkedHashMap<>();
        for (OrcamentoItem item : itensFiltrados) {
            if (item.getCentroCustoId() == null) {
                continue;
            }
            itensPorCc.computeIfAbsent(item.getCentroCustoId(), ignored -> new ArrayList<>()).add(item);
        }
        if (centroCustoFiltroId != null) {
            itensPorCc.putIfAbsent(centroCustoFiltroId, List.of());
        }

        List<OrcamentoDimensaoResumoDTO> out = new ArrayList<>();
        for (Map.Entry<Long, List<OrcamentoItem>> entry : itensPorCc.entrySet()) {
            Long ccId = entry.getKey();
            CentroCusto cc = centrosPorId.get(ccId);
            String codigo = cc != null ? cc.getCodigo() : "CC-" + ccId;
            String nome = cc != null ? cc.getNome() : "Centro de Custo #" + ccId;

            OrcamentoBuckets bCc = somarBuckets(entry.getValue(), contasPorId, Map.of());
            BigDecimal recCcOrc = bCc.recBrutaOrc().add(bCc.recFinOrc()).add(bCc.outRecOrc());
            BigDecimal despCcOrc = bCc.cmvOrc().add(bCc.dedOrc()).add(bCc.totalDespesasOrc());

            DreGerencialResponseDTO dreCc = contexto.apurarDrePeriodo(
                    empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, ccId, inicio, fim);
            FluxoCaixaPainelResponseDTO fcCc = contexto.consultarFluxoCaixaPeriodo(
                    empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, ccId, inicio, fim);
            BigDecimal compExtraCc = somarComprometidoDespesaExtraCompetencia(fcCc, inicio, fim, ccId, contasPorId);
            BigDecimal totalDespRealCc = scale2(somarDespesasReaisDre(dreCc));

            boolean temRec = recCcOrc.compareTo(BigDecimal.ZERO) > 0;
            boolean temDesp = despCcOrc.compareTo(BigDecimal.ZERO) > 0;

            String tipoInterp;
            boolean interpretacaoPositivaMaior;
            BigDecimal orcado;
            BigDecimal realizado;
            BigDecimal compTotal;
            BigDecimal proj;

            if (temRec && !temDesp) {
                tipoInterp = "RECEITA";
                interpretacaoPositivaMaior = true;
                orcado = scale2(recCcOrc);
                realizado = scale2(dreCc.indicadores().receitaLiquida()
                        .add(extrairValorPorGrupoDre(dreCc, GrupoDreGerencial.RECEITA_FINANCEIRA))
                        .add(extrairValorPorGrupoDre(dreCc, GrupoDreGerencial.OUTRAS_RECEITAS)));
                compTotal = realizado;
                proj = calcularValorProjetado(
                        orcado, realizado, BigDecimal.ZERO, true, periodoFuturo, periodoEncerrado, fracaoDecorrida);
            } else if (temRec && temDesp) {
                tipoInterp = "RESULTADO_LIQUIDO";
                interpretacaoPositivaMaior = true;
                orcado = scale2(bCc.lucroOrc());
                realizado = scale2(dreCc.indicadores().resultadoLiquidoGerencial());
                compTotal = scale2(totalDespRealCc.add(compExtraCc));
                proj = calcularValorProjetado(
                        orcado, realizado, BigDecimal.ZERO, true, periodoFuturo, periodoEncerrado, fracaoDecorrida);
            } else {
                tipoInterp = "DESPESA";
                interpretacaoPositivaMaior = false;
                orcado = scale2(bCc.cmvOrc().add(bCc.totalDespesasOrc()));
                realizado = scale2(dreCc.indicadores().cmv().add(totalDespRealCc));
                compTotal = scale2(realizado.add(compExtraCc));
                proj = calcularValorProjetado(
                        orcado, realizado, compExtraCc, false, periodoFuturo, periodoEncerrado, fracaoDecorrida);
            }

            out.add(montarDimensaoResumo(
                    ccId,
                    codigo,
                    nome,
                    tipoInterp,
                    orcado,
                    realizado,
                    compTotal,
                    proj,
                    interpretacaoPositivaMaior));
        }
        return out;
    }

    private List<OrcamentoDimensaoResumoDTO> calcularResumoPorFilial(
            OrcamentoEmpresarial orcamento,
            List<OrcamentoItem> itensVersao,
            Map<Long, String> nomesFiliais,
            Map<Long, PlanoContasGerencial> contasPorId,
            Map<Long, CentroCusto> centrosPorId,
            Long empresaId,
            Long currentFilialId,
            Long filialEscopoCalculo,
            boolean consolidadoEfetivo,
            Long centroCustoFiltroId,
            LocalDate inicio,
            LocalDate fim,
            LocalDate hoje,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida,
            EstrategiaContextoFinanceiroService contexto) {
        Set<Long> filiaisAlocadas = new LinkedHashSet<>();
        for (OrcamentoItem it : itensVersao) {
            Long f = it.getFilialAlocacaoId() != null ? it.getFilialAlocacaoId() : orcamento.getFilialId();
            if (consolidadoEfetivo || Objects.equals(f, filialEscopoCalculo)) {
                filiaisAlocadas.add(f);
            }
        }
        if (filiaisAlocadas.isEmpty()) {
            filiaisAlocadas.add(filialEscopoCalculo != null ? filialEscopoCalculo : orcamento.getFilialId());
        }

        CentroCusto ccFiltro = centroCustoFiltroId == null ? null : centrosPorId.get(centroCustoFiltroId);
        List<OrcamentoDimensaoResumoDTO> out = new ArrayList<>();
        for (Long fId : filiaisAlocadas) {
            List<OrcamentoItem> itensFilial = new ArrayList<>();
            for (OrcamentoItem it : itensVersao) {
                Long itemFilial = it.getFilialAlocacaoId() != null ? it.getFilialAlocacaoId() : orcamento.getFilialId();
                if (!Objects.equals(itemFilial, fId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(it.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                itensFilial.add(it);
            }
            OrcamentoBuckets bFilial = somarBuckets(itensFilial, contasPorId, Map.of());
            BigDecimal lucroOrc = scale2(bFilial.lucroOrc());

            boolean ccPertenceOutraFilial = ccFiltro != null && ccFiltro.getFilialId() != null
                    && !Objects.equals(ccFiltro.getFilialId(), fId);
            DreGerencialResponseDTO dreFilial = ccPertenceOutraFilial
                    ? contexto.dreVazia(inicio, fim, empresaId, fId)
                    : contexto.apurarDrePeriodo(
                            empresaId, currentFilialId, fId, false, centroCustoFiltroId, inicio, fim);
            BigDecimal compExtraFilial = ccPertenceOutraFilial
                    ? ZERO
                    : somarComprometidoDespesaExtraCompetencia(
                            contexto.consultarFluxoCaixaPeriodo(
                                    empresaId, currentFilialId, fId, false, centroCustoFiltroId, inicio, fim),
                            inicio, fim, centroCustoFiltroId, contasPorId);

            BigDecimal lucroReal = scale2(dreFilial.indicadores().resultadoLiquidoGerencial());
            BigDecimal proj = calcularValorProjetado(
                    lucroOrc, lucroReal, BigDecimal.ZERO, true, periodoFuturo, periodoEncerrado, fracaoDecorrida);
            BigDecimal totalDespRealF = scale2(somarDespesasReaisDre(dreFilial));

            out.add(montarDimensaoResumo(
                    fId,
                    "F" + fId,
                    nomesFiliais.getOrDefault(fId, "Filial #" + fId),
                    "RESULTADO_LIQUIDO",
                    lucroOrc,
                    lucroReal,
                    scale2(totalDespRealF.add(compExtraFilial)),
                    proj,
                    true));
        }
        return out;
    }

    private List<OrcamentoSerieMensalDTO> calcularSerieMensal(
            OrcamentoEmpresarial orcamento,
            List<OrcamentoItem> itensFiltrados,
            Map<Long, PlanoContasGerencial> contasPorId,
            Map<Long, Set<String>> confirmadasPorFilial,
            FluxoCaixaPainelResponseDTO fluxoPeriodo,
            Long empresaId,
            Long currentFilialId,
            Long filialEscopoCalculo,
            boolean consolidadoEfetivo,
            Long centroCustoFiltroId,
            LocalDate hoje,
            EstrategiaContextoFinanceiroService contexto) {
        List<OrcamentoSerieMensalDTO> serie = new ArrayList<>();
        int ano = orcamento.getAnoReferencia();
        Long filialEncerramentoRef = filialEscopoCalculo != null ? filialEscopoCalculo : orcamento.getFilialId();
        for (int mes = orcamento.getMesInicio(); mes <= orcamento.getMesFim(); mes++) {
            YearMonth ym = YearMonth.of(ano, mes);
            String comp = ym.toString();
            LocalDate iniMes = ym.atDay(1);
            LocalDate fimMes = ym.atEndOfMonth();

            List<OrcamentoItem> itensMes = new ArrayList<>();
            for (OrcamentoItem it : itensFiltrados) {
                if (comp.equals(it.getCompetenciaAnoMes())) {
                    itensMes.add(it);
                }
            }
            OrcamentoBuckets bMes = somarBuckets(itensMes, contasPorId, Map.of());

            DreGerencialResponseDTO dreMes = contexto.apurarDrePeriodo(
                    empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, centroCustoFiltroId, iniMes, fimMes);
            var ind = dreMes.indicadores();
            BigDecimal recOrc = scale2(bMes.recLiqOrc());
            BigDecimal recReal = scale2(ind.receitaLiquida());
            BigDecimal despOrc = scale2(bMes.totalDespesasOrc());
            BigDecimal despReal = scale2(somarDespesasReaisDre(dreMes));
            BigDecimal lucroOrc = scale2(bMes.lucroOrc());
            BigDecimal lucroReal = scale2(ind.resultadoLiquidoGerencial());
            BigDecimal compExtraMes = somarComprometidoDespesaExtraCompetencia(
                    fluxoPeriodo, iniMes, fimMes, centroCustoFiltroId, contasPorId);

            boolean mesFuturo = hoje.isBefore(iniMes);
            boolean mesEncerrado = hoje.isAfter(fimMes);
            BigDecimal fracaoMes = calcularFracaoDecorrida(iniMes, fimMes, hoje);
            BigDecimal lucroProj = calcularValorProjetado(
                    lucroOrc, lucroReal, BigDecimal.ZERO, true, mesFuturo, mesEncerrado, fracaoMes);

            serie.add(new OrcamentoSerieMensalDTO(
                    comp,
                    ym.format(MES_ROTULO),
                    contexto.isCompetenciaEncerradaComCache(filialEncerramentoRef, ym, confirmadasPorFilial),
                    recOrc,
                    recReal,
                    despOrc,
                    despReal,
                    scale2(despReal.add(compExtraMes)),
                    lucroOrc,
                    lucroReal,
                    lucroProj));
        }
        return serie;
    }

    private OrcamentoDimensaoResumoDTO montarDimensaoResumo(
            Long id,
            String codigo,
            String nome,
            String tipoInterpretacao,
            BigDecimal orcado,
            BigDecimal realizado,
            BigDecimal comprometidoTotal,
            BigDecimal projetado,
            boolean isReceitaOuResultado) {
        BigDecimal desvioAbs = scale2(realizado.subtract(orcado));
        BigDecimal desvioPct = percentualVariacao(realizado, orcado);
        BigDecimal saldo = scale2(isReceitaOuResultado ? realizado.subtract(orcado) : orcado.subtract(realizado));
        BigDecimal pctExec = percentualSeguro(realizado, orcado);
        String classificacao = classificarDesvioPorNatureza(isReceitaOuResultado, orcado, realizado);
        return new OrcamentoDimensaoResumoDTO(
                id, codigo, nome, tipoInterpretacao, orcado, realizado, comprometidoTotal,
                projetado, desvioAbs, desvioPct, saldo, pctExec, classificacao);
    }

    private List<OrcamentoItem> filtrarItens(
            List<OrcamentoItem> itens,
            Long orcamentoFilialId,
            Long filialEscopoCalculo,
            boolean consolidadoEfetivo,
            Long centroCustoFiltroId) {
        List<OrcamentoItem> filtrados = new ArrayList<>();
        for (OrcamentoItem it : itens) {
            if (!consolidadoEfetivo && filialEscopoCalculo != null) {
                Long itemFilial = it.getFilialAlocacaoId() != null ? it.getFilialAlocacaoId() : orcamentoFilialId;
                if (!Objects.equals(itemFilial, filialEscopoCalculo)) {
                    continue;
                }
            }
            if (centroCustoFiltroId != null && !Objects.equals(it.getCentroCustoId(), centroCustoFiltroId)) {
                continue;
            }
            filtrados.add(it);
        }
        return filtrados;
    }

    private Map<Long, BigDecimal> extrairRealizadoPorContaDaDre(DreGerencialResponseDTO dre) {
        Map<Long, BigDecimal> mapa = new LinkedHashMap<>();
        if (dre == null || dre.linhas() == null) {
            return mapa;
        }
        for (DreLinhaDTO linha : dre.linhas()) {
            boolean linhaSinalizada = "+/-".equals(linha.sinalDemonstracao());
            if (linha.contas() != null) {
                acumularFolhasDrePorId(linha.contas(), linhaSinalizada, mapa);
            }
        }
        return mapa;
    }

    private void acumularFolhasDrePorId(
            List<DreContaDetalheDTO> contas,
            boolean linhaSinalizada,
            Map<Long, BigDecimal> mapa) {
        for (DreContaDetalheDTO c : contas) {
            boolean hasFilhas = c.filhas() != null && !c.filhas().isEmpty();
            if (hasFilhas || c.sintetica()) {
                if (hasFilhas) {
                    acumularFolhasDrePorId(c.filhas(), linhaSinalizada, mapa);
                }
                continue;
            }
            if (c.idPlanoConta() == null || c.idPlanoConta() <= 0) {
                continue;
            }
            BigDecimal val = ajustarValorDre(c, linhaSinalizada);
            mapa.merge(c.idPlanoConta(), val, BigDecimal::add);
        }
    }

    private Map<String, BigDecimal> extrairRealizadoPorCodigoDaDre(DreGerencialResponseDTO dre) {
        Map<String, BigDecimal> mapa = new LinkedHashMap<>();
        if (dre == null || dre.linhas() == null) {
            return mapa;
        }
        for (DreLinhaDTO linha : dre.linhas()) {
            boolean linhaSinalizada = "+/-".equals(linha.sinalDemonstracao());
            if (linha.contas() != null) {
                acumularFolhasDrePorCodigo(linha.contas(), linhaSinalizada, mapa);
            }
        }
        return mapa;
    }

    private void acumularFolhasDrePorCodigo(
            List<DreContaDetalheDTO> contas,
            boolean linhaSinalizada,
            Map<String, BigDecimal> mapa) {
        for (DreContaDetalheDTO c : contas) {
            boolean hasFilhas = c.filhas() != null && !c.filhas().isEmpty();
            if (hasFilhas || c.sintetica()) {
                if (hasFilhas) {
                    acumularFolhasDrePorCodigo(c.filhas(), linhaSinalizada, mapa);
                }
                continue;
            }
            if (c.idPlanoConta() == null || c.idPlanoConta() <= 0 || c.codigo() == null) {
                continue;
            }
            BigDecimal val = ajustarValorDre(c, linhaSinalizada);
            mapa.merge(c.codigo(), val, BigDecimal::add);
        }
    }

    private BigDecimal ajustarValorDre(DreContaDetalheDTO c, boolean linhaSinalizada) {
        BigDecimal val = nvl(c.valor());
        if (linhaSinalizada && (c.natureza() == NaturezaContaGerencial.DEBITO
                || c.grupoDre() == GrupoDreGerencial.DESPESA_FINANCEIRA
                || c.grupoDre() == GrupoDreGerencial.OUTRAS_DESPESAS)) {
            return val.compareTo(BigDecimal.ZERO) < 0 ? val.negate() : val;
        }
        return val;
    }

    private BigDecimal extrairValorPorGrupoDre(DreGerencialResponseDTO dre, GrupoDreGerencial grupoAlvo) {
        BigDecimal soma = BigDecimal.ZERO;
        if (dre == null || dre.linhas() == null) {
            return ZERO;
        }
        for (DreLinhaDTO linha : dre.linhas()) {
            boolean linhaSinalizada = "+/-".equals(linha.sinalDemonstracao());
            if (linha.contas() == null) {
                continue;
            }
            soma = soma.add(somarGrupoEmFolhas(linha.contas(), grupoAlvo, linhaSinalizada));
        }
        return scale2(soma);
    }

    private BigDecimal somarGrupoEmFolhas(
            List<DreContaDetalheDTO> contas,
            GrupoDreGerencial grupoAlvo,
            boolean linhaSinalizada) {
        BigDecimal soma = BigDecimal.ZERO;
        for (DreContaDetalheDTO c : contas) {
            boolean hasFilhas = c.filhas() != null && !c.filhas().isEmpty();
            if (hasFilhas || c.sintetica()) {
                if (hasFilhas) {
                    soma = soma.add(somarGrupoEmFolhas(c.filhas(), grupoAlvo, linhaSinalizada));
                }
                continue;
            }
            if (c.grupoDre() == grupoAlvo) {
                soma = soma.add(ajustarValorDre(c, linhaSinalizada));
            }
        }
        return soma;
    }

    private Map<Long, BigDecimal> extrairComprometidoAbertoPorConta(
            FluxoCaixaPainelResponseDTO fluxo,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId) {
        Map<Long, BigDecimal> mapa = new LinkedHashMap<>();
        if (fluxo == null || fluxo.itensPrevistos() == null) {
            return mapa;
        }
        for (FluxoCaixaPrevistoItemDTO item : fluxo.itensPrevistos()) {
            if (!"SAIDA".equalsIgnoreCase(item.natureza())) {
                continue;
            }
            if (centroCustoFiltroId != null && !Objects.equals(item.centroCustoId(), centroCustoFiltroId)) {
                continue;
            }
            LocalDate ref = item.dataVencimento() != null ? item.dataVencimento() : item.dataCompetencia();
            if (ref != null && !ref.isBefore(inicio) && !ref.isAfter(fim) && item.planoContaId() != null) {
                mapa.merge(item.planoContaId(), nvl(item.saldoAbertoLiquido()).max(BigDecimal.ZERO), BigDecimal::add);
            }
        }
        return mapa;
    }

    private Map<Long, BigDecimal> extrairComprometidoExtraCompetenciaPorConta(
            FluxoCaixaPainelResponseDTO fluxo,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId) {
        Map<Long, BigDecimal> mapa = new LinkedHashMap<>();
        if (fluxo == null || fluxo.itensPrevistos() == null) {
            return mapa;
        }
        for (FluxoCaixaPrevistoItemDTO item : fluxo.itensPrevistos()) {
            if (!"SAIDA".equalsIgnoreCase(item.natureza())) {
                continue;
            }
            if (centroCustoFiltroId != null && !Objects.equals(item.centroCustoId(), centroCustoFiltroId)) {
                continue;
            }
            LocalDate refVenc = item.dataVencimento();
            LocalDate refComp = item.dataCompetencia();
            boolean vencNoPeriodo = refVenc != null && !refVenc.isBefore(inicio) && !refVenc.isAfter(fim);
            boolean compJaNaDrePeriodo = refComp != null && !refComp.isBefore(inicio) && !refComp.isAfter(fim);
            if (vencNoPeriodo && !compJaNaDrePeriodo && item.planoContaId() != null) {
                mapa.merge(item.planoContaId(), nvl(item.saldoAbertoLiquido()).max(BigDecimal.ZERO), BigDecimal::add);
            }
        }
        return mapa;
    }

    private boolean isContaExcluidaComprometimentoDespesa(PlanoContasGerencial c) {
        return c != null && (isContaNaturezaReceita(c) || c.getTipoConta() == TipoContaGerencial.INVESTIMENTO);
    }

    private BigDecimal somarComprometidoDespesaExtraCompetencia(
            FluxoCaixaPainelResponseDTO fluxo,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId,
            Map<Long, PlanoContasGerencial> contasPorId) {
        BigDecimal soma = BigDecimal.ZERO;
        if (fluxo == null || fluxo.itensPrevistos() == null) {
            return ZERO;
        }
        for (FluxoCaixaPrevistoItemDTO item : fluxo.itensPrevistos()) {
            if (!"SAIDA".equalsIgnoreCase(item.natureza())) {
                continue;
            }
            if (centroCustoFiltroId != null && !Objects.equals(item.centroCustoId(), centroCustoFiltroId)) {
                continue;
            }
            PlanoContasGerencial c = item.planoContaId() == null ? null : contasPorId.get(item.planoContaId());
            if (isContaExcluidaComprometimentoDespesa(c)) {
                continue;
            }
            LocalDate refVenc = item.dataVencimento();
            LocalDate refComp = item.dataCompetencia();
            boolean vencNoPeriodo = refVenc != null && !refVenc.isBefore(inicio) && !refVenc.isAfter(fim);
            boolean compJaNaDrePeriodo = refComp != null && !refComp.isBefore(inicio) && !refComp.isAfter(fim);
            if (vencNoPeriodo && !compJaNaDrePeriodo) {
                soma = soma.add(nvl(item.saldoAbertoLiquido()).max(BigDecimal.ZERO));
            }
        }
        return scale2(soma);
    }

    private BigDecimal somarDespesasReaisDre(DreGerencialResponseDTO dre) {
        if (dre == null || dre.indicadores() == null) {
            return ZERO;
        }
        var ind = dre.indicadores();
        // Nota contabil: ind.despesasOperacionaisTotais() na DRE de 17 linhas ja contempla GrupoDreGerencial.OUTRAS_DESPESAS.
        BigDecimal despFin = extrairValorPorGrupoDre(dre, GrupoDreGerencial.DESPESA_FINANCEIRA);
        return ind.despesasOperacionaisTotais()
                .add(despFin)
                .add(ind.tributosSobreLucro());
    }

    private Map<String, BigDecimal> indexarPorCodigoConta(
            Map<Long, BigDecimal> porId,
            Map<Long, PlanoContasGerencial> contasPorId) {
        Map<String, BigDecimal> porCodigo = new LinkedHashMap<>();
        for (Map.Entry<Long, BigDecimal> entry : porId.entrySet()) {
            PlanoContasGerencial conta = contasPorId.get(entry.getKey());
            if (conta != null && conta.getCodigo() != null) {
                porCodigo.merge(conta.getCodigo(), entry.getValue(), BigDecimal::add);
            }
        }
        return porCodigo;
    }

    private OrcamentoBuckets somarBuckets(
            List<OrcamentoItem> itens,
            Map<Long, PlanoContasGerencial> contasPorId,
            Map<Long, PlanoContasGerencial> planoRefPorId) {
        BigDecimal recBrutaOrc = BigDecimal.ZERO;
        BigDecimal dedOrc = BigDecimal.ZERO;
        BigDecimal cmvOrc = BigDecimal.ZERO;
        BigDecimal despOpOrc = BigDecimal.ZERO;
        BigDecimal recFinOrc = BigDecimal.ZERO;
        BigDecimal despFinOrc = BigDecimal.ZERO;
        BigDecimal outRecOrc = BigDecimal.ZERO;
        BigDecimal outDespOrc = BigDecimal.ZERO;
        BigDecimal tribLucroOrc = BigDecimal.ZERO;
        BigDecimal invOrc = BigDecimal.ZERO;

        for (OrcamentoItem item : itens) {
            PlanoContasGerencial c = contasPorId.getOrDefault(
                    item.getPlanoContaId(), planoRefPorId.get(item.getPlanoContaId()));
            if (c == null) {
                continue;
            }
            BigDecimal v = scale2(item.getValorOrcado());
            switch (c.getGrupoDre()) {
                case RECEITA_BRUTA -> recBrutaOrc = recBrutaOrc.add(v);
                case DEVOLUCOES_CANCELAMENTOS, DESCONTOS_CONCEDIDOS, TRIBUTOS_SOBRE_VENDAS -> dedOrc = dedOrc.add(v);
                case CMV -> cmvOrc = cmvOrc.add(v);
                case DESPESA_COMERCIAL, DESPESA_ADMINISTRATIVA, DESPESA_OPERACIONAL,
                        DESPESA_PESSOAL, DESPESA_INFRAESTRUTURA -> despOpOrc = despOpOrc.add(v);
                case RECEITA_FINANCEIRA -> recFinOrc = recFinOrc.add(v);
                case DESPESA_FINANCEIRA -> despFinOrc = despFinOrc.add(v);
                case OUTRAS_RECEITAS -> outRecOrc = outRecOrc.add(v);
                case OUTRAS_DESPESAS -> outDespOrc = outDespOrc.add(v);
                case TRIBUTOS_SOBRE_LUCRO -> tribLucroOrc = tribLucroOrc.add(v);
                case NAO_APLICAVEL_DRE -> {
                    if (c.getTipoConta() == TipoContaGerencial.INVESTIMENTO) {
                        invOrc = invOrc.add(v);
                    } else if (c.getTipoConta() == TipoContaGerencial.RECEITA) {
                        recBrutaOrc = recBrutaOrc.add(v);
                    } else if (c.getTipoConta() == TipoContaGerencial.DEDUCAO) {
                        dedOrc = dedOrc.add(v);
                    } else if (c.getTipoConta() == TipoContaGerencial.DESPESA) {
                        despOpOrc = despOpOrc.add(v);
                    }
                }
            }
        }
        return new OrcamentoBuckets(
                recBrutaOrc, dedOrc, cmvOrc, despOpOrc,
                recFinOrc, despFinOrc, outRecOrc, outDespOrc, tribLucroOrc, invOrc);
    }

    private record OrcamentoBuckets(
            BigDecimal recBrutaOrc,
            BigDecimal dedOrc,
            BigDecimal cmvOrc,
            BigDecimal despOpOrc,
            BigDecimal recFinOrc,
            BigDecimal despFinOrc,
            BigDecimal outRecOrc,
            BigDecimal outDespOrc,
            BigDecimal tribLucroOrc,
            BigDecimal invOrc) {
        BigDecimal recLiqOrc() {
            return recBrutaOrc.subtract(dedOrc);
        }

        BigDecimal totalDespesasOrc() {
            return despOpOrc.add(despFinOrc).add(outDespOrc).add(tribLucroOrc);
        }

        BigDecimal lucroOrc() {
            return recLiqOrc().subtract(cmvOrc).subtract(totalDespesasOrc()).add(recFinOrc).add(outRecOrc);
        }
    }

    private BigDecimal calcularValorProjetado(
            BigDecimal orcado,
            BigDecimal realizado,
            BigDecimal compAberto,
            boolean receitaOuLucro,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida) {
        if (periodoEncerrado) {
            return scale2(realizado);
        }
        if (periodoFuturo) {
            return scale2(orcado);
        }
        BigDecimal compromissado = realizado.add(nvl(compAberto));
        if (fracaoDecorrida.compareTo(new BigDecimal("0.08")) < 0) {
            if (receitaOuLucro) {
                return scale2(orcado.compareTo(BigDecimal.ZERO) > 0 ? orcado : realizado);
            }
            return scale2(orcado.max(compromissado));
        }
        BigDecimal runRate = realizado.divide(fracaoDecorrida, 4, RoundingMode.HALF_UP);
        if (receitaOuLucro) {
            // Projeta encerramento combinando ritmo atual (peso maior quanto mais avançado o periodo) + orcamento restante
            BigDecimal restanteOrcado = orcado.multiply(BigDecimal.ONE.subtract(fracaoDecorrida));
            BigDecimal hibrido = realizado.add(restanteOrcado);
            return scale2(fracaoDecorrida.compareTo(new BigDecimal("0.50")) >= 0 ? runRate : hibrido);
        }
        return scale2(runRate.max(compromissado));
    }

    private BigDecimal calcularFracaoDecorrida(LocalDate inicio, LocalDate fim, LocalDate hoje) {
        if (hoje.isBefore(inicio)) {
            return BigDecimal.ZERO;
        }
        if (hoje.isAfter(fim)) {
            return BigDecimal.ONE;
        }
        long totalDias = Math.max(1L, ChronoUnit.DAYS.between(inicio, fim) + 1L);
        long diasDecorridos = Math.max(1L, ChronoUnit.DAYS.between(inicio, hoje) + 1L);
        return BigDecimal.valueOf(diasDecorridos).divide(BigDecimal.valueOf(totalDias), 4, RoundingMode.HALF_UP);
    }

    private String resolverPremissaProjecao(
            LocalDate inicio,
            LocalDate fim,
            LocalDate hoje,
            BigDecimal fracaoDecorrida) {
        if (hoje.isAfter(fim)) {
            return "Periodo encerrado: valores projetados refletem integralmente o realizado pela DRE em regime de competencia.";
        }
        if (hoje.isBefore(inicio)) {
            return "Periodo futuro: valores projetados assumem 100% da meta do orcamento ate o inicio da execucao.";
        }
        BigDecimal pct = fracaoDecorrida.multiply(CEM).setScale(1, RoundingMode.HALF_UP);
        return "Periodo em andamento (" + pct + "% decorrido): combina ritmo realizado na DRE (run-rate), saldo orcado remanescente e titulos futuros comprometidos no Fluxo de Caixa.";
    }

    private String resolverSemaforo(
            boolean receitaNatureza,
            BigDecimal orcado,
            BigDecimal realizado,
            BigDecimal compTotal,
            BigDecimal pctExec) {
        if (orcado.compareTo(BigDecimal.ZERO) == 0 && realizado.compareTo(BigDecimal.ZERO) == 0) {
            return "NEUTRO";
        }
        if (receitaNatureza) {
            if (realizado.compareTo(orcado) >= 0) {
                return "VERDE";
            }
            if (pctExec.compareTo(new BigDecimal("85.00")) >= 0) {
                return "AMARELO";
            }
            return "VERMELHO";
        }
        if (realizado.compareTo(orcado) > 0) {
            return "VERMELHO";
        }
        if (compTotal.compareTo(orcado) > 0 || pctExec.compareTo(new BigDecimal("90.00")) >= 0) {
            return "AMARELO";
        }
        return "VERDE";
    }

    private List<String> construirAlertas(
            DreGerencialResponseDTO dre,
            OrcamentoIndicadoresExecucaoDTO ind,
            List<OrcamentoComparativoLinhaDTO> arvore) {
        List<String> alertas = new ArrayList<>();
        if (dre != null && dre.lancamentosSemClassificacao() > 0) {
            alertas.add("Atencao: existem " + dre.lancamentosSemClassificacao()
                    + " lancamento(s) sem classificacao gerencial somando R$ " + scale2(dre.valorSemClassificacao())
                    + " no realizado DRE. Classifique na Fundacao Financeira para precisao integral.");
        }
        if ("DESFAVORAVEL".equals(ind.classificacaoDesvioDespesa()) && ind.despesaOrcada().compareTo(BigDecimal.ZERO) > 0) {
            alertas.add("Despesas realizadas (R$ " + ind.despesaRealizada()
                    + ") superam o teto orcado (R$ " + ind.despesaOrcada() + ").");
        }
        if ("DESFAVORAVEL".equals(ind.classificacaoDesvioReceita()) && ind.receitaLiquidaOrcada().compareTo(BigDecimal.ZERO) > 0) {
            alertas.add("Receita liquida realizada (R$ " + ind.receitaLiquidaRealizada()
                    + ") esta abaixo da meta orcada (R$ " + ind.receitaLiquidaOrcada() + ").");
        }
        long estouradas = coletarFolhasAnaliticas(arvore).stream()
                .filter(l -> "DESFAVORAVEL".equals(l.classificacaoDesvio()) && l.valorOrcado().compareTo(BigDecimal.ZERO) > 0)
                .count();
        if (estouradas > 0) {
            alertas.add(estouradas + " conta(s) analitica(s) com desvio desfavoravel neste orcamento.");
        }
        return alertas;
    }

    private List<PlanoContasGerencial> resolverPlanoReferencia(
            Map<Long, PlanoContasGerencial> contasPorId,
            Long filialPadraoId) {
        Map<String, PlanoContasGerencial> porCodigo = new LinkedHashMap<>();
        List<PlanoContasGerencial> daFilialPadrao = contasPorId.values().stream()
                .filter(c -> Objects.equals(c.getFilialId(), filialPadraoId))
                .sorted(Comparator.comparing(PlanoContasGerencial::getOrdemExibicao, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(PlanoContasGerencial::getCodigo, Comparator.nullsLast(String::compareTo)))
                .toList();
        for (PlanoContasGerencial c : daFilialPadrao) {
            porCodigo.putIfAbsent(c.getCodigo(), c);
        }
        for (PlanoContasGerencial c : contasPorId.values()) {
            porCodigo.putIfAbsent(c.getCodigo(), c);
        }
        return new ArrayList<>(porCodigo.values());
    }

    private List<OrcamentoFilialMeta> resolverFiliaisMetas(
            Long empresaId,
            Long currentFilialId,
            EstrategiaContextoFinanceiroService contexto) {
        return contexto.listarFiliaisAtivas(empresaId, currentFilialId).stream()
                .map(f -> new OrcamentoFilialMeta(f.idFilial(), f.nome()))
                .toList();
    }

    private record OrcamentoFilialMeta(Long id, String nome) {
    }

    private String rotuloGrupoDre(GrupoDreGerencial g) {
        return switch (g) {
            case RECEITA_BRUTA -> "Receita Bruta";
            case DEVOLUCOES_CANCELAMENTOS -> "Devolucoes e Cancelamentos";
            case DESCONTOS_CONCEDIDOS -> "Descontos Concedidos";
            case TRIBUTOS_SOBRE_VENDAS -> "Tributos sobre Vendas";
            case CMV -> "CMV - Custo Mercadorias";
            case DESPESA_COMERCIAL -> "Despesas Comerciais";
            case DESPESA_ADMINISTRATIVA -> "Despesas Administrativas";
            case DESPESA_OPERACIONAL -> "Despesas Operacionais";
            case DESPESA_PESSOAL -> "Despesas com Pessoal";
            case DESPESA_INFRAESTRUTURA -> "Despesas de Infraestrutura";
            case DESPESA_FINANCEIRA -> "Despesas Financeiras";
            case RECEITA_FINANCEIRA -> "Receitas Financeiras";
            case OUTRAS_RECEITAS -> "Outras Receitas";
            case OUTRAS_DESPESAS -> "Outras Despesas";
            case TRIBUTOS_SOBRE_LUCRO -> "Tributos sobre Lucro";
            case NAO_APLICAVEL_DRE -> "Investimentos / Outros";
        };
    }

    public BigDecimal percentualVariacao(BigDecimal atual, BigDecimal base) {
        BigDecimal a = nvl(atual);
        BigDecimal b = nvl(base);
        if (b.compareTo(BigDecimal.ZERO) == 0) {
            return a.compareTo(BigDecimal.ZERO) == 0 ? ZERO : new BigDecimal("100.00");
        }
        return a.subtract(b).multiply(CEM).divide(b.abs(), 2, RoundingMode.HALF_UP);
    }

    public BigDecimal percentualSeguro(BigDecimal numerador, BigDecimal denominador) {
        BigDecimal num = nvl(numerador);
        BigDecimal den = nvl(denominador);
        if (den.compareTo(BigDecimal.ZERO) == 0) {
            return ZERO;
        }
        return num.multiply(CEM).divide(den, 2, RoundingMode.HALF_UP);
    }

    public BigDecimal scale2(BigDecimal valor) {
        return nvl(valor).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal nvl(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
