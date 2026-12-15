package com.apexgestor.financeiro.forecast.engine;

import static com.apexgestor.financeiro.forecast.engine.ForecastEngineMath.*;

import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.CapitalGiroPainelDTO;
import DTO.ForecastAlertaRiscoDTO;
import DTO.ForecastFluxoCaixaMensalDTO;
import DTO.ForecastNcgMensalDTO;
import DTO.ForecastPremissasCenarioInputDTO;
import DTO.PrazosCiclosPainelDTO;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import Service.EstrategiaContextoFinanceiroService.ContextoCapitalGiroECiclos;
import Service.EstrategiaContextoFinanceiroService.ContextoFluxoCaixaEstendido;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Projetor mensal de Fluxo de Caixa Direto e Necessidade de Capital de Giro (NCG)
 * com defasagem por PMR/PME/PMP e deteccao de Efeito Tesoura.
 */
@Component
public class ForecastFluxoNcgProjector {

    public StatusConfiabilidadeIndicador[] calcularFluxoENcgMensal(
            List<YearMonth> mesesHorizonte,
            TipoCenarioForecast cenario,
            ForecastPremissasCenarioInputDTO premissas,
            Map<Integer, Map<YearMonth, BigDecimal>> dreCenario,
            ContextoCapitalGiroECiclos cgCtx,
            ContextoFluxoCaixaEstendido fluxoCtx,
            List<ForecastFluxoCaixaMensalDTO> outFluxo,
            List<ForecastNcgMensalDTO> outNcg,
            List<ForecastAlertaRiscoDTO> alertas,
            Set<String> limitacoes) {

        CapitalGiroPainelDTO cg = cgCtx.capitalGiro();
        PrazosCiclosPainelDTO prazos = cgCtx.prazosCiclos();
        BalancoPatrimonialGerencialResponseDTO balanco = cgCtx.balanco();

        BigDecimal pctRecDireto = resolverFatorRecebiveis(cenario, premissas);
        BigDecimal pctRecVencidos = resolverFatorVencidos(cenario, premissas);
        BigDecimal pctContingSaidas = resolverFatorSaidas(cenario, premissas);

        BigDecimal pmrBase = prazos != null && prazos.statusConfiabilidadePmr() == StatusConfiabilidadeIndicador.CALCULADO
                ? prazos.pmrPrazoMedioRecebimentoDias()
                : premissas.pmrFallbackDias();
        BigDecimal pmeBase = prazos != null && prazos.statusConfiabilidadePme() == StatusConfiabilidadeIndicador.CALCULADO
                ? prazos.pmePrazoMedioEstocagemDias()
                : premissas.pmeFallbackDias();
        BigDecimal pmpBase = prazos != null && prazos.statusConfiabilidadePmp() == StatusConfiabilidadeIndicador.CALCULADO
                ? prazos.pmpPrazoMedioPagamentoDias()
                : premissas.pmpFallbackDias();

        StatusConfiabilidadeIndicador confNcgGeral = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        boolean prazosCompletos = pmrBase != null && pmeBase != null && pmpBase != null;
        if (!prazosCompletos) {
            confNcgGeral = StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
            limitacoes.add("Prazos medios (PMR/PME/PMP) do Lote 4 insuficientes e sem fallback manual informado: evolucao completa da NCG limitada.");
        } else if (!cgCtx.balancoConfirmado()) {
            confNcgGeral = StatusConfiabilidadeIndicador.DADOS_DESATUALIZADOS;
            limitacoes.add("Balanco gerencial da competencia base nao foi confirmado pelo gestor; saldos iniciais da NCG dependem de itens operacionais.");
        }

        BigDecimal pmrEf = pmrBase == null
                ? null
                : pmrBase.add(nonNullZero(premissas.deltaPmrDias())).max(BigDecimal.ZERO);
        BigDecimal pmeEf = pmeBase == null
                ? null
                : pmeBase.add(nonNullZero(premissas.deltaPmeDias())).max(BigDecimal.ZERO);
        BigDecimal pmpEf = pmpBase == null
                ? null
                : pmpBase.add(nonNullZero(premissas.deltaPmpDias())).max(BigDecimal.ZERO);

        Map<YearMonth, BigDecimal> entradasIncrementaisPorMes = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> saidasIncrementaisFornecPorMes = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> despesasCaixaMes = new LinkedHashMap<>();

        BigDecimal pmrParaDefasagem = pmrEf != null ? pmrEf : BigDecimal.ZERO;
        BigDecimal pmpParaDefasagem = pmpEf != null ? pmpEf : BigDecimal.ZERO;
        if (pmrEf == null) {
            limitacoes.add("Sem PMR historico ou premissa manual: entradas projetadas de vendas novas assumem recebimento no proprio mes como referencia preliminar.");
        }

        BigDecimal estoqueAnterior = cg != null ? nonNullZero(cg.estoquesOperacionais()) : ZERO;
        Map<YearMonth, BigDecimal> estoquesAlvo = new LinkedHashMap<>();
        for (YearMonth ym : mesesHorizonte) {
            BigDecimal cmvMes = dreCenario.get(6).get(ym);
            if (pmeEf != null && cmvMes != null) {
                BigDecimal estMes = scale2(cmvMes.multiply(pmeEf, MC)
                        .divide(BigDecimal.valueOf(ym.lengthOfMonth()), MC));
                estoquesAlvo.put(ym, estMes);
            } else {
                estoquesAlvo.put(ym, estoqueAnterior);
            }
        }

        BigDecimal estCursor = estoqueAnterior;
        boolean lacunaEconomicaNoCaixa = false;
        for (int idx = 0; idx < mesesHorizonte.size(); idx++) {
            YearMonth ym = mesesHorizonte.get(idx);
            BigDecimal recBrutaMes = dreCenario.get(1).get(ym);
            BigDecimal l2Mes = dreCenario.get(2).get(ym);
            BigDecimal l3Mes = dreCenario.get(3).get(ym);
            if (recBrutaMes == null || l2Mes == null || l3Mes == null) {
                lacunaEconomicaNoCaixa = true;
            }
            BigDecimal dedVendaMes = nonNullZero(somarDisponiveis(l2Mes, l3Mes));
            BigDecimal recBrutaLiquidaDed = recBrutaMes != null
                    ? scale2(recBrutaMes.subtract(dedVendaMes))
                    : null;
            BigDecimal faturamentoJaEmitido = fluxoCtx.faturamentoJaEmitidoPorMes().getOrDefault(ym, ZERO);
            BigDecimal deltaFat = recBrutaLiquidaDed != null
                    ? recBrutaLiquidaDed.subtract(faturamentoJaEmitido).max(BigDecimal.ZERO)
                    : ZERO;
            distribuirComDefasagem(deltaFat.multiply(pctRecDireto, MC), pmrParaDefasagem,
                    mesesHorizonte, idx, entradasIncrementaisPorMes);

            BigDecimal cmvMes = dreCenario.get(6).get(ym);
            if (cmvMes == null) {
                lacunaEconomicaNoCaixa = true;
            }
            BigDecimal estMes = estoquesAlvo.get(ym);
            BigDecimal comprasProjetadas = cmvMes != null
                    ? cmvMes.add(estMes.subtract(estCursor)).max(BigDecimal.ZERO)
                    : ZERO;
            estCursor = estMes;
            BigDecimal comprasJaEmitidas = fluxoCtx.comprasFornecedorJaEmitidasPorMes().getOrDefault(ym, ZERO);
            BigDecimal deltaCompras = comprasProjetadas.subtract(comprasJaEmitidas).max(BigDecimal.ZERO);
            distribuirComDefasagem(deltaCompras, pmpParaDefasagem,
                    mesesHorizonte, idx, saidasIncrementaisFornecPorMes);

            BigDecimal l8Mes = dreCenario.get(8).get(ym);
            BigDecimal l9Mes = dreCenario.get(9).get(ym);
            BigDecimal l10Mes = dreCenario.get(10).get(ym);
            BigDecimal l11Mes = dreCenario.get(11).get(ym);
            if (l8Mes == null || l9Mes == null || l10Mes == null || l11Mes == null) {
                lacunaEconomicaNoCaixa = true;
            }
            BigDecimal outrasDespDre = somarDisponiveis(
                    dreCenario.get(4).get(ym),
                    l8Mes,
                    l9Mes,
                    l10Mes,
                    l11Mes,
                    dreCenario.get(16).get(ym),
                    parteNegativaComoPositiva(dreCenario.get(12).get(ym)),
                    parteNegativaComoPositiva(dreCenario.get(14).get(ym)));
            BigDecimal despJaLancadas = fluxoCtx.despesasJaLancadasPorMes().getOrDefault(ym, ZERO);
            BigDecimal deltaOutrasDesp = outrasDespDre != null
                    ? outrasDespDre.subtract(despJaLancadas).max(BigDecimal.ZERO)
                    : ZERO;
            despesasCaixaMes.put(ym, scale2(deltaOutrasDesp));
        }

        BigDecimal saldoCaixa = fluxoCtx.saldoInicialCaixa();
        BigDecimal recVencidosRecuperaveis = scale2(fluxoCtx.recebiveisVencidosLiquidos().multiply(pctRecVencidos, MC));
        BigDecimal divVencidas = scale2(fluxoCtx.pagarVencidos().add(fluxoCtx.despesasVencidas()));

        BigDecimal crSaldo = cg != null ? nonNullZero(cg.contasReceberOperacionais()) : ZERO;
        BigDecimal fornSaldo = cg != null ? nonNullZero(cg.fornecedoresContasPagarOperacionais()) : ZERO;
        BigDecimal adiantBase = cg != null ? nonNullZero(cg.adiantamentosDespesasAntecipadas()) : ZERO;
        BigDecimal obrigBase = cg != null ? nonNullZero(cg.obrigacoesTributariasTrabalhistasOperacionais()) : ZERO;
        BigDecimal pcfBase = cg != null ? nonNullZero(cg.emprestimosFinanciamentosCurtoPrazo()) : ZERO;
        BigDecimal ncgAnterior = cg != null ? nonNullZero(cg.necessidadeCapitalGiroNcg()) : ZERO;
        estCursor = estoqueAnterior;

        StatusConfiabilidadeIndicador statusCaixa = (lacunaEconomicaNoCaixa
                || dreCenario.get(5).values().stream().allMatch(Objects::isNull))
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        if (lacunaEconomicaNoCaixa) {
            limitacoes.add("Projecao de fluxo de caixa operando com lacuna em linhas economicas de receita, CMV ou despesas (DADOS_INSUFICIENTES).");
        }

        for (int idx = 0; idx < mesesHorizonte.size(); idx++) {
            YearMonth ym = mesesHorizonte.get(idx);
            String rotulo = ym.format(MES_ROTULO);

            BigDecimal recCompRef = dreCenario.get(5).get(ym);
            BigDecimal recDiretoMes = fluxoCtx.recebiveisAbertosDiretosPorMes().getOrDefault(ym, ZERO)
                    .multiply(pctRecDireto, MC);
            BigDecimal recCartaoMes = fluxoCtx.recebiveisAbertosCartaoPorMes().getOrDefault(ym, ZERO);
            BigDecimal recTitulos = scale2(recDiretoMes.add(recCartaoMes)
                    .add(idx == 0 ? recVencidosRecuperaveis : ZERO));
            BigDecimal recNovas = scale2(entradasIncrementaisPorMes.getOrDefault(ym, ZERO));
            BigDecimal recTotal = scale2(recTitulos.add(recNovas));

            BigDecimal pagTitulos = scale2(
                    fluxoCtx.pagarAbertosPorMes().getOrDefault(ym, ZERO)
                            .add(fluxoCtx.despesasAbertasPorMes().getOrDefault(ym, ZERO))
                            .add(fluxoCtx.pagamentosRecorrentesPorMes().getOrDefault(ym, ZERO))
                            .add(idx == 0 ? divVencidas : ZERO)
                            .multiply(pctContingSaidas, MC));
            BigDecimal pagNovos = scale2(
                    saidasIncrementaisFornecPorMes.getOrDefault(ym, ZERO)
                            .add(despesasCaixaMes.getOrDefault(ym, ZERO))
                            .multiply(pctContingSaidas, MC));
            BigDecimal pagTotal = scale2(pagTitulos.add(pagNovos));

            BigDecimal geracao = scale2(recTotal.subtract(pagTotal));
            BigDecimal saldoFinal = scale2(saldoCaixa.add(geracao));

            if (saldoFinal.compareTo(BigDecimal.ZERO) < 0) {
                alertas.add(new ForecastAlertaRiscoDTO(
                        "CAIXA_NEGATIVO_PROJETADO",
                        "ALTA",
                        "CAIXA",
                        "Saldo de caixa projetado negativo em " + rotulo,
                        "Entradas operacionais projetadas (" + recTotal + ") nao cobrem compromissos (" + pagTotal
                                + "), levando caixa a " + saldoFinal + ".",
                        ym.toString(),
                        "Antecipar recebiveis, renegociar prazos com fornecedores ou revisar gastos discricionarios antes de " + rotulo + "."));
            }

            outFluxo.add(new ForecastFluxoCaixaMensalDTO(
                    ym.toString(),
                    rotulo,
                    recCompRef,
                    recTitulos,
                    recNovas,
                    recTotal,
                    pagTitulos,
                    pagNovos,
                    pagTotal,
                    geracao,
                    saldoCaixa,
                    saldoFinal,
                    statusCaixa,
                    "Caixa separado da receita de competencia (" + (recCompRef != null ? recCompRef : "N/D")
                            + "); recebiveis contratados + vendas defasadas por PMR."));

            BigDecimal faturamentoMes = subtrairSeguro(dreCenario.get(1).get(ym),
                    somarParcelas(dreCenario.get(2).get(ym), dreCenario.get(3).get(ym)));
            BigDecimal cmvMes = dreCenario.get(6).get(ym);
            BigDecimal crMes = null;
            BigDecimal estMes = null;
            BigDecimal fornMes = null;
            BigDecimal ncgMes = null;
            BigDecimal varNcg = null;
            BigDecimal cglMes = null;
            BigDecimal stMes = null;
            BigDecimal cicloFin = null;
            String riscoGiro = "DADOS_INSUFICIENTES";
            String obsNcg;

            if (prazosCompletos && faturamentoMes != null && cmvMes != null) {
                estMes = estoquesAlvo.get(ym);
                crMes = scale2(crSaldo.add(faturamentoMes).subtract(recTotal).max(BigDecimal.ZERO));
                BigDecimal comprasMes = cmvMes.add(estMes.subtract(estCursor)).max(BigDecimal.ZERO);
                BigDecimal pagFornecContratadosMes = fluxoCtx.pagarAbertosPorMes().getOrDefault(ym, ZERO)
                        .add(idx == 0 ? fluxoCtx.pagarVencidos() : ZERO);
                BigDecimal pagFornecMes = scale2(pagFornecContratadosMes
                        .add(saidasIncrementaisFornecPorMes.getOrDefault(ym, ZERO)));
                fornMes = scale2(fornSaldo.add(comprasMes).subtract(pagFornecMes).max(BigDecimal.ZERO));
                BigDecimal aco = estMes.add(crMes).add(adiantBase);
                BigDecimal pco = fornMes.add(obrigBase);
                ncgMes = scale2(aco.subtract(pco));
                varNcg = scale2(ncgMes.subtract(ncgAnterior));
                cglMes = scale2(saldoFinal.add(aco).subtract(pco).subtract(pcfBase));
                stMes = scale2(cglMes.subtract(ncgMes));
                cicloFin = scale2(pmrEf.add(pmeEf).subtract(pmpEf));

                boolean efeitoTesoura = stMes.compareTo(BigDecimal.ZERO) < 0
                        && ncgMes.compareTo(BigDecimal.ZERO) > 0
                        && varNcg.compareTo(BigDecimal.ZERO) > 0;
                if (efeitoTesoura) {
                    riscoGiro = "EFEITO_TESOURA";
                    alertas.add(new ForecastAlertaRiscoDTO(
                            "EFEITO_TESOURA_NCG",
                            "CRITICA",
                            "CAPITAL_GIRO",
                            "Risco de Efeito Tesoura em " + rotulo,
                            "NCG crescendo +" + varNcg + " com Saldo de Tesouraria negativo (" + stMes + ").",
                            ym.toString(),
                            "Reduzir PMR/PME ou alongar PMP com fornecedores antes da expansao de vendas."));
                } else if (stMes.compareTo(BigDecimal.ZERO) < 0) {
                    riscoGiro = "PRESSAO_TESOURARIA";
                } else if (varNcg.compareTo(BigDecimal.ZERO) > 0 && stMes.compareTo(varNcg) < 0) {
                    riscoGiro = "ATENCAO_FINANCIAMENTO_GIRO";
                } else {
                    riscoGiro = "EQUILIBRADO";
                }

                crSaldo = crMes;
                fornSaldo = fornMes;
                estCursor = estMes;
                ncgAnterior = ncgMes;
                obsNcg = "NCG = ACO - PCO com PMR=" + scale2(pmrEf) + "d, PME=" + scale2(pmeEf) + "d, PMP=" + scale2(pmpEf) + "d.";
            } else {
                obsNcg = "Prazos medios (PMR/PME/PMP) ou linhas economicas insuficientes para projetar NCG com rigor.";
            }

            outNcg.add(new ForecastNcgMensalDTO(
                    ym.toString(),
                    rotulo,
                    pmrEf != null ? scale4(pmrEf) : null,
                    pmeEf != null ? scale4(pmeEf) : null,
                    pmpEf != null ? scale4(pmpEf) : null,
                    cicloFin,
                    crMes,
                    estMes,
                    fornMes,
                    ncgMes,
                    varNcg,
                    cglMes,
                    stMes,
                    riscoGiro,
                    confNcgGeral,
                    obsNcg));

            saldoCaixa = saldoFinal;
        }

        return new StatusConfiabilidadeIndicador[]{statusCaixa, confNcgGeral};
    }

    private void distribuirComDefasagem(
            BigDecimal montante,
            BigDecimal prazoDias,
            List<YearMonth> horizonte,
            int idxOrigem,
            Map<YearMonth, BigDecimal> destino) {
        if (montante == null || montante.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        BigDecimal meses = prazoDias.divide(TRINTA, MC);
        int k = meses.intValue();
        BigDecimal frac = meses.subtract(BigDecimal.valueOf(k));
        BigDecimal parcela1 = scale2(montante.multiply(BigDecimal.ONE.subtract(frac), MC));
        BigDecimal parcela2 = scale2(montante.subtract(parcela1));
        int idx1 = idxOrigem + k;
        int idx2 = idx1 + 1;
        if (idx1 >= 0 && idx1 < horizonte.size()) {
            destino.merge(horizonte.get(idx1), parcela1, BigDecimal::add);
        }
        if (idx2 >= 0 && idx2 < horizonte.size()) {
            destino.merge(horizonte.get(idx2), parcela2, BigDecimal::add);
        }
    }

    private BigDecimal resolverFatorRecebiveis(TipoCenarioForecast cenario, ForecastPremissasCenarioInputDTO p) {
        if (cenario == TipoCenarioForecast.PERSONALIZADO && p.percentualRealizacaoRecebiveis() != null) {
            return p.percentualRealizacaoRecebiveis().divide(CEM, MC);
        }
        return switch (cenario) {
            case OTIMISTA -> BigDecimal.ONE;
            case PESSIMISTA -> new BigDecimal("0.75");
            default -> new BigDecimal("0.92");
        };
    }

    private BigDecimal resolverFatorVencidos(TipoCenarioForecast cenario, ForecastPremissasCenarioInputDTO p) {
        if (cenario == TipoCenarioForecast.PERSONALIZADO && p.percentualRecuperacaoVencidos() != null) {
            return p.percentualRecuperacaoVencidos().divide(CEM, MC);
        }
        return switch (cenario) {
            case OTIMISTA -> new BigDecimal("0.50");
            case PESSIMISTA -> BigDecimal.ZERO;
            default -> new BigDecimal("0.20");
        };
    }

    private BigDecimal resolverFatorSaidas(TipoCenarioForecast cenario, ForecastPremissasCenarioInputDTO p) {
        if (cenario == TipoCenarioForecast.PERSONALIZADO && p.percentualContingenciaSaidas() != null) {
            return p.percentualContingenciaSaidas().divide(CEM, MC);
        }
        return cenario == TipoCenarioForecast.PESSIMISTA ? new BigDecimal("1.10") : BigDecimal.ONE;
    }
}
