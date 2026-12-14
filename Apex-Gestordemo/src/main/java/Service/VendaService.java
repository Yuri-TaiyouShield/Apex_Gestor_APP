package Service;

import DTO.RecebimentoVendaRequestDTO;
import DTO.VendaDevolucaoRequestDTO;
import DTO.VendaObservacoesRequestDTO;
import Model.*;
import Repository.*;
import com.apexgestor.estoque.UnidadeMedidaConversaoService;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.custodia.CustodiaLogisticaService;
import jakarta.servlet.http.HttpServletRequest;
import com.apexgestor.shared.web.TenantContextMissingException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VendaService {

    private VendaRepository vendaRepository;
    private ProdutoRepository produtoRepository;
    private ClienteRepository clienteRepository;
    private UsuarioRepository usuarioRepository;
    private FormaPagamentoRepository formaPagamentoRepository;
    private CondicaoPagamentoRepository condicaoPagamentoRepository;
    private VendaPagamentoRepository vendaPagamentoRepository;
    private VendaEventoRepository vendaEventoRepository;
    private VendaDevolucaoRepository vendaDevolucaoRepository;
    private EstoqueMovimentacaoService estoqueMovimentacaoService;
    private CaixaService caixaService;
    private FinanceiroOperacionalService financeiroOperacionalService;
    private CreditoClienteService creditoClienteService;
    private AuditTrailService auditTrailService;
    private PrivacyGuardService privacyGuardService;
    private UnidadeMedidaConversaoService unidadeMedidaConversaoService;
    private CustodiaLogisticaService custodiaLogisticaService;
    private EnderecoRepository enderecoRepository;
    private LogisticaParametroFilialRepository logisticaParametroFilialRepository;

    public VendaService() {
    }

    public VendaService(
            VendaRepository vendaRepository,
            ProdutoRepository produtoRepository,
            ClienteRepository clienteRepository,
            UsuarioRepository usuarioRepository,
            FormaPagamentoRepository formaPagamentoRepository,
            CondicaoPagamentoRepository condicaoPagamentoRepository,
            VendaPagamentoRepository vendaPagamentoRepository,
            VendaEventoRepository vendaEventoRepository,
            VendaDevolucaoRepository vendaDevolucaoRepository,
            EstoqueMovimentacaoService estoqueMovimentacaoService,
            CaixaService caixaService,
            FinanceiroOperacionalService financeiroOperacionalService,
            CreditoClienteService creditoClienteService,
            AuditTrailService auditTrailService,
            PrivacyGuardService privacyGuardService,
            ObjectProvider<UnidadeMedidaConversaoService> unidadeMedidaConversaoProvider,
            ObjectProvider<CustodiaLogisticaService> custodiaLogisticaProvider) {
        this(vendaRepository, produtoRepository, clienteRepository, usuarioRepository,
                formaPagamentoRepository, condicaoPagamentoRepository, vendaPagamentoRepository,
                vendaEventoRepository, vendaDevolucaoRepository, estoqueMovimentacaoService,
                caixaService, financeiroOperacionalService, creditoClienteService,
                auditTrailService, privacyGuardService, unidadeMedidaConversaoProvider,
                custodiaLogisticaProvider, null, null);
    }

    @Autowired
    public VendaService(
            VendaRepository vendaRepository,
            ProdutoRepository produtoRepository,
            ClienteRepository clienteRepository,
            UsuarioRepository usuarioRepository,
            FormaPagamentoRepository formaPagamentoRepository,
            CondicaoPagamentoRepository condicaoPagamentoRepository,
            VendaPagamentoRepository vendaPagamentoRepository,
            VendaEventoRepository vendaEventoRepository,
            VendaDevolucaoRepository vendaDevolucaoRepository,
            EstoqueMovimentacaoService estoqueMovimentacaoService,
            CaixaService caixaService,
            FinanceiroOperacionalService financeiroOperacionalService,
            CreditoClienteService creditoClienteService,
            AuditTrailService auditTrailService,
            PrivacyGuardService privacyGuardService,
            ObjectProvider<UnidadeMedidaConversaoService> unidadeMedidaConversaoProvider,
            ObjectProvider<CustodiaLogisticaService> custodiaLogisticaProvider,
            ObjectProvider<EnderecoRepository> enderecoProvider,
            ObjectProvider<LogisticaParametroFilialRepository> logisticaParametroProvider) {
        this.vendaRepository = vendaRepository;
        this.produtoRepository = produtoRepository;
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.formaPagamentoRepository = formaPagamentoRepository;
        this.condicaoPagamentoRepository = condicaoPagamentoRepository;
        this.vendaPagamentoRepository = vendaPagamentoRepository;
        this.vendaEventoRepository = vendaEventoRepository;
        this.vendaDevolucaoRepository = vendaDevolucaoRepository;
        this.estoqueMovimentacaoService = estoqueMovimentacaoService;
        this.caixaService = caixaService;
        this.financeiroOperacionalService = financeiroOperacionalService;
        this.creditoClienteService = creditoClienteService;
        this.auditTrailService = auditTrailService;
        this.privacyGuardService = privacyGuardService;
        this.unidadeMedidaConversaoService = unidadeMedidaConversaoProvider == null ? null : unidadeMedidaConversaoProvider.getIfAvailable();
        this.custodiaLogisticaService = custodiaLogisticaProvider == null ? null : custodiaLogisticaProvider.getIfAvailable();
        this.enderecoRepository = enderecoProvider == null ? null : enderecoProvider.getIfAvailable();
        this.logisticaParametroFilialRepository = logisticaParametroProvider == null ? null : logisticaParametroProvider.getIfAvailable();
    }

    @Transactional(readOnly = true)
    public List<Venda> listarTodos(Long empresaId, Long filialId) {
        List<Venda> vendas = vendaRepository.findByEmpresaIdAndFilialIdOrderByDataVendaDesc(empresaId, filialId);
        vendas.forEach(this::initialize);
        return vendas;
    }

    public List<Venda> listarTodos() {
        return vendaRepository.findAll();
    }

    public Optional<Venda> buscarPorId(Long id) {
        return vendaRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<Venda> buscarPorId(Long id, Long empresaId, Long filialId) {
        Optional<Venda> venda = vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(id, empresaId, filialId);
        venda.ifPresent(this::initialize);
        return venda;
    }

    @Transactional(readOnly = true)
    public List<Venda> filaCaixa(Long empresaId, Long filialId) {
        List<Venda> vendas = vendaRepository.findByEmpresaIdAndFilialIdAndStatusOperacionalOrderByEnviadoCaixaEmAsc(
                empresaId, filialId, VendaStatus.AGUARDANDO_CAIXA);
        vendas.forEach(this::initialize);
        return vendas;
    }

    @Transactional
    public Venda realizarVenda(Venda venda) {
        return realizarVenda(venda, venda.getEmpresaId(), venda.getFilialId(), null);
    }

    @Transactional
    public Venda realizarVenda(Venda venda, Long empresaId, Long filialId) {
        return realizarVenda(venda, empresaId, filialId, null);
    }

    @Transactional
    public Venda realizarVenda(Venda venda, Long empresaId, Long filialId, HttpServletRequest request) {
        return realizarVenda(venda, empresaId, filialId, request, null);
    }

    @Transactional
    public Venda realizarVenda(Venda venda, Long empresaId, Long filialId, HttpServletRequest request,
            String idempotencyKey) {
        if (empresaId == null || filialId == null) {
            throw new IllegalArgumentException("Empresa e filial ativas sao obrigatorias.");
        }
        String normalizedIdempotencyKey = normalizeIdempotencyKey(idempotencyKey);
        String payloadHash = salePayloadHash(venda);
        if (normalizedIdempotencyKey != null) {
            Optional<Venda> previous = vendaRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    normalizedIdempotencyKey, empresaId, filialId);
            if (previous.isPresent()) {
                if (!payloadHash.equals(previous.get().getIdempotencyPayloadHash())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada com outro payload.");
                }
                initialize(previous.get());
                return previous.get();
            }
        }
        if (venda.getItens() == null || venda.getItens().isEmpty()) {
            throw new IllegalArgumentException("Venda sem itens.");
        }
        if (venda.getCliente() == null || venda.getCliente().getIdCliente() == null) {
            throw new IllegalArgumentException("Cliente obrigatorio para venda.");
        }
        if (venda.getUsuario() == null || venda.getUsuario().getIdUsuario() == null) {
            throw new IllegalArgumentException("Vendedor autenticado nao identificado.");
        }

        Cliente cliente = clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(
                venda.getCliente().getIdCliente(), empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Cliente nao encontrado no escopo da empresa/filial."));
        Usuario vendedor = usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(
                venda.getUsuario().getIdUsuario(), empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Vendedor nao encontrado no escopo da empresa/filial."));
        if (venda.getCondicaoPagamentoId() != null) {
            condicaoPagamentoRepository
                    .findByIdCondicaoPagamentoAndEmpresaIdAndFilialId(venda.getCondicaoPagamentoId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Condicao de pagamento nao encontrada."));
        }
        if (venda.getEnderecoEntregaId() != null && enderecoRepository != null) {
            enderecoRepository.findByIdEnderecoAndEmpresaIdAndFilialId(
                            venda.getEnderecoEntregaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Endereco de entrega nao encontrado no escopo da empresa/filial."));
            boolean pertenceAoCliente = cliente.getEnderecos() != null && cliente.getEnderecos().stream()
                    .anyMatch(e -> venda.getEnderecoEntregaId().equals(e.getIdEndereco()));
            if (!pertenceAoCliente) {
                throw new AccessDeniedException("Endereco de entrega nao pertence ao cliente informado.");
            }
        }

        List<ProdutoVenda> itensRecebidos = new ArrayList<>(venda.getItens());
        venda.setItens(new ArrayList<>());
        venda.setPagamentos(new ArrayList<>());
        venda.setCliente(cliente);
        venda.setUsuario(vendedor);
        venda.setEmpresaId(empresaId);
        venda.setFilialId(filialId);
        LocalDateTime agoraVenda = LocalDateTime.now();
        venda.setDataVenda(agoraVenda);
        venda.setDataEmissao(agoraVenda.toLocalDate());
        venda.setDataCompetencia(agoraVenda.toLocalDate());
        venda.setEnviadoCaixaEm(LocalDateTime.now());
        venda.setStatus(1);
        venda.setStatusOperacional(VendaStatus.AGUARDANDO_CAIXA);
        venda.setEstoqueMovimentado(false);
        venda.setIdempotencyKey(normalizedIdempotencyKey);
        venda.setIdempotencyPayloadHash(normalizedIdempotencyKey == null ? null : payloadHash);

        String tipoDescontoVendaSolicitado = venda.getDescontoTipo();
        BigDecimal descontoVendaValorSolicitado = nvl(venda.getDesconto());
        BigDecimal descontoVendaPctSolicitado = venda.getDescontoPercentual();
        BigDecimal valorFreteSolicitado = nvl(venda.getValorFrete()).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        venda.setValorFrete(valorFreteSolicitado);
        venda.setTipoEntrega(trimToNull(venda.getTipoEntrega()));

        // A venda precisa existir para compor as chaves dos itens, mas valor_total e obrigatorio no schema.
        venda.setValorTotal(BigDecimal.ZERO);
        venda.setDesconto(BigDecimal.ZERO);
        Venda salva = vendaRepository.save(venda);

        for (ProdutoVenda recebido : itensRecebidos) {
            if (recebido.getProduto() == null || recebido.getProduto().getIdProduto() == null
                    || recebido.getQuantidade() == null || recebido.getQuantidade().signum() <= 0) {
                throw new IllegalArgumentException("Item de venda invalido.");
            }
        }
        // Ordenacao deterministica por produtoId elimina deadlock AB-BA ao adquirir PESSIMISTIC_WRITE.
        itensRecebidos.sort(Comparator.comparing(item -> item.getProduto().getIdProduto()));

        BigDecimal subtotalBrutoItens = BigDecimal.ZERO;
        BigDecimal subtotalLiquidoItens = BigDecimal.ZERO;
        BigDecimal totalDescontoItens = BigDecimal.ZERO;
        for (ProdutoVenda recebido : itensRecebidos) {
            Produto produto = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(
                    recebido.getProduto().getIdProduto(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Produto nao encontrado no escopo da empresa/filial."));
            ConversaoVendaItem conv = resolverConversaoVenda(empresaId, filialId, produto,
                    recebido.getUnidadeVenda(), recebido.getQuantidade());
            validarProdutoParaVenda(produto, conv.quantidadeEstoque());

            BigDecimal brutoItem = conv.precoUnitario()
                    .multiply(conv.quantidadeVendida())
                    .setScale(2, RoundingMode.HALF_UP);
            DescontoCalculoHelper.ResultadoDesconto descItem = DescontoCalculoHelper.calcular(
                    brutoItem,
                    recebido.getDescontoTipo(),
                    recebido.getDescontoValor(),
                    recebido.getDescontoPercentual());

            ProdutoVenda item = new ProdutoVenda();
            item.setVenda(salva);
            item.setProduto(produto);
            item.setId(new ProdutoVendaId(produto.getIdProduto(), salva.getIdVenda()));
            item.setQuantidade(conv.quantidadeVendida());
            item.setUnidadeVenda(conv.unidadeVenda());
            item.setFatorConversaoVenda(conv.fatorConversao());
            item.setQuantidadeEstoqueBaixada(conv.quantidadeEstoque());
            BigDecimal custoBase = produto.getCusto() != null ? produto.getCusto() : BigDecimal.ZERO;
            BigDecimal custoItem = conv.fatorConversao().compareTo(BigDecimal.ONE) == 0
                    ? custoBase
                    : custoBase.multiply(conv.fatorConversao()).setScale(4, RoundingMode.HALF_UP);
            item.setCustoUnitario(custoItem);
            item.setPrecoUnitario(conv.precoUnitario());
            item.setValorBruto(descItem.valorBruto());
            item.setDescontoTipo(descItem.tipo());
            item.setDescontoPercentual(descItem.descontoPercentual());
            item.setDescontoValor(descItem.descontoValor());
            item.setPrecoTotal(descItem.valorFinal());
            preencherModalidadeItem(item, recebido, conv.quantidadeVendida(), salva.getTipoEntrega());
            salva.getItens().add(item);

            subtotalBrutoItens = subtotalBrutoItens.add(descItem.valorBruto());
            subtotalLiquidoItens = subtotalLiquidoItens.add(descItem.valorFinal());
            totalDescontoItens = totalDescontoItens.add(descItem.descontoValor());
        }

        DescontoCalculoHelper.ResultadoDesconto descVenda = DescontoCalculoHelper.calcular(
                subtotalLiquidoItens,
                tipoDescontoVendaSolicitado,
                descontoVendaValorSolicitado,
                descontoVendaPctSolicitado);

        BigDecimal descontoTotal = totalDescontoItens.add(descVenda.descontoValor()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal percentualTotalEquivalente = subtotalBrutoItens.signum() == 0
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : descontoTotal.multiply(new BigDecimal("100.00"))
                        .divide(subtotalBrutoItens, 4, RoundingMode.HALF_UP);

        salva.setValorBruto(subtotalBrutoItens);
        salva.setDescontoTipo(descVenda.tipo());
        salva.setDesconto(descontoTotal);
        salva.setDescontoPercentual(totalDescontoItens.signum() > 0 ? percentualTotalEquivalente : descVenda.descontoPercentual());
        salva.setValorTotal(descVenda.valorFinal().add(valorFreteSolicitado).setScale(2, RoundingMode.HALF_UP));
        salva = vendaRepository.save(salva);
        salva.setNumeroVenda("V-" + filialId + "-" + String.format(Locale.ROOT, "%08d", salva.getIdVenda()));
        salva = vendaRepository.save(salva);
        if (custodiaLogisticaService != null && deveReservarEstoquePreCaixa(salva)) {
            custodiaLogisticaService.reservarPreCaixaVenda(salva, currentLoginSafe(request));
        }
        registrarEvento(salva, "ENVIADA_CAIXA", null, VendaStatus.AGUARDANDO_CAIXA, null, request);
        auditTrailService.registrarPrivacidadeNaTransacaoAtual("VENDA_ENVIADA_CAIXA", "Venda", salva.getIdVenda(), "Vendas",
                null, resumoVenda(salva), request, "Venda criada pelo vendedor e enviada ao caixa.");
        return salva;
    }

    @Transactional
    public Venda atualizarObservacoes(
            Long id, VendaObservacoesRequestDTO body, Long empresaId, Long filialId, HttpServletRequest request) {
        Venda venda = getScoped(id, empresaId, filialId);
        if (venda.getStatusOperacional() == VendaStatus.CANCELADA) {
            throw new IllegalArgumentException("Nao e possivel alterar observacoes de venda cancelada.");
        }
        String anterior = "obs=" + venda.getObservacao() + ";entrega=" + venda.getObservacaoEntrega()
                + ";fin=" + venda.getObservacaoFinanceira();
        if (body != null) {
            venda.setObservacao(trimToNull(body.observacao()));
            venda.setObservacaoEntrega(trimToNull(body.observacaoEntrega()));
            venda.setObservacaoFinanceira(trimToNull(body.observacaoFinanceira()));
        }
        Venda salva = vendaRepository.save(venda);
        registrarEvento(salva, "OBSERVACOES_ATUALIZADAS", salva.getStatusOperacional(), salva.getStatusOperacional(),
                "Observacoes operacionais atualizadas na venda.", request);
        auditTrailService.registrarPrivacidadeNaTransacaoAtual("VENDA_OBSERVACOES_ATUALIZADAS", "Venda", salva.getIdVenda(), "Vendas",
                anterior, "obs=" + salva.getObservacao() + ";entrega=" + salva.getObservacaoEntrega()
                        + ";fin=" + salva.getObservacaoFinanceira(),
                request, "Atualizacao isolada de observacoes da venda.");
        return salva;
    }

    @Transactional
    public Venda reenviarAoCaixa(Long id, Long empresaId, Long filialId, HttpServletRequest request) {
        Venda venda = getScoped(id, empresaId, filialId);
        if (venda.getStatusOperacional() != VendaStatus.EM_ATENDIMENTO) {
            throw new IllegalArgumentException("Somente venda devolvida para ajuste pode ser reenviada.");
        }
        VendaStatus anterior = venda.getStatusOperacional();
        venda.setStatusOperacional(VendaStatus.AGUARDANDO_CAIXA);
        venda.setEnviadoCaixaEm(LocalDateTime.now());
        venda.setMotivoRecusa(null);
        Venda salva = vendaRepository.save(venda);
        registrarEvento(salva, "REENVIADA_CAIXA", anterior, salva.getStatusOperacional(), null, request);
        return salva;
    }

    @Transactional
    public Venda receberNoCaixa(Long id, RecebimentoVendaRequestDTO body,
            Long empresaId, Long filialId, HttpServletRequest request) {
        return receberNoCaixa(id, body, empresaId, filialId, request, null);
    }

    @Transactional
    public Venda receberNoCaixa(Long id, RecebimentoVendaRequestDTO body,
            Long empresaId, Long filialId, HttpServletRequest request, String idempotencyKey) {
        Venda venda = getScoped(id, empresaId, filialId);
        String normalizedIdempotencyKey = normalizeIdempotencyKey(idempotencyKey);
        String payloadHash = paymentPayloadHash(body);
        if (normalizedIdempotencyKey != null) {
            Optional<Venda> previous = vendaRepository.findByRecebimentoIdempotencyKeyAndEmpresaIdAndFilialId(
                    normalizedIdempotencyKey, empresaId, filialId);
            if (previous.isPresent() && !previous.get().getIdVenda().equals(id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency-Key ja utilizada em outra finalizacao.");
            }
            if (normalizedIdempotencyKey.equals(venda.getRecebimentoIdempotencyKey())) {
                if (!payloadHash.equals(venda.getRecebimentoIdempotencyPayloadHash())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada com outro payload.");
                }
                if (venda.getStatusOperacional() == VendaStatus.FINALIZADA) {
                    return venda;
                }
            }
            venda.setRecebimentoIdempotencyKey(normalizedIdempotencyKey);
            venda.setRecebimentoIdempotencyPayloadHash(payloadHash);
        }
        if (venda.getStatusOperacional() != VendaStatus.AGUARDANDO_CAIXA) {
            throw new IllegalArgumentException("Venda nao esta aguardando caixa.");
        }
        CaixaSessao caixa = caixaService.caixaAberto(request)
                .orElseThrow(() -> new IllegalStateException("Caixa fechado bloqueia recebimento."));
        if ((caixa.getEmpresaId() != null && !Objects.equals(caixa.getEmpresaId(), empresaId))
                || (caixa.getFilialId() != null && !Objects.equals(caixa.getFilialId(), filialId))) {
            throw new AccessDeniedException("Nao e permitido receber venda utilizando caixa de outra empresa/filial.");
        }

        transicionar(venda, VendaStatus.EM_PAGAMENTO, "RECEBIMENTO_INICIADO", null, request);
        venda.setRecebidoCaixaEm(LocalDateTime.now());
        List<RecebimentoVendaRequestDTO.PagamentoDTO> solicitados = pagamentosSolicitados(body);
        boolean permitirSaldoPendente = Boolean.TRUE.equals(body.permitirSaldoPendente());
        if (solicitados.isEmpty() && !permitirSaldoPendente) {
            throw new IllegalArgumentException("Informe ao menos uma forma de pagamento.");
        }

        BigDecimal recebido = solicitados.stream()
                .map(RecebimentoVendaRequestDTO.PagamentoDTO::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalVenda = venda.getValorTotal().setScale(2, RoundingMode.HALF_UP);
        BigDecimal diferenca = recebido.subtract(totalVenda).setScale(2, RoundingMode.HALF_UP);

        BigDecimal troco = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal saldoPendente = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        if (diferenca.signum() < 0) {
            if (!permitirSaldoPendente) {
                throw new IllegalArgumentException(
                        "Valor recebido menor que o total da venda. Faltam R$ " + diferenca.abs() + ".");
            }
            saldoPendente = diferenca.abs();
        } else if (diferenca.signum() > 0) {
            troco = diferenca;
        }

        List<FormaPagamento> formas = new ArrayList<>();
        BigDecimal dinheiroRecebido = BigDecimal.ZERO;
        for (RecebimentoVendaRequestDTO.PagamentoDTO solicitado : solicitados) {
            FormaPagamento forma = formaPagamentoRepository.findVisibleById(
                    solicitado.formaPagamentoId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Forma de pagamento nao encontrada no tenant."));
            formas.add(forma);
            if (isDinheiro(forma)) {
                dinheiroRecebido = dinheiroRecebido.add(solicitado.valor());
            }
            if (isCreditoVale(forma)) {
                if (solicitado.creditoId() == null) {
                    throw new IllegalArgumentException("Pagamento com credito/vale exige o identificador do credito (creditoId).");
                }
                creditoClienteService.usar(solicitado.creditoId(), venda, solicitado.valor(), request);
            }
        }
        if (troco.signum() > 0 && dinheiroRecebido.compareTo(troco) < 0) {
            throw new IllegalArgumentException("Troco so pode ser gerado sobre a parcela em dinheiro.");
        }

        venda.setValorRecebido(recebido);
        venda.setTroco(troco);
        venda.setDiferenca(troco);
        venda.setValorPagoParcial(saldoPendente.signum() > 0 ? recebido : totalVenda);
        venda.setValorSaldoPendente(saldoPendente);
        venda.setFormaPagamentoRealId(
                formas.size() == 1 && saldoPendente.signum() == 0 ? formas.get(0).getIdFormaPagamento() : null);
        venda.setCaixaSessaoId(caixa.getIdCaixaSessao());
        if (venda.getPagamentos() == null) {
            venda.setPagamentos(new ArrayList<>());
        }

        BigDecimal trocoPendente = troco;
        BigDecimal dinheiroLiquido = BigDecimal.ZERO;
        BigDecimal pixTotal = BigDecimal.ZERO;
        BigDecimal cartaoTotal = BigDecimal.ZERO;
        BigDecimal outrosTotal = BigDecimal.ZERO;
        String operadorLogin = privacyGuardService.currentUserLogin(request);
        LocalDateTime registradoEm = LocalDateTime.now();

        for (int i = 0; i < solicitados.size(); i++) {
            RecebimentoVendaRequestDTO.PagamentoDTO solicitado = solicitados.get(i);
            FormaPagamento forma = formas.get(i);
            BigDecimal valorEfetivo = solicitado.valor().setScale(2, RoundingMode.HALF_UP);
            BigDecimal trocoLinha = BigDecimal.ZERO;
            if (trocoPendente.signum() > 0 && isDinheiro(forma)) {
                BigDecimal abatimento = valorEfetivo.min(trocoPendente);
                valorEfetivo = valorEfetivo.subtract(abatimento);
                trocoPendente = trocoPendente.subtract(abatimento);
                trocoLinha = abatimento;
            }
            String modalidade = resolverModalidade(forma);
            int parcelas = solicitado.numeroParcelas() == null ? 1 : solicitado.numeroParcelas();
            if ("DINHEIRO".equals(modalidade) || "PIX".equals(modalidade) || "CREDITO_VALE".equals(modalidade)) {
                parcelas = 1;
            }
            BigDecimal taxaPct = solicitado.taxaPercentual() != null
                    ? solicitado.taxaPercentual()
                    : nvl(forma.getTaxaPercentualPadrao());
            BigDecimal valorTaxa = taxaPct.signum() > 0
                    ? valorEfetivo.multiply(taxaPct).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            BigDecimal valorLiquidoLinha = valorEfetivo.subtract(valorTaxa).setScale(2, RoundingMode.HALF_UP);

            VendaPagamento pagamento = new VendaPagamento();
            pagamento.setVenda(venda);
            pagamento.setFormaPagamento(forma);
            pagamento.setOrdem(i + 1);
            pagamento.setValorPago(valorEfetivo);
            pagamento.setNumeroParcelas(parcelas);
            pagamento.setCreditoId(solicitado.creditoId());
            pagamento.setValorTroco(trocoLinha);
            pagamento.setTaxaPercentual(taxaPct);
            pagamento.setValorTaxa(valorTaxa);
            pagamento.setValorLiquido(valorLiquidoLinha);
            pagamento.setBandeira(trimToNull(solicitado.bandeira()));
            pagamento.setCodigoAutorizacao(trimToNull(solicitado.codigoAutorizacao()));
            pagamento.setNsu(trimToNull(solicitado.nsu()));
            pagamento.setDataVencimento(solicitado.dataVencimento());
            pagamento.setRegistradoPor(operadorLogin);
            pagamento.setRegistradoEm(registradoEm);
            pagamento.setObservacao(trimToNull(solicitado.observacao()));
            pagamento.setStatusPagamento(resolverStatusPagamento(modalidade));
            venda.getPagamentos().add(pagamento);

            switch (modalidade) {
                case "DINHEIRO" -> dinheiroLiquido = dinheiroLiquido.add(valorEfetivo);
                case "PIX" -> pixTotal = pixTotal.add(valorEfetivo);
                case "CARTAO_DEBITO", "CARTAO_CREDITO" -> cartaoTotal = cartaoTotal.add(valorEfetivo);
                default -> outrosTotal = outrosTotal.add(valorEfetivo);
            }
        }

        if (custodiaLogisticaService != null) {
            custodiaLogisticaService.liberarReservaPreCaixaNaLiquidacao(venda, operadorLogin);
        }
        baixarEstoque(venda);
        if (custodiaLogisticaService != null) {
            custodiaLogisticaService.registrarCustodiaPosCaixa(venda, operadorLogin);
        }
        if (pixTotal.signum() == 0 && cartaoTotal.signum() == 0 && outrosTotal.signum() == 0
                && dinheiroLiquido.signum() > 0) {
            caixaService.registrarVenda(dinheiroLiquido, venda.getIdVenda(), request);
        } else if (dinheiroLiquido.add(pixTotal).add(cartaoTotal).add(outrosTotal).signum() > 0) {
            caixaService.registrarVendaPorModalidade(
                    dinheiroLiquido, pixTotal, cartaoTotal, outrosTotal, venda.getIdVenda(), request);
        }

        LocalDateTime finalizadoAgora = LocalDateTime.now();
        venda.setFinalizadoEm(finalizadoAgora);
        if (venda.getDataEmissao() == null) {
            venda.setDataEmissao(finalizadoAgora.toLocalDate());
        }
        venda.setDataCompetencia(finalizadoAgora.toLocalDate());
        venda.setEstoqueMovimentado(true);
        venda = vendaRepository.save(venda);

        if (body.dataVencimentoSaldo() == null && (body.parcelasSaldoPendente() == null || body.parcelasSaldoPendente() <= 1)) {
            financeiroOperacionalService.registrarVendaFinalizada(venda, request);
        } else {
            financeiroOperacionalService.registrarVendaFinalizada(
                    venda, body.dataVencimentoSaldo(), body.parcelasSaldoPendente(), request);
        }

        transicionar(venda, VendaStatus.PAGA, "PAGAMENTO_CONFIRMADO", null, request);
        transicionar(venda, VendaStatus.FINALIZADA, "VENDA_FINALIZADA", null, request);
        Venda finalizada = vendaRepository.save(venda);
        auditTrailService.registrarPrivacidadeNaTransacaoAtual("VENDA_FINALIZADA_CAIXA", "Venda", finalizada.getIdVenda(), "Caixa",
                null, resumoVenda(finalizada), request, "Recebimento, estoque e financeiro confirmados pelo caixa.");
        initialize(finalizada);
        return finalizada;
    }

    @Transactional
    public Venda recusarNoCaixa(Long id, String motivo, Long empresaId, Long filialId, HttpServletRequest request) {
        Venda venda = getScoped(id, empresaId, filialId);
        if (venda.getStatusOperacional() != VendaStatus.AGUARDANDO_CAIXA
                && venda.getStatusOperacional() != VendaStatus.EM_PAGAMENTO) {
            throw new IllegalArgumentException("Venda nao pode ser devolvida para ajuste neste status.");
        }
        VendaStatus anterior = venda.getStatusOperacional();
        venda.setMotivoRecusa(requireMotivo(motivo));
        venda.setStatusOperacional(VendaStatus.EM_ATENDIMENTO);
        Venda salva = vendaRepository.save(venda);
        registrarEvento(salva, "RECUSADA_CAIXA", anterior, VendaStatus.EM_ATENDIMENTO, motivo, request);
        auditTrailService.registrarPrivacidadeNaTransacaoAtual("VENDA_RECUSADA_CAIXA", "Venda", id, "Caixa",
                anterior.name(), VendaStatus.EM_ATENDIMENTO.name(), request, motivo);
        return salva;
    }

    @Transactional
    public Venda cancelarVenda(Long id, Long empresaId, Long filialId, String motivo, HttpServletRequest request) {
        if (empresaId == null || empresaId <= 0 || filialId == null || filialId <= 0) {
            throw new TenantContextMissingException(
                    "Contexto de empresa e filial valido e obrigatorio para cancelar venda.");
        }
        Venda venda = getScoped(id, empresaId, filialId);
        if (venda.getStatusOperacional() == VendaStatus.CANCELADA) {
            throw new IllegalArgumentException("Venda ja cancelada.");
        }
        if (venda.isEstoqueMovimentado()) {
            devolverEstoque(venda, TipoMovimentacaoEstoque.CANCELAMENTO_VENDA, "Cancelamento de venda");
            venda.setEstoqueMovimentado(false);
        }
        if (custodiaLogisticaService != null) {
            custodiaLogisticaService.estornarPorCancelamentoVenda(venda, currentLoginSafe(request));
        }
        BigDecimal excessoTrocoRestante = calcularExcessoPagamentosParaTroco(venda);
        BigDecimal estornoDinheiro = BigDecimal.ZERO;
        if (venda.getPagamentos() != null) {
            for (VendaPagamento vp : venda.getPagamentos()) {
                if (!"CANCELADO".equalsIgnoreCase(vp.getStatusPagamento())) {
                    if (vp.getFormaPagamento() != null && isDinheiro(vp.getFormaPagamento())) {
                        BigDecimal valorPago = nvl(vp.getValorPago());
                        BigDecimal trocoLinha = nvl(vp.getValorTroco()).max(BigDecimal.ZERO);
                        BigDecimal abatimentoTroco = excessoTrocoRestante == null
                                ? trocoLinha
                                : trocoLinha.min(excessoTrocoRestante);
                        if (excessoTrocoRestante != null) {
                            excessoTrocoRestante = excessoTrocoRestante.subtract(abatimentoTroco).max(BigDecimal.ZERO);
                        }
                        estornoDinheiro = estornoDinheiro.add(valorPago.subtract(abatimentoTroco).max(BigDecimal.ZERO));
                    }
                    vp.setStatusPagamento("CANCELADO");
                }
            }
        }
        if (estornoDinheiro.signum() > 0 && venda.getCaixaSessaoId() != null) {
            caixaService.registrarEstornoVenda(
                    venda.getCaixaSessaoId(), estornoDinheiro, venda.getIdVenda(), empresaId, filialId, request);
        }
        creditoClienteService.estornarUsoPorVenda(venda, request);
        financeiroOperacionalService.cancelarPorVenda(venda);
        venda.setMotivoCancelamento(requireMotivo(motivo));
        venda.setStatus(0);
        transicionar(venda, VendaStatus.CANCELADA, "VENDA_CANCELADA", motivo, request);
        return vendaRepository.save(venda);
    }

    @Transactional
    public Venda cancelarVenda(Long id, Long empresaId, Long filialId) {
        return cancelarVenda(id, empresaId, filialId, "Cancelamento administrativo", null);
    }

    @Transactional
    public Venda cancelarVenda(Long id) {
        throw new TenantContextMissingException(
                "Contexto de empresa e filial valido e obrigatorio para cancelar venda.");
    }

    private BigDecimal calcularExcessoPagamentosParaTroco(Venda venda) {
        if (venda.getValorTotal() == null) {
            return null;
        }
        BigDecimal somaPagamentosAtivos = BigDecimal.ZERO;
        if (venda.getPagamentos() != null) {
            for (VendaPagamento vp : venda.getPagamentos()) {
                if (!"CANCELADO".equalsIgnoreCase(vp.getStatusPagamento())) {
                    somaPagamentosAtivos = somaPagamentosAtivos.add(nvl(vp.getValorPago()));
                }
            }
        }
        return somaPagamentosAtivos.subtract(venda.getValorTotal()).max(BigDecimal.ZERO);
    }

    @Transactional
    public VendaDevolucao registrarDevolucao(Long vendaId, VendaDevolucaoRequestDTO body,
            Long empresaId, Long filialId, HttpServletRequest request) {
        return registrarDevolucao(vendaId, body, empresaId, filialId, request, null);
    }

    @Transactional
    public VendaDevolucao registrarDevolucao(Long vendaId, VendaDevolucaoRequestDTO body,
            Long empresaId, Long filialId, HttpServletRequest request, String idempotencyKey) {
        validateDevolucaoBody(body);
        String normalizedIdempotencyKey = normalizeIdempotencyKey(idempotencyKey);
        String payloadHash = devolucaoPayloadHash(vendaId, body);
        Venda venda = getScoped(vendaId, empresaId, filialId);
        if (normalizedIdempotencyKey != null) {
            Optional<VendaDevolucao> previous = vendaDevolucaoRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(normalizedIdempotencyKey, empresaId, filialId);
            if (previous.isPresent()) {
                if (!Objects.equals(vendaId, previous.get().getVendaOriginalId())
                        || !payloadHash.equals(previous.get().getIdempotencyPayloadHash())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada com outro payload.");
                }
                Hibernate.initialize(previous.get().getItens());
                return previous.get();
            }
        }
        if (!List.of(VendaStatus.FINALIZADA, VendaStatus.TROCA_PARCIAL).contains(venda.getStatusOperacional())) {
            throw new IllegalArgumentException("Somente venda finalizada pode ser trocada ou devolvida.");
        }
        TipoDevolucao tipo;
        try {
            tipo = TipoDevolucao.valueOf(body.tipo().trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Tipo deve ser TOTAL, PARCIAL ou TROCA.");
        }
        String motivo = requireMotivo(body.motivo());
        VendaDevolucao devolucao = new VendaDevolucao();
        devolucao.setVendaOriginalId(vendaId);
        devolucao.setEmpresaId(empresaId);
        devolucao.setFilialId(filialId);
        devolucao.setIdempotencyKey(normalizedIdempotencyKey);
        devolucao.setIdempotencyPayloadHash(normalizedIdempotencyKey == null ? null : payloadHash);
        devolucao.setTipo(tipo);
        devolucao.setMotivo(motivo);
        devolucao.setCriadoPor(privacyGuardService.currentUserLogin(request));
        devolucao.setCriadoEm(LocalDateTime.now());
        devolucao.setValorAjuste(BigDecimal.ZERO);

        Set<Long> produtosNaRequisicao = new HashSet<>();
        for (VendaDevolucaoRequestDTO.ItemDTO itemBody : body.itens()) {
            if (!produtosNaRequisicao.add(itemBody.produtoOriginalId())) {
                throw new IllegalArgumentException(
                        "Cada produto original deve aparecer uma unica vez na devolucao.");
            }
        }
        List<VendaDevolucao> devolucoesExistentes = vendaDevolucaoRepository
                .findByVendaOriginalIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(vendaId, empresaId, filialId);

        BigDecimal somaLiquidaItens = venda.getItens().stream()
                .map(i -> nvl(i.getPrecoTotal()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalMercadoriaLiquido = venda.getValorTotal() != null
                ? venda.getValorTotal().subtract(nvl(venda.getValorFrete())).max(BigDecimal.ZERO)
                : null;
        BigDecimal fatorLiquidoVenda = somaLiquidaItens.signum() > 0 && totalMercadoriaLiquido != null
                ? totalMercadoriaLiquido.divide(somaLiquidaItens, 6, RoundingMode.HALF_UP)
                : BigDecimal.ONE;

        // Pre-aquisicao ordenada de locks pessimistas em produto_id evita deadlocks em devolucao/troca concorrente.
        Set<Long> produtoIdsOrdenados = new TreeSet<>();
        for (VendaDevolucaoRequestDTO.ItemDTO itemBody : body.itens()) {
            produtoIdsOrdenados.add(itemBody.produtoOriginalId());
            if (tipo == TipoDevolucao.TROCA && itemBody.produtoNovoId() != null) {
                produtoIdsOrdenados.add(itemBody.produtoNovoId());
            }
        }
        Map<Long, Produto> produtosBloqueados = new LinkedHashMap<>();
        for (Long pid : produtoIdsOrdenados) {
            Produto p = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(pid, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Produto #" + pid + " nao encontrado no escopo da empresa/filial."));
            produtosBloqueados.put(pid, p);
        }

        BigDecimal totalVendido = venda.getItens().stream()
                .map(i -> nvl(i.getQuantidade()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal totalOperado = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        for (VendaDevolucaoRequestDTO.ItemDTO itemBody : body.itens()) {
            ProdutoVenda itemVenda = venda.getItens().stream()
                    .filter(item -> item.getProduto().getIdProduto().equals(itemBody.produtoOriginalId()))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Produto nao pertence a venda original."));
            BigDecimal qtdSolicitada = itemBody.quantidade().setScale(4, RoundingMode.HALF_UP);
            BigDecimal jaDevolvido = devolucoesExistentes
                    .stream().flatMap(d -> d.getItens().stream())
                    .filter(i -> i.getProdutoOriginalId().equals(itemBody.produtoOriginalId()))
                    .map(i -> nvl(i.getQuantidade()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(4, RoundingMode.HALF_UP);
            if (jaDevolvido.add(qtdSolicitada).compareTo(nvl(itemVenda.getQuantidade())) > 0) {
                throw new IllegalArgumentException("Quantidade devolvida supera a quantidade vendida.");
            }
            Produto original = produtosBloqueados.get(itemBody.produtoOriginalId());
            BigDecimal fatorOriginal = itemVenda.getFatorConversaoVenda() != null
                    && itemVenda.getFatorConversaoVenda().signum() > 0
                    ? itemVenda.getFatorConversaoVenda()
                    : BigDecimal.ONE;
            BigDecimal qtdEstoqueDevolvida = qtdSolicitada.multiply(fatorOriginal).setScale(4, RoundingMode.HALF_UP);
            if (unidadeMedidaConversaoService != null) {
                String unidadeRef = itemVenda.getUnidadeVenda() != null
                        ? itemVenda.getUnidadeVenda() : original.getUnidadeMedida();
                unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                        empresaId, filialId, original, unidadeRef, qtdSolicitada);
            }
            movimentarEstoque(original, qtdEstoqueDevolvida, true, vendaId,
                    TipoMovimentacaoEstoque.DEVOLUCAO, "Entrada por troca/devolucao");
            if (tipo == TipoDevolucao.TROCA) {
                if (itemBody.produtoNovoId() == null) {
                    throw new IllegalArgumentException("Produto novo e obrigatorio em troca.");
                }
                Produto novo = produtosBloqueados.get(itemBody.produtoNovoId());
                if (novo == null) {
                    throw new IllegalArgumentException("Produto novo nao encontrado no tenant.");
                }
                if (unidadeMedidaConversaoService != null) {
                    unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                            empresaId, filialId, novo, novo.getUnidadeMedida(), qtdSolicitada);
                }
                validarProdutoParaVenda(novo, qtdSolicitada);
                movimentarEstoque(novo, qtdSolicitada, false, vendaId,
                        TipoMovimentacaoEstoque.TROCA_SAIDA, "Saida por troca de produto");
            }
            BigDecimal precoUnitarioEfetivo = nvl(itemVenda.getQuantidade()).signum() > 0 && itemVenda.getPrecoTotal() != null
                    ? itemVenda.getPrecoTotal()
                            .divide(itemVenda.getQuantidade(), 4, RoundingMode.HALF_UP)
                            .multiply(fatorLiquidoVenda)
                            .setScale(2, RoundingMode.HALF_UP)
                    : itemVenda.getPrecoUnitario();
            VendaDevolucaoItem item = new VendaDevolucaoItem();
            item.setDevolucao(devolucao);
            item.setProdutoOriginalId(itemBody.produtoOriginalId());
            item.setProdutoNovoId(itemBody.produtoNovoId());
            item.setQuantidade(qtdSolicitada);
            item.setValorUnitario(precoUnitarioEfetivo);
            item.setCustoUnitario(itemVenda.getCustoUnitario() != null ? itemVenda.getCustoUnitario() : original.getCusto());
            devolucao.getItens().add(item);
            devolucao.setValorAjuste(devolucao.getValorAjuste().add(
                    precoUnitarioEfetivo.multiply(qtdSolicitada)).setScale(2, RoundingMode.HALF_UP));
            totalOperado = totalOperado.add(qtdSolicitada).setScale(4, RoundingMode.HALF_UP);
        }
        boolean devolucaoIntegral = totalOperado.compareTo(totalVendido) == 0;
        VendaDevolucao salva = vendaDevolucaoRepository.save(devolucao);
        VendaStatus novoStatus = tipo == TipoDevolucao.TROCA
                ? (devolucaoIntegral ? VendaStatus.TROCA_TOTAL : VendaStatus.TROCA_PARCIAL)
                : (devolucaoIntegral ? VendaStatus.DEVOLVIDA : VendaStatus.TROCA_PARCIAL);
        venda.setTipoDevolucao(tipo);
        venda.setMotivoDevolucao(motivo);
        transicionar(venda, novoStatus, tipo == TipoDevolucao.TROCA ? "TROCA_REGISTRADA" : "DEVOLUCAO_REGISTRADA",
                motivo, request);
        if (tipo != TipoDevolucao.TROCA) {
            financeiroOperacionalService.ajustarPorDevolucao(
                    venda, devolucao.getValorAjuste(), devolucaoIntegral, false);
        }
        if (tipo != TipoDevolucao.TROCA) {
            creditoClienteService.gerarPorDevolucao(venda, salva, request);
        }
        auditTrailService.registrarPrivacidadeNaTransacaoAtual("VENDA_" + tipo.name(), "Venda", vendaId, "Vendas",
                null, "devolucao=" + salva.getIdVendaDevolucao() + ";valor=" + salva.getValorAjuste(), request, motivo);
        return salva;
    }

    public List<VendaEvento> eventos(Long vendaId, Long empresaId, Long filialId) {
        return vendaEventoRepository.findByVendaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(vendaId, empresaId, filialId);
    }

    private void baixarEstoque(Venda venda) {
        List<ProdutoVenda> itensOrdenados = new ArrayList<>(venda.getItens());
        itensOrdenados.sort(Comparator.comparing(item -> item.getProduto().getIdProduto()));
        for (ProdutoVenda item : itensOrdenados) {
            Produto produto = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(
                    item.getProduto().getIdProduto(), venda.getEmpresaId(), venda.getFilialId()).orElseThrow();
            BigDecimal qtdEstoque = item.getQuantidadeEstoqueBaixada() != null
                    && item.getQuantidadeEstoqueBaixada().signum() > 0
                    ? item.getQuantidadeEstoqueBaixada()
                    : item.getQuantidade();
            validarProdutoParaVenda(produto, qtdEstoque);
            movimentarEstoque(produto, qtdEstoque, false, venda.getIdVenda(),
                    TipoMovimentacaoEstoque.SAIDA, "Saida automatica na finalizacao pelo caixa");
        }
    }

    private void devolverEstoque(Venda venda, TipoMovimentacaoEstoque tipo, String motivo) {
        List<ProdutoVenda> itensOrdenados = new ArrayList<>(venda.getItens());
        itensOrdenados.sort(Comparator.comparing(item -> item.getProduto().getIdProduto()));
        for (ProdutoVenda item : itensOrdenados) {
            Produto produto = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(
                    item.getProduto().getIdProduto(), venda.getEmpresaId(), venda.getFilialId()).orElseThrow();
            BigDecimal qtdEstoque = item.getQuantidadeEstoqueBaixada() != null
                    && item.getQuantidadeEstoqueBaixada().signum() > 0
                    ? item.getQuantidadeEstoqueBaixada()
                    : item.getQuantidade();
            movimentarEstoque(produto, qtdEstoque, true, venda.getIdVenda(), tipo, motivo);
        }
    }

    private void movimentarEstoque(Produto produto, BigDecimal quantidade, boolean entrada, Long vendaId,
            TipoMovimentacaoEstoque tipo, String motivo) {
        BigDecimal qtdNorm = nvl(quantidade).setScale(4, RoundingMode.HALF_UP);
        BigDecimal anterior = nvl(produto.getQuantidadeEstoque()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal posterior = (entrada ? anterior.add(qtdNorm) : anterior.subtract(qtdNorm))
                .setScale(4, RoundingMode.HALF_UP);
        if (posterior.signum() < 0) {
            throw new IllegalArgumentException("Estoque insuficiente para concluir a operacao.");
        }
        produto.setQuantidadeEstoque(posterior);
        produtoRepository.save(produto);
        estoqueMovimentacaoService.registrar(produto, tipo, qtdNorm, anterior, posterior,
                "Venda", vendaId, motivo);
    }

    private ConversaoVendaItem resolverConversaoVenda(
            Long empresaId, Long filialId, Produto produto, String unidadeSolicitada, BigDecimal quantidade) {
        String unidadeNorm = unidadeSolicitada != null && !unidadeSolicitada.isBlank()
                ? unidadeSolicitada.trim().toUpperCase(Locale.ROOT)
                : (produto.getUnidadeVenda() != null && !produto.getUnidadeVenda().isBlank()
                        ? produto.getUnidadeVenda().trim().toUpperCase(Locale.ROOT)
                        : (produto.getUnidadeMedida() != null ? produto.getUnidadeMedida().trim().toUpperCase(Locale.ROOT) : "UN"));
        if (unidadeMedidaConversaoService != null) {
            var res = unidadeMedidaConversaoService.converterParaEstoqueBase(
                    empresaId, filialId, produto, unidadeNorm, "VENDA", quantidade);
            BigDecimal preco = res.precoVendaEspecifico() != null ? res.precoVendaEspecifico() : produto.getValorVenda();
            return new ConversaoVendaItem(
                    res.quantidadeOrigem(),
                    res.unidadeOrigem(),
                    res.fatorConversao(),
                    res.quantidadeBase(),
                    preco);
        }
        BigDecimal qtdNorm = quantidade.setScale(4, RoundingMode.HALF_UP);
        return new ConversaoVendaItem(
                qtdNorm,
                unidadeNorm,
                BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP),
                qtdNorm,
                produto.getValorVenda());
    }

    private record ConversaoVendaItem(
            BigDecimal quantidadeVendida,
            String unidadeVenda,
            BigDecimal fatorConversao,
            BigDecimal quantidadeEstoque,
            BigDecimal precoUnitario) {
    }

    private void validarProdutoParaVenda(Produto produto, BigDecimal quantidade) {
        if (produto.getStatus() != 1) {
            throw new IllegalArgumentException("Produto inativo nao pode ser vendido.");
        }
        boolean temBarras = produto.getCodigoBarras() != null && !produto.getCodigoBarras().isBlank();
        boolean temInterno = produto.getCodigoInterno() != null && !produto.getCodigoInterno().isBlank();
        if (!temBarras && !temInterno) {
            throw new IllegalArgumentException("Produto vendavel exige codigo de barras ou codigo interno.");
        }
        if (produto.getValorVenda() == null || produto.getValorVenda().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Produto exige valor de venda valido.");
        }
        BigDecimal saldoVendavel = nvl(produto.getQuantidadeEstoque())
                .subtract(nvl(produto.getQuantidadeReservada()))
                .max(BigDecimal.ZERO);
        if (saldoVendavel.compareTo(nvl(quantidade)) < 0) {
            throw new IllegalArgumentException("Estoque insuficiente para o produto " + produto.getDescricao() + ".");
        }
    }

    private void preencherModalidadeItem(
            ProdutoVenda destino, ProdutoVenda origem, BigDecimal qtdVendida, String tipoEntregaVenda) {
        String mod = trimToNull(origem.getModalidadeEntrega());
        BigDecimal im = nvl(origem.getQtdRetiradaImediata()).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        BigDecimal exp = nvl(origem.getQtdRetiradaExpedicao()).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        BigDecimal dom = nvl(origem.getQtdEntregaDomicilio()).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        BigDecimal somaSplit = im.add(exp).add(dom).setScale(4, RoundingMode.HALF_UP);
        if (somaSplit.compareTo(qtdVendida) > 0) {
            throw new IllegalArgumentException(
                    "Soma das quantidades por modalidade (" + somaSplit + ") excede a quantidade vendida (" + qtdVendida + ").");
        }
        if (somaSplit.signum() == 0 && mod != null) {
            String upper = mod.toUpperCase(Locale.ROOT);
            switch (upper) {
                case "RETIRADA_IMEDIATA" -> im = qtdVendida;
                case "RETIRADA_EXPEDICAO" -> exp = qtdVendida;
                case "ENTREGA_DOMICILIO" -> dom = qtdVendida;
                default -> { }
            }
        }
        destino.setModalidadeEntrega(mod != null ? mod.toUpperCase(Locale.ROOT)
                : (tipoEntregaVenda != null ? tipoEntregaVenda.toUpperCase(Locale.ROOT) : null));
        destino.setQtdRetiradaImediata(im);
        destino.setQtdRetiradaExpedicao(exp);
        destino.setQtdEntregaDomicilio(dom);
    }

    private boolean deveReservarEstoquePreCaixa(Venda venda) {
        if (logisticaParametroFilialRepository != null
                && venda.getEmpresaId() != null
                && venda.getFilialId() != null) {
            Optional<LogisticaParametroFilial> parametroOpt = logisticaParametroFilialRepository
                    .findByEmpresaIdAndFilialId(venda.getEmpresaId(), venda.getFilialId());
            if (parametroOpt.isPresent() && !parametroOpt.get().isReservarPreCaixa()) {
                return false;
            }
        }
        if (venda.isReservarEstoque()) {
            return true;
        }
        if (venda.getTipoEntrega() != null && !"RETIRADA_IMEDIATA".equalsIgnoreCase(venda.getTipoEntrega())) {
            return true;
        }
        return venda.getItens() != null && venda.getItens().stream().anyMatch(i ->
                (i.getQtdRetiradaExpedicao() != null && i.getQtdRetiradaExpedicao().signum() > 0)
                        || (i.getQtdEntregaDomicilio() != null && i.getQtdEntregaDomicilio().signum() > 0)
                        || ("RETIRADA_EXPEDICAO".equalsIgnoreCase(i.getModalidadeEntrega())
                                || "ENTREGA_DOMICILIO".equalsIgnoreCase(i.getModalidadeEntrega())));
    }

    private String currentLoginSafe(HttpServletRequest request) {
        return privacyGuardService != null ? privacyGuardService.currentUserLogin(request) : "sistema";
    }

    private Venda getScoped(Long id, Long empresaId, Long filialId) {
        Venda venda = vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Venda nao encontrada no escopo da empresa/filial."));
        initialize(venda);
        if (venda.getStatusOperacional() == null) {
            venda.setStatusOperacional(venda.getStatus() == 0 ? VendaStatus.CANCELADA : VendaStatus.FINALIZADA);
        }
        return venda;
    }

    private void transicionar(Venda venda, VendaStatus novo, String evento, String motivo, HttpServletRequest request) {
        VendaStatus anterior = venda.getStatusOperacional();
        venda.setStatusOperacional(novo);
        vendaRepository.save(venda);
        registrarEvento(venda, evento, anterior, novo, motivo, request);
    }

    private void registrarEvento(Venda venda, String evento, VendaStatus anterior, VendaStatus novo,
            String motivo, HttpServletRequest request) {
        VendaEvento registro = new VendaEvento();
        registro.setVendaId(venda.getIdVenda());
        registro.setEmpresaId(venda.getEmpresaId());
        registro.setFilialId(venda.getFilialId());
        registro.setEvento(evento);
        registro.setStatusAnterior(anterior == null ? null : anterior.name());
        registro.setStatusNovo(novo == null ? null : novo.name());
        registro.setMotivo(motivo);
        registro.setUsuarioLogin(privacyGuardService.currentUserLogin(request));
        registro.setCriadoEm(LocalDateTime.now());
        vendaEventoRepository.save(registro);
    }

    private void initialize(Venda venda) {
        Hibernate.initialize(venda.getCliente());
        Hibernate.initialize(venda.getUsuario());
        Hibernate.initialize(venda.getItens());
        venda.getItens().forEach(item -> Hibernate.initialize(item.getProduto()));
        Hibernate.initialize(venda.getPagamentos());
        venda.getPagamentos().forEach(pagamento -> Hibernate.initialize(pagamento.getFormaPagamento()));
    }

    private String requireMotivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Motivo e obrigatorio.");
        }
        return motivo.trim();
    }

    private BigDecimal nvl(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private List<RecebimentoVendaRequestDTO.PagamentoDTO> pagamentosSolicitados(RecebimentoVendaRequestDTO body) {
        if (body.pagamentos() != null && !body.pagamentos().isEmpty()) {
            return body.pagamentos();
        }
        if (body.formaPagamentoId() == null || body.valorRecebido() == null) {
            return List.of();
        }
        return List.of(new RecebimentoVendaRequestDTO.PagamentoDTO(
                body.formaPagamentoId(), body.valorRecebido(), body.numeroParcelas(), null));
    }

    private String resolverModalidade(FormaPagamento forma) {
        if (forma.getModalidadePadrao() != null && !forma.getModalidadePadrao().isBlank()) {
            return forma.getModalidadePadrao().trim().toUpperCase(Locale.ROOT);
        }
        String nome = normalized(forma.getNome());
        if (nome.contains("dinheiro") || forma.getTipoPagamento() == 1) return "DINHEIRO";
        if (nome.contains("pix") || forma.getTipoPagamento() == 2) return "PIX";
        if (nome.contains("debito")) return "CARTAO_DEBITO";
        if (nome.contains("vale") || forma.getTipoPagamento() == 4) return "CREDITO_VALE";
        if (nome.contains("crediario") || nome.contains("prazo") || nome.contains("boleto")) return "CREDIARIO";
        if (nome.contains("cart") || forma.getTipoPagamento() == 3) return "CARTAO_CREDITO";
        return "DIRETO";
    }

    private String resolverStatusPagamento(String modalidade) {
        return switch (modalidade) {
            case "CARTAO_DEBITO", "CARTAO_CREDITO" -> "AGUARDANDO_LIQUIDACAO";
            case "CREDIARIO", "BOLETO" -> "PENDENTE";
            default -> "RECEBIDO";
        };
    }

    private boolean isDinheiro(FormaPagamento forma) {
        if (forma.getModalidadePadrao() != null && !forma.getModalidadePadrao().isBlank()) {
            return "DINHEIRO".equalsIgnoreCase(forma.getModalidadePadrao());
        }
        return normalized(forma.getNome()).contains("dinheiro");
    }

    private boolean isCreditoVale(FormaPagamento forma) {
        if (forma.getModalidadePadrao() != null && !forma.getModalidadePadrao().isBlank()) {
            return "CREDITO_VALE".equalsIgnoreCase(forma.getModalidadePadrao());
        }
        String nome = normalized(forma.getNome());
        return nome.contains("vale") || (nome.contains("credito") && !nome.contains("cartao"));
    }

    private String normalized(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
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

    private void validateDevolucaoBody(VendaDevolucaoRequestDTO body) {
        if (body == null || body.itens() == null || body.itens().isEmpty()) {
            throw new IllegalArgumentException("A devolucao deve conter ao menos um item.");
        }
        for (VendaDevolucaoRequestDTO.ItemDTO item : body.itens()) {
            if (item == null || item.produtoOriginalId() == null
                    || item.quantidade() == null || item.quantidade().signum() <= 0) {
                throw new IllegalArgumentException(
                        "Cada item da devolucao exige produto original e quantidade positiva.");
            }
        }
    }

    private String salePayloadHash(Venda venda) {
        StringBuilder payload = new StringBuilder()
                .append(venda.getCliente() == null ? null : venda.getCliente().getIdCliente()).append('|')
                .append(venda.getUsuario() == null ? null : venda.getUsuario().getIdUsuario()).append('|')
                .append(venda.getDesconto()).append('|').append(venda.getDescontoTipo()).append('|')
                .append(venda.getDescontoPercentual()).append('|')
                .append(venda.getObservacao()).append('|')
                .append(venda.getObservacaoEntrega()).append('|')
                .append(venda.getObservacaoFinanceira()).append('|')
                .append(venda.getValorFrete()).append('|')
                .append(venda.getTipoEntrega()).append('|')
                .append(venda.getEnderecoEntregaId()).append('|')
                .append(venda.getCaixaSessaoId()).append('|').append(venda.getCondicaoPagamentoId());
        if (venda.getItens() != null) {
            venda.getItens().forEach(item -> payload.append('|')
                    .append(item.getProduto() == null ? null : item.getProduto().getIdProduto())
                    .append(':').append(item.getQuantidade())
                    .append(':').append(item.getDescontoTipo())
                    .append(':').append(item.getDescontoValor())
                    .append(':').append(item.getDescontoPercentual()));
        }
        if (venda.getPagamentos() != null) {
            venda.getPagamentos().forEach(item -> payload.append('|')
                    .append(item.getFormaPagamento() == null ? null : item.getFormaPagamento().getIdFormaPagamento())
                    .append(':').append(item.getValorPago()).append(':').append(item.getNumeroParcelas()));
        }
        return sha256(payload.toString());
    }

    private String paymentPayloadHash(RecebimentoVendaRequestDTO body) {
        StringBuilder payload = new StringBuilder()
                .append(Boolean.TRUE.equals(body.permitirSaldoPendente())).append('|')
                .append(body.dataVencimentoSaldo()).append('|')
                .append(body.parcelasSaldoPendente()).append('|');
        pagamentosSolicitados(body).forEach(item -> payload.append(item.formaPagamentoId()).append(':')
                .append(item.valor()).append(':').append(item.numeroParcelas()).append(':')
                .append(item.creditoId()).append(':').append(item.nsu()).append('|'));
        return sha256(payload.toString());
    }

    private String devolucaoPayloadHash(Long vendaId, VendaDevolucaoRequestDTO body) {
        StringBuilder payload = new StringBuilder()
                .append(vendaId).append('|')
                .append(body.tipo() == null ? null : body.tipo().trim().toUpperCase(Locale.ROOT)).append('|')
                .append(body.motivo() == null ? null : body.motivo().trim());
        if (body.itens() != null) {
            body.itens().forEach(item -> payload.append('|')
                    .append(item.produtoOriginalId()).append(':')
                    .append(item.produtoNovoId()).append(':')
                    .append(item.quantidade()));
        }
        return sha256(payload.toString());
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel", ex);
        }
    }

    private String resumoVenda(Venda venda) {
        return "numero=" + venda.getNumeroVenda() + ";status=" + venda.getStatusOperacional()
                + ";valorTotal=" + venda.getValorTotal() + ";empresa=" + venda.getEmpresaId()
                + ";filial=" + venda.getFilialId();
    }
}
