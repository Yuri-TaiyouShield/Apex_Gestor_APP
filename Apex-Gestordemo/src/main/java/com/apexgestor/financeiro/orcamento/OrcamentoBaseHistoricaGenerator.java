package com.apexgestor.financeiro.orcamento;

import DTO.DreContaDetalheDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLinhaDTO;
import DTO.OrcamentoFilialOpcaoDTO;
import DTO.OrcamentoItemInputDTO;
import Model.CentroCusto;
import Model.OrcamentoEmpresarial;
import Model.OrcamentoItem;
import Model.PlanoContasGerencial;
import Model.TipoPeriodicidadeOrcamento;
import Repository.CentroCustoRepository;
import Service.EstrategiaContextoFinanceiroService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Gerador de base orcamentaria historica a partir da DRE de competencia e resolucao de periodos.
 */
@Component
public class OrcamentoBaseHistoricaGenerator {

    private final EstrategiaContextoFinanceiroService contextoService;
    private final CentroCustoRepository centroCustoRepository;

    public OrcamentoBaseHistoricaGenerator(
            EstrategiaContextoFinanceiroService contextoService,
            CentroCustoRepository centroCustoRepository) {
        this.contextoService = contextoService;
        this.centroCustoRepository = centroCustoRepository;
    }

    public record PeriodoOrcamento(
            int ano,
            int mesInicio,
            int mesFim,
            LocalDate dataInicio,
            LocalDate dataFim) {
    }

    public PeriodoOrcamento resolverPeriodo(
            TipoPeriodicidadeOrcamento periodicidade,
            Integer ano,
            Integer periodoRef) {
        if (periodicidade == TipoPeriodicidadeOrcamento.MENSAL) {
            int mes = periodoRef != null ? periodoRef : LocalDate.now().getMonthValue();
            if (mes < 1 || mes > 12) {
                throw new IllegalArgumentException("Para periodicidade MENSAL, informe o mes de 1 a 12.");
            }
            YearMonth ym = YearMonth.of(ano, mes);
            return new PeriodoOrcamento(ano, mes, mes, ym.atDay(1), ym.atEndOfMonth());
        }
        if (periodicidade == TipoPeriodicidadeOrcamento.TRIMESTRAL) {
            int trim = periodoRef != null ? periodoRef : ((LocalDate.now().getMonthValue() - 1) / 3) + 1;
            if (trim < 1 || trim > 4) {
                throw new IllegalArgumentException("Para periodicidade TRIMESTRAL, informe o trimestre de 1 a 4.");
            }
            int mesIni = ((trim - 1) * 3) + 1;
            int mesFim = mesIni + 2;
            return new PeriodoOrcamento(
                    ano,
                    mesIni,
                    mesFim,
                    YearMonth.of(ano, mesIni).atDay(1),
                    YearMonth.of(ano, mesFim).atEndOfMonth());
        }
        return new PeriodoOrcamento(
                ano,
                1,
                12,
                LocalDate.of(ano, 1, 1),
                LocalDate.of(ano, 12, 31));
    }

    public List<OrcamentoItemInputDTO> gerarItensBaseHistorica(
            OrcamentoEmpresarial orc,
            int anoHistorico,
            BigDecimal percentualAjuste,
            Long empresaId,
            Long currentFilialId) {
        BigDecimal fator = BigDecimal.ONE;
        if (percentualAjuste != null) {
            fator = BigDecimal.ONE.add(percentualAjuste.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP));
        }

        List<Long> filiaisAlvo = orc.isEscopoMultifilial()
                ? contextoService.listarFiliaisAtivas(empresaId, orc.getFilialId()).stream()
                        .map(OrcamentoFilialOpcaoDTO::idFilial)
                        .toList()
                : List.of(orc.getFilialId());
        CentroCusto ccPadrao = orc.getCentroCustoPadraoId() != null
                ? centroCustoRepository.findById(orc.getCentroCustoPadraoId()).orElse(null)
                : null;

        List<OrcamentoItemInputDTO> gerados = new ArrayList<>();
        for (int mes = orc.getMesInicio(); mes <= orc.getMesFim(); mes++) {
            YearMonth ymHist = YearMonth.of(anoHistorico, mes);
            YearMonth ymAlvo = YearMonth.of(orc.getAnoReferencia(), mes);
            for (Long fId : filiaisAlvo) {
                if (contextoService.isCompetenciaEncerrada(empresaId, fId, ymAlvo)) {
                    continue;
                }
                Long ccDreFiltro = ccPadrao != null && Objects.equals(ccPadrao.getFilialId(), fId)
                        ? ccPadrao.getIdCentroCusto()
                        : null;
                DreGerencialResponseDTO dreMes = contextoService.apurarDrePeriodo(
                        empresaId,
                        currentFilialId,
                        fId,
                        false,
                        ccDreFiltro,
                        ymHist.atDay(1),
                        ymHist.atEndOfMonth());
                if (dreMes.linhas() == null) {
                    continue;
                }
                for (DreLinhaDTO linha : dreMes.linhas()) {
                    boolean sinalizada = "+/-".equals(linha.sinalDemonstracao());
                    if (linha.contas() != null) {
                        adicionarFolhasBaseHistorica(
                                linha.contas(), sinalizada, ymAlvo.toString(),
                                fId,
                                ccDreFiltro, fator, gerados);
                    }
                }
            }
        }
        return gerados;
    }

    public List<OrcamentoItemInputDTO> mesclarItensBaseHistorica(
            OrcamentoEmpresarial orc,
            List<OrcamentoItem> anteriores,
            List<OrcamentoItemInputDTO> gerados,
            boolean substituirAbertas,
            Long empresaId,
            Long currentFilialId) {
        Map<Long, String> nomesFiliais = contextoService.mapaNomesFiliais(empresaId, currentFilialId);
        Map<Long, PlanoContasGerencial> contasPorId = contextoService.carregarContasPorId(empresaId, nomesFiliais.keySet());
        Map<Long, Set<String>> confirmadasPorFilial = contextoService.carregarCompetenciasConfirmadasPorFilial(
                empresaId, nomesFiliais.keySet());

        Map<String, OrcamentoItemInputDTO> mapa = new LinkedHashMap<>();
        for (OrcamentoItem it : anteriores) {
            Long fAloc = it.getFilialAlocacaoId() != null ? it.getFilialAlocacaoId() : orc.getFilialId();
            boolean compFechada = contextoService.isCompetenciaEncerradaComCache(
                    fAloc, contextoService.parseCompetencia(it.getCompetenciaAnoMes()), confirmadasPorFilial);
            if (substituirAbertas && !compFechada) {
                continue;
            }
            PlanoContasGerencial c = contasPorId.get(it.getPlanoContaId());
            String contaChave = c != null && c.getCodigo() != null ? c.getCodigo() : String.valueOf(it.getPlanoContaId());
            String chave = it.getFilialAlocacaoChave() + "|" + contaChave + "|"
                    + it.getCentroCustoChave() + "|" + it.getCompetenciaAnoMes();
            mapa.put(chave, new OrcamentoItemInputDTO(
                    it.getPlanoContaId(),
                    it.getCentroCustoId(),
                    it.getFilialAlocacaoId(),
                    it.getCompetenciaAnoMes(),
                    it.getValorOrcado(),
                    it.getObservacao()));
        }
        for (OrcamentoItemInputDTO g : gerados) {
            long fChave = g.filialAlocacaoId() == null ? 0L : g.filialAlocacaoId();
            long ccChave = g.centroCustoId() == null ? 0L : g.centroCustoId();
            PlanoContasGerencial c = contasPorId.get(g.planoContaId());
            String contaChave = c != null && c.getCodigo() != null ? c.getCodigo() : String.valueOf(g.planoContaId());
            String chave = fChave + "|" + contaChave + "|" + ccChave + "|" + g.competenciaAnoMes();
            mapa.putIfAbsent(chave, g);
        }
        return new ArrayList<>(mapa.values());
    }

    private void adicionarFolhasBaseHistorica(
            List<DreContaDetalheDTO> contas,
            boolean sinalizada,
            String compAlvo,
            Long filialAlocId,
            Long centroCustoId,
            BigDecimal fator,
            List<OrcamentoItemInputDTO> out) {
        for (DreContaDetalheDTO c : contas) {
            boolean hasFilhas = c.filhas() != null && !c.filhas().isEmpty();
            if (hasFilhas || c.sintetica()) {
                if (hasFilhas) {
                    adicionarFolhasBaseHistorica(
                            c.filhas(), sinalizada, compAlvo, filialAlocId, centroCustoId, fator, out);
                }
                continue;
            }
            if (c.idPlanoConta() == null || c.idPlanoConta() <= 0) {
                continue;
            }
            BigDecimal val = c.valor() == null ? BigDecimal.ZERO : c.valor();
            if (sinalizada && val.compareTo(BigDecimal.ZERO) < 0) {
                val = val.negate();
            }
            BigDecimal ajustado = val.max(BigDecimal.ZERO).multiply(fator).setScale(2, RoundingMode.HALF_UP);
            if (ajustado.compareTo(BigDecimal.ZERO) > 0) {
                out.add(new OrcamentoItemInputDTO(
                        c.idPlanoConta(),
                        centroCustoId,
                        filialAlocId,
                        compAlvo,
                        ajustado,
                        "Base gerada pela DRE historica"));
            }
        }
    }
}
