package com.apexgestor.financeiro.indicadores;

import static com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.*;

import DTO.AdmCalcRequestDTO;
import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreIndicadoresResumoDTO;
import DTO.MargemContribuicaoItemDTO;
import DTO.PontoEquilibrioFilialCategoriaDTO;
import DTO.PontoEquilibrioPainelDTO;
import DTO.RentabilidadePainelDTO;
import Model.Categoria;
import Model.ContaReceber;
import Model.Despesa;
import Model.FinanceiroStatus;
import Model.GrupoDreGerencial;
import Model.ParametroInteligenciaAdministrativa;
import Model.Produto;
import Model.ProdutoVenda;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoDevolucao;
import Model.Venda;
import Model.VendaDevolucao;
import Model.VendaDevolucaoItem;
import Repository.VendaDevolucaoRepository;
import Repository.VendaRepository;
import Service.AdmCalcEngine;
import Service.DreGerencialService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.hibernate.Hibernate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/**
 * Calculos de Margem de Contribuicao (produto, categoria, filial) e
 * Pontos de Equilibrio Contabil (PEC), Financeiro (PEF) e Economico (PEE).
 */
@Component
public class RentabilidadePontoEquilibrioCalculator {

    private final DreGerencialService dreGerencialService;
    private final AdmCalcEngine admCalcEngine;
    private final VendaRepository vendaRepository;
    private final VendaDevolucaoRepository vendaDevolucaoRepository;

    public RentabilidadePontoEquilibrioCalculator(
            DreGerencialService dreGerencialService,
            AdmCalcEngine admCalcEngine,
            VendaRepository vendaRepository,
            VendaDevolucaoRepository vendaDevolucaoRepository) {
        this.dreGerencialService = dreGerencialService;
        this.admCalcEngine = admCalcEngine;
        this.vendaRepository = vendaRepository;
        this.vendaDevolucaoRepository = vendaDevolucaoRepository;
    }

    public ResultadoRentabilidadeCalculada calcularRentabilidade(
            Long empresaId,
            Long currentFilialId,
            List<Long> filiaisEscopo,
            LocalDate inicio,
            LocalDate fim,
            DreGerencialResponseDTO dre,
            ParametroInteligenciaAdministrativa param,
            DadosOperacionaisEscopo dadosEscopo) {
        DreIndicadoresResumoDTO ind = dre.indicadores();
        BigDecimal receitaBrutaTotal = scale2(nvl(ind.receitaBruta()));
        BigDecimal deducoesTributosVendasTotal = scale2(nvl(ind.deducoesTotais()));
        BigDecimal receitaLiquidaTotal = scale2(nvl(ind.receitaLiquida()));
        BigDecimal cmvTotal = scale2(nvl(ind.cmv()));
        BigDecimal despesasVariaveisDre = scale2(nvl(ind.despesasVariaveis()));

        Set<Long> crComTaxaJaNaDre = identificarCrComTaxaContabilizadaDre(filiaisEscopo, inicio, fim, dadosEscopo);
        Map<Long, BigDecimal> taxasCartaoPorVenda = new HashMap<>();
        Map<Long, BigDecimal> taxasCartaoPendentesPorFilial = new HashMap<>();
        Map<Long, BigDecimal> taxasCartaoTotaisPorFilial = new HashMap<>();
        BigDecimal taxasCartaoPendentesNaoNaDre = BigDecimal.ZERO;
        BigDecimal taxasCartaoTotaisPeriodo = BigDecimal.ZERO;

        for (Long fId : filiaisEscopo) {
            for (ContaReceber cr : dadosEscopo.contasReceberPorFilial().getOrDefault(fId, List.of())) {
                if (cr.getStatus() == FinanceiroStatus.CANCELADO || cr.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                LocalDate comp = cr.getDataCompetencia() != null ? cr.getDataCompetencia()
                        : (cr.getDataEmissao() != null ? cr.getDataEmissao() : cr.getVencimento());
                if (comp == null || comp.isBefore(inicio) || comp.isAfter(fim)) {
                    continue;
                }
                BigDecimal taxaTitulo = nvl(cr.getValorTaxa()).add(nvl(cr.getTaxaAntecipacao()));
                if (taxaTitulo.compareTo(BigDecimal.ZERO) > 0) {
                    taxasCartaoTotaisPeriodo = taxasCartaoTotaisPeriodo.add(taxaTitulo);
                    taxasCartaoTotaisPorFilial.merge(fId, taxaTitulo, BigDecimal::add);
                    if (cr.getVendaId() != null) {
                        taxasCartaoPorVenda.merge(cr.getVendaId(), taxaTitulo, BigDecimal::add);
                    }
                    if (!crComTaxaJaNaDre.contains(cr.getIdContaReceber())) {
                        taxasCartaoPendentesNaoNaDre = taxasCartaoPendentesNaoNaDre.add(taxaTitulo);
                        taxasCartaoPendentesPorFilial.merge(fId, taxaTitulo, BigDecimal::add);
                    }
                }
            }
        }

        BigDecimal custosDespesasVariaveisTotais = scale2(
                cmvTotal.add(despesasVariaveisDre).add(taxasCartaoPendentesNaoNaDre));
        BigDecimal margemContribuicaoTotalValor = scale2(receitaLiquidaTotal.subtract(custosDespesasVariaveisTotais));
        BigDecimal margemContribuicaoTotalPercentual = calcPercent(margemContribuicaoTotalValor, receitaLiquidaTotal);
        if (margemContribuicaoTotalPercentual == null) {
            margemContribuicaoTotalPercentual = ZERO;
        }

        List<Venda> vendasPeriodo = carregarVendasFinalizadasPeriodo(empresaId, filiaisEscopo, inicio, fim);
        Map<String, DevolucaoAcumuladaItem> devolucoesPorVendaProduto = carregarDevolucoesPeriodo(
                empresaId, filiaisEscopo, inicio, fim);

        BigDecimal tributosVendasDre = extrairValorLinhaDre(dre, 4);
        BigDecimal baseAposDevolucaoDesconto = receitaBrutaTotal
                .subtract(extrairValorLinhaDre(dre, 2))
                .subtract(extrairValorLinhaDre(dre, 3))
                .max(BigDecimal.ZERO);
        BigDecimal aliquotaTributoEfetivaDre = baseAposDevolucaoDesconto.compareTo(BigDecimal.ZERO) > 0
                ? tributosVendasDre.divide(baseAposDevolucaoDesconto, MC)
                : BigDecimal.ZERO;

        BigDecimal taxasJaNaDre = taxasCartaoTotaisPeriodo.subtract(taxasCartaoPendentesNaoNaDre).max(BigDecimal.ZERO);
        BigDecimal outrasVariaveisRateio = despesasVariaveisDre.subtract(taxasJaNaDre).max(BigDecimal.ZERO);
        BigDecimal taxaOutrasVariaveisSobreReceitaLiquida = receitaLiquidaTotal.compareTo(BigDecimal.ZERO) > 0
                ? outrasVariaveisRateio.divide(receitaLiquidaTotal, MC)
                : BigDecimal.ZERO;

        Map<Long, AcumuladorRentabilidade> porProdutoMap = new LinkedHashMap<>();
        Map<Long, AcumuladorRentabilidade> porCategoriaMap = new LinkedHashMap<>();

        for (Venda v : vendasPeriodo) {
            if (v.getItens() == null || v.getItens().isEmpty()) {
                continue;
            }
            BigDecimal somaBrutaItensVenda = BigDecimal.ZERO;
            for (ProdutoVenda pv : v.getItens()) {
                BigDecimal brutoItem = pv.getPrecoTotal() != null
                        ? pv.getPrecoTotal()
                        : nvl(pv.getPrecoUnitario()).multiply(nvl(pv.getQuantidade()));
                somaBrutaItensVenda = somaBrutaItensVenda.add(brutoItem);
            }
            BigDecimal descontoVenda = nvl(v.getDesconto());
            BigDecimal taxaCartaoVenda = nvl(taxasCartaoPorVenda.get(v.getIdVenda()));

            for (ProdutoVenda pv : v.getItens()) {
                Produto p = pv.getProduto();
                if (p == null) {
                    continue;
                }
                Long prodId = p.getIdProduto();
                String chaveDev = v.getIdVenda() + ":" + prodId;
                DevolucaoAcumuladaItem dev = devolucoesPorVendaProduto.get(chaveDev);
                BigDecimal qtdDev = dev == null ? BigDecimal.ZERO : nvl(dev.quantidade());
                BigDecimal valorDev = dev == null ? BigDecimal.ZERO : dev.valorBruto();

                BigDecimal qtdLiquida = nvl(pv.getQuantidade()).subtract(qtdDev).max(BigDecimal.ZERO);
                BigDecimal brutoItem = pv.getPrecoTotal() != null
                        ? pv.getPrecoTotal()
                        : nvl(pv.getPrecoUnitario()).multiply(nvl(pv.getQuantidade()));
                BigDecimal pesoItemNaVenda = somaBrutaItensVenda.compareTo(BigDecimal.ZERO) > 0
                        ? brutoItem.divide(somaBrutaItensVenda, MC)
                        : BigDecimal.ZERO;

                BigDecimal descontoItem = descontoVenda.multiply(pesoItemNaVenda, MC);
                BigDecimal baseTributavelItem = brutoItem.subtract(valorDev).subtract(descontoItem).max(BigDecimal.ZERO);
                BigDecimal tributoItem = baseTributavelItem.multiply(aliquotaTributoEfetivaDre, MC);
                BigDecimal deducoesItem = valorDev.add(descontoItem).add(tributoItem);
                BigDecimal receitaLiquidaItem = brutoItem.subtract(deducoesItem).max(BigDecimal.ZERO);

                BigDecimal custoUnit = pv.getCustoUnitario() != null && pv.getCustoUnitario().compareTo(BigDecimal.ZERO) > 0
                        ? pv.getCustoUnitario()
                        : nvl(p.getCusto());
                BigDecimal cmvItem = custoUnit.multiply(qtdLiquida, MC);
                BigDecimal taxaCartaoItem = taxaCartaoVenda.multiply(pesoItemNaVenda, MC);
                BigDecimal comissaoFreteItem = receitaLiquidaItem.multiply(taxaOutrasVariaveisSobreReceitaLiquida, MC);

                Categoria cat = p.getCategoria();
                Long catId = cat != null ? cat.getIdCategoria() : -1L;
                String catNome = cat != null && cat.getDescricao() != null ? cat.getDescricao() : "Sem Categoria";

                AcumuladorRentabilidade accProd = porProdutoMap.computeIfAbsent(prodId, id -> new AcumuladorRentabilidade(
                        "PRODUTO", id, p.getCodigoInterno() != null ? p.getCodigoInterno() : "PROD-" + id, p.getDescricao(), catNome));
                accProd.acumular(qtdLiquida, brutoItem, deducoesItem, receitaLiquidaItem, cmvItem, taxaCartaoItem, comissaoFreteItem, BigDecimal.ZERO);

                AcumuladorRentabilidade accCat = porCategoriaMap.computeIfAbsent(catId, id -> new AcumuladorRentabilidade(
                        "CATEGORIA", id, "CAT-" + (id > 0 ? id : "GERAL"), catNome, catNome));
                accCat.acumular(qtdLiquida, brutoItem, deducoesItem, receitaLiquidaItem, cmvItem, taxaCartaoItem, comissaoFreteItem, BigDecimal.ZERO);
            }
        }

        BigDecimal metaMcPct = nvl(param.getMargemContribuicaoMinimaPercentual());
        List<MargemContribuicaoItemDTO> listaProdutos = porProdutoMap.values().stream()
                .map(a -> a.toDto(receitaLiquidaTotal, margemContribuicaoTotalValor, metaMcPct))
                .sorted(Comparator.comparing(MargemContribuicaoItemDTO::receitaLiquida).reversed())
                .toList();

        List<MargemContribuicaoItemDTO> listaCategorias = porCategoriaMap.values().stream()
                .map(a -> a.toDto(receitaLiquidaTotal, margemContribuicaoTotalValor, metaMcPct))
                .sorted(Comparator.comparing(MargemContribuicaoItemDTO::margemContribuicaoValor).reversed())
                .toList();

        List<MargemContribuicaoItemDTO> alertasAltoVolume = listaProdutos.stream()
                .filter(i -> "VOLUME_ALTO_BAIXA_MARGEM".equals(i.classificacaoRentabilidade())
                        || "MARGEM_CRITICA_OU_NEGATIVA".equals(i.classificacaoRentabilidade()))
                .toList();

        Map<Long, BigDecimal> despesasFixasPorFilial = new LinkedHashMap<>();
        List<MargemContribuicaoItemDTO> listaFiliais = construirRentabilidadePorFilial(
                empresaId, currentFilialId, filiaisEscopo, inicio, fim, dre,
                receitaLiquidaTotal, margemContribuicaoTotalValor, metaMcPct,
                taxasCartaoPendentesPorFilial, taxasCartaoTotaisPorFilial, despesasFixasPorFilial);

        RentabilidadePainelDTO painel = new RentabilidadePainelDTO(
                receitaBrutaTotal,
                deducoesTributosVendasTotal,
                receitaLiquidaTotal,
                cmvTotal,
                despesasVariaveisDre,
                scale2(taxasCartaoTotaisPeriodo),
                custosDespesasVariaveisTotais,
                margemContribuicaoTotalValor,
                margemContribuicaoTotalPercentual,
                scale2(nvl(ind.despesasFixas())),
                scale2(nvl(ind.resultadoOperacional())),
                scale2(nvl(ind.resultadoLiquidoGerencial())),
                scale2(nvl(ind.margemLiquidaPercentual())),
                listaProdutos,
                listaCategorias,
                listaFiliais,
                alertasAltoVolume);
        return new ResultadoRentabilidadeCalculada(painel, despesasFixasPorFilial, scale2(taxasCartaoPendentesNaoNaDre));
    }

    private List<MargemContribuicaoItemDTO> construirRentabilidadePorFilial(
            Long empresaId,
            Long currentFilialId,
            List<Long> filiaisEscopo,
            LocalDate inicio,
            LocalDate fim,
            DreGerencialResponseDTO dreEscopo,
            BigDecimal receitaLiquidaEmpresa,
            BigDecimal mcTotalEmpresa,
            BigDecimal metaMcPct,
            Map<Long, BigDecimal> taxasCartaoPendentesPorFilial,
            Map<Long, BigDecimal> taxasCartaoTotaisPorFilial,
            Map<Long, BigDecimal> despesasFixasPorFilial) {
        List<MargemContribuicaoItemDTO> resultado = new ArrayList<>();
        for (Long fId : filiaisEscopo) {
            DreGerencialResponseDTO dreFilial;
            if (filiaisEscopo.size() == 1
                    && dreEscopo != null
                    && !dreEscopo.consolidadoEmpresa()
                    && Objects.equals(dreEscopo.filialId(), fId)) {
                dreFilial = dreEscopo;
            } else {
                DreGerencialService.FiltroDreRequest filtroFilial = new DreGerencialService.FiltroDreRequest(
                        "PERSONALIZADO", null, null, null, null, inicio, fim, false, null, null, null, null, fId, false);
                dreFilial = dreGerencialService.apurarDre(filtroFilial, empresaId, currentFilialId);
            }
            DreIndicadoresResumoDTO ind = dreFilial.indicadores();
            despesasFixasPorFilial.put(fId, scale2(nvl(ind.despesasFixas())));

            BigDecimal recBruta = scale2(nvl(ind.receitaBruta()));
            BigDecimal ded = scale2(nvl(ind.deducoesTotais()));
            BigDecimal recLiq = scale2(nvl(ind.receitaLiquida()));
            BigDecimal cmv = scale2(nvl(ind.cmv()));
            BigDecimal varDre = scale2(nvl(ind.despesasVariaveis()));
            BigDecimal taxasPendentesFilial = scale2(taxasCartaoPendentesPorFilial.getOrDefault(fId, BigDecimal.ZERO));
            BigDecimal taxasTotaisFilial = scale2(taxasCartaoTotaisPorFilial.getOrDefault(fId, BigDecimal.ZERO));
            BigDecimal varTotal = scale2(cmv.add(varDre).add(taxasPendentesFilial));
            BigDecimal outrasVariaveisFilial = scale2(varDre.add(taxasPendentesFilial).subtract(taxasTotaisFilial).max(BigDecimal.ZERO));
            BigDecimal mcVal = scale2(recLiq.subtract(varTotal));
            BigDecimal mcPct = defaultedPercent(calcPercent(mcVal, recLiq));
            BigDecimal partFat = defaultedPercent(calcPercent(recLiq, receitaLiquidaEmpresa));
            BigDecimal partMc = defaultedPercent(calcPercent(mcVal, mcTotalEmpresa));

            String classif = classificarItemRentabilidade(recLiq, mcVal, mcPct, partFat, metaMcPct);
            String rec = gerarRecomendacaoRentabilidade(dreFilial.filialNome(), classif, mcPct, metaMcPct);

            resultado.add(new MargemContribuicaoItemDTO(
                    "FILIAL", fId, "FIL-" + fId, dreFilial.filialNome(), "Filial Operacional",
                    ZERO, recBruta, ded, recLiq, cmv, taxasTotaisFilial, outrasVariaveisFilial,
                    ZERO, varTotal, mcVal, mcPct, ZERO, partFat, partMc, classif, rec));
        }
        return resultado;
    }

    public PontoEquilibrioPainelDTO calcularPontoEquilibrio(
            LocalDate inicio,
            LocalDate fim,
            ResultadoRentabilidadeCalculada rentCalc,
            DreGerencialResponseDTO dre,
            BalancoPatrimonialGerencialResponseDTO balanco,
            ParametroInteligenciaAdministrativa param) {
        RentabilidadePainelDTO rentabilidade = rentCalc.painel();
        BigDecimal receitaLiquida = rentabilidade.receitaLiquidaTotal();
        BigDecimal mcTotal = rentabilidade.margemContribuicaoTotalValor();
        BigDecimal custosFixosContabeis = rentabilidade.custosDespesasFixasTotais();

        BigDecimal depreciacaoBalanco = balanco != null ? nvl(balanco.depreciacaoAmortizacaoPeriodo()) : BigDecimal.ZERO;
        BigDecimal depreciacaoDre = extrairDepreciacaoDaDre(dre);
        BigDecimal depreciacaoNaoDesembolsavel = scale2(depreciacaoBalanco.max(depreciacaoDre));

        BigDecimal amortizacaoPrincipal = scale2(balanco != null ? nvl(balanco.amortizacaoPrincipalDividaPeriodo()) : BigDecimal.ZERO);

        BigDecimal desembolsosFixosFinanceiros = scale2(
                custosFixosContabeis.subtract(depreciacaoNaoDesembolsavel).max(BigDecimal.ZERO).add(amortizacaoPrincipal));

        BigDecimal capitalInvestido = nvl(param.getCapitalInvestidoReferencia()).compareTo(BigDecimal.ZERO) > 0
                ? param.getCapitalInvestidoReferencia()
                : (balanco != null && balanco.confirmadoGestor() && nvl(balanco.patrimonioLiquidoTotal()).compareTo(BigDecimal.ZERO) > 0
                        ? balanco.patrimonioLiquidoTotal()
                        : BigDecimal.ZERO);
        capitalInvestido = scale2(capitalInvestido);

        long diasPeriodo = Math.max(1L, ChronoUnit.DAYS.between(inicio, fim) + 1);
        BigDecimal fatorMeses = BigDecimal.valueOf(diasPeriodo).divide(TRINTA, MC);
        BigDecimal taxaRetornoPeriodoPct = scale4(nvl(param.getRetornoMinimoMensalPercentual()).multiply(fatorMeses, MC));
        BigDecimal remuneracaoMinimaCapital = scale2(
                capitalInvestido.multiply(taxaRetornoPeriodoPct, MC).divide(CEM, MC));

        BigDecimal qtdTotalMix = rentabilidade.porProduto().stream()
                .map(MargemContribuicaoItemDTO::quantidadeVendidaLiquida)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal precoMedioMix = qtdTotalMix.compareTo(BigDecimal.ZERO) > 0
                ? scale2(receitaLiquida.divide(qtdTotalMix, MC))
                : null;
        BigDecimal mcUnitariaMediaMix = qtdTotalMix.compareTo(BigDecimal.ZERO) > 0
                ? scale2(mcTotal.divide(qtdTotalMix, MC))
                : null;

        String metodologia = "PEC = Custos e Despesas Fixas Contabeis / Indice de Margem de Contribuicao (IMC = MC / Receita Liquida). "
                + "PEF = (Custos Fixos Contabeis - Depreciacao/Amortizacao Nao Desembolsavel + Amortizacao do Principal de Dividas) / IMC. "
                + "PEE = (Custos Fixos Contabeis + Remuneracao Minima do Capital Investido) / IMC.";

        if (receitaLiquida.compareTo(BigDecimal.ZERO) <= 0 || mcTotal.compareTo(BigDecimal.ZERO) <= 0) {
            StatusConfiabilidadeIndicador status = receitaLiquida.compareTo(BigDecimal.ZERO) == 0 && custosFixosContabeis.compareTo(BigDecimal.ZERO) == 0
                    ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                    : StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO;
            return new PontoEquilibrioPainelDTO(
                    receitaLiquida, mcTotal, null, rentabilidade.margemContribuicaoTotalPercentual(),
                    scale2(qtdTotalMix), precoMedioMix, mcUnitariaMediaMix, custosFixosContabeis,
                    depreciacaoNaoDesembolsavel, amortizacaoPrincipal, desembolsosFixosFinanceiros,
                    capitalInvestido, scale2(taxaRetornoPeriodoPct), remuneracaoMinimaCapital,
                    null, null, null, null, null, null, null, null, null,
                    metodologia, status, List.of(), List.of());
        }

        BigDecimal imcDecimal = mcTotal.divide(receitaLiquida, MC);
        BigDecimal imcPercentual = scale2(imcDecimal.multiply(CEM, MC));

        Map<String, BigDecimal> calcPec = admCalcEngine.calculate(new AdmCalcRequestDTO(
                null, null, receitaLiquida, rentabilidade.cmvTotal(), custosFixosContabeis,
                ZERO, custosFixosContabeis, rentabilidade.custosDespesasVariaveisTotais(),
                mcUnitariaMediaMix != null && mcUnitariaMediaMix.compareTo(BigDecimal.ZERO) > 0 ? mcUnitariaMediaMix : null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                "PERCENTUAL"));

        BigDecimal pecReceita = scale2(calcPec.getOrDefault("pontoEquilibrioReceita", custosFixosContabeis.divide(imcDecimal, MC)));
        BigDecimal pecUnidades = mcUnitariaMediaMix != null && mcUnitariaMediaMix.compareTo(BigDecimal.ZERO) > 0
                ? scale2(custosFixosContabeis.divide(mcUnitariaMediaMix, MC))
                : null;

        BigDecimal pefReceita = scale2(desembolsosFixosFinanceiros.divide(imcDecimal, MC));
        BigDecimal pefUnidades = mcUnitariaMediaMix != null && mcUnitariaMediaMix.compareTo(BigDecimal.ZERO) > 0
                ? scale2(desembolsosFixosFinanceiros.divide(mcUnitariaMediaMix, MC))
                : null;

        BigDecimal numeradorPee = custosFixosContabeis.add(remuneracaoMinimaCapital);
        BigDecimal peeReceita = scale2(numeradorPee.divide(imcDecimal, MC));
        BigDecimal peeUnidades = mcUnitariaMediaMix != null && mcUnitariaMediaMix.compareTo(BigDecimal.ZERO) > 0
                ? scale2(numeradorPee.divide(mcUnitariaMediaMix, MC))
                : null;

        BigDecimal margemSegurancaValor = scale2(receitaLiquida.subtract(pecReceita));
        BigDecimal margemSegurancaPct = calcPercent(margemSegurancaValor, receitaLiquida);

        BigDecimal despFinNaDre = somarDespesasNaLinhaPorGrupo(dre, 14, GrupoDreGerencial.DESPESA_FINANCEIRA);
        BigDecimal resultadoOperacionalConsistente = scale2(
                rentabilidade.resultadoOperacionalDre()
                        .subtract(despFinNaDre)
                        .subtract(nvl(rentCalc.taxasCartaoPendentesNaoNaDre())));
        BigDecimal gao = resultadoOperacionalConsistente.compareTo(BigDecimal.ZERO) > 0
                ? scale2(mcTotal.divide(resultadoOperacionalConsistente, MC))
                : null;

        List<PontoEquilibrioFilialCategoriaDTO> pePorFilial = new ArrayList<>();
        for (MargemContribuicaoItemDTO f : rentabilidade.porFilial()) {
            BigDecimal fixoRealFilial = rentCalc.despesasFixasPorFilial().get(f.referenciaId());
            pePorFilial.add(calcularPeEscopo(
                    "FILIAL", f, fixoRealFilial, receitaLiquida, custosFixosContabeis,
                    desembolsosFixosFinanceiros, remuneracaoMinimaCapital));
        }

        List<PontoEquilibrioFilialCategoriaDTO> pePorCategoria = new ArrayList<>();
        for (MargemContribuicaoItemDTO c : rentabilidade.porCategoria()) {
            pePorCategoria.add(calcularPeEscopo(
                    "CATEGORIA", c, null, receitaLiquida, custosFixosContabeis,
                    desembolsosFixosFinanceiros, remuneracaoMinimaCapital));
        }

        return new PontoEquilibrioPainelDTO(
                receitaLiquida, mcTotal, imcDecimal.setScale(4, RoundingMode.HALF_UP), imcPercentual,
                scale2(qtdTotalMix), precoMedioMix, mcUnitariaMediaMix, custosFixosContabeis,
                depreciacaoNaoDesembolsavel, amortizacaoPrincipal, desembolsosFixosFinanceiros,
                capitalInvestido, scale2(taxaRetornoPeriodoPct), remuneracaoMinimaCapital,
                pecReceita, pecUnidades, pefReceita, pefUnidades, peeReceita, peeUnidades,
                margemSegurancaValor, margemSegurancaPct, gao, metodologia,
                StatusConfiabilidadeIndicador.CALCULADO, pePorFilial, pePorCategoria);
    }

    private PontoEquilibrioFilialCategoriaDTO calcularPeEscopo(
            String tipoEscopo,
            MargemContribuicaoItemDTO item,
            BigDecimal fixosReaisItem,
            BigDecimal receitaLiquidaTotal,
            BigDecimal fixosContabeisTotal,
            BigDecimal fixosFinanceirosTotal,
            BigDecimal remuneracaoMinimaCapitalTotal) {
        BigDecimal recItem = nvl(item.receitaLiquida());
        BigDecimal mcItem = nvl(item.margemContribuicaoValor());
        BigDecimal pesoReceita = receitaLiquidaTotal.compareTo(BigDecimal.ZERO) > 0
                ? recItem.divide(receitaLiquidaTotal, MC)
                : BigDecimal.ZERO;

        BigDecimal fixoAlocado;
        BigDecimal finAlocado;
        BigDecimal peeAlocado;
        if (fixosReaisItem != null) {
            fixoAlocado = scale2(fixosReaisItem);
            BigDecimal deltaFinSobreFixo = fixosFinanceirosTotal.subtract(fixosContabeisTotal).multiply(pesoReceita, MC);
            finAlocado = scale2(fixosReaisItem.add(deltaFinSobreFixo).max(BigDecimal.ZERO));
            peeAlocado = scale2(fixosReaisItem.add(remuneracaoMinimaCapitalTotal.multiply(pesoReceita, MC)));
        } else {
            fixoAlocado = scale2(fixosContabeisTotal.multiply(pesoReceita, MC));
            finAlocado = scale2(fixosFinanceirosTotal.multiply(pesoReceita, MC));
            peeAlocado = scale2(fixosContabeisTotal.add(remuneracaoMinimaCapitalTotal).multiply(pesoReceita, MC));
        }

        if (recItem.compareTo(BigDecimal.ZERO) <= 0 || mcItem.compareTo(BigDecimal.ZERO) <= 0) {
            return new PontoEquilibrioFilialCategoriaDTO(
                    tipoEscopo, item.referenciaId(), item.nome(), recItem, mcItem,
                    nvl(item.margemContribuicaoPercentual()), fixoAlocado,
                    null, null, null, null, "DADOS_INSUFICIENTES");
        }

        BigDecimal imcItem = mcItem.divide(recItem, MC);
        BigDecimal pec = scale2(fixoAlocado.divide(imcItem, MC));
        BigDecimal pef = scale2(finAlocado.divide(imcItem, MC));
        BigDecimal pee = scale2(peeAlocado.divide(imcItem, MC));
        BigDecimal msPct = calcPercent(recItem.subtract(pec), recItem);

        String situacao = recItem.compareTo(pec) > 0
                ? "ACIMA_DO_EQUILIBRIO"
                : (recItem.compareTo(pec) == 0 ? "NO_EQUILIBRIO" : "ABAIXO_DO_EQUILIBRIO");

        return new PontoEquilibrioFilialCategoriaDTO(
                tipoEscopo, item.referenciaId(), item.nome(), recItem, mcItem,
                nvl(item.margemContribuicaoPercentual()), fixoAlocado, pec, pef, pee, msPct, situacao);
    }

    private Set<Long> identificarCrComTaxaContabilizadaDre(
            List<Long> filiaisEscopo, LocalDate inicio, LocalDate fim, DadosOperacionaisEscopo dadosEscopo) {
        Set<Long> ids = new HashSet<>();
        for (Long fId : filiaisEscopo) {
            for (Despesa d : dadosEscopo.despesasPorFilial().getOrDefault(fId, List.of())) {
                if (d.getStatus() == 0 || d.getDescricao() == null || !d.getDescricao().startsWith(TAG_TAXA_DEDUZIDA_ORIGEM)) {
                    continue;
                }
                LocalDate comp = d.getDataCompetencia() != null ? d.getDataCompetencia() : d.getDataVencimento();
                if (comp != null && !comp.isBefore(inicio) && !comp.isAfter(fim)) {
                    int start = TAG_TAXA_DEDUZIDA_ORIGEM.length();
                    int endColon = d.getDescricao().indexOf(':', start);
                    int endBracket = d.getDescricao().indexOf(']', start);
                    int end = (endColon > start && endColon < endBracket) ? endColon : endBracket;
                    if (end > start) {
                        try {
                            ids.add(Long.parseLong(d.getDescricao().substring(start, end).trim()));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        }
        return ids;
    }

    private List<Venda> carregarVendasFinalizadasPeriodo(
            Long empresaId, List<Long> filiaisEscopo, LocalDate inicio, LocalDate fim) {
        LocalDateTime iniTime = inicio.atStartOfDay();
        LocalDateTime fimTime = fim.atTime(LocalTime.MAX);
        List<Venda> resultado = new ArrayList<>();
        for (Long fId : filiaisEscopo) {
            Specification<Venda> spec = (root, query, cb) -> cb.and(
                    cb.equal(root.get("empresaId"), empresaId),
                    cb.equal(root.get("filialId"), fId),
                    cb.greaterThanOrEqualTo(root.get("dataVenda"), iniTime),
                    cb.lessThanOrEqualTo(root.get("dataVenda"), fimTime));
            for (Venda v : vendaRepository.findAll(spec)) {
                if (!STATUS_VENDA_FINALIZADA.contains(v.getStatusOperacional())) {
                    continue;
                }
                if (v.getItens() != null) {
                    Hibernate.initialize(v.getItens());
                    for (ProdutoVenda pv : v.getItens()) {
                        if (pv.getProduto() != null) {
                            Hibernate.initialize(pv.getProduto());
                            if (pv.getProduto().getCategoria() != null) {
                                Hibernate.initialize(pv.getProduto().getCategoria());
                            }
                        }
                    }
                }
                resultado.add(v);
            }
        }
        return resultado;
    }

    private record DevolucaoAcumuladaItem(BigDecimal quantidade, BigDecimal valorBruto) {
    }

    private Map<String, DevolucaoAcumuladaItem> carregarDevolucoesPeriodo(
            Long empresaId, List<Long> filiaisEscopo, LocalDate inicio, LocalDate fim) {
        LocalDateTime iniTime = inicio.atStartOfDay();
        LocalDateTime fimTime = fim.atTime(LocalTime.MAX);
        Map<String, DevolucaoAcumuladaItem> mapa = new HashMap<>();
        for (Long fId : filiaisEscopo) {
            for (VendaDevolucao dev : vendaDevolucaoRepository.findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(empresaId, fId, iniTime, fimTime)) {
                if (dev.getTipo() == TipoDevolucao.TROCA || dev.getItens() == null) {
                    continue;
                }
                for (VendaDevolucaoItem item : dev.getItens()) {
                    if (dev.getVendaOriginalId() == null || item.getProdutoOriginalId() == null) {
                        continue;
                    }
                    String chave = dev.getVendaOriginalId() + ":" + item.getProdutoOriginalId();
                    BigDecimal qtdItem = nvl(item.getQuantidade());
                    BigDecimal val = nvl(item.getValorUnitario()).multiply(qtdItem, MC);
                    mapa.merge(chave, new DevolucaoAcumuladaItem(qtdItem, val),
                            (a, b) -> new DevolucaoAcumuladaItem(a.quantidade().add(b.quantidade()), a.valorBruto().add(b.valorBruto())));
                }
            }
        }
        return mapa;
    }

    private static final class AcumuladorRentabilidade {
        private final String tipoAgrupamento;
        private final Long referenciaId;
        private final String codigo;
        private final String nome;
        private final String categoriaNome;
        private BigDecimal quantidade = BigDecimal.ZERO;
        private BigDecimal receitaBruta = BigDecimal.ZERO;
        private BigDecimal deducoes = BigDecimal.ZERO;
        private BigDecimal receitaLiquida = BigDecimal.ZERO;
        private BigDecimal cmv = BigDecimal.ZERO;
        private BigDecimal taxasCartao = BigDecimal.ZERO;
        private BigDecimal comissoesFretes = BigDecimal.ZERO;
        private BigDecimal outrasVariaveis = BigDecimal.ZERO;

        private AcumuladorRentabilidade(String tipoAgrupamento, Long referenciaId, String codigo, String nome, String categoriaNome) {
            this.tipoAgrupamento = tipoAgrupamento;
            this.referenciaId = referenciaId;
            this.codigo = codigo;
            this.nome = nome;
            this.categoriaNome = categoriaNome;
        }

        private void acumular(
                BigDecimal qtd, BigDecimal bruto, BigDecimal ded, BigDecimal liq,
                BigDecimal cmvItem, BigDecimal taxaCartao, BigDecimal comissaoFrete, BigDecimal outraVar) {
            this.quantidade = this.quantidade.add(qtd);
            this.receitaBruta = this.receitaBruta.add(bruto);
            this.deducoes = this.deducoes.add(ded);
            this.receitaLiquida = this.receitaLiquida.add(liq);
            this.cmv = this.cmv.add(cmvItem);
            this.taxasCartao = this.taxasCartao.add(taxaCartao);
            this.comissoesFretes = this.comissoesFretes.add(comissaoFrete);
            this.outrasVariaveis = this.outrasVariaveis.add(outraVar);
        }

        private MargemContribuicaoItemDTO toDto(
                BigDecimal receitaLiquidaGlobal, BigDecimal mcTotalGlobal, BigDecimal metaMcPct) {
            BigDecimal recLiq = scale2Static(receitaLiquida);
            BigDecimal varTotal = scale2Static(cmv.add(taxasCartao).add(comissoesFretes).add(outrasVariaveis));
            BigDecimal mcVal = scale2Static(recLiq.subtract(varTotal));
            BigDecimal mcPct = recLiq.compareTo(BigDecimal.ZERO) > 0
                    ? scale2Static(mcVal.divide(recLiq, MC).multiply(CEM, MC))
                    : ZERO;
            BigDecimal mcUnit = quantidade.compareTo(BigDecimal.ZERO) > 0
                    ? scale2Static(mcVal.divide(quantidade, MC))
                    : ZERO;
            BigDecimal partFat = receitaLiquidaGlobal.compareTo(BigDecimal.ZERO) > 0
                    ? scale2Static(recLiq.divide(receitaLiquidaGlobal, MC).multiply(CEM, MC))
                    : ZERO;
            BigDecimal partMc = mcTotalGlobal.compareTo(BigDecimal.ZERO) > 0
                    ? scale2Static(mcVal.divide(mcTotalGlobal, MC).multiply(CEM, MC))
                    : ZERO;

            String classif = classificarItemRentabilidade(recLiq, mcVal, mcPct, partFat, metaMcPct);
            String rec = gerarRecomendacaoRentabilidade(nome, classif, mcPct, metaMcPct);

            return new MargemContribuicaoItemDTO(
                    tipoAgrupamento, referenciaId, codigo, nome, categoriaNome,
                    scale2Static(quantidade), scale2Static(receitaBruta), scale2Static(deducoes),
                    recLiq, scale2Static(cmv), scale2Static(taxasCartao),
                    scale2Static(comissoesFretes), scale2Static(outrasVariaveis),
                    varTotal, mcVal, mcPct, mcUnit, partFat, partMc, classif, rec);
        }

        private static BigDecimal scale2Static(BigDecimal v) {
            return v == null ? ZERO : v.setScale(2, RoundingMode.HALF_UP);
        }
    }

    private static String classificarItemRentabilidade(
            BigDecimal recLiq, BigDecimal mcVal, BigDecimal mcPct, BigDecimal partFat, BigDecimal metaMcPct) {
        if (recLiq.compareTo(BigDecimal.ZERO) <= 0) {
            return "SEM_MOVIMENTACAO";
        }
        if (mcVal.compareTo(BigDecimal.ZERO) < 0 || mcPct.compareTo(new BigDecimal("5.00")) < 0) {
            return "MARGEM_CRITICA_OU_NEGATIVA";
        }
        boolean altoVolume = partFat.compareTo(new BigDecimal("20.00")) >= 0;
        boolean boaMargem = mcPct.compareTo(metaMcPct) >= 0;
        if (altoVolume && !boaMargem) {
            return "VOLUME_ALTO_BAIXA_MARGEM";
        }
        if (altoVolume && boaMargem) {
            return "ESTRELA_ALTA_CONTRIBUICAO";
        }
        return boaMargem ? "MARGEM_SAUDAVEL_BAIXO_VOLUME" : "BAIXO_VOLUME_E_BAIXA_MARGEM";
    }

    private static String gerarRecomendacaoRentabilidade(
            String nome, String classif, BigDecimal mcPct, BigDecimal metaMcPct) {
        return switch (classif) {
            case "MARGEM_CRITICA_OU_NEGATIVA" ->
                    "Urgente: revisar preco de venda e custo de reposicao de '" + nome + "' (MC atual: " + mcPct + "%).";
            case "VOLUME_ALTO_BAIXA_MARGEM" ->
                    "Atencao: '" + nome + "' possui bom giro, mas margem de contribuicao (" + mcPct + "%) abaixo da meta (" + metaMcPct.setScale(2, RoundingMode.HALF_UP) + "%). Pequeno ajuste de preco ou custo gerara forte ganho no caixa.";
            case "BAIXO_VOLUME_E_BAIXA_MARGEM" ->
                    "Monitorar: '" + nome + "' possui baixo giro e margem (" + mcPct + "%) abaixo da meta (" + metaMcPct.setScale(2, RoundingMode.HALF_UP) + "%). Avaliar reposicionamento de preco, substituicao de fornecedor ou descontinuacao do mix.";
            case "ESTRELA_ALTA_CONTRIBUICAO" ->
                    "Destaque positivo: '" + nome + "' combina volume relevante e margem saudavel (" + mcPct + "%). Garanta disponibilidade de estoque.";
            case "MARGEM_SAUDAVEL_BAIXO_VOLUME" ->
                    "Oportunidade comercial: '" + nome + "' entrega excelente margem (" + mcPct + "%). Estimule a venda no PDV.";
            default -> "Sem movimentacao relevante no periodo.";
        };
    }
}
