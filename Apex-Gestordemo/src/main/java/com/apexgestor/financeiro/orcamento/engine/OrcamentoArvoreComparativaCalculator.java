package com.apexgestor.financeiro.orcamento.engine;

import DTO.DreGerencialResponseDTO;
import DTO.OrcamentoComparativoLinhaDTO;
import DTO.OrcamentoIndicadoresExecucaoDTO;
import Model.GrupoDreGerencial;
import Model.NaturezaContaGerencial;
import Model.OrcamentoItem;
import Model.PlanoContasGerencial;
import Model.TipoContaGerencial;
import Service.OrcamentoCalculoService.TotaisVersao;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Montador da arvore hierarquica comparativa, indicadores de execucao e projecoes orçamentarias.
 */
@Component
public class OrcamentoArvoreComparativaCalculator {

    private static final BigDecimal CEM = new BigDecimal("100");
    private final OrcamentoRealizadoComprometidoExtractor extractor;

    public OrcamentoArvoreComparativaCalculator() {
        this(new OrcamentoRealizadoComprometidoExtractor());
    }

    @Autowired
    public OrcamentoArvoreComparativaCalculator(OrcamentoRealizadoComprometidoExtractor extractor) {
        this.extractor = extractor;
    }

    public record OrcamentoBuckets(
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
        public BigDecimal recLiqOrc() {
            return recBrutaOrc.subtract(dedOrc);
        }

        public BigDecimal totalDespesasOrc() {
            return despOpOrc.add(despFinOrc).add(outDespOrc).add(tribLucroOrc);
        }

        public BigDecimal lucroOrc() {
            return recLiqOrc().subtract(cmvOrc).subtract(totalDespesasOrc()).add(recFinOrc).add(outRecOrc);
        }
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
            BigDecimal val = extractor.scale2(item.getValorOrcado());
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

        BigDecimal totalReceitas = extractor.scale2(receitaBruta.add(receitaNaoOperacional));
        BigDecimal receitaLiquida = receitaBruta.subtract(deducoes);
        BigDecimal resultadoLiquido = extractor.scale2(
                receitaLiquida.add(receitaNaoOperacional).subtract(cmv).subtract(despesasGerenciais));
        BigDecimal margemPct = extractor.percentualSeguro(resultadoLiquido, receitaLiquida.compareTo(BigDecimal.ZERO) > 0
                ? receitaLiquida
                : totalReceitas);

        return new TotaisVersao(
                totalReceitas,
                extractor.scale2(deducoes),
                extractor.scale2(cmv),
                extractor.scale2(despesasGerenciais),
                extractor.scale2(investimentos),
                resultadoLiquido,
                margemPct);
    }

    public List<OrcamentoComparativoLinhaDTO> coletarFolhasAnaliticas(List<OrcamentoComparativoLinhaDTO> arvore) {
        List<OrcamentoComparativoLinhaDTO> folhas = new ArrayList<>();
        for (OrcamentoComparativoLinhaDTO no : arvore) {
            coletarFolhasRecursivo(no, folhas);
        }
        return folhas;
    }

    public String classificarDesvioPorNatureza(
            boolean isReceitaOuLucro,
            BigDecimal orcado,
            BigDecimal realizado) {
        BigDecimal orc = extractor.nvl(orcado);
        BigDecimal real = extractor.nvl(realizado);
        BigDecimal diff = real.subtract(orc);
        if (diff.abs().compareTo(new BigDecimal("0.01")) <= 0) {
            return "NO_ALVO";
        }
        if (isReceitaOuLucro) {
            return diff.compareTo(BigDecimal.ZERO) > 0 ? "FAVORAVEL" : "DESFAVORAVEL";
        }
        return diff.compareTo(BigDecimal.ZERO) < 0 ? "FAVORAVEL" : "DESFAVORAVEL";
    }

    public List<OrcamentoComparativoLinhaDTO> construirArvoreComparativa(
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

    public OrcamentoIndicadoresExecucaoDTO montarIndicadoresExecucao(
            List<OrcamentoItem> itens,
            Map<Long, PlanoContasGerencial> planoRefPorId,
            Map<Long, PlanoContasGerencial> contasPorId,
            DreGerencialResponseDTO dre,
            Map<Long, BigDecimal> comprometidoEmAbertoPorContaId,
            Map<Long, BigDecimal> comprometidoExtraCompetenciaPorContaId,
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

        BigDecimal recLiqOrc = extractor.scale2(buckets.recLiqOrc());
        BigDecimal lucroBrutoOrc = extractor.scale2(recLiqOrc.subtract(cmvOrc));
        BigDecimal totalDespesasOrc = extractor.scale2(buckets.totalDespesasOrc());
        BigDecimal lucroOrc = extractor.scale2(buckets.lucroOrc());
        BigDecimal margemOrcPct = extractor.percentualSeguro(lucroOrc, recLiqOrc);

        var indDre = dre.indicadores();
        BigDecimal recBrutaReal = extractor.scale2(indDre.receitaBruta());
        BigDecimal dedReal = extractor.scale2(indDre.deducoesTotais());
        BigDecimal recLiqReal = extractor.scale2(indDre.receitaLiquida());
        BigDecimal cmvReal = extractor.scale2(indDre.cmv());
        BigDecimal lucroBrutoReal = extractor.scale2(indDre.lucroBruto());
        BigDecimal recFinReal = extractor.extrairValorPorGrupoDre(dre, GrupoDreGerencial.RECEITA_FINANCEIRA);
        BigDecimal outRecReal = extractor.extrairValorPorGrupoDre(dre, GrupoDreGerencial.OUTRAS_RECEITAS);
        BigDecimal totalDespesasReal = extractor.scale2(extractor.somarDespesasReaisDre(dre));
        BigDecimal lucroReal = extractor.scale2(indDre.resultadoLiquidoGerencial());
        BigDecimal margemRealPct = extractor.scale2(indDre.margemLiquidaPercentual());

        BigDecimal compAbertoDespesas = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> entry : comprometidoEmAbertoPorContaId.entrySet()) {
            PlanoContasGerencial c = contasPorId.get(entry.getKey());
            if (!extractor.isContaExcluidaComprometimentoDespesa(c)) {
                compAbertoDespesas = compAbertoDespesas.add(entry.getValue());
            }
        }
        BigDecimal compExtraDespesas = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> entry : comprometidoExtraCompetenciaPorContaId.entrySet()) {
            PlanoContasGerencial c = contasPorId.get(entry.getKey());
            if (!extractor.isContaExcluidaComprometimentoDespesa(c)) {
                compExtraDespesas = compExtraDespesas.add(entry.getValue());
            }
        }
        compAbertoDespesas = extractor.scale2(compAbertoDespesas);
        BigDecimal compTotalDespesas = extractor.scale2(totalDespesasReal.add(compExtraDespesas));

        BigDecimal recLiqProj = calcularValorProjetado(
                recLiqOrc, recLiqReal, BigDecimal.ZERO, true, periodoFuturo, periodoEncerrado, fracaoDecorrida);
        BigDecimal cmvProj = calcularValorProjetado(
                cmvOrc, cmvReal, BigDecimal.ZERO, false, periodoFuturo, periodoEncerrado, fracaoDecorrida);
        BigDecimal despProj = calcularValorProjetado(
                totalDespesasOrc, totalDespesasReal, compExtraDespesas, false, periodoFuturo, periodoEncerrado, fracaoDecorrida);
        BigDecimal outRecBase = recFinOrc.add(outRecOrc);
        BigDecimal outRecRealTotal = recFinReal.add(outRecReal);
        BigDecimal outRecProj = periodoEncerrado
                ? extractor.scale2(outRecRealTotal)
                : calcularValorProjetado(
                        outRecBase, outRecRealTotal, BigDecimal.ZERO, true, periodoFuturo, false, fracaoDecorrida);
        BigDecimal lucroProj = extractor.scale2(recLiqProj.subtract(cmvProj).subtract(despProj).add(outRecProj));
        BigDecimal margemProjPct = extractor.percentualSeguro(lucroProj, recLiqProj);

        BigDecimal baseOrcGeral = recLiqOrc.add(totalDespesasOrc).add(cmvOrc);
        BigDecimal baseRealGeral = recLiqReal.add(totalDespesasReal).add(cmvReal);
        BigDecimal pctExecGeral = extractor.percentualSeguro(baseRealGeral, baseOrcGeral);

        return new OrcamentoIndicadoresExecucaoDTO(
                extractor.scale2(recBrutaOrc),
                recBrutaReal,
                recLiqOrc,
                recLiqReal,
                extractor.scale2(dedOrc),
                dedReal,
                extractor.scale2(cmvOrc),
                cmvReal,
                lucroBrutoOrc,
                lucroBrutoReal,
                totalDespesasOrc,
                totalDespesasReal,
                lucroOrc,
                lucroReal,
                margemOrcPct,
                margemRealPct,
                extractor.scale2(invOrc),
                extractor.scale2(recLiqReal.subtract(recLiqOrc)),
                extractor.percentualVariacao(recLiqReal, recLiqOrc),
                extractor.scale2(totalDespesasReal.subtract(totalDespesasOrc)),
                extractor.percentualVariacao(totalDespesasReal, totalDespesasOrc),
                extractor.scale2(lucroReal.subtract(lucroOrc)),
                extractor.percentualVariacao(lucroReal, lucroOrc),
                extractor.scale2(recLiqReal.subtract(recLiqOrc)),
                extractor.scale2(totalDespesasOrc.subtract(totalDespesasReal)),
                extractor.scale2(lucroReal.subtract(lucroOrc)),
                extractor.percentualSeguro(recLiqReal, recLiqOrc),
                extractor.percentualSeguro(totalDespesasReal, totalDespesasOrc),
                pctExecGeral,
                compAbertoDespesas,
                compTotalDespesas,
                extractor.percentualSeguro(compTotalDespesas, totalDespesasOrc),
                recLiqProj,
                despProj,
                lucroProj,
                margemProjPct,
                classificarDesvioPorNatureza(true, recLiqOrc, recLiqReal),
                classificarDesvioPorNatureza(false, totalDespesasOrc, totalDespesasReal),
                classificarDesvioPorNatureza(true, lucroOrc, lucroReal),
                dre.lancamentosSemClassificacao(),
                extractor.scale2(dre.valorSemClassificacao()),
                premissaProjecao);
    }

    public OrcamentoBuckets somarBuckets(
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
            BigDecimal v = extractor.scale2(item.getValorOrcado());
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

    public BigDecimal calcularValorProjetado(
            BigDecimal orcado,
            BigDecimal realizado,
            BigDecimal compAberto,
            boolean receitaOuLucro,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida) {
        if (periodoEncerrado) {
            return extractor.scale2(realizado);
        }
        if (periodoFuturo) {
            return extractor.scale2(orcado);
        }
        BigDecimal compromissado = realizado.add(extractor.nvl(compAberto));
        if (fracaoDecorrida.compareTo(new BigDecimal("0.08")) < 0) {
            if (receitaOuLucro) {
                return extractor.scale2(orcado.compareTo(BigDecimal.ZERO) > 0 ? orcado : realizado);
            }
            return extractor.scale2(orcado.max(compromissado));
        }
        BigDecimal runRate = realizado.divide(fracaoDecorrida, 4, RoundingMode.HALF_UP);
        if (receitaOuLucro) {
            BigDecimal restanteOrcado = orcado.multiply(BigDecimal.ONE.subtract(fracaoDecorrida));
            BigDecimal hibrido = realizado.add(restanteOrcado);
            return extractor.scale2(fracaoDecorrida.compareTo(new BigDecimal("0.50")) >= 0 ? runRate : hibrido);
        }
        return extractor.scale2(runRate.max(compromissado));
    }

    public BigDecimal calcularFracaoDecorrida(LocalDate inicio, LocalDate fim, LocalDate hoje) {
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

    public String resolverPremissaProjecao(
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

    public List<String> construirAlertas(
            DreGerencialResponseDTO dre,
            OrcamentoIndicadoresExecucaoDTO ind,
            List<OrcamentoComparativoLinhaDTO> arvore) {
        List<String> alertas = new ArrayList<>();
        if (dre != null && dre.lancamentosSemClassificacao() > 0) {
            alertas.add("Atencao: existem " + dre.lancamentosSemClassificacao()
                    + " lancamento(s) sem classificacao gerencial somando R$ " + extractor.scale2(dre.valorSemClassificacao())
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

    private void coletarFolhasRecursivo(OrcamentoComparativoLinhaDTO no, List<OrcamentoComparativoLinhaDTO> out) {
        if (!no.sintetica() || no.filhas() == null || no.filhas().isEmpty()) {
            out.add(no);
            return;
        }
        for (OrcamentoComparativoLinhaDTO filha : no.filhas()) {
            coletarFolhasRecursivo(filha, out);
        }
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
        boolean receitaNatureza = extractor.isContaNaturezaReceita(conta);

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
                    extractor.scale2(somaOrcado),
                    extractor.scale2(somaRealizado),
                    extractor.scale2(somaCompAberto),
                    extractor.scale2(somaCompTotal),
                    extractor.scale2(somaProjetado),
                    filhasDto);
        }

        BigDecimal orcado = extractor.scale2(orcadoPorCodigo.getOrDefault(
                conta.getCodigo(),
                orcadoPorConta.getOrDefault(conta.getIdPlanoConta(), BigDecimal.ZERO)));
        BigDecimal realizado = extractor.scale2(realizadoPorCodigo.getOrDefault(
                conta.getCodigo(),
                realizadoPorContaId.getOrDefault(conta.getIdPlanoConta(), BigDecimal.ZERO)));
        BigDecimal compAberto = extractor.scale2(comprometidoEmAbertoPorCodigo.getOrDefault(
                conta.getCodigo(),
                comprometidoEmAbertoPorContaId.getOrDefault(conta.getIdPlanoConta(), BigDecimal.ZERO)));
        BigDecimal compExtra = extractor.scale2(comprometidoExtraCompetenciaPorCodigo.getOrDefault(
                conta.getCodigo(),
                comprometidoExtraCompetenciaPorContaId.getOrDefault(conta.getIdPlanoConta(), BigDecimal.ZERO)));
        BigDecimal compTotal = extractor.scale2(realizado.add(compExtra));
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
        BigDecimal desvioAbs = extractor.scale2(realizado.subtract(orcado));
        BigDecimal desvioPct = extractor.percentualVariacao(realizado, orcado);
        BigDecimal saldo = extractor.scale2(receitaNatureza ? realizado.subtract(orcado) : orcado.subtract(realizado));
        BigDecimal pctExec = extractor.percentualSeguro(realizado, orcado);
        BigDecimal pctComp = extractor.percentualSeguro(compTotal, orcado);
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
}
