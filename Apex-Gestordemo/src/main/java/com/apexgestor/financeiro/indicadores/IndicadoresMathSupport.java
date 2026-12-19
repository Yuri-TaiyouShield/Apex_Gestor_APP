package com.apexgestor.financeiro.indicadores;

import DTO.DreContaDetalheDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLinhaDTO;
import Model.ContaFinanceira;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.EstoqueMovimentacao;
import Model.FinanceiroStatus;
import Model.GrupoDreGerencial;
import Model.NotaFiscalEntrada;
import Model.Produto;
import Model.VendaStatus;
import Repository.ContaFinanceiraRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.EstoqueMovimentacaoRepository;
import Repository.NotaFiscalEntradaRepository;
import Repository.ProdutoRepository;
import com.apexgestor.financeiro.analitico.IndicadoresAnaliticoRepository;
import com.apexgestor.financeiro.analitico.SaldoValorResumoDTO;
import com.apexgestor.financeiro.analitico.TituloAbertoResumoDTO;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Constantes, records compartilhados, conversoes monetarias e apuracao SQL instantanea
 * de saldos operacionais do dominio de Indicadores Administrativos.
 */
@Component
public class IndicadoresMathSupport {

    public static final MathContext MC = MathContext.DECIMAL64;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    public static final BigDecimal CEM = new BigDecimal("100");
    public static final BigDecimal DOIS = new BigDecimal("2");
    public static final BigDecimal TRINTA = new BigDecimal("30");
    public static final String TAG_TAXA_DEDUZIDA_ORIGEM = "[TAXA-DEDUZIDA-ORIGEM:CR-";

    public static final Set<VendaStatus> STATUS_VENDA_FINALIZADA = EnumSet.of(
            VendaStatus.PAGA,
            VendaStatus.FINALIZADA,
            VendaStatus.DEVOLVIDA,
            VendaStatus.TROCA_PARCIAL,
            VendaStatus.TROCA_TOTAL);

    public static final Set<FinanceiroStatus> STATUS_ABERTO = EnumSet.of(
            FinanceiroStatus.ABERTO,
            FinanceiroStatus.PARCIAL);

    public record DadosOperacionaisEscopo(
            Map<Long, List<ContaFinanceira>> contasFinanceirasPorFilial,
            Map<Long, List<ContaReceber>> contasReceberPorFilial,
            Map<Long, List<Produto>> produtosPorFilial,
            Map<Long, List<ContaPagar>> contasPagarPorFilial,
            Map<Long, List<EstoqueMovimentacao>> movimentacoesEstoquePorFilial,
            Map<Long, List<NotaFiscalEntrada>> notasFiscaisEntradaPorFilial,
            Map<Long, List<Despesa>> despesasPorFilial) {
    }

    public record SaldosOperacionaisInstantaneos(
            BigDecimal disponibilidades,
            BigDecimal contasReceberAbertas,
            BigDecimal estoqueAtualCusto,
            BigDecimal contasPagarAbertas) {
    }

    public record ResultadoRentabilidadeCalculada(
            DTO.RentabilidadePainelDTO painel,
            Map<Long, BigDecimal> despesasFixasPorFilial,
            BigDecimal taxasCartaoPendentesNaoNaDre) {
    }

    public record ApuracaoPrazoRecebiveis(
            BigDecimal saldoInicial,
            BigDecimal saldoFinal,
            BigDecimal vendasPrazoPeriodo) {
    }

    public record ApuracaoPrazoFornecedores(
            BigDecimal saldoInicial,
            BigDecimal saldoFinal,
            BigDecimal comprasPrazoPeriodo) {
    }

    private final ContaFinanceiraRepository contaFinanceiraRepository;
    private final ContaReceberRepository contaReceberRepository;
    private final ProdutoRepository produtoRepository;
    private final ContaPagarRepository contaPagarRepository;
    private final EstoqueMovimentacaoRepository estoqueMovimentacaoRepository;
    private final NotaFiscalEntradaRepository notaFiscalEntradaRepository;
    private final DespesaRepository despesaRepository;
    private final IndicadoresAnaliticoRepository indicadoresAnaliticoRepository;

    public IndicadoresMathSupport(
            ContaFinanceiraRepository contaFinanceiraRepository,
            ContaReceberRepository contaReceberRepository,
            ProdutoRepository produtoRepository,
            ContaPagarRepository contaPagarRepository,
            EstoqueMovimentacaoRepository estoqueMovimentacaoRepository,
            NotaFiscalEntradaRepository notaFiscalEntradaRepository,
            DespesaRepository despesaRepository,
            IndicadoresAnaliticoRepository indicadoresAnaliticoRepository) {
        this.contaFinanceiraRepository = contaFinanceiraRepository;
        this.contaReceberRepository = contaReceberRepository;
        this.produtoRepository = produtoRepository;
        this.contaPagarRepository = contaPagarRepository;
        this.estoqueMovimentacaoRepository = estoqueMovimentacaoRepository;
        this.notaFiscalEntradaRepository = notaFiscalEntradaRepository;
        this.despesaRepository = despesaRepository;
        this.indicadoresAnaliticoRepository = indicadoresAnaliticoRepository;
    }

    public DadosOperacionaisEscopo carregarDadosOperacionaisEscopo(Long empresaId, List<Long> filiaisEscopo) {
        Map<Long, List<ContaFinanceira>> contasFin = new LinkedHashMap<>();
        Map<Long, List<ContaReceber>> contasRec = new LinkedHashMap<>();
        Map<Long, List<Produto>> prods = new LinkedHashMap<>();
        Map<Long, List<ContaPagar>> contasPag = new LinkedHashMap<>();
        Map<Long, List<EstoqueMovimentacao>> movsEst = new LinkedHashMap<>();
        Map<Long, List<NotaFiscalEntrada>> nfs = new LinkedHashMap<>();
        Map<Long, List<Despesa>> desps = new LinkedHashMap<>();
        for (Long fId : filiaisEscopo) {
            contasFin.put(fId, contaFinanceiraRepository.findByEmpresaIdAndFilialIdAndAtivoTrueOrderByPadraoDescNomeAsc(empresaId, fId));
            contasRec.put(fId, contaReceberRepository.findByEmpresaIdAndFilialIdOrderByVencimentoDesc(empresaId, fId));
            prods.put(fId, produtoRepository.findByEmpresaIdAndFilialIdOrderByDescricaoAsc(empresaId, fId));
            contasPag.put(fId, contaPagarRepository.findByEmpresaIdAndFilialIdOrderByVencimentoDesc(empresaId, fId));
            movsEst.put(fId, estoqueMovimentacaoRepository.findByEmpresaIdAndFilialIdOrderByCriadoEmAsc(empresaId, fId));
            nfs.put(fId, notaFiscalEntradaRepository.findByEmpresaIdAndFilialIdOrderByDataEntradaDesc(empresaId, fId));
            desps.put(fId, despesaRepository.findByEmpresaIdAndFilialIdOrderByDataVencimentoDesc(empresaId, fId));
        }
        return new DadosOperacionaisEscopo(contasFin, contasRec, prods, contasPag, movsEst, nfs, desps);
    }

    /**
     * Apura saldos instantaneos diretamente via projecoes SQL read-only por tenant/filiais,
     * eliminando carregamento integral de 7 repositorios em RAM nas consultas/gravacoes de Balanco.
     */
    public SaldosOperacionaisInstantaneos apurarSaldosOperacionaisInstantaneosSql(
            Long empresaId, List<Long> filiaisEscopo) {
        SaldoValorResumoDTO dispRes = indicadoresAnaliticoRepository.somarDisponibilidadesAtivas(empresaId, filiaisEscopo);
        SaldoValorResumoDTO estRes = indicadoresAnaliticoRepository.somarEstoqueCustoAtivo(
                empresaId, filiaisEscopo, BigDecimal.ZERO);

        BigDecimal crAberto = BigDecimal.ZERO;
        for (TituloAbertoResumoDTO t : indicadoresAnaliticoRepository.listarTitulosReceberAbertos(
                empresaId, filiaisEscopo, STATUS_ABERTO)) {
            BigDecimal saldo = nvl(t.saldo()).compareTo(BigDecimal.ZERO) > 0
                    ? t.saldo()
                    : nvl(t.valorBase()).subtract(nvl(t.valorPago())).max(BigDecimal.ZERO);
            crAberto = crAberto.add(saldo);
        }

        BigDecimal cpAberto = BigDecimal.ZERO;
        for (TituloAbertoResumoDTO t : indicadoresAnaliticoRepository.listarTitulosPagarAbertos(
                empresaId, filiaisEscopo, STATUS_ABERTO)) {
            BigDecimal saldo = nvl(t.saldo()).compareTo(BigDecimal.ZERO) > 0
                    ? t.saldo()
                    : nvl(t.valorBase()).subtract(nvl(t.valorPago())).max(BigDecimal.ZERO);
            cpAberto = cpAberto.add(saldo);
        }

        return new SaldosOperacionaisInstantaneos(
                scale2(dispRes != null ? dispRes.total() : BigDecimal.ZERO),
                scale2(crAberto),
                scale2(estRes != null ? estRes.total() : BigDecimal.ZERO),
                scale2(cpAberto));
    }

    public SaldosOperacionaisInstantaneos apurarSaldosOperacionaisInstantaneos(
            DadosOperacionaisEscopo dadosEscopo, List<Long> filiaisEscopo) {
        BigDecimal disp = BigDecimal.ZERO;
        BigDecimal crAberto = BigDecimal.ZERO;
        BigDecimal estoqueCusto = BigDecimal.ZERO;
        BigDecimal cpAberto = BigDecimal.ZERO;

        for (Long fId : filiaisEscopo) {
            SaldosOperacionaisInstantaneos parcial = apurarSaldosOperacionaisFilial(dadosEscopo, fId);
            disp = disp.add(parcial.disponibilidades());
            crAberto = crAberto.add(parcial.contasReceberAbertas());
            estoqueCusto = estoqueCusto.add(parcial.estoqueAtualCusto());
            cpAberto = cpAberto.add(parcial.contasPagarAbertas());
        }
        return new SaldosOperacionaisInstantaneos(scale2(disp), scale2(crAberto), scale2(estoqueCusto), scale2(cpAberto));
    }

    public SaldosOperacionaisInstantaneos apurarSaldosOperacionaisFilial(DadosOperacionaisEscopo dadosEscopo, Long fId) {
        BigDecimal disp = BigDecimal.ZERO;
        BigDecimal crAberto = BigDecimal.ZERO;
        BigDecimal estoqueCusto = BigDecimal.ZERO;
        BigDecimal cpAberto = BigDecimal.ZERO;

        for (ContaFinanceira cf : dadosEscopo.contasFinanceirasPorFilial().getOrDefault(fId, List.of())) {
            disp = disp.add(nvl(cf.getSaldoAtual()));
        }
        for (ContaReceber cr : dadosEscopo.contasReceberPorFilial().getOrDefault(fId, List.of())) {
            if (STATUS_ABERTO.contains(cr.getStatus())) {
                BigDecimal saldo = nvl(cr.getSaldo()).compareTo(BigDecimal.ZERO) > 0
                        ? cr.getSaldo()
                        : nvl(cr.getValorLiquido()).subtract(nvl(cr.getValorPago())).max(BigDecimal.ZERO);
                crAberto = crAberto.add(saldo);
            }
        }
        for (Produto p : dadosEscopo.produtosPorFilial().getOrDefault(fId, List.of())) {
            if (p.getStatus() == 1 && nvl(p.getQuantidadeEstoque()).signum() > 0
                    && p.getCusto() != null && p.getCusto().compareTo(BigDecimal.ZERO) > 0) {
                estoqueCusto = estoqueCusto.add(p.getCusto().multiply(nvl(p.getQuantidadeEstoque()), MC));
            }
        }
        for (ContaPagar cp : dadosEscopo.contasPagarPorFilial().getOrDefault(fId, List.of())) {
            if (STATUS_ABERTO.contains(cp.getStatus())) {
                BigDecimal saldo = nvl(cp.getSaldo()).compareTo(BigDecimal.ZERO) > 0
                        ? cp.getSaldo()
                        : nvl(cp.getValor()).subtract(nvl(cp.getValorPago())).max(BigDecimal.ZERO);
                cpAberto = cpAberto.add(saldo);
            }
        }
        return new SaldosOperacionaisInstantaneos(scale2(disp), scale2(crAberto), scale2(estoqueCusto), scale2(cpAberto));
    }

    public static BigDecimal extrairValorLinhaDre(DreGerencialResponseDTO dre, int numeroLinha) {
        if (dre == null || dre.linhas() == null) {
            return BigDecimal.ZERO;
        }
        return dre.linhas().stream()
                .filter(l -> l.numeroLinha() == numeroLinha)
                .map(DreLinhaDTO::valor)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(BigDecimal.ZERO);
    }

    public static BigDecimal somarDespesasNaLinhaPorGrupo(
            DreGerencialResponseDTO dre, int numeroLinha, GrupoDreGerencial grupo) {
        if (dre == null || dre.linhas() == null) {
            return BigDecimal.ZERO;
        }
        DreLinhaDTO linha = dre.linhas().stream()
                .filter(l -> l.numeroLinha() == numeroLinha)
                .findFirst()
                .orElse(null);
        if (linha == null || linha.contas() == null) {
            return BigDecimal.ZERO;
        }
        return somarFolhasPorGrupoRecursivo(linha.contas(), grupo);
    }

    private static BigDecimal somarFolhasPorGrupoRecursivo(List<DreContaDetalheDTO> contas, GrupoDreGerencial grupo) {
        if (contas == null || contas.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (DreContaDetalheDTO c : contas) {
            if (!c.sintetica() && c.grupoDre() == grupo) {
                total = total.add(nvl(c.valor()).abs());
            }
            if (c.filhas() != null && !c.filhas().isEmpty()) {
                total = total.add(somarFolhasPorGrupoRecursivo(c.filhas(), grupo));
            }
        }
        return total;
    }

    public static BigDecimal extrairDepreciacaoDaDre(DreGerencialResponseDTO dre) {
        if (dre == null || dre.linhas() == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (DreLinhaDTO l : dre.linhas()) {
            if (l.contas() == null) {
                continue;
            }
            for (var c : l.contas()) {
                String nome = c.nome() != null ? c.nome().toLowerCase(Locale.ROOT) : "";
                if (nome.contains("deprecia") || nome.contains("amortiza")) {
                    total = total.add(nvl(c.valor()));
                }
            }
        }
        return scale2(total);
    }

    public static BigDecimal somarImpostosProduto(Produto p) {
        if (p == null) {
            return BigDecimal.ZERO;
        }
        return nvl(p.getIcms()).add(nvl(p.getPis())).add(nvl(p.getCofins())).add(nvl(p.getIpi()));
    }

    public static Map<String, BigDecimal> mapOf(Object... kv) {
        Map<String, BigDecimal> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            String k = String.valueOf(kv[i]);
            BigDecimal v = kv[i + 1] instanceof BigDecimal bd ? bd : null;
            m.put(k, v);
        }
        return m;
    }

    public static void requireTenant(Long empresaId, Long filialId) {
        if (empresaId == null || empresaId <= 0 || filialId == null || filialId <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Escopo multiempresa/multifilial invalido.");
        }
    }

    public static BigDecimal nonNegative(BigDecimal v, String field) {
        if (v != null && v.compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O campo " + field + " nao pode ser negativo.");
        }
        return v;
    }

    public static BigDecimal positive(BigDecimal v, String field) {
        if (v == null || v.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O campo " + field + " deve ser maior que zero.");
        }
        return v;
    }

    public static BigDecimal calcPercent(BigDecimal parte, BigDecimal base) {
        if (parte == null || base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return parte.divide(base, MC).multiply(CEM, MC).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal calcHorizontalPercent(BigDecimal atual, BigDecimal anterior) {
        if (atual == null || anterior == null || anterior.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return atual.subtract(anterior).divide(anterior.abs(), MC).multiply(CEM, MC).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal defaultedPercent(BigDecimal v) {
        return v == null ? ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    public static BigDecimal scale2(BigDecimal v) {
        return v == null ? ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal scale4(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP) : v.setScale(4, RoundingMode.HALF_UP);
    }
}
