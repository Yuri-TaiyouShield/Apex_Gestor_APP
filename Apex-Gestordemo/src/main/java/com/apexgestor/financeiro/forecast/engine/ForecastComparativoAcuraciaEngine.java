package com.apexgestor.financeiro.forecast.engine;

import static com.apexgestor.financeiro.forecast.engine.ForecastEngineMath.*;

import DTO.ForecastAcuraciaCompetenciaDTO;
import DTO.ForecastAcuraciaLinhaDTO;
import DTO.ForecastAlertaRiscoDTO;
import DTO.ForecastCelulaMensalDTO;
import DTO.ForecastCenarioComparativoSerieDTO;
import DTO.ForecastCenarioResumoDTO;
import DTO.ForecastComparativoCenariosResponseDTO;
import DTO.ForecastComparativoExercicioLinhaDTO;
import DTO.ForecastComparativoExercicioResponseDTO;
import DTO.ForecastComparativoExercicioSerieDTO;
import DTO.ForecastDreLinhaDTO;
import DTO.ForecastFluxoCaixaMensalDTO;
import DTO.ForecastNcgMensalDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastRiscoExercicioDTO;
import DTO.ParametroInteligenciaAdministrativaDTO;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.EstrategiaContextoFinanceiroService.ContextoDreMes;
import Service.EstrategiaContextoFinanceiroService.ContextoOrcamentoAprovado;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * Calculos de comparativo multi-cenario, comparativo anual Orcado x Realizado x Encerramento
 * e metricas estatisticas de acuracia (MAE, MAPE, WMAPE, vies medio) do Forecast.
 */
@Component
public class ForecastComparativoAcuraciaEngine {

    private final ForecastDreMatrixAssembler dreMatrixAssembler;

    public ForecastComparativoAcuraciaEngine(ForecastDreMatrixAssembler dreMatrixAssembler) {
        this.dreMatrixAssembler = dreMatrixAssembler;
    }

    public ForecastComparativoCenariosResponseDTO construirComparativoCenarios(
            Long forecastId,
            Long versaoId,
            Function<TipoCenarioForecast, ForecastProjecaoCalculadaDTO> projetorPorCenario) {

        ForecastProjecaoCalculadaDTO pReal = projetorPorCenario.apply(TipoCenarioForecast.REALISTA);
        ForecastProjecaoCalculadaDTO pOtim = projetorPorCenario.apply(TipoCenarioForecast.OTIMISTA);
        ForecastProjecaoCalculadaDTO pPess = projetorPorCenario.apply(TipoCenarioForecast.PESSIMISTA);
        ForecastProjecaoCalculadaDTO pPers = projetorPorCenario.apply(TipoCenarioForecast.PERSONALIZADO);

        ForecastDreLinhaDTO recLinhaReal = localizarLinha(pReal.dreProjetada17Linhas(), 5);
        ForecastDreLinhaDTO lucLinhaReal = localizarLinha(pReal.dreProjetada17Linhas(), 17);

        List<ForecastCenarioComparativoSerieDTO> serie = new ArrayList<>();
        for (int i = 0; i < pReal.fluxoCaixaMensal().size(); i++) {
            ForecastFluxoCaixaMensalDTO fcR = pReal.fluxoCaixaMensal().get(i);
            ForecastFluxoCaixaMensalDTO fcO = pOtim.fluxoCaixaMensal().get(i);
            ForecastFluxoCaixaMensalDTO fcP = pPess.fluxoCaixaMensal().get(i);
            ForecastNcgMensalDTO ncgR = pReal.ncgMensal().get(i);
            ForecastNcgMensalDTO ncgO = pOtim.ncgMensal().get(i);
            ForecastNcgMensalDTO ncgP = pPess.ncgMensal().get(i);
            ForecastCelulaMensalDTO cellRec = recLinhaReal.meses().get(i);
            ForecastCelulaMensalDTO cellLuc = lucLinhaReal.meses().get(i);

            serie.add(new ForecastCenarioComparativoSerieDTO(
                    fcR.competenciaAnoMes(),
                    fcR.rotulo(),
                    cellRec.valorRealista(),
                    cellRec.valorOtimista(),
                    cellRec.valorPessimista(),
                    cellRec.valorPersonalizado(),
                    cellLuc.valorRealista(),
                    cellLuc.valorOtimista(),
                    cellLuc.valorPessimista(),
                    cellLuc.valorPersonalizado(),
                    fcR.saldoCaixaProjetadoFinal(),
                    fcO.saldoCaixaProjetadoFinal(),
                    fcP.saldoCaixaProjetadoFinal(),
                    ncgR.ncgProjetada(),
                    ncgO.ncgProjetada(),
                    ncgP.ncgProjetada()));
        }

        BigDecimal lucroRealRef = pReal.lucroLiquidoProjetado();
        List<ForecastCenarioResumoDTO> resumos = List.of(
                toResumoCenario(TipoCenarioForecast.OTIMISTA, "Otimista", pOtim, lucroRealRef),
                toResumoCenario(TipoCenarioForecast.REALISTA, "Realista (Base)", pReal, lucroRealRef),
                toResumoCenario(TipoCenarioForecast.PESSIMISTA, "Pessimista", pPess, lucroRealRef),
                toResumoCenario(TipoCenarioForecast.PERSONALIZADO, "Personalizado", pPers, lucroRealRef));

        return new ForecastComparativoCenariosResponseDTO(
                forecastId,
                versaoId,
                pReal.competenciaInicio(),
                pReal.competenciaFim(),
                serie,
                resumos,
                pReal.confiabilidadeGeral(),
                pReal.limitacoes());
    }

    public ForecastComparativoExercicioResponseDTO construirComparativoExercicio(
            Long forecastId,
            Long versaoId,
            int anoExercicio,
            List<DefinicaoLinhaDre> estrutura17Linhas,
            TipoCenarioForecast cenario,
            Map<YearMonth, Map<Integer, BigDecimal>> forecastPorMesLinha,
            List<ForecastFluxoCaixaMensalDTO> fluxoMensal,
            List<ForecastNcgMensalDTO> ncgMensal,
            List<ContextoDreMes> dreAnoExercicio,
            Optional<ContextoOrcamentoAprovado> orcamentoAprovado,
            ParametroInteligenciaAdministrativaDTO parametros) {

        YearMonth mesAtual = YearMonth.now();
        LocalDate hoje = LocalDate.now();
        Map<YearMonth, ContextoDreMes> dreMap = new LinkedHashMap<>();
        for (ContextoDreMes dm : dreAnoExercicio) {
            dreMap.put(dm.competencia(), dm);
        }
        Map<String, ForecastFluxoCaixaMensalDTO> fcPorComp = new LinkedHashMap<>();
        for (ForecastFluxoCaixaMensalDTO fc : fluxoMensal) {
            fcPorComp.put(fc.competenciaAnoMes(), fc);
        }
        Map<String, ForecastNcgMensalDTO> ncgPorComp = new LinkedHashMap<>();
        for (ForecastNcgMensalDTO nc : ncgMensal) {
            ncgPorComp.put(nc.competenciaAnoMes(), nc);
        }

        List<YearMonth> mesesAno = listarMesesHorizonte(YearMonth.of(anoExercicio, 1), 12);
        Map<Integer, Map<YearMonth, BigDecimal>> encerramentoPorMesLinha = new LinkedHashMap<>();
        for (int num = 1; num <= 17; num++) {
            encerramentoPorMesLinha.put(num, new LinkedHashMap<>());
        }

        Map<Integer, BigDecimal> totalOrcado = new LinkedHashMap<>();
        Map<Integer, BigDecimal> totalRealizadoYtd = new LinkedHashMap<>();
        Map<Integer, BigDecimal> totalForecastRestante = new LinkedHashMap<>();
        Set<String> limitacoes = new LinkedHashSet<>();

        for (DefinicaoLinhaDre def : estrutura17Linhas) {
            if (LINHAS_DERIVADAS.contains(def.numero())) {
                continue;
            }
            BigDecimal somaOrc = orcamentoAprovado.isPresent() ? BigDecimal.ZERO : null;
            BigDecimal somaReal = BigDecimal.ZERO;
            BigDecimal somaFcRest = BigDecimal.ZERO;
            boolean temReal = false;
            boolean temFcRest = false;

            for (YearMonth ym : mesesAno) {
                BigDecimal orcMes = orcamentoAprovado.map(o -> o.porMesLinha().getOrDefault(ym, Map.of()).get(def.numero())).orElse(null);
                if (somaOrc != null && orcMes != null) {
                    somaOrc = scale2(somaOrc.add(orcMes));
                }
                ContextoDreMes dm = dreMap.get(ym);
                BigDecimal realMes = (dm != null && dm.valoresPorLinha() != null)
                        ? dm.valoresPorLinha().get(def.numero())
                        : null;
                BigDecimal fcMes = forecastPorMesLinha.getOrDefault(ym, Map.of()).get(def.numero());

                if (ym.isBefore(mesAtual) || (dm != null && dm.competenciaEncerrada())) {
                    if (realMes != null) {
                        somaReal = scale2(somaReal.add(realMes));
                        temReal = true;
                        encerramentoPorMesLinha.get(def.numero()).put(ym, realMes);
                    } else if (fcMes != null) {
                        somaFcRest = scale2(somaFcRest.add(fcMes));
                        temFcRest = true;
                        encerramentoPorMesLinha.get(def.numero()).put(ym, fcMes);
                    } else {
                        encerramentoPorMesLinha.get(def.numero()).put(ym, null);
                    }
                } else if (ym.equals(mesAtual)) {
                    BigDecimal fracaoDec = calcularFracaoDecorrida(ym.atDay(1), ym.atEndOfMonth(), hoje);
                    BigDecimal saldoRestanteFrac = BigDecimal.ONE.subtract(fracaoDec);
                    BigDecimal realParcial = realMes != null ? realMes : ZERO;
                    if (realMes != null) {
                        somaReal = scale2(somaReal.add(realMes));
                        temReal = true;
                    }
                    BigDecimal fcParcela = fcMes != null ? scale2(fcMes.multiply(saldoRestanteFrac, MC)) : null;
                    if (fcParcela != null) {
                        somaFcRest = scale2(somaFcRest.add(fcParcela));
                        temFcRest = true;
                        encerramentoPorMesLinha.get(def.numero()).put(ym, scale2(realParcial.add(fcParcela)));
                    } else {
                        encerramentoPorMesLinha.get(def.numero()).put(ym, realMes);
                    }
                } else {
                    if (fcMes != null) {
                        somaFcRest = scale2(somaFcRest.add(fcMes));
                        temFcRest = true;
                    }
                    encerramentoPorMesLinha.get(def.numero()).put(ym, fcMes);
                }
            }

            totalOrcado.put(def.numero(), somaOrc);
            totalRealizadoYtd.put(def.numero(), temReal ? somaReal : null);
            totalForecastRestante.put(def.numero(), temFcRest ? somaFcRest : null);
        }

        Map<YearMonth, Map<Integer, BigDecimal>> yeLinhaPorMes = new LinkedHashMap<>();
        for (YearMonth ym : mesesAno) {
            Map<Integer, BigDecimal> mapMes = new LinkedHashMap<>();
            for (int num = 1; num <= 17; num++) {
                mapMes.put(num, encerramentoPorMesLinha.get(num).get(ym));
            }
            dreMatrixAssembler.derivarSubtotaisDoMes(mapMes);
            yeLinhaPorMes.put(ym, mapMes);
        }

        dreMatrixAssembler.derivarSubtotaisMapaLinha(totalOrcado);
        dreMatrixAssembler.derivarSubtotaisMapaLinha(totalRealizadoYtd);
        dreMatrixAssembler.derivarSubtotaisMapaLinha(totalForecastRestante);
        Map<Integer, BigDecimal> totalEncerramento = new LinkedHashMap<>();
        for (int num = 1; num <= 17; num++) {
            int linhaNum = num;
            totalEncerramento.put(num, somarNullable(mesesAno.stream()
                    .map(ym -> yeLinhaPorMes.get(ym).get(linhaNum))
                    .toList()));
        }
        dreMatrixAssembler.derivarSubtotaisMapaLinha(totalEncerramento);

        if (orcamentoAprovado.isEmpty()) {
            limitacoes.add("Nao ha versao APROVADO do Orcamento Empresarial para o exercicio " + anoExercicio + ".");
        }

        List<ForecastComparativoExercicioLinhaDTO> linhasDto = new ArrayList<>();
        for (DefinicaoLinhaDre def : estrutura17Linhas) {
            BigDecimal orc = totalOrcado.get(def.numero());
            BigDecimal realYtd = totalRealizadoYtd.get(def.numero());
            BigDecimal fcRest = totalForecastRestante.get(def.numero());
            BigDecimal ye = totalEncerramento.get(def.numero());
            BigDecimal desvioVal = (ye != null && orc != null) ? scale2(ye.subtract(orc)) : null;
            BigDecimal desvioPct = (desvioVal != null && orc.abs().compareTo(new BigDecimal("0.01")) > 0)
                    ? scale2(desvioVal.multiply(CEM, MC).divide(orc.abs(), MC))
                    : null;
            String situacao = classificarSituacaoMeta(def, orc, ye);
            StatusConfiabilidadeIndicador conf = ye == null
                    ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                    : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
            linhasDto.add(new ForecastComparativoExercicioLinhaDTO(
                    def.numero(), def.codigo(), def.titulo(), def.tipoLinha(),
                    orc, realYtd, fcRest, ye, desvioVal, desvioPct, situacao, conf));
        }

        List<ForecastComparativoExercicioSerieDTO> serie = new ArrayList<>();
        for (YearMonth ym : mesesAno) {
            ContextoDreMes dm = dreMap.get(ym);
            boolean enc = ym.isBefore(mesAtual) || (dm != null && dm.competenciaEncerrada());
            Map<Integer, BigDecimal> orcMes = orcamentoAprovado.map(o -> o.porMesLinha().get(ym)).orElse(null);
            Map<Integer, BigDecimal> realMes = dm != null ? dm.valoresPorLinha() : null;
            Map<Integer, BigDecimal> fcMes = forecastPorMesLinha.get(ym);
            Map<Integer, BigDecimal> yeMes = yeLinhaPorMes.get(ym);

            ForecastFluxoCaixaMensalDTO fcCaixa = fcPorComp.get(ym.toString());
            ForecastNcgMensalDTO ncgMes = ncgPorComp.get(ym.toString());

            serie.add(new ForecastComparativoExercicioSerieDTO(
                    ym.toString(),
                    ym.format(MES_ROTULO),
                    enc,
                    orcMes != null ? orcMes.get(5) : null,
                    realMes != null ? realMes.get(5) : null,
                    fcMes != null ? fcMes.get(5) : null,
                    yeMes != null ? yeMes.get(5) : null,
                    orcMes != null ? orcMes.get(17) : null,
                    realMes != null ? realMes.get(17) : null,
                    fcMes != null ? fcMes.get(17) : null,
                    yeMes != null ? yeMes.get(17) : null,
                    fcCaixa != null ? fcCaixa.saldoCaixaProjetadoFinal() : null,
                    ncgMes != null ? ncgMes.ncgProjetada() : null));
        }

        ForecastRiscoExercicioDTO risco = calcularRiscoExercicio(
                totalOrcado, totalEncerramento, orcamentoAprovado.isPresent(), parametros, limitacoes);

        StatusConfiabilidadeIndicador confGeral = orcamentoAprovado.isEmpty() || totalEncerramento.get(17) == null
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;

        return new ForecastComparativoExercicioResponseDTO(
                forecastId,
                versaoId,
                anoExercicio,
                mesAtual.toString(),
                orcamentoAprovado.map(ContextoOrcamentoAprovado::orcamentoId).orElse(null),
                orcamentoAprovado.map(ContextoOrcamentoAprovado::versaoId).orElse(null),
                orcamentoAprovado.map(ContextoOrcamentoAprovado::codigoOrcamento).orElse(null),
                orcamentoAprovado.isPresent() ? "APROVADO" : "NAO_DISPONIVEL",
                linhasDto,
                serie,
                risco,
                confGeral,
                List.copyOf(limitacoes));
    }

    public ForecastAcuraciaLinhaDTO calcularAcuraciaLinha(
            DefinicaoLinhaDre def,
            YearMonth dataBaseCorte,
            Map<YearMonth, BigDecimal> valoresForecastPorMes,
            Map<YearMonth, ContextoDreMes> realizadoPorMes) {

        List<ForecastAcuraciaCompetenciaDTO> pontos = new ArrayList<>();
        List<String> lims = new ArrayList<>();
        BigDecimal somaErroAbs = BigDecimal.ZERO;
        BigDecimal somaVies = BigDecimal.ZERO;
        BigDecimal somaRealizadoAbs = BigDecimal.ZERO;
        BigDecimal somaApe = BigDecimal.ZERO;
        int nApe = 0;
        int nZeroReal = 0;

        List<YearMonth> ordenados = valoresForecastPorMes.keySet().stream().sorted().toList();
        for (YearMonth ym : ordenados) {
            if (dataBaseCorte != null && !ym.isAfter(dataBaseCorte)) {
                continue;
            }
            ContextoDreMes dm = realizadoPorMes.get(ym);
            if (dm == null || !dm.competenciaEncerrada() || dm.valoresPorLinha() == null) {
                continue;
            }
            BigDecimal previsto = valoresForecastPorMes.get(ym);
            BigDecimal realizado = dm.valoresPorLinha().get(def.numero());
            if (previsto == null || realizado == null) {
                continue;
            }
            BigDecimal erroAbs = scale2(realizado.subtract(previsto).abs());
            BigDecimal desvioRealVsFc = scale2(realizado.subtract(previsto));
            BigDecimal vies = scale2(previsto.subtract(realizado));
            BigDecimal ape = null;
            if (realizado.abs().compareTo(BigDecimal.ZERO) > 0) {
                ape = scale2(erroAbs.multiply(CEM, MC).divide(realizado.abs(), MC));
                somaApe = somaApe.add(ape);
                nApe++;
            } else {
                nZeroReal++;
            }
            somaErroAbs = somaErroAbs.add(erroAbs);
            somaVies = somaVies.add(vies);
            somaRealizadoAbs = somaRealizadoAbs.add(realizado.abs());

            pontos.add(new ForecastAcuraciaCompetenciaDTO(
                    ym.toString(),
                    ym.format(MES_ROTULO),
                    previsto,
                    realizado,
                    desvioRealVsFc,
                    erroAbs,
                    vies,
                    ape));
        }

        int n = pontos.size();
        if (n == 0) {
            lims.add("Nenhuma competencia projetada apos a data de corte ("
                    + (dataBaseCorte != null ? dataBaseCorte : "-") + ") encontra-se encerrada ainda.");
            return new ForecastAcuraciaLinhaDTO(
                    def.numero(), def.codigo(), def.titulo(), 0,
                    null, null, null, null, null, "INDISPONIVEL",
                    StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES, List.of(), lims);
        }

        BigDecimal mae = scale2(somaErroAbs.divide(BigDecimal.valueOf(n), MC));
        BigDecimal viesMedio = scale2(somaVies.divide(BigDecimal.valueOf(n), MC));
        BigDecimal mape = nApe > 0 ? scale2(somaApe.divide(BigDecimal.valueOf(nApe), MC)) : null;
        BigDecimal wmape = somaRealizadoAbs.compareTo(BigDecimal.ZERO) > 0
                ? scale2(somaErroAbs.multiply(CEM, MC).divide(somaRealizadoAbs, MC))
                : null;
        BigDecimal viesMedioPct = somaRealizadoAbs.compareTo(BigDecimal.ZERO) > 0
                ? scale2(somaVies.multiply(CEM, MC).divide(somaRealizadoAbs, MC))
                : null;

        StatusConfiabilidadeIndicador confMape;
        if (nApe == 0) {
            confMape = StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO;
            lims.add("MAPE nao calculavel porque todas as competencias avaliadas tiveram realizado zero.");
        } else {
            confMape = StatusConfiabilidadeIndicador.CALCULADO;
            if (nZeroReal > 0) {
                lims.add(nZeroReal + " competencia(s) com realizado R$ 0,00 foram excluidas do MAPE.");
            }
        }

        String classifVies = "NEUTRO";
        if (viesMedioPct != null) {
            if (viesMedioPct.compareTo(new BigDecimal("3.00")) > 0) {
                classifVies = "SUPERESTIMADO";
            } else if (viesMedioPct.compareTo(new BigDecimal("-3.00")) < 0) {
                classifVies = "SUBESTIMADO";
            }
        } else if (viesMedio.compareTo(BigDecimal.ZERO) > 0) {
            classifVies = "SUPERESTIMADO";
        } else if (viesMedio.compareTo(BigDecimal.ZERO) < 0) {
            classifVies = "SUBESTIMADO";
        }

        return new ForecastAcuraciaLinhaDTO(
                def.numero(), def.codigo(), def.titulo(), n,
                mae, mape, wmape, viesMedio, viesMedioPct, classifVies,
                confMape, pontos, lims);
    }

    private ForecastRiscoExercicioDTO calcularRiscoExercicio(
            Map<Integer, BigDecimal> orc,
            Map<Integer, BigDecimal> ye,
            boolean temOrcamento,
            ParametroInteligenciaAdministrativaDTO parametros,
            Set<String> limitacoes) {

        BigDecimal mbOrc = margemPct(orc.get(7), orc.get(5));
        BigDecimal mbYe = margemPct(ye.get(7), ye.get(5));
        BigDecimal moOrc = margemPct(orc.get(13), orc.get(5));
        BigDecimal moYe = margemPct(ye.get(13), ye.get(5));
        BigDecimal mlOrc = margemPct(orc.get(17), orc.get(5));
        BigDecimal mlYe = margemPct(ye.get(17), ye.get(5));
        BigDecimal minMl = parametros != null ? parametros.margemLiquidaMinimaPercentual() : null;

        boolean estouroDesp = false;
        boolean quebraRec = false;
        boolean compressao = false;
        List<ForecastAlertaRiscoDTO> alertas = new ArrayList<>();

        if (temOrcamento) {
            BigDecimal despOrc = somarParcelas(orc.get(8), orc.get(9), orc.get(10), orc.get(11));
            BigDecimal despYe = somarParcelas(ye.get(8), ye.get(9), ye.get(10), ye.get(11));
            if (despOrc != null && despYe != null && despYe.compareTo(despOrc) > 0) {
                estouroDesp = true;
                alertas.add(new ForecastAlertaRiscoDTO(
                        "ESTOURO_DESPESA_EXERCICIO", "ALTA", "ORCAMENTO",
                        "Projecao anual de despesas excede orcamento",
                        "Encerramento projetado (" + despYe + ") supera o orcamento aprovado (" + despOrc + ").",
                        null, "Aplicar contencao de despesas ate o encerramento do exercicio."));
            }
            if (orc.get(5) != null && ye.get(5) != null && ye.get(5).compareTo(orc.get(5)) < 0) {
                quebraRec = true;
                alertas.add(new ForecastAlertaRiscoDTO(
                        "QUEBRA_META_RECEITA", "ALTA", "ORCAMENTO",
                        "Projecao anual de receita liquida inferior ao orcamento",
                        "Encerramento projetado (" + ye.get(5) + ") abaixo do orcado (" + orc.get(5) + ").",
                        null, "Revisar funil de vendas e campanhas comerciais."));
            }
        }
        if ((mlOrc != null && mlYe != null && mlYe.compareTo(mlOrc) < 0)
                || (minMl != null && mlYe != null && mlYe.compareTo(minMl) < 0)) {
            compressao = true;
            alertas.add(new ForecastAlertaRiscoDTO(
                    "COMPRESSAO_MARGEM_LIQUIDA", "MEDIA", "RENTABILIDADE",
                    "Compressao de margem liquida no fechamento projetado",
                    "Margem liquida anual projetada em " + mlYe + "%.",
                    null, "Monitorar CMV e despesas financeiras."));
        }

        int scoreRisco = (estouroDesp ? 1 : 0) + (quebraRec ? 1 : 0) + (compressao ? 1 : 0);
        String nivel = switch (scoreRisco) {
            case 3 -> "CRITICO";
            case 2 -> "ALTO";
            case 1 -> "MODERADO";
            default -> "BAIXO";
        };
        if (ye.get(5) == null) {
            limitacoes.add("Margens do encerramento nao calculaveis integralmente por dados insuficientes.");
        }

        return new ForecastRiscoExercicioDTO(
                mbOrc, mbYe, diffNullable(mbYe, mbOrc),
                moOrc, moYe, diffNullable(moYe, moOrc),
                mlOrc, mlYe, diffNullable(mlYe, mlOrc),
                minMl, estouroDesp, quebraRec, compressao, nivel, alertas);
    }

    private ForecastCenarioResumoDTO toResumoCenario(
            TipoCenarioForecast cenario,
            String rotulo,
            ForecastProjecaoCalculadaDTO p,
            BigDecimal lucroRealistaRef) {
        BigDecimal delta = (p.lucroLiquidoProjetado() != null && lucroRealistaRef != null)
                ? scale2(p.lucroLiquidoProjetado().subtract(lucroRealistaRef))
                : null;
        return new ForecastCenarioResumoDTO(
                cenario,
                rotulo,
                p.receitaLiquidaProjetada(),
                p.cmvProjetado(),
                p.despesasProjetadas(),
                p.resultadoOperacionalProjetado(),
                p.lucroLiquidoProjetado(),
                p.margemLiquidaProjetadaPct(),
                p.saldoCaixaFinalProjetado(),
                p.ncgFinalProjetada(),
                delta,
                p.confiabilidadeGeral());
    }

    private String classificarSituacaoMeta(DefinicaoLinhaDre def, BigDecimal orc, BigDecimal ye) {
        if (orc == null || ye == null) {
            return "SEM_ORCAMENTO";
        }
        if ("DESPESA".equals(def.tipoLinha()) || "DEDUCAO".equals(def.tipoLinha())
                || "CMV".equals(def.tipoLinha()) || "TRIBUTO".equals(def.tipoLinha())) {
            return ye.compareTo(orc) <= 0 ? "DENTRO_DO_ORCAMENTO" : "ACIMA_DO_ORCAMENTO";
        }
        return ye.compareTo(orc) >= 0 ? "META_ATINGIDA" : "ABAIXO_DO_ORCAMENTO";
    }
}
