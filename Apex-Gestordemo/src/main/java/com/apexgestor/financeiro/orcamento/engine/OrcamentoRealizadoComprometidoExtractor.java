package com.apexgestor.financeiro.orcamento.engine;

import DTO.DreContaDetalheDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLinhaDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.FluxoCaixaPrevistoItemDTO;
import Model.GrupoDreGerencial;
import Model.NaturezaContaGerencial;
import Model.PlanoContasGerencial;
import Model.TipoContaGerencial;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Extrator de realizado (DRE por competencia) e comprometimento de caixa por conta gerencial.
 */
@Component
public class OrcamentoRealizadoComprometidoExtractor {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal CEM = new BigDecimal("100");

    public Map<Long, BigDecimal> extrairRealizadoPorContaDaDre(DreGerencialResponseDTO dre) {
        Map<Long, BigDecimal> mapa = new LinkedHashMap<>();
        if (dre == null || dre.linhas() == null) {
            return mapa;
        }
        for (DreLinhaDTO linha : dre.linhas()) {
            boolean linhaSinalizada = "+/-".equals(linha.sinalDemonstracao());
            if (linha.contas() != null) {
                acumularFolhasDrePorId(linha.contas(), linhaSinalizada, mapa);
            }
        }
        return mapa;
    }

    public Map<String, BigDecimal> extrairRealizadoPorCodigoDaDre(DreGerencialResponseDTO dre) {
        Map<String, BigDecimal> mapa = new LinkedHashMap<>();
        if (dre == null || dre.linhas() == null) {
            return mapa;
        }
        for (DreLinhaDTO linha : dre.linhas()) {
            boolean linhaSinalizada = "+/-".equals(linha.sinalDemonstracao());
            if (linha.contas() != null) {
                acumularFolhasDrePorCodigo(linha.contas(), linhaSinalizada, mapa);
            }
        }
        return mapa;
    }

    public BigDecimal extrairValorPorGrupoDre(DreGerencialResponseDTO dre, GrupoDreGerencial grupoAlvo) {
        BigDecimal soma = BigDecimal.ZERO;
        if (dre == null || dre.linhas() == null) {
            return ZERO;
        }
        for (DreLinhaDTO linha : dre.linhas()) {
            boolean linhaSinalizada = "+/-".equals(linha.sinalDemonstracao());
            if (linha.contas() == null) {
                continue;
            }
            soma = soma.add(somarGrupoEmFolhas(linha.contas(), grupoAlvo, linhaSinalizada));
        }
        return scale2(soma);
    }

    public Map<Long, BigDecimal> extrairComprometidoAbertoPorConta(
            FluxoCaixaPainelResponseDTO fluxo,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId) {
        Map<Long, BigDecimal> mapa = new LinkedHashMap<>();
        if (fluxo == null || fluxo.itensPrevistos() == null) {
            return mapa;
        }
        for (FluxoCaixaPrevistoItemDTO item : fluxo.itensPrevistos()) {
            if (!"SAIDA".equalsIgnoreCase(item.natureza())) {
                continue;
            }
            if (centroCustoFiltroId != null && !Objects.equals(item.centroCustoId(), centroCustoFiltroId)) {
                continue;
            }
            LocalDate ref = item.dataVencimento() != null ? item.dataVencimento() : item.dataCompetencia();
            if (ref != null && !ref.isBefore(inicio) && !ref.isAfter(fim) && item.planoContaId() != null) {
                mapa.merge(item.planoContaId(), nvl(item.saldoAbertoLiquido()).max(BigDecimal.ZERO), BigDecimal::add);
            }
        }
        return mapa;
    }

    public Map<Long, BigDecimal> extrairComprometidoExtraCompetenciaPorConta(
            FluxoCaixaPainelResponseDTO fluxo,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId) {
        Map<Long, BigDecimal> mapa = new LinkedHashMap<>();
        if (fluxo == null || fluxo.itensPrevistos() == null) {
            return mapa;
        }
        for (FluxoCaixaPrevistoItemDTO item : fluxo.itensPrevistos()) {
            if (!"SAIDA".equalsIgnoreCase(item.natureza())) {
                continue;
            }
            if (centroCustoFiltroId != null && !Objects.equals(item.centroCustoId(), centroCustoFiltroId)) {
                continue;
            }
            LocalDate refVenc = item.dataVencimento();
            LocalDate refComp = item.dataCompetencia();
            boolean vencNoPeriodo = refVenc != null && !refVenc.isBefore(inicio) && !refVenc.isAfter(fim);
            boolean compJaNaDrePeriodo = refComp != null && !refComp.isBefore(inicio) && !refComp.isAfter(fim);
            if (vencNoPeriodo && !compJaNaDrePeriodo && item.planoContaId() != null) {
                mapa.merge(item.planoContaId(), nvl(item.saldoAbertoLiquido()).max(BigDecimal.ZERO), BigDecimal::add);
            }
        }
        return mapa;
    }

    public boolean isContaExcluidaComprometimentoDespesa(PlanoContasGerencial c) {
        return c != null && (isContaNaturezaReceita(c) || c.getTipoConta() == TipoContaGerencial.INVESTIMENTO);
    }

    public boolean isContaNaturezaReceita(PlanoContasGerencial conta) {
        if (conta == null) {
            return false;
        }
        if (conta.getTipoConta() == TipoContaGerencial.RECEITA) {
            return true;
        }
        if (conta.getGrupoDre() == GrupoDreGerencial.RECEITA_FINANCEIRA
                || conta.getGrupoDre() == GrupoDreGerencial.OUTRAS_RECEITAS) {
            return true;
        }
        return (conta.getTipoConta() == TipoContaGerencial.FINANCEIRO
                || conta.getTipoConta() == TipoContaGerencial.OUTRAS)
                && conta.getNatureza() == NaturezaContaGerencial.CREDITO;
    }

    public BigDecimal somarComprometidoDespesaExtraCompetencia(
            FluxoCaixaPainelResponseDTO fluxo,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId,
            Map<Long, PlanoContasGerencial> contasPorId) {
        BigDecimal soma = BigDecimal.ZERO;
        if (fluxo == null || fluxo.itensPrevistos() == null) {
            return ZERO;
        }
        for (FluxoCaixaPrevistoItemDTO item : fluxo.itensPrevistos()) {
            if (!"SAIDA".equalsIgnoreCase(item.natureza())) {
                continue;
            }
            if (centroCustoFiltroId != null && !Objects.equals(item.centroCustoId(), centroCustoFiltroId)) {
                continue;
            }
            PlanoContasGerencial c = item.planoContaId() == null ? null : contasPorId.get(item.planoContaId());
            if (isContaExcluidaComprometimentoDespesa(c)) {
                continue;
            }
            LocalDate refVenc = item.dataVencimento();
            LocalDate refComp = item.dataCompetencia();
            boolean vencNoPeriodo = refVenc != null && !refVenc.isBefore(inicio) && !refVenc.isAfter(fim);
            boolean compJaNaDrePeriodo = refComp != null && !refComp.isBefore(inicio) && !refComp.isAfter(fim);
            if (vencNoPeriodo && !compJaNaDrePeriodo) {
                soma = soma.add(nvl(item.saldoAbertoLiquido()).max(BigDecimal.ZERO));
            }
        }
        return scale2(soma);
    }

    public BigDecimal somarDespesasReaisDre(DreGerencialResponseDTO dre) {
        if (dre == null || dre.indicadores() == null) {
            return ZERO;
        }
        var ind = dre.indicadores();
        BigDecimal despFin = extrairValorPorGrupoDre(dre, GrupoDreGerencial.DESPESA_FINANCEIRA);
        return ind.despesasOperacionaisTotais()
                .add(despFin)
                .add(ind.tributosSobreLucro());
    }

    public Map<String, BigDecimal> indexarPorCodigoConta(
            Map<Long, BigDecimal> porId,
            Map<Long, PlanoContasGerencial> contasPorId) {
        Map<String, BigDecimal> porCodigo = new LinkedHashMap<>();
        for (Map.Entry<Long, BigDecimal> entry : porId.entrySet()) {
            PlanoContasGerencial conta = contasPorId.get(entry.getKey());
            if (conta != null && conta.getCodigo() != null) {
                porCodigo.merge(conta.getCodigo(), entry.getValue(), BigDecimal::add);
            }
        }
        return porCodigo;
    }

    public BigDecimal percentualVariacao(BigDecimal atual, BigDecimal base) {
        BigDecimal a = nvl(atual);
        BigDecimal b = nvl(base);
        if (b.compareTo(BigDecimal.ZERO) == 0) {
            return a.compareTo(BigDecimal.ZERO) == 0 ? ZERO : new BigDecimal("100.00");
        }
        return a.subtract(b).multiply(CEM).divide(b.abs(), 2, RoundingMode.HALF_UP);
    }

    public BigDecimal percentualSeguro(BigDecimal numerador, BigDecimal denominador) {
        BigDecimal num = nvl(numerador);
        BigDecimal den = nvl(denominador);
        if (den.compareTo(BigDecimal.ZERO) == 0) {
            return ZERO;
        }
        return num.multiply(CEM).divide(den, 2, RoundingMode.HALF_UP);
    }

    public BigDecimal scale2(BigDecimal valor) {
        return nvl(valor).setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal nvl(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private void acumularFolhasDrePorId(
            List<DreContaDetalheDTO> contas,
            boolean linhaSinalizada,
            Map<Long, BigDecimal> mapa) {
        for (DreContaDetalheDTO c : contas) {
            boolean hasFilhas = c.filhas() != null && !c.filhas().isEmpty();
            if (hasFilhas || c.sintetica()) {
                if (hasFilhas) {
                    acumularFolhasDrePorId(c.filhas(), linhaSinalizada, mapa);
                }
                continue;
            }
            if (c.idPlanoConta() == null || c.idPlanoConta() <= 0) {
                continue;
            }
            mapa.merge(c.idPlanoConta(), ajustarValorDre(c, linhaSinalizada), BigDecimal::add);
        }
    }

    private void acumularFolhasDrePorCodigo(
            List<DreContaDetalheDTO> contas,
            boolean linhaSinalizada,
            Map<String, BigDecimal> mapa) {
        for (DreContaDetalheDTO c : contas) {
            boolean hasFilhas = c.filhas() != null && !c.filhas().isEmpty();
            if (hasFilhas || c.sintetica()) {
                if (hasFilhas) {
                    acumularFolhasDrePorCodigo(c.filhas(), linhaSinalizada, mapa);
                }
                continue;
            }
            if (c.idPlanoConta() == null || c.idPlanoConta() <= 0 || c.codigo() == null) {
                continue;
            }
            mapa.merge(c.codigo(), ajustarValorDre(c, linhaSinalizada), BigDecimal::add);
        }
    }

    private BigDecimal ajustarValorDre(DreContaDetalheDTO c, boolean linhaSinalizada) {
        BigDecimal val = nvl(c.valor());
        if (linhaSinalizada && (c.natureza() == NaturezaContaGerencial.DEBITO
                || c.grupoDre() == GrupoDreGerencial.DESPESA_FINANCEIRA
                || c.grupoDre() == GrupoDreGerencial.OUTRAS_DESPESAS)) {
            return val.compareTo(BigDecimal.ZERO) < 0 ? val.negate() : val;
        }
        return val;
    }

    private BigDecimal somarGrupoEmFolhas(
            List<DreContaDetalheDTO> contas,
            GrupoDreGerencial grupoAlvo,
            boolean linhaSinalizada) {
        BigDecimal soma = BigDecimal.ZERO;
        for (DreContaDetalheDTO c : contas) {
            boolean hasFilhas = c.filhas() != null && !c.filhas().isEmpty();
            if (hasFilhas || c.sintetica()) {
                if (hasFilhas) {
                    soma = soma.add(somarGrupoEmFolhas(c.filhas(), grupoAlvo, linhaSinalizada));
                }
                continue;
            }
            if (c.grupoDre() == grupoAlvo) {
                soma = soma.add(ajustarValorDre(c, linhaSinalizada));
            }
        }
        return soma;
    }
}
