package com.apexgestor.financeiro.dre;

import DTO.DreComparativoFiliaisResponseDTO;
import DTO.DreDiagnosticoGerencialDTO;
import DTO.DreEvolucaoPontoDTO;
import DTO.DreEvolucaoResponseDTO;
import DTO.DreFatorRelevanteDTO;
import DTO.DreFilialColunaDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreIndicadoresResumoDTO;
import DTO.DreLinhaDTO;
import Model.CentroCusto;
import Service.ConsolidacaoCompetenciaService;
import Service.DreGerencialService.FiltroDreRequest;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.ApuracaoBruta;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.EscopoFiliais;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.FilialInfo;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.JanelaPeriodo;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.Totais17Linhas;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Motor de evolucao temporal, comparativo entre filiais e diagnostico gerencial da DRE.
 */
@Component
public class DreAnaliseDiagnosticoEngine {

    private final DreApuracaoCollector collector;
    private final DreEstruturaAggregator aggregator;
    private final ConsolidacaoCompetenciaService consolidacaoService;

    public DreAnaliseDiagnosticoEngine(
            DreApuracaoCollector collector,
            DreEstruturaAggregator aggregator,
            ConsolidacaoCompetenciaService consolidacaoService) {
        this.collector = collector;
        this.aggregator = aggregator;
        this.consolidacaoService = consolidacaoService;
    }

    public DreGerencialResponseDTO montarDreResponse(
            JanelaPeriodo janela,
            boolean comparar,
            Long empresaId,
            EscopoFiliais escopo,
            CentroCusto centroFiltro,
            ApuracaoBruta principal,
            ApuracaoBruta comparacao) {
        Totais17Linhas totaisPrincipal = aggregator.calcularTotais17Linhas(principal);
        Totais17Linhas totaisComparacao = comparacao == null ? null : aggregator.calcularTotais17Linhas(comparacao);

        List<DreLinhaDTO> linhas = aggregator.construir17Linhas(principal, totaisPrincipal, comparacao, totaisComparacao);
        DreIndicadoresResumoDTO indicadores = aggregator.montarIndicadores(principal, totaisPrincipal);
        DreDiagnosticoGerencialDTO diagnostico = construirDiagnostico(
                janela, principal, totaisPrincipal, totaisComparacao, indicadores, linhas);

        return new DreGerencialResponseDTO(
                janela.tipoPeriodo(),
                janela.rotulo(),
                janela.inicio(),
                janela.fim(),
                comparar,
                comparar ? janela.rotuloComparacao() : null,
                comparar ? janela.comparacaoInicio() : null,
                comparar ? janela.comparacaoFim() : null,
                empresaId,
                escopo.consolidadoEmpresa() ? null : escopo.filialUnicaId(),
                escopo.rotuloFilial(),
                escopo.consolidadoEmpresa(),
                centroFiltro == null ? null : centroFiltro.getIdCentroCusto(),
                centroFiltro == null ? null : centroFiltro.getNome(),
                "RECEITA_LIQUIDA (Linha 5 = 100,00%)",
                principal.lancamentosSemClassificacao(),
                principal.valorSemClassificacao(),
                indicadores,
                diagnostico,
                linhas);
    }

    public DreEvolucaoResponseDTO evoluirDre(
            String competenciaInicio,
            String competenciaFim,
            Integer meses,
            Long centroCustoId,
            Long filialId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        collector.requireTenant(empresaId, currentFilialId);
        EscopoFiliais escopo = collector.resolverEscopoFiliais(filialId, consolidarFiliais, empresaId, currentFilialId);
        CentroCusto centroFiltro = collector.validarCentroCustoFiltro(centroCustoId, empresaId, escopo.filialReferenciaPlano());

        YearMonth fimYm = (competenciaFim != null && !competenciaFim.isBlank())
                ? consolidacaoService.parseCompetencia(competenciaFim)
                : YearMonth.now();
        int qtdMeses = meses == null ? 6 : Math.min(Math.max(meses, 1), DreEstruturaModelo.MAX_MESES_EVOLUCAO);
        YearMonth inicioYm = (competenciaInicio != null && !competenciaInicio.isBlank())
                ? consolidacaoService.parseCompetencia(competenciaInicio)
                : fimYm.minusMonths(qtdMeses - 1L);

        if (fimYm.isBefore(inicioYm)) {
            throw new IllegalArgumentException("Competencia final nao pode ser anterior a competencia inicial.");
        }
        long monthsBetween = ChronoUnit.MONTHS.between(inicioYm, fimYm) + 1;
        if (monthsBetween > DreEstruturaModelo.MAX_MESES_EVOLUCAO) {
            throw new IllegalArgumentException(
                    "Evolucao da DRE suporta no maximo " + DreEstruturaModelo.MAX_MESES_EVOLUCAO + " meses por consulta.");
        }

        List<DreEvolucaoPontoDTO> serie = new ArrayList<>();
        BigDecimal receitaLiquidaAcum = BigDecimal.ZERO;
        BigDecimal lucroBrutoAcum = BigDecimal.ZERO;
        BigDecimal resultadoLiquidoAcum = BigDecimal.ZERO;

        YearMonth cursor = inicioYm;
        while (!cursor.isAfter(fimYm)) {
            ApuracaoBruta mesApuracao = collector.apurarIntervalo(
                    empresaId,
                    escopo.filiaisIds(),
                    escopo.filialReferenciaPlano(),
                    centroFiltro == null ? null : centroFiltro.getIdCentroCusto(),
                    cursor.atDay(1),
                    cursor.atEndOfMonth());
            Totais17Linhas t = aggregator.calcularTotais17Linhas(mesApuracao);
            BigDecimal mb = DreEstruturaModelo.calcPercent(t.lucroBruto(), t.receitaLiquida());
            BigDecimal mo = DreEstruturaModelo.calcPercent(t.resultadoOperacional(), t.receitaLiquida());
            BigDecimal ml = DreEstruturaModelo.calcPercent(t.resultadoLiquidoGerencial(), t.receitaLiquida());

            serie.add(new DreEvolucaoPontoDTO(
                    cursor.toString(),
                    collector.formatarRotuloMes(cursor),
                    DreEstruturaModelo.scale2(t.receitaBruta()),
                    DreEstruturaModelo.scale2(t.receitaLiquida()),
                    DreEstruturaModelo.scale2(t.cmv()),
                    DreEstruturaModelo.scale2(t.lucroBruto()),
                    DreEstruturaModelo.scale2(t.despesasOperacionaisTotais()),
                    DreEstruturaModelo.scale2(t.resultadoOperacional()),
                    DreEstruturaModelo.scale2(t.resultadoLiquidoGerencial()),
                    mb == null ? BigDecimal.ZERO : mb,
                    mo == null ? BigDecimal.ZERO : mo,
                    ml == null ? BigDecimal.ZERO : ml,
                    DreEstruturaModelo.scale2(mesApuracao.entradasRealizadasCaixa().subtract(mesApuracao.saidasRealizadasCaixa()))));

            receitaLiquidaAcum = receitaLiquidaAcum.add(t.receitaLiquida());
            lucroBrutoAcum = lucroBrutoAcum.add(t.lucroBruto());
            resultadoLiquidoAcum = resultadoLiquidoAcum.add(t.resultadoLiquidoGerencial());
            cursor = cursor.plusMonths(1);
        }

        BigDecimal margemMedia = DreEstruturaModelo.calcPercent(resultadoLiquidoAcum, receitaLiquidaAcum);
        String tendenciaReceita = avaliarTendencia(
                serie.isEmpty() ? BigDecimal.ZERO : serie.get(0).receitaLiquida(),
                serie.isEmpty() ? BigDecimal.ZERO : serie.get(serie.size() - 1).receitaLiquida());
        String tendenciaResultado = avaliarTendencia(
                serie.isEmpty() ? BigDecimal.ZERO : serie.get(0).resultadoLiquidoGerencial(),
                serie.isEmpty() ? BigDecimal.ZERO : serie.get(serie.size() - 1).resultadoLiquidoGerencial());

        return new DreEvolucaoResponseDTO(
                inicioYm.toString(),
                fimYm.toString(),
                serie.size(),
                empresaId,
                escopo.consolidadoEmpresa() ? null : escopo.filialUnicaId(),
                escopo.consolidadoEmpresa(),
                centroFiltro == null ? null : centroFiltro.getIdCentroCusto(),
                DreEstruturaModelo.scale2(receitaLiquidaAcum),
                DreEstruturaModelo.scale2(lucroBrutoAcum),
                DreEstruturaModelo.scale2(resultadoLiquidoAcum),
                margemMedia == null ? BigDecimal.ZERO : margemMedia,
                tendenciaReceita,
                tendenciaResultado,
                serie);
    }

    public DreComparativoFiliaisResponseDTO compararFiliais(
            FiltroDreRequest filtro,
            Long empresaId,
            Long currentFilialId) {
        collector.requireTenant(empresaId, currentFilialId);
        JanelaPeriodo janela = collector.resolverPeriodo(filtro);
        List<FilialInfo> filiaisEmpresa = collector.listarFiliaisEmpresa(empresaId, currentFilialId);
        List<Long> todasIds = filiaisEmpresa.stream().map(FilialInfo::idFilial).toList();

        ApuracaoBruta consolidada = collector.apurarIntervalo(
                empresaId,
                todasIds,
                currentFilialId,
                filtro.centroCustoId(),
                janela.inicio(),
                janela.fim());
        Totais17Linhas totaisEmpresa = aggregator.calcularTotais17Linhas(consolidada);
        DreIndicadoresResumoDTO indicadoresEmpresa = aggregator.montarIndicadores(consolidada, totaisEmpresa);

        List<DreFilialColunaDTO> colunas = new ArrayList<>();
        for (FilialInfo fil : filiaisEmpresa) {
            ApuracaoBruta apFilial = collector.apurarIntervalo(
                    empresaId,
                    List.of(fil.idFilial()),
                    fil.idFilial(),
                    filtro.centroCustoId(),
                    janela.inicio(),
                    janela.fim());
            Totais17Linhas tf = aggregator.calcularTotais17Linhas(apFilial);
            List<DreLinhaDTO> linhasFilial = aggregator.construir17Linhas(apFilial, tf, null, null);
            BigDecimal partReceita = DreEstruturaModelo.calcPercent(tf.receitaLiquida(), totaisEmpresa.receitaLiquida());
            BigDecimal partResultado = DreEstruturaModelo.calcPercent(tf.resultadoLiquidoGerencial(), totaisEmpresa.resultadoLiquidoGerencial());

            colunas.add(new DreFilialColunaDTO(
                    fil.idFilial(),
                    fil.codigo(),
                    fil.nome(),
                    DreEstruturaModelo.scale2(tf.receitaBruta()),
                    DreEstruturaModelo.scale2(tf.receitaLiquida()),
                    DreEstruturaModelo.scale2(tf.cmv()),
                    DreEstruturaModelo.scale2(tf.lucroBruto()),
                    DreEstruturaModelo.scale2(tf.despesasOperacionaisTotais()),
                    DreEstruturaModelo.scale2(tf.resultadoOperacional()),
                    DreEstruturaModelo.scale2(tf.resultadoLiquidoGerencial()),
                    DreEstruturaModelo.defaultedPercent(DreEstruturaModelo.calcPercent(tf.lucroBruto(), tf.receitaLiquida())),
                    DreEstruturaModelo.defaultedPercent(DreEstruturaModelo.calcPercent(tf.resultadoLiquidoGerencial(), tf.receitaLiquida())),
                    DreEstruturaModelo.defaultedPercent(partReceita),
                    DreEstruturaModelo.defaultedPercent(partResultado),
                    linhasFilial));
        }

        List<String> destaques = new ArrayList<>();
        if (colunas.size() > 1) {
            DreFilialColunaDTO maiorReceita = colunas.stream()
                    .max(Comparator.comparing(DreFilialColunaDTO::receitaLiquida))
                    .orElse(null);
            DreFilialColunaDTO maiorLucro = colunas.stream()
                    .max(Comparator.comparing(DreFilialColunaDTO::resultadoLiquidoGerencial))
                    .orElse(null);
            if (maiorReceita != null) {
                destaques.add("Maior Receita Liquida: " + maiorReceita.filialNome()
                        + " (R$ " + maiorReceita.receitaLiquida() + " / "
                        + maiorReceita.participacaoReceitaLiquidaPercentual() + "% da empresa).");
            }
            if (maiorLucro != null) {
                destaques.add("Maior Resultado Liquido: " + maiorLucro.filialNome()
                        + " (R$ " + maiorLucro.resultadoLiquidoGerencial()
                        + ", margem liquida de " + maiorLucro.margemLiquidaPercentual() + "%).");
            }
        } else {
            destaques.add("Empresa opera com 1 filial ativa cadastrada no periodo consultado.");
        }

        return new DreComparativoFiliaisResponseDTO(
                janela.tipoPeriodo(),
                janela.rotulo(),
                janela.inicio(),
                janela.fim(),
                empresaId,
                filtro.centroCustoId(),
                indicadoresEmpresa,
                colunas,
                destaques);
    }

    private DreDiagnosticoGerencialDTO construirDiagnostico(
            JanelaPeriodo janela,
            ApuracaoBruta principal,
            Totais17Linhas t,
            Totais17Linhas tComp,
            DreIndicadoresResumoDTO ind,
            List<DreLinhaDTO> linhas) {
        String situacao;
        String manchete;
        if (t.receitaBruta().compareTo(BigDecimal.ZERO) == 0 && t.despesasOperacionaisTotais().compareTo(BigDecimal.ZERO) == 0) {
            situacao = "EQUILIBRIO";
            manchete = "Sem movimentacoes de receita ou despesa registradas na competencia " + janela.rotulo() + ".";
        } else if (t.resultadoLiquidoGerencial().compareTo(BigDecimal.ZERO) > 0) {
            situacao = "LUCRO";
            manchete = "A operacao gerou lucro liquido gerencial de R$ " + DreEstruturaModelo.scale2(t.resultadoLiquidoGerencial())
                    + " (" + ind.margemLiquidaPercentual() + "% da receita liquida) em " + janela.rotulo() + ".";
        } else if (t.resultadoLiquidoGerencial().compareTo(BigDecimal.ZERO) < 0) {
            situacao = "PREJUIZO";
            manchete = "A operacao acumulou prejuizo gerencial de R$ " + DreEstruturaModelo.scale2(t.resultadoLiquidoGerencial().abs())
                    + " (" + ind.margemLiquidaPercentual() + "% sobre a receita liquida) em " + janela.rotulo() + ".";
        } else {
            situacao = "EQUILIBRIO";
            manchete = "A operacao fechou exatamente no ponto de equilibrio (R$ 0,00) em " + janela.rotulo() + ".";
        }

        String expResultado = "A Receita Liquida foi de R$ " + ind.receitaLiquida()
                + ", o CMV consumiu R$ " + ind.cmv()
                + ", gerando R$ " + ind.lucroBruto() + " de Lucro Bruto (" + ind.margemBrutaPercentual()
                + "%). Apos as despesas operacionais (R$ " + ind.despesasOperacionaisTotais()
                + "), o Resultado Operacional foi de R$ " + ind.resultadoOperacional()
                + ", somado ao Resultado Financeiro Liquido de R$ " + ind.resultadoFinanceiroLiquido()
                + " (LAIR de R$ " + ind.resultadoAntesTributos()
                + "), resultando em R$ " + ind.resultadoLiquidoGerencial() + " de Resultado Liquido Gerencial.";

        String expCompCaixa;
        if (ind.diferencaCompetenciaVsCaixa().compareTo(BigDecimal.ZERO) == 0) {
            expCompCaixa = "O resultado economico da DRE (R$ " + ind.resultadoLiquidoGerencial()
                    + ") coincide com o saldo realizado no caixa no periodo (R$ " + ind.saldoRealizadoCaixa() + ").";
        } else if (ind.resultadoLiquidoGerencial().compareTo(ind.saldoRealizadoCaixa()) > 0) {
            expCompCaixa = "Atencao: o lucro economico na DRE (R$ " + ind.resultadoLiquidoGerencial()
                    + ") e maior que o dinheiro liquido que entrou no caixa (R$ " + ind.saldoRealizadoCaixa()
                    + "). Isso ocorre quando ha vendas a prazo/parceladas ainda nao recebidas ou pagamentos de obrigacoes de meses anteriores.";
        } else {
            expCompCaixa = "O saldo realizado no caixa (R$ " + ind.saldoRealizadoCaixa()
                    + ") superou o resultado por competencia da DRE (R$ " + ind.resultadoLiquidoGerencial()
                    + "), pois houve recebimento de vendas de periodos anteriores ou despesas lançadas na competencia que ainda nao venceram/foram pagas.";
        }

        String expPe = ind.pontoEquilibrioContabilReceita().compareTo(BigDecimal.ZERO) > 0
                ? "Com margem de contribuicao de " + ind.margemContribuicaoPercentual()
                        + "% e despesas fixas de R$ " + ind.despesasFixas()
                        + ", a empresa precisa faturar R$ " + ind.pontoEquilibrioContabilReceita()
                        + " de receita liquida no periodo para empatar custos e despesas."
                : "Cadastre e classifique custos variaveis e despesas fixas para apurar o Ponto de Equilibrio Contabil.";

        List<DreFatorRelevanteDTO> fatores = new ArrayList<>();
        for (DreLinhaDTO l : linhas) {
            if (l.numeroLinha() == 6 || (l.numeroLinha() >= 8 && l.numeroLinha() <= 11)) {
                if (l.valor().compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal pctRec = DreEstruturaModelo.defaultedPercent(l.analiseVerticalPercentual());
                    String imp = pctRec.compareTo(new BigDecimal("25.00")) >= 0 ? "NEGATIVO" : "ATENCAO";
                    fatores.add(new DreFatorRelevanteDTO(
                            l.titulo(),
                            l.tipoLinha(),
                            l.valor(),
                            pctRec,
                            l.analiseHorizontalPercentual(),
                            imp,
                            l.titulo() + " representou " + pctRec + "% da receita liquida do periodo."));
                }
            } else if (l.numeroLinha() == 14 && l.valor().compareTo(BigDecimal.ZERO) < 0) {
                BigDecimal valAbs = l.valor().abs();
                BigDecimal pctRec = DreEstruturaModelo.defaultedPercent(
                        DreEstruturaModelo.calcPercent(valAbs, ind.receitaLiquida()));
                fatores.add(new DreFatorRelevanteDTO(
                        l.titulo(),
                        l.tipoLinha(),
                        valAbs,
                        pctRec,
                        l.analiseHorizontalPercentual(),
                        "ATENCAO",
                        "O Resultado Financeiro Liquido negativo consumiu " + pctRec + "% da receita liquida."));
            }
        }
        fatores.sort(Comparator.comparing(DreFatorRelevanteDTO::valor).reversed());
        if (fatores.size() > 4) {
            fatores = new ArrayList<>(fatores.subList(0, 4));
        }

        List<String> recomendacoes = new ArrayList<>();
        if (principal.lancamentosSemClassificacao() > 0) {
            recomendacoes.add("Classifique os " + principal.lancamentosSemClassificacao()
                    + " lancamento(s) pendentes no Plano de Contas para detalhar corretamente cada grupo de despesa/receita.");
        }
        if (t.resultadoLiquidoGerencial().compareTo(BigDecimal.ZERO) < 0) {
            recomendacoes.add("O resultado do periodo foi negativo; revise os principais grupos de despesas acima e compare o preco de venda/margem dos produtos vendidos.");
        }
        if (tComp != null && tComp.receitaLiquida().compareTo(BigDecimal.ZERO) > 0
                && t.despesasOperacionaisTotais().compareTo(tComp.despesasOperacionaisTotais()) > 0) {
            BigDecimal crescRec = DreEstruturaModelo.defaultedPercent(
                    DreEstruturaModelo.calcHorizontalPercent(t.receitaLiquida(), tComp.receitaLiquida()));
            BigDecimal crescDesp = DreEstruturaModelo.defaultedPercent(
                    DreEstruturaModelo.calcHorizontalPercent(t.despesasOperacionaisTotais(), tComp.despesasOperacionaisTotais()));
            if (crescDesp.compareTo(crescRec) > 0) {
                recomendacoes.add("As despesas cresceram " + crescDesp
                        + "% em relacao ao periodo anterior, ritmo superior a variacao da receita liquida (" + crescRec + "%).");
            }
        }
        if (recomendacoes.isEmpty()) {
            recomendacoes.add("Mantenha o registro diario de vendas, custos de entrada e classificacao das despesas para preservar a confiabilidade da DRE.");
        }

        return new DreDiagnosticoGerencialDTO(
                situacao,
                manchete,
                expResultado,
                expCompCaixa,
                expPe,
                fatores,
                recomendacoes,
                List.copyOf(principal.avisos()));
    }

    private String avaliarTendencia(BigDecimal primeiro, BigDecimal ultimo) {
        int cmp = DreEstruturaModelo.nvl(ultimo).compareTo(DreEstruturaModelo.nvl(primeiro));
        if (cmp > 0) return "CRESCENTE";
        if (cmp < 0) return "DECRESCENTE";
        return "ESTAVEL";
    }
}
