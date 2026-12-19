package com.apexgestor.financeiro.fluxocaixa;

import DTO.BaixaTituloFinanceiroRequestDTO;
import DTO.EstornoMovimentacaoRequestDTO;
import DTO.FluxoCaixaPrevistoItemDTO;
import DTO.GerarParcelasRequestDTO;
import DTO.MovimentacaoFinanceiraResponseDTO;
import DTO.TransferenciaInternaRequestDTO;
import Model.CentroCusto;
import Model.ClassificacaoCusto;
import Model.ContaFinanceira;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.FinanceiroStatus;
import Model.GrupoDreGerencial;
import Model.ModalidadeRecebivel;
import Model.MovimentacaoFinanceira;
import Model.NaturezaContaGerencial;
import Model.OrigemMovimentacaoFinanceira;
import Model.PlanoContasGerencial;
import Model.TipoContaGerencial;
import Model.TipoDespesa;
import Model.TipoMovimentacaoFinanceira;
import Repository.CategoriaRepository;
import Repository.CentroCustoRepository;
import Repository.ClienteRepository;
import Repository.ContaFinanceiraRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.FormaPagamentoRepository;
import Repository.FornecedorRepository;
import Repository.MovimentacaoFinanceiraRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.TipoDespesaRepository;
import Repository.VendaRepository;
import Service.PrivacyGuardService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Geracao de parcelamentos, baixas parciais/integrais (incluindo cartao e antecipacao),
 * transferencias internas entre contas proprias e estornos auditaveis.
 */
@Component
public class MovimentacaoLiquidacaoService {

    private final ContaFinanceiraRepository contaFinanceiraRepository;
    private final MovimentacaoFinanceiraRepository movimentacaoRepository;
    private final ContaPagarRepository contaPagarRepository;
    private final ContaReceberRepository contaReceberRepository;
    private final DespesaRepository despesaRepository;
    private final TipoDespesaRepository tipoDespesaRepository;
    private final PlanoContasGerencialRepository planoContasRepository;
    private final CentroCustoRepository centroCustoRepository;
    private final ClienteRepository clienteRepository;
    private final FornecedorRepository fornecedorRepository;
    private final CategoriaRepository categoriaRepository;
    private final FormaPagamentoRepository formaPagamentoRepository;
    private final VendaRepository vendaRepository;
    private final PrivacyGuardService privacyGuardService;
    private final ContaFinanceiraManager contaFinanceiraManager;
    private final FluxoCaixaSupport support;

    public MovimentacaoLiquidacaoService(
            ContaFinanceiraRepository contaFinanceiraRepository,
            MovimentacaoFinanceiraRepository movimentacaoRepository,
            ContaPagarRepository contaPagarRepository,
            ContaReceberRepository contaReceberRepository,
            DespesaRepository despesaRepository,
            TipoDespesaRepository tipoDespesaRepository,
            PlanoContasGerencialRepository planoContasRepository,
            CentroCustoRepository centroCustoRepository,
            ClienteRepository clienteRepository,
            FornecedorRepository fornecedorRepository,
            CategoriaRepository categoriaRepository,
            FormaPagamentoRepository formaPagamentoRepository,
            VendaRepository vendaRepository,
            PrivacyGuardService privacyGuardService,
            ContaFinanceiraManager contaFinanceiraManager,
            FluxoCaixaSupport support) {
        this.contaFinanceiraRepository = contaFinanceiraRepository;
        this.movimentacaoRepository = movimentacaoRepository;
        this.contaPagarRepository = contaPagarRepository;
        this.contaReceberRepository = contaReceberRepository;
        this.despesaRepository = despesaRepository;
        this.tipoDespesaRepository = tipoDespesaRepository;
        this.planoContasRepository = planoContasRepository;
        this.centroCustoRepository = centroCustoRepository;
        this.clienteRepository = clienteRepository;
        this.fornecedorRepository = fornecedorRepository;
        this.categoriaRepository = categoriaRepository;
        this.formaPagamentoRepository = formaPagamentoRepository;
        this.vendaRepository = vendaRepository;
        this.privacyGuardService = privacyGuardService;
        this.contaFinanceiraManager = contaFinanceiraManager;
        this.support = support;
    }

    public List<FluxoCaixaPrevistoItemDTO> gerarParcelas(
            GerarParcelasRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        String natureza = support.normalizeRequired(body.natureza(), "Natureza (RECEBER ou PAGAR) e obrigatoria.")
                .toUpperCase(Locale.ROOT);
        String descricaoBase = support.normalizeRequired(body.descricao(), "Descricao do parcelamento e obrigatoria.");
        BigDecimal valorTotal = support.positive(body.valorTotal(), "Valor total deve ser maior que zero.");
        int qtd = Math.max(1, body.quantidadeParcelas());
        int intervalo = body.intervaloDias() != null ? Math.max(1, body.intervaloDias()) : 30;
        LocalDate primeiroVenc = Objects.requireNonNull(body.primeiroVencimento(), "Primeiro vencimento e obrigatorio.");
        LocalDate dataComp = body.dataCompetencia() != null ? body.dataCompetencia() : LocalDate.now();
        String grupoId = "PARC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);

        validarReferenciasParcelamento(body, empresaId, filialId);

        BigDecimal valorParcelaPadrao = valorTotal.divide(BigDecimal.valueOf(qtd), 2, RoundingMode.DOWN);
        BigDecimal acumulado = BigDecimal.ZERO;
        List<FluxoCaixaPrevistoItemDTO> gerados = new ArrayList<>(qtd);

        if ("RECEBER".equals(natureza)) {
            ModalidadeRecebivel mod = body.modalidadeRecebivel() != null
                    ? body.modalidadeRecebivel()
                    : ModalidadeRecebivel.DIRETO;
            BigDecimal taxaPct = support.nvl(body.taxaPercentualCartao()).max(BigDecimal.ZERO);
            int diasRepasse = body.prazoRepasseDias() != null && body.prazoRepasseDias() >= 0
                    ? body.prazoRepasseDias()
                    : 0;

            for (int i = 1; i <= qtd; i++) {
                BigDecimal valorBrutoParc = (i == qtd)
                        ? valorTotal.subtract(acumulado)
                        : valorParcelaPadrao;
                acumulado = acumulado.add(valorBrutoParc);

                BigDecimal valorTaxaParc = taxaPct.compareTo(BigDecimal.ZERO) > 0
                        ? valorBrutoParc.multiply(taxaPct).divide(FluxoCaixaSupport.CEM, 2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO;
                BigDecimal valorLiquidoParc = valorBrutoParc.subtract(valorTaxaParc).max(BigDecimal.ZERO);

                LocalDate venc = primeiroVenc.plusDays((long) (i - 1) * intervalo);
                LocalDate repasse = diasRepasse > 0
                        ? dataComp.plusDays((long) i * diasRepasse)
                        : venc;

                ContaReceber cr = new ContaReceber();
                cr.setVendaId(body.vendaId());
                cr.setClienteId(body.clienteId());
                cr.setFormaPagamentoId(body.formaPagamentoId());
                cr.setEmpresaId(empresaId);
                cr.setFilialId(filialId);
                cr.setDescricao(descricaoBase + " (" + i + "/" + qtd + ")");
                cr.setValorBruto(support.scale2(valorBrutoParc));
                cr.setDesconto(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                cr.setValorTaxa(support.scale2(valorTaxaParc));
                cr.setTaxaPercentual(taxaPct);
                cr.setTaxaAntecipacao(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                cr.setValorLiquido(support.scale2(valorLiquidoParc));
                cr.setValorPago(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                cr.setSaldo(support.scale2(valorLiquidoParc));
                cr.setVencimento(venc);
                cr.setDataPrevistaRepasse(repasse);
                cr.setDataCompetencia(dataComp);
                cr.setDataEmissao(dataComp);
                cr.setStatus(FinanceiroStatus.ABERTO);
                cr.setCriadoEm(LocalDateTime.now());
                cr.setPlanoContaId(body.planoContaId());
                cr.setCentroCustoId(body.centroCustoId());
                cr.setContaFinanceiraId(body.contaFinanceiraId());
                cr.setNumeroParcela(i);
                cr.setTotalParcelas(qtd);
                cr.setGrupoParcelamento(grupoId);
                cr.setModalidadeRecebivel(mod);
                cr.setAntecipado(false);

                ContaReceber salva = contaReceberRepository.save(cr);
                gerados.add(support.toPrevistoReceber(salva, LocalDate.now(), Map.of(), Map.of(), Map.of()));
            }
        } else if ("PAGAR".equals(natureza)) {
            for (int i = 1; i <= qtd; i++) {
                BigDecimal valorParc = (i == qtd)
                        ? valorTotal.subtract(acumulado)
                        : valorParcelaPadrao;
                acumulado = acumulado.add(valorParc);
                LocalDate venc = primeiroVenc.plusDays((long) (i - 1) * intervalo);

                ContaPagar cp = new ContaPagar();
                cp.setFornecedorId(body.fornecedorId());
                cp.setCategoriaId(body.categoriaId());
                cp.setFormaPagamentoPrevistaId(body.formaPagamentoId());
                crInitDefaultsForPay(cp, body, empresaId, filialId, descricaoBase + " (" + i + "/" + qtd + ")",
                        valorParc, venc, dataComp, i, qtd, grupoId);

                ContaPagar salva = contaPagarRepository.save(cp);
                gerados.add(support.toPrevistoPagar(salva, LocalDate.now(), Map.of(), Map.of(), Map.of()));
            }
        } else {
            throw new IllegalArgumentException("Natureza invalida: utilize RECEBER ou PAGAR.");
        }

        support.registrarAuditoria("PARCELAMENTO_GERADO", "FluxoCaixa", null,
                "natureza=" + natureza + ";grupo=" + grupoId + ";parcelas=" + qtd + ";valorTotal=" + valorTotal,
                "Geracao de parcelamento no fluxo de caixa previsto.", empresaId, filialId, request);
        return gerados;
    }

    private void crInitDefaultsForPay(
            ContaPagar cp,
            GerarParcelasRequestDTO body,
            Long empresaId,
            Long filialId,
            String desc,
            BigDecimal valorParc,
            LocalDate venc,
            LocalDate dataComp,
            int i,
            int qtd,
            String grupoId) {
        cp.setEmpresaId(empresaId);
        cp.setFilialId(filialId);
        cp.setDescricao(desc);
        cp.setValor(support.scale2(valorParc));
        cp.setValorPago(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        cp.setSaldo(support.scale2(valorParc));
        cp.setVencimento(venc);
        cp.setDataCompetencia(dataComp);
        cp.setDataEmissao(dataComp);
        cp.setStatus(FinanceiroStatus.ABERTO);
        cp.setCriadoEm(LocalDateTime.now());
        cp.setPlanoContaId(body.planoContaId());
        cp.setCentroCustoId(body.centroCustoId());
        cp.setContaFinanceiraId(body.contaFinanceiraId());
        cp.setNumeroParcela(i);
        cp.setTotalParcelas(qtd);
        cp.setGrupoParcelamento(grupoId);
        cp.setRecorrente(Boolean.TRUE.equals(body.recorrente()));
        cp.setPeriodicidade(support.trimToNull(body.periodicidade()));
    }

    private void validarReferenciasParcelamento(GerarParcelasRequestDTO body, Long empresaId, Long filialId) {
        if (body.vendaId() != null) {
            vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(body.vendaId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Venda informada nao encontrada no tenant."));
        }
        if (body.clienteId() != null) {
            clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(body.clienteId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Cliente informado nao encontrado no tenant."));
        }
        if (body.fornecedorId() != null) {
            fornecedorRepository.findByIdFornecedorAndEmpresaIdAndFilialId(body.fornecedorId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Fornecedor informado nao encontrado no tenant."));
        }
        if (body.categoriaId() != null) {
            categoriaRepository.findVisibleById(body.categoriaId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Categoria informada nao encontrada no tenant."));
        }
        if (body.formaPagamentoId() != null) {
            formaPagamentoRepository.findVisibleById(body.formaPagamentoId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Forma de pagamento informada nao encontrada no tenant."));
        }
        if (body.planoContaId() != null) {
            PlanoContasGerencial pc = planoContasRepository
                    .findByIdPlanoContaAndEmpresaIdAndFilialId(body.planoContaId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Conta do plano de contas nao encontrada no tenant."));
            if (!pc.isAtivo() || !pc.isAceitaLancamento()) {
                throw new IllegalArgumentException("A conta do plano de contas deve estar ativa e ser analitica (aceitaLancamento=true).");
            }
        }
        if (body.centroCustoId() != null) {
            CentroCusto cc = centroCustoRepository
                    .findByIdCentroCustoAndEmpresaIdAndFilialId(body.centroCustoId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Centro de custo nao encontrado no tenant."));
            if (!cc.isAtivo()) {
                throw new IllegalArgumentException("O centro de custo selecionado esta inativo.");
            }
        }
        if (body.contaFinanceiraId() != null) {
            ContaFinanceira cf = contaFinanceiraRepository
                    .findByIdContaFinanceiraAndEmpresaIdAndFilialId(body.contaFinanceiraId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Conta financeira nao encontrada no tenant."));
            if (!cf.isAtivo()) {
                throw new IllegalArgumentException("A conta financeira selecionada esta inativa.");
            }
        }
    }

    public MovimentacaoFinanceiraResponseDTO baixarContaReceber(
            Long idContaReceber,
            BaixaTituloFinanceiroRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        String idemKey = support.trimToNull(body.idempotencyKey());
        if (idemKey != null) {
            Optional<MovimentacaoFinanceira> existente = movimentacaoRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(idemKey, empresaId, filialId);
            if (existente.isPresent()) {
                MovimentacaoFinanceira ex = existente.get();
                boolean mesmaOrigem = Objects.equals(ex.getOrigemId(), idContaReceber)
                        && (ex.getOrigemTipo() == OrigemMovimentacaoFinanceira.CONTA_RECEBER
                                || ex.getOrigemTipo() == OrigemMovimentacaoFinanceira.LIQUIDACAO_CARTAO
                                || ex.getOrigemTipo() == OrigemMovimentacaoFinanceira.ANTECIPACAO_RECEBIVEL)
                        && support.scale2(ex.getValorBruto()).compareTo(support.scale2(body.valorLiquidado())) == 0;
                if (!mesmaOrigem) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada em outra operacao financeira.");
                }
                return support.toMovimentacaoResponse(ex, Map.of(), Map.of(), Map.of());
            }
        }

        ContaReceber cr = contaReceberRepository.findByIdContaReceberAndEmpresaIdAndFilialId(
                        idContaReceber, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conta a receber nao encontrada no tenant."));

        if (cr.getStatus() == FinanceiroStatus.CANCELADO || cr.getStatus() == FinanceiroStatus.DEVOLVIDO) {
            throw new IllegalArgumentException("Nao e permitido baixar uma conta a receber cancelada ou devolvida.");
        }
        if (cr.getStatus() == FinanceiroStatus.PAGO && support.nvl(cr.getSaldo()).compareTo(BigDecimal.ZERO) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta conta a receber ja se encontra integralmente liquidada.");
        }

        BigDecimal saldoAberto = support.calcularSaldoAbertoReceber(cr);
        BigDecimal saldoBrutoAberto = support.nvl(cr.getValorBruto())
                .subtract(support.nvl(cr.getDesconto()))
                .subtract(support.nvl(cr.getValorPago()))
                .max(saldoAberto);
        BigDecimal valorInformado = support.positive(body.valorLiquidado(), "Valor liquidado deve ser maior que zero.");
        if (valorInformado.compareTo(saldoBrutoAberto) > 0) {
            throw new IllegalArgumentException("Valor liquidado (R$ " + support.scale2(valorInformado)
                    + ") excede o saldo em aberto do recebivel (R$ " + support.scale2(saldoBrutoAberto) + ").");
        }

        boolean primeiraBaixa = support.nvl(cr.getValorPago()).compareTo(BigDecimal.ZERO) == 0;
        BigDecimal taxaProvisionada = support.nvl(cr.getValorTaxa()).max(BigDecimal.ZERO);

        BigDecimal valorBrutoBaixa = valorInformado;
        BigDecimal taxaOperadora;
        if (body.valorTaxa() != null) {
            taxaOperadora = body.valorTaxa().max(BigDecimal.ZERO);
        } else if (primeiraBaixa && taxaProvisionada.compareTo(BigDecimal.ZERO) > 0) {
            taxaOperadora = taxaProvisionada;
            if (valorInformado.compareTo(saldoAberto) == 0 && saldoBrutoAberto.compareTo(saldoAberto) > 0) {
                valorBrutoBaixa = saldoBrutoAberto;
            }
        } else {
            taxaOperadora = BigDecimal.ZERO;
        }

        BigDecimal taxaAntecip = support.nvl(body.taxaAntecipacao()).max(BigDecimal.ZERO);
        BigDecimal jurosDesc = support.nvl(body.valorJurosDesconto());
        boolean antecipacao = Boolean.TRUE.equals(body.antecipacaoRecebivel()) || taxaAntecip.compareTo(BigDecimal.ZERO) > 0;

        BigDecimal totalTaxasBaixa = taxaOperadora.add(taxaAntecip);
        BigDecimal valorLiquidoCaixa = valorBrutoBaixa.subtract(totalTaxasBaixa).add(jurosDesc);
        if (valorLiquidoCaixa.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("As taxas informadas nao podem superar o valor liquidado.");
        }

        ContaFinanceira contaDestino = contaFinanceiraManager.resolverContaFinanceiraOperacao(
                body.contaFinanceiraId() != null ? body.contaFinanceiraId() : cr.getContaFinanceiraId(),
                empresaId,
                filialId);

        LocalDate dataLiq = body.dataLiquidacao() != null ? body.dataLiquidacao() : LocalDate.now();
        BigDecimal novoValorPago = support.nvl(cr.getValorPago()).add(valorBrutoBaixa);
        BigDecimal novoSaldoBruto = saldoBrutoAberto.subtract(valorBrutoBaixa).max(BigDecimal.ZERO);
        BigDecimal novoTaxaTotal = primeiraBaixa
                ? taxaOperadora
                : support.nvl(cr.getValorTaxa()).add(taxaOperadora);
        BigDecimal novoSaldo = novoSaldoBruto.compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO
                : novoSaldoBruto.subtract(taxaProvisionada.subtract(novoTaxaTotal).max(BigDecimal.ZERO)).max(BigDecimal.ZERO);

        cr.setValorPago(support.scale2(novoValorPago));
        cr.setSaldo(support.scale2(novoSaldo));
        cr.setValorTaxa(support.scale2(novoTaxaTotal));
        cr.setTaxaAntecipacao(support.scale2(support.nvl(cr.getTaxaAntecipacao()).add(taxaAntecip)));
        if (antecipacao) {
            cr.setAntecipado(true);
        }
        cr.setContaFinanceiraId(contaDestino.getIdContaFinanceira());
        cr.setPagoEm(dataLiq.atTime(LocalTime.now()));
        cr.setStatus(novoSaldo.compareTo(BigDecimal.ZERO) == 0 ? FinanceiroStatus.PAGO : FinanceiroStatus.PARCIAL);
        contaReceberRepository.save(cr);

        OrigemMovimentacaoFinanceira origemMov = antecipacao
                ? OrigemMovimentacaoFinanceira.ANTECIPACAO_RECEBIVEL
                : (cr.getModalidadeRecebivel() == ModalidadeRecebivel.CARTAO_CREDITO
                        || cr.getModalidadeRecebivel() == ModalidadeRecebivel.CARTAO_DEBITO
                        ? OrigemMovimentacaoFinanceira.LIQUIDACAO_CARTAO
                        : OrigemMovimentacaoFinanceira.CONTA_RECEBER);

        MovimentacaoFinanceira mov = new MovimentacaoFinanceira();
        mov.setEmpresaId(empresaId);
        mov.setFilialId(filialId);
        mov.setContaFinanceiraId(contaDestino.getIdContaFinanceira());
        mov.setTipoMovimentacao(TipoMovimentacaoFinanceira.ENTRADA);
        mov.setOrigemTipo(origemMov);
        mov.setOrigemId(cr.getIdContaReceber());
        mov.setDescricao((cr.getDescricao() != null ? cr.getDescricao() : "Recebivel #" + cr.getIdContaReceber())
                + (novoSaldo.compareTo(BigDecimal.ZERO) > 0 ? " [Baixa Parcial]" : " [Baixa Integral]")
                + (antecipacao ? " [Antecipado]" : ""));
        mov.setDocumentoReferencia("CR-" + cr.getIdContaReceber());
        mov.setDataMovimentacao(dataLiq);
        mov.setDataHoraRegistro(LocalDateTime.now());
        mov.setValorBruto(support.scale2(valorBrutoBaixa));
        mov.setValorTaxa(support.scale2(totalTaxasBaixa));
        mov.setValorJurosDesconto(support.scale2(jurosDesc));
        mov.setValorLiquido(support.scale2(valorLiquidoCaixa));
        mov.setPlanoContaId(cr.getPlanoContaId());
        mov.setCentroCustoId(cr.getCentroCustoId());
        mov.setIdempotencyKey(idemKey);
        mov.setCriadoPor(privacyGuardService.currentUserLogin(request));
        MovimentacaoFinanceira movSalva = movimentacaoRepository.save(mov);

        if (totalTaxasBaixa.compareTo(BigDecimal.ZERO) > 0) {
            String tagOrigem = FluxoCaixaSupport.TAG_TAXA_DEDUZIDA_ORIGEM + cr.getIdContaReceber()
                    + ":MOV-" + movSalva.getIdMovimentacaoFinanceira() + "] ";
            registrarDespesaFinanceiraAutomatica(
                    empresaId,
                    filialId,
                    dataLiq,
                    totalTaxasBaixa,
                    tagOrigem + (antecipacao ? "Taxa de antecipacao de recebivel #" : "Taxa de liquidacao de recebivel #") + cr.getIdContaReceber(),
                    cr.getCentroCustoId());
        }

        contaDestino.setSaldoAtual(support.scale2(support.nvl(contaDestino.getSaldoAtual()).add(valorLiquidoCaixa)));
        contaDestino.setAtualizadoEm(LocalDateTime.now());
        contaFinanceiraRepository.save(contaDestino);

        support.registrarAuditoria(
                antecipacao ? "RECEBIVEL_ANTECIPADO" : "CONTA_RECEBER_BAIXADA",
                "ContaReceber",
                cr.getIdContaReceber(),
                "valorBruto=" + valorBrutoBaixa + ";taxas=" + totalTaxasBaixa + ";liquido=" + valorLiquidoCaixa + ";saldoRestante=" + novoSaldo,
                "Liquidacao de conta a receber no fluxo de caixa.",
                empresaId,
                filialId,
                request);

        return support.toMovimentacaoResponse(movSalva, Map.of(contaDestino.getIdContaFinanceira(), contaDestino), Map.of(), Map.of());
    }

    public MovimentacaoFinanceiraResponseDTO baixarContaPagar(
            Long idContaPagar,
            BaixaTituloFinanceiroRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        String idemKey = support.trimToNull(body.idempotencyKey());
        if (idemKey != null) {
            Optional<MovimentacaoFinanceira> existente = movimentacaoRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(idemKey, empresaId, filialId);
            if (existente.isPresent()) {
                MovimentacaoFinanceira ex = existente.get();
                boolean mesmaOrigem = Objects.equals(ex.getOrigemId(), idContaPagar)
                        && ex.getOrigemTipo() == OrigemMovimentacaoFinanceira.CONTA_PAGAR
                        && support.scale2(ex.getValorBruto()).compareTo(support.scale2(body.valorLiquidado())) == 0;
                if (!mesmaOrigem) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada em outra operacao financeira.");
                }
                return support.toMovimentacaoResponse(ex, Map.of(), Map.of(), Map.of());
            }
        }

        ContaPagar cp = contaPagarRepository.findByIdContaPagarAndEmpresaIdAndFilialId(
                        idContaPagar, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conta a pagar nao encontrada no tenant."));

        if (cp.getStatus() == FinanceiroStatus.CANCELADO || cp.getStatus() == FinanceiroStatus.DEVOLVIDO) {
            throw new IllegalArgumentException("Nao e permitido baixar uma obrigacao cancelada ou devolvida.");
        }
        BigDecimal saldoAberto = support.calcularSaldoAbertoPagar(cp);
        if (cp.getStatus() == FinanceiroStatus.PAGO && saldoAberto.compareTo(BigDecimal.ZERO) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta obrigacao ja se encontra integralmente paga.");
        }

        BigDecimal valorPrincipalPago = support.positive(body.valorLiquidado(), "Valor pago deve ser maior que zero.");
        if (valorPrincipalPago.compareTo(saldoAberto) > 0) {
            throw new IllegalArgumentException("Valor pago (R$ " + support.scale2(valorPrincipalPago)
                    + ") excede o saldo em aberto da obrigacao (R$ " + support.scale2(saldoAberto) + ").");
        }

        BigDecimal taxaBancaria = support.nvl(body.valorTaxa()).max(BigDecimal.ZERO);
        BigDecimal jurosMultaOuDesconto = support.nvl(body.valorJurosDesconto());
        BigDecimal valorSaidaCaixa = valorPrincipalPago.add(taxaBancaria).add(jurosMultaOuDesconto);
        if (valorSaidaCaixa.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Valor efetivo de desembolso deve ser maior que zero.");
        }

        ContaFinanceira contaOrigem = contaFinanceiraManager.resolverContaFinanceiraOperacao(
                body.contaFinanceiraId() != null ? body.contaFinanceiraId() : cp.getContaFinanceiraId(),
                empresaId,
                filialId);

        LocalDate dataLiq = body.dataLiquidacao() != null ? body.dataLiquidacao() : LocalDate.now();
        BigDecimal novoPago = support.nvl(cp.getValorPago()).add(valorPrincipalPago);
        BigDecimal novoSaldo = saldoAberto.subtract(valorPrincipalPago).max(BigDecimal.ZERO);

        cp.setValorPago(support.scale2(novoPago));
        cp.setSaldo(support.scale2(novoSaldo));
        cp.setContaFinanceiraId(contaOrigem.getIdContaFinanceira());
        cp.setPagoEm(dataLiq.atTime(LocalTime.now()));
        cp.setStatus(novoSaldo.compareTo(BigDecimal.ZERO) == 0 ? FinanceiroStatus.PAGO : FinanceiroStatus.PARCIAL);
        contaPagarRepository.save(cp);

        MovimentacaoFinanceira mov = new MovimentacaoFinanceira();
        mov.setEmpresaId(empresaId);
        mov.setFilialId(filialId);
        mov.setContaFinanceiraId(contaOrigem.getIdContaFinanceira());
        mov.setTipoMovimentacao(TipoMovimentacaoFinanceira.SAIDA);
        mov.setOrigemTipo(OrigemMovimentacaoFinanceira.CONTA_PAGAR);
        mov.setOrigemId(cp.getIdContaPagar());
        mov.setDescricao(cp.getDescricao() + (novoSaldo.compareTo(BigDecimal.ZERO) > 0 ? " [Pagamento Parcial]" : " [Pagamento Integral]"));
        mov.setDocumentoReferencia("CP-" + cp.getIdContaPagar());
        mov.setDataMovimentacao(dataLiq);
        mov.setDataHoraRegistro(LocalDateTime.now());
        mov.setValorBruto(support.scale2(valorPrincipalPago));
        mov.setValorTaxa(support.scale2(taxaBancaria));
        mov.setValorJurosDesconto(support.scale2(jurosMultaOuDesconto));
        mov.setValorLiquido(support.scale2(valorSaidaCaixa));
        mov.setPlanoContaId(cp.getPlanoContaId());
        mov.setCentroCustoId(cp.getCentroCustoId());
        mov.setIdempotencyKey(idemKey);
        mov.setCriadoPor(privacyGuardService.currentUserLogin(request));
        MovimentacaoFinanceira movSalva = movimentacaoRepository.save(mov);

        contaOrigem.setSaldoAtual(support.scale2(support.nvl(contaOrigem.getSaldoAtual()).subtract(valorSaidaCaixa)));
        contaOrigem.setAtualizadoEm(LocalDateTime.now());
        contaFinanceiraRepository.save(contaOrigem);

        support.registrarAuditoria(
                "CONTA_PAGAR_BAIXADA",
                "ContaPagar",
                cp.getIdContaPagar(),
                "valorPago=" + valorPrincipalPago + ";saidaCaixa=" + valorSaidaCaixa + ";saldoRestante=" + novoSaldo,
                "Pagamento de obrigacao no fluxo de caixa.",
                empresaId,
                filialId,
                request);

        return support.toMovimentacaoResponse(movSalva, Map.of(contaOrigem.getIdContaFinanceira(), contaOrigem), Map.of(), Map.of());
    }

    public List<MovimentacaoFinanceiraResponseDTO> transferirEntreContas(
            TransferenciaInternaRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        if (Objects.equals(body.contaOrigemId(), body.contaDestinoId())) {
            throw new IllegalArgumentException("A conta de destino deve ser diferente da conta de origem.");
        }
        String idemKey = support.trimToNull(body.idempotencyKey());
        if (idemKey != null) {
            Optional<MovimentacaoFinanceira> prev = movimentacaoRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(idemKey, empresaId, filialId);
            if (prev.isPresent()) {
                MovimentacaoFinanceira m1 = prev.get();
                boolean mesmaTransf = m1.getOrigemTipo() == OrigemMovimentacaoFinanceira.TRANSFERENCIA_INTERNA
                        && Objects.equals(m1.getContaFinanceiraId(), body.contaOrigemId())
                        && support.scale2(m1.getValorBruto()).compareTo(support.scale2(body.valor())) == 0;
                if (!mesmaTransf) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada em outra operacao financeira.");
                }
                MovimentacaoFinanceira m2 = m1.getTransferenciaParId() == null
                        ? null
                        : movimentacaoRepository.findByIdMovimentacaoFinanceiraAndEmpresaIdAndFilialId(
                                m1.getTransferenciaParId(), empresaId, filialId).orElse(null);
                List<MovimentacaoFinanceiraResponseDTO> res = new ArrayList<>();
                res.add(support.toMovimentacaoResponse(m1, Map.of(), Map.of(), Map.of()));
                if (m2 != null) {
                    res.add(support.toMovimentacaoResponse(m2, Map.of(), Map.of(), Map.of()));
                }
                return res;
            }
        }

        ContaFinanceira origem = contaFinanceiraRepository
                .findByIdContaFinanceiraAndEmpresaIdAndFilialId(body.contaOrigemId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conta financeira de origem nao encontrada."));
        ContaFinanceira destino = contaFinanceiraRepository
                .findByIdContaFinanceiraAndEmpresaIdAndFilialId(body.contaDestinoId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conta financeira de destino nao encontrada."));

        if (!origem.isAtivo() || !destino.isAtivo()) {
            throw new IllegalArgumentException("Ambas as contas da transferencia devem estar ativas.");
        }

        BigDecimal valor = support.scale2(support.positive(body.valor(), "Valor da transferencia deve ser maior que zero."));
        LocalDate dataTransf = body.dataTransferencia() != null ? body.dataTransferencia() : LocalDate.now();
        String descBase = body.descricao() != null && !body.descricao().isBlank()
                ? body.descricao().trim()
                : "Transferencia entre contas proprias (" + origem.getCodigo() + " -> " + destino.getCodigo() + ")";
        String docRef = support.trimToNull(body.documentoReferencia());
        String usuario = privacyGuardService.currentUserLogin(request);

        MovimentacaoFinanceira saida = new MovimentacaoFinanceira();
        saida.setEmpresaId(empresaId);
        saida.setFilialId(filialId);
        saida.setContaFinanceiraId(origem.getIdContaFinanceira());
        saida.setTipoMovimentacao(TipoMovimentacaoFinanceira.TRANSFERENCIA_SAIDA);
        saida.setOrigemTipo(OrigemMovimentacaoFinanceira.TRANSFERENCIA_INTERNA);
        saida.setDescricao(descBase);
        saida.setDocumentoReferencia(docRef);
        saida.setDataMovimentacao(dataTransf);
        saida.setDataHoraRegistro(LocalDateTime.now());
        saida.setValorBruto(valor);
        saida.setValorTaxa(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        saida.setValorJurosDesconto(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        saida.setValorLiquido(valor);
        saida.setIdempotencyKey(idemKey);
        saida.setCriadoPor(usuario);
        saida = movimentacaoRepository.save(saida);

        MovimentacaoFinanceira entrada = new MovimentacaoFinanceira();
        entrada.setEmpresaId(empresaId);
        entrada.setFilialId(filialId);
        entrada.setContaFinanceiraId(destino.getIdContaFinanceira());
        entrada.setTipoMovimentacao(TipoMovimentacaoFinanceira.TRANSFERENCIA_ENTRADA);
        entrada.setOrigemTipo(OrigemMovimentacaoFinanceira.TRANSFERENCIA_INTERNA);
        entrada.setDescricao(descBase);
        entrada.setDocumentoReferencia(docRef);
        entrada.setDataMovimentacao(dataTransf);
        entrada.setDataHoraRegistro(LocalDateTime.now());
        entrada.setValorBruto(valor);
        entrada.setValorTaxa(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        entrada.setValorJurosDesconto(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        entrada.setValorLiquido(valor);
        entrada.setTransferenciaParId(saida.getIdMovimentacaoFinanceira());
        entrada.setCriadoPor(usuario);
        entrada = movimentacaoRepository.save(entrada);

        saida.setTransferenciaParId(entrada.getIdMovimentacaoFinanceira());
        saida = movimentacaoRepository.save(saida);

        origem.setSaldoAtual(support.scale2(support.nvl(origem.getSaldoAtual()).subtract(valor)));
        origem.setAtualizadoEm(LocalDateTime.now());
        destino.setSaldoAtual(support.scale2(support.nvl(destino.getSaldoAtual()).add(valor)));
        destino.setAtualizadoEm(LocalDateTime.now());
        contaFinanceiraRepository.save(origem);
        contaFinanceiraRepository.save(destino);

        support.registrarAuditoria(
                "TRANSFERENCIA_INTERNA_REALIZADA",
                "MovimentacaoFinanceira",
                saida.getIdMovimentacaoFinanceira(),
                "origem=" + origem.getCodigo() + ";destino=" + destino.getCodigo() + ";valor=" + valor,
                "Transferencia interna entre contas proprias (neutra no fluxo consolidado).",
                empresaId,
                filialId,
                request);

        Map<Long, ContaFinanceira> mapaContas = Map.of(
                origem.getIdContaFinanceira(), origem,
                destino.getIdContaFinanceira(), destino);
        return List.of(
                support.toMovimentacaoResponse(saida, mapaContas, Map.of(), Map.of()),
                support.toMovimentacaoResponse(entrada, mapaContas, Map.of(), Map.of()));
    }

    public MovimentacaoFinanceiraResponseDTO estornarMovimentacao(
            Long idMovimentacao,
            EstornoMovimentacaoRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        String motivo = support.normalizeRequired(body.motivo(), "Motivo do estorno e obrigatorio.");
        MovimentacaoFinanceira original = movimentacaoRepository
                .findByIdMovimentacaoFinanceiraAndEmpresaIdAndFilialId(idMovimentacao, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Movimentacao financeira nao encontrada no tenant."));

        if (original.isEstornado() || original.getTipoMovimentacao() == TipoMovimentacaoFinanceira.ESTORNO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta movimentacao ja foi estornada ou e um registro de estorno.");
        }

        LocalDate dataEstorno = body.dataEstorno() != null ? body.dataEstorno() : LocalDate.now();
        String usuario = privacyGuardService.currentUserLogin(request);
        ContaFinanceira conta = contaFinanceiraRepository
                .findByIdContaFinanceiraAndEmpresaIdAndFilialId(original.getContaFinanceiraId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conta financeira da movimentacao nao encontrada."));

        BigDecimal valorLiq = support.nvl(original.getValorLiquido());
        boolean eraEntrada = original.getTipoMovimentacao() == TipoMovimentacaoFinanceira.ENTRADA
                || original.getTipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_ENTRADA;

        if (eraEntrada) {
            conta.setSaldoAtual(support.scale2(support.nvl(conta.getSaldoAtual()).subtract(valorLiq)));
        } else {
            conta.setSaldoAtual(support.scale2(support.nvl(conta.getSaldoAtual()).add(valorLiq)));
        }
        conta.setAtualizadoEm(LocalDateTime.now());
        contaFinanceiraRepository.save(conta);

        if (original.getOrigemId() != null) {
            if (original.getOrigemTipo() == OrigemMovimentacaoFinanceira.CONTA_RECEBER
                    || original.getOrigemTipo() == OrigemMovimentacaoFinanceira.LIQUIDACAO_CARTAO
                    || original.getOrigemTipo() == OrigemMovimentacaoFinanceira.ANTECIPACAO_RECEBIVEL) {
                String tagMovimento = FluxoCaixaSupport.TAG_TAXA_DEDUZIDA_ORIGEM + original.getOrigemId()
                        + ":MOV-" + original.getIdMovimentacaoFinanceira() + "]";
                String tagLegada = FluxoCaixaSupport.TAG_TAXA_DEDUZIDA_ORIGEM + original.getOrigemId() + "]";
                for (Despesa d : despesaRepository.findByEmpresaIdAndFilialIdOrderByDataVencimentoDesc(empresaId, filialId)) {
                    if (d.getStatus() != 0 && d.getDescricao() != null
                            && (d.getDescricao().startsWith(tagMovimento) || d.getDescricao().startsWith(tagLegada))) {
                        d.setStatus(0);
                        despesaRepository.save(d);
                    }
                }
                contaReceberRepository.findByIdContaReceberAndEmpresaIdAndFilialId(original.getOrigemId(), empresaId, filialId)
                        .ifPresent(cr -> {
                            BigDecimal estornadoBruto = support.nvl(original.getValorBruto());
                            BigDecimal novoPago = support.nvl(cr.getValorPago()).subtract(estornadoBruto).max(BigDecimal.ZERO);
                            if (original.getOrigemTipo() == OrigemMovimentacaoFinanceira.ANTECIPACAO_RECEBIVEL) {
                                BigDecimal taxaEstornada = support.nvl(original.getValorTaxa());
                                BigDecimal taxaOpOriginal = cr.getTaxaPercentual() != null && cr.getTaxaPercentual().compareTo(BigDecimal.ZERO) > 0
                                        ? support.nvl(cr.getValorBruto()).multiply(cr.getTaxaPercentual()).divide(FluxoCaixaSupport.CEM, 2, RoundingMode.HALF_UP)
                                        : BigDecimal.ZERO;
                                BigDecimal antRevertida = taxaEstornada.subtract(taxaOpOriginal).max(BigDecimal.ZERO);
                                cr.setTaxaAntecipacao(support.scale2(support.nvl(cr.getTaxaAntecipacao()).subtract(antRevertida).max(BigDecimal.ZERO)));
                                cr.setValorTaxa(support.scale2(taxaOpOriginal));
                                if (novoPago.compareTo(BigDecimal.ZERO) == 0) {
                                    cr.setAntecipado(false);
                                }
                            }
                            BigDecimal liquidoBase = support.nvl(cr.getValorLiquido()).compareTo(BigDecimal.ZERO) > 0
                                    ? cr.getValorLiquido()
                                    : support.nvl(cr.getValorBruto()).subtract(support.nvl(cr.getDesconto())).subtract(support.nvl(cr.getValorTaxa()));
                            BigDecimal novoSaldo = liquidoBase.subtract(novoPago).max(BigDecimal.ZERO);
                            cr.setValorPago(support.scale2(novoPago));
                            cr.setSaldo(support.scale2(novoSaldo));
                            cr.setStatus(novoPago.compareTo(BigDecimal.ZERO) > 0 ? FinanceiroStatus.PARCIAL : FinanceiroStatus.ABERTO);
                            if (novoPago.compareTo(BigDecimal.ZERO) == 0) {
                                cr.setPagoEm(null);
                            }
                            contaReceberRepository.save(cr);
                        });
            } else if (original.getOrigemTipo() == OrigemMovimentacaoFinanceira.CONTA_PAGAR) {
                contaPagarRepository.findByIdContaPagarAndEmpresaIdAndFilialId(original.getOrigemId(), empresaId, filialId)
                        .ifPresent(cp -> {
                            BigDecimal estornadoPrincipal = support.nvl(original.getValorBruto());
                            BigDecimal novoPago = support.nvl(cp.getValorPago()).subtract(estornadoPrincipal).max(BigDecimal.ZERO);
                            BigDecimal novoSaldo = support.nvl(cp.getValor()).subtract(novoPago).max(BigDecimal.ZERO);
                            cp.setValorPago(support.scale2(novoPago));
                            cp.setSaldo(support.scale2(novoSaldo));
                            cp.setStatus(novoPago.compareTo(BigDecimal.ZERO) > 0 ? FinanceiroStatus.PARCIAL : FinanceiroStatus.ABERTO);
                            if (novoPago.compareTo(BigDecimal.ZERO) == 0) {
                                cp.setPagoEm(null);
                            }
                            contaPagarRepository.save(cp);
                        });
            }
        }

        if (original.getTransferenciaParId() != null) {
            movimentacaoRepository.findByIdMovimentacaoFinanceiraAndEmpresaIdAndFilialId(
                            original.getTransferenciaParId(), empresaId, filialId)
                    .ifPresent(par -> {
                        if (!par.isEstornado()) {
                            par.setEstornado(true);
                            movimentacaoRepository.save(par);
                            contaFinanceiraRepository.findByIdContaFinanceiraAndEmpresaIdAndFilialId(
                                            par.getContaFinanceiraId(), empresaId, filialId)
                                    .ifPresent(contaPar -> {
                                        if (par.getTipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_ENTRADA) {
                                            contaPar.setSaldoAtual(support.scale2(support.nvl(contaPar.getSaldoAtual()).subtract(support.nvl(par.getValorLiquido()))));
                                        } else {
                                            contaPar.setSaldoAtual(support.scale2(support.nvl(contaPar.getSaldoAtual()).add(support.nvl(par.getValorLiquido()))));
                                        }
                                        contaPar.setAtualizadoEm(LocalDateTime.now());
                                        contaFinanceiraRepository.save(contaPar);

                                        MovimentacaoFinanceira estornoPar = new MovimentacaoFinanceira();
                                        estornoPar.setEmpresaId(empresaId);
                                        estornoPar.setFilialId(filialId);
                                        estornoPar.setContaFinanceiraId(contaPar.getIdContaFinanceira());
                                        estornoPar.setTipoMovimentacao(TipoMovimentacaoFinanceira.ESTORNO);
                                        estornoPar.setOrigemTipo(OrigemMovimentacaoFinanceira.ESTORNO_MOVIMENTACAO);
                                        estornoPar.setOrigemId(par.getIdMovimentacaoFinanceira());
                                        estornoPar.setDescricao("ESTORNO PAR (#" + par.getIdMovimentacaoFinanceira() + "): " + motivo);
                                        estornoPar.setDocumentoReferencia(par.getDocumentoReferencia());
                                        estornoPar.setDataMovimentacao(dataEstorno);
                                        estornoPar.setDataHoraRegistro(LocalDateTime.now());
                                        estornoPar.setValorBruto(par.getValorBruto());
                                        estornoPar.setValorTaxa(par.getValorTaxa());
                                        estornoPar.setValorJurosDesconto(par.getValorJurosDesconto());
                                        estornoPar.setValorLiquido(support.nvl(par.getValorLiquido()).negate());
                                        estornoPar.setMovimentacaoEstornadaId(par.getIdMovimentacaoFinanceira());
                                        estornoPar.setCriadoPor(usuario);
                                        movimentacaoRepository.save(estornoPar);
                                    });
                        }
                    });
        }

        original.setEstornado(true);
        movimentacaoRepository.save(original);

        MovimentacaoFinanceira estorno = new MovimentacaoFinanceira();
        estorno.setEmpresaId(empresaId);
        estorno.setFilialId(filialId);
        estorno.setContaFinanceiraId(conta.getIdContaFinanceira());
        estorno.setTipoMovimentacao(TipoMovimentacaoFinanceira.ESTORNO);
        estorno.setOrigemTipo(OrigemMovimentacaoFinanceira.ESTORNO_MOVIMENTACAO);
        estorno.setOrigemId(original.getIdMovimentacaoFinanceira());
        estorno.setDescricao("ESTORNO (#" + original.getIdMovimentacaoFinanceira() + "): " + motivo);
        estorno.setDocumentoReferencia(original.getDocumentoReferencia());
        estorno.setDataMovimentacao(dataEstorno);
        estorno.setDataHoraRegistro(LocalDateTime.now());
        estorno.setValorBruto(original.getValorBruto());
        estorno.setValorTaxa(original.getValorTaxa());
        estorno.setValorJurosDesconto(original.getValorJurosDesconto());
        estorno.setValorLiquido(valorLiq.negate());
        estorno.setPlanoContaId(original.getPlanoContaId());
        estorno.setCentroCustoId(original.getCentroCustoId());
        estorno.setMovimentacaoEstornadaId(original.getIdMovimentacaoFinanceira());
        estorno.setCriadoPor(usuario);
        MovimentacaoFinanceira salvo = movimentacaoRepository.save(estorno);

        support.registrarAuditoria(
                "MOVIMENTACAO_FINANCEIRA_ESTORNADA",
                "MovimentacaoFinanceira",
                original.getIdMovimentacaoFinanceira(),
                "estornoId=" + salvo.getIdMovimentacaoFinanceira() + ";valor=" + valorLiq + ";motivo=" + motivo,
                "Estorno de movimentacao financeira com preservacao da trilha de auditoria.",
                empresaId,
                filialId,
                request);

        return support.toMovimentacaoResponse(salvo, Map.of(conta.getIdContaFinanceira(), conta), Map.of(), Map.of());
    }

    private void registrarDespesaFinanceiraAutomatica(
            Long empresaId,
            Long filialId,
            LocalDate dataCompetencia,
            BigDecimal valorTaxa,
            String descricao,
            Long centroCustoId) {
        PlanoContasGerencial conta901 = planoContasRepository
                .findByCodigoAndEmpresaIdAndFilialId("9.01", empresaId, filialId)
                .orElseGet(() -> {
                    PlanoContasGerencial pc = new PlanoContasGerencial();
                    pc.setEmpresaId(empresaId);
                    pc.setFilialId(filialId);
                    pc.setCodigo("9.01");
                    pc.setNome("Despesas Financeiras e Tarifas");
                    pc.setDescricao("Juros, tarifas bancarias, taxas de cartao e descontos financeiros");
                    pc.setTipoConta(TipoContaGerencial.DESPESA);
                    pc.setNatureza(NaturezaContaGerencial.DEBITO);
                    pc.setClassificacaoCusto(ClassificacaoCusto.VARIAVEL);
                    pc.setGrupoDre(GrupoDreGerencial.DESPESA_FINANCEIRA);
                    pc.setOrdemExibicao(210);
                    pc.setAceitaLancamento(true);
                    pc.setAtivo(true);
                    pc.setCriadoEm(LocalDateTime.now());
                    return planoContasRepository.save(pc);
                });
        TipoDespesa tipoFinanceiro = tipoDespesaRepository
                .findByNomeIgnoreCaseAndEmpresaIdAndFilialId("Taxas e Tarifas Financeiras", empresaId, filialId)
                .orElseGet(() -> {
                    TipoDespesa td = new TipoDespesa();
                    td.setNome("Taxas e Tarifas Financeiras");
                    td.setStatus(1);
                    td.setEmpresaId(empresaId);
                    td.setFilialId(filialId);
                    return tipoDespesaRepository.save(td);
                });
        Despesa d = new Despesa();
        d.setEmpresaId(empresaId);
        d.setFilialId(filialId);
        d.setDescricao(descricao);
        d.setValor(support.scale2(valorTaxa));
        d.setDataCompetencia(dataCompetencia);
        d.setDataEmissao(dataCompetencia);
        d.setDataVencimento(dataCompetencia);
        d.setDataPagamento(dataCompetencia);
        d.setStatus(1);
        d.setTipoDespesa(tipoFinanceiro);
        d.setPlanoContaId(conta901.getIdPlanoConta());
        d.setCentroCustoId(centroCustoId);
        despesaRepository.save(d);
    }
}
