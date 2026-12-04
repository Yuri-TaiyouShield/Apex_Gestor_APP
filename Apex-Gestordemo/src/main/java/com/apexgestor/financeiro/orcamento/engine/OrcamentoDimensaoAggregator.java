package com.apexgestor.financeiro.orcamento.engine;

import DTO.DreGerencialResponseDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.OrcamentoComparativoLinhaDTO;
import DTO.OrcamentoDimensaoResumoDTO;
import DTO.OrcamentoSerieMensalDTO;
import Model.CentroCusto;
import Model.GrupoDreGerencial;
import Model.OrcamentoEmpresarial;
import Model.OrcamentoItem;
import Model.PlanoContasGerencial;
import Service.EstrategiaContextoFinanceiroService;
import com.apexgestor.financeiro.orcamento.engine.OrcamentoArvoreComparativaCalculator.OrcamentoBuckets;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Agregador dimensional (Grupo DRE, Centro de Custo, Filial e Serie Mensal) do orcamento empresarial.
 */
@Component
public class OrcamentoDimensaoAggregator {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter MES_ROTULO = DateTimeFormatter.ofPattern("MMM/yy", PT_BR);

    private final OrcamentoRealizadoComprometidoExtractor extractor;
    private final OrcamentoArvoreComparativaCalculator arvoreCalculator;

    public OrcamentoDimensaoAggregator() {
        this(new OrcamentoRealizadoComprometidoExtractor(), new OrcamentoArvoreComparativaCalculator());
    }

    @Autowired
    public OrcamentoDimensaoAggregator(
            OrcamentoRealizadoComprometidoExtractor extractor,
            OrcamentoArvoreComparativaCalculator arvoreCalculator) {
        this.extractor = extractor;
        this.arvoreCalculator = arvoreCalculator;
    }

    public record OrcamentoFilialMeta(Long id, String nome) {
    }

    public List<OrcamentoDimensaoResumoDTO> calcularResumoPorGrupoDre(
            List<OrcamentoComparativoLinhaDTO> folhas) {
        Map<GrupoDreGerencial, List<OrcamentoComparativoLinhaDTO>> porGrupo = new EnumMap<>(GrupoDreGerencial.class);
        for (OrcamentoComparativoLinhaDTO f : folhas) {
            if (f.valorOrcado().compareTo(BigDecimal.ZERO) == 0
                    && f.valorRealizado().compareTo(BigDecimal.ZERO) == 0
                    && f.valorComprometidoEmAberto().compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            porGrupo.computeIfAbsent(f.grupoDre(), ignored -> new ArrayList<>()).add(f);
        }

        List<OrcamentoDimensaoResumoDTO> lista = new ArrayList<>();
        for (Map.Entry<GrupoDreGerencial, List<OrcamentoComparativoLinhaDTO>> entry : porGrupo.entrySet()) {
            GrupoDreGerencial grupo = entry.getKey();
            boolean isReceita = grupo == GrupoDreGerencial.RECEITA_BRUTA
                    || grupo == GrupoDreGerencial.RECEITA_FINANCEIRA
                    || grupo == GrupoDreGerencial.OUTRAS_RECEITAS;

            BigDecimal orc = BigDecimal.ZERO;
            BigDecimal real = BigDecimal.ZERO;
            BigDecimal comp = BigDecimal.ZERO;
            BigDecimal proj = BigDecimal.ZERO;
            for (OrcamentoComparativoLinhaDTO l : entry.getValue()) {
                orc = orc.add(l.valorOrcado());
                real = real.add(l.valorRealizado());
                comp = comp.add(l.valorComprometidoTotal());
                proj = proj.add(l.valorProjetado());
            }
            lista.add(montarDimensaoResumo(
                    null,
                    grupo.name(),
                    rotuloGrupoDre(grupo),
                    isReceita ? "RECEITA" : "DESPESA",
                    extractor.scale2(orc),
                    extractor.scale2(real),
                    extractor.scale2(comp),
                    extractor.scale2(proj),
                    isReceita));
        }
        return lista;
    }

    public List<OrcamentoDimensaoResumoDTO> calcularResumoPorCentroCusto(
            List<OrcamentoItem> itensFiltrados,
            Map<Long, CentroCusto> centrosPorId,
            Map<Long, PlanoContasGerencial> contasPorId,
            Long empresaId,
            Long currentFilialId,
            Long filialEscopoCalculo,
            boolean consolidadoEfetivo,
            Long centroCustoFiltroId,
            LocalDate inicio,
            LocalDate fim,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida,
            EstrategiaContextoFinanceiroService contexto) {
        Map<Long, List<OrcamentoItem>> itensPorCc = new LinkedHashMap<>();
        for (OrcamentoItem item : itensFiltrados) {
            if (item.getCentroCustoId() == null) {
                continue;
            }
            itensPorCc.computeIfAbsent(item.getCentroCustoId(), ignored -> new ArrayList<>()).add(item);
        }
        if (centroCustoFiltroId != null) {
            itensPorCc.putIfAbsent(centroCustoFiltroId, List.of());
        }

        List<OrcamentoDimensaoResumoDTO> out = new ArrayList<>();
        for (Map.Entry<Long, List<OrcamentoItem>> entry : itensPorCc.entrySet()) {
            Long ccId = entry.getKey();
            CentroCusto cc = centrosPorId.get(ccId);
            String codigo = cc != null ? cc.getCodigo() : "CC-" + ccId;
            String nome = cc != null ? cc.getNome() : "Centro de Custo #" + ccId;

            OrcamentoBuckets bCc = arvoreCalculator.somarBuckets(entry.getValue(), contasPorId, Map.of());
            BigDecimal recCcOrc = bCc.recBrutaOrc().add(bCc.recFinOrc()).add(bCc.outRecOrc());
            BigDecimal despCcOrc = bCc.cmvOrc().add(bCc.dedOrc()).add(bCc.totalDespesasOrc());

            DreGerencialResponseDTO dreCc = contexto.apurarDrePeriodo(
                    empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, ccId, inicio, fim);
            FluxoCaixaPainelResponseDTO fcCc = contexto.consultarFluxoCaixaPeriodo(
                    empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, ccId, inicio, fim);
            BigDecimal compExtraCc = extractor.somarComprometidoDespesaExtraCompetencia(fcCc, inicio, fim, ccId, contasPorId);
            BigDecimal totalDespRealCc = extractor.scale2(extractor.somarDespesasReaisDre(dreCc));

            boolean temRec = recCcOrc.compareTo(BigDecimal.ZERO) > 0;
            boolean temDesp = despCcOrc.compareTo(BigDecimal.ZERO) > 0;

            String tipoInterp;
            boolean interpretacaoPositivaMaior;
            BigDecimal orcado;
            BigDecimal realizado;
            BigDecimal compTotal;
            BigDecimal proj;

            if (temRec && !temDesp) {
                tipoInterp = "RECEITA";
                interpretacaoPositivaMaior = true;
                orcado = extractor.scale2(recCcOrc);
                realizado = extractor.scale2(dreCc.indicadores().receitaLiquida()
                        .add(extractor.extrairValorPorGrupoDre(dreCc, GrupoDreGerencial.RECEITA_FINANCEIRA))
                        .add(extractor.extrairValorPorGrupoDre(dreCc, GrupoDreGerencial.OUTRAS_RECEITAS)));
                compTotal = realizado;
                proj = arvoreCalculator.calcularValorProjetado(
                        orcado, realizado, BigDecimal.ZERO, true, periodoFuturo, periodoEncerrado, fracaoDecorrida);
            } else if (temRec && temDesp) {
                tipoInterp = "RESULTADO_LIQUIDO";
                interpretacaoPositivaMaior = true;
                orcado = extractor.scale2(bCc.lucroOrc());
                realizado = extractor.scale2(dreCc.indicadores().resultadoLiquidoGerencial());
                compTotal = extractor.scale2(totalDespRealCc.add(compExtraCc));
                proj = arvoreCalculator.calcularValorProjetado(
                        orcado, realizado, BigDecimal.ZERO, true, periodoFuturo, periodoEncerrado, fracaoDecorrida);
            } else {
                tipoInterp = "DESPESA";
                interpretacaoPositivaMaior = false;
                orcado = extractor.scale2(bCc.cmvOrc().add(bCc.totalDespesasOrc()));
                realizado = extractor.scale2(dreCc.indicadores().cmv().add(totalDespRealCc));
                compTotal = extractor.scale2(realizado.add(compExtraCc));
                proj = arvoreCalculator.calcularValorProjetado(
                        orcado, realizado, compExtraCc, false, periodoFuturo, periodoEncerrado, fracaoDecorrida);
            }

            out.add(montarDimensaoResumo(
                    ccId,
                    codigo,
                    nome,
                    tipoInterp,
                    orcado,
                    realizado,
                    compTotal,
                    proj,
                    interpretacaoPositivaMaior));
        }
        return out;
    }

    public List<OrcamentoDimensaoResumoDTO> calcularResumoPorFilial(
            OrcamentoEmpresarial orcamento,
            List<OrcamentoItem> itensVersao,
            Map<Long, String> nomesFiliais,
            Map<Long, PlanoContasGerencial> contasPorId,
            Map<Long, CentroCusto> centrosPorId,
            Long empresaId,
            Long currentFilialId,
            Long filialEscopoCalculo,
            boolean consolidadoEfetivo,
            Long centroCustoFiltroId,
            LocalDate inicio,
            LocalDate fim,
            boolean periodoFuturo,
            boolean periodoEncerrado,
            BigDecimal fracaoDecorrida,
            EstrategiaContextoFinanceiroService contexto) {
        Set<Long> filiaisAlocadas = new LinkedHashSet<>();
        for (OrcamentoItem it : itensVersao) {
            Long f = it.getFilialAlocacaoId() != null ? it.getFilialAlocacaoId() : orcamento.getFilialId();
            if (consolidadoEfetivo || Objects.equals(f, filialEscopoCalculo)) {
                filiaisAlocadas.add(f);
            }
        }
        if (filiaisAlocadas.isEmpty()) {
            filiaisAlocadas.add(filialEscopoCalculo != null ? filialEscopoCalculo : orcamento.getFilialId());
        }

        CentroCusto ccFiltro = centroCustoFiltroId == null ? null : centrosPorId.get(centroCustoFiltroId);
        List<OrcamentoDimensaoResumoDTO> out = new ArrayList<>();
        for (Long fId : filiaisAlocadas) {
            List<OrcamentoItem> itensFilial = new ArrayList<>();
            for (OrcamentoItem it : itensVersao) {
                Long itemFilial = it.getFilialAlocacaoId() != null ? it.getFilialAlocacaoId() : orcamento.getFilialId();
                if (!Objects.equals(itemFilial, fId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(it.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                itensFilial.add(it);
            }
            OrcamentoBuckets bFilial = arvoreCalculator.somarBuckets(itensFilial, contasPorId, Map.of());
            BigDecimal lucroOrc = extractor.scale2(bFilial.lucroOrc());

            boolean ccPertenceOutraFilial = ccFiltro != null && ccFiltro.getFilialId() != null
                    && !Objects.equals(ccFiltro.getFilialId(), fId);
            DreGerencialResponseDTO dreFilial = ccPertenceOutraFilial
                    ? contexto.dreVazia(inicio, fim, empresaId, fId)
                    : contexto.apurarDrePeriodo(
                            empresaId, currentFilialId, fId, false, centroCustoFiltroId, inicio, fim);
            BigDecimal compExtraFilial = ccPertenceOutraFilial
                    ? ZERO
                    : extractor.somarComprometidoDespesaExtraCompetencia(
                            contexto.consultarFluxoCaixaPeriodo(
                                    empresaId, currentFilialId, fId, false, centroCustoFiltroId, inicio, fim),
                            inicio, fim, centroCustoFiltroId, contasPorId);

            BigDecimal lucroReal = extractor.scale2(dreFilial.indicadores().resultadoLiquidoGerencial());
            BigDecimal proj = arvoreCalculator.calcularValorProjetado(
                    lucroOrc, lucroReal, BigDecimal.ZERO, true, periodoFuturo, periodoEncerrado, fracaoDecorrida);
            BigDecimal totalDespRealF = extractor.scale2(extractor.somarDespesasReaisDre(dreFilial));

            out.add(montarDimensaoResumo(
                    fId,
                    "F" + fId,
                    nomesFiliais.getOrDefault(fId, "Filial #" + fId),
                    "RESULTADO_LIQUIDO",
                    lucroOrc,
                    lucroReal,
                    extractor.scale2(totalDespRealF.add(compExtraFilial)),
                    proj,
                    true));
        }
        return out;
    }

    public List<OrcamentoSerieMensalDTO> calcularSerieMensal(
            OrcamentoEmpresarial orcamento,
            List<OrcamentoItem> itensFiltrados,
            Map<Long, PlanoContasGerencial> contasPorId,
            Map<Long, Set<String>> confirmadasPorFilial,
            FluxoCaixaPainelResponseDTO fluxoPeriodo,
            Long empresaId,
            Long currentFilialId,
            Long filialEscopoCalculo,
            boolean consolidadoEfetivo,
            Long centroCustoFiltroId,
            LocalDate hoje,
            EstrategiaContextoFinanceiroService contexto) {
        List<OrcamentoSerieMensalDTO> serie = new ArrayList<>();
        int ano = orcamento.getAnoReferencia();
        Long filialEncerramentoRef = filialEscopoCalculo != null ? filialEscopoCalculo : orcamento.getFilialId();
        for (int mes = orcamento.getMesInicio(); mes <= orcamento.getMesFim(); mes++) {
            YearMonth ym = YearMonth.of(ano, mes);
            String comp = ym.toString();
            LocalDate iniMes = ym.atDay(1);
            LocalDate fimMes = ym.atEndOfMonth();

            List<OrcamentoItem> itensMes = new ArrayList<>();
            for (OrcamentoItem it : itensFiltrados) {
                if (comp.equals(it.getCompetenciaAnoMes())) {
                    itensMes.add(it);
                }
            }
            OrcamentoBuckets bMes = arvoreCalculator.somarBuckets(itensMes, contasPorId, Map.of());

            DreGerencialResponseDTO dreMes = contexto.apurarDrePeriodo(
                    empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, centroCustoFiltroId, iniMes, fimMes);
            var ind = dreMes.indicadores();
            BigDecimal recOrc = extractor.scale2(bMes.recLiqOrc());
            BigDecimal recReal = extractor.scale2(ind.receitaLiquida());
            BigDecimal despOrc = extractor.scale2(bMes.totalDespesasOrc());
            BigDecimal despReal = extractor.scale2(extractor.somarDespesasReaisDre(dreMes));
            BigDecimal lucroOrc = extractor.scale2(bMes.lucroOrc());
            BigDecimal lucroReal = extractor.scale2(ind.resultadoLiquidoGerencial());
            BigDecimal compExtraMes = extractor.somarComprometidoDespesaExtraCompetencia(
                    fluxoPeriodo, iniMes, fimMes, centroCustoFiltroId, contasPorId);

            boolean mesFuturo = hoje.isBefore(iniMes);
            boolean mesEncerrado = hoje.isAfter(fimMes);
            BigDecimal fracaoMes = arvoreCalculator.calcularFracaoDecorrida(iniMes, fimMes, hoje);
            BigDecimal lucroProj = arvoreCalculator.calcularValorProjetado(
                    lucroOrc, lucroReal, BigDecimal.ZERO, true, mesFuturo, mesEncerrado, fracaoMes);

            serie.add(new OrcamentoSerieMensalDTO(
                    comp,
                    ym.format(MES_ROTULO),
                    contexto.isCompetenciaEncerradaComCache(filialEncerramentoRef, ym, confirmadasPorFilial),
                    recOrc,
                    recReal,
                    despOrc,
                    despReal,
                    extractor.scale2(despReal.add(compExtraMes)),
                    lucroOrc,
                    lucroReal,
                    lucroProj));
        }
        return serie;
    }

    public List<OrcamentoItem> filtrarItens(
            List<OrcamentoItem> itens,
            Long orcamentoFilialId,
            Long filialEscopoCalculo,
            boolean consolidadoEfetivo,
            Long centroCustoFiltroId) {
        List<OrcamentoItem> filtrados = new ArrayList<>();
        for (OrcamentoItem it : itens) {
            if (!consolidadoEfetivo && filialEscopoCalculo != null) {
                Long itemFilial = it.getFilialAlocacaoId() != null ? it.getFilialAlocacaoId() : orcamentoFilialId;
                if (!Objects.equals(itemFilial, filialEscopoCalculo)) {
                    continue;
                }
            }
            if (centroCustoFiltroId != null && !Objects.equals(it.getCentroCustoId(), centroCustoFiltroId)) {
                continue;
            }
            filtrados.add(it);
        }
        return filtrados;
    }

    public List<PlanoContasGerencial> resolverPlanoReferencia(
            Map<Long, PlanoContasGerencial> contasPorId,
            Long filialPadraoId) {
        Map<String, PlanoContasGerencial> porCodigo = new LinkedHashMap<>();
        List<PlanoContasGerencial> daFilialPadrao = contasPorId.values().stream()
                .filter(c -> Objects.equals(c.getFilialId(), filialPadraoId))
                .sorted(Comparator.comparing(PlanoContasGerencial::getOrdemExibicao, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(PlanoContasGerencial::getCodigo, Comparator.nullsLast(String::compareTo)))
                .toList();
        for (PlanoContasGerencial c : daFilialPadrao) {
            porCodigo.putIfAbsent(c.getCodigo(), c);
        }
        for (PlanoContasGerencial c : contasPorId.values()) {
            porCodigo.putIfAbsent(c.getCodigo(), c);
        }
        return new ArrayList<>(porCodigo.values());
    }

    public List<OrcamentoFilialMeta> resolverFiliaisMetas(
            Long empresaId,
            Long currentFilialId,
            EstrategiaContextoFinanceiroService contexto) {
        return contexto.listarFiliaisAtivas(empresaId, currentFilialId).stream()
                .map(f -> new OrcamentoFilialMeta(f.idFilial(), f.nome()))
                .toList();
    }

    private OrcamentoDimensaoResumoDTO montarDimensaoResumo(
            Long id,
            String codigo,
            String nome,
            String tipoInterpretacao,
            BigDecimal orcado,
            BigDecimal realizado,
            BigDecimal comprometidoTotal,
            BigDecimal projetado,
            boolean isReceitaOuResultado) {
        BigDecimal desvioAbs = extractor.scale2(realizado.subtract(orcado));
        BigDecimal desvioPct = extractor.percentualVariacao(realizado, orcado);
        BigDecimal saldo = extractor.scale2(isReceitaOuResultado ? realizado.subtract(orcado) : orcado.subtract(realizado));
        BigDecimal pctExec = extractor.percentualSeguro(realizado, orcado);
        String classificacao = arvoreCalculator.classificarDesvioPorNatureza(isReceitaOuResultado, orcado, realizado);
        return new OrcamentoDimensaoResumoDTO(
                id, codigo, nome, tipoInterpretacao, orcado, realizado, comprometidoTotal,
                projetado, desvioAbs, desvioPct, saldo, pctExec, classificacao);
    }

    private String rotuloGrupoDre(GrupoDreGerencial g) {
        return switch (g) {
            case RECEITA_BRUTA -> "Receita Bruta";
            case DEVOLUCOES_CANCELAMENTOS -> "Devolucoes e Cancelamentos";
            case DESCONTOS_CONCEDIDOS -> "Descontos Concedidos";
            case TRIBUTOS_SOBRE_VENDAS -> "Tributos sobre Vendas";
            case CMV -> "CMV - Custo Mercadorias";
            case DESPESA_COMERCIAL -> "Despesas Comerciais";
            case DESPESA_ADMINISTRATIVA -> "Despesas Administrativas";
            case DESPESA_OPERACIONAL -> "Despesas Operacionais";
            case DESPESA_PESSOAL -> "Despesas com Pessoal";
            case DESPESA_INFRAESTRUTURA -> "Despesas de Infraestrutura";
            case DESPESA_FINANCEIRA -> "Despesas Financeiras";
            case RECEITA_FINANCEIRA -> "Receitas Financeiras";
            case OUTRAS_RECEITAS -> "Outras Receitas";
            case OUTRAS_DESPESAS -> "Outras Despesas";
            case TRIBUTOS_SOBRE_LUCRO -> "Tributos sobre Lucro";
            case NAO_APLICAVEL_DRE -> "Investimentos / Outros";
        };
    }
}
