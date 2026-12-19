package Service;

import Model.*;
import Repository.*;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NotaFiscalService {
    private final NotaFiscalEntradaRepository nfRepository;
    private final ProdutoRepository produtoRepository;
    private final FornecedorRepository fornecedorRepository;
    private final EstoqueMovimentacaoService estoqueMovimentacaoService;
    private final AuditTrailService auditTrailService;
    private final PrivacyGuardService privacyGuardService;

    @Autowired
    public NotaFiscalService(
            NotaFiscalEntradaRepository nfRepository,
            ProdutoRepository produtoRepository,
            FornecedorRepository fornecedorRepository,
            EstoqueMovimentacaoService estoqueMovimentacaoService,
            AuditTrailService auditTrailService,
            ObjectProvider<PrivacyGuardService> privacyGuardProvider) {
        this.nfRepository = nfRepository;
        this.produtoRepository = produtoRepository;
        this.fornecedorRepository = fornecedorRepository;
        this.estoqueMovimentacaoService = estoqueMovimentacaoService;
        this.auditTrailService = auditTrailService;
        this.privacyGuardService = privacyGuardProvider == null ? null : privacyGuardProvider.getIfAvailable();
    }

    @Transactional
    public NotaFiscalEntrada darEntrada(NotaFiscalEntrada nf, Long empresaId, Long filialId, HttpServletRequest request) {
        return darEntrada(nf, empresaId, filialId, request, null);
    }

    @Transactional
    public NotaFiscalEntrada darEntrada(NotaFiscalEntrada nf, Long empresaId, Long filialId,
            HttpServletRequest request, String idempotencyKey) {
        nf.setEmpresaId(empresaId);
        nf.setFilialId(filialId);
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        String payloadHash = payloadHash(nf);
        if (normalizedKey != null) {
            var previous = nfRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    normalizedKey, empresaId, filialId);
            if (previous.isPresent()) {
                if (!payloadHash.equals(previous.get().getIdempotencyPayloadHash())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada com outro payload.");
                }
                return previous.get();
            }
            nf.setIdempotencyKey(normalizedKey);
            nf.setIdempotencyPayloadHash(payloadHash);
        }
        nf.setFornecedor(fornecedorRepository.findByIdFornecedorAndEmpresaIdAndFilialId(
                nf.getFornecedor().getIdFornecedor(), empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Fornecedor nao encontrado no tenant.")));
        LocalDateTime agora = LocalDateTime.now();
        if (nf.getDataEmissao() == null) {
            nf.setDataEmissao(agora);
        }
        nf.setDataEntrada(agora);
        if (nf.getDataCompetencia() == null) {
            nf.setDataCompetencia(nf.getDataEmissao().toLocalDate());
        }
        BigDecimal totalNF = BigDecimal.ZERO;
        for (ItemNotaFiscal item : nf.getItens()) {
            BigDecimal qtdItem = item.getQuantidade() == null ? BigDecimal.ZERO : item.getQuantidade();
            if (qtdItem.signum() <= 0) {
                throw new IllegalArgumentException("Quantidade do item da nota fiscal deve ser maior que zero.");
            }
            item.setQuantidade(qtdItem.setScale(4, RoundingMode.HALF_UP));
            BigDecimal totalEntrada = item.getValorCustoUnitario().multiply(item.getQuantidade());
            totalNF = totalNF.add(totalEntrada);
        }
        nf.setValorTotal(totalNF.setScale(2, RoundingMode.HALF_UP));
        if (nf.getValorProdutos() == null || nf.getValorProdutos().signum() == 0) {
            nf.setValorProdutos(nf.getValorTotal());
        }
        for (ItemNotaFiscal item : nf.getItens()) {
            item.setNotaFiscal(nf);
        }
        NotaFiscalEntrada salva = nfRepository.save(nf);
        Long usuarioId = privacyGuardService != null ? privacyGuardService.currentUserId(request) : null;

        List<ItemNotaFiscal> itensOrdenados = salva.getItens().stream()
                .sorted(java.util.Comparator.comparing(i -> i.getProduto().getIdProduto()))
                .toList();
        for (ItemNotaFiscal item : itensOrdenados) {
            Produto produto = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(
                    item.getProduto().getIdProduto(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Produto nao encontrado no tenant."));
            BigDecimal qtdAtual = produto.getQuantidadeEstoque() == null
                    ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                    : produto.getQuantidadeEstoque().setScale(4, RoundingMode.HALF_UP);
            BigDecimal qtdNova = item.getQuantidade().setScale(4, RoundingMode.HALF_UP);
            BigDecimal saldoPosterior = qtdAtual.add(qtdNova).setScale(4, RoundingMode.HALF_UP);
            BigDecimal custoAnterior = produto.getCusto() == null ? BigDecimal.ZERO : produto.getCusto();
            BigDecimal totalEntrada = item.getValorCustoUnitario().multiply(qtdNova);
            BigDecimal custoPosterior;
            if (qtdAtual.signum() <= 0) {
                custoPosterior = item.getValorCustoUnitario().setScale(4, RoundingMode.HALF_UP);
            } else {
                BigDecimal totalEstoque = custoAnterior.multiply(qtdAtual);
                custoPosterior = totalEstoque.add(totalEntrada)
                        .divide(saldoPosterior, 4, RoundingMode.HALF_UP);
            }
            produto.setCusto(custoPosterior);
            produto.setQuantidadeEstoque(saldoPosterior);
            produtoRepository.save(produto);
            estoqueMovimentacaoService.registrar(produto, TipoMovimentacaoEstoque.ENTRADA, qtdNova,
                    qtdAtual, saldoPosterior, "NotaFiscalEntrada", salva.getIdNfEntrada(),
                    "Entrada por nota fiscal", usuarioId,
                    item.getValorCustoUnitario(), custoAnterior, custoPosterior,
                    totalEntrada.setScale(2, RoundingMode.HALF_UP));
            item.setProduto(produto);
        }

        auditTrailService.registrarPrivacidade("NOTA_FISCAL_ENTRADA", "NotaFiscalEntrada", salva.getIdNfEntrada(),
                "Estoque", null, "numero=" + salva.getNumero() + ";valor=" + salva.getValorTotal(), request,
                "Entrada de estoque por nota fiscal no tenant ativo.");
        return salva;
    }

    public NotaFiscalEntrada darEntrada(NotaFiscalEntrada nf) {
        return darEntrada(nf, nf.getEmpresaId(), nf.getFilialId(), null);
    }

    private String normalizeIdempotencyKey(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > 128) {
            throw new IllegalArgumentException("Idempotency-Key excede 128 caracteres.");
        }
        return normalized;
    }

    private String payloadHash(NotaFiscalEntrada nf) {
        StringBuilder payload = new StringBuilder()
                .append(nf.getNumero()).append('|').append(nf.getSerie()).append('|')
                .append(nf.getFornecedor() == null ? null : nf.getFornecedor().getIdFornecedor()).append('|')
                .append(nf.getDataEmissao());
        if (nf.getItens() != null) {
            nf.getItens().forEach(item -> payload.append('|')
                    .append(item.getProduto() == null ? null : item.getProduto().getIdProduto())
                    .append(':').append(item.getQuantidade()).append(':').append(item.getValorCustoUnitario()));
        }
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(payload.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel", ex);
        }
    }

    @Transactional(readOnly = true)
    public List<NotaFiscalEntrada> listar(Long empresaId, Long filialId) {
        List<NotaFiscalEntrada> notas = nfRepository.findByEmpresaIdAndFilialIdOrderByDataEntradaDesc(empresaId, filialId);
        notas.forEach(this::initialize);
        return notas;
    }

    @Transactional(readOnly = true)
    public java.util.Optional<NotaFiscalEntrada> buscarPorId(Long id, Long empresaId, Long filialId) {
        java.util.Optional<NotaFiscalEntrada> nota = nfRepository.findByIdNfEntradaAndEmpresaIdAndFilialId(id, empresaId, filialId);
        nota.ifPresent(this::initialize);
        return nota;
    }

    private void initialize(NotaFiscalEntrada n) {
        org.hibernate.Hibernate.initialize(n.getFornecedor());
        org.hibernate.Hibernate.initialize(n.getItens());
        if (n.getItens() != null) {
            n.getItens().forEach(i -> org.hibernate.Hibernate.initialize(i.getProduto()));
        }
    }
}
