package com.apexgestor.financeiro.indicadores;

import static com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.*;

import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.CapitalGiroPainelDTO;
import DTO.DreGerencialResponseDTO;
import DTO.LiquidezEndividamentoPainelDTO;
import DTO.PrazosCiclosEvolucaoPontoDTO;
import DTO.PrazosCiclosPainelDTO;
import Model.BalancoPatrimonialGerencial;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.EstoqueMovimentacao;
import Model.FinanceiroStatus;
import Model.ModalidadeRecebivel;
import Model.NotaFiscalEntrada;
import Model.ParametroInteligenciaAdministrativa;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoMovimentacaoEstoque;
import Repository.BalancoPatrimonialGerencialRepository;
import Service.DreGerencialService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Calculos de Capital de Giro (CGL, NCG, Saldo de Tesouraria, Efeito Tesoura),
 * Prazos Medios (PME, PMR, PMP) e Liquidez/Endividamento com guarda patrimonial.
 */
@Component
public class CapitalGiroLiquidezCalculator {

    private final BalancoPatrimonialGerencialRepository balancoRepository;
    private final DreGerencialService dreGerencialService;

    public CapitalGiroLiquidezCalculator(
            BalancoPatrimonialGerencialRepository balancoRepository,
            DreGerencialService dreGerencialService) {
        this.balancoRepository = balancoRepository;
        this.dreGerencialService = dreGerencialService;
    }

    public CapitalGiroPainelDTO calcularCapitalGiro(
            YearMonth ym,
            Long empresaId,
            List<Long> filiaisEscopo,
            SaldosOperacionaisInstantaneos saldosOp,
            BalancoPatrimonialGerencialResponseDTO balanco) {
        BigDecimal acfDisponibilidades = scale2(balanco != null
                ? nvl(balanco.disponibilidadesCaixaBancos())
                : saldosOp.disponibilidades());
        BigDecimal contasReceberOp = scale2(balanco != null
                ? nvl(balanco.contasReceberOperacionais())
                : saldosOp.contasReceberAbertas());
        BigDecimal estoquesOp = scale2(balanco != null
                ? nvl(balanco.estoquesOperacionais())
                : saldosOp.estoqueAtualCusto());
        BigDecimal adiantamentosDespAnt = scale2(balanco != null
                ? nvl(balanco.adiantamentosOperacionais())
                        .add(nvl(balanco.despesasAntecipadas()))
                        .add(nvl(balanco.outrosAtivosCirculantes()))
                : BigDecimal.ZERO);

        BigDecimal aco = scale2(estoquesOp.add(contasReceberOp).add(adiantamentosDespAnt));
        BigDecimal acTotal = scale2(acfDisponibilidades.add(aco));

        BigDecimal fornecedoresOp = scale2(balanco != null
                ? nvl(balanco.fornecedoresOperacionaisCp())
                : saldosOp.contasPagarAbertas());
        BigDecimal obrigacoesFiscaisTrab = scale2(balanco != null
                ? nvl(balanco.obrigacoesTributariasTrabalhistasCp()).add(nvl(balanco.outrasObrigacoesOperacionaisCp()))
                : BigDecimal.ZERO);
        BigDecimal pco = scale2(fornecedoresOp.add(obrigacoesFiscaisTrab));

        BigDecimal pcf = scale2(balanco != null ? nvl(balanco.emprestimosFinanciamentosCp()) : BigDecimal.ZERO);
        BigDecimal pcTotal = scale2(pco.add(pcf));

        BigDecimal cgl = scale2(acTotal.subtract(pcTotal));
        BigDecimal ncg = scale2(aco.subtract(pco));
        BigDecimal st = scale2(cgl.subtract(ncg));

        YearMonth ymAnt = ym.minusMonths(1);
        BigDecimal ncgAnterior = estimarNcgCompetenciaAnterior(ymAnt, empresaId, filiaisEscopo);
        BigDecimal variacaoNcgValor = ncgAnterior != null ? scale2(ncg.subtract(ncgAnterior)) : null;
        BigDecimal variacaoNcgPct = ncgAnterior != null && ncgAnterior.compareTo(BigDecimal.ZERO) != 0
                ? calcHorizontalPercent(ncg, ncgAnterior)
                : null;

        BigDecimal pctEstoque = aco.compareTo(BigDecimal.ZERO) > 0 ? scale2(estoquesOp.divide(aco, MC).multiply(CEM, MC)) : ZERO;
        BigDecimal pctClientes = aco.compareTo(BigDecimal.ZERO) > 0 ? scale2(contasReceberOp.divide(aco, MC).multiply(CEM, MC)) : ZERO;
        BigDecimal pctFinanciadoForn = aco.compareTo(BigDecimal.ZERO) > 0 ? scale2(pco.divide(aco, MC).multiply(CEM, MC)) : ZERO;

        boolean efeitoTesoura = st.compareTo(BigDecimal.ZERO) < 0
                && ncg.compareTo(BigDecimal.ZERO) > 0
                && (variacaoNcgValor == null || variacaoNcgValor.compareTo(BigDecimal.ZERO) > 0);

        String perfil;
        if (efeitoTesoura) {
            perfil = "EFEITO_TESOURA_CRITICO";
        } else if (st.compareTo(BigDecimal.ZERO) < 0) {
            perfil = "TENSAO_DEPENDENCIA_CAPITAL_TERCEIROS";
        } else if (cgl.compareTo(ncg) >= 0 && st.compareTo(BigDecimal.ZERO) > 0) {
            perfil = "SOLIDA_SUPERAVIT_TESOURARIA";
        } else {
            perfil = "EQUILIBRADA_FINANCIAMENTO_OPERACIONAL";
        }

        StatusConfiabilidadeIndicador statusNcg = (aco.compareTo(BigDecimal.ZERO) == 0 && pco.compareTo(BigDecimal.ZERO) == 0)
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.CALCULADO;
        StatusConfiabilidadeIndicador statusCgl = (balanco != null && balanco.confirmadoGestor())
                ? StatusConfiabilidadeIndicador.CALCULADO
                : (acTotal.compareTo(BigDecimal.ZERO) > 0 || pcTotal.compareTo(BigDecimal.ZERO) > 0
                        ? StatusConfiabilidadeIndicador.CALCULADO
                        : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES);

        String interpretacao = "O Capital de Giro Liquido (CGL = AC - PC) e de R$ " + cgl
                + ", enquanto a Necessidade de Capital de Giro Operacional (NCG = ACO - PCO) e de R$ " + ncg
                + ", resultando em um Saldo de Tesouraria (ST = CGL - NCG) de R$ " + st + ". "
                + (ncg.compareTo(BigDecimal.ZERO) > 0
                        ? "A operacao exige R$ " + ncg + " de capital proprio ou financeiro para financiar estoques (R$ "
                                + estoquesOp + ") e vendas a prazo (R$ " + contasReceberOp + ") acima do prazo obtido com fornecedores (R$ " + pco + ")."
                        : "Os fornecedores e obrigacoes operacionais (R$ " + pco + ") financiam integralmente os ativos operacionais (R$ " + aco + ").");

        List<String> fatores = new ArrayList<>();
        if (pctEstoque.compareTo(new BigDecimal("50.00")) >= 0 && estoquesOp.compareTo(BigDecimal.ZERO) > 0) {
            fatores.add("Estoque concentra " + pctEstoque + "% do Ativo Circulante Operacional (R$ " + estoquesOp + ").");
        }
        if (pctClientes.compareTo(new BigDecimal("50.00")) >= 0 && contasReceberOp.compareTo(BigDecimal.ZERO) > 0) {
            fatores.add("Contas a Receber de clientes concentram " + pctClientes + "% do capital operacional (R$ " + contasReceberOp + ").");
        }
        if (efeitoTesoura) {
            fatores.add("Alerta de Efeito Tesoura: a NCG (R$ " + ncg + ") supera o CGL (R$ " + cgl + "), deixando o Saldo de Tesouraria negativo em R$ " + st.abs() + ".");
        }
        if (fatores.isEmpty()) {
            fatores.add("Estrutura de capital de giro equilibrada entre estoques, recebiveis e fornecedores.");
        }

        return new CapitalGiroPainelDTO(
                acfDisponibilidades, contasReceberOp, estoquesOp, adiantamentosDespAnt, aco, acTotal,
                fornecedoresOp, obrigacoesFiscaisTrab, pco, pcf, pcTotal, cgl, ncg, st,
                ncgAnterior, variacaoNcgValor, variacaoNcgPct, pctEstoque, pctClientes, pctFinanciadoForn,
                efeitoTesoura, perfil, statusCgl, statusNcg, interpretacao, fatores);
    }

    public PrazosCiclosPainelDTO calcularPrazosCiclos(
            YearMonth ym,
            LocalDate inicio,
            LocalDate fim,
            Long empresaId,
            Long currentFilialId,
            List<Long> filiaisEscopo,
            Long filialAlvo,
            boolean consolidar,
            DreGerencialResponseDTO dre,
            SaldosOperacionaisInstantaneos saldosOp,
            DadosOperacionaisEscopo dadosEscopo) {
        int diasPeriodo = (int) Math.max(1L, ChronoUnit.DAYS.between(inicio, fim) + 1);
        BigDecimal diasBd = BigDecimal.valueOf(diasPeriodo);

        BigDecimal estoqueFinal = apurarEstoqueEmData(filiaisEscopo, fim, saldosOp.estoqueAtualCusto(), dadosEscopo);
        BigDecimal estoqueInicial = apurarEstoqueEmData(filiaisEscopo, inicio.minusDays(1), saldosOp.estoqueAtualCusto(), dadosEscopo);
        BigDecimal estoqueMedio = scale2(estoqueInicial.add(estoqueFinal).divide(DOIS, MC));
        BigDecimal cmvPeriodo = scale2(nvl(dre.indicadores().cmv()));

        BigDecimal pmeDias = null;
        BigDecimal giroEstoque = null;
        StatusConfiabilidadeIndicador statusPme;
        if (cmvPeriodo.compareTo(BigDecimal.ZERO) > 0) {
            pmeDias = scale2(estoqueMedio.divide(cmvPeriodo, MC).multiply(diasBd, MC));
            giroEstoque = estoqueMedio.compareTo(BigDecimal.ZERO) > 0
                    ? scale2(cmvPeriodo.divide(estoqueMedio, MC))
                    : ZERO;
            statusPme = StatusConfiabilidadeIndicador.CALCULADO;
        } else {
            statusPme = estoqueMedio.compareTo(BigDecimal.ZERO) > 0
                    ? StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO
                    : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        }

        ApuracaoPrazoRecebiveis recPrazo = apurarRecebiveisEVendasPrazo(filiaisEscopo, inicio, fim, dadosEscopo);
        BigDecimal crInicial = recPrazo.saldoInicial();
        BigDecimal crFinal = recPrazo.saldoFinal();
        BigDecimal crMedio = scale2(crInicial.add(crFinal).divide(DOIS, MC));
        BigDecimal vendasPrazo = recPrazo.vendasPrazoPeriodo();

        BigDecimal pmrDias = null;
        StatusConfiabilidadeIndicador statusPmr;
        if (vendasPrazo.compareTo(BigDecimal.ZERO) > 0) {
            pmrDias = scale2(crMedio.divide(vendasPrazo, MC).multiply(diasBd, MC));
            statusPmr = StatusConfiabilidadeIndicador.CALCULADO;
        } else if (crMedio.compareTo(BigDecimal.ZERO) == 0 && nvl(dre.indicadores().receitaBruta()).compareTo(BigDecimal.ZERO) > 0) {
            pmrDias = ZERO;
            statusPmr = StatusConfiabilidadeIndicador.CALCULADO;
        } else {
            statusPmr = crMedio.compareTo(BigDecimal.ZERO) > 0
                    ? StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO
                    : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        }

        ApuracaoPrazoFornecedores fornPrazo = apurarFornecedoresEComprasPrazo(filiaisEscopo, inicio, fim, dadosEscopo);
        BigDecimal fornInicial = fornPrazo.saldoInicial();
        BigDecimal fornFinal = fornPrazo.saldoFinal();
        BigDecimal fornMedio = scale2(fornInicial.add(fornFinal).divide(DOIS, MC));
        BigDecimal comprasPrazo = fornPrazo.comprasPrazoPeriodo();

        BigDecimal pmpDias = null;
        StatusConfiabilidadeIndicador statusPmp;
        if (comprasPrazo.compareTo(BigDecimal.ZERO) > 0) {
            pmpDias = scale2(fornMedio.divide(comprasPrazo, MC).multiply(diasBd, MC));
            statusPmp = StatusConfiabilidadeIndicador.CALCULADO;
        } else {
            statusPmp = fornMedio.compareTo(BigDecimal.ZERO) > 0
                    ? StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO
                    : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        }

        BigDecimal cicloOperacional = (pmeDias != null && pmrDias != null)
                ? scale2(pmeDias.add(pmrDias))
                : null;
        BigDecimal cicloFinanceiro = (cicloOperacional != null && pmpDias != null)
                ? scale2(cicloOperacional.subtract(pmpDias))
                : null;

        StatusConfiabilidadeIndicador statusCf = cicloFinanceiro != null
                ? StatusConfiabilidadeIndicador.CALCULADO
                : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;

        boolean pagaAntesDeReceber = cicloFinanceiro != null && cicloFinanceiro.compareTo(BigDecimal.ZERO) > 0;
        BigDecimal descompassoDias = pagaAntesDeReceber ? cicloFinanceiro : ZERO;

        boolean dreMesCheio = inicio.equals(ym.atDay(1)) && fim.equals(ym.atEndOfMonth());
        List<PrazosCiclosEvolucaoPontoDTO> evolucao = construirEvolucaoPrazosCiclos(
                ym, empresaId, currentFilialId, filiaisEscopo, filialAlvo, consolidar,
                saldosOp.estoqueAtualCusto(), dadosEscopo, dreMesCheio ? dre : null);

        String tendencia = "ESTAVEL";
        if (evolucao.size() >= 2) {
            BigDecimal primeiro = evolucao.get(0).cicloFinanceiroDias();
            BigDecimal ultimo = evolucao.get(evolucao.size() - 1).cicloFinanceiroDias();
            if (primeiro != null && ultimo != null) {
                if (ultimo.compareTo(primeiro.add(new BigDecimal("2.00"))) > 0) {
                    tendencia = "DETERIORANDO_MAIS_LONGO";
                } else if (ultimo.compareTo(primeiro.subtract(new BigDecimal("2.00"))) < 0) {
                    tendencia = "MELHORANDO_MAIS_CURTO";
                }
            }
        }

        String interpretacao;
        if (cicloFinanceiro != null) {
            interpretacao = "PME de " + pmeDias + " dias + PMR de " + pmrDias + " dias = Ciclo Operacional de "
                    + cicloOperacional + " dias. Descontando o PMP com fornecedores de " + pmpDias
                    + " dias, o Ciclo Financeiro e de " + cicloFinanceiro + " dias. "
                    + (pagaAntesDeReceber
                            ? "Atencao: a empresa paga seus fornecedores " + descompassoDias
                                    + " dias antes de receber das vendas, exigindo capital de giro para cobrir esse hiato."
                            : "Posicao favoravel: o prazo concedido pelos fornecedores cobre integralmente o ciclo operacional.");
        } else {
            interpretacao = "Um ou mais prazos medios (PME, PMR ou PMP) nao puderam ser calculados por ausencia de CMV, vendas a prazo ou compras a prazo registradas no periodo ("
                    + inicio + " a " + fim + "). O sistema nao substitui compras ou vendas a prazo pelo faturamento total para preservar a fidelidade contábil.";
        }

        return new PrazosCiclosPainelDTO(
                diasPeriodo, estoqueInicial, estoqueFinal, estoqueMedio, cmvPeriodo,
                pmeDias, giroEstoque, crInicial, crFinal, crMedio, vendasPrazo, pmrDias,
                fornInicial, fornFinal, fornMedio, comprasPrazo, pmpDias,
                cicloOperacional, cicloFinanceiro, pagaAntesDeReceber, descompassoDias,
                statusPme, statusPmr, statusPmp, statusCf, tendencia, interpretacao, evolucao);
    }

    public LiquidezEndividamentoPainelDTO calcularLiquidezEndividamento(
            SaldosOperacionaisInstantaneos saldosOp,
            BalancoPatrimonialGerencialResponseDTO balanco) {
        boolean confirmado = balanco != null && balanco.confirmadoGestor();
        BigDecimal disponibilidades = scale2(balanco != null ? nvl(balanco.disponibilidadesCaixaBancos()) : saldosOp.disponibilidades());
        BigDecimal estoques = scale2(balanco != null ? nvl(balanco.estoquesOperacionais()) : saldosOp.estoqueAtualCusto());
        BigDecimal despesasAntecipadas = scale2(balanco != null ? nvl(balanco.despesasAntecipadas()) : BigDecimal.ZERO);
        BigDecimal ac = scale2(balanco != null ? nvl(balanco.ativoCirculanteTotal()) : disponibilidades.add(saldosOp.contasReceberAbertas()).add(estoques));
        BigDecimal pc = scale2(balanco != null ? nvl(balanco.passivoCirculanteTotal()) : saldosOp.contasPagarAbertas());

        BigDecimal liquidezImediata = null;
        StatusConfiabilidadeIndicador statusLiqImediata;
        if (pc.compareTo(BigDecimal.ZERO) > 0) {
            liquidezImediata = scale2(disponibilidades.divide(pc, MC));
            statusLiqImediata = StatusConfiabilidadeIndicador.CALCULADO;
        } else {
            statusLiqImediata = disponibilidades.compareTo(BigDecimal.ZERO) > 0
                    ? StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO
                    : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        }

        List<String> dependenciasFaltantes = new ArrayList<>();
        if (!confirmado) {
            dependenciasFaltantes.add("Balanco Patrimonial Gerencial nao confirmado pelo gestor para a competencia " + (balanco != null ? balanco.competenciaAnoMes() : ""));
            dependenciasFaltantes.add("Patrimonio Liquido (Capital Social, Reservas e Lucros/Prejuizos Acumulados)");
            dependenciasFaltantes.add("Ativo Nao Circulante (Realizavel a Longo Prazo, Imobilizado e Intangivel)");
            dependenciasFaltantes.add("Passivo Financeiro e Nao Circulante (Emprestimos/Financiamentos de Curto e Longo Prazo)");
        } else {
            if (nvl(balanco.ativoTotal()).compareTo(BigDecimal.ZERO) <= 0) {
                dependenciasFaltantes.add("Ativo Total igual a zero no Balanco Patrimonial Gerencial");
            }
            if (nvl(balanco.patrimonioLiquidoTotal()).compareTo(BigDecimal.ZERO) <= 0) {
                dependenciasFaltantes.add("Patrimonio Liquido ausente ou nao positivo para calculo confiavel de PCT e Divida/PL");
            }
        }

        if (!confirmado || nvl(balanco.ativoTotal()).compareTo(BigDecimal.ZERO) <= 0) {
            String interp = "A Liquidez Imediata operacional e de " + (liquidezImediata != null ? liquidezImediata : "N/D")
                    + " (Disponibilidades de R$ " + disponibilidades + " / Passivo Circulante de R$ " + pc + "). "
                    + "Os indicadores patrimoniais completos (Liquidez Corrente, Seca, Geral, Endividamento Geral, Participacao de Capital de Terceiros e Divida/PL) "
                    + "encontram-se com status DADOS_INSUFICIENTES porque o Balanco Patrimonial Gerencial da competencia ainda nao foi confirmado. "
                    + "O Apex Gestor nao improvisa Ativo Total ou Patrimonio Liquido apenas com caixa e contas a pagar/receber.";
            return new LiquidezEndividamentoPainelDTO(
                    false, balanco != null ? balanco.competenciaAnoMes() : null,
                    disponibilidades, ac, estoques, despesasAntecipadas,
                    null, null, null, pc, null, null, null, null,
                    liquidezImediata, null, null, null, null, null, null, null,
                    liquidezImediata, statusLiqImediata,
                    StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES, dependenciasFaltantes, interp);
        }

        BigDecimal rlp = scale2(nvl(balanco.realizavelLongoPrazo()));
        BigDecimal anc = scale2(nvl(balanco.ativoNaoCirculanteTotal()));
        BigDecimal ativoTotal = scale2(nvl(balanco.ativoTotal()));
        BigDecimal pnc = scale2(nvl(balanco.passivoNaoCirculanteTotal()));
        BigDecimal passivoExigivel = scale2(nvl(balanco.passivoExigivelTotal()));
        BigDecimal dividaFinanceira = scale2(nvl(balanco.emprestimosFinanciamentosCp()).add(nvl(balanco.emprestimosFinanciamentosLp())));
        BigDecimal pl = scale2(nvl(balanco.patrimonioLiquidoTotal()));

        BigDecimal liqCorrente = pc.compareTo(BigDecimal.ZERO) > 0 ? scale2(ac.divide(pc, MC)) : null;
        BigDecimal liqSeca = pc.compareTo(BigDecimal.ZERO) > 0
                ? scale2(ac.subtract(estoques).subtract(despesasAntecipadas).divide(pc, MC))
                : null;
        BigDecimal liqGeral = passivoExigivel.compareTo(BigDecimal.ZERO) > 0
                ? scale2(ac.add(rlp).divide(passivoExigivel, MC))
                : null;

        BigDecimal endividamentoGeralPct = ativoTotal.compareTo(BigDecimal.ZERO) > 0
                ? scale2(passivoExigivel.divide(ativoTotal, MC).multiply(CEM, MC))
                : null;
        BigDecimal pctCapitalTerceiros = pl.compareTo(BigDecimal.ZERO) > 0
                ? scale2(passivoExigivel.divide(pl, MC).multiply(CEM, MC))
                : null;
        BigDecimal composicaoEndividamentoPct = passivoExigivel.compareTo(BigDecimal.ZERO) > 0
                ? scale2(pc.divide(passivoExigivel, MC).multiply(CEM, MC))
                : ZERO;
        BigDecimal dividaSobrePlPct = pl.compareTo(BigDecimal.ZERO) > 0
                ? scale2(dividaFinanceira.divide(pl, MC).multiply(CEM, MC))
                : null;

        StatusConfiabilidadeIndicador statusPatrimonial = (confirmado && ativoTotal.compareTo(BigDecimal.ZERO) > 0)
                ? StatusConfiabilidadeIndicador.CALCULADO
                : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;

        String interp = "Com base no Balanco Patrimonial Gerencial confirmado (" + balanco.competenciaAnoMes()
                + "), a Liquidez Corrente e " + (liqCorrente != null ? liqCorrente : "N/D")
                + ", a Liquidez Seca e " + (liqSeca != null ? liqSeca : "N/D")
                + ", a Liquidez Imediata e " + (liquidezImediata != null ? liquidezImediata : "N/D")
                + " e a Liquidez Geral e " + (liqGeral != null ? liqGeral : "N/D")
                + ". O Endividamento Geral representa " + (endividamentoGeralPct != null ? endividamentoGeralPct + "%" : "N/D")
                + " do Ativo Total (R$ " + ativoTotal + "), sendo " + composicaoEndividamentoPct + "% concentrado no curto prazo.";
        if (pl.compareTo(BigDecimal.ZERO) <= 0) {
            interp += " Atencao: Patrimonio Liquido nulo ou negativo (R$ " + pl
                    + "); PCT e Divida/PL nao sao calculados nessa condicao.";
        }
        if (!balanco.consistenteContabilmente()) {
            interp += " AVISO CONTABIL: O Balanco Patrimonial apresenta diferenca de equilibrio de R$ "
                    + balanco.diferencaEquilibrioPatrimonial() + " (Ativo Total != Passivo Exigivel + PL).";
        }

        return new LiquidezEndividamentoPainelDTO(
                true, balanco.competenciaAnoMes(), disponibilidades, ac, estoques, despesasAntecipadas,
                rlp, anc, ativoTotal, pc, pnc, passivoExigivel, dividaFinanceira, pl,
                liquidezImediata, liqSeca, liqCorrente, liqGeral, endividamentoGeralPct,
                pctCapitalTerceiros, composicaoEndividamentoPct, dividaSobrePlPct, liqCorrente,
                statusLiqImediata, statusPatrimonial, dependenciasFaltantes, interp);
    }

    private BigDecimal estimarNcgCompetenciaAnterior(YearMonth ymAnt, Long empresaId, List<Long> filiaisEscopo) {
        BigDecimal ncgBalanco = BigDecimal.ZERO;
        boolean achou = false;
        for (Long fId : filiaisEscopo) {
            Optional<BalancoPatrimonialGerencial> bOpt = balancoRepository
                    .findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(empresaId, fId, ymAnt.toString());
            if (bOpt.isPresent()) {
                achou = true;
                BalancoPatrimonialGerencial b = bOpt.get();
                BigDecimal aco = nvl(b.getEstoquesOperacionais())
                        .add(nvl(b.getContasReceberOperacionais()))
                        .add(nvl(b.getAdiantamentosOperacionais()))
                        .add(nvl(b.getDespesasAntecipadas()))
                        .add(nvl(b.getOutrosAtivosCirculantes()));
                BigDecimal pco = nvl(b.getFornecedoresOperacionaisCp())
                        .add(nvl(b.getObrigacoesTributariasTrabalhistasCp()))
                        .add(nvl(b.getOutrasObrigacoesOperacionaisCp()));
                ncgBalanco = ncgBalanco.add(aco.subtract(pco));
            }
        }
        return achou ? scale2(ncgBalanco) : null;
    }

    private BigDecimal apurarEstoqueEmData(
            List<Long> filiaisEscopo, LocalDate dataAlvo, BigDecimal estoqueAtual, DadosOperacionaisEscopo dadosEscopo) {
        LocalDateTime limitePosterior = dataAlvo.atTime(LocalTime.MAX);
        BigDecimal variacaoPosterior = BigDecimal.ZERO;

        for (Long fId : filiaisEscopo) {
            List<EstoqueMovimentacao> movs = dadosEscopo.movimentacoesEstoquePorFilial().getOrDefault(fId, List.of());
            for (EstoqueMovimentacao m : movs) {
                if (m.getCriadoEm() == null || !m.getCriadoEm().isAfter(limitePosterior)) {
                    continue;
                }
                BigDecimal deltaQtd = nvl(m.getSaldoPosterior()).subtract(nvl(m.getSaldoAnterior()));
                BigDecimal custoUnit = m.getCustoUnitario() != null && m.getCustoUnitario().compareTo(BigDecimal.ZERO) > 0
                        ? m.getCustoUnitario()
                        : (m.getCustoMedioPosterior() != null && m.getCustoMedioPosterior().compareTo(BigDecimal.ZERO) > 0
                                ? m.getCustoMedioPosterior()
                                : (m.getProduto() != null ? nvl(m.getProduto().getCusto()) : BigDecimal.ZERO));
                BigDecimal qtdAbs = (deltaQtd.signum() != 0 ? deltaQtd : nvl(m.getQuantidade())).abs();
                BigDecimal valorMov = m.getValorTotalCusto() != null && m.getValorTotalCusto().compareTo(BigDecimal.ZERO) > 0
                        ? m.getValorTotalCusto()
                        : custoUnit.multiply(qtdAbs, MC);
                if (deltaQtd.signum() > 0 || m.getTipo() == TipoMovimentacaoEstoque.ENTRADA
                        || m.getTipo() == TipoMovimentacaoEstoque.DEVOLUCAO
                        || m.getTipo() == TipoMovimentacaoEstoque.CANCELAMENTO_VENDA) {
                    variacaoPosterior = variacaoPosterior.add(valorMov);
                } else if (deltaQtd.signum() < 0 || m.getTipo() == TipoMovimentacaoEstoque.SAIDA
                        || m.getTipo() == TipoMovimentacaoEstoque.TROCA_SAIDA) {
                    variacaoPosterior = variacaoPosterior.subtract(valorMov);
                }
            }
        }
        return scale2(estoqueAtual.subtract(variacaoPosterior).max(BigDecimal.ZERO));
    }

    private ApuracaoPrazoRecebiveis apurarRecebiveisEVendasPrazo(
            List<Long> filiaisEscopo, LocalDate inicio, LocalDate fim, DadosOperacionaisEscopo dadosEscopo) {
        BigDecimal saldoIni = BigDecimal.ZERO;
        BigDecimal saldoFim = BigDecimal.ZERO;
        BigDecimal vendasPrazo = BigDecimal.ZERO;

        for (Long fId : filiaisEscopo) {
            for (ContaReceber cr : dadosEscopo.contasReceberPorFilial().getOrDefault(fId, List.of())) {
                if (cr.getStatus() == FinanceiroStatus.CANCELADO || cr.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                LocalDate dataEmissao = cr.getDataCompetencia() != null ? cr.getDataCompetencia()
                        : (cr.getDataEmissao() != null ? cr.getDataEmissao()
                                : (cr.getCriadoEm() != null ? cr.getCriadoEm().toLocalDate() : cr.getVencimento()));
                LocalDate dataBaixa = cr.getPagoEm() != null ? cr.getPagoEm().toLocalDate() : null;
                BigDecimal valorTitulo = nvl(cr.getValorBruto()).subtract(nvl(cr.getDesconto())).max(nvl(cr.getValorLiquido()));

                boolean isVendaPrazo = (cr.getTotalParcelas() != null && cr.getTotalParcelas() > 1)
                        || (cr.getModalidadeRecebivel() != null && cr.getModalidadeRecebivel() != ModalidadeRecebivel.DIRETO)
                        || (dataEmissao != null && cr.getVencimento() != null && cr.getVencimento().isAfter(dataEmissao))
                        || cr.getStatus() != FinanceiroStatus.PAGO
                        || (dataBaixa != null && dataEmissao != null && dataBaixa.isAfter(dataEmissao));

                if (!isVendaPrazo) {
                    continue;
                }

                if (dataEmissao != null && !dataEmissao.isBefore(inicio) && !dataEmissao.isAfter(fim)) {
                    vendasPrazo = vendasPrazo.add(valorTitulo);
                }
                if (dataEmissao != null && dataEmissao.isBefore(inicio)
                        && (dataBaixa == null || !dataBaixa.isBefore(inicio))) {
                    saldoIni = saldoIni.add(valorTitulo);
                }
                if (dataEmissao != null && !dataEmissao.isAfter(fim)
                        && (dataBaixa == null || dataBaixa.isAfter(fim))) {
                    BigDecimal abertoFim = cr.getStatus() == FinanceiroStatus.PARCIAL && nvl(cr.getSaldo()).compareTo(BigDecimal.ZERO) > 0
                            ? cr.getSaldo()
                            : valorTitulo;
                    saldoFim = saldoFim.add(abertoFim);
                }
            }
        }
        return new ApuracaoPrazoRecebiveis(scale2(saldoIni), scale2(saldoFim), scale2(vendasPrazo));
    }

    private ApuracaoPrazoFornecedores apurarFornecedoresEComprasPrazo(
            List<Long> filiaisEscopo, LocalDate inicio, LocalDate fim, DadosOperacionaisEscopo dadosEscopo) {
        BigDecimal saldoIni = BigDecimal.ZERO;
        BigDecimal saldoFim = BigDecimal.ZERO;
        BigDecimal comprasNfs = BigDecimal.ZERO;
        BigDecimal comprasContasPagarFornecedor = BigDecimal.ZERO;

        for (Long fId : filiaisEscopo) {
            for (NotaFiscalEntrada nf : dadosEscopo.notasFiscaisEntradaPorFilial().getOrDefault(fId, List.of())) {
                LocalDate comp = nf.getDataCompetencia() != null ? nf.getDataCompetencia()
                        : (nf.getDataEntrada() != null ? nf.getDataEntrada().toLocalDate() : nf.getDataEmissao().toLocalDate());
                if (comp != null && !comp.isBefore(inicio) && !comp.isAfter(fim)) {
                    comprasNfs = comprasNfs.add(nvl(nf.getValorTotal()));
                }
            }
            for (ContaPagar cp : dadosEscopo.contasPagarPorFilial().getOrDefault(fId, List.of())) {
                if (cp.getStatus() == FinanceiroStatus.CANCELADO || cp.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                boolean isFornecedorOuCompra = cp.getFornecedorId() != null
                        || (cp.getDescricao() != null && (cp.getDescricao().toLowerCase(Locale.ROOT).contains("fornecedor")
                                || cp.getDescricao().toLowerCase(Locale.ROOT).contains("compra")
                                || cp.getDescricao().toLowerCase(Locale.ROOT).contains("mercadoria")
                                || cp.getDescricao().toLowerCase(Locale.ROOT).contains("nf")));
                if (!isFornecedorOuCompra) {
                    continue;
                }
                LocalDate dataEmissao = cp.getDataCompetencia() != null ? cp.getDataCompetencia()
                        : (cp.getDataEmissao() != null ? cp.getDataEmissao()
                                : (cp.getCriadoEm() != null ? cp.getCriadoEm().toLocalDate() : cp.getVencimento()));
                LocalDate dataPago = cp.getPagoEm() != null ? cp.getPagoEm().toLocalDate() : null;
                BigDecimal valor = nvl(cp.getValor());

                if (dataEmissao != null && !dataEmissao.isBefore(inicio) && !dataEmissao.isAfter(fim)) {
                    comprasContasPagarFornecedor = comprasContasPagarFornecedor.add(valor);
                }
                if (dataEmissao != null && dataEmissao.isBefore(inicio)
                        && (dataPago == null || !dataPago.isBefore(inicio))) {
                    saldoIni = saldoIni.add(valor);
                }
                if (dataEmissao != null && !dataEmissao.isAfter(fim)
                        && (dataPago == null || dataPago.isAfter(fim))) {
                    BigDecimal abertoFim = cp.getStatus() == FinanceiroStatus.PARCIAL && nvl(cp.getSaldo()).compareTo(BigDecimal.ZERO) > 0
                            ? cp.getSaldo()
                            : valor;
                    saldoFim = saldoFim.add(abertoFim);
                }
            }
        }
        BigDecimal comprasPrazo = comprasNfs.max(comprasContasPagarFornecedor);
        return new ApuracaoPrazoFornecedores(scale2(saldoIni), scale2(saldoFim), scale2(comprasPrazo));
    }

    private List<PrazosCiclosEvolucaoPontoDTO> construirEvolucaoPrazosCiclos(
            YearMonth fimYm,
            Long empresaId,
            Long currentFilialId,
            List<Long> filiaisEscopo,
            Long filialAlvo,
            boolean consolidar,
            BigDecimal estoqueAtual,
            DadosOperacionaisEscopo dadosEscopo,
            DreGerencialResponseDTO dreAtualMesCheio) {
        List<PrazosCiclosEvolucaoPontoDTO> serie = new ArrayList<>();
        for (int i = 2; i >= 0; i--) {
            YearMonth cursor = fimYm.minusMonths(i);
            LocalDate ini = cursor.atDay(1);
            LocalDate fim = cursor.atEndOfMonth();
            BigDecimal dias = BigDecimal.valueOf(cursor.lengthOfMonth());

            DreGerencialResponseDTO dreMes;
            if (i == 0 && dreAtualMesCheio != null) {
                dreMes = dreAtualMesCheio;
            } else {
                DreGerencialService.FiltroDreRequest fDre = new DreGerencialService.FiltroDreRequest(
                        "MENSAL", cursor.toString(), cursor.getYear(), null, null, ini, fim, false, null, null, null, null, filialAlvo, consolidar);
                dreMes = dreGerencialService.apurarDre(fDre, empresaId, currentFilialId);
            }
            BigDecimal cmvMes = nvl(dreMes.indicadores().cmv());

            BigDecimal estFim = apurarEstoqueEmData(filiaisEscopo, fim, estoqueAtual, dadosEscopo);
            BigDecimal estIni = apurarEstoqueEmData(filiaisEscopo, ini.minusDays(1), estoqueAtual, dadosEscopo);
            BigDecimal estMed = estIni.add(estFim).divide(DOIS, MC);
            BigDecimal pme = cmvMes.compareTo(BigDecimal.ZERO) > 0 ? scale2(estMed.divide(cmvMes, MC).multiply(dias, MC)) : null;

            ApuracaoPrazoRecebiveis rec = apurarRecebiveisEVendasPrazo(filiaisEscopo, ini, fim, dadosEscopo);
            BigDecimal crMed = rec.saldoInicial().add(rec.saldoFinal()).divide(DOIS, MC);
            BigDecimal pmr = rec.vendasPrazoPeriodo().compareTo(BigDecimal.ZERO) > 0
                    ? scale2(crMed.divide(rec.vendasPrazoPeriodo(), MC).multiply(dias, MC))
                    : (crMed.compareTo(BigDecimal.ZERO) == 0 && nvl(dreMes.indicadores().receitaBruta()).compareTo(BigDecimal.ZERO) > 0 ? ZERO : null);

            ApuracaoPrazoFornecedores forn = apurarFornecedoresEComprasPrazo(filiaisEscopo, ini, fim, dadosEscopo);
            BigDecimal fornMed = forn.saldoInicial().add(forn.saldoFinal()).divide(DOIS, MC);
            BigDecimal pmp = forn.comprasPrazoPeriodo().compareTo(BigDecimal.ZERO) > 0
                    ? scale2(fornMed.divide(forn.comprasPrazoPeriodo(), MC).multiply(dias, MC))
                    : null;

            BigDecimal co = (pme != null && pmr != null) ? scale2(pme.add(pmr)) : null;
            BigDecimal cf = (co != null && pmp != null) ? scale2(co.subtract(pmp)) : null;

            serie.add(new PrazosCiclosEvolucaoPontoDTO(cursor.toString(), pme, pmr, pmp, co, cf));
        }
        return serie;
    }
}
