package com.apexgestor.financeiro.indicadores;

import static com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.*;

import DTO.AdmCalcRequestDTO;
import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.CapitalGiroPainelDTO;
import DTO.DiagnosticoAdministrativoItemDTO;
import DTO.DiagnosticoLiquidezDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLinhaDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.IndicadorDetalhadoDTO;
import DTO.InvestimentosRetornoPainelDTO;
import DTO.LiquidezEndividamentoPainelDTO;
import DTO.MargemContribuicaoItemDTO;
import DTO.PontoEquilibrioPainelDTO;
import DTO.PrazosCiclosPainelDTO;
import DTO.RentabilidadePainelDTO;
import DTO.SimulacaoInvestimentoRequestDTO;
import DTO.SimulacaoPrecificacaoResponseDTO;
import Model.ParametroInteligenciaAdministrativa;
import Model.StatusConfiabilidadeIndicador;
import Service.AdmCalcEngine;
import Service.DreGerencialService;
import Service.FluxoCaixaService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Retorno e viabilidade de investimentos (ROI, ROA, ROE, ROIC, VPL, TIR, Paybacks),
 * catalogo estruturado de indicadores e diagnosticos administrativos explicaveis.
 */
@Component
public class InvestimentoDiagnosticoEngine {

    private final AdmCalcEngine admCalcEngine;
    private final DreGerencialService dreGerencialService;
    private final FluxoCaixaService fluxoCaixaService;
    private final BalancoParametroService balancoParametroService;
    private final IndicadoresMathSupport support;

    public InvestimentoDiagnosticoEngine(
            AdmCalcEngine admCalcEngine,
            DreGerencialService dreGerencialService,
            FluxoCaixaService fluxoCaixaService,
            BalancoParametroService balancoParametroService,
            IndicadoresMathSupport support) {
        this.admCalcEngine = admCalcEngine;
        this.dreGerencialService = dreGerencialService;
        this.fluxoCaixaService = fluxoCaixaService;
        this.balancoParametroService = balancoParametroService;
        this.support = support;
    }

    public InvestimentosRetornoPainelDTO simularInvestimento(
            SimulacaoInvestimentoRequestDTO body,
            String competencia,
            Long empresaId,
            Long filialId) {
        requireTenant(empresaId, filialId);
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payload de simulacao de investimento nao pode ser nulo.");
        }
        YearMonth ym = balancoParametroService.resolverCompetencia(competencia);
        LocalDate inicio = ym.atDay(1);
        LocalDate fim = ym.atEndOfMonth();

        DreGerencialService.FiltroDreRequest filtroDre = new DreGerencialService.FiltroDreRequest(
                "MENSAL", ym.toString(), ym.getYear(), null, null, inicio, fim, false, null, null, null, null, filialId, false);
        DreGerencialResponseDTO dre = dreGerencialService.apurarDre(filtroDre, empresaId, filialId);
        FluxoCaixaPainelResponseDTO fluxo = fluxoCaixaService.consultarPainelFluxoCaixa(
                inicio, fim, null, null, filialId, false, empresaId, filialId);
        DadosOperacionaisEscopo dadosEscopo = support.carregarDadosOperacionaisEscopo(empresaId, List.of(filialId));
        SaldosOperacionaisInstantaneos saldosOp = support.apurarSaldosOperacionaisInstantaneos(dadosEscopo, List.of(filialId));
        BalancoPatrimonialGerencialResponseDTO balanco = balancoParametroService.obterBalancoConsolidadoEscopo(
                ym, empresaId, List.of(filialId), filialId, saldosOp, dadosEscopo);
        ParametroInteligenciaAdministrativa param = balancoParametroService.obterOuCriarParametrosEmMemoria(empresaId, filialId);

        return calcularInvestimentosRetorno(dre, fluxo, balanco, param, body);
    }

    public InvestimentosRetornoPainelDTO calcularInvestimentosRetorno(
            DreGerencialResponseDTO dre,
            FluxoCaixaPainelResponseDTO fluxo,
            BalancoPatrimonialGerencialResponseDTO balanco,
            ParametroInteligenciaAdministrativa param,
            SimulacaoInvestimentoRequestDTO simulacaoCustom) {
        DiagnosticoLiquidezDTO diagLiq = fluxo != null ? fluxo.diagnosticoLiquidez() : null;
        return calcularInvestimentosRetorno(
                dre,
                fluxo != null ? fluxo.geracaoLiquidaCaixaRealizado() : BigDecimal.ZERO,
                diagLiq != null && diagLiq.disponibilidadeParaInvestimento(),
                diagLiq != null ? diagLiq.margemSegurancaInvestimento() : ZERO,
                balanco,
                param,
                simulacaoCustom);
    }

    public InvestimentosRetornoPainelDTO calcularInvestimentosRetorno(
            DreGerencialResponseDTO dre,
            BigDecimal geracaoLiquidaCaixaRealizado,
            boolean disponibilidadeParaInvestimento,
            BigDecimal margemSegurancaInvestimento,
            BalancoPatrimonialGerencialResponseDTO balanco,
            ParametroInteligenciaAdministrativa param,
            SimulacaoInvestimentoRequestDTO simulacaoCustom) {
        BigDecimal resultadoOperacional = scale2(nvl(dre.indicadores().resultadoOperacional()));
        BigDecimal tributosSobreLucro = scale2(nvl(dre.indicadores().tributosSobreLucro()));
        BigDecimal nopat = scale2(resultadoOperacional.subtract(tributosSobreLucro));
        BigDecimal resultadoLiquido = scale2(nvl(dre.indicadores().resultadoLiquidoGerencial()));

        boolean balancoConfirmado = balanco != null && balanco.confirmadoGestor();
        BigDecimal ativoMedio = balancoConfirmado && nvl(balanco.ativoTotal()).compareTo(BigDecimal.ZERO) > 0
                ? scale2(balanco.ativoTotal())
                : null;
        BigDecimal plMedio = balancoConfirmado && nvl(balanco.patrimonioLiquidoTotal()).compareTo(BigDecimal.ZERO) > 0
                ? scale2(balanco.patrimonioLiquidoTotal())
                : null;
        BigDecimal dividaFin = balancoConfirmado
                ? nvl(balanco.emprestimosFinanciamentosCp()).add(nvl(balanco.emprestimosFinanciamentosLp()))
                : BigDecimal.ZERO;
        BigDecimal capitalInvestidoOp = plMedio != null ? scale2(plMedio.add(dividaFin)) : null;

        BigDecimal roaPct = ativoMedio != null
                ? scale2(resultadoLiquido.divide(ativoMedio, MC).multiply(CEM, MC))
                : null;
        BigDecimal roePct = plMedio != null
                ? scale2(resultadoLiquido.divide(plMedio, MC).multiply(CEM, MC))
                : null;
        BigDecimal roicPct = (capitalInvestidoOp != null && capitalInvestidoOp.compareTo(BigDecimal.ZERO) > 0)
                ? scale2(nopat.divide(capitalInvestidoOp, MC).multiply(CEM, MC))
                : null;

        StatusConfiabilidadeIndicador statusRoaRoe = (roaPct != null && roePct != null)
                ? StatusConfiabilidadeIndicador.CALCULADO
                : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;

        BigDecimal invInicial;
        BigDecimal ganhoEsperado;
        BigDecimal taxaDescontoPct;
        List<BigDecimal> fluxosSimulados;
        StatusConfiabilidadeIndicador statusSimulacao;

        if (simulacaoCustom != null && simulacaoCustom.investimentoInicial() != null) {
            invInicial = scale2(positive(simulacaoCustom.investimentoInicial(), "investimentoInicial"));
            taxaDescontoPct = simulacaoCustom.taxaDescontoPeriodicaPercentual() != null
                    ? scale4(nonNegative(simulacaoCustom.taxaDescontoPeriodicaPercentual(), "taxaDescontoPeriodicaPercentual"))
                    : scale4(nvl(param.getRetornoMinimoMensalPercentual()));
            if (simulacaoCustom.fluxosCaixaProjetados() != null && !simulacaoCustom.fluxosCaixaProjetados().isEmpty()) {
                for (BigDecimal fx : simulacaoCustom.fluxosCaixaProjetados()) {
                    if (fx == null) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "fluxosCaixaProjetados nao pode conter valores nulos.");
                    }
                }
                BigDecimal primeiroFluxo = simulacaoCustom.fluxosCaixaProjetados().get(0);
                boolean primeiroJaEhDesembolsoInicial = primeiroFluxo.compareTo(BigDecimal.ZERO) < 0
                        && primeiroFluxo.abs().subtract(invInicial).abs().compareTo(new BigDecimal("0.01")) <= 0;
                fluxosSimulados = new ArrayList<>();
                if (!primeiroJaEhDesembolsoInicial) {
                    fluxosSimulados.add(invInicial.negate());
                }
                fluxosSimulados.addAll(simulacaoCustom.fluxosCaixaProjetados());
            } else {
                BigDecimal fcMensalBase = nvl(geracaoLiquidaCaixaRealizado).compareTo(BigDecimal.ZERO) > 0
                        ? geracaoLiquidaCaixaRealizado
                        : invInicial.multiply(new BigDecimal("0.25"), MC);
                fluxosSimulados = List.of(
                        invInicial.negate(),
                        scale2(fcMensalBase),
                        scale2(fcMensalBase),
                        scale2(fcMensalBase),
                        scale2(fcMensalBase),
                        scale2(fcMensalBase));
            }
            BigDecimal somaEntradas = fluxosSimulados.stream()
                    .skip(1)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            ganhoEsperado = simulacaoCustom.ganhoEsperadoTotal() != null
                    ? scale2(simulacaoCustom.ganhoEsperadoTotal())
                    : scale2(somaEntradas);
            statusSimulacao = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        } else {
            invInicial = nvl(param.getCapitalInvestidoReferencia()).compareTo(BigDecimal.ZERO) > 0
                    ? scale2(param.getCapitalInvestidoReferencia())
                    : (plMedio != null ? plMedio : new BigDecimal("10000.00"));
            taxaDescontoPct = scale4(nvl(param.getRetornoMinimoMensalPercentual()));
            BigDecimal geracaoPeriodo = nvl(geracaoLiquidaCaixaRealizado).compareTo(BigDecimal.ZERO) > 0
                    ? scale2(geracaoLiquidaCaixaRealizado)
                    : (resultadoLiquido.compareTo(BigDecimal.ZERO) > 0 ? resultadoLiquido : new BigDecimal("2500.00"));
            fluxosSimulados = List.of(
                    invInicial.negate(),
                    geracaoPeriodo,
                    geracaoPeriodo,
                    geracaoPeriodo,
                    geracaoPeriodo,
                    geracaoPeriodo,
                    geracaoPeriodo);
            ganhoEsperado = scale2(geracaoPeriodo.multiply(BigDecimal.valueOf(6), MC));
            statusSimulacao = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        }

        BigDecimal roiPct = null;
        BigDecimal vpl = null;
        BigDecimal tirPct = null;
        List<String> alertas = new ArrayList<>();

        try {
            AdmCalcRequestDTO reqAdm = new AdmCalcRequestDTO(
                    null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                    ganhoEsperado,
                    invInicial,
                    null, null,
                    taxaDescontoPct,
                    BigDecimal.valueOf(Math.max(1, fluxosSimulados.size() - 1)),
                    fluxosSimulados,
                    "PERCENTUAL");
            Map<String, BigDecimal> resAdm = admCalcEngine.calculate(reqAdm);
            roiPct = resAdm.get("roi");
            vpl = resAdm.get("vpl");
            tirPct = resAdm.get("tir");
            alertas.addAll(admCalcEngine.warnings(reqAdm));
        } catch (IllegalArgumentException ex) {
            alertas.add("Aviso na simulacao de VPL/TIR: " + ex.getMessage());
        }

        BigDecimal paybackSimples = calcularPaybackSimples(fluxosSimulados);
        BigDecimal paybackDescontado = calcularPaybackDescontado(fluxosSimulados, taxaDescontoPct.divide(CEM, MC));

        boolean capCaixa = disponibilidadeParaInvestimento;
        BigDecimal dispAposReserva = scale2(nvl(margemSegurancaInvestimento));
        boolean viavelEconomicamente = vpl != null && vpl.compareTo(BigDecimal.ZERO) > 0
                && (tirPct == null || tirPct.compareTo(taxaDescontoPct) >= 0);

        if (!balancoConfirmado) {
            alertas.add("ROA, ROE e ROIC exigem o Balanco Patrimonial Gerencial confirmado para evitar subestimar ou superestimar o Ativo Total e o Patrimonio Liquido.");
        } else if (plMedio == null) {
            alertas.add("Patrimonio Liquido nulo ou negativo (R$ " + nvl(balanco.patrimonioLiquidoTotal())
                    + "); ROE e ROIC nao sao calculados quando o Patrimonio Liquido e menor ou igual a zero.");
        }
        if (viavelEconomicamente && !capCaixa) {
            alertas.add("O projeto simulado possui VPL positivo (R$ " + vpl
                    + "), porem o Fluxo de Caixa atual nao apresenta folga acima da reserva minima de 30 dias para desembolso imediato.");
        }

        String explicacaoSeparacao = "ROA, ROE e ROIC sao indicadores contabeis de competencia (baseados no Lucro da DRE dividido pelo Ativo ou Patrimonio Liquido do Balanco). "
                + "Ja VPL, TIR e Payback Descontado sao indicadores financeiros baseados em Fluxo de Caixa descontado no tempo pela Taxa Minima de Atratividade ("
                + scale2(taxaDescontoPct) + "% por periodo).";

        return new InvestimentosRetornoPainelDTO(
                resultadoOperacional, resultadoLiquido, ativoMedio, plMedio, capitalInvestidoOp,
                roaPct, roePct, roicPct, roiPct, paybackSimples, paybackDescontado, vpl, tirPct,
                viavelEconomicamente, capCaixa, dispAposReserva, statusRoaRoe, statusSimulacao,
                explicacaoSeparacao, alertas);
    }

    public List<IndicadorDetalhadoDTO> construirCatalogoIndicadores(
            String periodo,
            LocalDateTime agora,
            RentabilidadePainelDTO rent,
            PontoEquilibrioPainelDTO pe,
            SimulacaoPrecificacaoResponseDTO prec,
            CapitalGiroPainelDTO cg,
            PrazosCiclosPainelDTO pc,
            LiquidezEndividamentoPainelDTO le,
            InvestimentosRetornoPainelDTO inv,
            ParametroInteligenciaAdministrativa param,
            BalancoPatrimonialGerencialResponseDTO balanco) {
        List<IndicadorDetalhadoDTO> lista = new ArrayList<>();

        StatusConfiabilidadeIndicador statusMc = rent.receitaLiquidaTotal().compareTo(BigDecimal.ZERO) > 0
                ? StatusConfiabilidadeIndicador.CALCULADO
                : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        lista.add(new IndicadorDetalhadoDTO(
                "MARGEM_CONTRIBUICAO_TOTAL", "Margem de Contribuicao Total", "RENTABILIDADE", "P0",
                "Quanto sobra da Receita Liquida apos pagar o CMV e todas as despesas variaveis (comissoes, taxas de cartao e fretes variaveis) para cobrir os custos fixos e gerar lucro.",
                "MC = Receita Liquida - CMV - Despesas Variaveis",
                mapOf("receitaLiquida", rent.receitaLiquidaTotal(), "cmv", rent.cmvTotal(), "despesasVariaveis", rent.custosDespesasVariaveisTotais().subtract(rent.cmvTotal())),
                statusMc == StatusConfiabilidadeIndicador.CALCULADO ? rent.margemContribuicaoTotalValor() : null,
                "R$", periodo, "DRE Gerencial (Lote 2) + Contas a Receber / Taxas de Cartao (Lote 3)", agora,
                statusMc == StatusConfiabilidadeIndicador.CALCULADO
                        ? "A operacao gerou R$ " + rent.margemContribuicaoTotalValor() + " (" + rent.margemContribuicaoTotalPercentual() + "% da Receita Liquida) de margem de contribuicao."
                        : "Sem faturamento liquido apurado no periodo.",
                "Depende da correta classificacao das contas de despesas entre FIXO e VARIAVEL no Plano de Contas Gerencial.",
                statusMc, statusMc == StatusConfiabilidadeIndicador.CALCULADO ? List.of() : List.of("Vendas finalizadas na competencia")));

        lista.add(new IndicadorDetalhadoDTO(
                "INDICE_MARGEM_CONTRIBUICAO", "Indice de Margem de Contribuicao (MC%)", "RENTABILIDADE", "P0",
                "Percentual de cada R$ 100,00 de Receita Liquida que permanece na empresa apos os gastos variaveis.",
                "MC% = (Margem de Contribuicao / Receita Liquida) x 100",
                mapOf("margemContribuicao", rent.margemContribuicaoTotalValor(), "receitaLiquida", rent.receitaLiquidaTotal()),
                statusMc == StatusConfiabilidadeIndicador.CALCULADO ? rent.margemContribuicaoTotalPercentual() : null,
                "%", periodo, "DRE Gerencial + Vendas PDV", agora,
                statusMc == StatusConfiabilidadeIndicador.CALCULADO
                        ? "Cada venda deixa " + rent.margemContribuicaoTotalPercentual() + "% de contribuicao (benchmark configurado: " + scale2(param.getMargemContribuicaoMinimaPercentual()) + "%)."
                        : "Receita liquida igual a zero no periodo.",
                "Nao considera despesas fixas operacionais.",
                statusMc, statusMc == StatusConfiabilidadeIndicador.CALCULADO ? List.of() : List.of("Receita Liquida > 0")));

        lista.add(new IndicadorDetalhadoDTO(
                "PONTO_EQUILIBRIO_CONTABIL", "Ponto de Equilibrio Contabil (PEC)", "PONTO_EQUILIBRIO", "P0",
                "Faturamento liquido minimo necessario para cobrir todos os custos e despesas fixas contabeis (resultado operacional zero).",
                "PEC = Custos e Despesas Fixas Contabeis / Indice de Margem de Contribuicao",
                mapOf("custosFixosContabeis", pe.custosDespesasFixasContabeis(), "indiceMcPct", pe.indiceMargemContribuicaoPercentual()),
                pe.pontoEquilibrioContabilReceita(), "R$", periodo, "DRE Gerencial + AdmCalcEngine", agora,
                pe.pontoEquilibrioContabilReceita() != null
                        ? "A loja precisa faturar R$ " + pe.pontoEquilibrioContabilReceita() + " de receita liquida para nao ter prejuizo contabil."
                        : "Nao foi possivel calcular o PEC (margem de contribuicao nula ou negativa).",
                "Assume mix de vendas e precos constantes ao longo do periodo.",
                pe.statusConfiabilidade(), pe.pontoEquilibrioContabilReceita() != null ? List.of() : List.of("Margem de Contribuicao positiva")));

        lista.add(new IndicadorDetalhadoDTO(
                "PONTO_EQUILIBRIO_FINANCEIRO", "Ponto de Equilibrio Financeiro (PEF)", "PONTO_EQUILIBRIO", "P0",
                "Faturamento liquido minimo para cobrir os gastos fixos desembolsaveis e amortizacoes de principal de dividas.",
                "PEF = (Custos Fixos - Depreciacao + Amortizacao Principal) / Indice de MC",
                mapOf("desembolsosFixos", pe.desembolsosFixosFinanceiros(), "depreciacao", pe.despesasNaoDesembolsaveisDepreciacao(), "amortizacaoPrincipal", pe.amortizacaoPrincipalDividasPeriodo()),
                pe.pontoEquilibrioFinanceiroReceita(), "R$", periodo, "DRE Gerencial + Fluxo de Caixa + Balanco Gerencial", agora,
                pe.pontoEquilibrioFinanceiroReceita() != null
                        ? "Exige R$ " + pe.pontoEquilibrioFinanceiroReceita() + " de faturamento liquido para honrar os compromissos fixos de caixa."
                        : "Nao calculado por ausencia de margem de contribuicao positiva.",
                "Para refletir amortizacoes de emprestimos, registre a parcela de principal no Balanco Patrimonial Gerencial.",
                pe.statusConfiabilidade(), pe.pontoEquilibrioFinanceiroReceita() != null ? List.of() : List.of("Margem de Contribuicao positiva")));

        lista.add(new IndicadorDetalhadoDTO(
                "PONTO_EQUILIBRIO_ECONOMICO", "Ponto de Equilibrio Economico (PEE)", "PONTO_EQUILIBRIO", "P0",
                "Faturamento liquido necessario para cobrir todos os custos fixos e ainda remunerar o capital investido pela taxa minima desejada.",
                "PEE = (Custos Fixos + Remuneracao Minima do Capital) / Indice de MC",
                mapOf("custosFixos", pe.custosDespesasFixasContabeis(), "remuneracaoCapital", pe.remuneracaoMinimaCapitalValor(), "capitalInvestido", pe.capitalInvestidoBase()),
                pe.pontoEquilibrioEconomicoReceita(), "R$", periodo, "DRE Gerencial + Parametros de Inteligencia Administrativa", agora,
                pe.pontoEquilibrioEconomicoReceita() != null
                        ? "Para pagar os custos fixos e remunerar o capital em R$ " + pe.remuneracaoMinimaCapitalValor() + ", o faturamento liquido deve atingir R$ " + pe.pontoEquilibrioEconomicoReceita() + "."
                        : "Nao calculado por ausencia de margem de contribuicao positiva.",
                "Sensivel ao parametro de Capital Investido e Taxa de Retorno Minimo configurados.",
                pe.statusConfiabilidade(), pe.pontoEquilibrioEconomicoReceita() != null ? List.of() : List.of("Margem de Contribuicao positiva")));

        lista.add(new IndicadorDetalhadoDTO(
                "MARKUP_MULTIPLICADOR_PADRAO", "Markup Multiplicador de Formacao de Preco", "PRECIFICACAO", "P0",
                "Fator multiplicador sobre o custo de aquisicao efetivo para cobrir tributos de venda, taxas de cartao, comissoes e margem desejada.",
                "Markup = 1 / (1 - (%Despesas Variaveis Venda + %Margem Desejada))",
                mapOf("custoEfetivo", prec.custoAquisicaoEfetivoTotal(), "despesasVariaveisPct", prec.percentualDespesasVariaveisTotal(), "margemDesejadaPct", prec.margemLucroDesejadaPercentual()),
                prec.markupMultiplicador(), "INDICE", periodo, "Motor de Precificacao Inteligente + AdmCalcEngine", agora,
                "Multiplicar o custo efetivo por " + prec.markupMultiplicador() + " garante margem liquida de venda de " + prec.margemLucroDesejadaPercentual() + "%.",
                "Nao substitui a analise de elasticidade de preco frente a concorrencia.",
                StatusConfiabilidadeIndicador.CALCULADO, List.of()));

        lista.add(new IndicadorDetalhadoDTO(
                "CAPITAL_GIRO_LIQUIDO_CGL", "Capital de Giro Liquido (CGL)", "CAPITAL_GIRO", "P1",
                "Parcela dos recursos de curto prazo (Ativo Circulante) que excede as obrigacoes de curto prazo (Passivo Circulante).",
                "CGL = Ativo Circulante Total - Passivo Circulante Total",
                mapOf("ativoCirculante", cg.ativoCirculanteTotal(), "passivoCirculante", cg.passivoCirculanteTotal()),
                cg.statusConfiabilidadeCgl() == StatusConfiabilidadeIndicador.CALCULADO ? cg.capitalGiroLiquidoCgl() : null,
                "R$", periodo, "Tesouraria + Estoque + Contas a Receber/Pagar + Balanco Gerencial", agora,
                "CGL apurado em R$ " + cg.capitalGiroLiquidoCgl() + ".",
                "Para incluir emprestimos bancarios de curto prazo no Passivo Circulante, mantenha o Balanco Gerencial atualizado.",
                cg.statusConfiabilidadeCgl(), List.of()));

        lista.add(new IndicadorDetalhadoDTO(
                "NECESSIDADE_CAPITAL_GIRO_NCG", "Necessidade de Capital de Giro (NCG)", "CAPITAL_GIRO", "P1",
                "Capital efetivamente imobilizado no giro operacional da loja (Estoques + Clientes - Fornecedores/Obrigacoes Operacionais).",
                "NCG = Ativo Circulante Operacional (ACO) - Passivo Circulante Operacional (PCO)",
                mapOf("ativoCirculanteOperacional", cg.ativoCirculanteOperacional(), "passivoCirculanteOperacional", cg.passivoCirculanteOperacional()),
                cg.statusConfiabilidadeNcg() == StatusConfiabilidadeIndicador.CALCULADO ? cg.necessidadeCapitalGiroNcg() : null,
                "R$", periodo, "Estoque + Contas a Receber + Contas a Pagar", agora,
                cg.necessidadeCapitalGiroNcg().compareTo(BigDecimal.ZERO) > 0
                        ? "A operacao consome R$ " + cg.necessidadeCapitalGiroNcg() + " de capital de giro operacional."
                        : "Os passivos operacionais financiam integralmente os ativos operacionais.",
                "Reflete a fotografia operacional dos saldos abertos e estoques valorizados ao custo medio.",
                cg.statusConfiabilidadeNcg(), List.of()));

        lista.add(new IndicadorDetalhadoDTO(
                "SALDO_TESOURARIA_ST", "Saldo de Tesouraria (ST)", "CAPITAL_GIRO", "P1",
                "Folga ou deficit financeiro liquido apos financiar a Necessidade de Capital de Giro com o Capital de Giro Liquido.",
                "ST = CGL - NCG = Ativo Circulante Financeiro - Passivo Circulante Financeiro",
                mapOf("cgl", cg.capitalGiroLiquidoCgl(), "ncg", cg.necessidadeCapitalGiroNcg()),
                cg.saldoTesourariaSt(), "R$", periodo, "Central de Fluxo de Caixa + Capital de Giro", agora,
                cg.saldoTesourariaSt().compareTo(BigDecimal.ZERO) >= 0
                        ? "Saldo de Tesouraria positivo (R$ " + cg.saldoTesourariaSt() + "): reserva financeira cobre a NCG."
                        : "Saldo de Tesouraria negativo (R$ " + cg.saldoTesourariaSt() + "): dependencia de recursos de terceiros no curto prazo.",
                "Deve ser monitorado em conjunto com a evolucao da NCG para prevenir o Efeito Tesoura.",
                cg.statusConfiabilidadeCgl(), List.of()));

        lista.add(new IndicadorDetalhadoDTO(
                "PME_PRAZO_MEDIO_ESTOCAGEM", "Prazo Medio de Estocagem (PME)", "PRAZOS_CICLOS", "P1",
                "Tempo medio (em dias) que as mercadorias permanecem estocadas antes de serem vendidas.",
                "PME = (Estoque Medio / CMV do Periodo) x Dias do Periodo",
                mapOf("estoqueMedio", pc.estoqueMedioPeriodo(), "cmvPeriodo", pc.cmvPeriodo(), "diasPeriodo", BigDecimal.valueOf(pc.diasPeriodoAnalisado())),
                pc.pmePrazoMedioEstocagemDias(), "DIAS", periodo, "EstoqueMovimentacao + Produto + DRE (CMV)", agora,
                pc.pmePrazoMedioEstocagemDias() != null
                        ? "O estoque leva em media " + pc.pmePrazoMedioEstocagemDias() + " dias para girar."
                        : "Indisponivel por ausencia de CMV apurado no periodo.",
                "Requer registro regular de baixas de estoque nas vendas.",
                pc.statusConfiabilidadePme(), pc.pmePrazoMedioEstocagemDias() != null ? List.of() : List.of("CMV > 0 no periodo")));

        lista.add(new IndicadorDetalhadoDTO(
                "PMR_PRAZO_MEDIO_RECEBIMENTO", "Prazo Medio de Recebimento (PMR)", "PRAZOS_CICLOS", "P1",
                "Tempo medio (em dias) que a empresa leva para receber suas vendas a prazo/cartao.",
                "PMR = (Contas a Receber Medias / Vendas a Prazo do Periodo) x Dias do Periodo",
                mapOf("contasReceberMedia", pc.contasReceberMediaPeriodo(), "vendasPrazo", pc.vendasPrazoPeriodo(), "diasPeriodo", BigDecimal.valueOf(pc.diasPeriodoAnalisado())),
                pc.pmrPrazoMedioRecebimentoDias(), "DIAS", periodo, "ContaReceber (Titulos a Prazo / Cartao)", agora,
                pc.pmrPrazoMedioRecebimentoDias() != null
                        ? "Os clientes e operadoras levam em media " + pc.pmrPrazoMedioRecebimentoDias() + " dias para liquidar as vendas a prazo."
                        : "Sem vendas a prazo registradas no periodo para calculo do PMR.",
                "Calculado exclusivamente sobre vendas a prazo (nao mistura receita a vista).",
                pc.statusConfiabilidadePmr(), pc.pmrPrazoMedioRecebimentoDias() != null ? List.of() : List.of("Vendas a prazo emitidas no periodo")));

        lista.add(new IndicadorDetalhadoDTO(
                "PMP_PRAZO_MEDIO_PAGAMENTO", "Prazo Medio de Pagamento (PMP)", "PRAZOS_CICLOS", "P1",
                "Tempo medio (em dias) que a empresa utiliza para pagar seus fornecedores de mercadorias e insumos.",
                "PMP = (Fornecedores Medios / Compras a Prazo do Periodo) x Dias do Periodo",
                mapOf("fornecedoresMedia", pc.fornecedoresMediaPeriodo(), "comprasPrazo", pc.comprasPrazoPeriodo(), "diasPeriodo", BigDecimal.valueOf(pc.diasPeriodoAnalisado())),
                pc.pmpPrazoMedioPagamentoDias(), "DIAS", periodo, "NotaFiscalEntrada + ContaPagar (Fornecedores)", agora,
                pc.pmpPrazoMedioPagamentoDias() != null
                        ? "Prazo medio de pagamento a fornecedores de " + pc.pmpPrazoMedioPagamentoDias() + " dias."
                        : "Sem compras a prazo/NFs de entrada registradas no periodo.",
                "Calculado exclusivamente sobre compras e obrigacoes com fornecedores (nunca usa receita total).",
                pc.statusConfiabilidadePmp(), pc.pmpPrazoMedioPagamentoDias() != null ? List.of() : List.of("Notas Fiscais de Entrada ou Contas a Pagar de Fornecedores no periodo")));

        lista.add(new IndicadorDetalhadoDTO(
                "CICLO_FINANCEIRO", "Ciclo Financeiro (Ciclo de Conversao de Caixa)", "PRAZOS_CICLOS", "P1",
                "Intervalo em dias entre o pagamento aos fornecedores e o efetivo recebimento das vendas dos clientes.",
                "Ciclo Financeiro = (PME + PMR) - PMP",
                mapOf("pmeDias", pc.pmePrazoMedioEstocagemDias(), "pmrDias", pc.pmrPrazoMedioRecebimentoDias(), "pmpDias", pc.pmpPrazoMedioPagamentoDias()),
                pc.cicloFinanceiroDias(), "DIAS", periodo, "Motor de Prazos e Ciclos Operacionais", agora,
                pc.cicloFinanceiroDias() != null
                        ? "Ciclo Financeiro de " + pc.cicloFinanceiroDias() + " dias."
                        : "Exige que PME, PMR e PMP estejam simultaneamente disponiveis.",
                "Depende da completude dos tres prazos medios operacionais.",
                pc.statusConfiabilidadeCicloFinanceiro(), pc.cicloFinanceiroDias() != null ? List.of() : List.of("PME, PMR e PMP calculados")));

        lista.add(new IndicadorDetalhadoDTO(
                "LIQUIDEZ_IMEDIATA", "Liquidez Imediata", "LIQUIDEZ", "P2",
                "Capacidade de pagar as obrigacoes de curto prazo utilizando apenas o saldo disponivel hoje em caixa e bancos.",
                "Liquidez Imediata = Disponibilidades Imediatas / Passivo Circulante",
                mapOf("disponibilidades", le.disponibilidadesImediatas(), "passivoCirculante", le.passivoCirculante()),
                le.liquidezImediata(), "INDICE", periodo, "Contas Financeiras + Passivo Circulante", agora,
                le.liquidezImediata() != null
                        ? "Para cada R$ 1,00 de divida de curto prazo, a loja possui R$ " + le.liquidezImediata() + " em caixa imediato."
                        : "Sem passivo circulante aberto ou sem dados suficientes.",
                "Nao inclui recebiveis futuros nem estoques.",
                le.statusConfiabilidadeLiquidezImediata(), List.of()));

        lista.add(new IndicadorDetalhadoDTO(
                "LIQUIDEZ_CORRENTE", "Liquidez Corrente", "LIQUIDEZ", "P2",
                "Capacidade de pagamento no curto prazo considerando caixa, contas a receber e estoques frente ao passivo circulante.",
                "Liquidez Corrente = Ativo Circulante / Passivo Circulante",
                mapOf("ativoCirculante", le.ativoCirculante(), "passivoCirculante", le.passivoCirculante()),
                le.liquidezCorrente(), "INDICE", periodo, "Balanco Patrimonial Gerencial", agora,
                le.liquidezCorrente() != null
                        ? "Liquidez Corrente de " + le.liquidezCorrente() + " (minimo recomendado: " + scale2(param.getLiquidezCorrenteMinima()) + ")."
                        : "Bloqueado ate confirmacao do Balanco Patrimonial Gerencial da competencia.",
                "Exige Balanco Patrimonial Gerencial confirmado para nao omitir passivos financeiros ou tributarios.",
                le.statusConfiabilidadePatrimonial(), le.dependenciasPatrimoniaisFaltantes()));

        lista.add(new IndicadorDetalhadoDTO(
                "LIQUIDEZ_SECA", "Liquidez Seca", "LIQUIDEZ", "P2",
                "Capacidade de pagamento de curto prazo sem depender da venda dos estoques nem de despesas antecipadas.",
                "Liquidez Seca = (Ativo Circulante - Estoques - Despesas Antecipadas) / Passivo Circulante",
                mapOf("ativoCirculante", le.ativoCirculante(), "estoques", le.estoques(), "despesasAntecipadas", le.despesasAntecipadas(), "passivoCirculante", le.passivoCirculante()),
                le.liquidezSeca(), "INDICE", periodo, "Balanco Patrimonial Gerencial", agora,
                le.liquidezSeca() != null ? "Liquidez Seca de " + le.liquidezSeca() + "." : "Requer confirmacao do Balanco Patrimonial Gerencial.",
                "Exige Balanco Patrimonial Gerencial confirmado.",
                le.statusConfiabilidadePatrimonial(), le.dependenciasPatrimoniaisFaltantes()));

        lista.add(new IndicadorDetalhadoDTO(
                "LIQUIDEZ_GERAL", "Liquidez Geral", "LIQUIDEZ", "P2",
                "Capacidade de pagamento de curto e longo prazo considerando todo o ativo realizavel frente ao passivo exigivel total.",
                "Liquidez Geral = (Ativo Circulante + Realizavel a Longo Prazo) / (Passivo Circulante + Passivo Nao Circulante)",
                mapOf("ativoCirculante", le.ativoCirculante(), "realizavelLongoPrazo", le.realizavelLongoPrazo(), "passivoExigivelTotal", le.passivoExigivelTotal()),
                le.liquidezGeral(), "INDICE", periodo, "Balanco Patrimonial Gerencial", agora,
                le.liquidezGeral() != null ? "Liquidez Geral de " + le.liquidezGeral() + "." : "Requer confirmacao do Balanco Patrimonial Gerencial (RLP e PNC).",
                "Exige Balanco Patrimonial Gerencial confirmado.",
                le.statusConfiabilidadePatrimonial(), le.dependenciasPatrimoniaisFaltantes()));

        lista.add(new IndicadorDetalhadoDTO(
                "ENDIVIDAMENTO_GERAL", "Endividamento Geral", "ENDIVIDAMENTO", "P2",
                "Proporcao do Ativo Total que esta sendo financiada por capital de terceiros (curto e longo prazo).",
                "Endividamento Geral (%) = (Passivo Exigivel Total / Ativo Total) x 100",
                mapOf("passivoExigivelTotal", le.passivoExigivelTotal(), "ativoTotal", le.ativoTotal()),
                le.endividamentoGeralPercentual(), "%", periodo, "Balanco Patrimonial Gerencial", agora,
                le.endividamentoGeralPercentual() != null
                        ? "O capital de terceiros financia " + le.endividamentoGeralPercentual() + "% dos ativos da empresa."
                        : "Requer confirmacao do Balanco Patrimonial Gerencial.",
                "Nao pode ser calculado sem o Ativo Nao Circulante e Patrimonio Liquido.",
                le.statusConfiabilidadePatrimonial(), le.dependenciasPatrimoniaisFaltantes()));

        boolean roeBloqueadoPorPl = inv.roeRetornoSobrePatrimonioPercentual() == null
                && balanco != null
                && balanco.confirmadoGestor()
                && nvl(balanco.ativoTotal()).compareTo(BigDecimal.ZERO) > 0
                && nvl(balanco.patrimonioLiquidoTotal()).compareTo(BigDecimal.ZERO) <= 0;
        StatusConfiabilidadeIndicador statusRoe = inv.roeRetornoSobrePatrimonioPercentual() != null
                ? StatusConfiabilidadeIndicador.CALCULADO
                : (roeBloqueadoPorPl ? StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO : inv.statusConfiabilidadeRoaRoe());
        List<String> dependenciasRoe = roeBloqueadoPorPl
                ? List.of("Patrimonio Liquido positivo (> 0) necessario para calcular ROE.")
                : le.dependenciasPatrimoniaisFaltantes();

        lista.add(new IndicadorDetalhadoDTO(
                "ROE_RETORNO_PATRIMONIO_LIQUIDO", "Retorno sobre o Patrimonio Liquido (ROE)", "INVESTIMENTO", "P2",
                "Rentabilidade contábil gerada para os proprietarios/socios em relacao ao Patrimonio Liquido investido.",
                "ROE (%) = (Resultado Liquido DRE / Patrimonio Liquido Medio) x 100",
                mapOf("resultadoLiquidoDre", inv.resultadoLiquidoPeriodo(), "patrimonioLiquidoMedio", inv.patrimonioLiquidoMedio()),
                inv.roeRetornoSobrePatrimonioPercentual(), "%", periodo, "DRE Gerencial + Balanco Patrimonial Gerencial", agora,
                inv.roeRetornoSobrePatrimonioPercentual() != null
                        ? "ROE de " + inv.roeRetornoSobrePatrimonioPercentual() + "% no periodo."
                        : (roeBloqueadoPorPl
                                ? "Patrimonio Liquido nulo ou negativo (R$ " + scale2(nvl(balanco.patrimonioLiquidoTotal())) + "); calculo de ROE nao aplicavel."
                                : "Requer confirmacao do Patrimonio Liquido no Balanco Patrimonial Gerencial."),
                "Indicador contabil por competencia; nao deve ser confundido com fluxo de caixa livre.",
                statusRoe, dependenciasRoe));

        return lista;
    }

    public List<DiagnosticoAdministrativoItemDTO> construirDiagnosticosAdministrativos(
            String periodo,
            DreGerencialResponseDTO dre,
            RentabilidadePainelDTO rent,
            PontoEquilibrioPainelDTO pe,
            CapitalGiroPainelDTO cg,
            PrazosCiclosPainelDTO pc,
            LiquidezEndividamentoPainelDTO le,
            ParametroInteligenciaAdministrativa param,
            BalancoPatrimonialGerencialResponseDTO balanco) {
        List<DiagnosticoAdministrativoItemDTO> lista = new ArrayList<>();

        if (pe.pontoEquilibrioContabilReceita() != null
                && rent.receitaLiquidaTotal().compareTo(BigDecimal.ZERO) > 0
                && pe.pontoEquilibrioContabilReceita().compareTo(rent.receitaLiquidaTotal()) > 0) {
            BigDecimal deficit = scale2(pe.pontoEquilibrioContabilReceita().subtract(rent.receitaLiquidaTotal()));
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    "PONTO_EQUILIBRIO_ACIMA_FATURAMENTO", "CRITICO", "Ponto de Equilibrio Contabil (PEC)",
                    "PEC R$ " + pe.pontoEquilibrioContabilReceita() + " vs Receita Liquida R$ " + rent.receitaLiquidaTotal(),
                    periodo, "DRE Gerencial + Motor de Ponto de Equilibrio",
                    "O faturamento liquido atual ficou R$ " + deficit + " abaixo do Ponto de Equilibrio Contabil.",
                    "A operacao nao gerou margem de contribuicao suficiente para pagar a estrutura fixa da loja, acumulando prejuizo operacional.",
                    "Reduzir despesas fixas nao essenciais, revisar descontos comerciais ou ampliar o mix de produtos com maior margem de contribuicao.",
                    pe.statusConfiabilidade()));
        }

        if (rent.receitaLiquidaTotal().compareTo(BigDecimal.ZERO) > 0
                && rent.margemContribuicaoTotalPercentual().compareTo(param.getMargemContribuicaoMinimaPercentual()) < 0) {
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    "MARGEM_CONTRIBUICAO_INSUFICIENTE", "ALERTA", "Indice de Margem de Contribuicao (MC%)",
                    rent.margemContribuicaoTotalPercentual() + "% (Meta minima: " + scale2(param.getMargemContribuicaoMinimaPercentual()) + "%)",
                    periodo, "DRE Gerencial + Vendas PDV + Contas a Receber",
                    "A margem de contribuicao percentual esta abaixo do patamar minimo parametrizado para o segmento " + param.getSegmentoNegocio() + ".",
                    "Exige um volume de vendas excessivamente alto para cobrir os custos fixos e eleva o Ponto de Equilibrio.",
                    "Renegociar custo de aquisicao (CMV) com fornecedores, revisar taxas de maquininha/antecipacao e ajustar precos dos itens subprecificados.",
                    StatusConfiabilidadeIndicador.CALCULADO));
        }

        if (!rent.alertasAltoVolumeBaixaMargem().isEmpty()) {
            MargemContribuicaoItemDTO pior = rent.alertasAltoVolumeBaixaMargem().get(0);
            boolean negativa = pior.margemContribuicaoValor().compareTo(BigDecimal.ZERO) < 0;
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    negativa ? "PRODUTO_MARGEM_NEGATIVA" : "PRODUTO_ALTO_VOLUME_BAIXA_MARGEM",
                    negativa ? "CRITICO" : "ALERTA",
                    "Margem de Contribuicao por Produto (" + pior.nome() + ")",
                    "MC: R$ " + pior.margemContribuicaoValor() + " (" + pior.margemContribuicaoPercentual() + "%) | Fat.: " + pior.participacaoFaturamentoPercentual() + "%",
                    periodo, "Itens de Venda (ProdutoVenda) + Devolucoes + Custo Medio",
                    negativa
                            ? "O produto '" + pior.nome() + "' apresenta margem de contribuicao negativa após abater custo de reposicao, impostos e taxas."
                            : "O produto '" + pior.nome() + "' representa parcela relevante do faturamento (" + pior.participacaoFaturamentoPercentual() + "%), mas deixa baixa margem (" + pior.margemContribuicaoPercentual() + "%).",
                    negativa
                            ? "Quanto mais unidades deste item sao vendidas, maior o prejuizo acumulado pela loja."
                            : "Sensacao falsa de movimento: alto giro operacional com baixa geracao real de caixa e lucro.",
                    "Simular reajuste no Motor de Precificacao Inteligente (Lote 4.3) ou restringir descontos sobre este item.",
                    StatusConfiabilidadeIndicador.CALCULADO));
        }

        if (cg.riscoEfeitoTesoura() || cg.saldoTesourariaSt().compareTo(BigDecimal.ZERO) < 0) {
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    "CAPITAL_GIRO_COMPROMETIDO",
                    cg.riscoEfeitoTesoura() ? "CRITICO" : "ALERTA",
                    "Saldo de Tesouraria (ST) e NCG",
                    "ST: R$ " + cg.saldoTesourariaSt() + " | NCG: R$ " + cg.necessidadeCapitalGiroNcg() + " | CGL: R$ " + cg.capitalGiroLiquidoCgl(),
                    periodo, "Analise Dinamica do Capital de Giro (Estoque + CR + CP + Caixa)",
                    "A Necessidade de Capital de Giro (R$ " + cg.necessidadeCapitalGiroNcg() + ") supera o Capital de Giro Liquido (R$ " + cg.capitalGiroLiquidoCgl() + ").",
                    "O dinheiro da empresa esta retido em estoque (" + cg.percentualCapitalPresoEstoque() + "% do ACO) e clientes (" + cg.percentualCapitalPresoClientes() + "%), gerando dependencia de capital de terceiros ou antecipacao de recebiveis.",
                    "Reduzir compras de itens de baixo giro, encurtar parcelamentos concedidos e negociar prazos maiores com fornecedores.",
                    cg.statusConfiabilidadeNcg()));
        }

        if (pc.cicloFinanceiroDias() != null
                && pc.cicloFinanceiroDias().compareTo(param.getCicloFinanceiroMaximoDias()) > 0) {
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    "CICLO_FINANCEIRO_LONGO", "ALERTA", "Ciclo Financeiro (PME + PMR - PMP)",
                    pc.cicloFinanceiroDias() + " dias (Limite recomendado: " + param.getCicloFinanceiroMaximoDias() + " dias)",
                    periodo, "Estoque + Contas a Receber + Notas Fiscais de Entrada / Fornecedores",
                    "A empresa desembolsa o pagamento aos fornecedores " + pc.cicloFinanceiroDias() + " dias antes de recuperar o caixa nas vendas.",
                    "Qualquer crescimento nas vendas aumentara proporcionalmente a necessidade de caixa para bancar o hiato operacional.",
                    "Acelerar o giro do estoque (PME atual: " + pc.pmePrazoMedioEstocagemDias() + "d) ou alongar o prazo medio com fornecedores (PMP atual: " + pc.pmpPrazoMedioPagamentoDias() + "d).",
                    pc.statusConfiabilidadeCicloFinanceiro()));
        }

        if (pc.pmePrazoMedioEstocagemDias() != null
                && pc.pmePrazoMedioEstocagemDias().compareTo(param.getPmeMaximoDias()) > 0) {
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    "ESTOQUE_BAIXA_ROTATIVIDADE", "ALERTA", "Prazo Medio de Estocagem (PME)",
                    pc.pmePrazoMedioEstocagemDias() + " dias (Limite configurado: " + param.getPmeMaximoDias() + " dias)",
                    periodo, "Movimentacoes de Estoque + CMV da DRE",
                    "O tempo medio de permanencia das mercadorias em estoque excede o parametro operacional da loja.",
                    "Imobilizacao excessiva de capital de giro, risco de obsolescencia/perda e custo financeiro invisivel.",
                    "Promover campanhas direcionadas para itens parados respeitando o Preco Minimo de Equilibrio.",
                    pc.statusConfiabilidadePme()));
        }

        if (le.balancoPatrimonialConfirmado()) {
            if (balanco != null && !balanco.consistenteContabilmente()) {
                lista.add(new DiagnosticoAdministrativoItemDTO(
                        "BALANCO_PATRIMONIAL_DESBALANCEADO", "ALERTA", "Equilibrio Contabil do Balanco Patrimonial",
                        "Diferenca: R$ " + scale2(nvl(balanco.diferencaEquilibrioPatrimonial())) + " (Ativo != Passivo + PL)",
                        periodo, "Balanco Patrimonial Gerencial",
                        "O Balanco Patrimonial Gerencial confirmado apresenta divergencia entre o Ativo Total (R$ "
                                + balanco.ativoTotal() + ") e a soma Passivo Exigivel + Patrimonio Liquido (R$ "
                                + scale2(nvl(balanco.passivoExigivelTotal()).add(nvl(balanco.patrimonioLiquidoTotal()))) + ").",
                        "Indicadores patrimoniais (Liquidez, Endividamento, ROA, ROE) perdem fidedignidade se houver conta patrimonial omitida ou invertida.",
                        "Revisar os lancamentos na aba 'Balanco e Saude Patrimonial' (Imobilizado, Emprestimos e Lucros/Prejuizos Acumulados) ate zerar a diferenca de equilibrio.",
                        le.statusConfiabilidadePatrimonial()));
            }
            if (le.endividamentoGeralPercentual() != null
                    && le.endividamentoGeralPercentual().compareTo(param.getEndividamentoGeralMaximoPercentual()) > 0) {
                lista.add(new DiagnosticoAdministrativoItemDTO(
                        "ENDIVIDAMENTO_ELEVADO", "CRITICO", "Endividamento Geral",
                        le.endividamentoGeralPercentual() + "% (Limite: " + scale2(param.getEndividamentoGeralMaximoPercentual()) + "%)",
                        periodo, "Balanco Patrimonial Gerencial",
                        "Mais de " + le.endividamentoGeralPercentual() + "% dos ativos totais dependem de passivos exigiveis.",
                        "Aumento das despesas financeiras com juros na DRE (Linha 14) e perda de autonomia para novos investimentos.",
                        "Priorizar amortizacao das dividas mais caras e reter parte do lucro liquido para recompor o Patrimonio Liquido.",
                        le.statusConfiabilidadePatrimonial()));
            }
            if (le.liquidezCorrente() != null
                    && le.liquidezCorrente().compareTo(param.getLiquidezCorrenteMinima()) < 0) {
                lista.add(new DiagnosticoAdministrativoItemDTO(
                        "LIQUIDEZ_DETERIORANDO", "ALERTA", "Liquidez Corrente",
                        le.liquidezCorrente() + " (Minimo: " + scale2(param.getLiquidezCorrenteMinima()) + ")",
                        periodo, "Balanco Patrimonial Gerencial",
                        "O indice de Liquidez Corrente esta abaixo da margem de seguranca parametrizada para o curto prazo.",
                        "Pressao sobre a tesouraria em caso de inadimplencia de clientes ou queda sazonal nas vendas.",
                        "Preservar caixa liquido e evitar imobilizacoes ou distribuicoes extraordinarias no curto prazo.",
                        le.statusConfiabilidadePatrimonial()));
            }
        } else {
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    "DEPENDENCIA_BALANCO_PATRIMONIAL", "ALERTA", "Balanco Patrimonial Gerencial",
                    "DADOS_INSUFICIENTES (Pendente de confirmacao)", periodo, "Estrutura Patrimonial (Lote 4.6)",
                    "Os saldos operacionais de Caixa, Clientes, Estoque e Fornecedores ja foram integrados, mas faltam os dados patrimoniais estruturais (Imobilizado, Emprestimos e Patrimonio Liquido).",
                    "Os indicadores Liquidez Corrente, Seca, Geral, Endividamento e ROE permanecem bloqueados para evitar numeros falsos ou improvisados.",
                    "Preencher e confirmar a aba 'Balanco e Saude Patrimonial' com o Capital Social, Imobilizado e eventuais financiamentos da empresa.",
                    StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES));
        }

        DreLinhaDTO l5Receita = dre.linhas().stream().filter(l -> l.numeroLinha() == 5).findFirst().orElse(null);
        DreLinhaDTO l17Lucro = dre.linhas().stream().filter(l -> l.numeroLinha() == 17).findFirst().orElse(null);
        if (l5Receita != null && l17Lucro != null
                && l5Receita.analiseHorizontalPercentual() != null
                && l17Lucro.analiseHorizontalPercentual() != null
                && l5Receita.analiseHorizontalPercentual().compareTo(new BigDecimal("5.00")) > 0
                && l17Lucro.analiseHorizontalPercentual().compareTo(l5Receita.analiseHorizontalPercentual().subtract(new BigDecimal("5.00"))) < 0) {
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    "CRESCIMENTO_FATURAMENTO_SEM_RENTABILIDADE", "ALERTA", "Evolucao Receita Liquida vs Resultado Liquido",
                    "Receita +" + l5Receita.analiseHorizontalPercentual() + "% vs Resultado " + l17Lucro.analiseHorizontalPercentual() + "%",
                    periodo, "Analise Horizontal da DRE Gerencial",
                    "O faturamento cresceu em relacao ao periodo anterior, mas o lucro liquido nao acompanhou o mesmo ritmo.",
                    "Compressao de margens causada por aumento de CMV, descontos excessivos ou crescimento desproporcional das despesas.",
                    "Auditar a Analise Vertical da DRE e a matriz de rentabilidade por produto para estancar o vazamento de margem.",
                    StatusConfiabilidadeIndicador.CALCULADO));
        }

        if (lista.isEmpty() || lista.stream().allMatch(d -> "DEPENDENCIA_BALANCO_PATRIMONIAL".equals(d.codigoDiagnostico()))) {
            lista.add(new DiagnosticoAdministrativoItemDTO(
                    "OPERACAO_ECONOMICAMENTE_SAUDAVEL", "SAUDAVEL", "Visao Geral de Rentabilidade e Equilibrio",
                    "MC: " + rent.margemContribuicaoTotalPercentual() + "% | Lucro Liquido: R$ " + rent.resultadoLiquidoDre(),
                    periodo, "DRE Gerencial + Fluxo de Caixa + Motor de Indicadores",
                    "A empresa opera acima do Ponto de Equilibrio Contabil e com margem de contribuicao compativel com sua estrutura.",
                    "Geracao sustentavel de resultado economico e manutencao da capacidade operacional.",
                    "Avaliar oportunidades de investimento ou expansao utilizando o simulador de VPL/TIR e o excedente de reserva de caixa.",
                    StatusConfiabilidadeIndicador.CALCULADO));
        }

        return lista;
    }

    private BigDecimal calcularPaybackSimples(List<BigDecimal> fluxos) {
        if (fluxos == null || fluxos.size() < 2 || fluxos.get(0).compareTo(BigDecimal.ZERO) >= 0) {
            return null;
        }
        BigDecimal acumulado = fluxos.get(0);
        for (int t = 1; t < fluxos.size(); t++) {
            BigDecimal fc = nvl(fluxos.get(t));
            BigDecimal anterior = acumulado;
            acumulado = acumulado.add(fc);
            if (acumulado.compareTo(BigDecimal.ZERO) >= 0 && fc.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal fracao = anterior.abs().divide(fc, MC);
                return scale2(BigDecimal.valueOf(t - 1L).add(fracao));
            }
        }
        return null;
    }

    private BigDecimal calcularPaybackDescontado(List<BigDecimal> fluxos, BigDecimal taxaDecimal) {
        if (fluxos == null || fluxos.size() < 2 || fluxos.get(0).compareTo(BigDecimal.ZERO) >= 0) {
            return null;
        }
        BigDecimal umMaisTaxa = BigDecimal.ONE.add(taxaDecimal.max(BigDecimal.ZERO));
        BigDecimal fator = BigDecimal.ONE;
        BigDecimal acumulado = fluxos.get(0);
        for (int t = 1; t < fluxos.size(); t++) {
            fator = fator.multiply(umMaisTaxa, MC);
            BigDecimal fcDescontado = nvl(fluxos.get(t)).divide(fator, MC);
            BigDecimal anterior = acumulado;
            acumulado = acumulado.add(fcDescontado);
            if (acumulado.compareTo(BigDecimal.ZERO) >= 0 && fcDescontado.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal fracao = anterior.abs().divide(fcDescontado, MC);
                return scale2(BigDecimal.valueOf(t - 1L).add(fracao));
            }
        }
        return null;
    }
}
