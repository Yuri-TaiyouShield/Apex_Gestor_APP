package com.apexgestor.financeiro.forecast.engine;

import static com.apexgestor.financeiro.forecast.engine.ForecastEngineMath.*;

import DTO.ForecastAlertaRiscoDTO;
import DTO.ForecastCelulaMensalDTO;
import DTO.ForecastContaProjetadaDTO;
import DTO.ForecastDimensaoProjetadaDTO;
import DTO.ForecastDreLinhaDTO;
import DTO.ForecastPremissasCenarioInputDTO;
import DTO.ForecastRegraLinhaInputDTO;
import Model.GrupoDreGerencial;
import Model.MetodoForecast;
import Model.PlanoContasGerencial;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.EstrategiaContextoFinanceiroService.ContextoDreMes;
import Service.EstrategiaContextoFinanceiroService.ContextoOrcamentoAprovado;
import Service.ForecastCalculoEngine.ObservacaoMes;
import Service.ForecastCalculoEngine.PontoSerieProjetada;
import Service.ForecastCalculoEngine.ResultadoSerieProjetada;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Montagem da matriz DRE 17 linhas multi-cenario, extracao historica por conta/linha,
 * derivacao de subtotais contabeis e alertas de coerencia de margem do Forecast.
 */
@Component
public class ForecastDreMatrixAssembler {

    public void coletarLimitacoesHistorico(
            List<ContextoDreMes> historicoDre,
            Optional<ContextoOrcamentoAprovado> orcamentoAprovado,
            int mesesHistoricoEfetivos,
            Set<String> limitacoesGerais) {
        if (mesesHistoricoEfetivos == 0) {
            limitacoesGerais.add("Tenant/filial sem competencias encerradas com historico operacional contabilizado.");
        }
        long semClassif = historicoDre.stream().mapToLong(ContextoDreMes::lancamentosSemClassificacao).sum();
        if (semClassif > 0) {
            limitacoesGerais.add("Existem " + semClassif + " lancamento(s) historico(s) sem classificacao contabil no plano de contas gerencial.");
        }
        for (ContextoDreMes dm : historicoDre) {
            if (dm.avisos() != null) {
                limitacoesGerais.addAll(dm.avisos());
            }
        }
        if (orcamentoAprovado.isEmpty()) {
            limitacoesGerais.add("Nenhuma versao APROVADO de Orcamento Empresarial vinculada ao escopo.");
        }
    }

    public Map<Integer, List<PlanoContasGerencial>> agruparContasPorLinha(
            List<DefinicaoLinhaDre> estrutura17Linhas,
            Collection<PlanoContasGerencial> contasEscopo) {
        Map<Integer, List<PlanoContasGerencial>> mapa = new LinkedHashMap<>();
        if (contasEscopo == null) {
            return mapa;
        }
        for (PlanoContasGerencial c : contasEscopo) {
            if (c == null || !c.isAtivo() || !c.isAceitaLancamento()
                    || c.getGrupoDre() == null || c.getGrupoDre() == GrupoDreGerencial.NAO_APLICAVEL_DRE) {
                continue;
            }
            for (DefinicaoLinhaDre def : estrutura17Linhas) {
                if (def.grupos() != null && def.grupos().contains(c.getGrupoDre())) {
                    mapa.computeIfAbsent(def.numero(), ignored -> new ArrayList<>()).add(c);
                    break;
                }
            }
        }
        return mapa;
    }

    public List<ObservacaoMes> extrairSerieHistoricaLinha(List<ContextoDreMes> historicoDre, int numeroLinha) {
        List<ObservacaoMes> list = new ArrayList<>();
        for (ContextoDreMes dm : historicoDre) {
            if (!dm.competenciaEncerrada() || !dm.possuiHistoricoOperacional() || dm.valoresPorLinha() == null) {
                continue;
            }
            BigDecimal val = dm.valoresPorLinha().get(numeroLinha);
            if (val != null) {
                list.add(new ObservacaoMes(dm.competencia(), val));
            }
        }
        return list;
    }

    public List<ObservacaoMes> extrairSerieHistoricaConta(List<ContextoDreMes> historicoDre, PlanoContasGerencial conta) {
        List<ObservacaoMes> list = new ArrayList<>();
        for (ContextoDreMes dm : historicoDre) {
            if (!dm.competenciaEncerrada() || !dm.possuiHistoricoOperacional() || dm.valoresPorLinha() == null) {
                continue;
            }
            BigDecimal val = valorContaNoMes(dm, conta);
            list.add(new ObservacaoMes(dm.competencia(), val != null ? val : ZERO));
        }
        return list;
    }

    public BigDecimal valorContaNoMes(ContextoDreMes dm, PlanoContasGerencial conta) {
        if (dm.valoresPorPlanoContaId() != null && dm.valoresPorPlanoContaId().containsKey(conta.getIdPlanoConta())) {
            return dm.valoresPorPlanoContaId().get(conta.getIdPlanoConta());
        }
        if (conta.getCodigo() != null && dm.valoresPorCodigoConta() != null
                && dm.valoresPorCodigoConta().containsKey(conta.getCodigo())) {
            return dm.valoresPorCodigoConta().get(conta.getCodigo());
        }
        return null;
    }

    public Map<YearMonth, BigDecimal> extrairMapaOrcamentoLinha(
            Optional<ContextoOrcamentoAprovado> orc,
            List<YearMonth> horizonte,
            int numeroLinha) {
        Map<YearMonth, BigDecimal> map = new LinkedHashMap<>();
        if (orc.isEmpty()) {
            return map;
        }
        for (YearMonth ym : horizonte) {
            Map<Integer, BigDecimal> porLinha = orc.get().porMesLinha().get(ym);
            if (porLinha != null) {
                map.put(ym, porLinha.get(numeroLinha));
            }
        }
        return map;
    }

    public Map<YearMonth, BigDecimal> extrairMapaOrcamentoConta(
            Optional<ContextoOrcamentoAprovado> orc,
            List<YearMonth> horizonte,
            PlanoContasGerencial conta) {
        Map<YearMonth, BigDecimal> map = new LinkedHashMap<>();
        if (orc.isEmpty()) {
            return map;
        }
        for (YearMonth ym : horizonte) {
            if (!orc.get().porMesLinha().containsKey(ym)) {
                continue;
            }
            BigDecimal v = orc.get().porMesPlanoContaId().getOrDefault(ym, Map.of()).get(conta.getIdPlanoConta());
            if (v == null && conta.getCodigo() != null) {
                v = orc.get().porMesCodigoConta().getOrDefault(ym, Map.of()).get(conta.getCodigo());
            }
            map.put(ym, v != null ? scale2(v) : ZERO);
        }
        return map;
    }

    public ForecastRegraLinhaInputDTO construirRegraDerivada(
            MetodoForecast metodo,
            ForecastRegraLinhaInputDTO modelo) {
        if (modelo == null) {
            return new ForecastRegraLinhaInputDTO(
                    null, null, null, metodo, null, null, null, Boolean.TRUE, null, null, null);
        }
        return new ForecastRegraLinhaInputDTO(
                null,
                null,
                modelo.centroCustoId(),
                metodo,
                modelo.janelaMediaMovel(),
                modelo.taxaCrescimentoPct(),
                modelo.modoCrescimento(),
                modelo.estabilizarTendencia(),
                null,
                null,
                modelo.justificativa());
    }

    public ForecastPremissasCenarioInputDTO normalizarPremissas(ForecastPremissasCenarioInputDTO p) {
        if (p == null) {
            return new ForecastPremissasCenarioInputDTO(
                    null, null, null, null, null, null, null, null, null,
                    null, null, null, null, null, null, null);
        }
        return p;
    }

    public BigDecimal aplicarCenarioNaLinha(
            int numeroLinha,
            BigDecimal valorBase,
            TipoCenarioForecast cenario,
            ForecastPremissasCenarioInputDTO premissas) {
        if (valorBase == null) {
            return null;
        }
        if (cenario == TipoCenarioForecast.REALISTA) {
            return scale2(valorBase);
        }
        BigDecimal fator = BigDecimal.ONE;
        if (cenario == TipoCenarioForecast.OTIMISTA) {
            if (LINHAS_RECEITA.contains(numeroLinha)) {
                fator = new BigDecimal("1.10");
            } else if (numeroLinha == 6) {
                fator = new BigDecimal("0.98");
            } else if (numeroLinha >= 8 && numeroLinha <= 11) {
                fator = new BigDecimal("0.95");
            }
        } else if (cenario == TipoCenarioForecast.PESSIMISTA) {
            if (LINHAS_RECEITA.contains(numeroLinha)) {
                fator = new BigDecimal("0.85");
            } else if (numeroLinha == 2) {
                fator = new BigDecimal("1.20");
            } else if (numeroLinha == 6) {
                fator = new BigDecimal("1.05");
            } else if (numeroLinha >= 8 && numeroLinha <= 11) {
                fator = new BigDecimal("1.10");
            }
        } else if (cenario == TipoCenarioForecast.PERSONALIZADO) {
            if (LINHAS_RECEITA.contains(numeroLinha)) {
                BigDecimal recPct = nonNullZero(premissas.variacaoReceitaPct())
                        .add(nonNullZero(premissas.variacaoPrecoPct()));
                fator = BigDecimal.ONE.add(recPct.divide(CEM, MC));
            } else if (numeroLinha == 6) {
                BigDecimal cmvPct = nonNullZero(premissas.variacaoCmvPct())
                        .add(nonNullZero(premissas.inflacaoReajustePct()));
                fator = BigDecimal.ONE.add(cmvPct.divide(CEM, MC));
            } else if (numeroLinha == 11) {
                BigDecimal pesPct = premissas.variacaoDespesaPessoalPct() != null
                        ? premissas.variacaoDespesaPessoalPct()
                        : nonNullZero(premissas.variacaoDespesasPct());
                fator = BigDecimal.ONE.add(pesPct.add(nonNullZero(premissas.inflacaoReajustePct())).divide(CEM, MC));
            } else if (numeroLinha >= 8 && numeroLinha <= 10) {
                BigDecimal despPct = nonNullZero(premissas.variacaoDespesasPct())
                        .add(nonNullZero(premissas.inflacaoReajustePct()));
                fator = BigDecimal.ONE.add(despPct.divide(CEM, MC));
            }
        }
        BigDecimal resultado = scale2(valorBase.multiply(fator, MC));
        if (!LINHAS_SINALIZADAS.contains(numeroLinha) && resultado.compareTo(BigDecimal.ZERO) < 0) {
            resultado = ZERO;
        }
        if (resultado.abs().compareTo(LIMITE_DECIMAL_15_2) > 0) {
            throw new IllegalArgumentException(
                    "Premissas geraram valor projetado acima da capacidade numerica permitida.");
        }
        return resultado;
    }

    public void preencherSubtotaisDre(
            List<YearMonth> meses,
            Map<Integer, Map<YearMonth, BigDecimal>> porLinhaMes) {
        for (int num : LINHAS_DERIVADAS) {
            porLinhaMes.putIfAbsent(num, new LinkedHashMap<>());
        }
        for (YearMonth ym : meses) {
            Map<Integer, BigDecimal> mesMap = new LinkedHashMap<>();
            for (int num = 1; num <= 17; num++) {
                mesMap.put(num, porLinhaMes.getOrDefault(num, Map.of()).get(ym));
            }
            derivarSubtotaisDoMes(mesMap);
            for (int num : LINHAS_DERIVADAS) {
                porLinhaMes.get(num).put(ym, mesMap.get(num));
            }
        }
    }

    public void derivarSubtotaisDoMes(Map<Integer, BigDecimal> m) {
        BigDecimal l1 = m.get(1);
        BigDecimal l2 = m.get(2);
        BigDecimal l3 = m.get(3);
        BigDecimal l4 = m.get(4);
        BigDecimal l5 = (l1 != null && l2 != null && l3 != null && l4 != null)
                ? scale2(l1.subtract(l2).subtract(l3).subtract(l4))
                : null;
        m.put(5, l5);

        BigDecimal l6 = m.get(6);
        BigDecimal l7 = (l5 != null && l6 != null) ? scale2(l5.subtract(l6)) : null;
        m.put(7, l7);

        BigDecimal l8 = m.get(8);
        BigDecimal l9 = m.get(9);
        BigDecimal l10 = m.get(10);
        BigDecimal l11 = m.get(11);
        BigDecimal l12 = m.get(12);
        BigDecimal l13 = (l7 != null && l8 != null && l9 != null && l10 != null && l11 != null && l12 != null)
                ? scale2(l7.subtract(l8.add(l9).add(l10).add(l11)).add(l12))
                : null;
        m.put(13, l13);

        BigDecimal l14 = m.get(14);
        BigDecimal l15 = (l13 != null && l14 != null) ? scale2(l13.add(l14)) : null;
        m.put(15, l15);

        BigDecimal l16 = m.get(16);
        BigDecimal l17 = (l15 != null && l16 != null) ? scale2(l15.subtract(l16)) : null;
        m.put(17, l17);
    }

    public void derivarSubtotaisMapaLinha(Map<Integer, BigDecimal> m) {
        derivarSubtotaisDoMes(m);
    }

    public void preencherOrcadoRealizadoSubtotais(
            List<YearMonth> meses,
            Optional<ContextoOrcamentoAprovado> orcamento,
            Map<Integer, Map<YearMonth, BigDecimal>> orcMap,
            List<ContextoDreMes> historicoDre,
            Map<Integer, Map<YearMonth, BigDecimal>> realMap) {
        for (int num : LINHAS_DERIVADAS) {
            orcMap.putIfAbsent(num, new LinkedHashMap<>());
            realMap.putIfAbsent(num, new LinkedHashMap<>());
        }
        Map<YearMonth, ContextoDreMes> dreByYm = new LinkedHashMap<>();
        if (historicoDre != null) {
            for (ContextoDreMes dm : historicoDre) {
                dreByYm.put(dm.competencia(), dm);
            }
        }
        for (YearMonth ym : meses) {
            if (orcamento.isPresent()) {
                Map<Integer, BigDecimal> om = orcamento.get().porMesLinha().get(ym);
                for (int num : LINHAS_DERIVADAS) {
                    orcMap.get(num).put(ym, om != null ? om.get(num) : null);
                }
            } else {
                for (int num : LINHAS_DERIVADAS) {
                    orcMap.get(num).put(ym, null);
                }
            }
            ContextoDreMes dm = dreByYm.get(ym);
            for (int num : LINHAS_DERIVADAS) {
                realMap.get(num).put(ym, (dm != null && dm.valoresPorLinha() != null)
                        ? dm.valoresPorLinha().get(num)
                        : null);
            }
        }
    }

    public Map<Integer, Map<YearMonth, BigDecimal>> selecionarMatrizCenario(
            TipoCenarioForecast cenario,
            Map<Integer, Map<YearMonth, BigDecimal>> real,
            Map<Integer, Map<YearMonth, BigDecimal>> otim,
            Map<Integer, Map<YearMonth, BigDecimal>> pess,
            Map<Integer, Map<YearMonth, BigDecimal>> pers) {
        return switch (cenario) {
            case OTIMISTA -> otim;
            case PESSIMISTA -> pess;
            case PERSONALIZADO -> pers;
            default -> real;
        };
    }

    public List<ForecastDreLinhaDTO> montarDreLinhasDto(
            List<DefinicaoLinhaDre> estrutura17Linhas,
            List<YearMonth> meses,
            TipoCenarioForecast cenarioAtivo,
            MetodoForecast metodoPrincipal,
            int mesesHistEfetivos,
            Map<Integer, ResultadoSerieProjetada> resultadosBase,
            Map<Integer, Map<YearMonth, BigDecimal>> realMap,
            Map<Integer, Map<YearMonth, BigDecimal>> otimMap,
            Map<Integer, Map<YearMonth, BigDecimal>> pessMap,
            Map<Integer, Map<YearMonth, BigDecimal>> persMap,
            Map<Integer, Map<YearMonth, BigDecimal>> orcMap,
            Map<Integer, Map<YearMonth, BigDecimal>> realizedRefMap,
            Map<Integer, List<ForecastContaProjetadaDTO>> contasDtoPorLinha,
            Set<String> limitacoes) {

        Map<Integer, Map<YearMonth, BigDecimal>> ativa = selecionarMatrizCenario(
                cenarioAtivo, realMap, otimMap, pessMap, persMap);
        BigDecimal baseVertical = somarNullable(ativa.get(5).values());

        List<ForecastDreLinhaDTO> dtos = new ArrayList<>(17);
        for (DefinicaoLinhaDre def : estrutura17Linhas) {
            int num = def.numero();
            boolean derivada = LINHAS_DERIVADAS.contains(num);
            ResultadoSerieProjetada resBase = resultadosBase.get(num);

            List<ForecastCelulaMensalDTO> celulas = new ArrayList<>(meses.size());
            boolean temNull = false;
            for (int i = 0; i < meses.size(); i++) {
                YearMonth ym = meses.get(i);
                BigDecimal vReal = realMap.get(num).get(ym);
                BigDecimal vOtim = otimMap.get(num).get(ym);
                BigDecimal vPess = pessMap.get(num).get(ym);
                BigDecimal vPers = persMap.get(num).get(ym);
                BigDecimal vOrc = orcMap.get(num).get(ym);
                BigDecimal vRealRef = realizedRefMap.get(num).get(ym);
                if (vReal == null) {
                    temNull = true;
                }
                PontoSerieProjetada ponto = resBase != null ? resBase.pontos().get(i) : null;
                celulas.add(new ForecastCelulaMensalDTO(
                        ym.toString(),
                        ym.format(MES_ROTULO),
                        vReal,
                        vOtim,
                        vPess,
                        vPers,
                        vOrc,
                        vRealRef,
                        ponto != null ? ponto.confiabilidade()
                                : (vReal == null ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                                        : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO),
                        ponto != null ? ponto.metodoAplicado() : metodoPrincipal,
                        ponto != null ? ponto.explicacao()
                                : "Subtotal calculado exclusivamente por equacao contabil da DRE."));
            }

            BigDecimal totReal = somarNullable(realMap.get(num).values());
            BigDecimal totOtim = somarNullable(otimMap.get(num).values());
            BigDecimal totPess = somarNullable(pessMap.get(num).values());
            BigDecimal totPers = somarNullable(persMap.get(num).values());
            BigDecimal totOrc = somarNullable(orcMap.get(num).values());
            BigDecimal totAtiva = somarNullable(ativa.get(num).values());

            BigDecimal avPct = (totAtiva != null && baseVertical != null && baseVertical.compareTo(BigDecimal.ZERO) > 0)
                    ? scale2(totAtiva.multiply(CEM, MC).divide(baseVertical, MC))
                    : null;

            StatusConfiabilidadeIndicador confLinha = resBase != null
                    ? resBase.confiabilidade()
                    : (temNull ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                            : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO);
            if (derivada && temNull) {
                limitacoes.add("Subtotal " + def.titulo() + " nao totalizado em parte do horizonte por dados insuficientes em linha contribuinte.");
            }

            dtos.add(new ForecastDreLinhaDTO(
                    num,
                    def.codigo(),
                    def.titulo(),
                    def.tipoLinha(),
                    def.sinal(),
                    resBase != null ? resBase.metodoSolicitado() : metodoPrincipal,
                    resBase != null ? resBase.metodoAplicado() : metodoPrincipal,
                    confLinha,
                    resBase != null ? resBase.baseHistoricaMeses() : mesesHistEfetivos,
                    totReal,
                    totOtim,
                    totPess,
                    totPers,
                    totOrc,
                    avPct,
                    derivada ? "Derivacao matematica obrigatoria das linhas-base da DRE (sem regressao direta)."
                            : (resBase != null && !resBase.pontos().isEmpty() ? resBase.pontos().get(0).explicacao() : ""),
                    celulas,
                    contasDtoPorLinha.getOrDefault(num, List.of())));
        }
        return dtos;
    }

    public void verificarCoerenciaMargem(
            List<ContextoDreMes> historicoDre,
            List<ForecastDreLinhaDTO> linhasDto,
            Set<String> limitacoes) {
        List<ObservacaoMes> recHist = extrairSerieHistoricaLinha(historicoDre, 1);
        if (recHist.isEmpty()) {
            return;
        }
        BigDecimal mediaRec = recHist.stream().map(ObservacaoMes::valor).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(recHist.size()), MC);
        ForecastDreLinhaDTO l1 = localizarLinha(linhasDto, 1);
        ForecastDreLinhaDTO l4 = localizarLinha(linhasDto, 4);
        ForecastDreLinhaDTO l6 = localizarLinha(linhasDto, 6);
        if (l1.totalRealista() != null && !l1.meses().isEmpty() && mediaRec.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal mediaProjRec = l1.totalRealista().divide(BigDecimal.valueOf(l1.meses().size()), MC);
            BigDecimal varPct = mediaProjRec.subtract(mediaRec).abs().divide(mediaRec, MC);
            boolean estaticoTributo = l4.metodoAplicado() == MetodoForecast.MEDIA_HISTORICA
                    || l4.metodoAplicado() == MetodoForecast.MEDIA_MOVEL;
            boolean estaticoCmv = l6.metodoAplicado() == MetodoForecast.MEDIA_HISTORICA
                    || l6.metodoAplicado() == MetodoForecast.MEDIA_MOVEL;
            if (varPct.compareTo(new BigDecimal("0.10")) > 0 && (estaticoTributo || estaticoCmv)) {
                limitacoes.add("Receita bruta variou mais de 10% frente a media historica enquanto CMV/Tributos usam media estatica; avalie parametrizacao proporcional.");
            }
        }
    }

    public void gerarAlertasDreERentabilidade(
            List<ForecastDreLinhaDTO> linhasDto,
            BigDecimal margemLiqPct,
            DTO.ParametroInteligenciaAdministrativaDTO parametros,
            Optional<ContextoOrcamentoAprovado> orcamento,
            TipoCenarioForecast cenario,
            Map<Integer, Map<YearMonth, BigDecimal>> matrizAtiva,
            Map<Integer, Map<YearMonth, BigDecimal>> orcMap,
            List<ForecastAlertaRiscoDTO> alertas) {
        BigDecimal minMargem = parametros != null ? parametros.margemLiquidaMinimaPercentual() : null;
        if (margemLiqPct != null && minMargem != null && margemLiqPct.compareTo(minMargem) < 0) {
            alertas.add(new ForecastAlertaRiscoDTO(
                    "MARGEM_ABAIXO_PARAMETRO",
                    "ALTA",
                    "RENTABILIDADE",
                    "Margem liquida projetada abaixo do minimo configurado",
                    "Margem projetada (" + scale2(margemLiqPct) + "%) inferior ao piso administrativo de " + scale2(minMargem) + "%.",
                    null,
                    "Revisar markup, despesas fixas ou estrutura de CMV no planejamento."));
        }
        ForecastDreLinhaDTO lucroDto = localizarLinha(linhasDto, 17);
        BigDecimal lucroSel = selecaoTotalLinha(lucroDto, cenario);
        if (lucroSel != null && lucroSel.compareTo(BigDecimal.ZERO) < 0) {
            alertas.add(new ForecastAlertaRiscoDTO(
                    "PREJUIZO_GERENCIAL_PROJETADO",
                    "CRITICA",
                    "RESULTADO",
                    "Resultado liquido gerencial acumulado negativo",
                    "O cenario " + cenario.name() + " aponta prejuizo gerencial de " + lucroSel + " no horizonte.",
                    null,
                    "Atuar imediatamente em reducao de despesas operacionais, volume comercial ou precificacao."));
        }
        if (orcamento.isPresent()) {
            BigDecimal recFc = somarNullable(matrizAtiva.get(5).values());
            BigDecimal recOrc = somarNullable(orcMap.get(5).values());
            if (recFc != null && recOrc != null && recFc.compareTo(recOrc) < 0) {
                alertas.add(new ForecastAlertaRiscoDTO(
                        "RISCO_RECEITA_ABAIXO_ORCAMENTO",
                        "MEDIA",
                        "ORCAMENTO",
                        "Receita liquida projetada abaixo do orcamento aprovado",
                        "Forecast de receita liquida (" + recFc + ") esta " + scale2(recOrc.subtract(recFc)) + " abaixo do orcamento (" + recOrc + ").",
                        null,
                        "Acionar plano comercial corretivo para recomposicao da receita."));
            }
        }
    }

    public List<ForecastDimensaoProjetadaDTO> construirResumoCategorias(
            List<ForecastDreLinhaDTO> dreLinhasDto,
            TipoCenarioForecast cenario) {
        List<ForecastDimensaoProjetadaDTO> lista = new ArrayList<>();
        for (ForecastDreLinhaDTO l : dreLinhasDto) {
            if (LINHAS_DERIVADAS.contains(l.numeroLinha())) {
                continue;
            }
            BigDecimal ativo = selecaoTotalLinha(l, cenario);
            BigDecimal desvio = (ativo != null && l.totalOrcadoRef() != null)
                    ? scale2(ativo.subtract(l.totalOrcadoRef()))
                    : null;
            lista.add(new ForecastDimensaoProjetadaDTO(
                    (long) l.numeroLinha(),
                    l.codigoLinha(),
                    l.titulo(),
                    l.tipoLinha(),
                    l.totalRealista(),
                    l.totalOtimista(),
                    l.totalPessimista(),
                    l.totalOrcadoRef(),
                    desvio,
                    l.confiabilidade()));
        }
        return lista;
    }

    public StatusConfiabilidadeIndicador resolverConfiabilidadeGeral(
            List<ForecastDreLinhaDTO> linhas,
            StatusConfiabilidadeIndicador stCaixa,
            StatusConfiabilidadeIndicador stNcg) {
        boolean algumInsuf = linhas.stream().anyMatch(l -> l.confiabilidade() == StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES)
                || stCaixa == StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                || stNcg == StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        if (algumInsuf) {
            return StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        }
        if (stNcg == StatusConfiabilidadeIndicador.DADOS_DESATUALIZADOS) {
            return StatusConfiabilidadeIndicador.DADOS_DESATUALIZADOS;
        }
        return StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
    }
}
