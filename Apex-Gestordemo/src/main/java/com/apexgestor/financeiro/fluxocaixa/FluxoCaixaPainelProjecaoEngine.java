package com.apexgestor.financeiro.fluxocaixa;

import DTO.ConciliacaoResumoResponseDTO;
import DTO.ContaFinanceiraResponseDTO;
import DTO.DiagnosticoLiquidezDTO;
import DTO.DreGerencialResponseDTO;
import DTO.FluxoCaixaCenarioProjecaoDTO;
import DTO.FluxoCaixaDiaCalendarioDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.FluxoCaixaPrevistoItemDTO;
import DTO.FluxoCaixaSimulacaoRequestDTO;
import DTO.MovimentacaoFinanceiraResponseDTO;
import Model.CaixaMovimentacao;
import Model.CentroCusto;
import Model.ContaFinanceira;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.FinanceiroStatus;
import Model.ModalidadeRecebivel;
import Model.MovimentacaoFinanceira;
import Model.OrigemMovimentacaoFinanceira;
import Model.PlanoContasGerencial;
import Model.TipoMovimentacaoFinanceira;
import Repository.CaixaMovimentacaoRepository;
import Repository.ContaFinanceiraRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.MovimentacaoFinanceiraRepository;
import Service.DreGerencialService;
import com.apexgestor.financeiro.analitico.DreIdResumoDTO;
import com.apexgestor.financeiro.analitico.FluxoCaixaAnaliticoRepository;
import com.apexgestor.financeiro.analitico.FluxoCartaoResumoDTO;
import com.apexgestor.financeiro.analitico.FluxoMovimentacaoTipoResumoDTO;
import com.apexgestor.financeiro.analitico.SaldoValorResumoDTO;
import java.util.EnumSet;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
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
import org.springframework.stereotype.Component;

/**
 * Consolidacao do Painel de Fluxo de Caixa (Realizado/Previsto/Calendario),
 * simulador de cenarios 7/15/30/60/90d, diagnostico de liquidez e agregacoes SQL read-only.
 */
@Component
public class FluxoCaixaPainelProjecaoEngine {

    private static final EnumSet<FinanceiroStatus> STATUS_EXCLUIDO_FLUXO = EnumSet.of(
            FinanceiroStatus.CANCELADO,
            FinanceiroStatus.DEVOLVIDO);

    private static final EnumSet<FinanceiroStatus> STATUS_ABERTO_FLUXO = EnumSet.of(
            FinanceiroStatus.ABERTO,
            FinanceiroStatus.PARCIAL);

    private static final EnumSet<ModalidadeRecebivel> MODALIDADES_CARTAO = EnumSet.of(
            ModalidadeRecebivel.CARTAO_CREDITO,
            ModalidadeRecebivel.CARTAO_DEBITO);

    private final ContaFinanceiraRepository contaFinanceiraRepository;
    private final MovimentacaoFinanceiraRepository movimentacaoRepository;
    private final ContaPagarRepository contaPagarRepository;
    private final ContaReceberRepository contaReceberRepository;
    private final DespesaRepository despesaRepository;
    private final CaixaMovimentacaoRepository caixaMovimentacaoRepository;
    private final DreGerencialService dreGerencialService;
    private final FluxoCaixaAnaliticoRepository fluxoCaixaAnaliticoRepository;
    private final ConciliacaoBancariaService conciliacaoService;
    private final FluxoCaixaSupport support;

    public FluxoCaixaPainelProjecaoEngine(
            ContaFinanceiraRepository contaFinanceiraRepository,
            MovimentacaoFinanceiraRepository movimentacaoRepository,
            ContaPagarRepository contaPagarRepository,
            ContaReceberRepository contaReceberRepository,
            DespesaRepository despesaRepository,
            CaixaMovimentacaoRepository caixaMovimentacaoRepository,
            DreGerencialService dreGerencialService,
            FluxoCaixaAnaliticoRepository fluxoCaixaAnaliticoRepository,
            ConciliacaoBancariaService conciliacaoService,
            FluxoCaixaSupport support) {
        this.contaFinanceiraRepository = contaFinanceiraRepository;
        this.movimentacaoRepository = movimentacaoRepository;
        this.contaPagarRepository = contaPagarRepository;
        this.contaReceberRepository = contaReceberRepository;
        this.despesaRepository = despesaRepository;
        this.caixaMovimentacaoRepository = caixaMovimentacaoRepository;
        this.dreGerencialService = dreGerencialService;
        this.fluxoCaixaAnaliticoRepository = fluxoCaixaAnaliticoRepository;
        this.conciliacaoService = conciliacaoService;
        this.support = support;
    }

    public List<FluxoMovimentacaoTipoResumoDTO> resumirMovimentacoesSql(
            Long empresaId,
            List<Long> filiaisIds,
            LocalDate inicio,
            LocalDate fim,
            Long contaFinanceiraId,
            Long centroCustoId) {
        return fluxoCaixaAnaliticoRepository.resumirMovimentacoesAtivasPorTipo(
                empresaId, filiaisIds, inicio, fim, contaFinanceiraId, centroCustoId);
    }

    public FluxoCaixaPainelResponseDTO consultarPainelFluxoCaixa(
            LocalDate dataInicioParam,
            LocalDate dataFimParam,
            Long contaFinanceiraFiltroId,
            Long centroCustoFiltroId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        support.requireTenant(empresaId, currentFilialId);
        LocalDate hoje = LocalDate.now();
        LocalDate inicio = dataInicioParam != null ? dataInicioParam : hoje.withDayOfMonth(1);
        LocalDate fim = dataFimParam != null ? dataFimParam : hoje.plusDays(30);
        if (fim.isBefore(inicio)) {
            throw new IllegalArgumentException("A data final nao pode ser anterior a data inicial.");
        }

        List<Long> filiaisEscopo = support.resolverFiliaisEscopo(filialFiltroId, consolidarFiliais, empresaId, currentFilialId);
        boolean isConsolidado = Boolean.TRUE.equals(consolidarFiliais);
        Map<Long, String> nomesFiliais = support.mapaNomesFiliais(empresaId, currentFilialId);
        String rotuloFilial = isConsolidado
                ? "Consolidado Empresa (" + filiaisEscopo.size() + " filial/is)"
                : nomesFiliais.getOrDefault(filiaisEscopo.get(0), "Filial #" + filiaisEscopo.get(0));

        Map<Long, ContaFinanceira> contasPorId = new LinkedHashMap<>();
        List<ContaFinanceiraResponseDTO> contasDtos = new ArrayList<>();
        BigDecimal saldoInicialTotal = BigDecimal.ZERO;
        BigDecimal saldoAtualContas = BigDecimal.ZERO;

        for (Long fId : filiaisEscopo) {
            for (ContaFinanceira c : contaFinanceiraRepository.findByEmpresaIdAndFilialIdOrderByPadraoDescNomeAsc(empresaId, fId)) {
                contasPorId.put(c.getIdContaFinanceira(), c);
                if (contaFinanceiraFiltroId != null && !Objects.equals(c.getIdContaFinanceira(), contaFinanceiraFiltroId)) {
                    continue;
                }
                if (c.isAtivo()) {
                    saldoInicialTotal = saldoInicialTotal.add(support.nvl(c.getSaldoInicial()));
                    saldoAtualContas = saldoAtualContas.add(support.nvl(c.getSaldoAtual()));
                }
                contasDtos.add(support.toContaResponse(c, nomesFiliais.getOrDefault(fId, "Filial #" + fId)));
            }
        }

        Map<Long, PlanoContasGerencial> planosPorId = support.carregarPlanosPorId(empresaId, filiaisEscopo);
        Map<Long, CentroCusto> centrosPorId = support.carregarCentrosPorId(empresaId, filiaisEscopo);
        Map<Long, String> clientesPorId = support.carregarClientesPorId(empresaId, filiaisEscopo);
        Map<Long, String> fornecedoresPorId = support.carregarFornecedoresPorId(empresaId, filiaisEscopo);

        LocalDateTime inicioDt = inicio.atStartOfDay();
        LocalDateTime fimDt = fim.atTime(LocalTime.MAX);
        LocalDateTime fimExclusivo = fim.plusDays(1).atStartOfDay();

        Map<Long, List<ContaReceber>> contasReceberPorFilial = new LinkedHashMap<>();
        Map<Long, List<ContaPagar>> contasPagarPorFilial = new LinkedHashMap<>();
        Map<Long, List<Despesa>> despesasPorFilial = new LinkedHashMap<>();
        for (Long fId : filiaisEscopo) {
            contasReceberPorFilial.put(fId, carregarContasReceberRelevantesFluxoCaixa(
                    empresaId, fId, inicioDt, fimExclusivo));
            contasPagarPorFilial.put(fId, contaPagarRepository.findByEmpresaIdAndFilialIdOrderByVencimentoDesc(empresaId, fId));
            despesasPorFilial.put(fId, despesaRepository.findByEmpresaIdAndFilialIdOrderByDataVencimentoDesc(empresaId, fId));
        }

        List<MovimentacaoFinanceiraResponseDTO> movsRealizadas = new ArrayList<>();
        BigDecimal entradasRealizadas = BigDecimal.ZERO;
        BigDecimal saidasRealizadas = BigDecimal.ZERO;
        BigDecimal transferenciasVolume = BigDecimal.ZERO;
        BigDecimal taxasCartaoRealizadas = BigDecimal.ZERO;
        BigDecimal estornosVolume = BigDecimal.ZERO;

        Set<String> origensJaContabilizadasNoLedger = new HashSet<>();

        for (Long fId : filiaisEscopo) {
            List<MovimentacaoFinanceira> movs = contaFinanceiraFiltroId != null
                    ? movimentacaoRepository.findByEmpresaIdAndFilialIdAndContaFinanceiraIdAndDataMovimentacaoBetweenOrderByDataMovimentacaoDescIdMovimentacaoFinanceiraDesc(
                            empresaId, fId, contaFinanceiraFiltroId, inicio, fim)
                    : movimentacaoRepository.findByEmpresaIdAndFilialIdAndDataMovimentacaoBetweenOrderByDataMovimentacaoDescIdMovimentacaoFinanceiraDesc(
                            empresaId, fId, inicio, fim);

            for (MovimentacaoFinanceira m : movs) {
                if (centroCustoFiltroId != null && !Objects.equals(m.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                movsRealizadas.add(support.toMovimentacaoResponse(m, contasPorId, planosPorId, centrosPorId));

                if (m.getOrigemId() != null && !m.isEstornado()) {
                    if (m.getOrigemTipo() == OrigemMovimentacaoFinanceira.CONTA_RECEBER
                            || m.getOrigemTipo() == OrigemMovimentacaoFinanceira.LIQUIDACAO_CARTAO
                            || m.getOrigemTipo() == OrigemMovimentacaoFinanceira.ANTECIPACAO_RECEBIVEL) {
                        origensJaContabilizadasNoLedger.add("CR:" + fId + ":" + m.getOrigemId());
                    } else if (m.getOrigemTipo() == OrigemMovimentacaoFinanceira.CONTA_PAGAR) {
                        origensJaContabilizadasNoLedger.add("CP:" + fId + ":" + m.getOrigemId());
                    } else if (m.getOrigemTipo() == OrigemMovimentacaoFinanceira.DESPESA) {
                        origensJaContabilizadasNoLedger.add("DESP:" + fId + ":" + m.getOrigemId());
                    }
                }

                if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.ESTORNO) {
                    estornosVolume = estornosVolume.add(support.nvl(m.getValorLiquido()).abs());
                    continue;
                }
                if (m.isEstornado()) {
                    continue;
                }

                if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_SAIDA) {
                    transferenciasVolume = transferenciasVolume.add(support.nvl(m.getValorLiquido()));
                    if (contaFinanceiraFiltroId != null) {
                        saidasRealizadas = saidasRealizadas.add(support.nvl(m.getValorLiquido()));
                    }
                } else if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_ENTRADA) {
                    if (contaFinanceiraFiltroId != null) {
                        entradasRealizadas = entradasRealizadas.add(support.nvl(m.getValorLiquido()));
                    }
                } else if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.ENTRADA) {
                    entradasRealizadas = entradasRealizadas.add(support.nvl(m.getValorLiquido()));
                    taxasCartaoRealizadas = taxasCartaoRealizadas.add(support.nvl(m.getValorTaxa()));
                } else if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.SAIDA) {
                    saidasRealizadas = saidasRealizadas.add(support.nvl(m.getValorLiquido()));
                }
            }

            Set<Long> vendasCaixaContabilizadas = new HashSet<>();
            Set<Long> vendasComContaReceberAtiva = new HashSet<>();

            for (ContaReceber cr : contasReceberPorFilial.getOrDefault(fId, List.of())) {
                if (cr.getStatus() == FinanceiroStatus.CANCELADO || cr.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                if (cr.getVendaId() != null) {
                    vendasComContaReceberAtiva.add(cr.getVendaId());
                }
                if (contaFinanceiraFiltroId != null && !Objects.equals(cr.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                if (cr.getVendaId() != null && support.nvl(cr.getValorPago()).compareTo(BigDecimal.ZERO) > 0) {
                    vendasCaixaContabilizadas.add(cr.getVendaId());
                }
                if (origensJaContabilizadasNoLedger.contains("CR:" + fId + ":" + cr.getIdContaReceber())) {
                    continue;
                }
                if (cr.getPagoEm() != null
                        && support.within(cr.getPagoEm().toLocalDate(), inicio, fim)
                        && support.nvl(cr.getValorPago()).compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal taxaCr = support.nvl(cr.getValorTaxa()).add(support.nvl(cr.getTaxaAntecipacao()));
                    BigDecimal liqCr = support.nvl(cr.getValorPago());
                    entradasRealizadas = entradasRealizadas.add(liqCr);
                    taxasCartaoRealizadas = taxasCartaoRealizadas.add(taxaCr);

                    movsRealizadas.add(new MovimentacaoFinanceiraResponseDTO(
                            -cr.getIdContaReceber(),
                            empresaId,
                            fId,
                            cr.getContaFinanceiraId(),
                            cr.getContaFinanceiraId() != null && contasPorId.containsKey(cr.getContaFinanceiraId())
                                    ? contasPorId.get(cr.getContaFinanceiraId()).getNome()
                                    : "Caixa Operacional / PDV",
                            TipoMovimentacaoFinanceira.ENTRADA,
                            OrigemMovimentacaoFinanceira.CONTA_RECEBER,
                            cr.getIdContaReceber(),
                            cr.getDescricao() != null ? cr.getDescricao() : "Recebimento #" + cr.getIdContaReceber(),
                            "CR-" + cr.getIdContaReceber(),
                            cr.getPagoEm().toLocalDate(),
                            cr.getPagoEm(),
                            support.scale2(support.nvl(cr.getValorBruto())),
                            support.scale2(taxaCr),
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            support.scale2(liqCr),
                            cr.getPlanoContaId(),
                            cr.getPlanoContaId() != null && planosPorId.containsKey(cr.getPlanoContaId())
                                    ? planosPorId.get(cr.getPlanoContaId()).getNome()
                                    : null,
                            cr.getCentroCustoId(),
                            cr.getCentroCustoId() != null && centrosPorId.containsKey(cr.getCentroCustoId())
                                    ? centrosPorId.get(cr.getCentroCustoId()).getNome()
                                    : null,
                            null,
                            null,
                            false,
                            true,
                            null,
                            "sistema"));
                }
            }

            if (contaFinanceiraFiltroId == null) {
                List<CaixaMovimentacao> movsCaixaPeriodo = caixaMovimentacaoRepository
                        .findByCaixaSessaoEmpresaIdAndCaixaSessaoFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
                                empresaId, fId, inicioDt, fimDt);
                if (!movsCaixaPeriodo.isEmpty()) {
                    Set<Long> refsPdv = new HashSet<>();
                    for (CaixaMovimentacao cm : movsCaixaPeriodo) {
                        if ("VENDA".equalsIgnoreCase(cm.getTipo()) && cm.getReferenciaId() != null
                                && !vendasComContaReceberAtiva.contains(cm.getReferenciaId())) {
                            refsPdv.add(cm.getReferenciaId());
                        }
                    }
                    if (!refsPdv.isEmpty()) {
                        vendasComContaReceberAtiva.addAll(buscarVendasComContaReceberAtivaEmLote(empresaId, fId, refsPdv));
                    }
                }
                for (CaixaMovimentacao cm : movsCaixaPeriodo) {
                    if (!"VENDA".equalsIgnoreCase(cm.getTipo()) || cm.getCriadoEm() == null) {
                        continue;
                    }
                    if (cm.getReferenciaId() != null
                            && (vendasCaixaContabilizadas.contains(cm.getReferenciaId())
                                    || vendasComContaReceberAtiva.contains(cm.getReferenciaId()))) {
                        continue;
                    }
                    BigDecimal val = support.scale2(cm.getValor());
                    entradasRealizadas = entradasRealizadas.add(val);
                    movsRealizadas.add(new MovimentacaoFinanceiraResponseDTO(
                            -100000L - cm.getIdCaixaMovimentacao(),
                            empresaId,
                            fId,
                            null,
                            "Caixa PDV",
                            TipoMovimentacaoFinanceira.ENTRADA,
                            OrigemMovimentacaoFinanceira.CAIXA_PDV,
                            cm.getReferenciaId(),
                            cm.getObservacao() != null ? cm.getObservacao() : "Venda PDV #" + cm.getReferenciaId(),
                            "PDV-" + cm.getIdCaixaMovimentacao(),
                            cm.getCriadoEm().toLocalDate(),
                            cm.getCriadoEm(),
                            val,
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            val,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            false,
                            true,
                            null,
                            "pdv"));
                }
            }

            for (ContaPagar cp : contasPagarPorFilial.getOrDefault(fId, List.of())) {
                if (cp.getStatus() == FinanceiroStatus.CANCELADO || cp.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                if (contaFinanceiraFiltroId != null && !Objects.equals(cp.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cp.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                if (origensJaContabilizadasNoLedger.contains("CP:" + fId + ":" + cp.getIdContaPagar())) {
                    continue;
                }
                BigDecimal pago = support.nvl(cp.getValorPago()).compareTo(BigDecimal.ZERO) > 0
                        ? cp.getValorPago()
                        : (cp.getStatus() == FinanceiroStatus.PAGO ? support.nvl(cp.getValor()) : BigDecimal.ZERO);
                if (cp.getPagoEm() != null
                        && support.within(cp.getPagoEm().toLocalDate(), inicio, fim)
                        && pago.compareTo(BigDecimal.ZERO) > 0) {
                    saidasRealizadas = saidasRealizadas.add(pago);
                    movsRealizadas.add(new MovimentacaoFinanceiraResponseDTO(
                            -200000L - cp.getIdContaPagar(),
                            empresaId,
                            fId,
                            cp.getContaFinanceiraId(),
                            cp.getContaFinanceiraId() != null && contasPorId.containsKey(cp.getContaFinanceiraId())
                                    ? contasPorId.get(cp.getContaFinanceiraId()).getNome()
                                    : "Caixa / Tesouraria",
                            TipoMovimentacaoFinanceira.SAIDA,
                            OrigemMovimentacaoFinanceira.CONTA_PAGAR,
                            cp.getIdContaPagar(),
                            cp.getDescricao(),
                            "CP-" + cp.getIdContaPagar(),
                            cp.getPagoEm().toLocalDate(),
                            cp.getPagoEm(),
                            support.scale2(pago),
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            support.scale2(pago),
                            cp.getPlanoContaId(),
                            cp.getPlanoContaId() != null && planosPorId.containsKey(cp.getPlanoContaId())
                                    ? planosPorId.get(cp.getPlanoContaId()).getNome()
                                    : null,
                            cp.getCentroCustoId(),
                            cp.getCentroCustoId() != null && centrosPorId.containsKey(cp.getCentroCustoId())
                                    ? centrosPorId.get(cp.getCentroCustoId()).getNome()
                                    : null,
                            null,
                            null,
                            false,
                            true,
                            null,
                            "sistema"));
                }
            }

            if (contaFinanceiraFiltroId == null) {
                for (Despesa d : despesasPorFilial.getOrDefault(fId, List.of())) {
                    if (d.getStatus() == 0 || d.getDataPagamento() == null || !support.within(d.getDataPagamento(), inicio, fim)) {
                        continue;
                    }
                    if (d.getDescricao() != null && d.getDescricao().startsWith(FluxoCaixaSupport.TAG_TAXA_DEDUZIDA_ORIGEM)) {
                        continue;
                    }
                    if (centroCustoFiltroId != null && !Objects.equals(d.getCentroCustoId(), centroCustoFiltroId)) {
                        continue;
                    }
                    if (origensJaContabilizadasNoLedger.contains("DESP:" + fId + ":" + d.getIdDespesa())) {
                        continue;
                    }
                    BigDecimal val = support.scale2(d.getValor());
                    saidasRealizadas = saidasRealizadas.add(val);
                    movsRealizadas.add(new MovimentacaoFinanceiraResponseDTO(
                            -300000L - d.getIdDespesa(),
                            empresaId,
                            fId,
                            null,
                            "Caixa / Tesouraria",
                            TipoMovimentacaoFinanceira.SAIDA,
                            OrigemMovimentacaoFinanceira.DESPESA,
                            d.getIdDespesa(),
                            d.getDescricao(),
                            "DESP-" + d.getIdDespesa(),
                            d.getDataPagamento(),
                            d.getDataPagamento().atTime(12, 0),
                            val,
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            val,
                            d.getPlanoContaId(),
                            d.getPlanoContaId() != null && planosPorId.containsKey(d.getPlanoContaId())
                                    ? planosPorId.get(d.getPlanoContaId()).getNome()
                                    : null,
                            d.getCentroCustoId(),
                            d.getCentroCustoId() != null && centrosPorId.containsKey(d.getCentroCustoId())
                                    ? centrosPorId.get(d.getCentroCustoId()).getNome()
                                    : null,
                            null,
                            null,
                            false,
                            true,
                            null,
                            "sistema"));
                }
            }
        }

        movsRealizadas.sort(Comparator.comparing(MovimentacaoFinanceiraResponseDTO::dataMovimentacao).reversed());

        BigDecimal geracaoLiquidaRealizada = entradasRealizadas.subtract(saidasRealizadas);
        BigDecimal saldoFinalRealizado = saldoAtualContas.compareTo(BigDecimal.ZERO) != 0 || !contasDtos.isEmpty()
                ? saldoAtualContas.add(support.geracaoLiquidaSemContaFinanceira(movsRealizadas))
                : saldoInicialTotal.add(geracaoLiquidaRealizada);

        List<FluxoCaixaPrevistoItemDTO> itensPrevistos = new ArrayList<>();
        BigDecimal entradasPendentes = BigDecimal.ZERO;
        BigDecimal entradasPendentes30d = BigDecimal.ZERO;
        BigDecimal entradasVencidas = BigDecimal.ZERO;
        BigDecimal saidasPendentes = BigDecimal.ZERO;
        BigDecimal saidasPendentes30d = BigDecimal.ZERO;
        BigDecimal saidasVencidas = BigDecimal.ZERO;

        FluxoCartaoResumoDTO cartaoResumo = fluxoCaixaAnaliticoRepository.resumirRecebiveisCartao(
                empresaId, filiaisEscopo, STATUS_EXCLUIDO_FLUXO, MODALIDADES_CARTAO,
                contaFinanceiraFiltroId, centroCustoFiltroId, BigDecimal.ZERO);
        BigDecimal repassesCartaoBruto = BigDecimal.ZERO;
        BigDecimal taxasCartaoPrevistas = BigDecimal.ZERO;
        BigDecimal repassesCartaoLiquido = BigDecimal.ZERO;
        BigDecimal recebiveisAntecipadosTotal = cartaoResumo != null ? cartaoResumo.totalAntecipadoCartao() : BigDecimal.ZERO;
        BigDecimal recebiveisTotaisCartao = cartaoResumo != null ? cartaoResumo.totalBrutoCartao() : BigDecimal.ZERO;
        BigDecimal comprometimentoFornecedores = BigDecimal.ZERO;
        Map<String, BigDecimal> pressaoCaixaPorGrupo = new LinkedHashMap<>();

        LocalDate limiteProjecao30 = hoje.plusDays(30);
        LocalDate limiteProjecao90 = hoje.plusDays(90);

        for (Long fId : filiaisEscopo) {
            for (ContaReceber cr : contasReceberPorFilial.getOrDefault(fId, List.of())) {
                if (cr.getStatus() == FinanceiroStatus.CANCELADO || cr.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                if (contaFinanceiraFiltroId != null && !Objects.equals(cr.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                boolean isCartao = cr.getModalidadeRecebivel() == ModalidadeRecebivel.CARTAO_CREDITO
                        || cr.getModalidadeRecebivel() == ModalidadeRecebivel.CARTAO_DEBITO;

                BigDecimal saldoAberto = support.calcularSaldoAbertoReceber(cr);
                if (cr.getStatus() == FinanceiroStatus.PAGO || saldoAberto.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }

                FluxoCaixaPrevistoItemDTO dto = support.toPrevistoReceber(cr, hoje, clientesPorId, planosPorId, centrosPorId);
                itensPrevistos.add(dto);

                if ("VENCIDO".equals(dto.situacaoVencimento())) {
                    entradasVencidas = entradasVencidas.add(dto.saldoAbertoLiquido());
                } else {
                    entradasPendentes = entradasPendentes.add(dto.saldoAbertoLiquido());
                    if (!dto.dataPrevistaLiquidacao().isAfter(limiteProjecao30)) {
                        entradasPendentes30d = entradasPendentes30d.add(dto.saldoAbertoLiquido());
                    }
                }

                if (isCartao) {
                    repassesCartaoBruto = repassesCartaoBruto.add(dto.valorBruto().subtract(dto.valorPagoAcumulado()).max(BigDecimal.ZERO));
                    taxasCartaoPrevistas = taxasCartaoPrevistas.add(dto.valorTaxaPrevista());
                    repassesCartaoLiquido = repassesCartaoLiquido.add(dto.saldoAbertoLiquido());
                }
            }

            for (ContaPagar cp : contasPagarPorFilial.getOrDefault(fId, List.of())) {
                if (cp.getStatus() == FinanceiroStatus.CANCELADO || cp.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                if (contaFinanceiraFiltroId != null && !Objects.equals(cp.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cp.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                BigDecimal saldoAberto = support.calcularSaldoAbertoPagar(cp);
                if (cp.getStatus() != FinanceiroStatus.PAGO && saldoAberto.compareTo(BigDecimal.ZERO) > 0) {
                    FluxoCaixaPrevistoItemDTO dto = support.toPrevistoPagar(cp, hoje, fornecedoresPorId, planosPorId, centrosPorId);
                    itensPrevistos.add(dto);

                    if ("VENCIDO".equals(dto.situacaoVencimento())) {
                        saidasVencidas = saidasVencidas.add(dto.saldoAbertoLiquido());
                    } else {
                        saidasPendentes = saidasPendentes.add(dto.saldoAbertoLiquido());
                        if (!dto.dataPrevistaLiquidacao().isAfter(limiteProjecao30)) {
                            saidasPendentes30d = saidasPendentes30d.add(dto.saldoAbertoLiquido());
                        }
                    }
                    if (cp.getFornecedorId() != null) {
                        comprometimentoFornecedores = comprometimentoFornecedores.add(dto.saldoAbertoLiquido());
                    }
                    String chaveGrupo = dto.planoContaNome() != null ? dto.planoContaNome() : dto.descricao();
                    pressaoCaixaPorGrupo.merge(chaveGrupo, dto.saldoAbertoLiquido(), BigDecimal::add);
                }

                if (cp.isRecorrente() && cp.getVencimento() != null) {
                    LocalDate proxVenc = support.avancarPeriodicidade(cp.getVencimento(), cp.getPeriodicidade());
                    int guardaRec = 0;
                    while (proxVenc != null && !proxVenc.isAfter(limiteProjecao90) && guardaRec++ < 6) {
                        if (proxVenc.isAfter(hoje)) {
                            BigDecimal valRec = support.scale2(cp.getValor());
                            saidasPendentes = saidasPendentes.add(valRec);
                            if (!proxVenc.isAfter(limiteProjecao30)) {
                                saidasPendentes30d = saidasPendentes30d.add(valRec);
                            }
                            itensPrevistos.add(new FluxoCaixaPrevistoItemDTO(
                                    "OBRIGACAO_RECORRENTE",
                                    cp.getIdContaPagar(),
                                    "SAIDA",
                                    cp.getDescricao() + " [Provisao Recorrente]",
                                    cp.getFornecedorId() != null ? fornecedoresPorId.get(cp.getFornecedorId()) : null,
                                    proxVenc,
                                    proxVenc,
                                    proxVenc,
                                    cp.getNumeroParcela() != null ? cp.getNumeroParcela() : 1,
                                    cp.getTotalParcelas() != null ? cp.getTotalParcelas() : 1,
                                    "RECORRENTE_" + (cp.getPeriodicidade() == null ? "MENSAL" : cp.getPeriodicidade()),
                                    "A_VENCER",
                                    ChronoUnit.DAYS.between(hoje, proxVenc),
                                    valRec,
                                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                                    valRec,
                                    true,
                                    false,
                                    cp.getPlanoContaId(),
                                    cp.getPlanoContaId() != null && planosPorId.containsKey(cp.getPlanoContaId())
                                            ? planosPorId.get(cp.getPlanoContaId()).getNome()
                                            : null,
                                    cp.getCentroCustoId(),
                                    cp.getCentroCustoId() != null && centrosPorId.containsKey(cp.getCentroCustoId())
                                            ? centrosPorId.get(cp.getCentroCustoId()).getNome()
                                            : null,
                                    fId));
                        }
                        proxVenc = support.avancarPeriodicidade(proxVenc, cp.getPeriodicidade());
                    }
                }
            }

            if (contaFinanceiraFiltroId == null) {
                for (Despesa d : despesasPorFilial.getOrDefault(fId, List.of())) {
                    if (d.getStatus() == 0 || d.getDataPagamento() != null) {
                        continue;
                    }
                    if (centroCustoFiltroId != null && !Objects.equals(d.getCentroCustoId(), centroCustoFiltroId)) {
                        continue;
                    }
                    LocalDate venc = d.getDataVencimento() != null
                            ? d.getDataVencimento()
                            : (d.getDataCompetencia() != null ? d.getDataCompetencia() : hoje);
                    BigDecimal val = support.scale2(d.getValor());
                    String sit = venc.isBefore(hoje) ? "VENCIDO" : (venc.isEqual(hoje) ? "VENCE_HOJE" : "A_VENCER");
                    long dias = ChronoUnit.DAYS.between(hoje, venc);

                    if ("VENCIDO".equals(sit)) {
                        saidasVencidas = saidasVencidas.add(val);
                    } else {
                        saidasPendentes = saidasPendentes.add(val);
                        if (!venc.isAfter(limiteProjecao30)) {
                            saidasPendentes30d = saidasPendentes30d.add(val);
                        }
                    }
                    String nomePlano = d.getPlanoContaId() != null && planosPorId.containsKey(d.getPlanoContaId())
                            ? planosPorId.get(d.getPlanoContaId()).getNome()
                            : (d.getTipoDespesa() != null ? d.getTipoDespesa().getNome() : d.getDescricao());
                    pressaoCaixaPorGrupo.merge(nomePlano, val, BigDecimal::add);

                    itensPrevistos.add(new FluxoCaixaPrevistoItemDTO(
                            "DESPESA",
                            d.getIdDespesa(),
                            "SAIDA",
                            d.getDescricao(),
                            d.getTipoDespesa() != null ? d.getTipoDespesa().getNome() : "Despesa Operacional",
                            d.getDataCompetencia() != null ? d.getDataCompetencia() : venc,
                            venc,
                            venc,
                            1,
                            1,
                            "DESPESA_DIRETA",
                            sit,
                            dias,
                            val,
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                            val,
                            false,
                            false,
                            d.getPlanoContaId(),
                            nomePlano,
                            d.getCentroCustoId(),
                            d.getCentroCustoId() != null && centrosPorId.containsKey(d.getCentroCustoId())
                                    ? centrosPorId.get(d.getCentroCustoId()).getNome()
                                    : null,
                            fId));
                }
            }
        }

        itensPrevistos.sort(Comparator.comparing(FluxoCaixaPrevistoItemDTO::dataPrevistaLiquidacao));

        List<FluxoCaixaDiaCalendarioDTO> calendario = construirCalendarioFinanceiro(
                inicio, fim, hoje, saldoInicialTotal, saldoFinalRealizado, movsRealizadas, itensPrevistos);

        List<FluxoCaixaCenarioProjecaoDTO> cenarios = construirCenariosProjecao(
                hoje, saldoFinalRealizado, itensPrevistos, null);

        FluxoCaixaCenarioProjecaoDTO cenarioRealista = cenarios.stream()
                .filter(c -> "REALISTA".equals(c.codigoCenario()))
                .findFirst()
                .orElse(cenarios.get(0));

        DiagnosticoLiquidezDTO diagnostico = construirDiagnosticoLiquidez(
                hoje,
                empresaId,
                currentFilialId,
                filialFiltroId,
                isConsolidado,
                centroCustoFiltroId,
                saldoFinalRealizado,
                geracaoLiquidaRealizada,
                entradasPendentes,
                entradasPendentes30d,
                entradasVencidas,
                saidasPendentes,
                saidasPendentes30d,
                saidasVencidas,
                comprometimentoFornecedores,
                repassesCartaoBruto,
                taxasCartaoPrevistas,
                repassesCartaoLiquido,
                recebiveisAntecipadosTotal,
                recebiveisTotaisCartao,
                cenarioRealista,
                pressaoCaixaPorGrupo);

        ConciliacaoResumoResponseDTO resumoConciliacao = conciliacaoService.consultarConciliacaoEscopo(
                contaFinanceiraFiltroId, null, inicio, fim, empresaId, filiaisEscopo);

        return new FluxoCaixaPainelResponseDTO(
                inicio,
                fim,
                empresaId,
                isConsolidado ? null : filiaisEscopo.get(0),
                rotuloFilial,
                isConsolidado,
                contaFinanceiraFiltroId,
                centroCustoFiltroId,
                support.scale2(saldoInicialTotal),
                support.scale2(entradasRealizadas),
                support.scale2(saidasRealizadas),
                support.scale2(geracaoLiquidaRealizada),
                support.scale2(saldoFinalRealizado),
                support.scale2(transferenciasVolume),
                support.scale2(taxasCartaoRealizadas),
                support.scale2(estornosVolume),
                support.scale2(entradasPendentes),
                support.scale2(entradasVencidas),
                support.scale2(saidasPendentes),
                support.scale2(saidasVencidas),
                cenarioRealista.saldoProjetado30Dias(),
                contasDtos,
                movsRealizadas,
                itensPrevistos,
                calendario,
                cenarios,
                diagnostico,
                resumoConciliacao);
    }

    public record ResumoIndicadoresFluxo(
            BigDecimal geracaoLiquidaCaixaRealizado,
            boolean disponibilidadeParaInvestimento,
            BigDecimal margemSegurancaInvestimento) {
    }

    public ResumoIndicadoresFluxo calcularResumoIndicadoresPeriodo(
            LocalDate dataInicioParam,
            LocalDate dataFimParam,
            Long contaFinanceiraFiltroId,
            Long centroCustoFiltroId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        return calcularResumoIndicadoresPeriodo(
                dataInicioParam, dataFimParam, contaFinanceiraFiltroId, centroCustoFiltroId,
                filialFiltroId, consolidarFiliais, empresaId, currentFilialId,
                null, null, null, null);
    }

    public ResumoIndicadoresFluxo calcularResumoIndicadoresPeriodo(
            LocalDate dataInicioParam,
            LocalDate dataFimParam,
            Long contaFinanceiraFiltroId,
            Long centroCustoFiltroId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId,
            Map<Long, List<ContaFinanceira>> contasFinanceirasPrecarregadas,
            Map<Long, List<ContaReceber>> contasReceberPrecarregadas,
            Map<Long, List<ContaPagar>> contasPagarPrecarregadas,
            Map<Long, List<Despesa>> despesasPrecarregadas) {
        support.requireTenant(empresaId, currentFilialId);
        LocalDate hoje = LocalDate.now();
        LocalDate inicio = dataInicioParam != null ? dataInicioParam : hoje.withDayOfMonth(1);
        LocalDate fim = dataFimParam != null ? dataFimParam : hoje.plusDays(30);
        if (fim.isBefore(inicio)) {
            throw new IllegalArgumentException("A data final nao pode ser anterior a data inicial.");
        }

        List<Long> filiaisEscopo = support.resolverFiliaisEscopo(filialFiltroId, consolidarFiliais, empresaId, currentFilialId);
        LocalDateTime inicioDt = inicio.atStartOfDay();
        LocalDateTime fimDt = fim.atTime(LocalTime.MAX);
        LocalDateTime fimExclusivo = fim.plusDays(1).atStartOfDay();

        BigDecimal saldoInicialTotal = BigDecimal.ZERO;
        BigDecimal saldoAtualContas = BigDecimal.ZERO;
        boolean temContas = false;
        for (Long fId : filiaisEscopo) {
            List<ContaFinanceira> contasFilial = contasFinanceirasPrecarregadas != null
                    ? contasFinanceirasPrecarregadas.getOrDefault(fId, List.of())
                    : contaFinanceiraRepository.findByEmpresaIdAndFilialIdOrderByPadraoDescNomeAsc(empresaId, fId);
            for (ContaFinanceira c : contasFilial) {
                if (contaFinanceiraFiltroId != null && !Objects.equals(c.getIdContaFinanceira(), contaFinanceiraFiltroId)) {
                    continue;
                }
                temContas = true;
                if (c.isAtivo()) {
                    saldoInicialTotal = saldoInicialTotal.add(support.nvl(c.getSaldoInicial()));
                    saldoAtualContas = saldoAtualContas.add(support.nvl(c.getSaldoAtual()));
                }
            }
        }

        BigDecimal entradasRealizadas = BigDecimal.ZERO;
        BigDecimal saidasRealizadas = BigDecimal.ZERO;
        BigDecimal geracaoSemContaFinanceira = BigDecimal.ZERO;
        Set<String> origensJaContabilizadasNoLedger = new HashSet<>();

        List<FluxoCaixaPrevistoItemDTO> itensPrevistos = new ArrayList<>();
        BigDecimal saidasPendentes30d = BigDecimal.ZERO;
        LocalDate limiteProjecao30 = hoje.plusDays(30);
        LocalDate limiteProjecao90 = hoje.plusDays(90);

        Map<Long, PlanoContasGerencial> planosVazio = Map.of();
        Map<Long, CentroCusto> centrosVazio = Map.of();
        Map<Long, String> nomesVazio = Map.of();

        for (Long fId : filiaisEscopo) {
            List<MovimentacaoFinanceira> movs = contaFinanceiraFiltroId != null
                    ? movimentacaoRepository.findByEmpresaIdAndFilialIdAndContaFinanceiraIdAndDataMovimentacaoBetweenOrderByDataMovimentacaoDescIdMovimentacaoFinanceiraDesc(
                            empresaId, fId, contaFinanceiraFiltroId, inicio, fim)
                    : movimentacaoRepository.findByEmpresaIdAndFilialIdAndDataMovimentacaoBetweenOrderByDataMovimentacaoDescIdMovimentacaoFinanceiraDesc(
                            empresaId, fId, inicio, fim);

            for (MovimentacaoFinanceira m : movs) {
                if (centroCustoFiltroId != null && !Objects.equals(m.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                if (m.getOrigemId() != null && !m.isEstornado()) {
                    if (m.getOrigemTipo() == OrigemMovimentacaoFinanceira.CONTA_RECEBER
                            || m.getOrigemTipo() == OrigemMovimentacaoFinanceira.LIQUIDACAO_CARTAO
                            || m.getOrigemTipo() == OrigemMovimentacaoFinanceira.ANTECIPACAO_RECEBIVEL) {
                        origensJaContabilizadasNoLedger.add("CR:" + fId + ":" + m.getOrigemId());
                    } else if (m.getOrigemTipo() == OrigemMovimentacaoFinanceira.CONTA_PAGAR) {
                        origensJaContabilizadasNoLedger.add("CP:" + fId + ":" + m.getOrigemId());
                    } else if (m.getOrigemTipo() == OrigemMovimentacaoFinanceira.DESPESA) {
                        origensJaContabilizadasNoLedger.add("DESP:" + fId + ":" + m.getOrigemId());
                    }
                }
                if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.ESTORNO || m.isEstornado()) {
                    continue;
                }
                BigDecimal valLiq = support.nvl(m.getValorLiquido());
                if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_SAIDA) {
                    if (contaFinanceiraFiltroId != null) {
                        saidasRealizadas = saidasRealizadas.add(valLiq);
                    }
                } else if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_ENTRADA) {
                    if (contaFinanceiraFiltroId != null) {
                        entradasRealizadas = entradasRealizadas.add(valLiq);
                    }
                } else if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.ENTRADA) {
                    entradasRealizadas = entradasRealizadas.add(valLiq);
                    if (m.getContaFinanceiraId() == null) {
                        geracaoSemContaFinanceira = geracaoSemContaFinanceira.add(valLiq);
                    }
                } else if (m.getTipoMovimentacao() == TipoMovimentacaoFinanceira.SAIDA) {
                    saidasRealizadas = saidasRealizadas.add(valLiq);
                    if (m.getContaFinanceiraId() == null) {
                        geracaoSemContaFinanceira = geracaoSemContaFinanceira.subtract(valLiq);
                    }
                }
            }

            Set<Long> vendasComContaReceberAtiva = new HashSet<>();
            boolean crPrecarregadas = contasReceberPrecarregadas != null;
            if (crPrecarregadas) {
                for (ContaReceber cr : contasReceberPrecarregadas.getOrDefault(fId, List.of())) {
                    if (cr.getStatus() == FinanceiroStatus.CANCELADO || cr.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                        continue;
                    }
                    if (cr.getVendaId() != null) {
                        vendasComContaReceberAtiva.add(cr.getVendaId());
                    }
                    if (contaFinanceiraFiltroId != null && !Objects.equals(cr.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                        continue;
                    }
                    if (centroCustoFiltroId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoFiltroId)) {
                        continue;
                    }
                    if (cr.getPagoEm() != null
                            && support.within(cr.getPagoEm().toLocalDate(), inicio, fim)
                            && support.nvl(cr.getValorPago()).compareTo(BigDecimal.ZERO) > 0
                            && !origensJaContabilizadasNoLedger.contains("CR:" + fId + ":" + cr.getIdContaReceber())) {
                        BigDecimal valPago = support.nvl(cr.getValorPago());
                        entradasRealizadas = entradasRealizadas.add(valPago);
                        if (cr.getContaFinanceiraId() == null) {
                            geracaoSemContaFinanceira = geracaoSemContaFinanceira.add(valPago);
                        }
                    }
                    if (cr.getStatus() == FinanceiroStatus.ABERTO || cr.getStatus() == FinanceiroStatus.PARCIAL) {
                        BigDecimal saldoAberto = support.calcularSaldoAbertoReceber(cr);
                        if (saldoAberto.compareTo(BigDecimal.ZERO) > 0) {
                            itensPrevistos.add(support.toPrevistoReceber(cr, hoje, nomesVazio, planosVazio, centrosVazio));
                        }
                    }
                }
            } else {
                for (ContaReceber cr : contaReceberRepository
                        .findByEmpresaIdAndFilialIdAndStatusNotInAndPagoEmGreaterThanEqualAndPagoEmLessThanOrderByVencimentoDesc(
                                empresaId, fId, STATUS_EXCLUIDO_FLUXO, inicioDt, fimExclusivo)) {
                    if (cr.getVendaId() != null) {
                        vendasComContaReceberAtiva.add(cr.getVendaId());
                    }
                    if (support.nvl(cr.getValorPago()).compareTo(BigDecimal.ZERO) <= 0) {
                        continue;
                    }
                    if (contaFinanceiraFiltroId != null && !Objects.equals(cr.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                        continue;
                    }
                    if (centroCustoFiltroId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoFiltroId)) {
                        continue;
                    }
                    if (origensJaContabilizadasNoLedger.contains("CR:" + fId + ":" + cr.getIdContaReceber())) {
                        continue;
                    }
                    BigDecimal valPago = support.nvl(cr.getValorPago());
                    entradasRealizadas = entradasRealizadas.add(valPago);
                    if (cr.getContaFinanceiraId() == null) {
                        geracaoSemContaFinanceira = geracaoSemContaFinanceira.add(valPago);
                    }
                }
                for (ContaReceber cr : contaReceberRepository.findByEmpresaIdAndFilialIdAndStatusInOrderByVencimentoDesc(
                        empresaId, fId, STATUS_ABERTO_FLUXO)) {
                    if (contaFinanceiraFiltroId != null && !Objects.equals(cr.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                        continue;
                    }
                    if (centroCustoFiltroId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoFiltroId)) {
                        continue;
                    }
                    BigDecimal saldoAberto = support.calcularSaldoAbertoReceber(cr);
                    if (saldoAberto.compareTo(BigDecimal.ZERO) <= 0) {
                        continue;
                    }
                    itensPrevistos.add(support.toPrevistoReceber(cr, hoje, nomesVazio, planosVazio, centrosVazio));
                }
            }

            if (contaFinanceiraFiltroId == null) {
                List<CaixaMovimentacao> movsCaixaPeriodo = caixaMovimentacaoRepository
                        .findByCaixaSessaoEmpresaIdAndCaixaSessaoFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
                                empresaId, fId, inicioDt, fimDt);
                if (!movsCaixaPeriodo.isEmpty()) {
                    if (!crPrecarregadas) {
                        Set<Long> refsPdv = new HashSet<>();
                        for (CaixaMovimentacao cm : movsCaixaPeriodo) {
                            if ("VENDA".equalsIgnoreCase(cm.getTipo()) && cm.getReferenciaId() != null
                                    && !vendasComContaReceberAtiva.contains(cm.getReferenciaId())) {
                                refsPdv.add(cm.getReferenciaId());
                            }
                        }
                        if (!refsPdv.isEmpty()) {
                            vendasComContaReceberAtiva.addAll(buscarVendasComContaReceberAtivaEmLote(empresaId, fId, refsPdv));
                        }
                    }
                    for (CaixaMovimentacao cm : movsCaixaPeriodo) {
                        if (!"VENDA".equalsIgnoreCase(cm.getTipo()) || cm.getCriadoEm() == null) {
                            continue;
                        }
                        if (cm.getReferenciaId() != null && vendasComContaReceberAtiva.contains(cm.getReferenciaId())) {
                            continue;
                        }
                        BigDecimal val = support.scale2(cm.getValor());
                        entradasRealizadas = entradasRealizadas.add(val);
                        geracaoSemContaFinanceira = geracaoSemContaFinanceira.add(val);
                    }
                }
            }

            List<ContaPagar> contasPagarFilial = contasPagarPrecarregadas != null
                    ? contasPagarPrecarregadas.getOrDefault(fId, List.of())
                    : contaPagarRepository.findByEmpresaIdAndFilialIdOrderByVencimentoDesc(empresaId, fId);
            for (ContaPagar cp : contasPagarFilial) {
                if (cp.getStatus() == FinanceiroStatus.CANCELADO || cp.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                if (contaFinanceiraFiltroId != null && !Objects.equals(cp.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cp.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                if (!origensJaContabilizadasNoLedger.contains("CP:" + fId + ":" + cp.getIdContaPagar())) {
                    BigDecimal pago = support.nvl(cp.getValorPago()).compareTo(BigDecimal.ZERO) > 0
                            ? cp.getValorPago()
                            : (cp.getStatus() == FinanceiroStatus.PAGO ? support.nvl(cp.getValor()) : BigDecimal.ZERO);
                    if (cp.getPagoEm() != null && support.within(cp.getPagoEm().toLocalDate(), inicio, fim)
                            && pago.compareTo(BigDecimal.ZERO) > 0) {
                        saidasRealizadas = saidasRealizadas.add(pago);
                        if (cp.getContaFinanceiraId() == null) {
                            geracaoSemContaFinanceira = geracaoSemContaFinanceira.subtract(pago);
                        }
                    }
                }
                BigDecimal saldoAberto = support.calcularSaldoAbertoPagar(cp);
                if (cp.getStatus() != FinanceiroStatus.PAGO && saldoAberto.compareTo(BigDecimal.ZERO) > 0) {
                    FluxoCaixaPrevistoItemDTO dto = support.toPrevistoPagar(cp, hoje, nomesVazio, planosVazio, centrosVazio);
                    itensPrevistos.add(dto);
                    if (!"VENCIDO".equals(dto.situacaoVencimento()) && !dto.dataPrevistaLiquidacao().isAfter(limiteProjecao30)) {
                        saidasPendentes30d = saidasPendentes30d.add(dto.saldoAbertoLiquido());
                    }
                }
                if (cp.isRecorrente() && cp.getVencimento() != null) {
                    LocalDate proxVenc = support.avancarPeriodicidade(cp.getVencimento(), cp.getPeriodicidade());
                    int guardaRec = 0;
                    while (proxVenc != null && !proxVenc.isAfter(limiteProjecao90) && guardaRec++ < 6) {
                        if (proxVenc.isAfter(hoje)) {
                            BigDecimal valRec = support.scale2(cp.getValor());
                            if (!proxVenc.isAfter(limiteProjecao30)) {
                                saidasPendentes30d = saidasPendentes30d.add(valRec);
                            }
                            itensPrevistos.add(new FluxoCaixaPrevistoItemDTO(
                                    "OBRIGACAO_RECORRENTE", cp.getIdContaPagar(), "SAIDA",
                                    cp.getDescricao() + " [Provisao Recorrente]", null,
                                    proxVenc, proxVenc, proxVenc, 1, 1, "RECORRENTE", "A_VENCER",
                                    ChronoUnit.DAYS.between(hoje, proxVenc), valRec,
                                    BigDecimal.ZERO, BigDecimal.ZERO, valRec, true, false,
                                    cp.getPlanoContaId(), null, cp.getCentroCustoId(), null, fId));
                        }
                        proxVenc = support.avancarPeriodicidade(proxVenc, cp.getPeriodicidade());
                    }
                }
            }

            if (contaFinanceiraFiltroId == null) {
                List<Despesa> despesasFilial = despesasPrecarregadas != null
                        ? despesasPrecarregadas.getOrDefault(fId, List.of())
                        : despesaRepository.findByEmpresaIdAndFilialIdOrderByDataVencimentoDesc(empresaId, fId);
                for (Despesa d : despesasFilial) {
                    if (d.getStatus() == 0) {
                        continue;
                    }
                    if (centroCustoFiltroId != null && !Objects.equals(d.getCentroCustoId(), centroCustoFiltroId)) {
                        continue;
                    }
                    if (d.getDataPagamento() != null) {
                        if (support.within(d.getDataPagamento(), inicio, fim)
                                && (d.getDescricao() == null || !d.getDescricao().startsWith(FluxoCaixaSupport.TAG_TAXA_DEDUZIDA_ORIGEM))
                                && !origensJaContabilizadasNoLedger.contains("DESP:" + fId + ":" + d.getIdDespesa())) {
                            BigDecimal val = support.scale2(d.getValor());
                            saidasRealizadas = saidasRealizadas.add(val);
                            geracaoSemContaFinanceira = geracaoSemContaFinanceira.subtract(val);
                        }
                    } else {
                        LocalDate venc = d.getDataVencimento() != null
                                ? d.getDataVencimento()
                                : (d.getDataCompetencia() != null ? d.getDataCompetencia() : hoje);
                        BigDecimal val = support.scale2(d.getValor());
                        String sit = venc.isBefore(hoje) ? "VENCIDO" : (venc.isEqual(hoje) ? "VENCE_HOJE" : "A_VENCER");
                        if (!"VENCIDO".equals(sit) && !venc.isAfter(limiteProjecao30)) {
                            saidasPendentes30d = saidasPendentes30d.add(val);
                        }
                        itensPrevistos.add(new FluxoCaixaPrevistoItemDTO(
                                "DESPESA", d.getIdDespesa(), "SAIDA", d.getDescricao(), null,
                                d.getDataCompetencia() != null ? d.getDataCompetencia() : venc,
                                venc, venc, 1, 1, "DESPESA_DIRETA", sit,
                                ChronoUnit.DAYS.between(hoje, venc), val,
                                BigDecimal.ZERO, BigDecimal.ZERO, val, false, false,
                                d.getPlanoContaId(), null, d.getCentroCustoId(), null, fId));
                    }
                }
            }
        }

        BigDecimal geracaoLiquidaRealizada = entradasRealizadas.subtract(saidasRealizadas);
        BigDecimal saldoFinalRealizado = saldoAtualContas.compareTo(BigDecimal.ZERO) != 0 || temContas
                ? saldoAtualContas.add(geracaoSemContaFinanceira)
                : saldoInicialTotal.add(geracaoLiquidaRealizada);

        FluxoCaixaCenarioProjecaoDTO cenarioRealista = calcularCenario(
                "REALISTA", "Cenario Realista (Base)", "",
                new BigDecimal("92.00"), new BigDecimal("0.20"), new BigDecimal("1.00"),
                hoje, saldoFinalRealizado, itensPrevistos, null);

        boolean riscoInsuf = cenarioRealista.riscoInsuficienciaCaixa()
                || saldoFinalRealizado.compareTo(BigDecimal.ZERO) < 0;
        BigDecimal reservaMinima = saidasPendentes30d.multiply(new BigDecimal("0.25")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal margemInvestimento = cenarioRealista.menorSaldoProjetado()
                .subtract(reservaMinima)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        boolean podeInvestir = !riscoInsuf && margemInvestimento.compareTo(new BigDecimal("100.00")) >= 0;

        return new ResumoIndicadoresFluxo(
                support.scale2(geracaoLiquidaRealizada),
                podeInvestir,
                margemInvestimento);
    }

    private List<ContaReceber> carregarContasReceberRelevantesFluxoCaixa(
            Long empresaId, Long filialId, LocalDateTime inicioDt, LocalDateTime fimExclusivo) {
        Map<Long, ContaReceber> porId = new LinkedHashMap<>();
        for (ContaReceber cr : contaReceberRepository.findByEmpresaIdAndFilialIdAndStatusInOrderByVencimentoDesc(
                empresaId, filialId, STATUS_ABERTO_FLUXO)) {
            porId.put(cr.getIdContaReceber(), cr);
        }
        for (ContaReceber cr : contaReceberRepository
                .findByEmpresaIdAndFilialIdAndStatusNotInAndPagoEmGreaterThanEqualAndPagoEmLessThanOrderByVencimentoDesc(
                        empresaId, filialId, STATUS_EXCLUIDO_FLUXO, inicioDt, fimExclusivo)) {
            porId.putIfAbsent(cr.getIdContaReceber(), cr);
        }
        List<ContaReceber> result = new ArrayList<>(porId.values());
        result.sort(Comparator.comparing(ContaReceber::getVencimento, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    private Set<Long> buscarVendasComContaReceberAtivaEmLote(Long empresaId, Long filialId, Set<Long> candidatas) {
        Set<Long> encontradas = new HashSet<>();
        if (candidatas == null || candidatas.isEmpty()) {
            return encontradas;
        }
        List<Long> ids = new ArrayList<>(candidatas);
        int chunkSize = 500;
        for (int i = 0; i < ids.size(); i += chunkSize) {
            List<Long> chunk = ids.subList(i, Math.min(i + chunkSize, ids.size()));
            for (DreIdResumoDTO dto : fluxoCaixaAnaliticoRepository.listarVendasIdsComContaReceberAtiva(
                    empresaId, filialId, STATUS_EXCLUIDO_FLUXO, chunk)) {
                if (dto.id() != null) {
                    encontradas.add(dto.id());
                }
            }
        }
        return encontradas;
    }

    public List<FluxoCaixaCenarioProjecaoDTO> simularProjecao(
            FluxoCaixaSimulacaoRequestDTO simulacao,
            Long contaFinanceiraFiltroId,
            Long centroCustoFiltroId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        support.requireTenant(empresaId, currentFilialId);
        LocalDate hoje = LocalDate.now();
        List<Long> filiaisEscopo = support.resolverFiliaisEscopo(filialFiltroId, consolidarFiliais, empresaId, currentFilialId);
        SaldoValorResumoDTO saldoSql = fluxoCaixaAnaliticoRepository.somarSaldoAtualContasAtivas(
                empresaId, filiaisEscopo, contaFinanceiraFiltroId);
        BigDecimal saldoAtualContas = saldoSql != null && saldoSql.total() != null
                ? saldoSql.total()
                : BigDecimal.ZERO;

        List<FluxoCaixaPrevistoItemDTO> itensPrevistos = new ArrayList<>();
        LocalDate limiteProjecao90 = hoje.plusDays(90);
        for (Long fId : filiaisEscopo) {
            for (ContaReceber cr : contaReceberRepository.findByEmpresaIdAndFilialIdOrderByVencimentoDesc(empresaId, fId)) {
                if (cr.getStatus() == FinanceiroStatus.CANCELADO || cr.getStatus() == FinanceiroStatus.DEVOLVIDO || cr.getStatus() == FinanceiroStatus.PAGO) {
                    continue;
                }
                if (contaFinanceiraFiltroId != null && !Objects.equals(cr.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                if (support.calcularSaldoAbertoReceber(cr).compareTo(BigDecimal.ZERO) > 0) {
                    itensPrevistos.add(support.toPrevistoReceber(cr, hoje, Map.of(), Map.of(), Map.of()));
                }
            }
            for (ContaPagar cp : contaPagarRepository.findByEmpresaIdAndFilialIdOrderByVencimentoDesc(empresaId, fId)) {
                if (cp.getStatus() == FinanceiroStatus.CANCELADO || cp.getStatus() == FinanceiroStatus.DEVOLVIDO) {
                    continue;
                }
                if (contaFinanceiraFiltroId != null && !Objects.equals(cp.getContaFinanceiraId(), contaFinanceiraFiltroId)) {
                    continue;
                }
                if (centroCustoFiltroId != null && !Objects.equals(cp.getCentroCustoId(), centroCustoFiltroId)) {
                    continue;
                }
                if (cp.getStatus() != FinanceiroStatus.PAGO && support.calcularSaldoAbertoPagar(cp).compareTo(BigDecimal.ZERO) > 0) {
                    itensPrevistos.add(support.toPrevistoPagar(cp, hoje, Map.of(), Map.of(), Map.of()));
                }
                if (cp.isRecorrente() && cp.getVencimento() != null) {
                    LocalDate proxVenc = support.avancarPeriodicidade(cp.getVencimento(), cp.getPeriodicidade());
                    int guardaRec = 0;
                    while (proxVenc != null && !proxVenc.isAfter(limiteProjecao90) && guardaRec++ < 6) {
                        if (proxVenc.isAfter(hoje)) {
                            BigDecimal valRec = support.scale2(cp.getValor());
                            itensPrevistos.add(new FluxoCaixaPrevistoItemDTO(
                                    "OBRIGACAO_RECORRENTE", cp.getIdContaPagar(), "SAIDA",
                                    cp.getDescricao() + " [Provisao Recorrente]", null,
                                    proxVenc, proxVenc, proxVenc, 1, 1, "RECORRENTE", "A_VENCER",
                                    ChronoUnit.DAYS.between(hoje, proxVenc), valRec, BigDecimal.ZERO, BigDecimal.ZERO,
                                    valRec, true, false, cp.getPlanoContaId(), null, cp.getCentroCustoId(), null, fId));
                        }
                        proxVenc = support.avancarPeriodicidade(proxVenc, cp.getPeriodicidade());
                    }
                }
            }
            if (contaFinanceiraFiltroId == null) {
                for (Despesa d : despesaRepository.findByEmpresaIdAndFilialIdOrderByDataVencimentoDesc(empresaId, fId)) {
                    if (d.getStatus() == 0 || d.getDataPagamento() != null) {
                        continue;
                    }
                    if (centroCustoFiltroId != null && !Objects.equals(d.getCentroCustoId(), centroCustoFiltroId)) {
                        continue;
                    }
                    LocalDate venc = d.getDataVencimento() != null ? d.getDataVencimento() : (d.getDataCompetencia() != null ? d.getDataCompetencia() : hoje);
                    BigDecimal val = support.scale2(d.getValor());
                    String sit = venc.isBefore(hoje) ? "VENCIDO" : (venc.isEqual(hoje) ? "VENCE_HOJE" : "A_VENCER");
                    itensPrevistos.add(new FluxoCaixaPrevistoItemDTO(
                            "DESPESA", d.getIdDespesa(), "SAIDA", d.getDescricao(), "Despesa Operacional",
                            venc, venc, venc, 1, 1, "DESPESA_DIRETA", sit,
                            ChronoUnit.DAYS.between(hoje, venc), val, BigDecimal.ZERO, BigDecimal.ZERO,
                            val, false, false, d.getPlanoContaId(), null, d.getCentroCustoId(), null, fId));
                }
            }
        }
        return construirCenariosProjecao(hoje, support.scale2(saldoAtualContas), itensPrevistos, simulacao);
    }

    private List<FluxoCaixaDiaCalendarioDTO> construirCalendarioFinanceiro(
            LocalDate inicio,
            LocalDate fim,
            LocalDate hoje,
            BigDecimal saldoInicialPeriodo,
            BigDecimal saldoPartidaHoje,
            List<MovimentacaoFinanceiraResponseDTO> movsRealizadas,
            List<FluxoCaixaPrevistoItemDTO> itensPrevistos) {
        Map<LocalDate, BigDecimal> entRealPorDia = new HashMap<>();
        Map<LocalDate, BigDecimal> saiRealPorDia = new HashMap<>();
        for (MovimentacaoFinanceiraResponseDTO m : movsRealizadas) {
            if (m.estornado() || m.tipoMovimentacao() == TipoMovimentacaoFinanceira.ESTORNO
                    || m.tipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_ENTRADA
                    || m.tipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_SAIDA) {
                continue;
            }
            if (m.tipoMovimentacao() == TipoMovimentacaoFinanceira.ENTRADA) {
                entRealPorDia.merge(m.dataMovimentacao(), support.nvl(m.valorLiquido()), BigDecimal::add);
            } else if (m.tipoMovimentacao() == TipoMovimentacaoFinanceira.SAIDA) {
                saiRealPorDia.merge(m.dataMovimentacao(), support.nvl(m.valorLiquido()), BigDecimal::add);
            }
        }

        Map<LocalDate, BigDecimal> entPrevPorDia = new HashMap<>();
        Map<LocalDate, BigDecimal> saiPrevPorDia = new HashMap<>();
        Map<LocalDate, Integer> qtdTitulosPorDia = new HashMap<>();
        for (FluxoCaixaPrevistoItemDTO p : itensPrevistos) {
            LocalDate dataAlvo = p.dataPrevistaLiquidacao() != null ? p.dataPrevistaLiquidacao() : p.dataVencimento();
            if (dataAlvo.isBefore(hoje)) {
                dataAlvo = hoje;
            }
            qtdTitulosPorDia.merge(dataAlvo, 1, Integer::sum);
            if ("ENTRADA".equals(p.natureza())) {
                entPrevPorDia.merge(dataAlvo, support.nvl(p.saldoAbertoLiquido()), BigDecimal::add);
            } else {
                saiPrevPorDia.merge(dataAlvo, support.nvl(p.saldoAbertoLiquido()), BigDecimal::add);
            }
        }

        List<FluxoCaixaDiaCalendarioDTO> dias = new ArrayList<>();
        BigDecimal saldoAcumHist = saldoInicialPeriodo;
        BigDecimal saldoAcumFuturo = saldoPartidaHoje;
        LocalDate cursor = inicio;
        int maxDias = 366;
        int count = 0;
        while (!cursor.isAfter(fim) && count++ < maxDias) {
            BigDecimal er = support.scale2(entRealPorDia.getOrDefault(cursor, BigDecimal.ZERO));
            BigDecimal sr = support.scale2(saiRealPorDia.getOrDefault(cursor, BigDecimal.ZERO));
            BigDecimal ep = support.scale2(entPrevPorDia.getOrDefault(cursor, BigDecimal.ZERO));
            BigDecimal sp = support.scale2(saiPrevPorDia.getOrDefault(cursor, BigDecimal.ZERO));
            int qtd = qtdTitulosPorDia.getOrDefault(cursor, 0);

            BigDecimal liqDia;
            BigDecimal saldoExibido;
            if (cursor.isBefore(hoje)) {
                liqDia = er.subtract(sr);
                saldoAcumHist = saldoAcumHist.add(liqDia);
                saldoExibido = saldoAcumHist;
            } else {
                liqDia = er.subtract(sr).add(ep).subtract(sp);
                saldoAcumFuturo = saldoAcumFuturo.add(ep).subtract(sp);
                saldoExibido = saldoAcumFuturo;
            }
            String tipoDado = cursor.isBefore(hoje) ? "REALIZADO" : (cursor.isEqual(hoje) ? "HOJE_MISTO" : "PREVISTO_PROJETADO");

            dias.add(new FluxoCaixaDiaCalendarioDTO(
                    cursor,
                    tipoDado,
                    er,
                    sr,
                    ep,
                    sp,
                    support.scale2(liqDia),
                    support.scale2(saldoExibido),
                    qtd,
                    saldoExibido.compareTo(BigDecimal.ZERO) < 0));
            cursor = cursor.plusDays(1);
        }
        return dias;
    }

    private List<FluxoCaixaCenarioProjecaoDTO> construirCenariosProjecao(
            LocalDate hoje,
            BigDecimal saldoAtualPartida,
            List<FluxoCaixaPrevistoItemDTO> itensPrevistos,
            FluxoCaixaSimulacaoRequestDTO simulacao) {
        return List.of(
                calcularCenario(
                        "OTIMISTA",
                        "Cenario Otimista",
                        "100% dos recebiveis a vencer na data prevista + recuperacao de 50% dos inadimplentes em ate 15 dias; 100% das obrigacoes previstas.",
                        new BigDecimal("100.00"),
                        new BigDecimal("0.50"),
                        new BigDecimal("1.00"),
                        hoje,
                        saldoAtualPartida,
                        itensPrevistos,
                        simulacao),
                calcularCenario(
                        "REALISTA",
                        "Cenario Realista (Base)",
                        "100% dos repasses de cartao + 92% dos recebiveis diretos/boletos no vencimento + 20% de recuperacao de vencidos; 100% das obrigacoes.",
                        new BigDecimal("92.00"),
                        new BigDecimal("0.20"),
                        new BigDecimal("1.00"),
                        hoje,
                        saldoAtualPartida,
                        itensPrevistos,
                        simulacao),
                calcularCenario(
                        "PESSIMISTA",
                        "Cenario Pessimista (Estresse de Liquidez)",
                        "100% dos repasses de cartao + 75% dos demais recebiveis, 0% de recuperacao de vencidos e margem de contingencia de +10% nas saidas.",
                        new BigDecimal("75.00"),
                        BigDecimal.ZERO,
                        new BigDecimal("1.10"),
                        hoje,
                        saldoAtualPartida,
                        itensPrevistos,
                        simulacao));
    }

    private FluxoCaixaCenarioProjecaoDTO calcularCenario(
            String codigo,
            String nome,
            String explicacao,
            BigDecimal pctRecebiveisDiretos,
            BigDecimal fatorRecuperacaoVencidos,
            BigDecimal multiplicadorSaidas,
            LocalDate hoje,
            BigDecimal saldoPartida,
            List<FluxoCaixaPrevistoItemDTO> itensPrevistos,
            FluxoCaixaSimulacaoRequestDTO simulacao) {
        Map<LocalDate, BigDecimal> entPorDia = new HashMap<>();
        Map<LocalDate, BigDecimal> saiPorDia = new HashMap<>();
        Map<LocalDate, Integer> qtdPorDia = new HashMap<>();

        BigDecimal fatorDireto = pctRecebiveisDiretos.divide(FluxoCaixaSupport.CEM, 4, RoundingMode.HALF_UP);

        for (FluxoCaixaPrevistoItemDTO item : itensPrevistos) {
            LocalDate dataBase = item.dataPrevistaLiquidacao() != null ? item.dataPrevistaLiquidacao() : item.dataVencimento();
            if ("ENTRADA".equals(item.natureza())) {
                boolean isCartao = "CARTAO_CREDITO".equals(item.modalidade()) || "CARTAO_DEBITO".equals(item.modalidade());
                if ("VENCIDO".equals(item.situacaoVencimento())) {
                    BigDecimal rec = item.saldoAbertoLiquido().multiply(fatorRecuperacaoVencidos);
                    if (rec.compareTo(BigDecimal.ZERO) > 0) {
                        LocalDate dataRec = hoje.plusDays(15);
                        entPorDia.merge(dataRec, rec, BigDecimal::add);
                        qtdPorDia.merge(dataRec, 1, Integer::sum);
                    }
                } else {
                    LocalDate alvo = dataBase.isBefore(hoje) ? hoje : dataBase;
                    if (simulacao != null && Boolean.TRUE.equals(simulacao.simularAntecipacaoCartao()) && isCartao) {
                        BigDecimal taxaSimPct = support.nvl(simulacao.taxaAntecipacaoSimuladaPercentual()).max(new BigDecimal("2.00"));
                        BigDecimal descAnt = item.saldoAbertoLiquido().multiply(taxaSimPct).divide(FluxoCaixaSupport.CEM, 2, RoundingMode.HALF_UP);
                        entPorDia.merge(hoje.plusDays(1), item.saldoAbertoLiquido().subtract(descAnt).max(BigDecimal.ZERO), BigDecimal::add);
                        qtdPorDia.merge(hoje.plusDays(1), 1, Integer::sum);
                    } else {
                        BigDecimal val = isCartao ? item.saldoAbertoLiquido() : item.saldoAbertoLiquido().multiply(fatorDireto);
                        entPorDia.merge(alvo, val, BigDecimal::add);
                        qtdPorDia.merge(alvo, 1, Integer::sum);
                    }
                }
            } else {
                LocalDate alvo = dataBase.isBefore(hoje) ? hoje.plusDays(1) : dataBase;
                BigDecimal val = item.saldoAbertoLiquido().multiply(multiplicadorSaidas);
                saiPorDia.merge(alvo, val, BigDecimal::add);
                qtdPorDia.merge(alvo, 1, Integer::sum);
            }
        }

        if (simulacao != null) {
            LocalDate dataSim = simulacao.dataSimulacao() != null && !simulacao.dataSimulacao().isBefore(hoje)
                    ? simulacao.dataSimulacao()
                    : hoje.plusDays(7);
            if (support.nvl(simulacao.entradaSimuladaAdicional()).compareTo(BigDecimal.ZERO) > 0) {
                entPorDia.merge(dataSim, simulacao.entradaSimuladaAdicional(), BigDecimal::add);
            }
            if (support.nvl(simulacao.saidaSimuladaAdicional()).compareTo(BigDecimal.ZERO) > 0) {
                saiPorDia.merge(dataSim, simulacao.saidaSimuladaAdicional(), BigDecimal::add);
            }
            if (support.nvl(simulacao.investimentoPlanejado()).compareTo(BigDecimal.ZERO) > 0) {
                saiPorDia.merge(dataSim, simulacao.investimentoPlanejado(), BigDecimal::add);
            }
            if (simulacao.itensSimulados() != null) {
                for (FluxoCaixaSimulacaoRequestDTO.ItemSimulacaoManualDTO itemSim : simulacao.itensSimulados()) {
                    if (itemSim.valor() == null || itemSim.valor().compareTo(BigDecimal.ZERO) <= 0) {
                        continue;
                    }
                    LocalDate dt = itemSim.dataPrevista() != null && !itemSim.dataPrevista().isBefore(hoje)
                            ? itemSim.dataPrevista()
                            : dataSim;
                    if ("ENTRADA".equalsIgnoreCase(itemSim.natureza())) {
                        entPorDia.merge(dt, itemSim.valor(), BigDecimal::add);
                    } else {
                        saiPorDia.merge(dt, itemSim.valor(), BigDecimal::add);
                    }
                }
            }
        }

        BigDecimal saldoAcum = saldoPartida;
        BigDecimal menorSaldo = saldoPartida;
        LocalDate dataMenor = hoje;

        BigDecimal s7 = saldoPartida;
        BigDecimal s15 = saldoPartida;
        BigDecimal s30 = saldoPartida;
        BigDecimal s60 = saldoPartida;
        BigDecimal s90 = saldoPartida;

        List<FluxoCaixaDiaCalendarioDTO> serie = new ArrayList<>(91);
        for (int d = 0; d <= 90; d++) {
            LocalDate data = hoje.plusDays(d);
            BigDecimal ep = support.scale2(entPorDia.getOrDefault(data, BigDecimal.ZERO));
            BigDecimal sp = support.scale2(saiPorDia.getOrDefault(data, BigDecimal.ZERO));
            BigDecimal liq = ep.subtract(sp);
            saldoAcum = saldoAcum.add(liq);

            if (saldoAcum.compareTo(menorSaldo) < 0) {
                menorSaldo = saldoAcum;
                dataMenor = data;
            }
            if (d == 7) s7 = saldoAcum;
            if (d == 15) s15 = saldoAcum;
            if (d == 30) s30 = saldoAcum;
            if (d == 60) s60 = saldoAcum;
            if (d == 90) s90 = saldoAcum;

            serie.add(new FluxoCaixaDiaCalendarioDTO(
                    data,
                    simulacao != null ? "SIMULADO" : "PROJETADO",
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    ep,
                    sp,
                    support.scale2(liq),
                    support.scale2(saldoAcum),
                    qtdPorDia.getOrDefault(data, 0),
                    saldoAcum.compareTo(BigDecimal.ZERO) < 0));
        }

        boolean risco = menorSaldo.compareTo(BigDecimal.ZERO) < 0;
        BigDecimal capitalGiroAdicional = risco ? support.scale2(menorSaldo.abs()) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        return new FluxoCaixaCenarioProjecaoDTO(
                codigo,
                nome,
                explicacao,
                support.scale2(pctRecebiveisDiretos),
                support.scale2(multiplicadorSaidas.subtract(BigDecimal.ONE).multiply(FluxoCaixaSupport.CEM)),
                support.scale2(saldoPartida),
                support.scale2(s7),
                support.scale2(s15),
                support.scale2(s30),
                support.scale2(s60),
                support.scale2(s90),
                support.scale2(menorSaldo),
                dataMenor,
                risco,
                capitalGiroAdicional,
                serie);
    }

    private DiagnosticoLiquidezDTO construirDiagnosticoLiquidez(
            LocalDate hoje,
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoFiltroId,
            BigDecimal disponibilidadeAtual,
            BigDecimal geracaoCaixaPeriodo,
            BigDecimal entradasPendentes,
            BigDecimal entradasPendentes30d,
            BigDecimal entradasVencidas,
            BigDecimal saidasPendentes,
            BigDecimal saidasPendentes30d,
            BigDecimal saidasVencidas,
            BigDecimal comprometimentoFornecedores,
            BigDecimal repassesCartaoBruto,
            BigDecimal taxasCartaoPrevistas,
            BigDecimal repassesCartaoLiquido,
            BigDecimal recebiveisAntecipados,
            BigDecimal recebiveisTotaisCartao,
            FluxoCaixaCenarioProjecaoDTO cenarioRealista,
            Map<String, BigDecimal> pressaoPorGrupo) {

        YearMonth ymAtual = YearMonth.from(hoje);
        DreGerencialResponseDTO dreAtual = dreGerencialService.apurarDre(
                new DreGerencialService.FiltroDreRequest(
                        "MENSAL",
                        ymAtual.toString(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        false,
                        null,
                        null,
                        null,
                        centroCustoFiltroId,
                        filialFiltroId,
                        consolidarFiliais),
                empresaId,
                currentFilialId);

        BigDecimal resultadoDre = support.nvl(dreAtual.indicadores().resultadoLiquidoGerencial());
        BigDecimal diffDreCaixa = support.scale2(resultadoDre.subtract(geracaoCaixaPeriodo));

        BigDecimal totalCarteiraReceber = entradasPendentes.add(entradasVencidas);
        BigDecimal taxaInadimplencia = totalCarteiraReceber.compareTo(BigDecimal.ZERO) > 0
                ? entradasVencidas.multiply(FluxoCaixaSupport.CEM).divide(totalCarteiraReceber, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        BigDecimal depAntecipacao = recebiveisTotaisCartao.compareTo(BigDecimal.ZERO) > 0
                ? recebiveisAntecipados.multiply(FluxoCaixaSupport.CEM).divide(recebiveisTotaisCartao, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        boolean riscoInsuf = cenarioRealista.riscoInsuficienciaCaixa()
                || disponibilidadeAtual.compareTo(BigDecimal.ZERO) < 0;
        boolean sustentaOperacao = !riscoInsuf && cenarioRealista.saldoProjetado30Dias().compareTo(BigDecimal.ZERO) >= 0;

        BigDecimal menorSaldo60 = cenarioRealista.menorSaldoProjetado();
        BigDecimal reservaMinima = saidasPendentes30d.multiply(new BigDecimal("0.25")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal margemInvestimento = menorSaldo60.subtract(reservaMinima).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        boolean podeInvestir = !riscoInsuf && margemInvestimento.compareTo(new BigDecimal("100.00")) >= 0;

        String nivelSaude;
        String manchete;
        if (riscoInsuf) {
            nivelSaude = "CRITICO";
            manchete = "Alerta de liquidez: o fluxo projetado aponta risco de saldo negativo (menor saldo R$ "
                    + cenarioRealista.menorSaldoProjetado() + " em " + cenarioRealista.dataMenorSaldo()
                    + "), exigindo reforco ou renegociacao de R$ " + cenarioRealista.necessidadeCapitalGiroAdicional() + ".";
        } else if (saidasVencidas.compareTo(BigDecimal.ZERO) > 0 || taxaInadimplencia.compareTo(new BigDecimal("15.00")) > 0) {
            nivelSaude = "ATENCAO";
            manchete = "Disponibilidade positiva de R$ " + support.scale2(disponibilidadeAtual)
                    + ", porem ha obrigacoes vencidas (R$ " + support.scale2(saidasVencidas)
                    + ") ou inadimplencia de clientes (" + taxaInadimplencia + "%) que requerem acao imediata.";
        } else {
            nivelSaude = "SAUDAVEL";
            manchete = "Disponibilidade imediata de R$ " + support.scale2(disponibilidadeAtual)
                    + " e saldo projetado em 30 dias de R$ " + cenarioRealista.saldoProjetado30Dias()
                    + ", com capacidade de honrar compromissos no horizonte de 90 dias.";
        }

        String expDreCaixa;
        if (resultadoDre.compareTo(geracaoCaixaPeriodo) > 0) {
            expDreCaixa = "A DRE apurou resultado economico de R$ " + support.scale2(resultadoDre)
                    + ", enquanto a geracao liquida de caixa foi de R$ " + support.scale2(geracaoCaixaPeriodo)
                    + " (diferenca de R$ " + diffDreCaixa + " retida em vendas a prazo/cartoes a receber ou pagamento de passivos anteriores).";
        } else if (resultadoDre.compareTo(geracaoCaixaPeriodo) < 0) {
            expDreCaixa = "A geracao de caixa (R$ " + support.scale2(geracaoCaixaPeriodo)
                    + ") superou o resultado por competencia da DRE (R$ " + support.scale2(resultadoDre)
                    + "), impulsionada pelo recebimento de parcelas anteriores ou prazos concedidos por fornecedores.";
        } else {
            expDreCaixa = "O resultado economico da DRE (R$ " + support.scale2(resultadoDre)
                    + ") esta alinhado com a geracao de caixa realizada no periodo.";
        }

        List<String> contasComprometendo = pressaoPorGrupo.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .limit(5)
                .map(e -> e.getKey() + ": R$ " + support.scale2(e.getValue()))
                .toList();

        List<String> alertas = new ArrayList<>();
        List<String> recomendacoes = new ArrayList<>();

        if (riscoInsuf) {
            alertas.add("Risco de insuficiencia de caixa detectado em " + cenarioRealista.dataMenorSaldo()
                    + " (necessidade estimada de capital de giro: R$ " + cenarioRealista.necessidadeCapitalGiroAdicional() + "). [Fonte: Projecao Realista 90d]");
            recomendacoes.add("Escalone vencimentos junto a fornecedores ou acione cobranca de recebiveis antes de "
                    + cenarioRealista.dataMenorSaldo() + " para evitar descoberto bancario.");
        }
        if (saidasVencidas.compareTo(BigDecimal.ZERO) > 0) {
            alertas.add("Existem R$ " + support.scale2(saidasVencidas)
                    + " em contas a pagar/despesas vencidas pendentes de baixa. [Fonte: Contas a Pagar / Despesas]");
            recomendacoes.add("Regularize ou renegocie as obrigacoes vencidas para evitar encargos moratorios na Linha 14 da DRE.");
        }
        if (entradasVencidas.compareTo(BigDecimal.ZERO) > 0) {
            alertas.add("Existem R$ " + support.scale2(entradasVencidas) + " em contas a receber vencidas ("
                    + taxaInadimplencia + "% da carteira aberta). [Fonte: Contas a Receber]");
            recomendacoes.add("Acione a regua de cobranca para recuperar os R$ " + support.scale2(entradasVencidas) + " de clientes em atraso.");
        }
        if (depAntecipacao.compareTo(new BigDecimal("35.00")) > 0) {
            alertas.add("Dependencia elevada de antecipacao de recebiveis (" + depAntecipacao
                    + "% do volume de cartoes). [Fonte: Recebiveis de Cartao]");
            recomendacoes.add("Reduza gradualmente a antecipacao de cartoes para preservar a margem liquida contra taxas financeiras.");
        }
        if (alertas.isEmpty()) {
            alertas.add("Nenhum alerta critico de liquidez identificado para os proximos 90 dias. [Fonte: Painel de Fluxo de Caixa]");
        }
        if (podeInvestir) {
            recomendacoes.add("A empresa possui margem de seguranca estimada de R$ " + margemInvestimento
                    + " para novos investimentos sem comprometer a reserva operacional. [Fonte: Projecao de Liquidez]");
        } else if (!riscoInsuf) {
            recomendacoes.add("Preserve o caixa atual como capital de giro operacional antes de assumir imobilizacoes ou expansoes. [Fonte: Projecao de Liquidez]");
        }

        return new DiagnosticoLiquidezDTO(
                nivelSaude,
                manchete,
                support.scale2(disponibilidadeAtual),
                support.scale2(entradasPendentes30d),
                support.scale2(saidasPendentes30d),
                support.scale2(saidasVencidas),
                support.scale2(entradasVencidas),
                taxaInadimplencia,
                support.scale2(comprometimentoFornecedores),
                support.scale2(repassesCartaoBruto),
                support.scale2(taxasCartaoPrevistas),
                support.scale2(repassesCartaoLiquido),
                depAntecipacao,
                support.scale2(geracaoCaixaPeriodo),
                support.scale2(resultadoDre),
                diffDreCaixa,
                expDreCaixa,
                riscoInsuf,
                sustentaOperacao,
                podeInvestir,
                margemInvestimento,
                contasComprometendo,
                alertas,
                recomendacoes);
    }
}
