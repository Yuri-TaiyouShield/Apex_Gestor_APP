package com.apexgestor.financeiro.dre;

import DTO.DreLancamentoOrigemDTO;
import Model.CaixaMovimentacao;
import Model.CentroCusto;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.GrupoDreGerencial;
import Model.NaturezaContaGerencial;
import Model.NotaFiscalEntrada;
import Model.PlanoContasGerencial;
import Model.ProdutoVenda;
import Model.TipoContaGerencial;
import Model.TipoDevolucao;
import Model.Venda;
import Model.VendaDevolucao;
import Model.VendaDevolucaoItem;
import Model.VendaStatus;
import Repository.CaixaMovimentacaoRepository;
import Repository.CentroCustoRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.FilialRepository;
import Repository.NotaFiscalEntradaRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.VendaDevolucaoRepository;
import Repository.VendaRepository;
import Service.ConsolidacaoCompetenciaService;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.DreGerencialService.FiltroDreRequest;
import com.apexgestor.financeiro.analitico.DreAnaliticoRepository;
import com.apexgestor.financeiro.analitico.DreCaixaMovVendaProjecaoDTO;
import com.apexgestor.financeiro.analitico.DreCmvEItensSemCustoResumoDTO;
import com.apexgestor.financeiro.analitico.DreContagemResumoDTO;
import com.apexgestor.financeiro.analitico.DreDespesaCompetenciaResumoDTO;
import com.apexgestor.financeiro.analitico.DreFilialVendaIdDTO;
import com.apexgestor.financeiro.analitico.DreIdResumoDTO;
import com.apexgestor.financeiro.analitico.DreMovimentoResumoDTO;
import com.apexgestor.financeiro.analitico.DreVendaCaixaFallbackProjecaoDTO;
import com.apexgestor.financeiro.analitico.DreVendaResumoDTO;
import com.apexgestor.financeiro.analitico.SaldoValorResumoDTO;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.AcumuladorConta;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.ApuracaoBruta;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.EscopoFiliais;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.FilialInfo;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.JanelaPeriodo;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coletor de movimentos por competencia, caixa realizado, resolucao de periodo/escopo e consultas SQL analiticas da DRE.
 */
@Component
@Transactional(readOnly = true)
public class DreApuracaoCollector {

    private static final EnumSet<VendaStatus> STATUS_VENDA_FINALIZADA = EnumSet.of(
            VendaStatus.PAGA,
            VendaStatus.FINALIZADA,
            VendaStatus.DEVOLVIDA,
            VendaStatus.TROCA_PARCIAL,
            VendaStatus.TROCA_TOTAL);
    private static final EnumSet<FinanceiroStatus> STATUS_FINANCEIRO_EXCLUIDO = EnumSet.of(
            FinanceiroStatus.CANCELADO,
            FinanceiroStatus.DEVOLVIDO);
    private static final int BATCH_LOOKUP_CHUNK_SIZE = 500;

    private final PlanoContasGerencialRepository planoContasRepository;
    private final CentroCustoRepository centroCustoRepository;
    private final FilialRepository filialRepository;
    private final VendaRepository vendaRepository;
    private final VendaDevolucaoRepository vendaDevolucaoRepository;
    private final DespesaRepository despesaRepository;
    private final ContaPagarRepository contaPagarRepository;
    private final ContaReceberRepository contaReceberRepository;
    private final CaixaMovimentacaoRepository caixaMovimentacaoRepository;
    private final NotaFiscalEntradaRepository notaFiscalEntradaRepository;
    private final ConsolidacaoCompetenciaService consolidacaoService;
    private final DreAnaliticoRepository dreAnaliticoRepository;

    public DreApuracaoCollector(
            PlanoContasGerencialRepository planoContasRepository,
            CentroCustoRepository centroCustoRepository,
            FilialRepository filialRepository,
            VendaRepository vendaRepository,
            VendaDevolucaoRepository vendaDevolucaoRepository,
            DespesaRepository despesaRepository,
            ContaPagarRepository contaPagarRepository,
            ContaReceberRepository contaReceberRepository,
            CaixaMovimentacaoRepository caixaMovimentacaoRepository,
            NotaFiscalEntradaRepository notaFiscalEntradaRepository,
            ConsolidacaoCompetenciaService consolidacaoService,
            DreAnaliticoRepository dreAnaliticoRepository) {
        this.planoContasRepository = planoContasRepository;
        this.centroCustoRepository = centroCustoRepository;
        this.filialRepository = filialRepository;
        this.vendaRepository = vendaRepository;
        this.vendaDevolucaoRepository = vendaDevolucaoRepository;
        this.despesaRepository = despesaRepository;
        this.contaPagarRepository = contaPagarRepository;
        this.contaReceberRepository = contaReceberRepository;
        this.caixaMovimentacaoRepository = caixaMovimentacaoRepository;
        this.notaFiscalEntradaRepository = notaFiscalEntradaRepository;
        this.consolidacaoService = consolidacaoService;
        this.dreAnaliticoRepository = dreAnaliticoRepository;
    }

    public List<DreMovimentoResumoDTO> resumirVendasSql(
            Long empresaId,
            List<Long> filiaisIds,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId) {
        return dreAnaliticoRepository.resumirVendasPorConta(
                empresaId,
                filiaisIds,
                EnumSet.of(
                        VendaStatus.PAGA,
                        VendaStatus.FINALIZADA,
                        VendaStatus.DEVOLVIDA,
                        VendaStatus.TROCA_PARCIAL,
                        VendaStatus.TROCA_TOTAL),
                inicio,
                fim,
                centroCustoFiltroId);
    }

    public List<DreMovimentoResumoDTO> resumirDespesasSql(
            Long empresaId,
            List<Long> filiaisIds,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId) {
        return dreAnaliticoRepository.resumirDespesasPorConta(
                empresaId, filiaisIds, inicio, fim, centroCustoFiltroId);
    }

    public List<DreMovimentoResumoDTO> resumirContasPagarSql(
            Long empresaId,
            List<Long> filiaisIds,
            LocalDate inicio,
            LocalDate fim,
            Long centroCustoFiltroId) {
        return dreAnaliticoRepository.resumirContasPagarPorConta(
                empresaId,
                filiaisIds,
                EnumSet.of(FinanceiroStatus.CANCELADO, FinanceiroStatus.DEVOLVIDO),
                inicio,
                fim,
                centroCustoFiltroId);
    }

    public ApuracaoBruta apurarIntervalo(
            Long empresaId,
            List<Long> filiaisIds,
            Long filialReferenciaPlano,
            Long centroCustoFiltroId,
            LocalDate inicio,
            LocalDate fim) {
        return apurarIntervalo(empresaId, filiaisIds, filialReferenciaPlano, centroCustoFiltroId, inicio, fim, false);
    }

    public ApuracaoBruta apurarIntervalo(
            Long empresaId,
            List<Long> filiaisIds,
            Long filialReferenciaPlano,
            Long centroCustoFiltroId,
            LocalDate inicio,
            LocalDate fim,
            boolean incluirLancamentos) {
        if (!incluirLancamentos) {
            return apurarIntervaloResumidoSql(
                    empresaId, filiaisIds, filialReferenciaPlano, centroCustoFiltroId, inicio, fim);
        }
        LocalDateTime inicioTime = inicio.atStartOfDay();
        LocalDateTime fimTime = fim.atTime(LocalTime.MAX);

        Map<Long, PlanoContasGerencial> contasPorId = new LinkedHashMap<>();
        Map<String, PlanoContasGerencial> contasPorCodigo = new LinkedHashMap<>();
        Set<Long> filiaisPlano = new LinkedHashSet<>(filiaisIds);
        filiaisPlano.add(filialReferenciaPlano);

        for (Long fId : filiaisPlano) {
            for (PlanoContasGerencial conta : planoContasRepository
                    .findByEmpresaIdAndFilialIdOrderByOrdemExibicaoAscCodigoAsc(empresaId, fId)) {
                contasPorId.put(conta.getIdPlanoConta(), conta);
                contasPorCodigo.putIfAbsent(conta.getCodigo(), conta);
            }
        }

        Map<Long, CentroCusto> centrosPorId = new LinkedHashMap<>();
        for (Long fId : filiaisPlano) {
            for (CentroCusto cc : centroCustoRepository.findByEmpresaIdAndFilialIdOrderByNomeAsc(empresaId, fId)) {
                centrosPorId.put(cc.getIdCentroCusto(), cc);
            }
        }

        PlanoContasGerencial contaReceitaPadrao = contasPorCodigo.get("1.01");
        PlanoContasGerencial contaDevolucao = contasPorCodigo.get("2.01");
        PlanoContasGerencial contaDesconto = contasPorCodigo.get("2.02");
        PlanoContasGerencial contaTributosVendas = contasPorCodigo.get("2.03");
        PlanoContasGerencial contaCmv = contasPorCodigo.get("3.01");

        Map<Long, AcumuladorConta> acumuladorPorConta = new LinkedHashMap<>();
        Map<GrupoDreGerencial, BigDecimal> valoresSemContaPorGrupo = new EnumMap<>(GrupoDreGerencial.class);
        Map<GrupoDreGerencial, Long> qtdSemContaPorGrupo = new EnumMap<>(GrupoDreGerencial.class);
        List<DreLancamentoOrigemDTO> lancamentos = new ArrayList<>();
        List<String> avisos = new ArrayList<>();

        long lancamentosSemClassificacao = 0L;
        BigDecimal valorSemClassificacao = BigDecimal.ZERO;
        long itensSemCusto = 0L;
        long lancamentosCompetenciaEstimada = 0L;
        long lancamentosCompetenciaPorVencimento = 0L;
        int nfsEntradaPeriodo = 0;

        BigDecimal entradasRealizadasCaixa = BigDecimal.ZERO;
        BigDecimal saidasRealizadasCaixa = BigDecimal.ZERO;

        for (Long filialId : filiaisIds) {
            List<Venda> vendasPeriodo = vendaRepository.findAll(
                    consolidacaoService.vendaPeriodoSpec(empresaId, filialId, inicio, fim, inicioTime, fimTime));
            Map<Long, Venda> vendasPorId = new HashMap<>();
            Set<Long> vendasRecebidasNoCaixa = new HashSet<>();

            for (Venda v : vendasPeriodo) {
                vendasPorId.put(v.getIdVenda(), v);
                if (!consolidacaoService.isVendaFinalizada(v)) {
                    continue;
                }
                LocalDate compDate = consolidacaoService.effectiveVendaCompetencia(v);
                if (!consolidacaoService.within(compDate, inicio, fim)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(v.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }

                boolean vendaCompetenciaEstimada = v.getDataCompetencia() == null;
                if (vendaCompetenciaEstimada) {
                    lancamentosCompetenciaEstimada++;
                }

                PlanoContasGerencial contaVenda = resolverContaValida(v.getPlanoContaId(), contasPorId);
                CentroCusto ccVenda = v.getCentroCustoId() == null ? null : centrosPorId.get(v.getCentroCustoId());
                boolean pertenceReceitaBruta = contaVenda == null
                        || contaVenda.getGrupoDre() == GrupoDreGerencial.RECEITA_BRUTA;

                BigDecimal valorLiquidoDesconto = DreEstruturaModelo.nvl(v.getValorTotal());
                BigDecimal descontoVenda = pertenceReceitaBruta
                        ? DreEstruturaModelo.nvl(v.getDesconto()).max(BigDecimal.ZERO)
                        : BigDecimal.ZERO;
                BigDecimal receitaBrutaVenda = valorLiquidoDesconto.add(descontoVenda);

                String docRef = v.getNumeroVenda() != null && !v.getNumeroVenda().isBlank()
                        ? "Venda " + v.getNumeroVenda()
                        : "Venda #" + v.getIdVenda();
                String sufixoCompVenda = vendaCompetenciaEstimada ? " [Competencia estimada pela data da venda]" : "";
                String statusOpVenda = (v.getStatusOperacional() == null ? "FINALIZADA" : v.getStatusOperacional().name())
                        + (vendaCompetenciaEstimada ? "_COMPETENCIA_ESTIMADA" : "");
                LocalDate dataCaixaVenda = v.getFinalizadoEm() != null
                        ? v.getFinalizadoEm().toLocalDate()
                        : (v.getRecebidoCaixaEm() != null ? v.getRecebidoCaixaEm().toLocalDate() : null);

                if (contaVenda != null) {
                    acumularConta(acumuladorPorConta, contaVenda, receitaBrutaVenda, 1L);
                    DefinicaoLinhaDre linhaVenda = DreEstruturaModelo.resolverLinhaPorGrupo(contaVenda.getGrupoDre(), 1);
                    lancamentos.add(criarLancamento(
                            "VENDA", v.getIdVenda(), docRef,
                            "Receita bruta de venda finalizada (" + docRef + ")" + sufixoCompVenda,
                            compDate, v.getDataEmissao() != null ? v.getDataEmissao() : compDate,
                            dataCaixaVenda, statusOpVenda, receitaBrutaVenda, "POSITIVO",
                            linhaVenda, contaVenda, ccVenda, filialId, "/sales-history"));
                } else {
                    lancamentosSemClassificacao++;
                    valorSemClassificacao = valorSemClassificacao.add(valorLiquidoDesconto);
                    somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                            GrupoDreGerencial.RECEITA_BRUTA, receitaBrutaVenda);
                    lancamentos.add(criarLancamento(
                            "VENDA", v.getIdVenda(), docRef,
                            "Venda finalizada pendente de classificacao (" + docRef + ")" + sufixoCompVenda,
                            compDate, v.getDataEmissao() != null ? v.getDataEmissao() : compDate,
                            dataCaixaVenda, statusOpVenda, receitaBrutaVenda, "POSITIVO",
                            DreEstruturaModelo.ESTRUTURA_17_LINHAS.get(0), contaReceitaPadrao, ccVenda, filialId,
                            "/finance/foundation"));
                }

                if (descontoVenda.compareTo(BigDecimal.ZERO) > 0) {
                    if (contaDesconto != null) {
                        acumularConta(acumuladorPorConta, contaDesconto, descontoVenda, 1L);
                    } else {
                        somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                                GrupoDreGerencial.DESCONTOS_CONCEDIDOS, descontoVenda);
                    }
                    lancamentos.add(criarLancamento(
                            "DESCONTO_VENDA", v.getIdVenda(), docRef,
                            "Desconto comercial concedido na " + docRef,
                            compDate, v.getDataEmissao() != null ? v.getDataEmissao() : compDate,
                            dataCaixaVenda, "DEDUCAO_COMPETENCIA", descontoVenda, "NEGATIVO",
                            DreEstruturaModelo.ESTRUTURA_17_LINHAS.get(2), contaDesconto, ccVenda, filialId,
                            "/sales-history"));
                }

                Hibernate.initialize(v.getItens());
                BigDecimal cmvVenda = BigDecimal.ZERO;
                if (v.getItens() != null) {
                    for (ProdutoVenda item : v.getItens()) {
                        BigDecimal custoUnit = item.getCustoUnitario();
                        if (custoUnit == null || custoUnit.compareTo(BigDecimal.ZERO) <= 0) {
                            itensSemCusto++;
                        } else {
                            cmvVenda = cmvVenda.add(custoUnit.multiply(DreEstruturaModelo.nvl(item.getQuantidade())));
                        }
                    }
                }
                if (cmvVenda.compareTo(BigDecimal.ZERO) > 0) {
                    if (contaCmv != null) {
                        acumularConta(acumuladorPorConta, contaCmv, cmvVenda, 1L);
                    } else {
                        somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo, GrupoDreGerencial.CMV, cmvVenda);
                    }
                    lancamentos.add(criarLancamento(
                            "CMV_VENDA", v.getIdVenda(), docRef,
                            "Custo das mercadorias vendidas na " + docRef,
                            compDate, v.getDataEmissao() != null ? v.getDataEmissao() : compDate,
                            dataCaixaVenda, "APURADO_ESTOQUE", cmvVenda, "NEGATIVO",
                            DreEstruturaModelo.ESTRUTURA_17_LINHAS.get(5), contaCmv, ccVenda, filialId,
                            "/sales-history"));
                }
            }

            List<VendaDevolucao> devolucoes = vendaDevolucaoRepository
                    .findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
                            empresaId, filialId, inicioTime, fimTime);
            for (VendaDevolucao dev : devolucoes) {
                if (dev.getTipo() == TipoDevolucao.TROCA) {
                    continue;
                }
                Venda vendaOrigem = dev.getVendaOriginalId() == null
                        ? null
                        : vendasPorId.computeIfAbsent(dev.getVendaOriginalId(), id -> vendaRepository
                                .findReadOnlyByIdVendaAndEmpresaIdAndFilialId(id, empresaId, filialId).orElse(null));
                if (centroCustoFiltroId != null
                        && (vendaOrigem == null || !Objects.equals(vendaOrigem.getCentroCustoId(), centroCustoFiltroId))) {
                    continue;
                }
                CentroCusto ccDev = (vendaOrigem != null && vendaOrigem.getCentroCustoId() != null)
                        ? centrosPorId.get(vendaOrigem.getCentroCustoId())
                        : null;
                LocalDate dataDev = dev.getCriadoEm() != null ? dev.getCriadoEm().toLocalDate() : inicio;
                BigDecimal ajuste = DreEstruturaModelo.nvl(dev.getValorAjuste()).max(BigDecimal.ZERO);
                String refDev = "Devolucao #" + dev.getIdVendaDevolucao()
                        + (dev.getVendaOriginalId() != null ? " (Venda #" + dev.getVendaOriginalId() + ")" : "");

                if (ajuste.compareTo(BigDecimal.ZERO) > 0) {
                    if (contaDevolucao != null) {
                        acumularConta(acumuladorPorConta, contaDevolucao, ajuste, 1L);
                    } else {
                        somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                                GrupoDreGerencial.DEVOLUCOES_CANCELAMENTOS, ajuste);
                    }
                    lancamentos.add(criarLancamento(
                            "DEVOLUCAO", dev.getIdVendaDevolucao(), refDev,
                            "Devolucao de venda: " + (dev.getMotivo() == null ? refDev : dev.getMotivo()),
                            dataDev, dataDev, dataDev, dev.getTipo().name(), ajuste, "NEGATIVO",
                            DreEstruturaModelo.ESTRUTURA_17_LINHAS.get(1), contaDevolucao, ccDev, filialId,
                            "/sales-history"));
                }

                Hibernate.initialize(dev.getItens());
                BigDecimal cmvDevolvido = BigDecimal.ZERO;
                if (dev.getItens() != null) {
                    for (VendaDevolucaoItem item : dev.getItens()) {
                        BigDecimal custoUnit = consolidacaoService.resolverCustoDevolucao(item, vendaOrigem);
                        if (custoUnit != null && custoUnit.compareTo(BigDecimal.ZERO) > 0 && item.getQuantidade() != null) {
                            cmvDevolvido = cmvDevolvido.add(custoUnit.multiply(item.getQuantidade()));
                        }
                    }
                }
                if (cmvDevolvido.compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal estornoCmv = cmvDevolvido.negate();
                    if (contaCmv != null) {
                        acumularConta(acumuladorPorConta, contaCmv, estornoCmv, 1L);
                    } else {
                        somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo, GrupoDreGerencial.CMV, estornoCmv);
                    }
                    lancamentos.add(criarLancamento(
                            "CMV_DEVOLUCAO", dev.getIdVendaDevolucao(), refDev,
                            "Reversao de CMV por devolucao de mercadoria (" + refDev + ")",
                            dataDev, dataDev, dataDev, "REVERSAO_CMV", estornoCmv, "POSITIVO",
                            DreEstruturaModelo.ESTRUTURA_17_LINHAS.get(5), contaCmv, ccDev, filialId,
                            "/sales-history"));
                }
            }

            for (Despesa d : despesaRepository.findAll(
                    consolidacaoService.despesaPeriodoSpec(empresaId, filialId, inicio, fim))) {
                if (d.getStatus() == 0) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(d.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                LocalDate compDate = consolidacaoService.effectiveDespesaCompetencia(d);
                boolean inCompetencia = consolidacaoService.within(compDate, inicio, fim);
                boolean inCaixa = consolidacaoService.within(d.getDataPagamento(), inicio, fim);
                if (!inCompetencia && !inCaixa) {
                    continue;
                }
                BigDecimal valor = DreEstruturaModelo.nvl(d.getValor());
                PlanoContasGerencial conta = resolverContaValida(d.getPlanoContaId(), contasPorId);
                if (inCaixa) {
                    if (conta != null && conta.getNatureza() == NaturezaContaGerencial.CREDITO) {
                        entradasRealizadasCaixa = entradasRealizadasCaixa.add(valor);
                    } else {
                        saidasRealizadasCaixa = saidasRealizadasCaixa.add(valor);
                    }
                }
                if (!inCompetencia) {
                    continue;
                }

                boolean compEstimada = d.getDataCompetencia() == null;
                boolean compPorVencimento = compEstimada && d.getDataEmissao() == null;
                if (compEstimada) {
                    lancamentosCompetenciaEstimada++;
                    if (compPorVencimento) {
                        lancamentosCompetenciaPorVencimento++;
                    }
                }
                String sufixoComp = compPorVencimento
                        ? " [Competencia estimada por vencimento]"
                        : (compEstimada ? " [Competencia estimada por emissao]" : "");

                CentroCusto cc = d.getCentroCustoId() == null ? null : centrosPorId.get(d.getCentroCustoId());
                String docRef = "Despesa #" + d.getIdDespesa();
                String statusOp = (d.getDataPagamento() != null ? "PAGA" : "EM_ABERTO")
                        + (compPorVencimento ? "_COMPETENCIA_ESTIMADA_VENCIMENTO" : (compEstimada ? "_COMPETENCIA_ESTIMADA_EMISSAO" : ""));

                if (conta != null) {
                    if (conta.getTipoConta() == TipoContaGerencial.INVESTIMENTO) {
                        continue;
                    }
                    acumularConta(acumuladorPorConta, conta, valor, 1L);
                    DefinicaoLinhaDre linha = DreEstruturaModelo.resolverLinhaPorGrupo(conta.getGrupoDre(), 10);
                    boolean isLinhaSinalizadaDebito = "+/-".equals(linha.sinal())
                            && conta.getNatureza() == NaturezaContaGerencial.DEBITO;
                    BigDecimal valorLancamento = isLinhaSinalizadaDebito ? valor.negate() : valor;
                    lancamentos.add(criarLancamento(
                            "DESPESA", d.getIdDespesa(), docRef, d.getDescricao() + sufixoComp,
                            compDate, d.getDataEmissao() != null ? d.getDataEmissao() : compDate,
                            d.getDataPagamento(), statusOp, valorLancamento,
                            conta.getNatureza() == NaturezaContaGerencial.CREDITO ? "POSITIVO" : "NEGATIVO",
                            linha, conta, cc, filialId, "/expenses"));
                } else {
                    lancamentosSemClassificacao++;
                    valorSemClassificacao = valorSemClassificacao.add(valor);
                    somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                            GrupoDreGerencial.DESPESA_OPERACIONAL, valor);
                    lancamentos.add(criarLancamento(
                            "DESPESA", d.getIdDespesa(), docRef,
                            d.getDescricao() + " (Pendente de classificacao)" + sufixoComp,
                            compDate, d.getDataEmissao() != null ? d.getDataEmissao() : compDate,
                            d.getDataPagamento(), statusOp, valor, "NEGATIVO",
                            DreEstruturaModelo.ESTRUTURA_17_LINHAS.get(9), null, cc, filialId, "/finance/foundation"));
                }
            }

            for (ContaPagar cp : contaPagarRepository.findAll(
                    consolidacaoService.contaPagarPeriodoSpec(empresaId, filialId, inicio, fim, inicioTime, fimTime))) {
                if (cp.getStatus() == FinanceiroStatus.CANCELADO || cp.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cp.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                LocalDate compDate = consolidacaoService.effectiveContaPagarCompetencia(cp);
                boolean inCompetencia = consolidacaoService.within(compDate, inicio, fim);
                boolean inCaixa = cp.getStatus() == FinanceiroStatus.PAGO
                        && cp.getPagoEm() != null
                        && consolidacaoService.within(cp.getPagoEm().toLocalDate(), inicio, fim);
                if (!inCompetencia && !inCaixa) {
                    continue;
                }
                BigDecimal valor = DreEstruturaModelo.nvl(cp.getValor());
                PlanoContasGerencial conta = resolverContaValida(cp.getPlanoContaId(), contasPorId);
                if (inCaixa) {
                    if (conta != null && conta.getNatureza() == NaturezaContaGerencial.CREDITO) {
                        entradasRealizadasCaixa = entradasRealizadasCaixa.add(valor);
                    } else {
                        saidasRealizadasCaixa = saidasRealizadasCaixa.add(valor);
                    }
                }
                if (!inCompetencia) {
                    continue;
                }

                boolean compEstimada = cp.getDataCompetencia() == null;
                boolean compPorVencimento = compEstimada && cp.getDataEmissao() == null && cp.getCriadoEm() == null;
                if (compEstimada) {
                    lancamentosCompetenciaEstimada++;
                    if (compPorVencimento) {
                        lancamentosCompetenciaPorVencimento++;
                    }
                }
                String sufixoComp = compPorVencimento
                        ? " [Competencia estimada por vencimento]"
                        : (compEstimada ? " [Competencia estimada por emissao]" : "");
                String statusOpCp = cp.getStatus().name()
                        + (compPorVencimento ? "_COMPETENCIA_ESTIMADA_VENCIMENTO" : (compEstimada ? "_COMPETENCIA_ESTIMADA_EMISSAO" : ""));

                CentroCusto cc = cp.getCentroCustoId() == null ? null : centrosPorId.get(cp.getCentroCustoId());
                String docRef = "Conta a Pagar #" + cp.getIdContaPagar();
                LocalDate dataPago = cp.getPagoEm() == null ? null : cp.getPagoEm().toLocalDate();

                if (conta != null) {
                    if (conta.getTipoConta() == TipoContaGerencial.INVESTIMENTO) {
                        continue;
                    }
                    acumularConta(acumuladorPorConta, conta, valor, 1L);
                    DefinicaoLinhaDre linha = DreEstruturaModelo.resolverLinhaPorGrupo(conta.getGrupoDre(), 10);
                    boolean isLinhaSinalizadaDebito = "+/-".equals(linha.sinal())
                            && conta.getNatureza() == NaturezaContaGerencial.DEBITO;
                    BigDecimal valorLancamento = isLinhaSinalizadaDebito ? valor.negate() : valor;
                    lancamentos.add(criarLancamento(
                            "CONTA_PAGAR", cp.getIdContaPagar(), docRef, cp.getDescricao() + sufixoComp,
                            compDate, cp.getDataEmissao() != null ? cp.getDataEmissao() : compDate,
                            dataPago, statusOpCp, valorLancamento,
                            conta.getNatureza() == NaturezaContaGerencial.CREDITO ? "POSITIVO" : "NEGATIVO",
                            linha, conta, cc, filialId, "/finance-operations"));
                } else {
                    lancamentosSemClassificacao++;
                    valorSemClassificacao = valorSemClassificacao.add(valor);
                    somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                            GrupoDreGerencial.DESPESA_OPERACIONAL, valor);
                    lancamentos.add(criarLancamento(
                            "CONTA_PAGAR", cp.getIdContaPagar(), docRef,
                            cp.getDescricao() + " (Pendente de classificacao)" + sufixoComp,
                            compDate, cp.getDataEmissao() != null ? cp.getDataEmissao() : compDate,
                            dataPago, statusOpCp, valor, "NEGATIVO",
                            DreEstruturaModelo.ESTRUTURA_17_LINHAS.get(9), null, cc, filialId, "/finance/foundation"));
                }
            }

            for (ContaReceber crAvulsa : contaReceberRepository.findAll(
                    consolidacaoService.contaReceberAvulsaPeriodoSpec(empresaId, filialId, inicio, fim, inicioTime, fimTime))) {
                if (crAvulsa.getVendaId() != null
                        || crAvulsa.getStatus() == FinanceiroStatus.CANCELADO
                        || crAvulsa.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(crAvulsa.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                LocalDate compDate = consolidacaoService.effectiveContaReceberCompetencia(crAvulsa);
                if (!consolidacaoService.within(compDate, inicio, fim)) {
                    continue;
                }
                BigDecimal valor = DreEstruturaModelo.nvl(crAvulsa.getValorBruto())
                        .subtract(DreEstruturaModelo.nvl(crAvulsa.getDesconto()))
                        .max(DreEstruturaModelo.nvl(crAvulsa.getValorLiquido()));
                if (valor.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                PlanoContasGerencial conta = resolverContaValida(crAvulsa.getPlanoContaId(), contasPorId);
                CentroCusto cc = crAvulsa.getCentroCustoId() == null ? null : centrosPorId.get(crAvulsa.getCentroCustoId());
                String docRef = "Conta a Receber #" + crAvulsa.getIdContaReceber();
                String descCr = "Recebivel avulso (" + docRef + ")";
                LocalDate dataPago = crAvulsa.getPagoEm() == null ? null : crAvulsa.getPagoEm().toLocalDate();

                if (conta != null) {
                    acumularConta(acumuladorPorConta, conta, valor, 1L);
                    DefinicaoLinhaDre linha = DreEstruturaModelo.resolverLinhaPorGrupo(conta.getGrupoDre(), 1);
                    lancamentos.add(criarLancamento(
                            "CONTA_RECEBER", crAvulsa.getIdContaReceber(), docRef, descCr,
                            compDate, crAvulsa.getDataEmissao() != null ? crAvulsa.getDataEmissao() : compDate,
                            dataPago, crAvulsa.getStatus().name(), valor, "POSITIVO",
                            linha, conta, cc, filialId, "/finance-operations"));
                } else {
                    lancamentosSemClassificacao++;
                    valorSemClassificacao = valorSemClassificacao.add(valor);
                    somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                            GrupoDreGerencial.RECEITA_BRUTA, valor);
                    lancamentos.add(criarLancamento(
                            "CONTA_RECEBER", crAvulsa.getIdContaReceber(), docRef,
                            descCr + " (Pendente de classificacao)",
                            compDate, crAvulsa.getDataEmissao() != null ? crAvulsa.getDataEmissao() : compDate,
                            dataPago, crAvulsa.getStatus().name(), valor, "POSITIVO",
                            DreEstruturaModelo.ESTRUTURA_17_LINHAS.get(0), contaReceitaPadrao, cc, filialId,
                            "/finance/foundation"));
                }
            }

            List<ContaReceber> contasReceberCaixa = contaReceberRepository.findAll(
                    consolidacaoService.contaReceberCaixaSpec(empresaId, filialId, inicioTime, fimTime));
            for (ContaReceber cr : contasReceberCaixa) {
                if (cr.getStatus() == FinanceiroStatus.CANCELADO) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                if (cr.getPagoEm() != null
                        && consolidacaoService.within(cr.getPagoEm().toLocalDate(), inicio, fim)
                        && DreEstruturaModelo.nvl(cr.getValorPago()).compareTo(BigDecimal.ZERO) > 0) {
                    entradasRealizadasCaixa = entradasRealizadasCaixa.add(DreEstruturaModelo.nvl(cr.getValorPago()));
                    if (cr.getVendaId() != null) {
                        vendasRecebidasNoCaixa.add(cr.getVendaId());
                    }
                }
            }

            List<CaixaMovimentacao> movsCaixa = caixaMovimentacaoRepository
                    .findByCaixaSessaoEmpresaIdAndCaixaSessaoFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
                            empresaId, filialId, inicioTime, fimTime);
            Set<Long> candidatasFallback = new HashSet<>();
            for (CaixaMovimentacao mov : movsCaixa) {
                if ("VENDA".equalsIgnoreCase(mov.getTipo()) && mov.getReferenciaId() != null
                        && !vendasRecebidasNoCaixa.contains(mov.getReferenciaId())) {
                    candidatasFallback.add(mov.getReferenciaId());
                }
            }
            for (Venda v : vendasPeriodo) {
                if (consolidacaoService.isVendaFinalizada(v) && !vendasRecebidasNoCaixa.contains(v.getIdVenda())) {
                    candidatasFallback.add(v.getIdVenda());
                }
            }
            Set<Long> vendasComCr = buscarVendasComContaReceberEmLote(empresaId, filialId, candidatasFallback);
            for (CaixaMovimentacao mov : movsCaixa) {
                if (!"VENDA".equalsIgnoreCase(mov.getTipo()) || mov.getCriadoEm() == null) {
                    continue;
                }
                if (!consolidacaoService.within(mov.getCriadoEm().toLocalDate(), inicio, fim)) {
                    continue;
                }
                Long vId = mov.getReferenciaId();
                if (vId != null && (vendasRecebidasNoCaixa.contains(vId) || vendasComCr.contains(vId))) {
                    continue;
                }
                entradasRealizadasCaixa = entradasRealizadasCaixa.add(DreEstruturaModelo.nvl(mov.getValor()));
                if (vId != null) {
                    vendasRecebidasNoCaixa.add(vId);
                }
            }
            for (Venda v : vendasPeriodo) {
                if (!consolidacaoService.isVendaFinalizada(v)
                        || vendasRecebidasNoCaixa.contains(v.getIdVenda())
                        || vendasComCr.contains(v.getIdVenda())) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(v.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                LocalDateTime pagoDt = v.getFinalizadoEm() != null ? v.getFinalizadoEm() : v.getRecebidoCaixaEm();
                if (pagoDt != null && consolidacaoService.within(pagoDt.toLocalDate(), inicio, fim)) {
                    entradasRealizadasCaixa = entradasRealizadasCaixa.add(DreEstruturaModelo.nvl(v.getValorTotal()));
                    vendasRecebidasNoCaixa.add(v.getIdVenda());
                }
            }

            List<NotaFiscalEntrada> nfs = notaFiscalEntradaRepository
                    .findByEmpresaIdAndFilialIdAndDataCompetenciaBetweenOrderByDataCompetenciaDesc(
                            empresaId, filialId, inicio, fim);
            nfsEntradaPeriodo += nfs.size();
        }

        montarAvisos(
                avisos,
                acumuladorPorConta,
                valoresSemContaPorGrupo,
                contaTributosVendas,
                lancamentosSemClassificacao,
                valorSemClassificacao,
                lancamentosCompetenciaEstimada,
                lancamentosCompetenciaPorVencimento,
                itensSemCusto,
                nfsEntradaPeriodo);

        return new ApuracaoBruta(
                contasPorId,
                contasPorCodigo,
                acumuladorPorConta,
                valoresSemContaPorGrupo,
                qtdSemContaPorGrupo,
                lancamentos,
                lancamentosSemClassificacao,
                DreEstruturaModelo.scale2(valorSemClassificacao),
                DreEstruturaModelo.scale2(entradasRealizadasCaixa),
                DreEstruturaModelo.scale2(saidasRealizadasCaixa),
                avisos);
    }

    private ApuracaoBruta apurarIntervaloResumidoSql(
            Long empresaId,
            List<Long> filiaisIds,
            Long filialReferenciaPlano,
            Long centroCustoFiltroId,
            LocalDate inicio,
            LocalDate fim) {
        LocalDateTime inicioTime = inicio.atStartOfDay();
        LocalDateTime fimTime = fim.atTime(LocalTime.MAX);
        LocalDateTime fimExclusivo = fim.plusDays(1).atStartOfDay();

        Map<Long, PlanoContasGerencial> contasPorId = new LinkedHashMap<>();
        Map<String, PlanoContasGerencial> contasPorCodigo = new LinkedHashMap<>();
        Set<Long> filiaisPlano = new LinkedHashSet<>(filiaisIds);
        filiaisPlano.add(filialReferenciaPlano);

        for (Long fId : filiaisPlano) {
            for (PlanoContasGerencial conta : planoContasRepository
                    .findByEmpresaIdAndFilialIdOrderByOrdemExibicaoAscCodigoAsc(empresaId, fId)) {
                contasPorId.put(conta.getIdPlanoConta(), conta);
                contasPorCodigo.putIfAbsent(conta.getCodigo(), conta);
            }
        }

        PlanoContasGerencial contaDevolucao = contasPorCodigo.get("2.01");
        PlanoContasGerencial contaDesconto = contasPorCodigo.get("2.02");
        PlanoContasGerencial contaTributosVendas = contasPorCodigo.get("2.03");
        PlanoContasGerencial contaCmv = contasPorCodigo.get("3.01");

        Map<Long, AcumuladorConta> acumuladorPorConta = new LinkedHashMap<>();
        Map<GrupoDreGerencial, BigDecimal> valoresSemContaPorGrupo = new EnumMap<>(GrupoDreGerencial.class);
        Map<GrupoDreGerencial, Long> qtdSemContaPorGrupo = new EnumMap<>(GrupoDreGerencial.class);
        List<String> avisos = new ArrayList<>();

        long lancamentosSemClassificacao = 0L;
        BigDecimal valorSemClassificacao = BigDecimal.ZERO;
        long itensSemCusto = 0L;
        long lancamentosCompetenciaEstimada = 0L;
        long lancamentosCompetenciaPorVencimento = 0L;
        long nfsEntradaPeriodo = 0L;

        BigDecimal entradasRealizadasCaixa = BigDecimal.ZERO;
        BigDecimal saidasRealizadasCaixa = BigDecimal.ZERO;

        if (filiaisIds != null && !filiaisIds.isEmpty()) {
            List<DreVendaResumoDTO> vendasResumo = dreAnaliticoRepository.resumirVendasDetalhadoPorConta(
                    empresaId, filiaisIds, STATUS_VENDA_FINALIZADA, inicio, fim, centroCustoFiltroId, BigDecimal.ZERO);
            for (DreVendaResumoDTO row : vendasResumo) {
                lancamentosCompetenciaEstimada += row.quantidadeCompetenciaEstimada();
                PlanoContasGerencial contaVenda = resolverContaValida(row.planoContaId(), contasPorId);
                boolean pertenceReceitaBruta = contaVenda == null
                        || contaVenda.getGrupoDre() == GrupoDreGerencial.RECEITA_BRUTA;
                BigDecimal valorLiquido = row.totalValorLiquido();
                BigDecimal desconto = pertenceReceitaBruta ? row.totalDesconto() : BigDecimal.ZERO;
                BigDecimal receitaBruta = valorLiquido.add(desconto);

                if (contaVenda != null) {
                    acumularConta(acumuladorPorConta, contaVenda, receitaBruta, row.quantidade());
                } else {
                    lancamentosSemClassificacao += row.quantidade();
                    valorSemClassificacao = valorSemClassificacao.add(valorLiquido);
                    somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                            GrupoDreGerencial.RECEITA_BRUTA, receitaBruta, row.quantidade());
                }

                if (pertenceReceitaBruta && desconto.compareTo(BigDecimal.ZERO) > 0) {
                    if (contaDesconto != null) {
                        acumularConta(acumuladorPorConta, contaDesconto, desconto, row.quantidadeComDesconto());
                    } else {
                        somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                                GrupoDreGerencial.DESCONTOS_CONCEDIDOS, desconto, row.quantidadeComDesconto());
                    }
                }
            }

            DreCmvEItensSemCustoResumoDTO cmvResumo = dreAnaliticoRepository.resumirCmvEItensSemCustoVendasPeriodo(
                    empresaId, filiaisIds, STATUS_VENDA_FINALIZADA, inicio, fim, centroCustoFiltroId, BigDecimal.ZERO);
            if (cmvResumo != null) {
                if (cmvResumo.totalCmv().compareTo(BigDecimal.ZERO) > 0) {
                    if (contaCmv != null) {
                        acumularConta(acumuladorPorConta, contaCmv, cmvResumo.totalCmv(), cmvResumo.vendasComCmv());
                    } else {
                        somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                                GrupoDreGerencial.CMV, cmvResumo.totalCmv(), cmvResumo.vendasComCmv());
                    }
                }
                itensSemCusto += cmvResumo.itensSemCusto();
            }

            for (Long filialId : filiaisIds) {
                Map<Long, Venda> vendasDevolucaoCache = new HashMap<>();
                List<VendaDevolucao> devolucoes = vendaDevolucaoRepository
                        .findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
                                empresaId, filialId, inicioTime, fimTime);
                for (VendaDevolucao dev : devolucoes) {
                    if (dev.getTipo() == TipoDevolucao.TROCA) {
                        continue;
                    }
                    Venda vendaOrigem = dev.getVendaOriginalId() == null
                            ? null
                            : vendasDevolucaoCache.computeIfAbsent(dev.getVendaOriginalId(), id -> vendaRepository
                                    .findReadOnlyByIdVendaAndEmpresaIdAndFilialId(id, empresaId, filialId).orElse(null));
                    if (centroCustoFiltroId != null
                            && (vendaOrigem == null || !Objects.equals(vendaOrigem.getCentroCustoId(), centroCustoFiltroId))) {
                        continue;
                    }
                    BigDecimal ajuste = DreEstruturaModelo.nvl(dev.getValorAjuste()).max(BigDecimal.ZERO);
                    if (ajuste.compareTo(BigDecimal.ZERO) > 0) {
                        if (contaDevolucao != null) {
                            acumularConta(acumuladorPorConta, contaDevolucao, ajuste, 1L);
                        } else {
                            somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                                    GrupoDreGerencial.DEVOLUCOES_CANCELAMENTOS, ajuste);
                        }
                    }

                    Hibernate.initialize(dev.getItens());
                    BigDecimal cmvDevolvido = BigDecimal.ZERO;
                    if (dev.getItens() != null) {
                        for (VendaDevolucaoItem item : dev.getItens()) {
                            BigDecimal custoUnit = consolidacaoService.resolverCustoDevolucao(item, vendaOrigem);
                            if (custoUnit != null && custoUnit.compareTo(BigDecimal.ZERO) > 0 && item.getQuantidade() != null) {
                                cmvDevolvido = cmvDevolvido.add(custoUnit.multiply(item.getQuantidade()));
                            }
                        }
                    }
                    if (cmvDevolvido.compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal estornoCmv = cmvDevolvido.negate();
                        if (contaCmv != null) {
                            acumularConta(acumuladorPorConta, contaCmv, estornoCmv, 1L);
                        } else {
                            somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo, GrupoDreGerencial.CMV, estornoCmv);
                        }
                    }
                }
            }

            for (DreDespesaCompetenciaResumoDTO row : dreAnaliticoRepository.resumirDespesasCompetenciaPorConta(
                    empresaId, filiaisIds, inicio, fim, centroCustoFiltroId)) {
                lancamentosCompetenciaEstimada += row.quantidadeCompetenciaEstimada();
                lancamentosCompetenciaPorVencimento += row.quantidadeCompetenciaPorVencimento();
                PlanoContasGerencial conta = resolverContaValida(row.planoContaId(), contasPorId);
                if (conta != null) {
                    if (conta.getTipoConta() == TipoContaGerencial.INVESTIMENTO) {
                        continue;
                    }
                    acumularConta(acumuladorPorConta, conta, row.totalValor(), row.quantidade());
                } else {
                    lancamentosSemClassificacao += row.quantidade();
                    valorSemClassificacao = valorSemClassificacao.add(row.totalValor());
                    somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                            GrupoDreGerencial.DESPESA_OPERACIONAL, row.totalValor(), row.quantidade());
                }
            }

            for (DreMovimentoResumoDTO row : dreAnaliticoRepository.resumirDespesasCaixaPorConta(
                    empresaId, filiaisIds, inicio, fim, centroCustoFiltroId)) {
                PlanoContasGerencial conta = resolverContaValida(row.planoContaId(), contasPorId);
                if (conta != null && conta.getNatureza() == NaturezaContaGerencial.CREDITO) {
                    entradasRealizadasCaixa = entradasRealizadasCaixa.add(row.totalValor());
                } else {
                    saidasRealizadasCaixa = saidasRealizadasCaixa.add(row.totalValor());
                }
            }

            for (DreDespesaCompetenciaResumoDTO row : dreAnaliticoRepository.resumirContasPagarCompetenciaPorConta(
                    empresaId, filiaisIds, STATUS_FINANCEIRO_EXCLUIDO, inicio, fim, centroCustoFiltroId)) {
                lancamentosCompetenciaEstimada += row.quantidadeCompetenciaEstimada();
                lancamentosCompetenciaPorVencimento += row.quantidadeCompetenciaPorVencimento();
                PlanoContasGerencial conta = resolverContaValida(row.planoContaId(), contasPorId);
                if (conta != null) {
                    if (conta.getTipoConta() == TipoContaGerencial.INVESTIMENTO) {
                        continue;
                    }
                    acumularConta(acumuladorPorConta, conta, row.totalValor(), row.quantidade());
                } else {
                    lancamentosSemClassificacao += row.quantidade();
                    valorSemClassificacao = valorSemClassificacao.add(row.totalValor());
                    somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                            GrupoDreGerencial.DESPESA_OPERACIONAL, row.totalValor(), row.quantidade());
                }
            }

            for (DreMovimentoResumoDTO row : dreAnaliticoRepository.resumirContasPagarCaixaPorConta(
                    empresaId, filiaisIds, FinanceiroStatus.PAGO, inicioTime, fimExclusivo, centroCustoFiltroId)) {
                PlanoContasGerencial conta = resolverContaValida(row.planoContaId(), contasPorId);
                if (conta != null && conta.getNatureza() == NaturezaContaGerencial.CREDITO) {
                    entradasRealizadasCaixa = entradasRealizadasCaixa.add(row.totalValor());
                } else {
                    saidasRealizadasCaixa = saidasRealizadasCaixa.add(row.totalValor());
                }
            }

            for (DreMovimentoResumoDTO row : dreAnaliticoRepository.resumirContasReceberAvulsasPorConta(
                    empresaId, filiaisIds, STATUS_FINANCEIRO_EXCLUIDO, inicio, fim, centroCustoFiltroId, BigDecimal.ZERO)) {
                PlanoContasGerencial conta = resolverContaValida(row.planoContaId(), contasPorId);
                if (conta != null) {
                    acumularConta(acumuladorPorConta, conta, row.totalValor(), row.quantidade());
                } else {
                    lancamentosSemClassificacao += row.quantidade();
                    valorSemClassificacao = valorSemClassificacao.add(row.totalValor());
                    somarSemConta(valoresSemContaPorGrupo, qtdSemContaPorGrupo,
                            GrupoDreGerencial.RECEITA_BRUTA, row.totalValor(), row.quantidade());
                }
            }

            SaldoValorResumoDTO crCaixa = dreAnaliticoRepository.somarContasReceberCaixaPeriodo(
                    empresaId, filiaisIds, FinanceiroStatus.CANCELADO, inicioTime, fimExclusivo, centroCustoFiltroId, BigDecimal.ZERO);
            if (crCaixa != null) {
                entradasRealizadasCaixa = entradasRealizadasCaixa.add(crCaixa.total());
            }

            entradasRealizadasCaixa = entradasRealizadasCaixa.add(apurarEntradasCaixaVendaSemCrLinear(
                    empresaId, filiaisIds, inicioTime, fimExclusivo, centroCustoFiltroId));

            DreContagemResumoDTO nfsResumo = dreAnaliticoRepository.contarNotasFiscaisEntradaPeriodo(
                    empresaId, filiaisIds, inicio, fim);
            if (nfsResumo != null) {
                nfsEntradaPeriodo = nfsResumo.total();
            }
        }

        montarAvisos(
                avisos,
                acumuladorPorConta,
                valoresSemContaPorGrupo,
                contaTributosVendas,
                lancamentosSemClassificacao,
                valorSemClassificacao,
                lancamentosCompetenciaEstimada,
                lancamentosCompetenciaPorVencimento,
                itensSemCusto,
                nfsEntradaPeriodo);

        return new ApuracaoBruta(
                contasPorId,
                contasPorCodigo,
                acumuladorPorConta,
                valoresSemContaPorGrupo,
                qtdSemContaPorGrupo,
                List.of(),
                lancamentosSemClassificacao,
                DreEstruturaModelo.scale2(valorSemClassificacao),
                DreEstruturaModelo.scale2(entradasRealizadasCaixa),
                DreEstruturaModelo.scale2(saidasRealizadasCaixa),
                avisos);
    }

    private BigDecimal apurarEntradasCaixaVendaSemCrLinear(
            Long empresaId,
            List<Long> filiaisIds,
            LocalDateTime inicioTime,
            LocalDateTime fimExclusivo,
            Long centroCustoFiltroId) {
        List<DreCaixaMovVendaProjecaoDTO> movsCaixa = dreAnaliticoRepository
                .listarCaixaMovimentacoesVendaPeriodo(empresaId, filiaisIds, inicioTime, fimExclusivo);
        List<DreVendaCaixaFallbackProjecaoDTO> vendasCaixa = dreAnaliticoRepository
                .listarVendasCaixaFallbackPeriodo(
                        empresaId, filiaisIds, STATUS_VENDA_FINALIZADA, inicioTime, fimExclusivo, centroCustoFiltroId);

        if (movsCaixa.isEmpty() && vendasCaixa.isEmpty()) {
            return BigDecimal.ZERO;
        }

        Set<DreFilialVendaIdDTO> vendasComCr = new HashSet<>();
        boolean precisaConsultarCr = !vendasCaixa.isEmpty();
        if (!precisaConsultarCr) {
            for (DreCaixaMovVendaProjecaoDTO mov : movsCaixa) {
                if (mov.referenciaId() != null) {
                    precisaConsultarCr = true;
                    break;
                }
            }
        }
        if (precisaConsultarCr) {
            vendasComCr.addAll(dreAnaliticoRepository.listarFilialVendaIdsComContaReceber(empresaId, filiaisIds));
        }

        BigDecimal total = BigDecimal.ZERO;
        Set<DreFilialVendaIdDTO> vendasComMovCaixa = new HashSet<>(Math.max(16, movsCaixa.size()));

        for (DreCaixaMovVendaProjecaoDTO mov : movsCaixa) {
            if (mov.referenciaId() == null) {
                total = total.add(mov.valor());
                continue;
            }
            DreFilialVendaIdDTO chave = new DreFilialVendaIdDTO(mov.filialId(), mov.referenciaId());
            boolean primeiraOcorrencia = vendasComMovCaixa.add(chave);
            if (primeiraOcorrencia && !vendasComCr.contains(chave)) {
                total = total.add(mov.valor());
            }
        }

        for (DreVendaCaixaFallbackProjecaoDTO venda : vendasCaixa) {
            DreFilialVendaIdDTO chave = new DreFilialVendaIdDTO(venda.filialId(), venda.idVenda());
            if (!vendasComCr.contains(chave) && !vendasComMovCaixa.contains(chave)) {
                total = total.add(venda.valorTotal());
            }
        }

        return total;
    }

    private Set<Long> buscarVendasComContaReceberEmLote(Long empresaId, Long filialId, Set<Long> candidatas) {
        Set<Long> vendasComCr = new HashSet<>();
        if (candidatas == null || candidatas.isEmpty()) {
            return vendasComCr;
        }
        List<Long> ids = new ArrayList<>(candidatas);
        for (int i = 0; i < ids.size(); i += BATCH_LOOKUP_CHUNK_SIZE) {
            List<Long> chunk = ids.subList(i, Math.min(i + BATCH_LOOKUP_CHUNK_SIZE, ids.size()));
            for (DreIdResumoDTO dto : dreAnaliticoRepository.listarVendasIdsComContaReceber(empresaId, filialId, chunk)) {
                if (dto.id() != null) {
                    vendasComCr.add(dto.id());
                }
            }
        }
        return vendasComCr;
    }

    private void montarAvisos(
            List<String> avisos,
            Map<Long, AcumuladorConta> acumuladorPorConta,
            Map<GrupoDreGerencial, BigDecimal> valoresSemContaPorGrupo,
            PlanoContasGerencial contaTributosVendas,
            long lancamentosSemClassificacao,
            BigDecimal valorSemClassificacao,
            long lancamentosCompetenciaEstimada,
            long lancamentosCompetenciaPorVencimento,
            long itensSemCusto,
            long nfsEntradaPeriodo) {
        avisos.add("Demonstracao gerencial pelo regime de competencia para apoio a decisao; nao substitui escrituracao contabil ou fiscal oficial.");
        if (lancamentosSemClassificacao > 0) {
            avisos.add("Existem " + lancamentosSemClassificacao + " lancamento(s) (R$ "
                    + DreEstruturaModelo.scale2(valorSemClassificacao)
                    + ") pendentes de classificacao no plano de contas; seus valores foram preservados na DRE para nao distorcer o resultado.");
        }
        if (lancamentosCompetenciaEstimada > 0) {
            avisos.add("Existem " + lancamentosCompetenciaEstimada
                    + " lancamento(s) sem data de competencia explicita ("
                    + lancamentosCompetenciaPorVencimento
                    + " estimado(s) pela data de vencimento); recomenda-se informar a data de competencia real do fato gerador.");
        }
        if (itensSemCusto > 0) {
            avisos.add("Existem " + itensSemCusto
                    + " item(ns) vendidos no periodo sem custo unitario cadastrado; revise o custo dos produtos para precisao total do CMV.");
        }
        if (nfsEntradaPeriodo > 0) {
            avisos.add("Foram registradas " + nfsEntradaPeriodo
                    + " nota(s) fiscal(is) de entrada no periodo; compras de estoque nao entram como despesa operacional para nao duplicar com o CMV.");
        }
        BigDecimal tribVendasVal = DreEstruturaModelo.somaGrupo(acumuladorPorConta, valoresSemContaPorGrupo, GrupoDreGerencial.TRIBUTOS_SOBRE_VENDAS);
        BigDecimal recBrutaVal = DreEstruturaModelo.somaGrupo(acumuladorPorConta, valoresSemContaPorGrupo, GrupoDreGerencial.RECEITA_BRUTA);
        if (recBrutaVal.compareTo(BigDecimal.ZERO) > 0 && tribVendasVal.compareTo(BigDecimal.ZERO) == 0 && contaTributosVendas != null) {
            avisos.add("Nao ha lancamentos classificados em Tributos sobre Vendas (2.03) no periodo; caso haja impostos sobre faturamento, classifique a guia/provisao na conta 2.03.");
        }
    }

    public JanelaPeriodo resolverPeriodo(FiltroDreRequest f) {
        String tipo = f.tipoPeriodo() == null || f.tipoPeriodo().isBlank()
                ? "MENSAL"
                : f.tipoPeriodo().trim().toUpperCase(Locale.ROOT);

        LocalDate inicio;
        LocalDate fim;
        String rotulo;
        LocalDate compInicio;
        LocalDate compFim;
        String rotuloComp;

        switch (tipo) {
            case "MENSAL" -> {
                YearMonth ym = consolidacaoService.parseCompetencia(f.competencia());
                inicio = ym.atDay(1);
                fim = ym.atEndOfMonth();
                rotulo = formatarRotuloMes(ym);
                YearMonth ymComp = (f.competenciaComparacao() != null && !f.competenciaComparacao().isBlank())
                        ? consolidacaoService.parseCompetencia(f.competenciaComparacao())
                        : ym.minusMonths(1);
                compInicio = ymComp.atDay(1);
                compFim = ymComp.atEndOfMonth();
                rotuloComp = formatarRotuloMes(ymComp);
            }
            case "TRIMESTRAL" -> {
                int ano = f.ano() != null ? f.ano() : LocalDate.now().getYear();
                int tri = f.trimestre() != null ? f.trimestre() : ((LocalDate.now().getMonthValue() - 1) / 3) + 1;
                if (tri < 1 || tri > 4) {
                    throw new IllegalArgumentException("Trimestre deve estar entre 1 e 4.");
                }
                YearMonth m1 = YearMonth.of(ano, (tri - 1) * 3 + 1);
                YearMonth m3 = m1.plusMonths(2);
                inicio = m1.atDay(1);
                fim = m3.atEndOfMonth();
                rotulo = tri + "o Trimestre/" + ano;

                YearMonth compM1 = m1.minusMonths(3);
                YearMonth compM3 = compM1.plusMonths(2);
                compInicio = compM1.atDay(1);
                compFim = compM3.atEndOfMonth();
                int triAnt = ((compM1.getMonthValue() - 1) / 3) + 1;
                rotuloComp = triAnt + "o Trimestre/" + compM1.getYear();
            }
            case "SEMESTRAL" -> {
                int ano = f.ano() != null ? f.ano() : LocalDate.now().getYear();
                int sem = f.semestre() != null ? f.semestre() : (LocalDate.now().getMonthValue() <= 6 ? 1 : 2);
                if (sem < 1 || sem > 2) {
                    throw new IllegalArgumentException("Semestre deve ser 1 ou 2.");
                }
                YearMonth m1 = YearMonth.of(ano, sem == 1 ? 1 : 7);
                YearMonth m6 = m1.plusMonths(5);
                inicio = m1.atDay(1);
                fim = m6.atEndOfMonth();
                rotulo = sem + "o Semestre/" + ano;

                YearMonth compM1 = m1.minusMonths(6);
                YearMonth compM6 = compM1.plusMonths(5);
                compInicio = compM1.atDay(1);
                compFim = compM6.atEndOfMonth();
                int semAnt = compM1.getMonthValue() <= 6 ? 1 : 2;
                rotuloComp = semAnt + "o Semestre/" + compM1.getYear();
            }
            case "ANUAL" -> {
                int ano = f.ano() != null ? f.ano() : LocalDate.now().getYear();
                if (ano < 2000 || ano > 2100) {
                    throw new IllegalArgumentException("Ano invalido para apuracao da DRE.");
                }
                inicio = LocalDate.of(ano, 1, 1);
                fim = LocalDate.of(ano, 12, 31);
                rotulo = "Ano " + ano;
                compInicio = LocalDate.of(ano - 1, 1, 1);
                compFim = LocalDate.of(ano - 1, 12, 31);
                rotuloComp = "Ano " + (ano - 1);
            }
            case "PERSONALIZADO" -> {
                if (f.dataInicio() == null || f.dataFim() == null) {
                    throw new IllegalArgumentException("Para periodo PERSONALIZADO informe dataInicio e dataFim.");
                }
                if (f.dataFim().isBefore(f.dataInicio())) {
                    throw new IllegalArgumentException("dataFim nao pode ser anterior a dataInicio.");
                }
                long dias = ChronoUnit.DAYS.between(f.dataInicio(), f.dataFim()) + 1;
                if (dias > DreEstruturaModelo.MAX_DIAS_PERIODO) {
                    throw new IllegalArgumentException("Periodo personalizado excede o limite de " + DreEstruturaModelo.MAX_DIAS_PERIODO + " dias.");
                }
                inicio = f.dataInicio();
                fim = f.dataFim();
                rotulo = inicio + " a " + fim;
                compInicio = inicio.minusDays(dias);
                compFim = inicio.minusDays(1);
                rotuloComp = compInicio + " a " + compFim;
            }
            default -> throw new IllegalArgumentException(
                    "tipoPeriodo invalido. Valores aceitos: MENSAL, TRIMESTRAL, SEMESTRAL, ANUAL, PERSONALIZADO.");
        }

        if (f.comparacaoInicio() != null && f.comparacaoFim() != null) {
            if (f.comparacaoFim().isBefore(f.comparacaoInicio())) {
                throw new IllegalArgumentException("comparacaoFim nao pode ser anterior a comparacaoInicio.");
            }
            compInicio = f.comparacaoInicio();
            compFim = f.comparacaoFim();
            rotuloComp = compInicio + " a " + compFim;
        }

        return new JanelaPeriodo(tipo, rotulo, inicio, fim, rotuloComp, compInicio, compFim);
    }

    public EscopoFiliais resolverEscopoFiliais(
            Long filialSolicitadaId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        List<FilialInfo> filiaisEmpresa = listarFiliaisEmpresa(empresaId, currentFilialId);
        if (Boolean.TRUE.equals(consolidarFiliais)) {
            List<Long> ids = filiaisEmpresa.stream().map(FilialInfo::idFilial).toList();
            return new EscopoFiliais(ids, currentFilialId, null, "Consolidado Empresa (" + ids.size() + " filial/is)", true);
        }
        Long alvoId = filialSolicitadaId == null ? currentFilialId : filialSolicitadaId;
        FilialInfo info = filiaisEmpresa.stream()
                .filter(f -> Objects.equals(f.idFilial(), alvoId))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Filial nao encontrada no escopo da empresa ativa."));
        return new EscopoFiliais(List.of(alvoId), alvoId, alvoId, info.nome(), false);
    }

    public List<FilialInfo> listarFiliaisEmpresa(Long empresaId, Long currentFilialId) {
        List<Filial> cadastradas = filialRepository.findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(empresaId);
        Map<Long, FilialInfo> mapa = new LinkedHashMap<>();
        for (Filial f : cadastradas) {
            if (f.getStatus() != 0) {
                mapa.put(f.getIdFilial(), new FilialInfo(
                        f.getIdFilial(),
                        f.getCodigo() == null ? "FIL-" + f.getIdFilial() : f.getCodigo(),
                        f.getNome()));
            }
        }
        if (currentFilialId != null && !mapa.containsKey(currentFilialId)) {
            mapa.put(currentFilialId, new FilialInfo(
                    currentFilialId,
                    "FIL-" + currentFilialId,
                    "Filial #" + currentFilialId));
        }
        return List.copyOf(mapa.values());
    }

    public CentroCusto validarCentroCustoFiltro(Long centroCustoId, Long empresaId, Long filialId) {
        if (centroCustoId == null) {
            return null;
        }
        return centroCustoRepository.findByIdCentroCustoAndEmpresaIdAndFilialId(centroCustoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Centro de custo nao encontrado no escopo do tenant."));
    }

    public Set<Long> resolverContasComDescendentes(Long planoContaId, Map<Long, PlanoContasGerencial> contasPorId) {
        if (planoContaId == null || planoContaId <= 0) {
            return Set.of();
        }
        if (!contasPorId.containsKey(planoContaId)) {
            throw new EntityNotFoundException("Conta gerencial nao encontrada no plano de contas do tenant.");
        }
        Set<Long> resultado = new LinkedHashSet<>();
        resultado.add(planoContaId);
        boolean adicionou = true;
        int guard = 0;
        while (adicionou && guard++ < 20) {
            adicionou = false;
            for (PlanoContasGerencial c : contasPorId.values()) {
                if (c.getContaPaiId() != null && resultado.contains(c.getContaPaiId())
                        && resultado.add(c.getIdPlanoConta())) {
                    adicionou = true;
                }
            }
        }
        Set<String> codigosAlvo = new LinkedHashSet<>();
        for (Long id : resultado) {
            PlanoContasGerencial c = contasPorId.get(id);
            if (c != null && c.getCodigo() != null) {
                codigosAlvo.add(c.getCodigo());
            }
        }
        for (PlanoContasGerencial c : contasPorId.values()) {
            if (c.getCodigo() != null && codigosAlvo.contains(c.getCodigo())) {
                resultado.add(c.getIdPlanoConta());
            }
        }
        return resultado;
    }

    public void requireTenant(Long empresaId, Long filialId) {
        if (empresaId == null || filialId == null) {
            throw new IllegalArgumentException("Empresa e filial ativas sao obrigatorias.");
        }
    }

    public String formatarRotuloMes(YearMonth ym) {
        String[] nomes = {"Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez"};
        return nomes[ym.getMonthValue() - 1] + "/" + ym.getYear();
    }

    private PlanoContasGerencial resolverContaValida(Long planoContaId, Map<Long, PlanoContasGerencial> contasPorId) {
        if (planoContaId == null || planoContaId <= 0) {
            return null;
        }
        return contasPorId.get(planoContaId);
    }

    private void acumularConta(
            Map<Long, AcumuladorConta> mapa,
            PlanoContasGerencial conta,
            BigDecimal valor,
            long qtd) {
        if (conta == null || conta.getIdPlanoConta() == null) {
            return;
        }
        AcumuladorConta acc = mapa.computeIfAbsent(
                conta.getIdPlanoConta(),
                ignored -> new AcumuladorConta(conta));
        acc.acumular(valor, qtd);
    }

    private void somarSemConta(
            Map<GrupoDreGerencial, BigDecimal> valores,
            Map<GrupoDreGerencial, Long> quantidades,
            GrupoDreGerencial grupo,
            BigDecimal valor) {
        somarSemConta(valores, quantidades, grupo, valor, 1L);
    }

    private void somarSemConta(
            Map<GrupoDreGerencial, BigDecimal> valores,
            Map<GrupoDreGerencial, Long> quantidades,
            GrupoDreGerencial grupo,
            BigDecimal valor,
            long qtd) {
        valores.merge(grupo, DreEstruturaModelo.nvl(valor), BigDecimal::add);
        quantidades.merge(grupo, qtd, Long::sum);
    }

    private DreLancamentoOrigemDTO criarLancamento(
            String origemTipo,
            Long registroId,
            String documentoReferencia,
            String descricao,
            LocalDate dataCompetencia,
            LocalDate dataEmissao,
            LocalDate dataLiquidacaoCaixa,
            String statusOperacional,
            BigDecimal valorCompetencia,
            String impactoDre,
            DefinicaoLinhaDre linha,
            PlanoContasGerencial conta,
            CentroCusto cc,
            Long filialId,
            String rotaFrontend) {
        return new DreLancamentoOrigemDTO(
                origemTipo,
                registroId,
                documentoReferencia,
                descricao,
                dataCompetencia,
                dataEmissao,
                dataLiquidacaoCaixa,
                statusOperacional,
                DreEstruturaModelo.scale2(valorCompetencia),
                impactoDre,
                linha.numero(),
                linha.codigo(),
                linha.titulo(),
                conta == null ? null : conta.getIdPlanoConta(),
                conta == null ? null : conta.getCodigo(),
                conta == null ? "Pendente de Classificacao" : conta.getNome(),
                conta == null ? null : conta.getGrupoDre(),
                cc == null ? null : cc.getIdCentroCusto(),
                cc == null ? null : cc.getCodigo(),
                cc == null ? null : cc.getNome(),
                filialId,
                rotaFrontend);
    }
}
