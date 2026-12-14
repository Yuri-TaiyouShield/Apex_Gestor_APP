package com.apexgestor.logistica.agendamento;

import Model.Cliente;
import Model.Endereco;
import Model.ModalidadeEntrega;
import Model.Produto;
import Model.ProdutoVenda;
import Model.Venda;
import Model.VendaStatus;
import Repository.ClienteRepository;
import Repository.EnderecoRepository;
import Repository.ProdutoRepository;
import Repository.ProdutoVendaRepository;
import Repository.VendaRepository;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.entrega.EntregaPedido;
import com.apexgestor.comercial.entrega.EntregaPedidoItem;
import com.apexgestor.comercial.entrega.EntregaPedidoItemRepository;
import com.apexgestor.comercial.entrega.EntregaPedidoRepository;
import com.apexgestor.comercial.entrega.EntregaStatus;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.financeiro.analitico.VendaQueryRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoDtos.*;
import com.apexgestor.logistica.cadastro.*;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.custodia.CustodiaLogisticaService;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimento;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimentoRepository;
import com.apexgestor.logistica.custodia.TipoMovimentoCustodia;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItem;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItemRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLote;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLoteRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoRateio;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoRateioRepository;
import com.apexgestor.logistica.separacao.SeparacaoItemStatus;
import com.apexgestor.logistica.separacao.SeparacaoStatus;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LogisticaAgendamentoService {

    private static final Set<VendaStatus> STATUS_VENDA_INATIVOS = Set.of(
            VendaStatus.CANCELADA, VendaStatus.DEVOLVIDA, VendaStatus.TROCA_TOTAL, VendaStatus.RASCUNHO);

    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaAgendamentoItemRepository itemRepository;
    private final VendaRepository vendaRepository;
    private final VendaQueryRepository vendaQueryRepository;
    private final ProdutoRepository produtoRepository;
    private final ProdutoVendaRepository produtoVendaRepository;
    private final ClienteRepository clienteRepository;
    private final EnderecoRepository enderecoRepository;
    private final LogisticaJanelaAtendimentoRepository janelaRepository;
    private final LogisticaCapacidadeDiaRepository capacidadeDiaRepository;
    private final LogisticaBloqueioCalendarioRepository bloqueioRepository;
    private final LogisticaRegiaoEntregaRepository regiaoRepository;
    private final LogisticaRotaRepository rotaRepository;
    private final LogisticaCustodiaMovimentoRepository custodiaRepository;
    private final EntregaPedidoRepository entregaPedidoRepository;
    private final EntregaPedidoItemRepository entregaPedidoItemRepository;
    private final CustodiaLogisticaService custodiaService;
    private final ComercialTenantSupport tenantSupport;
    private final LogisticaSeparacaoLoteRepository separacaoLoteRepository;
    private final LogisticaSeparacaoItemRepository separacaoItemRepository;
    private final LogisticaSeparacaoRateioRepository separacaoRateioRepository;

    public LogisticaAgendamentoService(
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaAgendamentoItemRepository itemRepository,
            VendaRepository vendaRepository,
            VendaQueryRepository vendaQueryRepository,
            ProdutoRepository produtoRepository,
            ProdutoVendaRepository produtoVendaRepository,
            ClienteRepository clienteRepository,
            EnderecoRepository enderecoRepository,
            LogisticaJanelaAtendimentoRepository janelaRepository,
            LogisticaCapacidadeDiaRepository capacidadeDiaRepository,
            LogisticaBloqueioCalendarioRepository bloqueioRepository,
            LogisticaRegiaoEntregaRepository regiaoRepository,
            LogisticaRotaRepository rotaRepository,
            LogisticaCustodiaMovimentoRepository custodiaRepository,
            EntregaPedidoRepository entregaPedidoRepository,
            EntregaPedidoItemRepository entregaPedidoItemRepository,
            CustodiaLogisticaService custodiaService,
            ComercialTenantSupport tenantSupport,
            LogisticaSeparacaoLoteRepository separacaoLoteRepository,
            LogisticaSeparacaoItemRepository separacaoItemRepository,
            LogisticaSeparacaoRateioRepository separacaoRateioRepository) {
        this.agendamentoRepository = agendamentoRepository;
        this.itemRepository = itemRepository;
        this.vendaRepository = vendaRepository;
        this.vendaQueryRepository = vendaQueryRepository;
        this.produtoRepository = produtoRepository;
        this.produtoVendaRepository = produtoVendaRepository;
        this.clienteRepository = clienteRepository;
        this.enderecoRepository = enderecoRepository;
        this.janelaRepository = janelaRepository;
        this.capacidadeDiaRepository = capacidadeDiaRepository;
        this.bloqueioRepository = bloqueioRepository;
        this.regiaoRepository = regiaoRepository;
        this.rotaRepository = rotaRepository;
        this.custodiaRepository = custodiaRepository;
        this.entregaPedidoRepository = entregaPedidoRepository;
        this.entregaPedidoItemRepository = entregaPedidoItemRepository;
        this.custodiaService = custodiaService;
        this.tenantSupport = tenantSupport;
        this.separacaoLoteRepository = separacaoLoteRepository;
        this.separacaoItemRepository = separacaoItemRepository;
        this.separacaoRateioRepository = separacaoRateioRepository;
    }

    @Transactional(readOnly = true)
    public List<DisponibilidadeSlotResponse> consultarDisponibilidade(
            LocalDate dataInicio,
            LocalDate dataFim,
            Long regiaoId,
            ModalidadeEntrega modalidade,
            Long empresaId,
            Long filialId) {
        LocalDate inicio = dataInicio != null ? dataInicio : LocalDate.now();
        LocalDate fim = dataFim != null ? dataFim : inicio.plusDays(6);
        if (fim.isBefore(inicio) || inicio.plusDays(31).isBefore(fim)) {
            throw new IllegalArgumentException("Intervalo de disponibilidade deve ter entre 1 e 31 dias.");
        }
        long regiaoEfetiva = regiaoId != null && regiaoId > 0 ? regiaoId : 0L;

        List<LogisticaJanelaAtendimento> janelas = modalidade != null
                ? janelaRepository.findByEmpresaIdAndFilialIdAndModalidadeAndAtivoTrueOrderByHoraInicioAsc(
                        empresaId, filialId, modalidade)
                : janelaRepository.findByEmpresaIdAndFilialIdAndAtivoTrueOrderByHoraInicioAsc(empresaId, filialId);

        List<LogisticaCapacidadeDia> capacidades = capacidadeDiaRepository
                .findByEmpresaIdAndFilialIdAndDataEntregaBetween(empresaId, filialId, inicio, fim);
        Map<String, LogisticaCapacidadeDia> capMap = capacidades.stream()
                .collect(Collectors.toMap(
                        c -> c.getDataEntrega() + "|" + c.getJanelaId() + "|" + c.getRegiaoId(),
                        c -> c,
                        (a, b) -> a));

        List<LogisticaBloqueioCalendario> bloqueios = bloqueioRepository
                .findByEmpresaIdAndFilialIdAndDataBloqueioBetweenAndAtivoTrue(empresaId, filialId, inicio, fim);

        List<DisponibilidadeSlotResponse> result = new ArrayList<>();
        for (LocalDate data = inicio; !data.isAfter(fim); data = data.plusDays(1)) {
            for (LogisticaJanelaAtendimento j : janelas) {
                LogisticaCapacidadeDia cap = capMap.get(data + "|" + j.getIdLogisticaJanelaAtendimento() + "|" + regiaoEfetiva);
                int capPedidos = cap != null ? cap.getCapacidadePedidos() : j.getCapacidadePedidos();
                int alocados = cap != null ? cap.getPedidosAlocados() : 0;
                BigDecimal capPeso = cap != null ? cap.getCapacidadePesoKg() : j.getCapacidadePesoKg();
                BigDecimal pesoAlocado = cap != null ? cap.getPesoAlocadoKg() : BigDecimal.ZERO;
                BigDecimal capVol = cap != null ? cap.getCapacidadeVolumeM3() : j.getCapacidadeVolumeM3();
                BigDecimal volAlocado = cap != null ? cap.getVolumeAlocadoM3() : BigDecimal.ZERO;

                String motivoBloqueio = resolverMotivoBloqueio(bloqueios, data, j.getIdLogisticaJanelaAtendimento(), regiaoId);
                boolean bloqueado = motivoBloqueio != null || (cap != null && cap.isBloqueada());
                if (bloqueado && motivoBloqueio == null) {
                    motivoBloqueio = "Capacidade bloqueada operacionalmente.";
                }
                int vagas = bloqueado ? 0 : Math.max(0, capPedidos - alocados);
                result.add(new DisponibilidadeSlotResponse(
                        data,
                        j.getIdLogisticaJanelaAtendimento(),
                        j.getCodigo(),
                        j.getNome(),
                        j.getHoraInicio(),
                        j.getHoraFim(),
                        j.getModalidade(),
                        regiaoEfetiva,
                        capPedidos,
                        alocados,
                        vagas,
                        capPeso,
                        pesoAlocado,
                        capVol,
                        volAlocado,
                        bloqueado,
                        motivoBloqueio));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public PageResponse<PedidoPendenteAgendamentoResponse> listarPedidosPendentes(
            String q, Long empresaId, Long filialId, Pageable pageable) {
        return listarPedidosPendentes(q, null, null, null, empresaId, filialId, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<PedidoPendenteAgendamentoResponse> listarPedidosPendentes(
            String q,
            Long vendaId,
            Long clienteId,
            Long sellerScopeUserId,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Specification<Venda> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                (root, query, cb) -> root.get("statusOperacional").in(
                        VendaStatus.AGUARDANDO_CAIXA,
                        VendaStatus.EM_PAGAMENTO,
                        VendaStatus.PAGA,
                        VendaStatus.FINALIZADA,
                        VendaStatus.TROCA_PARCIAL),
                vendaId != null ? (root, query, cb) -> cb.equal(root.get("idVenda"), vendaId) : null,
                clienteId != null ? (root, query, cb) -> cb.equal(root.get("cliente").get("idCliente"), clienteId) : null,
                sellerScopeUserId != null
                        ? (root, query, cb) -> cb.equal(root.get("usuario").get("idUsuario"), sellerScopeUserId)
                        : null,
                TenantSpecificationUtils.textSearch(q, "numeroVenda", "observacao"));
        List<Venda> vendas = vendaQueryRepository.findAll(spec, pageable.getSort());
        if (vendas.isEmpty()) {
            return PageResponse.from(Page.empty(pageable), v -> null);
        }

        List<Long> vendaIds = vendas.stream().map(Venda::getIdVenda).toList();
        Set<Long> clienteIds = vendas.stream()
                .map(v -> v.getCliente() != null ? v.getCliente().getIdCliente() : null)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> enderecoIds = vendas.stream()
                .map(Venda::getEnderecoEntregaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, Cliente> clientesMap = clienteIds.isEmpty()
                ? Map.of()
                : clienteRepository.findByIdClienteInAndEmpresaIdAndFilialId(clienteIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Cliente::getIdCliente, c -> c, (a, b) -> a));
        Map<Long, List<ProdutoVenda>> itensVendaMap = produtoVendaRepository
                .findByVendaIdVendaInAndVendaEmpresaIdAndVendaFilialId(vendaIds, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(pv -> pv.getVenda().getIdVenda()));
        Map<Long, Endereco> enderecosMap = enderecoIds.isEmpty()
                ? Map.of()
                : enderecoRepository.findByIdEnderecoInAndEmpresaIdAndFilialId(enderecoIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(Endereco::getIdEndereco, e -> e, (a, b) -> a));

        Map<Long, Map<Long, BigDecimal>> agendadoImediataV32 = new LinkedHashMap<>();
        Map<Long, Map<Long, BigDecimal>> agendadoOutrasV32 = new LinkedHashMap<>();
        Set<Long> agAtivos = agendamentoRepository
                .findByVendaIdInAndEmpresaIdAndFilialIdAndStatusNot(vendaIds, empresaId, filialId, AgendamentoStatus.CANCELADO)
                .stream().map(LogisticaAgendamento::getIdLogisticaAgendamento).collect(Collectors.toSet());
        if (!agAtivos.isEmpty()) {
            List<LogisticaAgendamentoItem> itensAg = itemRepository.findByVendaIdInAndEmpresaIdAndFilialId(
                    vendaIds, empresaId, filialId);
            for (LogisticaAgendamentoItem item : itensAg) {
                if (agAtivos.contains(item.getAgendamentoId())) {
                    Map<Long, Map<Long, BigDecimal>> alvo = item.getModalidade() == ModalidadeEntrega.RETIRADA_IMEDIATA
                            ? agendadoImediataV32 : agendadoOutrasV32;
                    alvo.computeIfAbsent(item.getVendaId(), k -> new LinkedHashMap<>())
                            .merge(item.getProdutoId(), nvl(item.getQuantidadeSolicitada()), BigDecimal::add);
                }
            }
        }

        Map<Long, Map<Long, BigDecimal>> entregueNoAtoPorVendaProd = new LinkedHashMap<>();
        for (LogisticaCustodiaMovimento mov : custodiaRepository
                .findByVendaIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(vendaIds, empresaId, filialId)) {
            if (mov.getTipoMovimento() == TipoMovimentoCustodia.ENTREGUE_NO_ATO && mov.getProdutoId() != null) {
                entregueNoAtoPorVendaProd.computeIfAbsent(mov.getVendaId(), k -> new LinkedHashMap<>())
                        .merge(mov.getProdutoId(), nvl(mov.getQuantidade()), BigDecimal::add);
            }
        }

        Map<Long, Map<Long, BigDecimal>> agendadoV27 = new LinkedHashMap<>();
        List<EntregaPedido> entregasV27 = entregaPedidoRepository
                .findByVendaIdInAndEmpresaIdAndFilialIdAndStatusNot(vendaIds, empresaId, filialId, EntregaStatus.CANCELADA);
        if (!entregasV27.isEmpty()) {
            Map<Long, Long> vendaPorEntrega = entregasV27.stream()
                    .collect(Collectors.toMap(EntregaPedido::getIdEntregaPedido, EntregaPedido::getVendaId, (a, b) -> a));
            List<EntregaPedidoItem> itensV27 = entregaPedidoItemRepository
                    .findByEntregaIdInAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(
                            vendaPorEntrega.keySet(), empresaId, filialId);
            for (EntregaPedidoItem item : itensV27) {
                Long vId = vendaPorEntrega.get(item.getEntregaId());
                if (vId != null && item.getProdutoId() != null) {
                    agendadoV27.computeIfAbsent(vId, k -> new LinkedHashMap<>())
                            .merge(item.getProdutoId(), nvl(item.getQuantidade()), BigDecimal::add);
                }
            }
        }

        List<PedidoPendenteAgendamentoResponse> filtrados = new ArrayList<>();
        for (Venda v : vendas) {
            Long vid = v.getIdVenda();
            Map<Long, BigDecimal> comprometido = combinarComprometido(
                    agendadoImediataV32.getOrDefault(vid, Map.of()),
                    agendadoOutrasV32.getOrDefault(vid, Map.of()),
                    entregueNoAtoPorVendaProd.getOrDefault(vid, Map.of()),
                    agendadoV27.getOrDefault(vid, Map.of()));
            PedidoPendenteAgendamentoResponse resp = toPedidoPendente(
                    v,
                    v.getCliente() != null ? clientesMap.getOrDefault(v.getCliente().getIdCliente(), v.getCliente()) : null,
                    itensVendaMap.getOrDefault(vid, List.of()),
                    v.getEnderecoEntregaId() != null ? enderecosMap.get(v.getEnderecoEntregaId()) : null,
                    comprometido);
            if (resp.saldoPendenteTotal() != null && resp.saldoPendenteTotal().signum() > 0) {
                filtrados.add(resp);
            }
        }

        int start = Math.toIntExact(Math.min(pageable.getOffset(), filtrados.size()));
        int end = Math.min(start + pageable.getPageSize(), filtrados.size());
        Page<PedidoPendenteAgendamentoResponse> resultPage = new PageImpl<>(
                filtrados.subList(start, end), pageable, filtrados.size());
        return PageResponse.from(resultPage, r -> r);
    }

    @Transactional
    public AgendamentoResponse criarAgendamento(
            CriarAgendamentoRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        return criarAgendamento(request, null, empresaId, filialId, userLogin, httpRequest);
    }

    @Transactional
    public AgendamentoResponse criarAgendamento(
            CriarAgendamentoRequest request,
            Long sellerScopeUserId,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String normalizedKey = normalizeIdempotencyKey(request.idempotencyKey());
        String payloadHash = agendamentoPayloadHash(request);

        if (normalizedKey != null) {
            Optional<LogisticaAgendamento> prev = agendamentoRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(normalizedKey, empresaId, filialId);
            if (prev.isPresent()) {
                if (!payloadHash.equals(prev.get().getIdempotencyPayloadHash())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada com outro payload.");
                }
                if (sellerScopeUserId != null) {
                    Venda vendaReplay = vendaRepository.findFirstByIdVendaAndEmpresaIdAndFilialId(
                            prev.get().getVendaId(), empresaId, filialId).orElse(null);
                    verificarEscopoVendedorVenda(vendaReplay, sellerScopeUserId);
                }
                return montarRespostaComDesdobramentos(prev.get(), empresaId, filialId);
            }
        }

        Venda venda = vendaRepository.findLockedByIdVendaAndEmpresaIdAndFilialId(
                request.vendaId(), empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Venda #" + request.vendaId() + " nao encontrada no escopo da empresa/filial."));
        verificarEscopoVendedorVenda(venda, sellerScopeUserId);
        List<ProdutoVenda> itensVenda = produtoVendaRepository
                .findByVendaIdVendaInAndVendaEmpresaIdAndVendaFilialId(List.of(venda.getIdVenda()), empresaId, filialId);
        if (venda.getStatusOperacional() != null && STATUS_VENDA_INATIVOS.contains(venda.getStatusOperacional())) {
            throw new IllegalStateException("Venda em status " + venda.getStatusOperacional() + " nao pode ser agendada.");
        }

        Map<Long, ProdutoVenda> itensVendaPorProduto = new LinkedHashMap<>();
        for (ProdutoVenda pv : itensVenda) {
            if (pv.getProduto() != null && pv.getProduto().getIdProduto() != null) {
                itensVendaPorProduto.put(pv.getProduto().getIdProduto(), pv);
            }
        }

        // Soma quantidades ja comprometidas (V32 ativos + ENTREGUE_NO_ATO sem dupla deducao + V27 ativos)
        Map<Long, BigDecimal> agImediataV32 = new LinkedHashMap<>();
        Map<Long, BigDecimal> agOutrasV32 = new LinkedHashMap<>();
        List<LogisticaAgendamento> ativos = agendamentoRepository
                .findByVendaIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmAsc(
                        venda.getIdVenda(), empresaId, filialId, AgendamentoStatus.CANCELADO);
        if (!ativos.isEmpty()) {
            List<Long> ativoIds = ativos.stream().map(LogisticaAgendamento::getIdLogisticaAgendamento).toList();
            List<LogisticaAgendamentoItem> itensAtivos = itemRepository
                    .findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                            ativoIds, empresaId, filialId);
            for (LogisticaAgendamentoItem ai : itensAtivos) {
                Map<Long, BigDecimal> target = ai.getModalidade() == ModalidadeEntrega.RETIRADA_IMEDIATA
                        ? agImediataV32 : agOutrasV32;
                target.merge(ai.getProdutoId(), nvl(ai.getQuantidadeSolicitada()), BigDecimal::add);
            }
        }

        Map<Long, BigDecimal> entregueNoAto = new LinkedHashMap<>();
        for (LogisticaCustodiaMovimento mov : custodiaRepository
                .findByVendaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(venda.getIdVenda(), empresaId, filialId)) {
            if (mov.getTipoMovimento() == TipoMovimentoCustodia.ENTREGUE_NO_ATO && mov.getProdutoId() != null) {
                entregueNoAto.merge(mov.getProdutoId(), nvl(mov.getQuantidade()), BigDecimal::add);
            }
        }

        Map<Long, BigDecimal> agV27 = new LinkedHashMap<>();
        List<EntregaPedido> entregasV27 = entregaPedidoRepository
                .findByVendaIdAndEmpresaIdAndFilialIdAndStatusNot(venda.getIdVenda(), empresaId, filialId, EntregaStatus.CANCELADA);
        if (!entregasV27.isEmpty()) {
            List<Long> entregaIds = entregasV27.stream().map(EntregaPedido::getIdEntregaPedido).toList();
            for (EntregaPedidoItem item : entregaPedidoItemRepository
                    .findByEntregaIdInAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(entregaIds, empresaId, filialId)) {
                if (item.getProdutoId() != null) {
                    agV27.merge(item.getProdutoId(), nvl(item.getQuantidade()), BigDecimal::add);
                }
            }
        }
        Map<Long, BigDecimal> jaComprometidoPorProduto = combinarComprometido(agImediataV32, agOutrasV32, entregueNoAto, agV27);

        // Valida itens solicitados e agrupa por modalidade
        Map<ModalidadeEntrega, List<ItemResolvido>> porModalidade = new EnumMap<>(ModalidadeEntrega.class);
        Map<Long, BigDecimal> totalSolicitadoPorProduto = new TreeMap<>();
        Map<Long, BigDecimal> totalEstoqueBasePorProduto = new TreeMap<>();
        Map<Long, ModalidadeEntrega> modDominantePorProduto = new LinkedHashMap<>();

        // Pre-carrega produtos em ordem deterministica (evita deadlock AB-BA)
        List<Long> produtoIdsOrdenados = request.itens().stream()
                .map(AgendamentoItemRequest::produtoId)
                .distinct().sorted().toList();
        Map<Long, Produto> produtosLocked = new LinkedHashMap<>();
        for (Long pid : produtoIdsOrdenados) {
            ProdutoVenda pv = itensVendaPorProduto.get(pid);
            if (pv == null) {
                throw new IllegalArgumentException("Produto #" + pid + " nao pertence a venda #" + venda.getIdVenda() + ".");
            }
            Produto p = venda.isEstoqueMovimentado()
                    ? produtoRepository.findFirstByIdProdutoAndEmpresaIdAndFilialId(pid, empresaId, filialId)
                            .orElseThrow(() -> new IllegalArgumentException("Produto #" + pid + " nao encontrado."))
                    : produtoRepository.findLockedByIdProdutoAndEmpresaIdAndFilialId(pid, empresaId, filialId)
                            .orElseThrow(() -> new IllegalArgumentException("Produto #" + pid + " nao encontrado."));
            produtosLocked.put(pid, p);
        }

        for (AgendamentoItemRequest itemReq : request.itens()) {
            ModalidadeEntrega mod = itemReq.modalidade() != null
                    ? itemReq.modalidade()
                    : (request.modalidade() != null ? request.modalidade() : ModalidadeEntrega.ENTREGA_DOMICILIO);
            ProdutoVenda pv = itensVendaPorProduto.get(itemReq.produtoId());
            Produto prod = produtosLocked.get(itemReq.produtoId());
            BigDecimal qtd = itemReq.quantidade().setScale(4, RoundingMode.HALF_UP);

            totalSolicitadoPorProduto.merge(prod.getIdProduto(), qtd, BigDecimal::add);
            BigDecimal fator = pv.getFatorConversaoVenda() != null && pv.getFatorConversaoVenda().signum() > 0
                    ? pv.getFatorConversaoVenda() : BigDecimal.ONE;
            totalEstoqueBasePorProduto.merge(prod.getIdProduto(), qtd.multiply(fator).setScale(4, RoundingMode.HALF_UP), BigDecimal::add);
            modDominantePorProduto.putIfAbsent(prod.getIdProduto(), mod);

            BigDecimal pesoItem = nvl(prod.getPesoBrutoKg()).multiply(qtd).setScale(4, RoundingMode.HALF_UP);
            BigDecimal volItem = nvl(prod.getVolumeM3()).multiply(qtd).setScale(6, RoundingMode.HALF_UP);
            String unidade = pv.getUnidadeVenda() != null ? pv.getUnidadeVenda() : "UN";
            porModalidade.computeIfAbsent(mod, k -> new ArrayList<>())
                    .add(new ItemResolvido(prod, unidade, mod, qtd, pesoItem, volItem));
        }

        // Valida teto contra saldo da venda (sem exceder vendido)
        for (Map.Entry<Long, BigDecimal> entry : totalSolicitadoPorProduto.entrySet()) {
            Long pid = entry.getKey();
            BigDecimal vendido = nvl(itensVendaPorProduto.get(pid).getQuantidade()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal jaComprometido = nvl(jaComprometidoPorProduto.get(pid)).setScale(4, RoundingMode.HALF_UP);
            BigDecimal novoTotal = jaComprometido.add(entry.getValue()).setScale(4, RoundingMode.HALF_UP);
            if (novoTotal.compareTo(vendido) > 0) {
                throw new IllegalArgumentException(
                        "Quantidade total agendada (" + novoTotal + ") excede a quantidade vendida ("
                                + vendido + ") para o produto #" + pid + ".");
            }
        }

        // Pre-caixa: garante reserva em produtos.quantidade_reservada sem dupla baixa e sem exceder saldo vendavel
        if (!venda.isEstoqueMovimentado()) {
            Map<Long, BigDecimal> alvoReservaTotal = new TreeMap<>();
            for (Map.Entry<Long, BigDecimal> e : totalEstoqueBasePorProduto.entrySet()) {
                Long pid = e.getKey();
                ProdutoVenda pv = itensVendaPorProduto.get(pid);
                BigDecimal fator = pv.getFatorConversaoVenda() != null && pv.getFatorConversaoVenda().signum() > 0
                        ? pv.getFatorConversaoVenda() : BigDecimal.ONE;
                BigDecimal jaAgV32 = nvl(agImediataV32.get(pid)).add(nvl(agOutrasV32.get(pid)));
                BigDecimal jaAgBase = jaAgV32.multiply(fator).setScale(4, RoundingMode.HALF_UP);
                alvoReservaTotal.put(pid, jaAgBase.add(e.getValue()).setScale(4, RoundingMode.HALF_UP));
            }
            custodiaService.reservarPreCaixaParaAgendamento(
                    empresaId, filialId, venda.getIdVenda(), null,
                    alvoReservaTotal, modDominantePorProduto, userLogin);
        }

        // Resolve endereco / regiao / rota (anti-IDOR: endereco deve pertencer ao cliente da venda)
        Long enderecoId = request.enderecoEntregaId() != null ? request.enderecoEntregaId() : venda.getEnderecoEntregaId();
        Endereco endereco = null;
        if (enderecoId != null) {
            endereco = enderecoRepository.findByIdEnderecoAndEmpresaIdAndFilialId(enderecoId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Endereco de entrega #" + enderecoId + " nao encontrado."));
            if (venda.getCliente() != null && venda.getCliente().getIdCliente() != null) {
                Cliente clienteVenda = clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(
                                venda.getCliente().getIdCliente(), empresaId, filialId)
                        .orElse(null);
                boolean pertenceCliente = clienteVenda != null && clienteVenda.getEnderecos() != null
                        && clienteVenda.getEnderecos().stream().anyMatch(e -> enderecoId.equals(e.getIdEndereco()));
                if (!pertenceCliente) {
                    throw new AccessDeniedException("Endereco de entrega nao pertence ao cliente da venda.");
                }
            }
        }
        Long regiaoEfetiva = request.regiaoId() != null ? request.regiaoId()
                : (endereco != null ? endereco.getRegiaoEntregaId() : null);
        if (regiaoEfetiva != null && regiaoEfetiva > 0) {
            regiaoRepository.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(regiaoEfetiva, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Regiao de entrega #" + regiaoEfetiva + " nao encontrada."));
        }
        if (request.rotaId() != null) {
            rotaRepository.findByIdLogisticaRotaAndEmpresaIdAndFilialId(request.rotaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Rota #" + request.rotaId() + " nao encontrada."));
        }

        // Cria os agendamentos (1 por modalidade envolvida no pedido)
        List<ModalidadeEntrega> ordemCriacao = List.of(
                ModalidadeEntrega.ENTREGA_DOMICILIO,
                ModalidadeEntrega.RETIRADA_EXPEDICAO,
                ModalidadeEntrega.RETIRADA_IMEDIATA);

        List<LogisticaAgendamento> criados = new ArrayList<>();
        Map<Long, List<LogisticaAgendamentoItem>> itensPorAgendamento = new LinkedHashMap<>();
        boolean primaryKeyAssigned = false;

        for (ModalidadeEntrega mod : ordemCriacao) {
            List<ItemResolvido> itensMod = porModalidade.get(mod);
            if (itensMod == null || itensMod.isEmpty()) {
                continue;
            }
            BigDecimal pesoMod = itensMod.stream().map(ItemResolvido::pesoTotalKg)
                    .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
            BigDecimal volMod = itensMod.stream().map(ItemResolvido::volumeTotalM3)
                    .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(6, RoundingMode.HALF_UP);

            LocalDate dataAg = request.dataAgendada() != null ? request.dataAgendada() : LocalDate.now();
            Long capacidadeDiaId = null;
            if (mod == ModalidadeEntrega.ENTREGA_DOMICILIO && request.janelaId() != null) {
                if (request.dataAgendada() == null) {
                    throw new IllegalArgumentException("Data agendada e obrigatoria para entrega em domicilio.");
                }
                capacidadeDiaId = alocarSlotCapacidade(
                        empresaId, filialId, dataAg, request.janelaId(), regiaoEfetiva, pesoMod, volMod);
            }

            LogisticaAgendamento ag = new LogisticaAgendamento();
            ag.setEmpresaId(empresaId);
            ag.setFilialId(filialId);
            ag.setVendaId(venda.getIdVenda());
            ag.setClienteId(venda.getCliente() != null && venda.getCliente().getIdCliente() != null
                    ? venda.getCliente().getIdCliente() : 0L);
            ag.setEnderecoEntregaId(enderecoId);
            ag.setRegiaoId(regiaoEfetiva);
            ag.setRotaId(request.rotaId());
            ag.setJanelaId(mod == ModalidadeEntrega.ENTREGA_DOMICILIO ? request.janelaId() : null);
            ag.setCapacidadeDiaId(capacidadeDiaId);
            ag.setCodigoAgendamento(gerarCodigoAgendamento(mod));
            ag.setModalidade(mod);
            ag.setDataAgendada(dataAg);
            if (mod == ModalidadeEntrega.RETIRADA_IMEDIATA) {
                ag.setStatus(venda.isEstoqueMovimentado() ? AgendamentoStatus.CONCLUIDO : AgendamentoStatus.AGENDADO);
            } else if (mod == ModalidadeEntrega.RETIRADA_EXPEDICAO) {
                ag.setCodigoRetirada(gerarCodigoRetirada());
                ag.setStatus(venda.isEstoqueMovimentado() ? AgendamentoStatus.PRONTO_RETIRADA : AgendamentoStatus.AGENDADO);
            } else {
                ag.setStatus(AgendamentoStatus.AGENDADO);
            }
            ag.setDestinatarioNome(defaultStr(request.destinatarioNome(),
                    venda.getCliente() != null ? venda.getCliente().getNomeRazao() : null));
            ag.setDestinatarioTelefone(defaultStr(request.destinatarioTelefone(),
                    venda.getCliente() != null ? venda.getCliente().getTelefone() : null));
            ag.setEnderecoResumo(defaultStr(request.enderecoResumo(), formatarEndereco(endereco)));
            ag.setPesoTotalKg(pesoMod);
            ag.setVolumeTotalM3(volMod);
            if (normalizedKey != null) {
                ag.setIdempotencyKey(!primaryKeyAssigned
                        ? normalizedKey
                        : derivedSplitIdempotencyKey(normalizedKey, mod.name()));
                primaryKeyAssigned = true;
            }
            ag.setIdempotencyPayloadHash(normalizedKey != null ? payloadHash : null);
            ag.setCriadoPor(userLogin);

            LogisticaAgendamento savedAg = agendamentoRepository.save(ag);
            List<LogisticaAgendamentoItem> agItens = new ArrayList<>(itensMod.size());
            for (ItemResolvido ir : itensMod) {
                LogisticaAgendamentoItem ai = new LogisticaAgendamentoItem();
                ai.setAgendamentoId(savedAg.getIdLogisticaAgendamento());
                ai.setEmpresaId(empresaId);
                ai.setFilialId(filialId);
                ai.setVendaId(venda.getIdVenda());
                ai.setProdutoId(ir.produto.getIdProduto());
                ai.setDescricaoProduto(ir.produto.getDescricao());
                ai.setUnidadeMedida(ir.unidade);
                ai.setModalidade(mod);
                ai.setQuantidadeSolicitada(ir.quantidade);
                ai.setQuantidadeAtendida(savedAg.getStatus() == AgendamentoStatus.CONCLUIDO
                        ? ir.quantidade : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
                ai.setPesoTotalKg(ir.pesoTotalKg);
                ai.setVolumeTotalM3(ir.volumeTotalM3);
                agItens.add(ai);
            }
            List<LogisticaAgendamentoItem> savedItens = itemRepository.saveAll(agItens);
            criados.add(savedAg);
            itensPorAgendamento.put(savedAg.getIdLogisticaAgendamento(), savedItens);

            tenantSupport.audit(
                    "LOGISTICA_AGENDAMENTO_CRIADO",
                    "LogisticaAgendamento",
                    savedAg.getIdLogisticaAgendamento(),
                    null,
                    "codigo=" + savedAg.getCodigoAgendamento() + ";modalidade=" + mod + ";vendaId=" + venda.getIdVenda(),
                    httpRequest,
                    "Criacao de agendamento logistico.");
        }

        LogisticaAgendamento principal = criados.get(0);
        List<AgendamentoResumoModalidade> desdobramentos = criados.stream()
                .map(a -> toResumoModalidade(a, itensPorAgendamento.getOrDefault(a.getIdLogisticaAgendamento(), List.of())))
                .toList();
        return enriquecerRespostaUnica(
                principal,
                itensPorAgendamento.getOrDefault(principal.getIdLogisticaAgendamento(), List.of()),
                desdobramentos,
                empresaId,
                filialId);
    }

    @Transactional
    public AgendamentoResponse reagendar(
            Long id,
            ReagendarAgendamentoRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        LogisticaAgendamento ag = agendamentoRepository
                .findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Agendamento nao encontrado."));
        if (ag.getStatus() == AgendamentoStatus.CANCELADO || ag.getStatus() == AgendamentoStatus.CONCLUIDO) {
            throw new IllegalStateException("Agendamento em status " + ag.getStatus() + " nao pode ser reagendado.");
        }

        Long janelaAlvo = request.novaJanelaId() != null ? request.novaJanelaId() : ag.getJanelaId();
        Long regiaoAlvo = request.novaRegiaoId() != null ? request.novaRegiaoId() : ag.getRegiaoId();
        if (regiaoAlvo != null && regiaoAlvo > 0) {
            regiaoRepository.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(regiaoAlvo, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Regiao de entrega #" + regiaoAlvo + " nao encontrada."));
        }

        // Lock deterministico de Janelas (ordem crescente de janelaId) ANTES de qualquer CapacidadeDia
        TreeSet<Long> janelasParaLock = new TreeSet<>();
        if (ag.getJanelaId() != null) {
            janelasParaLock.add(ag.getJanelaId());
        }
        if (janelaAlvo != null) {
            janelasParaLock.add(janelaAlvo);
        }
        Map<Long, LogisticaJanelaAtendimento> janelasLocked = new LinkedHashMap<>();
        for (Long jId : janelasParaLock) {
            LogisticaJanelaAtendimento j = janelaRepository
                    .findLockedByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(jId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Janela de atendimento #" + jId + " nao encontrada."));
            janelasLocked.put(jId, j);
        }

        boolean precisaNovoSlot = ag.getModalidade() == ModalidadeEntrega.ENTREGA_DOMICILIO && janelaAlvo != null;
        LogisticaJanelaAtendimento janelaDestino = precisaNovoSlot ? janelasLocked.get(janelaAlvo) : null;
        if (precisaNovoSlot) {
            if (!janelaDestino.isAtivo()) {
                throw new IllegalStateException("Janela de atendimento inativa.");
            }
            List<LogisticaBloqueioCalendario> bloqueios = bloqueioRepository
                    .findByEmpresaIdAndFilialIdAndDataBloqueioAndAtivoTrue(empresaId, filialId, request.novaDataAgendada());
            String motivoBloqueio = resolverMotivoBloqueio(bloqueios, request.novaDataAgendada(), janelaAlvo, regiaoAlvo);
            if (motivoBloqueio != null) {
                throw new IllegalStateException("Data bloqueada para agendamento: " + motivoBloqueio);
            }
        }

        Long oldCapId = ag.getCapacidadeDiaId();
        LogisticaCapacidadeDia oldCapRef = oldCapId != null
                ? capacidadeDiaRepository.findById(oldCapId)
                        .filter(c -> Objects.equals(c.getEmpresaId(), empresaId)
                                && Objects.equals(c.getFilialId(), filialId))
                        .orElse(null)
                : null;
        SlotKey oldKey = oldCapRef != null
                ? new SlotKey(oldCapRef.getDataEntrega(), oldCapRef.getJanelaId(), oldCapRef.getRegiaoId())
                : null;
        long regiaoSlot = regiaoAlvo != null && regiaoAlvo > 0 ? regiaoAlvo : 0L;
        SlotKey newKey = precisaNovoSlot ? new SlotKey(request.novaDataAgendada(), janelaAlvo, regiaoSlot) : null;

        Long novoCapId;
        if (oldKey != null && oldKey.equals(newKey)) {
            LogisticaCapacidadeDia sameCap = capacidadeDiaRepository
                    .findLockedByIdLogisticaCapacidadeDiaAndEmpresaIdAndFilialId(oldCapId, empresaId, filialId)
                    .orElse(null);
            if (sameCap != null && sameCap.isBloqueada()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Slot de capacidade bloqueado.");
            }
            novoCapId = oldCapId;
        } else {
            // Ordem total deterministica de locks em CapacidadeDia: (dataEntrega, janelaId, regiaoId) ascendente
            LogisticaCapacidadeDia oldCapLocked = null;
            LogisticaCapacidadeDia newCapLocked = null;
            if (oldKey != null && (newKey == null || oldKey.compareTo(newKey) < 0)) {
                oldCapLocked = capacidadeDiaRepository
                        .findLockedByIdLogisticaCapacidadeDiaAndEmpresaIdAndFilialId(oldCapId, empresaId, filialId)
                        .orElse(null);
                if (newKey != null) {
                    newCapLocked = lockOuCriarCapacidadeSlot(empresaId, filialId, newKey, janelaDestino);
                }
            } else {
                if (newKey != null) {
                    newCapLocked = lockOuCriarCapacidadeSlot(empresaId, filialId, newKey, janelaDestino);
                }
                if (oldKey != null) {
                    oldCapLocked = capacidadeDiaRepository
                            .findLockedByIdLogisticaCapacidadeDiaAndEmpresaIdAndFilialId(oldCapId, empresaId, filialId)
                            .orElse(null);
                }
            }

            if (oldCapLocked != null) {
                oldCapLocked.setPedidosAlocados(Math.max(0, oldCapLocked.getPedidosAlocados() - 1));
                oldCapLocked.setPesoAlocadoKg(nvl(oldCapLocked.getPesoAlocadoKg()).subtract(nvl(ag.getPesoTotalKg()))
                        .max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP));
                oldCapLocked.setVolumeAlocadoM3(nvl(oldCapLocked.getVolumeAlocadoM3()).subtract(nvl(ag.getVolumeTotalM3()))
                        .max(BigDecimal.ZERO).setScale(6, RoundingMode.HALF_UP));
                capacidadeDiaRepository.save(oldCapLocked);
            }
            if (newCapLocked != null) {
                validarEIncrementarCapacidade(
                        newCapLocked, janelaDestino, request.novaDataAgendada(),
                        nvl(ag.getPesoTotalKg()), nvl(ag.getVolumeTotalM3()));
                novoCapId = capacidadeDiaRepository.save(newCapLocked).getIdLogisticaCapacidadeDia();
            } else {
                novoCapId = null;
            }
        }

        ag.setDataAgendada(request.novaDataAgendada());
        ag.setJanelaId(janelaAlvo);
        ag.setRegiaoId(regiaoAlvo);
        ag.setCapacidadeDiaId(novoCapId);
        ag.setStatus(AgendamentoStatus.REAGENDADO);
        ag.setMotivoReagendamento(trimOrNull(request.motivo()));
        LogisticaAgendamento saved = agendamentoRepository.save(ag);

        tenantSupport.audit("LOGISTICA_AGENDAMENTO_REAGENDADO", "LogisticaAgendamento", id,
                null, "novaData=" + saved.getDataAgendada() + ";janelaId=" + janelaAlvo,
                httpRequest, "Reagendamento de entrega.");
        return montarRespostaSimples(saved, empresaId, filialId);
    }

    @Transactional
    public AgendamentoResponse cancelar(
            Long id,
            CancelarAgendamentoRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        return cancelar(id, request, null, empresaId, filialId, "sistema", httpRequest);
    }

    @Transactional
    public AgendamentoResponse cancelar(
            Long id,
            CancelarAgendamentoRequest request,
            Long sellerScopeUserId,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        // Ordem global deterministica: le vendaId -> lock Venda -> lock Agendamento -> lock Produto -> lock CapacidadeDia
        LogisticaAgendamento ref = agendamentoRepository
                .findByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Agendamento nao encontrado."));
        Venda venda = vendaRepository.findLockedByIdVendaAndEmpresaIdAndFilialId(ref.getVendaId(), empresaId, filialId)
                .orElse(null);
        verificarEscopoVendedorVenda(venda, sellerScopeUserId);

        LogisticaAgendamento ag = agendamentoRepository
                .findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Agendamento nao encontrado."));
        if (ag.getStatus() == AgendamentoStatus.CANCELADO) {
            return montarRespostaSimples(ag, empresaId, filialId);
        }
        if (ag.getStatus() == AgendamentoStatus.CONCLUIDO) {
            throw new IllegalStateException("Agendamento ja concluido nao pode ser cancelado.");
        }

        validarSemLoteSeparacaoAtivo(id, empresaId, filialId);

        List<LogisticaAgendamentoItem> itensAg = itemRepository
                .findByAgendamentoIdAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(id, empresaId, filialId);

        ag.setStatus(AgendamentoStatus.CANCELADO);
        ag.setMotivoCancelamento(request != null && request.motivo() != null && !request.motivo().isBlank()
                ? request.motivo().trim() : "Cancelamento operacional");
        ag.setCanceladoEm(LocalDateTime.now());
        LogisticaAgendamento saved = agendamentoRepository.save(ag);

        if (venda != null && !venda.isEstoqueMovimentado()) {
            List<ProdutoVenda> itensVenda = produtoVendaRepository
                    .findByVendaIdVendaInAndVendaEmpresaIdAndVendaFilialId(List.of(venda.getIdVenda()), empresaId, filialId);
            custodiaService.recalcularOuLiberarReservaPreCaixaAoCancelarAgendamento(
                    venda, itensVenda, saved, itensAg, userLogin);
        }
        custodiaService.liberarSlotCapacidade(saved);

        tenantSupport.audit("LOGISTICA_AGENDAMENTO_CANCELADO", "LogisticaAgendamento", id,
                null, "status=CANCELADO;motivo=" + saved.getMotivoCancelamento(),
                httpRequest, "Cancelamento de agendamento logistico.");
        return montarRespostaSimples(saved, empresaId, filialId);
    }

    private void validarSemLoteSeparacaoAtivo(Long agendamentoId, Long empresaId, Long filialId) {
        List<LogisticaSeparacaoLote> lotesDiretos = separacaoLoteRepository
                .findByAgendamentoIdAndEmpresaIdAndFilialIdAndStatusNot(
                        agendamentoId, empresaId, filialId, SeparacaoStatus.CANCELADA);
        if (!lotesDiretos.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Agendamento possui lote de separacao ativo (" + lotesDiretos.get(0).getCodigoLote()
                            + "); cancele o lote de separacao antes de cancelar o agendamento.");
        }
        List<LogisticaSeparacaoRateio> rateios = separacaoRateioRepository
                .findByAgendamentoIdInAndEmpresaIdAndFilialId(List.of(agendamentoId), empresaId, filialId);
        if (rateios.isEmpty()) {
            return;
        }
        Set<Long> itemIds = rateios.stream()
                .map(LogisticaSeparacaoRateio::getSeparacaoItemId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (itemIds.isEmpty()) {
            return;
        }
        Set<Long> loteIds = separacaoItemRepository
                .findByIdLogisticaSeparacaoItemInAndEmpresaIdAndFilialId(itemIds, empresaId, filialId)
                .stream()
                .filter(it -> it.getStatus() != SeparacaoItemStatus.CANCELADO)
                .map(LogisticaSeparacaoItem::getLoteId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (loteIds.isEmpty()) {
            return;
        }
        List<LogisticaSeparacaoLote> lotesAtivos = separacaoLoteRepository
                .findByIdLogisticaSeparacaoLoteInAndEmpresaIdAndFilialId(loteIds, empresaId, filialId)
                .stream()
                .filter(l -> l.getStatus() != SeparacaoStatus.CANCELADA)
                .toList();
        if (!lotesAtivos.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Agendamento possui lote de separacao ativo (" + lotesAtivos.get(0).getCodigoLote()
                            + "); cancele o lote de separacao antes de cancelar o agendamento.");
        }
    }

    @Transactional(readOnly = true)
    public AgendamentoResponse consultar(Long id, Long empresaId, Long filialId) {
        return consultar(id, null, empresaId, filialId);
    }

    @Transactional(readOnly = true)
    public AgendamentoResponse consultar(Long id, Long sellerScopeUserId, Long empresaId, Long filialId) {
        LogisticaAgendamento ag = agendamentoRepository
                .findByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Agendamento nao encontrado."));
        if (sellerScopeUserId != null) {
            Venda venda = vendaRepository.findFirstByIdVendaAndEmpresaIdAndFilialId(ag.getVendaId(), empresaId, filialId)
                    .orElse(null);
            verificarEscopoVendedorVenda(venda, sellerScopeUserId);
        }
        return montarRespostaSimples(ag, empresaId, filialId);
    }

    @Transactional(readOnly = true)
    public PageResponse<AgendamentoResponse> listar(
            AgendamentoStatus status,
            ModalidadeEntrega modalidade,
            LocalDate dataInicio,
            LocalDate dataFim,
            Long vendaId,
            Long clienteId,
            Long regiaoId,
            String q,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        return listar(status, modalidade, dataInicio, dataFim, vendaId, clienteId, regiaoId, q,
                null, empresaId, filialId, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<AgendamentoResponse> listar(
            AgendamentoStatus status,
            ModalidadeEntrega modalidade,
            LocalDate dataInicio,
            LocalDate dataFim,
            Long vendaId,
            Long clienteId,
            Long regiaoId,
            String q,
            Long sellerScopeUserId,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Set<Long> vendasPermitidas = null;
        if (sellerScopeUserId != null) {
            vendasPermitidas = vendaRepository
                    .findByUsuarioIdUsuarioAndEmpresaIdAndFilialId(sellerScopeUserId, empresaId, filialId)
                    .stream().map(Venda::getIdVenda).collect(Collectors.toSet());
            if (vendasPermitidas.isEmpty()) {
                return PageResponse.from(Page.empty(pageable), a -> null);
            }
        }
        final Set<Long> vendaIdsEscopo = vendasPermitidas;
        Specification<LogisticaAgendamento> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                status != null ? (root, query, cb) -> cb.equal(root.get("status"), status) : null,
                modalidade != null ? (root, query, cb) -> cb.equal(root.get("modalidade"), modalidade) : null,
                TenantSpecificationUtils.dateBetween("dataAgendada", dataInicio, dataFim),
                vendaId != null ? (root, query, cb) -> cb.equal(root.get("vendaId"), vendaId) : null,
                vendaIdsEscopo != null ? (root, query, cb) -> root.get("vendaId").in(vendaIdsEscopo) : null,
                clienteId != null ? (root, query, cb) -> cb.equal(root.get("clienteId"), clienteId) : null,
                regiaoId != null ? (root, query, cb) -> cb.equal(root.get("regiaoId"), regiaoId) : null,
                TenantSpecificationUtils.textSearch(q, "codigoAgendamento", "codigoRetirada", "destinatarioNome"));

        Page<LogisticaAgendamento> page = agendamentoRepository.findAll(spec, pageable);
        List<LogisticaAgendamento> lista = page.getContent();
        if (lista.isEmpty()) {
            return PageResponse.from(page, a -> null);
        }
        Map<Long, AgendamentoResponse> enriquecidos = enriquecerEmLote(lista, Map.of(), empresaId, filialId);
        return PageResponse.from(page, ag -> enriquecidos.get(ag.getIdLogisticaAgendamento()));
    }

    @Transactional(readOnly = true)
    public List<CalendarioAgendamentoDiaResponse> calendario(
            LocalDate dataInicio,
            LocalDate dataFim,
            Long regiaoId,
            Long empresaId,
            Long filialId) {
        return calendario(dataInicio, dataFim, regiaoId, null, empresaId, filialId);
    }

    @Transactional(readOnly = true)
    public List<CalendarioAgendamentoDiaResponse> calendario(
            LocalDate dataInicio,
            LocalDate dataFim,
            Long regiaoId,
            Long sellerScopeUserId,
            Long empresaId,
            Long filialId) {
        LocalDate inicio = dataInicio != null ? dataInicio : LocalDate.now();
        LocalDate fim = dataFim != null ? dataFim : inicio.plusDays(13);
        if (fim.isBefore(inicio) || inicio.plusDays(45).isBefore(fim)) {
            throw new IllegalArgumentException("Intervalo do calendario deve ter entre 1 e 45 dias.");
        }

        List<LogisticaAgendamento> agendamentos = agendamentoRepository
                .findByEmpresaIdAndFilialIdAndDataAgendadaBetweenOrderByDataAgendadaAscCriadoEmAsc(
                        empresaId, filialId, inicio, fim);
        if (regiaoId != null) {
            agendamentos = agendamentos.stream()
                    .filter(a -> regiaoId.equals(a.getRegiaoId()))
                    .toList();
        }
        if (sellerScopeUserId != null) {
            Set<Long> minhasVendas = vendaRepository
                    .findByUsuarioIdUsuarioAndEmpresaIdAndFilialId(sellerScopeUserId, empresaId, filialId)
                    .stream().map(Venda::getIdVenda).collect(Collectors.toSet());
            agendamentos = agendamentos.stream()
                    .filter(a -> minhasVendas.contains(a.getVendaId()))
                    .toList();
        }
        Map<Long, AgendamentoResponse> enriquecidos = enriquecerEmLote(agendamentos, Map.of(), empresaId, filialId);
        Map<LocalDate, List<LogisticaAgendamento>> porDia = agendamentos.stream()
                .filter(a -> a.getDataAgendada() != null)
                .collect(Collectors.groupingBy(LogisticaAgendamento::getDataAgendada));

        List<LogisticaBloqueioCalendario> bloqueios = bloqueioRepository
                .findByEmpresaIdAndFilialIdAndDataBloqueioBetweenAndAtivoTrue(empresaId, filialId, inicio, fim);

        List<CalendarioAgendamentoDiaResponse> dias = new ArrayList<>();
        for (LocalDate d = inicio; !d.isAfter(fim); d = d.plusDays(1)) {
            String motivoBloqueio = resolverMotivoBloqueio(bloqueios, d, null, regiaoId);
            List<AgendamentoResponse> doDia = porDia.getOrDefault(d, List.of()).stream()
                    .map(a -> enriquecidos.get(a.getIdLogisticaAgendamento()))
                    .toList();
            dias.add(new CalendarioAgendamentoDiaResponse(d, motivoBloqueio != null, motivoBloqueio, doDia.size(), doDia));
        }
        return dias;
    }

    private Long alocarSlotCapacidade(
            Long empresaId,
            Long filialId,
            LocalDate data,
            Long janelaId,
            Long regiaoId,
            BigDecimal pesoPedido,
            BigDecimal volumePedido) {
        // Lock deterministico na janela previne corrida de insercao na primeira reserva do slot
        LogisticaJanelaAtendimento janela = janelaRepository
                .findLockedByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(janelaId, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Janela de atendimento #" + janelaId + " nao encontrada."));
        if (!janela.isAtivo()) {
            throw new IllegalStateException("Janela de atendimento inativa.");
        }

        List<LogisticaBloqueioCalendario> bloqueios = bloqueioRepository
                .findByEmpresaIdAndFilialIdAndDataBloqueioAndAtivoTrue(empresaId, filialId, data);
        String motivoBloqueio = resolverMotivoBloqueio(bloqueios, data, janelaId, regiaoId);
        if (motivoBloqueio != null) {
            throw new IllegalStateException("Data bloqueada para agendamento: " + motivoBloqueio);
        }

        long regiaoSlot = regiaoId != null && regiaoId > 0 ? regiaoId : 0L;
        LogisticaCapacidadeDia cap = lockOuCriarCapacidadeSlot(
                empresaId, filialId, new SlotKey(data, janelaId, regiaoSlot), janela);
        validarEIncrementarCapacidade(cap, janela, data, pesoPedido, volumePedido);
        return capacidadeDiaRepository.save(cap).getIdLogisticaCapacidadeDia();
    }

    private LogisticaCapacidadeDia lockOuCriarCapacidadeSlot(
            Long empresaId, Long filialId, SlotKey key, LogisticaJanelaAtendimento janela) {
        return capacidadeDiaRepository
                .findLockedByEmpresaIdAndFilialIdAndDataEntregaAndJanelaIdAndRegiaoId(
                        empresaId, filialId, key.data(), key.janelaId(), key.regiaoId())
                .orElseGet(() -> {
                    LogisticaCapacidadeDia novo = new LogisticaCapacidadeDia();
                    novo.setEmpresaId(empresaId);
                    novo.setFilialId(filialId);
                    novo.setDataEntrega(key.data());
                    novo.setJanelaId(key.janelaId());
                    novo.setRegiaoId(key.regiaoId());
                    novo.setCapacidadePedidos(janela.getCapacidadePedidos());
                    novo.setCapacidadePesoKg(janela.getCapacidadePesoKg());
                    novo.setCapacidadeVolumeM3(janela.getCapacidadeVolumeM3());
                    return capacidadeDiaRepository.save(novo);
                });
    }

    private void validarEIncrementarCapacidade(
            LogisticaCapacidadeDia cap,
            LogisticaJanelaAtendimento janela,
            LocalDate data,
            BigDecimal pesoPedido,
            BigDecimal volumePedido) {
        if (cap.isBloqueada()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Slot de capacidade bloqueado.");
        }
        if (cap.getPedidosAlocados() + 1 > cap.getCapacidadePedidos()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Capacidade de pedidos esgotada para a janela " + janela.getNome() + " em " + data + ".");
        }
        BigDecimal novoPeso = nvl(cap.getPesoAlocadoKg()).add(nvl(pesoPedido)).setScale(4, RoundingMode.HALF_UP);
        if (cap.getCapacidadePesoKg() != null && cap.getCapacidadePesoKg().signum() > 0
                && novoPeso.compareTo(cap.getCapacidadePesoKg()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Capacidade de peso (kg) excedida na janela " + janela.getNome() + " em " + data + ".");
        }
        BigDecimal novoVol = nvl(cap.getVolumeAlocadoM3()).add(nvl(volumePedido)).setScale(6, RoundingMode.HALF_UP);
        if (cap.getCapacidadeVolumeM3() != null && cap.getCapacidadeVolumeM3().signum() > 0
                && novoVol.compareTo(cap.getCapacidadeVolumeM3()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Capacidade de cubagem (m3) excedida na janela " + janela.getNome() + " em " + data + ".");
        }

        cap.setPedidosAlocados(cap.getPedidosAlocados() + 1);
        cap.setPesoAlocadoKg(novoPeso);
        cap.setVolumeAlocadoM3(novoVol);
    }

    private String resolverMotivoBloqueio(
            List<LogisticaBloqueioCalendario> bloqueios, LocalDate data, Long janelaId, Long regiaoId) {
        for (LogisticaBloqueioCalendario b : bloqueios) {
            if (!data.equals(b.getDataBloqueio()) || !b.isAtivo()) {
                continue;
            }
            boolean matchJanela = b.getJanelaId() == null || Objects.equals(b.getJanelaId(), janelaId);
            boolean matchRegiao = b.getRegiaoId() == null || Objects.equals(b.getRegiaoId(), regiaoId);
            if (matchJanela && matchRegiao) {
                return b.getMotivo();
            }
        }
        return null;
    }

    private AgendamentoResponse montarRespostaSimples(LogisticaAgendamento ag, Long empresaId, Long filialId) {
        List<LogisticaAgendamentoItem> itens = itemRepository
                .findByAgendamentoIdAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                        ag.getIdLogisticaAgendamento(), empresaId, filialId);
        return enriquecerRespostaUnica(ag, itens, List.of(toResumoModalidade(ag, itens)), empresaId, filialId);
    }

    private AgendamentoResponse montarRespostaComDesdobramentos(LogisticaAgendamento principal, Long empresaId, Long filialId) {
        String key = principal.getIdempotencyKey();
        List<LogisticaAgendamento> irmaos = agendamentoRepository
                .findByVendaIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmAsc(
                        principal.getVendaId(), empresaId, filialId, AgendamentoStatus.CANCELADO)
                .stream()
                .filter(a -> {
                    if (!Objects.equals(principal.getIdempotencyPayloadHash(), a.getIdempotencyPayloadHash())) {
                        return false;
                    }
                    if (key == null) {
                        return Objects.equals(principal.getIdLogisticaAgendamento(), a.getIdLogisticaAgendamento());
                    }
                    return key.equals(a.getIdempotencyKey())
                            || derivedSplitIdempotencyKey(key, a.getModalidade().name()).equals(a.getIdempotencyKey());
                })
                .toList();
        List<LogisticaAgendamento> lista = irmaos.isEmpty() ? List.of(principal) : irmaos;
        List<Long> ids = lista.stream().map(LogisticaAgendamento::getIdLogisticaAgendamento).toList();
        Map<Long, List<LogisticaAgendamentoItem>> itensMap = itemRepository
                .findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(ids, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(LogisticaAgendamentoItem::getAgendamentoId));
        List<AgendamentoResumoModalidade> desdobramentos = lista.stream()
                .map(a -> toResumoModalidade(a, itensMap.getOrDefault(a.getIdLogisticaAgendamento(), List.of())))
                .toList();
        return enriquecerRespostaUnica(
                principal,
                itensMap.getOrDefault(principal.getIdLogisticaAgendamento(), List.of()),
                desdobramentos,
                empresaId,
                filialId);
    }

    private AgendamentoResponse enriquecerRespostaUnica(
            LogisticaAgendamento ag,
            List<LogisticaAgendamentoItem> itens,
            List<AgendamentoResumoModalidade> desdobramentos,
            Long empresaId,
            Long filialId) {
        Map<Long, AgendamentoResponse> map = enriquecerEmLote(
                List.of(ag),
                Map.of(ag.getIdLogisticaAgendamento(), new EnrichedContext(itens, desdobramentos)),
                empresaId,
                filialId);
        return map.get(ag.getIdLogisticaAgendamento());
    }

    private Map<Long, AgendamentoResponse> enriquecerEmLote(
            List<LogisticaAgendamento> agendamentos,
            Map<Long, EnrichedContext> preloaded,
            Long empresaId,
            Long filialId) {
        if (agendamentos == null || agendamentos.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = agendamentos.stream().map(LogisticaAgendamento::getIdLogisticaAgendamento).toList();
        Map<Long, List<LogisticaAgendamentoItem>> itensMap = preloaded != null && !preloaded.isEmpty()
                ? Map.of()
                : itemRepository.findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                                ids, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaAgendamentoItem::getAgendamentoId));

        Set<Long> vendaIds = agendamentos.stream().map(LogisticaAgendamento::getVendaId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> janelaIds = agendamentos.stream().map(LogisticaAgendamento::getJanelaId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> regiaoIds = agendamentos.stream().map(LogisticaAgendamento::getRegiaoId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, String> numeroVendaPorId = vendaIds.isEmpty()
                ? Map.of()
                : vendaRepository.findByIdVendaInAndEmpresaIdAndFilialId(vendaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(
                                Venda::getIdVenda,
                                v -> v.getNumeroVenda() != null ? v.getNumeroVenda() : "#" + v.getIdVenda(),
                                (a, b) -> a));
        Map<Long, String> janelaNomePorId = janelaIds.isEmpty()
                ? Map.of()
                : janelaRepository.findByIdLogisticaJanelaAtendimentoInAndEmpresaIdAndFilialId(janelaIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(
                                LogisticaJanelaAtendimento::getIdLogisticaJanelaAtendimento,
                                LogisticaJanelaAtendimento::getNome,
                                (a, b) -> a));
        Map<Long, String> regiaoNomePorId = regiaoIds.isEmpty()
                ? Map.of()
                : regiaoRepository.findByIdLogisticaRegiaoEntregaInAndEmpresaIdAndFilialId(regiaoIds, empresaId, filialId)
                        .stream().collect(Collectors.toMap(
                                LogisticaRegiaoEntrega::getIdLogisticaRegiaoEntrega,
                                LogisticaRegiaoEntrega::getNome,
                                (a, b) -> a));

        Map<Long, AgendamentoResponse> result = new LinkedHashMap<>();
        for (LogisticaAgendamento ag : agendamentos) {
            EnrichedContext ctx = preloaded != null ? preloaded.get(ag.getIdLogisticaAgendamento()) : null;
            List<LogisticaAgendamentoItem> itens = ctx != null
                    ? ctx.itens()
                    : itensMap.getOrDefault(ag.getIdLogisticaAgendamento(), List.of());
            List<AgendamentoResumoModalidade> desd = ctx != null
                    ? ctx.desdobramentos()
                    : List.of(toResumoModalidade(ag, itens));
            result.put(ag.getIdLogisticaAgendamento(), AgendamentoResponse.from(
                    ag,
                    itens,
                    desd,
                    ag.getVendaId() != null ? numeroVendaPorId.get(ag.getVendaId()) : null,
                    ag.getJanelaId() != null ? janelaNomePorId.get(ag.getJanelaId()) : null,
                    ag.getRegiaoId() != null ? regiaoNomePorId.get(ag.getRegiaoId()) : null));
        }
        return result;
    }

    private AgendamentoResumoModalidade toResumoModalidade(
            LogisticaAgendamento ag, List<LogisticaAgendamentoItem> itens) {
        return new AgendamentoResumoModalidade(
                ag.getIdLogisticaAgendamento(),
                ag.getCodigoAgendamento(),
                ag.getModalidade(),
                ag.getStatus(),
                ag.getDataAgendada(),
                ag.getCodigoRetirada(),
                ag.getPesoTotalKg(),
                ag.getVolumeTotalM3(),
                itens.stream().map(AgendamentoItemResponse::from).toList());
    }

    private Map<Long, BigDecimal> combinarComprometido(
            Map<Long, BigDecimal> agImediataV32,
            Map<Long, BigDecimal> agOutrasV32,
            Map<Long, BigDecimal> entregueNoAto,
            Map<Long, BigDecimal> agV27) {
        Set<Long> pids = new TreeSet<>();
        pids.addAll(agImediataV32.keySet());
        pids.addAll(agOutrasV32.keySet());
        pids.addAll(entregueNoAto.keySet());
        pids.addAll(agV27.keySet());
        Map<Long, BigDecimal> combinado = new LinkedHashMap<>();
        for (Long pid : pids) {
            BigDecimal imediata = nvl(agImediataV32.get(pid)).max(nvl(entregueNoAto.get(pid)));
            BigDecimal total = imediata.add(nvl(agOutrasV32.get(pid))).add(nvl(agV27.get(pid)))
                    .setScale(4, RoundingMode.HALF_UP);
            combinado.put(pid, total);
        }
        return combinado;
    }

    private PedidoPendenteAgendamentoResponse toPedidoPendente(
            Venda v,
            Cliente cliente,
            List<ProdutoVenda> itensVenda,
            Endereco endereco,
            Map<Long, BigDecimal> comprometidoPorProd) {
        List<ItemPendenteAgendamentoResponse> itensPendentes = new ArrayList<>();
        BigDecimal saldoTotal = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        for (ProdutoVenda pv : itensVenda) {
            if (pv.getProduto() == null) continue;
            Long pid = pv.getProduto().getIdProduto();
            BigDecimal vendido = nvl(pv.getQuantidade()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal agendado = nvl(comprometidoPorProd.get(pid)).setScale(4, RoundingMode.HALF_UP);
            BigDecimal saldo = vendido.subtract(agendado).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            saldoTotal = saldoTotal.add(saldo);
            itensPendentes.add(new ItemPendenteAgendamentoResponse(
                    pid,
                    pv.getProduto().getDescricao(),
                    pv.getUnidadeVenda() != null ? pv.getUnidadeVenda() : "UN",
                    vendido,
                    agendado,
                    saldo));
        }
        return new PedidoPendenteAgendamentoResponse(
                v.getIdVenda(),
                v.getNumeroVenda(),
                cliente != null ? cliente.getIdCliente() : null,
                cliente != null ? cliente.getNomeRazao() : null,
                v.getStatusOperacional() != null ? v.getStatusOperacional().name() : null,
                v.isEstoqueMovimentado(),
                v.getDataVenda(),
                saldoTotal,
                itensPendentes,
                v.getValorTotal(),
                v.getValorFrete(),
                v.getEnderecoEntregaId(),
                formatarEndereco(endereco),
                endereco != null ? endereco.getRegiaoEntregaId() : null,
                v.getObservacaoEntrega());
    }

    private void verificarEscopoVendedorVenda(Venda venda, Long sellerScopeUserId) {
        if (sellerScopeUserId == null || venda == null) {
            return;
        }
        Long ownerId = venda.getUsuario() != null ? venda.getUsuario().getIdUsuario() : null;
        if (!sellerScopeUserId.equals(ownerId)) {
            throw new AccessDeniedException("Vendedor nao possui acesso a venda de outro usuario.");
        }
    }

    private String derivedSplitIdempotencyKey(String baseKey, String modalidade) {
        String candidate = baseKey + "#" + modalidade;
        if (candidate.length() <= 128) {
            return candidate;
        }
        return "SPL-" + sha256Hex(candidate).substring(0, 60);
    }

    private String formatarEndereco(Endereco e) {
        if (e == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        if (e.getLogradouro() != null) sb.append(e.getLogradouro());
        if (e.getNumero() != null) sb.append(", ").append(e.getNumero());
        if (e.getBairro() != null) sb.append(" - ").append(e.getBairro());
        if (e.getCidade() != null) sb.append(", ").append(e.getCidade());
        if (e.getUf() != null) sb.append("/").append(e.getUf());
        if (e.getCep() != null) sb.append(" CEP ").append(e.getCep());
        return sb.toString();
    }

    private String gerarCodigoAgendamento(ModalidadeEntrega mod) {
        String prefix = switch (mod) {
            case RETIRADA_IMEDIATA -> "AGI-";
            case RETIRADA_EXPEDICAO -> "AGE-";
            case ENTREGA_DOMICILIO -> "AGD-";
        };
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
    }

    private String gerarCodigoRetirada() {
        return "RET-" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String normalizeIdempotencyKey(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 128) {
            throw new IllegalArgumentException("Idempotency-Key excede 128 caracteres.");
        }
        return trimmed;
    }

    private String agendamentoPayloadHash(CriarAgendamentoRequest req) {
        StringBuilder sb = new StringBuilder()
                .append(req.vendaId()).append('|')
                .append(req.modalidade()).append('|')
                .append(req.dataAgendada()).append('|')
                .append(req.janelaId()).append('|')
                .append(req.regiaoId()).append('|')
                .append(req.rotaId()).append('|')
                .append(req.enderecoEntregaId());
        for (AgendamentoItemRequest item : req.itens()) {
            sb.append('|').append(item.produtoId())
                    .append(':').append(item.quantidade().stripTrailingZeros())
                    .append(':').append(item.modalidade());
        }
        try {
            return sha256Hex(sb.toString());
        } catch (IllegalStateException ex) {
            throw ex;
        }
    }

    private String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel", ex);
        }
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String trimOrNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private String defaultStr(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v.trim();
    }

    private record SlotKey(LocalDate data, Long janelaId, Long regiaoId) implements Comparable<SlotKey> {
        private static final Comparator<SlotKey> ORDER = Comparator
                .comparing(SlotKey::data)
                .thenComparing(SlotKey::janelaId)
                .thenComparing(SlotKey::regiaoId);

        @Override
        public int compareTo(SlotKey other) {
            return ORDER.compare(this, other);
        }
    }

    private record EnrichedContext(
            List<LogisticaAgendamentoItem> itens,
            List<AgendamentoResumoModalidade> desdobramentos) {
    }

    private record ItemResolvido(
            Produto produto,
            String unidade,
            ModalidadeEntrega modalidade,
            BigDecimal quantidade,
            BigDecimal pesoTotalKg,
            BigDecimal volumeTotalM3) {
    }
}
