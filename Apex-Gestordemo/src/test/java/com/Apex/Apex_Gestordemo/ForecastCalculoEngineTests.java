package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;

import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.CapitalGiroPainelDTO;
import DTO.ForecastAcuraciaLinhaDTO;
import DTO.ForecastDreLinhaDTO;
import DTO.ForecastFluxoCaixaMensalDTO;
import DTO.ForecastNcgMensalDTO;
import DTO.ForecastPremissasCenarioInputDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastRegraLinhaInputDTO;
import DTO.PrazosCiclosPainelDTO;
import Model.MetodoForecast;
import Model.ModoCrescimentoForecast;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.EstrategiaContextoFinanceiroService.ContextoCapitalGiroECiclos;
import Service.EstrategiaContextoFinanceiroService.ContextoDreMes;
import Service.EstrategiaContextoFinanceiroService.ContextoFluxoCaixaEstendido;
import Service.ForecastCalculoEngine;
import Service.ForecastCalculoEngine.ObservacaoMes;
import Service.ForecastCalculoEngine.ResultadoSerieProjetada;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ForecastCalculoEngineTests {

    private final ForecastCalculoEngine engine = new ForecastCalculoEngine();

    @Test
    void ausenciaDeHistoricoNaoViraZeroEMediaMovelRespeitaRebaixamento() {
        List<YearMonth> horizonte = List.of(YearMonth.of(2026, 7), YearMonth.of(2026, 8));

        ForecastRegraLinhaInputDTO regraHist = new ForecastRegraLinhaInputDTO(
                1, null, null, MetodoForecast.MEDIA_HISTORICA, null, null, null, null, null, null, null);
        ResultadoSerieProjetada semDados = engine.projetarSerie(
                List.of(), horizonte, regraHist, Map.of(), null, false, false);
        assertThat(semDados.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES);
        assertThat(semDados.pontos()).allSatisfy(p -> assertThat(p.valor()).isNull());

        List<ObservacaoMes> doisMeses = List.of(
                new ObservacaoMes(YearMonth.of(2026, 5), new BigDecimal("1000.00")),
                new ObservacaoMes(YearMonth.of(2026, 6), new BigDecimal("2000.00")));
        ForecastRegraLinhaInputDTO regraMm3 = new ForecastRegraLinhaInputDTO(
                1, null, null, MetodoForecast.MEDIA_MOVEL, 3, null, null, null, null, null, null);

        ResultadoSerieProjetada mmEstrita = engine.projetarSerie(
                doisMeses, horizonte, regraMm3, Map.of(), null, false, false);
        assertThat(mmEstrita.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES);
        assertThat(mmEstrita.pontos().get(0).valor()).isNull();

        ResultadoSerieProjetada mmRebaixada = engine.projetarSerie(
                doisMeses, horizonte, regraMm3, Map.of(), null, false, true);
        assertThat(mmRebaixada.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES);
        assertThat(mmRebaixada.metodoSolicitado()).isEqualTo(MetodoForecast.MEDIA_MOVEL);
        assertThat(mmRebaixada.metodoAplicado()).isEqualTo(MetodoForecast.MEDIA_HISTORICA);
        assertThat(mmRebaixada.pontos().get(0).valor()).isEqualByComparingTo("1500.00");
    }

    @Test
    void tendenciaLinearBloqueiaMenosDe3MesesEAplicaGuardaNegativosNoOls() {
        List<YearMonth> horizonte = List.of(YearMonth.of(2026, 7), YearMonth.of(2026, 8));
        ForecastRegraLinhaInputDTO regraOls = new ForecastRegraLinhaInputDTO(
                1, null, null, MetodoForecast.TENDENCIA_LINEAR, null, null, null, false, null, null, null);

        ResultadoSerieProjetada bloqueado = engine.projetarSerie(
                List.of(
                        new ObservacaoMes(YearMonth.of(2026, 5), new BigDecimal("500.00")),
                        new ObservacaoMes(YearMonth.of(2026, 6), new BigDecimal("700.00"))),
                horizonte, regraOls, Map.of(), null, false, false);
        assertThat(bloqueado.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES);
        assertThat(bloqueado.pontos().get(0).valor()).isNull();

        // Queda acentuada que empurraria linha positiva abaixo de zero
        ResultadoSerieProjetada queda = engine.projetarSerie(
                List.of(
                        new ObservacaoMes(YearMonth.of(2026, 4), new BigDecimal("300.00")),
                        new ObservacaoMes(YearMonth.of(2026, 5), new BigDecimal("200.00")),
                        new ObservacaoMes(YearMonth.of(2026, 6), new BigDecimal("50.00"))),
                horizonte, regraOls, Map.of(), null, false, false);
        assertThat(queda.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO);
        assertThat(queda.pontos().get(1).valor()).isEqualByComparingTo("0.00");
    }

    @Test
    void sazonalidadeBloqueiaMenosDe12MesesEExtraiIndicesQuandoCicloCompleto() {
        List<YearMonth> horizonte = List.of(YearMonth.of(2027, 1), YearMonth.of(2027, 12));
        ForecastRegraLinhaInputDTO regraSaz = new ForecastRegraLinhaInputDTO(
                1, null, null, MetodoForecast.SAZONALIDADE, null, null, null, null, null, null, null);

        List<ObservacaoMes> onzeMeses = new ArrayList<>();
        for (int m = 1; m <= 11; m++) {
            onzeMeses.add(new ObservacaoMes(YearMonth.of(2026, m), new BigDecimal("1000.00")));
        }
        ResultadoSerieProjetada bloqueada = engine.projetarSerie(
                onzeMeses, horizonte, regraSaz, Map.of(), null, false, false);
        assertThat(bloqueada.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES);
        assertThat(bloqueada.pontos().get(0).valor()).isNull();

        List<ObservacaoMes> dozeMeses = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            BigDecimal v = (m == 12) ? new BigDecimal("2300.00") : new BigDecimal("1000.00");
            dozeMeses.add(new ObservacaoMes(YearMonth.of(2026, m), v));
        }
        ResultadoSerieProjetada sazValida = engine.projetarSerie(
                dozeMeses, horizonte, regraSaz, Map.of(), null, false, false);
        assertThat(sazValida.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO);
        // Dezembro deve permanecer proporcionalmente 2.3x maior que janeiro
        assertThat(sazValida.pontos().get(1)).satisfies(dez ->
                assertThat(dez.valor()).isGreaterThan(sazValida.pontos().get(0).valor().multiply(new BigDecimal("2"))));
    }

    @Test
    void crescimentoParametrizadoOrcamentoAprovadoEAjusteManual() {
        List<YearMonth> horizonte = List.of(YearMonth.of(2026, 7), YearMonth.of(2026, 8));
        ForecastRegraLinhaInputDTO regraCresc = new ForecastRegraLinhaInputDTO(
                1, null, null, MetodoForecast.CRESCIMENTO_PARAMETRIZADO, null,
                new BigDecimal("10.00"), ModoCrescimentoForecast.MENSAL, null, null, null, null);
        ResultadoSerieProjetada cresc = engine.projetarSerie(
                List.of(new ObservacaoMes(YearMonth.of(2026, 6), new BigDecimal("1000.00"))),
                horizonte, regraCresc, Map.of(), null, false, false);
        assertThat(cresc.pontos().get(0).valor()).isEqualByComparingTo("1100.00");
        assertThat(cresc.pontos().get(1).valor()).isEqualByComparingTo("1210.00");

        ForecastRegraLinhaInputDTO regraOrc = new ForecastRegraLinhaInputDTO(
                1, null, null, MetodoForecast.ORCAMENTO_APROVADO, null, null, null, null, null, null, null);
        ResultadoSerieProjetada orcRes = engine.projetarSerie(
                List.of(),
                horizonte,
                regraOrc,
                Map.of(YearMonth.of(2026, 7), new BigDecimal("5000.00")),
                null, false, false);
        assertThat(orcRes.pontos().get(0).valor()).isEqualByComparingTo("5000.00");
        assertThat(orcRes.pontos().get(1).valor()).isNull();
        assertThat(orcRes.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES);

        ForecastRegraLinhaInputDTO regraManual = new ForecastRegraLinhaInputDTO(
                8, null, null, MetodoForecast.AJUSTE_MANUAL, null, null, null, null, null,
                Map.of("2026-07", new BigDecimal("1200.00")), "Campanha de julho");
        ResultadoSerieProjetada manRes = engine.projetarSerie(
                List.of(), horizonte, regraManual, Map.of(), null, false, false);
        assertThat(manRes.pontos().get(0).valor()).isEqualByComparingTo("1200.00");
        assertThat(manRes.pontos().get(1).valor()).isNull();
        assertThat(manRes.confiabilidade()).isEqualTo(StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES);
    }

    @Test
    void coerenciaContabilDre17LinhasESeparacaoCompetenciaVsCaixaViaPmr() {
        List<DefinicaoLinhaDre> estrutura = estruturar17LinhasTeste();
        YearMonth ymIni = YearMonth.of(2026, 7);

        List<ContextoDreMes> historico = new ArrayList<>();
        for (int i = 3; i >= 1; i--) {
            YearMonth ym = ymIni.minusMonths(i);
            Map<Integer, BigDecimal> vals = new LinkedHashMap<>();
            vals.put(1, new BigDecimal("10000.00"));
            vals.put(2, new BigDecimal("200.00"));
            vals.put(3, new BigDecimal("300.00"));
            vals.put(4, new BigDecimal("500.00"));
            vals.put(5, new BigDecimal("9000.00"));
            vals.put(6, new BigDecimal("4000.00"));
            vals.put(7, new BigDecimal("5000.00"));
            vals.put(8, new BigDecimal("500.00"));
            vals.put(9, new BigDecimal("1000.00"));
            vals.put(10, new BigDecimal("300.00"));
            vals.put(11, new BigDecimal("1200.00"));
            vals.put(12, new BigDecimal("100.00"));
            vals.put(13, new BigDecimal("2100.00"));
            vals.put(14, new BigDecimal("-100.00"));
            vals.put(15, new BigDecimal("2000.00"));
            vals.put(16, new BigDecimal("200.00"));
            vals.put(17, new BigDecimal("1800.00"));
            historico.add(new ContextoDreMes(ym, true, true, vals, Map.of(), Map.of(), 0L, List.of()));
        }

        CapitalGiroPainelDTO cg = new CapitalGiroPainelDTO(
                new BigDecimal("5000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("6000.00"),
                BigDecimal.ZERO,
                new BigDecimal("16000.00"),
                new BigDecimal("21000.00"),
                new BigDecimal("4000.00"),
                BigDecimal.ZERO,
                new BigDecimal("4000.00"),
                new BigDecimal("12000.00"),
                new BigDecimal("16000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("12000.00"),
                new BigDecimal("-7000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("20.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                true, "EQUILIBRADO",
                StatusConfiabilidadeIndicador.CALCULADO, StatusConfiabilidadeIndicador.CALCULADO,
                "", List.<String>of());

        // PMR=45d -> 0% da nova receita entra no caixa do proprio mes m, 50% em m+1, 50% em m+2
        PrazosCiclosPainelDTO prazos = new PrazosCiclosPainelDTO(
                30,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("30.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("45.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("15.00"),
                new BigDecimal("75.00"), new BigDecimal("60.00"),
                true, new BigDecimal("60.00"),
                StatusConfiabilidadeIndicador.CALCULADO, StatusConfiabilidadeIndicador.CALCULADO,
                StatusConfiabilidadeIndicador.CALCULADO, StatusConfiabilidadeIndicador.CALCULADO,
                "ESTAVEL", "", List.<DTO.PrazosCiclosEvolucaoPontoDTO>of());

        BalancoPatrimonialGerencialResponseDTO balanco = new BalancoPatrimonialGerencialResponseDTO(
                1L, 1L, 1L, "2026-06", LocalDate.of(2026, 6, 30),
                new BigDecimal("5000.00"), new BigDecimal("10000.00"), new BigDecimal("6000.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("21000.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("21000.00"),
                new BigDecimal("4000.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("12000.00"),
                new BigDecimal("16000.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("16000.00"), new BigDecimal("5000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("5000.00"), new BigDecimal("21000.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                true, true, true, null, "fin", LocalDateTime.now());

        ContextoFluxoCaixaEstendido fluxoCtx = new ContextoFluxoCaixaEstendido(
                new BigDecimal("5000.00"), List.of(), Map.of(), Map.of(), BigDecimal.ZERO,
                Map.of(), BigDecimal.ZERO, Map.of(), BigDecimal.ZERO, Map.of(),
                Map.of(), Map.of(), Map.of());

        ForecastProjecaoCalculadaDTO proj = engine.calcularProjecaoCompleta(
                estrutura,
                2026,
                ymIni,
                ymIni.minusMonths(1),
                3,
                3,
                TipoCenarioForecast.REALISTA,
                MetodoForecast.MEDIA_HISTORICA,
                false,
                null,
                List.of(),
                historico,
                Optional.empty(),
                new ContextoCapitalGiroECiclos(cg, prazos, balanco, null, true),
                fluxoCtx,
                List.of());

        assertThat(proj.dreProjetada17Linhas()).hasSize(17);
        ForecastDreLinhaDTO l5 = proj.dreProjetada17Linhas().get(4);
        ForecastDreLinhaDTO l7 = proj.dreProjetada17Linhas().get(6);
        ForecastDreLinhaDTO l13 = proj.dreProjetada17Linhas().get(12);
        ForecastDreLinhaDTO l17 = proj.dreProjetada17Linhas().get(16);
        assertThat(l5.totalRealista()).isEqualByComparingTo("27000.00");
        assertThat(l7.totalRealista()).isEqualByComparingTo("15000.00");
        assertThat(l13.totalRealista()).isEqualByComparingTo("6300.00");
        assertThat(l17.totalRealista()).isEqualByComparingTo("5400.00");

        // Separacao competencia x caixa: no mes 1 (jul/26), vendas novas defasadas em 45d entram ZERO no caixa de julho
        ForecastFluxoCaixaMensalDTO mes1 = proj.fluxoCaixaMensal().get(0);
        ForecastFluxoCaixaMensalDTO mes2 = proj.fluxoCaixaMensal().get(1);
        assertThat(mes1.receitaCompetenciaRef()).isEqualByComparingTo("9000.00");
        assertThat(mes1.recebimentosProjetadosNovasVendas()).isEqualByComparingTo("0.00");
        assertThat(mes2.recebimentosProjetadosNovasVendas()).isGreaterThan(BigDecimal.ZERO);

        ForecastNcgMensalDTO ncg1 = proj.ncgMensal().get(0);
        assertThat(ncg1.ncgProjetada()).isNotNull();
        assertThat(ncg1.riscoCapitalGiro()).isIn("EFEITO_TESOURA", "PRESSAO_TESOURARIA");
    }

    @Test
    void acuraciaForecastVersusRealizadoExcluiRealizadoZeroDoMapeECalculaMaeEVies() {
        DefinicaoLinhaDre linha1 = estruturar17LinhasTeste().get(0);
        YearMonth corte = YearMonth.of(2026, 4);
        Map<YearMonth, BigDecimal> fc = Map.of(
                YearMonth.of(2026, 5), new BigDecimal("1100.00"),
                YearMonth.of(2026, 6), new BigDecimal("2000.00"),
                YearMonth.of(2026, 7), new BigDecimal("500.00"));
        Map<YearMonth, ContextoDreMes> real = Map.of(
                YearMonth.of(2026, 5), new ContextoDreMes(YearMonth.of(2026, 5), true, true,
                        Map.of(1, new BigDecimal("1000.00")), Map.of(), Map.of(), 0, List.of()),
                YearMonth.of(2026, 6), new ContextoDreMes(YearMonth.of(2026, 6), true, true,
                        Map.of(1, new BigDecimal("2000.00")), Map.of(), Map.of(), 0, List.of()),
                YearMonth.of(2026, 7), new ContextoDreMes(YearMonth.of(2026, 7), true, true,
                        Map.of(1, BigDecimal.ZERO), Map.of(), Map.of(), 0, List.of()));

        ForecastAcuraciaLinhaDTO acc = engine.calcularAcuraciaLinha(linha1, corte, fc, real);
        assertThat(acc.qtdCompetenciasAvaliadas()).isEqualTo(3);
        // Erros absolutos: |100| + |0| + |500| = 600 / 3 = 200.00
        assertThat(acc.mae()).isEqualByComparingTo("200.00");
        // Vies medio: (+100 + 0 + 500)/3 = +200.00 (SUPERESTIMADO)
        assertThat(acc.viesMedio()).isEqualByComparingTo("200.00");
        assertThat(acc.classificacaoVies()).isEqualTo("SUPERESTIMADO");
        // MAPE exclui julho (realizado zero): (10% + 0%) / 2 = 5.00%
        assertThat(acc.mapePercentual()).isEqualByComparingTo("5.00");
        assertThat(acc.limitacoes()).anyMatch(s -> s.contains("excluidas do MAPE"));
    }

    @Test
    void barreiraLookAheadDataBaseCorteEJanelaHistoricaIsolamMesesPosCorte() {
        List<DefinicaoLinhaDre> estrutura = estruturar17LinhasTeste();
        YearMonth corte = YearMonth.of(2026, 4);
        YearMonth inicioProj = YearMonth.of(2026, 5);
        List<ContextoDreMes> historico = new ArrayList<>();
        // Jan..Abr (<= corte) + Mai (pos-corte que nao pode vazar para o treino)
        Map<YearMonth, BigDecimal> receitas = Map.of(
                YearMonth.of(2026, 1), new BigDecimal("100.00"),
                YearMonth.of(2026, 2), new BigDecimal("200.00"),
                YearMonth.of(2026, 3), new BigDecimal("300.00"),
                YearMonth.of(2026, 4), new BigDecimal("400.00"),
                YearMonth.of(2026, 5), new BigDecimal("99999.00"));
        for (Map.Entry<YearMonth, BigDecimal> e : receitas.entrySet()) {
            Map<Integer, BigDecimal> vals = new LinkedHashMap<>();
            for (int l = 1; l <= 16; l++) {
                vals.put(l, l == 1 ? e.getValue() : BigDecimal.ZERO.setScale(2));
            }
            historico.add(new ContextoDreMes(e.getKey(), true, true, vals, Map.of(), Map.of(), 1L, List.of()));
        }
        ContextoFluxoCaixaEstendido fluxoCtx = new ContextoFluxoCaixaEstendido(
                new BigDecimal("1000.00"), List.of(), Map.of(), Map.of(), BigDecimal.ZERO,
                Map.of(), BigDecimal.ZERO, Map.of(), BigDecimal.ZERO, Map.of(),
                Map.of(), Map.of(), Map.of());

        // Janela historica = 2 meses: media deve usar exclusivamente mar/26 (300) e abr/26 (400) = 350.00
        ForecastProjecaoCalculadaDTO proj = engine.calcularProjecaoCompleta(
                estrutura,
                2026,
                inicioProj,
                corte,
                2,
                2,
                TipoCenarioForecast.REALISTA,
                MetodoForecast.MEDIA_HISTORICA,
                false,
                null,
                List.of(),
                historico,
                Optional.empty(),
                new ContextoCapitalGiroECiclos(null, null, null, null, false),
                fluxoCtx,
                List.of());

        assertThat(proj.dataBaseCorte()).isEqualTo("2026-04");
        assertThat(proj.mesesHistoricoEfetivos()).isEqualTo(4);
        ForecastDreLinhaDTO recBruta = proj.dreProjetada17Linhas().get(0);
        assertThat(recBruta.meses().get(0).valorRealista()).isEqualByComparingTo("350.00");
        assertThat(recBruta.meses().get(0).valorRealizadoRef()).isEqualByComparingTo("99999.00");
    }

    @Test
    void fornecedoresNcgNaoMisturaDespesasOperacionaisComPassivoFornecedoresESinalizaLacunasCaixa() {
        List<DefinicaoLinhaDre> estrutura = estruturar17LinhasTeste();
        YearMonth ymIni = YearMonth.of(2026, 7);
        YearMonth corte = YearMonth.of(2026, 6);
        List<ContextoDreMes> historico = new ArrayList<>();
        for (int m = 4; m <= 6; m++) {
            Map<Integer, BigDecimal> vals = new LinkedHashMap<>();
            vals.put(1, new BigDecimal("10000.00"));
            vals.put(2, BigDecimal.ZERO.setScale(2));
            vals.put(3, BigDecimal.ZERO.setScale(2));
            vals.put(4, BigDecimal.ZERO.setScale(2));
            vals.put(6, new BigDecimal("4000.00"));
            vals.put(8, BigDecimal.ZERO.setScale(2));
            vals.put(9, BigDecimal.ZERO.setScale(2));
            vals.put(10, BigDecimal.ZERO.setScale(2));
            vals.put(11, new BigDecimal("3000.00"));
            vals.put(12, BigDecimal.ZERO.setScale(2));
            vals.put(14, BigDecimal.ZERO.setScale(2));
            vals.put(16, BigDecimal.ZERO.setScale(2));
            historico.add(new ContextoDreMes(YearMonth.of(2026, m), true, true, vals, Map.of(), Map.of(), 1L, List.of()));
        }

        CapitalGiroPainelDTO cg = new CapitalGiroPainelDTO(
                new BigDecimal("10000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("4000.00"),
                BigDecimal.ZERO,
                new BigDecimal("14000.00"),
                new BigDecimal("24000.00"),
                new BigDecimal("4000.00"),
                BigDecimal.ZERO,
                new BigDecimal("4000.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("24000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("-10000.00"),
                new BigDecimal("10000.00"),
                BigDecimal.ZERO,
                new BigDecimal("20.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                true, "EQUILIBRADO",
                StatusConfiabilidadeIndicador.CALCULADO, StatusConfiabilidadeIndicador.CALCULADO,
                "", List.<String>of());
        PrazosCiclosPainelDTO prazos = new PrazosCiclosPainelDTO(
                30,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("30.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("30.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("30.00"),
                new BigDecimal("60.00"), new BigDecimal("30.00"),
                true, new BigDecimal("30.00"),
                StatusConfiabilidadeIndicador.CALCULADO, StatusConfiabilidadeIndicador.CALCULADO,
                StatusConfiabilidadeIndicador.CALCULADO, StatusConfiabilidadeIndicador.CALCULADO,
                "ESTAVEL", "", List.<DTO.PrazosCiclosEvolucaoPontoDTO>of());
        ContextoFluxoCaixaEstendido fluxoCtx = new ContextoFluxoCaixaEstendido(
                new BigDecimal("10000.00"), List.of(),
                Map.of(), Map.of(), BigDecimal.ZERO,
                Map.of(ymIni, new BigDecimal("4000.00")), // arg 6: pagarAbertos liquida fornSaldo (4000) em jul/26
                BigDecimal.ZERO,
                Map.of(ymIni, new BigDecimal("3000.00")), // arg 8: despesasAbertas de pessoal nao devem abater Fornecedores AP
                BigDecimal.ZERO,
                Map.of(), Map.of(), Map.of(), Map.of());

        ForecastProjecaoCalculadaDTO proj = engine.calcularProjecaoCompleta(
                estrutura,
                2026,
                ymIni,
                corte,
                2,
                3,
                TipoCenarioForecast.REALISTA,
                MetodoForecast.MEDIA_HISTORICA,
                false,
                null,
                List.of(),
                historico,
                Optional.empty(),
                new ContextoCapitalGiroECiclos(cg, prazos, null, null, true),
                fluxoCtx,
                List.of());

        // Julho tem 31 dias -> Estoque alvo = 4000 * 30 / 31 = 3870.97 -> compras = 4000 + (3870.97 - 4000) = 3870.97
        // fornMes = 4000.00 + 3870.97 - 4000.00 (AP fornecedores) = 3870.97 (nao distorcido pelas despesas de pessoal = 3000)
        assertThat(proj.ncgMensal().get(0).fornecedoresProjetado()).isEqualByComparingTo("3870.97");
        assertThat(proj.statusConfiabilidadeCaixa()).isEqualTo(StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO);
    }

    private List<DefinicaoLinhaDre> estruturar17LinhasTeste() {
        return List.of(
                new DefinicaoLinhaDre(1, "RECEITA_BRUTA_VENDAS", "1. Receita Bruta de Vendas", "RECEITA", "+", List.of(), ""),
                new DefinicaoLinhaDre(2, "DEVOLUCOES_CANCELAMENTOS", "2. (-) Devolucoes", "DEDUCAO", "-", List.of(), ""),
                new DefinicaoLinhaDre(3, "DESCONTOS_CONCEDIDOS", "3. (-) Descontos", "DEDUCAO", "-", List.of(), ""),
                new DefinicaoLinhaDre(4, "TRIBUTOS_SOBRE_VENDAS", "4. (-) Tributos sobre Vendas", "TRIBUTO", "-", List.of(), ""),
                new DefinicaoLinhaDre(5, "RECEITA_LIQUIDA", "5. (=) Receita Liquida", "SUBTOTAL", "=", List.of(), ""),
                new DefinicaoLinhaDre(6, "CMV", "6. (-) CMV", "CMV", "-", List.of(), ""),
                new DefinicaoLinhaDre(7, "LUCRO_BRUTO", "7. (=) Lucro Bruto", "SUBTOTAL", "=", List.of(), ""),
                new DefinicaoLinhaDre(8, "DESPESAS_COMERCIAIS", "8. (-) Despesas Comerciais", "DESPESA", "-", List.of(), ""),
                new DefinicaoLinhaDre(9, "DESPESAS_ADMINISTRATIVAS", "9. (-) Despesas Administrativas", "DESPESA", "-", List.of(), ""),
                new DefinicaoLinhaDre(10, "DESPESAS_OPERACIONAIS", "10. (-) Despesas Operacionais", "DESPESA", "-", List.of(), ""),
                new DefinicaoLinhaDre(11, "DESPESAS_PESSOAL", "11. (-) Despesas com Pessoal", "DESPESA", "-", List.of(), ""),
                new DefinicaoLinhaDre(12, "OUTRAS_RECEITAS_DESPESAS_OPERACIONAIS", "12. Outras Receitas/Despesas", "RESULTADO", "+/-", List.of(), ""),
                new DefinicaoLinhaDre(13, "RESULTADO_OPERACIONAL", "13. (=) Resultado Operacional", "SUBTOTAL", "=", List.of(), ""),
                new DefinicaoLinhaDre(14, "RESULTADO_FINANCEIRO_LIQUIDO", "14. Resultado Financeiro", "FINANCEIRO", "+/-", List.of(), ""),
                new DefinicaoLinhaDre(15, "RESULTADO_ANTES_TRIBUTOS", "15. (=) LAIR", "SUBTOTAL", "=", List.of(), ""),
                new DefinicaoLinhaDre(16, "TRIBUTOS_SOBRE_LUCRO", "16. (-) Tributos sobre Lucro", "TRIBUTO", "-", List.of(), ""),
                new DefinicaoLinhaDre(17, "RESULTADO_LIQUIDO_GERENCIAL", "17. (=) Lucro Liquido", "RESULTADO_FINAL", "=", List.of(), ""));
    }
}
