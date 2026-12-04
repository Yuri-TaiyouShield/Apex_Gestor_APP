package Service;

import DTO.ContaPagarRequestDTO;
import Model.*;
import Repository.*;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FinanceiroOperacionalService {
    private final ContaReceberRepository contaReceberRepository;
    private final ContaPagarRepository contaPagarRepository;
    private final CondicaoPagamentoRepository condicaoPagamentoRepository;
    private final FornecedorRepository fornecedorRepository;
    private final CategoriaRepository categoriaRepository;
    private final FormaPagamentoRepository formaPagamentoRepository;
    private final AuditTrailService auditTrailService;

    @Autowired
    public FinanceiroOperacionalService(
            ContaReceberRepository contaReceberRepository,
            ContaPagarRepository contaPagarRepository,
            CondicaoPagamentoRepository condicaoPagamentoRepository,
            FornecedorRepository fornecedorRepository,
            CategoriaRepository categoriaRepository,
            FormaPagamentoRepository formaPagamentoRepository,
            AuditTrailService auditTrailService) {
        this.contaReceberRepository = contaReceberRepository;
        this.contaPagarRepository = contaPagarRepository;
        this.condicaoPagamentoRepository = condicaoPagamentoRepository;
        this.fornecedorRepository = fornecedorRepository;
        this.categoriaRepository = categoriaRepository;
        this.formaPagamentoRepository = formaPagamentoRepository;
        this.auditTrailService = auditTrailService;
    }

    @Transactional
    public ContaReceber registrarVendaFinalizada(Venda venda, HttpServletRequest request) {
        return registrarVendaFinalizada(venda, null, 1, request);
    }

    @Transactional
    public ContaReceber registrarVendaFinalizada(
            Venda venda, LocalDate dataVencimentoSaldo, Integer parcelasSaldo, HttpServletRequest request) {
        Optional<ContaReceber> existente = contaReceberRepository
                .findFirstByVendaIdAndEmpresaIdAndFilialIdOrderByIdContaReceberAsc(
                        venda.getIdVenda(), venda.getEmpresaId(), venda.getFilialId());
        if (existente.isPresent()) {
            return existente.get();
        }

        List<VendaPagamento> pagamentos = venda.getPagamentos() == null ? List.of() : venda.getPagamentos();
        BigDecimal saldoPendente = nvl(venda.getValorSaldoPendente());
        if (pagamentos.isEmpty() && saldoPendente.signum() <= 0) {
            return criarContaReceberUnica(venda, request);
        }

        LocalDate dataCompetencia = venda.getDataCompetencia() != null ? venda.getDataCompetencia() : LocalDate.now();
        LocalDate dataEmissao = venda.getDataEmissao() != null ? venda.getDataEmissao() : dataCompetencia;
        int prazoCondicao = resolverPrazoCondicao(venda);
        String refVenda = venda.getNumeroVenda() != null ? "Venda " + venda.getNumeroVenda() : "Venda #" + venda.getIdVenda();
        List<ContaReceber> criadas = new ArrayList<>();

        int ordemIndex = 0;
        for (VendaPagamento vp : pagamentos) {
            ordemIndex++;
            BigDecimal valorLinha = nvl(vp.getValorPago()).setScale(2, RoundingMode.HALF_UP);
            if (valorLinha.signum() <= 0) {
                continue;
            }
            FormaPagamento forma = vp.getFormaPagamento();
            String modalidade = resolverModalidadePagamento(forma);
            boolean liquidacaoImediata = isLiquidacaoImediata(forma, modalidade);
            int parcelas = liquidacaoImediata ? 1 : Math.max(1, vp.getNumeroParcelas() == null ? 1 : vp.getNumeroParcelas());
            int prazoBase = resolverPrazoBase(forma, modalidade, prazoCondicao);
            BigDecimal taxaPct = nvl(vp.getTaxaPercentual());
            if (taxaPct.signum() == 0 && forma != null && forma.getTaxaPercentualPadrao() != null) {
                taxaPct = forma.getTaxaPercentualPadrao();
            }
            List<BigDecimal> valoresParcelas = dividirParcelas(valorLinha, parcelas);
            String grupo = "V-" + venda.getIdVenda() + "-P" + ordemIndex;

            for (int i = 0; i < parcelas; i++) {
                BigDecimal valorParcela = valoresParcelas.get(i);
                BigDecimal valorTaxa = taxaPct.signum() > 0
                        ? valorParcela.multiply(taxaPct).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO;
                LocalDate vencimento = calcularVencimento(dataEmissao, vp.getDataVencimento(), modalidade, prazoBase, i + 1);
                LocalDate repasse = calcularRepasse(dataEmissao, vencimento, forma, modalidade, i + 1);

                ContaReceber conta = new ContaReceber();
                conta.setVendaId(venda.getIdVenda());
                conta.setVendaPagamentoId(vp.getIdVendaPagamento());
                conta.setDescricao(parcelas > 1
                        ? refVenda + " (" + (i + 1) + "/" + parcelas + ")"
                        : refVenda + (forma != null ? " - " + forma.getNome() : ""));
                conta.setClienteId(venda.getCliente() == null ? null : venda.getCliente().getIdCliente());
                conta.setFormaPagamentoId(forma == null ? null : forma.getIdFormaPagamento());
                conta.setCondicaoPagamentoId(venda.getCondicaoPagamentoId());
                conta.setCaixaSessaoId(venda.getCaixaSessaoId());
                conta.setEmpresaId(venda.getEmpresaId());
                conta.setFilialId(venda.getFilialId());
                BigDecimal valorLiquidoParcela = valorParcela.subtract(valorTaxa)
                        .max(BigDecimal.ZERO)
                        .setScale(2, RoundingMode.HALF_UP);
                conta.setValorBruto(valorParcela);
                conta.setDesconto(BigDecimal.ZERO);
                conta.setValorLiquido(valorLiquidoParcela);
                conta.setValorPago(liquidacaoImediata ? valorLiquidoParcela : BigDecimal.ZERO);
                conta.setSaldo(liquidacaoImediata ? BigDecimal.ZERO : valorLiquidoParcela);
                conta.setDataEmissao(dataEmissao);
                conta.setDataCompetencia(dataCompetencia);
                conta.setVencimento(vencimento);
                conta.setDataPrevistaRepasse(repasse);
                conta.setStatus(liquidacaoImediata ? FinanceiroStatus.PAGO : FinanceiroStatus.ABERTO);
                conta.setCriadoEm(LocalDateTime.now());
                conta.setPagoEm(liquidacaoImediata ? LocalDateTime.now() : null);
                conta.setNumeroParcela(i + 1);
                conta.setTotalParcelas(parcelas);
                conta.setGrupoParcelamento(grupo);
                conta.setModalidadeRecebivel(toModalidadeRecebivel(modalidade));
                conta.setTaxaPercentual(taxaPct);
                conta.setValorTaxa(valorTaxa);
                criadas.add(contaReceberRepository.save(conta));
            }
        }

        if (saldoPendente.signum() > 0) {
            int nParcelasSaldo = Math.max(1, parcelasSaldo == null ? 1 : parcelasSaldo);
            List<BigDecimal> valoresSaldo = dividirParcelas(saldoPendente.setScale(2, RoundingMode.HALF_UP), nParcelasSaldo);
            LocalDate primeiroVencimento = dataVencimentoSaldo != null
                    ? dataVencimentoSaldo
                    : dataEmissao.plusDays(Math.max(30, prazoCondicao));
            String grupoSaldo = "V-" + venda.getIdVenda() + "-SALDO";
            for (int i = 0; i < nParcelasSaldo; i++) {
                BigDecimal valorParcela = valoresSaldo.get(i);
                LocalDate vencimento = primeiroVencimento.plusDays(30L * i);
                ContaReceber conta = new ContaReceber();
                conta.setVendaId(venda.getIdVenda());
                conta.setDescricao(nParcelasSaldo > 1
                        ? refVenda + " Saldo (" + (i + 1) + "/" + nParcelasSaldo + ")"
                        : refVenda + " - Saldo Pendente");
                conta.setClienteId(venda.getCliente() == null ? null : venda.getCliente().getIdCliente());
                conta.setCondicaoPagamentoId(venda.getCondicaoPagamentoId());
                conta.setCaixaSessaoId(venda.getCaixaSessaoId());
                conta.setEmpresaId(venda.getEmpresaId());
                conta.setFilialId(venda.getFilialId());
                conta.setValorBruto(valorParcela);
                conta.setDesconto(BigDecimal.ZERO);
                conta.setValorLiquido(valorParcela);
                conta.setValorPago(BigDecimal.ZERO);
                conta.setSaldo(valorParcela);
                conta.setDataEmissao(dataEmissao);
                conta.setDataCompetencia(dataCompetencia);
                conta.setVencimento(vencimento);
                conta.setDataPrevistaRepasse(vencimento);
                conta.setStatus(FinanceiroStatus.ABERTO);
                conta.setCriadoEm(LocalDateTime.now());
                conta.setNumeroParcela(i + 1);
                conta.setTotalParcelas(nParcelasSaldo);
                conta.setGrupoParcelamento(grupoSaldo);
                conta.setModalidadeRecebivel(ModalidadeRecebivel.CREDIARIO);
                conta.setTaxaPercentual(BigDecimal.ZERO);
                conta.setValorTaxa(BigDecimal.ZERO);
                criadas.add(contaReceberRepository.save(conta));
            }
        }

        ContaReceber primeira = criadas.isEmpty() ? criarContaReceberUnica(venda, request) : criadas.get(0);
        auditTrailService.registrarPrivacidade("CONTA_RECEBER_CRIADA", "ContaReceber",
                primeira.getIdContaReceber(), "Financeiro", null,
                "venda=" + venda.getIdVenda() + ";titulos=" + criadas.size() + ";total=" + venda.getValorTotal(),
                request, "Lancamentos financeiros gerados a partir dos pagamentos da venda.");
        return primeira;
    }

    private ContaReceber criarContaReceberUnica(Venda venda, HttpServletRequest request) {
        ContaReceber conta = new ContaReceber();
        conta.setVendaId(venda.getIdVenda());
        conta.setDescricao(venda.getNumeroVenda() != null ? "Venda " + venda.getNumeroVenda() : "Venda #" + venda.getIdVenda());
        conta.setClienteId(venda.getCliente() == null ? null : venda.getCliente().getIdCliente());
        conta.setFormaPagamentoId(venda.getFormaPagamentoRealId());
        conta.setCondicaoPagamentoId(venda.getCondicaoPagamentoId());
        conta.setCaixaSessaoId(venda.getCaixaSessaoId());
        conta.setEmpresaId(venda.getEmpresaId());
        conta.setFilialId(venda.getFilialId());
        BigDecimal desconto = nvl(venda.getDesconto());
        conta.setDesconto(desconto);
        conta.setValorLiquido(venda.getValorTotal());
        conta.setValorPago(venda.getValorTotal());
        conta.setSaldo(BigDecimal.ZERO);
        conta.setValorBruto(venda.getValorTotal().add(desconto));
        int prazo = resolverPrazoCondicao(venda);
        LocalDate dataCompetencia = venda.getDataCompetencia() != null ? venda.getDataCompetencia() : LocalDate.now();
        conta.setDataEmissao(venda.getDataEmissao() != null ? venda.getDataEmissao() : dataCompetencia);
        conta.setDataCompetencia(dataCompetencia);
        LocalDate venc = LocalDate.now().plusDays(Math.max(0, prazo));
        conta.setVencimento(venc);
        conta.setDataPrevistaRepasse(venc);
        conta.setStatus(FinanceiroStatus.PAGO);
        conta.setCriadoEm(LocalDateTime.now());
        conta.setPagoEm(LocalDateTime.now());
        ContaReceber salva = contaReceberRepository.save(conta);
        auditTrailService.registrarPrivacidade("CONTA_RECEBER_CRIADA", "ContaReceber",
                salva.getIdContaReceber(), "Financeiro", null,
                "venda=" + venda.getIdVenda() + ";valor=" + salva.getValorLiquido(), request,
                "Rastro financeiro automatico da venda finalizada.");
        return salva;
    }

    public List<ContaReceber> listarReceber(Long empresaId, Long filialId) {
        return contaReceberRepository.findByEmpresaIdAndFilialIdOrderByVencimentoDesc(empresaId, filialId);
    }

    public List<ContaPagar> listarPagar(Long empresaId, Long filialId) {
        return contaPagarRepository.findByEmpresaIdAndFilialIdOrderByVencimentoDesc(empresaId, filialId);
    }

    @Transactional
    public ContaPagar criarContaPagar(ContaPagarRequestDTO body, Long empresaId, Long filialId,
            HttpServletRequest request) {
        if (body.fornecedorId() != null) {
            fornecedorRepository.findByIdFornecedorAndEmpresaIdAndFilialId(body.fornecedorId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Fornecedor nao encontrado no tenant."));
        }
        if (body.categoriaId() != null) {
            categoriaRepository.findVisibleById(body.categoriaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Categoria nao encontrada no tenant."));
        }
        ContaPagar conta = new ContaPagar();
        conta.setFornecedorId(body.fornecedorId());
        conta.setCategoriaId(body.categoriaId());
        conta.setDescricao(body.descricao().trim());
        conta.setValor(body.valor());
        conta.setValorPago(BigDecimal.ZERO);
        conta.setSaldo(body.valor());
        conta.setVencimento(body.vencimento());
        if (body.formaPagamentoPrevistaId() != null) {
            formaPagamentoRepository.findVisibleById(body.formaPagamentoPrevistaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Forma de pagamento prevista nao encontrada no tenant."));
        }
        LocalDate hoje = LocalDate.now();
        conta.setDataEmissao(hoje);
        conta.setDataCompetencia(hoje);
        conta.setFormaPagamentoPrevistaId(body.formaPagamentoPrevistaId());
        conta.setEmpresaId(empresaId);
        conta.setFilialId(filialId);
        conta.setStatus(FinanceiroStatus.ABERTO);
        conta.setCriadoEm(LocalDateTime.now());
        ContaPagar salva = contaPagarRepository.save(conta);
        auditTrailService.registrarPrivacidade("CONTA_PAGAR_CRIADA", "ContaPagar", salva.getIdContaPagar(),
                "Financeiro", null, "valor=" + salva.getValor(), request, "Obrigacao financeira cadastrada.");
        return salva;
    }

    @Transactional
    public void cancelarPorVenda(Venda venda) {
        for (ContaReceber conta : contaReceberRepository
                .findAllByVendaIdAndEmpresaIdAndFilialIdOrderByNumeroParcelaAscIdContaReceberAsc(
                        venda.getIdVenda(), venda.getEmpresaId(), venda.getFilialId())) {
            conta.setStatus(FinanceiroStatus.CANCELADO);
            conta.setValorPago(BigDecimal.ZERO);
            conta.setSaldo(BigDecimal.ZERO);
            contaReceberRepository.save(conta);
        }
    }

    @Transactional
    public void ajustarPorDevolucao(Venda venda, BigDecimal valor, boolean total) {
        ajustarPorDevolucao(venda, valor, total, true);
    }

    @Transactional
    public void ajustarPorDevolucao(Venda venda, BigDecimal valor, boolean total, boolean reembolsoEmDinheiro) {
        List<ContaReceber> contas = contaReceberRepository
                .findAllByVendaIdAndEmpresaIdAndFilialIdOrderByNumeroParcelaAscIdContaReceberAsc(
                        venda.getIdVenda(), venda.getEmpresaId(), venda.getFilialId());
        if (total) {
            for (ContaReceber conta : contas) {
                conta.setStatus(FinanceiroStatus.DEVOLVIDO);
                conta.setValorLiquido(BigDecimal.ZERO);
                if (reembolsoEmDinheiro) {
                    conta.setValorPago(BigDecimal.ZERO);
                }
                conta.setSaldo(BigDecimal.ZERO);
                contaReceberRepository.save(conta);
            }
            return;
        }
        // Alocacao sequencial em devolucao parcial: abate primeiro titulos em aberto e depois pagos, sem duplicar reducao.
        BigDecimal restante = nvl(valor).max(BigDecimal.ZERO);
        List<ContaReceber> ordenadas = new ArrayList<>(contas);
        ordenadas.sort((a, b) -> {
            int prioA = a.getStatus() == FinanceiroStatus.ABERTO ? 0 : 1;
            int prioB = b.getStatus() == FinanceiroStatus.ABERTO ? 0 : 1;
            return Integer.compare(prioA, prioB);
        });
        for (ContaReceber conta : ordenadas) {
            if (restante.signum() <= 0) {
                break;
            }
            BigDecimal base = nvl(conta.getValorLiquido());
            if (base.signum() <= 0) {
                continue;
            }
            BigDecimal abatido = base.min(restante);
            BigDecimal novoLiquido = base.subtract(abatido);
            conta.setValorLiquido(novoLiquido);
            if (reembolsoEmDinheiro) {
                conta.setValorPago(nvl(conta.getValorPago()).min(novoLiquido));
            }
            if (conta.getStatus() == FinanceiroStatus.ABERTO) {
                BigDecimal novoSaldo = novoLiquido.subtract(nvl(conta.getValorPago())).max(BigDecimal.ZERO);
                conta.setSaldo(novoSaldo);
                conta.setStatus(novoSaldo.signum() == 0 ? FinanceiroStatus.DEVOLVIDO : FinanceiroStatus.PARCIAL);
            } else {
                conta.setSaldo(BigDecimal.ZERO);
                conta.setStatus(novoLiquido.signum() == 0 ? FinanceiroStatus.DEVOLVIDO : FinanceiroStatus.PARCIAL);
            }
            contaReceberRepository.save(conta);
            restante = restante.subtract(abatido);
        }
    }

    private int resolverPrazoCondicao(Venda venda) {
        return venda.getCondicaoPagamentoId() == null ? 0
                : condicaoPagamentoRepository.findByIdCondicaoPagamentoAndEmpresaIdAndFilialId(
                        venda.getCondicaoPagamentoId(), venda.getEmpresaId(), venda.getFilialId())
                        .map(CondicaoPagamento::getPrazoDias).orElse(0);
    }

    private String resolverModalidadePagamento(FormaPagamento forma) {
        if (forma == null) {
            return "DIRETO";
        }
        if (forma.getModalidadePadrao() != null && !forma.getModalidadePadrao().isBlank()) {
            return forma.getModalidadePadrao().trim().toUpperCase(Locale.ROOT);
        }
        String nome = forma.getNome() == null ? "" : forma.getNome().toUpperCase(Locale.ROOT);
        if (nome.contains("DINHEIRO") || forma.getTipoPagamento() == 1) return "DINHEIRO";
        if (nome.contains("PIX") || forma.getTipoPagamento() == 2) return "PIX";
        if (nome.contains("DEBITO") || nome.contains("DÉBITO")) return "CARTAO_DEBITO";
        if (nome.contains("VALE") || forma.getTipoPagamento() == 4) return "CREDITO_VALE";
        if (nome.contains("CREDIARIO") || nome.contains("PRAZO") || nome.contains("BOLETO")) return "CREDIARIO";
        if (nome.contains("CART") || forma.getTipoPagamento() == 3) return "CARTAO_CREDITO";
        return "DIRETO";
    }

    private boolean isLiquidacaoImediata(FormaPagamento forma, String modalidade) {
        if ("CARTAO_CREDITO".equals(modalidade) || "CARTAO_DEBITO".equals(modalidade)
                || "CREDIARIO".equals(modalidade) || "BOLETO".equals(modalidade)) {
            return false;
        }
        return forma == null || forma.isBaixaAutomatica();
    }

    private int resolverPrazoBase(FormaPagamento forma, String modalidade, int prazoCondicao) {
        if (forma != null && forma.getPrazoRepasseDias() > 0) {
            return forma.getPrazoRepasseDias();
        }
        if ("CARTAO_DEBITO".equals(modalidade)) return 1;
        if ("CARTAO_CREDITO".equals(modalidade) || "CREDIARIO".equals(modalidade)) return 30;
        return Math.max(0, prazoCondicao);
    }

    private LocalDate calcularVencimento(LocalDate dataEmissao, LocalDate vencimentoSolicitado,
            String modalidade, int prazoBase, int numeroParcela) {
        if (vencimentoSolicitado != null) {
            return vencimentoSolicitado.plusDays(30L * (numeroParcela - 1));
        }
        if ("CARTAO_CREDITO".equals(modalidade) || "CREDIARIO".equals(modalidade) || "BOLETO".equals(modalidade)) {
            int passo = prazoBase > 0 ? prazoBase : 30;
            return dataEmissao.plusDays((long) passo * numeroParcela);
        }
        return dataEmissao.plusDays(Math.max(0, prazoBase));
    }

    private LocalDate calcularRepasse(LocalDate dataEmissao, LocalDate vencimento, FormaPagamento forma,
            String modalidade, int numeroParcela) {
        if ("CARTAO_DEBITO".equals(modalidade)) {
            int dias = forma != null && forma.getPrazoRepasseDias() > 0 ? forma.getPrazoRepasseDias() : 1;
            return dataEmissao.plusDays(dias);
        }
        if ("CARTAO_CREDITO".equals(modalidade)) {
            int dias = forma != null && forma.getPrazoRepasseDias() > 0 ? forma.getPrazoRepasseDias() : 30;
            return dataEmissao.plusDays((long) dias * numeroParcela);
        }
        return vencimento;
    }

    private ModalidadeRecebivel toModalidadeRecebivel(String modalidade) {
        return switch (modalidade) {
            case "PIX" -> ModalidadeRecebivel.PIX;
            case "CARTAO_DEBITO" -> ModalidadeRecebivel.CARTAO_DEBITO;
            case "CARTAO_CREDITO" -> ModalidadeRecebivel.CARTAO_CREDITO;
            case "BOLETO" -> ModalidadeRecebivel.BOLETO;
            case "CREDIARIO" -> ModalidadeRecebivel.CREDIARIO;
            default -> ModalidadeRecebivel.DIRETO;
        };
    }

    private List<BigDecimal> dividirParcelas(BigDecimal total, int parcelas) {
        List<BigDecimal> result = new ArrayList<>(parcelas);
        if (parcelas <= 1) {
            result.add(total);
            return result;
        }
        BigDecimal divisor = BigDecimal.valueOf(parcelas);
        BigDecimal base = total.divide(divisor, 2, RoundingMode.DOWN);
        BigDecimal acumulado = base.multiply(divisor);
        BigDecimal diferenca = total.subtract(acumulado);
        for (int i = 0; i < parcelas; i++) {
            BigDecimal parcela = i == 0 ? base.add(diferenca) : base;
            result.add(parcela.setScale(2, RoundingMode.HALF_UP));
        }
        return result;
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
