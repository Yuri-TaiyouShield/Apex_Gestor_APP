package com.apexgestor.financeiro.dre;

import DTO.AdmCalcRequestDTO;
import DTO.DreContaDetalheDTO;
import DTO.DreIndicadoresResumoDTO;
import DTO.DreLinhaDTO;
import Model.ClassificacaoCusto;
import Model.GrupoDreGerencial;
import Model.NaturezaContaGerencial;
import Model.PlanoContasGerencial;
import Model.TipoContaGerencial;
import Service.AdmCalcEngine;
import Service.DreGerencialService.DefinicaoLinhaDre;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.AcumuladorConta;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.ApuracaoBruta;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.RollupContaCodigo;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.Totais17Linhas;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Agregador da estrutura hierarquica de 17 linhas da DRE e indicadores gerenciais.
 */
@Component
public class DreEstruturaAggregator {

    private final AdmCalcEngine admCalcEngine;

    public DreEstruturaAggregator(AdmCalcEngine admCalcEngine) {
        this.admCalcEngine = admCalcEngine;
    }

    public Totais17Linhas calcularTotais17Linhas(ApuracaoBruta ap) {
        BigDecimal l1ReceitaBruta = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.RECEITA_BRUTA);
        BigDecimal l2Devolucoes = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.DEVOLUCOES_CANCELAMENTOS);
        BigDecimal l3Descontos = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.DESCONTOS_CONCEDIDOS);
        BigDecimal l4TributosVendas = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.TRIBUTOS_SOBRE_VENDAS);
        BigDecimal l5ReceitaLiquida = l1ReceitaBruta.subtract(l2Devolucoes).subtract(l3Descontos).subtract(l4TributosVendas);

        BigDecimal l6Cmv = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.CMV);
        BigDecimal l7LucroBruto = l5ReceitaLiquida.subtract(l6Cmv);

        BigDecimal l8DespComerciais = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.DESPESA_COMERCIAL);
        BigDecimal l9DespAdministrativas = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.DESPESA_ADMINISTRATIVA);
        BigDecimal l10DespOperacionais = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.DESPESA_OPERACIONAL)
                .add(DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.DESPESA_INFRAESTRUTURA));
        BigDecimal l11DespPessoal = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.DESPESA_PESSOAL);

        BigDecimal outrasReceitas = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.OUTRAS_RECEITAS);
        BigDecimal outrasDespesas = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.OUTRAS_DESPESAS);
        BigDecimal l12OutrasReceitasDespesasOp = outrasReceitas.subtract(outrasDespesas);

        BigDecimal despesasOperacionaisGrupos = l8DespComerciais
                .add(l9DespAdministrativas)
                .add(l10DespOperacionais)
                .add(l11DespPessoal);

        BigDecimal l13ResultadoOperacional = l7LucroBruto
                .subtract(despesasOperacionaisGrupos)
                .add(l12OutrasReceitasDespesasOp);

        BigDecimal receitasFinanceiras = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.RECEITA_FINANCEIRA);
        BigDecimal despesasFinanceiras = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.DESPESA_FINANCEIRA);
        BigDecimal l14ResultadoFinanceiroLiquido = receitasFinanceiras.subtract(despesasFinanceiras);

        BigDecimal l15ResultadoAntesTributos = l13ResultadoOperacional.add(l14ResultadoFinanceiroLiquido);
        BigDecimal l16TributosSobreLucro = DreEstruturaModelo.somaGrupo(ap.acumuladorPorConta(), ap.valoresSemContaPorGrupo(), GrupoDreGerencial.TRIBUTOS_SOBRE_LUCRO);
        BigDecimal l17ResultadoLiquido = l15ResultadoAntesTributos.subtract(l16TributosSobreLucro);

        Map<Integer, BigDecimal> porLinha = new LinkedHashMap<>();
        porLinha.put(1, l1ReceitaBruta);
        porLinha.put(2, l2Devolucoes);
        porLinha.put(3, l3Descontos);
        porLinha.put(4, l4TributosVendas);
        porLinha.put(5, l5ReceitaLiquida);
        porLinha.put(6, l6Cmv);
        porLinha.put(7, l7LucroBruto);
        porLinha.put(8, l8DespComerciais);
        porLinha.put(9, l9DespAdministrativas);
        porLinha.put(10, l10DespOperacionais);
        porLinha.put(11, l11DespPessoal);
        porLinha.put(12, l12OutrasReceitasDespesasOp);
        porLinha.put(13, l13ResultadoOperacional);
        porLinha.put(14, l14ResultadoFinanceiroLiquido);
        porLinha.put(15, l15ResultadoAntesTributos);
        porLinha.put(16, l16TributosSobreLucro);
        porLinha.put(17, l17ResultadoLiquido);

        return new Totais17Linhas(
                l1ReceitaBruta,
                l2Devolucoes.add(l3Descontos).add(l4TributosVendas),
                l5ReceitaLiquida,
                l6Cmv,
                l7LucroBruto,
                despesasOperacionaisGrupos.add(outrasDespesas),
                l13ResultadoOperacional,
                l14ResultadoFinanceiroLiquido,
                l15ResultadoAntesTributos,
                l16TributosSobreLucro,
                l17ResultadoLiquido,
                porLinha);
    }

    public List<DreLinhaDTO> construir17Linhas(
            ApuracaoBruta principal,
            Totais17Linhas totaisPrincipal,
            ApuracaoBruta comparacao,
            Totais17Linhas totaisComparacao) {
        BigDecimal baseVerticalPrincipal = totaisPrincipal.receitaLiquida();
        BigDecimal baseVerticalComparacao = totaisComparacao == null ? null : totaisComparacao.receitaLiquida();

        List<DreLinhaDTO> resultado = new ArrayList<>(17);
        for (DefinicaoLinhaDre def : DreEstruturaModelo.ESTRUTURA_17_LINHAS) {
            BigDecimal valor = DreEstruturaModelo.scale2(totaisPrincipal.porLinha().getOrDefault(def.numero(), BigDecimal.ZERO));
            BigDecimal av = DreEstruturaModelo.calcPercent(valor, baseVerticalPrincipal);

            BigDecimal valorComp = totaisComparacao == null
                    ? null
                    : DreEstruturaModelo.scale2(totaisComparacao.porLinha().getOrDefault(def.numero(), BigDecimal.ZERO));
            BigDecimal variacaoAbs = valorComp == null ? null : DreEstruturaModelo.scale2(valor.subtract(valorComp));
            BigDecimal ah = valorComp == null ? null : DreEstruturaModelo.calcHorizontalPercent(valor, valorComp);
            String statusVar = DreEstruturaModelo.classificarStatusVariacao(def.tipoLinha(), valor, valorComp);

            List<DreContaDetalheDTO> contasLinha = def.grupos().isEmpty()
                    ? List.of()
                    : construirContasDaLinha(
                            def,
                            principal,
                            baseVerticalPrincipal,
                            comparacao,
                            baseVerticalComparacao);

            long qtdLancamentos = def.grupos().stream()
                    .mapToLong(g -> DreEstruturaModelo.qtdGrupo(principal.acumuladorPorConta(), principal.qtdSemContaPorGrupo(), g))
                    .sum();

            resultado.add(new DreLinhaDTO(
                    def.numero(),
                    def.codigo(),
                    def.titulo(),
                    def.tipoLinha(),
                    def.sinal(),
                    def.grupos(),
                    valor,
                    av,
                    valorComp,
                    variacaoAbs,
                    ah,
                    statusVar,
                    qtdLancamentos,
                    def.explicacao(),
                    contasLinha));
        }
        return resultado;
    }

    public DreIndicadoresResumoDTO montarIndicadores(ApuracaoBruta ap, Totais17Linhas t) {
        BigDecimal despesasFixas = BigDecimal.ZERO;
        BigDecimal despesasVariaveis = BigDecimal.ZERO;

        for (AcumuladorConta acc : ap.acumuladorPorConta().values()) {
            PlanoContasGerencial c = acc.getConta();
            if (c.getTipoConta() == TipoContaGerencial.DESPESA
                    || (c.getTipoConta() == TipoContaGerencial.FINANCEIRO && c.getNatureza() == NaturezaContaGerencial.DEBITO)
                    || (c.getTipoConta() == TipoContaGerencial.OUTRAS && c.getNatureza() == NaturezaContaGerencial.DEBITO)) {
                if (c.getClassificacaoCusto() == ClassificacaoCusto.VARIAVEL) {
                    despesasVariaveis = despesasVariaveis.add(acc.getValor());
                } else if (c.getClassificacaoCusto() == ClassificacaoCusto.FIXO) {
                    despesasFixas = despesasFixas.add(acc.getValor());
                }
            }
        }
        BigDecimal despSemConta = DreEstruturaModelo.nvl(ap.valoresSemContaPorGrupo().get(GrupoDreGerencial.DESPESA_OPERACIONAL));
        despesasFixas = despesasFixas.add(despSemConta);

        BigDecimal custosVariaveisTotais = t.cmv().add(despesasVariaveis).max(BigDecimal.ZERO);
        BigDecimal margemContribuicaoValor = t.receitaLiquida().subtract(custosVariaveisTotais);
        BigDecimal margemContribuicaoPct = DreEstruturaModelo.defaultedPercent(
                DreEstruturaModelo.calcPercent(margemContribuicaoValor, t.receitaLiquida()));

        BigDecimal pontoEquilibrioReceita = BigDecimal.ZERO;
        if (t.receitaLiquida().compareTo(BigDecimal.ZERO) > 0
                && margemContribuicaoValor.compareTo(BigDecimal.ZERO) > 0
                && despesasFixas.compareTo(BigDecimal.ZERO) >= 0) {
            try {
                Map<String, BigDecimal> calc = admCalcEngine.calculate(new AdmCalcRequestDTO(
                        null, null,
                        t.receitaLiquida().max(BigDecimal.ZERO),
                        t.cmv().max(BigDecimal.ZERO),
                        despesasFixas.max(BigDecimal.ZERO),
                        t.tributosSobreLucro().max(BigDecimal.ZERO),
                        despesasFixas.max(BigDecimal.ZERO),
                        custosVariaveisTotais,
                        null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                        "PERCENTUAL"));
                pontoEquilibrioReceita = DreEstruturaModelo.nvl(calc.get("pontoEquilibrioReceita"));
            } catch (IllegalArgumentException ignored) {
                pontoEquilibrioReceita = BigDecimal.ZERO;
            }
        }

        BigDecimal saldoCaixa = ap.entradasRealizadasCaixa().subtract(ap.saidasRealizadasCaixa());
        BigDecimal diffCompCaixa = t.resultadoLiquidoGerencial().subtract(saldoCaixa);

        return new DreIndicadoresResumoDTO(
                DreEstruturaModelo.scale2(t.receitaBruta()),
                DreEstruturaModelo.scale2(t.deducoesTotais()),
                DreEstruturaModelo.scale2(t.receitaLiquida()),
                DreEstruturaModelo.scale2(t.cmv()),
                DreEstruturaModelo.scale2(t.lucroBruto()),
                DreEstruturaModelo.defaultedPercent(DreEstruturaModelo.calcPercent(t.lucroBruto(), t.receitaLiquida())),
                DreEstruturaModelo.scale2(t.despesasOperacionaisTotais()),
                DreEstruturaModelo.scale2(despesasFixas),
                DreEstruturaModelo.scale2(despesasVariaveis),
                DreEstruturaModelo.scale2(custosVariaveisTotais),
                DreEstruturaModelo.scale2(margemContribuicaoValor),
                margemContribuicaoPct,
                DreEstruturaModelo.scale2(pontoEquilibrioReceita),
                DreEstruturaModelo.scale2(t.resultadoOperacional()),
                DreEstruturaModelo.defaultedPercent(DreEstruturaModelo.calcPercent(t.resultadoOperacional(), t.receitaLiquida())),
                DreEstruturaModelo.scale2(t.resultadoFinanceiroLiquido()),
                DreEstruturaModelo.scale2(t.resultadoAntesTributos()),
                DreEstruturaModelo.scale2(t.tributosSobreLucro()),
                DreEstruturaModelo.scale2(t.resultadoLiquidoGerencial()),
                DreEstruturaModelo.defaultedPercent(DreEstruturaModelo.calcPercent(t.resultadoLiquidoGerencial(), t.receitaLiquida())),
                ap.entradasRealizadasCaixa(),
                ap.saidasRealizadasCaixa(),
                DreEstruturaModelo.scale2(saldoCaixa),
                DreEstruturaModelo.scale2(diffCompCaixa));
    }

    private List<DreContaDetalheDTO> construirContasDaLinha(
            DefinicaoLinhaDre def,
            ApuracaoBruta principal,
            BigDecimal baseVerticalPrincipal,
            ApuracaoBruta comparacao,
            BigDecimal baseVerticalComparacao) {
        Set<GrupoDreGerencial> gruposAlvo = EnumSet.copyOf(def.grupos());
        boolean linhaSinalizada = "+/-".equals(def.sinal());
        Map<String, RollupContaCodigo> porCodigoPrincipal = agruparPorCodigoConta(principal, gruposAlvo, linhaSinalizada);
        Map<String, RollupContaCodigo> porCodigoComp = comparacao == null
                ? Map.of()
                : agruparPorCodigoConta(comparacao, gruposAlvo, linhaSinalizada);

        List<DreContaDetalheDTO> folhas = new ArrayList<>();
        for (RollupContaCodigo r : porCodigoPrincipal.values()) {
            PlanoContasGerencial c = r.getConta();
            BigDecimal val = DreEstruturaModelo.scale2(r.getValor());
            RollupContaCodigo rc = porCodigoComp.get(c.getCodigo());
            BigDecimal valComp = comparacao == null ? null : DreEstruturaModelo.scale2(rc == null ? BigDecimal.ZERO : rc.getValor());
            long qtd = r.getQuantidade();

            if (val.compareTo(BigDecimal.ZERO) == 0
                    && (valComp == null || valComp.compareTo(BigDecimal.ZERO) == 0)
                    && qtd == 0
                    && !c.isSistemaPadrao()) {
                continue;
            }

            BigDecimal av = DreEstruturaModelo.calcPercent(val, baseVerticalPrincipal);
            BigDecimal varAbs = valComp == null ? null : DreEstruturaModelo.scale2(val.subtract(valComp));
            BigDecimal ah = valComp == null ? null : DreEstruturaModelo.calcHorizontalPercent(val, valComp);

            folhas.add(new DreContaDetalheDTO(
                    c.getIdPlanoConta(),
                    c.getContaPaiId(),
                    c.getCodigo(),
                    c.getNome(),
                    c.getTipoConta(),
                    c.getNatureza(),
                    c.getClassificacaoCusto(),
                    c.getGrupoDre(),
                    !c.isAceitaLancamento(),
                    val,
                    av,
                    valComp,
                    varAbs,
                    ah,
                    qtd,
                    List.of()));
        }

        for (GrupoDreGerencial g : def.grupos()) {
            BigDecimal semContaPrincipal = DreEstruturaModelo.nvl(principal.valoresSemContaPorGrupo().get(g));
            BigDecimal semContaComp = comparacao == null
                    ? null
                    : DreEstruturaModelo.nvl(comparacao.valoresSemContaPorGrupo().get(g));
            long qtdSemConta = principal.qtdSemContaPorGrupo().getOrDefault(g, 0L);

            if (semContaPrincipal.compareTo(BigDecimal.ZERO) != 0
                    || (semContaComp != null && semContaComp.compareTo(BigDecimal.ZERO) != 0)) {
                BigDecimal val = DreEstruturaModelo.scale2(semContaPrincipal);
                BigDecimal valComp = semContaComp == null ? null : DreEstruturaModelo.scale2(semContaComp);
                folhas.add(new DreContaDetalheDTO(
                        -1L,
                        null,
                        "PENDENTE",
                        "Lancamentos Pendentes de Classificacao (" + g.name() + ")",
                        def.numero() == 1 ? TipoContaGerencial.RECEITA : TipoContaGerencial.DESPESA,
                        def.numero() == 1 ? NaturezaContaGerencial.CREDITO : NaturezaContaGerencial.DEBITO,
                        ClassificacaoCusto.NAO_APLICAVEL,
                        g,
                        false,
                        val,
                        DreEstruturaModelo.calcPercent(val, baseVerticalPrincipal),
                        valComp,
                        valComp == null ? null : DreEstruturaModelo.scale2(val.subtract(valComp)),
                        valComp == null ? null : DreEstruturaModelo.calcHorizontalPercent(val, valComp),
                        qtdSemConta,
                        List.of()));
            }
        }

        return montarHierarquiaContasLinha(folhas, principal.contasPorId(), baseVerticalPrincipal, comparacao != null);
    }

    private List<DreContaDetalheDTO> montarHierarquiaContasLinha(
            List<DreContaDetalheDTO> analiticas,
            Map<Long, PlanoContasGerencial> contasPorId,
            BigDecimal baseVerticalPrincipal,
            boolean temComparacao) {
        Map<Long, List<DreContaDetalheDTO>> filhasPorPai = new LinkedHashMap<>();
        List<DreContaDetalheDTO> raizes = new ArrayList<>();

        for (DreContaDetalheDTO item : analiticas) {
            if (item.contaPaiId() != null && contasPorId.containsKey(item.contaPaiId())) {
                filhasPorPai.computeIfAbsent(item.contaPaiId(), ignored -> new ArrayList<>()).add(item);
            } else {
                raizes.add(item);
            }
        }

        List<DreContaDetalheDTO> resultado = new ArrayList<>();
        for (Map.Entry<Long, List<DreContaDetalheDTO>> entry : filhasPorPai.entrySet()) {
            PlanoContasGerencial pai = contasPorId.get(entry.getKey());
            List<DreContaDetalheDTO> filhas = entry.getValue();
            BigDecimal somaVal = filhas.stream().map(DreContaDetalheDTO::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal somaComp = temComparacao
                    ? filhas.stream()
                            .map(f -> f.valorComparacao() == null ? BigDecimal.ZERO : f.valorComparacao())
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                    : null;
            long somaQtd = filhas.stream().mapToLong(DreContaDetalheDTO::quantidadeLancamentos).sum();

            resultado.add(new DreContaDetalheDTO(
                    pai.getIdPlanoConta(),
                    pai.getContaPaiId(),
                    pai.getCodigo(),
                    pai.getNome(),
                    pai.getTipoConta(),
                    pai.getNatureza(),
                    pai.getClassificacaoCusto(),
                    pai.getGrupoDre(),
                    true,
                    DreEstruturaModelo.scale2(somaVal),
                    DreEstruturaModelo.calcPercent(somaVal, baseVerticalPrincipal),
                    somaComp == null ? null : DreEstruturaModelo.scale2(somaComp),
                    somaComp == null ? null : DreEstruturaModelo.scale2(somaVal.subtract(somaComp)),
                    somaComp == null ? null : DreEstruturaModelo.calcHorizontalPercent(somaVal, somaComp),
                    somaQtd,
                    filhas));
        }

        for (DreContaDetalheDTO r : raizes) {
            if (!filhasPorPai.containsKey(r.idPlanoConta())) {
                resultado.add(r);
            }
        }

        resultado.sort(Comparator.comparing(DreContaDetalheDTO::codigo, Comparator.nullsLast(String::compareTo)));
        return resultado;
    }

    private Map<String, RollupContaCodigo> agruparPorCodigoConta(
            ApuracaoBruta ap,
            Set<GrupoDreGerencial> gruposAlvo,
            boolean linhaSinalizada) {
        Map<String, RollupContaCodigo> mapa = new LinkedHashMap<>();
        for (PlanoContasGerencial conta : ap.contasPorCodigo().values()) {
            if (conta.isAceitaLancamento() && gruposAlvo.contains(conta.getGrupoDre())) {
                mapa.put(conta.getCodigo(), new RollupContaCodigo(conta));
            }
        }
        for (AcumuladorConta acc : ap.acumuladorPorConta().values()) {
            PlanoContasGerencial c = acc.getConta();
            if (!gruposAlvo.contains(c.getGrupoDre())) {
                continue;
            }
            RollupContaCodigo slot = mapa.computeIfAbsent(c.getCodigo(), ignored -> new RollupContaCodigo(c));
            boolean isDebitoEmLinhaSinalizada = linhaSinalizada
                    && (c.getGrupoDre() == GrupoDreGerencial.OUTRAS_DESPESAS
                            || c.getGrupoDre() == GrupoDreGerencial.DESPESA_FINANCEIRA
                            || c.getNatureza() == NaturezaContaGerencial.DEBITO);
            BigDecimal valorAjustado = isDebitoEmLinhaSinalizada
                    ? acc.getValor().negate()
                    : acc.getValor();
            slot.somar(valorAjustado, acc.getQuantidade());
        }
        return mapa;
    }
}
