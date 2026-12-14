package com.apexgestor.comercial.entrega;

import Model.ModalidadeEntrega;
import Model.ProdutoVenda;
import Model.Venda;
import Model.VendaStatus;
import Repository.ClienteRepository;
import Repository.ProdutoRepository;
import Repository.VendaRepository;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.entrega.EntregaDtos.CancelarEntregaRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.ConfirmarEntregaRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.CriarEntregaRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.DespacharEntregaRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.EntregaItemRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.EntregaPedidoResponse;
import com.apexgestor.comercial.entrega.EntregaDtos.ItemConfirmadoRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.RegistrarOcorrenciaRequest;
import com.apexgestor.comercial.orcamento.OrcamentoComercialRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItem;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItemRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimento;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimentoRepository;
import com.apexgestor.logistica.custodia.TipoMovimentoCustodia;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EntregaPedidoService {

    private final EntregaPedidoRepository pedidoRepository;
    private final EntregaPedidoItemRepository itemRepository;
    private final EntregaOcorrenciaRepository ocorrenciaRepository;
    private final EntregaIntegracaoHook integracaoHook;
    private final ComercialTenantSupport tenantSupport;
    private final VendaRepository vendaRepository;
    private final OrcamentoComercialRepository orcamentoRepository;
    private final ClienteRepository clienteRepository;
    private final ProdutoRepository produtoRepository;
    private final LogisticaAgendamentoRepository logisticaAgendamentoRepository;
    private final LogisticaAgendamentoItemRepository logisticaAgendamentoItemRepository;
    private final LogisticaCustodiaMovimentoRepository custodiaMovimentoRepository;

    public EntregaPedidoService(
            EntregaPedidoRepository pedidoRepository,
            EntregaPedidoItemRepository itemRepository,
            EntregaOcorrenciaRepository ocorrenciaRepository,
            EntregaIntegracaoHook integracaoHook,
            ComercialTenantSupport tenantSupport,
            VendaRepository vendaRepository,
            OrcamentoComercialRepository orcamentoRepository,
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository) {
        this(pedidoRepository, itemRepository, ocorrenciaRepository, integracaoHook, tenantSupport,
                vendaRepository, orcamentoRepository, clienteRepository, produtoRepository, null, null, null);
    }

    @Autowired
    public EntregaPedidoService(
            EntregaPedidoRepository pedidoRepository,
            EntregaPedidoItemRepository itemRepository,
            EntregaOcorrenciaRepository ocorrenciaRepository,
            EntregaIntegracaoHook integracaoHook,
            ComercialTenantSupport tenantSupport,
            VendaRepository vendaRepository,
            OrcamentoComercialRepository orcamentoRepository,
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository,
            ObjectProvider<LogisticaAgendamentoRepository> logisticaAgendamentoProvider,
            ObjectProvider<LogisticaAgendamentoItemRepository> logisticaAgendamentoItemProvider,
            ObjectProvider<LogisticaCustodiaMovimentoRepository> custodiaMovimentoProvider) {
        this.pedidoRepository = pedidoRepository;
        this.itemRepository = itemRepository;
        this.ocorrenciaRepository = ocorrenciaRepository;
        this.integracaoHook = integracaoHook;
        this.tenantSupport = tenantSupport;
        this.vendaRepository = vendaRepository;
        this.orcamentoRepository = orcamentoRepository;
        this.clienteRepository = clienteRepository;
        this.produtoRepository = produtoRepository;
        this.logisticaAgendamentoRepository = logisticaAgendamentoProvider == null
                ? null : logisticaAgendamentoProvider.getIfAvailable();
        this.logisticaAgendamentoItemRepository = logisticaAgendamentoItemProvider == null
                ? null : logisticaAgendamentoItemProvider.getIfAvailable();
        this.custodiaMovimentoRepository = custodiaMovimentoProvider == null
                ? null : custodiaMovimentoProvider.getIfAvailable();
    }

    @Transactional
    public EntregaPedidoResponse criarEntrega(
            CriarEntregaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<EntregaPedido> existing = pedidoRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    request.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                return toResponse(existing.get());
            }
        }

        Venda venda = validarReferenciasTenant(request, empresaId, filialId);
        validarTetoQuantidadesVenda(venda, request.itens(), empresaId, filialId);

        BigDecimal totalItens = BigDecimal.ZERO;
        List<EntregaPedidoItem> itens = new ArrayList<>(request.itens().size());
        for (EntregaItemRequest itemReq : request.itens()) {
            if (itemReq.produtoId() != null) {
                produtoRepository.findFirstByIdProdutoAndEmpresaIdAndFilialId(itemReq.produtoId(), empresaId, filialId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Produto #" + itemReq.produtoId() + " nao encontrado no escopo da empresa/filial."));
            }
            BigDecimal qtd = itemReq.quantidade().setScale(4, RoundingMode.HALF_UP);
            totalItens = totalItens.add(qtd);

            EntregaPedidoItem item = new EntregaPedidoItem();
            item.setEmpresaId(empresaId);
            item.setFilialId(filialId);
            item.setProdutoId(itemReq.produtoId());
            item.setDescricaoItem(itemReq.descricaoItem().trim());
            item.setUnidadeMedida(itemReq.unidadeMedida() != null && !itemReq.unidadeMedida().isBlank()
                    ? itemReq.unidadeMedida().trim().toUpperCase(Locale.ROOT)
                    : "UN");
            item.setQuantidade(qtd);
            item.setQuantidadeEntregue(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
            itens.add(item);
        }

        EntregaPedido pedido = new EntregaPedido();
        pedido.setEmpresaId(empresaId);
        pedido.setFilialId(filialId);
        pedido.setVendaId(request.vendaId());
        pedido.setOrcamentoId(request.orcamentoId());
        pedido.setClienteId(request.clienteId());
        pedido.setCodigoRastreio(gerarCodigoRastreio());
        pedido.setDestinatarioNome(request.destinatarioNome().trim());
        pedido.setDestinatarioTelefone(trimOrNull(request.destinatarioTelefone()));
        pedido.setEndereco(request.endereco().trim());
        pedido.setCidade(trimOrNull(request.cidade()));
        pedido.setUf(request.uf() != null ? request.uf().trim().toUpperCase(Locale.ROOT) : null);
        pedido.setCep(trimOrNull(request.cep()));
        pedido.setPrazo(request.prazo());
        pedido.setResponsavel(trimOrNull(request.responsavel()));
        pedido.setRotaCodigo(trimOrNull(request.rotaCodigo()));
        pedido.setStatus(EntregaStatus.PENDENTE);
        pedido.setQuantidadeTotalItens(totalItens.setScale(4, RoundingMode.HALF_UP));
        pedido.setIdempotencyKey(trimOrNull(request.idempotencyKey()));
        pedido.setCriadoPor(userLogin);

        EntregaPedido saved = pedidoRepository.save(pedido);
        for (EntregaPedidoItem item : itens) {
            item.setEntregaId(saved.getIdEntregaPedido());
        }
        List<EntregaPedidoItem> savedItens = itemRepository.saveAll(itens);

        tenantSupport.audit(
                "ENTREGA_CRIADA",
                "EntregaPedido",
                saved.getIdEntregaPedido(),
                null,
                "rastreio=" + saved.getCodigoRastreio() + ";vendaId=" + saved.getVendaId()
                        + ";qtdTotal=" + saved.getQuantidadeTotalItens(),
                httpRequest,
                "Criacao de pedido de entrega.");
        return EntregaPedidoResponse.from(saved, savedItens, List.of());
    }

    @Transactional
    public EntregaPedidoResponse despacharRota(
            Long id,
            DespacharEntregaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        return despacharRota(id, request, empresaId, filialId, userLogin, httpRequest, null);
    }

    @Transactional
    public EntregaPedidoResponse despacharRota(
            Long id,
            DespacharEntregaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest,
            String idempotencyKey) {
        EntregaPedido pedido = findLockedScoped(id, empresaId, filialId);
        String keyNorm = trimOrNull(idempotencyKey);
        if (keyNorm != null && keyNorm.equals(pedido.getDespachoIdempotencyKey())) {
            return toResponse(pedido);
        }
        if (pedido.getStatus() != EntregaStatus.PENDENTE && pedido.getStatus() != EntregaStatus.OCORRENCIA) {
            throw new IllegalStateException("Apenas entregas PENDENTE ou com OCORRENCIA podem entrar em rota.");
        }

        String anterior = pedido.getStatus().name();
        pedido.setStatus(EntregaStatus.EM_ROTA);
        pedido.setResponsavel(request.responsavel().trim());
        pedido.setVeiculoPlaca(trimOrNull(request.veiculoPlaca()));
        pedido.setRotaCodigo(trimOrNull(request.rotaCodigo()));
        pedido.setDespachadoEm(LocalDateTime.now());
        if (keyNorm != null) {
            pedido.setDespachoIdempotencyKey(keyNorm);
        }
        EntregaPedido saved = pedidoRepository.save(pedido);

        registrarOcorrenciaInterna(
                saved,
                EntregaOcorrenciaTipo.DESPACHO,
                request.observacao() != null && !request.observacao().isBlank()
                        ? request.observacao().trim()
                        : "Pedido despachado em rota para " + saved.getResponsavel(),
                null,
                null,
                null,
                userLogin);

        List<EntregaPedidoItem> itens = itemRepository
                .findByEntregaIdAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(id, empresaId, filialId);
        integracaoHook.onEntregaDespachada(saved, itens);

        tenantSupport.audit(
                "ENTREGA_DESPACHADA",
                "EntregaPedido",
                saved.getIdEntregaPedido(),
                anterior,
                "status=EM_ROTA;responsavel=" + saved.getResponsavel() + ";rota=" + saved.getRotaCodigo(),
                httpRequest,
                "Despacho de entrega em rota.");
        return toResponse(saved);
    }

    @Transactional
    public EntregaPedidoResponse registrarOcorrencia(
            Long id,
            RegistrarOcorrenciaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        EntregaPedido pedido = findLockedScoped(id, empresaId, filialId);
        if (pedido.getStatus() == EntregaStatus.ENTREGUE || pedido.getStatus() == EntregaStatus.CANCELADA) {
            throw new IllegalStateException("Nao e possivel registrar ocorrencia em entrega " + pedido.getStatus());
        }

        String anterior = pedido.getStatus().name();
        if (request.novoPrazo() != null) {
            pedido.setPrazo(request.novoPrazo());
        }
        pedido.setStatus(EntregaStatus.OCORRENCIA);
        EntregaPedido saved = pedidoRepository.save(pedido);

        registrarOcorrenciaInterna(
                saved,
                request.tipo(),
                request.descricao().trim(),
                request.quantidadeAfetada(),
                request.latitude(),
                request.longitude(),
                userLogin);

        tenantSupport.audit(
                "ENTREGA_OCORRENCIA",
                "EntregaPedido",
                saved.getIdEntregaPedido(),
                anterior,
                "tipo=" + request.tipo() + ";descricao=" + request.descricao().trim(),
                httpRequest,
                "Registro de ocorrencia na entrega.");
        return toResponse(saved);
    }

    @Transactional
    public EntregaPedidoResponse confirmarEntrega(
            Long id,
            ConfirmarEntregaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        return confirmarEntrega(id, request, empresaId, filialId, userLogin, httpRequest, null);
    }

    @Transactional
    public EntregaPedidoResponse confirmarEntrega(
            Long id,
            ConfirmarEntregaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest,
            String idempotencyKey) {
        EntregaPedido pedido = findLockedScoped(id, empresaId, filialId);
        String keyNorm = trimOrNull(idempotencyKey);
        if (keyNorm != null && (keyNorm.equals(pedido.getConfirmacaoIdempotencyKey())
                || ocorrenciaRepository.findByEntregaIdAndEmpresaIdAndFilialIdAndIdempotencyKey(
                        id, empresaId, filialId, keyNorm).isPresent())) {
            return toResponse(pedido);
        }
        if (pedido.getStatus() == EntregaStatus.ENTREGUE) {
            return toResponse(pedido);
        }
        if (pedido.getStatus() == EntregaStatus.CANCELADA) {
            throw new IllegalStateException("Entrega cancelada nao pode ser confirmada.");
        }

        List<EntregaPedidoItem> itens = itemRepository
                .findByEntregaIdAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(id, empresaId, filialId);
        BigDecimal qtdConfirmadaNestaOperacao = BigDecimal.ZERO;

        if (request.itensEntregues() == null || request.itensEntregues().isEmpty()) {
            for (EntregaPedidoItem item : itens) {
                BigDecimal restante = nvl(item.getQuantidade()).subtract(nvl(item.getQuantidadeEntregue()))
                        .max(BigDecimal.ZERO);
                qtdConfirmadaNestaOperacao = qtdConfirmadaNestaOperacao.add(restante);
                item.setQuantidadeEntregue(item.getQuantidade());
            }
        } else {
            for (ItemConfirmadoRequest ic : request.itensEntregues()) {
                EntregaPedidoItem alvo = itens.stream()
                        .filter(i -> (ic.entregaItemId() != null && ic.entregaItemId().equals(i.getIdEntregaPedidoItem()))
                                || (ic.entregaItemId() == null && ic.produtoId() != null && ic.produtoId().equals(i.getProdutoId())))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Item nao pertence ao pedido de entrega #" + id + "."));
                BigDecimal qtdAgora = ic.quantidadeEntregue().setScale(4, RoundingMode.HALF_UP);
                BigDecimal acumulado = nvl(alvo.getQuantidadeEntregue()).add(qtdAgora).setScale(4, RoundingMode.HALF_UP);
                if (acumulado.compareTo(nvl(alvo.getQuantidade())) > 0) {
                    throw new IllegalArgumentException(
                            "Quantidade entregue (" + acumulado + ") excede a quantidade prevista ("
                                    + alvo.getQuantidade() + ") para o item " + alvo.getDescricaoItem() + ".");
                }
                alvo.setQuantidadeEntregue(acumulado);
                qtdConfirmadaNestaOperacao = qtdConfirmadaNestaOperacao.add(qtdAgora);
            }
        }
        itemRepository.saveAll(itens);

        boolean entregaIntegral = itens.stream()
                .allMatch(i -> nvl(i.getQuantidadeEntregue()).compareTo(nvl(i.getQuantidade())) >= 0);

        String anterior = pedido.getStatus().name();
        pedido.setStatus(entregaIntegral ? EntregaStatus.ENTREGUE : EntregaStatus.OCORRENCIA);
        pedido.setRecebedorNome(request.recebedorNome().trim());
        pedido.setRecebedorDocumento(trimOrNull(request.recebedorDocumento()));
        pedido.setComprovanteUrl(trimOrNull(request.comprovanteUrl()));
        if (entregaIntegral) {
            pedido.setEntregueEm(LocalDateTime.now());
        }
        if (keyNorm != null) {
            pedido.setConfirmacaoIdempotencyKey(keyNorm);
        }
        EntregaPedido saved = pedidoRepository.save(pedido);

        registrarOcorrenciaInterna(
                saved,
                entregaIntegral ? EntregaOcorrenciaTipo.ENTREGUE : EntregaOcorrenciaTipo.ENTREGA_PARCIAL,
                request.observacao() != null && !request.observacao().isBlank()
                        ? request.observacao().trim()
                        : (entregaIntegral ? "Entregue para " : "Entrega parcial para ") + saved.getRecebedorNome(),
                qtdConfirmadaNestaOperacao.setScale(4, RoundingMode.HALF_UP),
                null,
                null,
                keyNorm,
                userLogin);

        if (entregaIntegral) {
            integracaoHook.onEntregaConcluida(saved, itens);
        }

        tenantSupport.audit(
                entregaIntegral ? "ENTREGA_CONFIRMADA" : "ENTREGA_PARCIAL_CONFIRMADA",
                "EntregaPedido",
                saved.getIdEntregaPedido(),
                anterior,
                "status=" + saved.getStatus() + ";recebedor=" + saved.getRecebedorNome(),
                httpRequest,
                "Confirmacao de entrega com comprovante.");
        return toResponse(saved);
    }

    @Transactional
    public EntregaPedidoResponse cancelarEntrega(
            Long id,
            CancelarEntregaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        return cancelarEntrega(id, request, empresaId, filialId, userLogin, httpRequest, null);
    }

    @Transactional
    public EntregaPedidoResponse cancelarEntrega(
            Long id,
            CancelarEntregaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest,
            String idempotencyKey) {
        EntregaPedido pedido = findLockedScoped(id, empresaId, filialId);
        String keyNorm = trimOrNull(idempotencyKey);
        if (keyNorm != null && keyNorm.equals(pedido.getCancelamentoIdempotencyKey())) {
            return toResponse(pedido);
        }
        if (pedido.getStatus() == EntregaStatus.CANCELADA) {
            return toResponse(pedido);
        }
        if (pedido.getStatus() == EntregaStatus.ENTREGUE) {
            throw new IllegalStateException("Entrega ja concluida nao pode ser cancelada.");
        }

        String anterior = pedido.getStatus().name();
        pedido.setStatus(EntregaStatus.CANCELADA);
        pedido.setCanceladoEm(LocalDateTime.now());
        if (keyNorm != null) {
            pedido.setCancelamentoIdempotencyKey(keyNorm);
        }
        EntregaPedido saved = pedidoRepository.save(pedido);

        registrarOcorrenciaInterna(
                saved,
                EntregaOcorrenciaTipo.CANCELAMENTO,
                request.motivo().trim(),
                null,
                null,
                null,
                userLogin);

        List<EntregaPedidoItem> itens = itemRepository
                .findByEntregaIdAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(id, empresaId, filialId);
        integracaoHook.onEntregaCancelada(saved, itens);

        tenantSupport.audit(
                "ENTREGA_CANCELADA",
                "EntregaPedido",
                saved.getIdEntregaPedido(),
                anterior,
                "status=CANCELADA;motivo=" + request.motivo().trim(),
                httpRequest,
                "Cancelamento de entrega.");
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public EntregaPedidoResponse consultar(Long id, Long empresaId, Long filialId) {
        return toResponse(findScoped(id, empresaId, filialId));
    }

    @Transactional(readOnly = true)
    public EntregaPedidoResponse consultarPorRastreio(String codigoRastreio, Long empresaId, Long filialId) {
        EntregaPedido pedido = pedidoRepository
                .findByCodigoRastreioAndEmpresaIdAndFilialId(codigoRastreio.trim(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Entrega nao encontrada para o codigo de rastreio."));
        return toResponse(pedido);
    }

    @Transactional(readOnly = true)
    public PageResponse<EntregaPedidoResponse> listar(
            EntregaStatus status,
            LocalDateTime prazoInicio,
            LocalDateTime prazoFim,
            String rotaCodigo,
            String responsavel,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Specification<EntregaPedido> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("empresaId"), empresaId));
            predicates.add(cb.equal(root.get("filialId"), filialId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (prazoInicio != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("prazo"), prazoInicio));
            }
            if (prazoFim != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("prazo"), prazoFim));
            }
            if (rotaCodigo != null && !rotaCodigo.isBlank()) {
                predicates.add(cb.equal(
                        cb.lower(cb.coalesce(root.get("rotaCodigo"), "")),
                        rotaCodigo.trim().toLowerCase(Locale.ROOT)));
            }
            if (responsavel != null && !responsavel.isBlank()) {
                String pattern = "%" + responsavel.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(cb.coalesce(root.get("responsavel"), "")), pattern));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<EntregaPedido> page = pedidoRepository.findAll(spec, pageable);
        List<Long> entregaIds = page.getContent().stream().map(EntregaPedido::getIdEntregaPedido).toList();
        if (entregaIds.isEmpty()) {
            return PageResponse.from(page, p -> EntregaPedidoResponse.from(p, List.of(), List.of()));
        }
        Map<Long, List<EntregaPedidoItem>> itensMap = itemRepository
                .findByEntregaIdInAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(entregaIds, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(EntregaPedidoItem::getEntregaId));
        Map<Long, List<EntregaOcorrencia>> ocorrMap = ocorrenciaRepository
                .findByEntregaIdInAndEmpresaIdAndFilialIdOrderByOcorridoEmAsc(entregaIds, empresaId, filialId)
                .stream().collect(Collectors.groupingBy(EntregaOcorrencia::getEntregaId));
        return PageResponse.from(page, p -> EntregaPedidoResponse.from(
                p,
                itensMap.getOrDefault(p.getIdEntregaPedido(), List.of()),
                ocorrMap.getOrDefault(p.getIdEntregaPedido(), List.of())));
    }

    private Venda validarReferenciasTenant(CriarEntregaRequest request, Long empresaId, Long filialId) {
        Venda venda = vendaRepository.findLockedByIdVendaAndEmpresaIdAndFilialId(request.vendaId(), empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Venda #" + request.vendaId() + " nao encontrada no escopo da empresa/filial."));
        Hibernate.initialize(venda.getItens());
        if (venda.getStatusOperacional() == VendaStatus.CANCELADA
                || venda.getStatusOperacional() == VendaStatus.DEVOLVIDA
                || venda.getStatusOperacional() == VendaStatus.TROCA_TOTAL) {
            throw new IllegalStateException("Venda em status " + venda.getStatusOperacional() + " nao permite entrega.");
        }
        if (request.orcamentoId() != null) {
            orcamentoRepository.findByIdOrcamentoComercialAndEmpresaIdAndFilialId(
                    request.orcamentoId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Orcamento #" + request.orcamentoId() + " nao encontrado no escopo da empresa/filial."));
        }
        if (request.clienteId() != null) {
            clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(request.clienteId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Cliente #" + request.clienteId() + " nao encontrado no escopo da empresa/filial."));
        }
        return venda;
    }

    private void validarTetoQuantidadesVenda(
            Venda venda, List<EntregaItemRequest> solicitados, Long empresaId, Long filialId) {
        if (venda.getItens() == null || venda.getItens().isEmpty()) {
            return;
        }
        Map<Long, BigDecimal> vendidoPorProduto = new LinkedHashMap<>();
        BigDecimal totalVendido = BigDecimal.ZERO;
        for (ProdutoVenda pv : venda.getItens()) {
            BigDecimal q = nvl(pv.getQuantidade()).setScale(4, RoundingMode.HALF_UP);
            totalVendido = totalVendido.add(q);
            if (pv.getProduto() != null && pv.getProduto().getIdProduto() != null) {
                vendidoPorProduto.merge(pv.getProduto().getIdProduto(), q, BigDecimal::add);
            }
        }

        List<EntregaPedido> existentes = pedidoRepository.findByVendaIdAndEmpresaIdAndFilialIdAndStatusNot(
                venda.getIdVenda(), empresaId, filialId, EntregaStatus.CANCELADA);
        Map<Long, BigDecimal> agendadoPorProduto = new LinkedHashMap<>();
        BigDecimal totalAgendadoV27SemProduto = BigDecimal.ZERO;
        if (!existentes.isEmpty()) {
            List<Long> ids = existentes.stream().map(EntregaPedido::getIdEntregaPedido).toList();
            List<EntregaPedidoItem> itensExistentes = itemRepository
                    .findByEntregaIdInAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(ids, empresaId, filialId);
            for (EntregaPedidoItem item : itensExistentes) {
                BigDecimal q = nvl(item.getQuantidade()).setScale(4, RoundingMode.HALF_UP);
                if (item.getProdutoId() != null) {
                    agendadoPorProduto.merge(item.getProdutoId(), q, BigDecimal::add);
                } else {
                    totalAgendadoV27SemProduto = totalAgendadoV27SemProduto.add(q);
                }
            }
        }

        // Reconcilia teto unificado com agendamentos V32 ativos e entregas diretas no caixa (sem dupla deducao)
        Map<Long, BigDecimal> agImediataV32 = new LinkedHashMap<>();
        Map<Long, BigDecimal> agOutrasV32 = new LinkedHashMap<>();
        if (logisticaAgendamentoRepository != null && logisticaAgendamentoItemRepository != null) {
            List<LogisticaAgendamento> agsV32 = logisticaAgendamentoRepository
                    .findByVendaIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmAsc(
                            venda.getIdVenda(), empresaId, filialId, AgendamentoStatus.CANCELADO);
            if (!agsV32.isEmpty()) {
                List<Long> agIds = agsV32.stream().map(LogisticaAgendamento::getIdLogisticaAgendamento).toList();
                for (LogisticaAgendamentoItem ai : logisticaAgendamentoItemRepository
                        .findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                                agIds, empresaId, filialId)) {
                    Map<Long, BigDecimal> target = ai.getModalidade() == ModalidadeEntrega.RETIRADA_IMEDIATA
                            ? agImediataV32 : agOutrasV32;
                    target.merge(ai.getProdutoId(), nvl(ai.getQuantidadeSolicitada()), BigDecimal::add);
                }
            }
        }
        Map<Long, BigDecimal> entregueNoAto = new LinkedHashMap<>();
        if (custodiaMovimentoRepository != null) {
            for (LogisticaCustodiaMovimento mov : custodiaMovimentoRepository
                    .findByVendaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(venda.getIdVenda(), empresaId, filialId)) {
                if (mov.getTipoMovimento() == TipoMovimentoCustodia.ENTREGUE_NO_ATO && mov.getProdutoId() != null) {
                    entregueNoAto.merge(mov.getProdutoId(), nvl(mov.getQuantidade()), BigDecimal::add);
                }
            }
        }
        Set<Long> pidsComprometidos = new TreeSet<>(agendadoPorProduto.keySet());
        pidsComprometidos.addAll(agImediataV32.keySet());
        pidsComprometidos.addAll(agOutrasV32.keySet());
        pidsComprometidos.addAll(entregueNoAto.keySet());
        Map<Long, BigDecimal> comprometidoTotalPorProduto = new LinkedHashMap<>();
        BigDecimal totalComprometido = totalAgendadoV27SemProduto;
        for (Long pid : pidsComprometidos) {
            BigDecimal v32 = nvl(agImediataV32.get(pid)).max(nvl(entregueNoAto.get(pid)))
                    .add(nvl(agOutrasV32.get(pid)));
            BigDecimal totProd = nvl(agendadoPorProduto.get(pid)).add(v32).setScale(4, RoundingMode.HALF_UP);
            comprometidoTotalPorProduto.put(pid, totProd);
            totalComprometido = totalComprometido.add(totProd);
        }

        BigDecimal totalNovo = BigDecimal.ZERO;
        Map<Long, BigDecimal> novoPorProduto = new LinkedHashMap<>();
        for (EntregaItemRequest reqItem : solicitados) {
            BigDecimal q = reqItem.quantidade().setScale(4, RoundingMode.HALF_UP);
            totalNovo = totalNovo.add(q);
            if (reqItem.produtoId() != null) {
                if (!vendidoPorProduto.containsKey(reqItem.produtoId())) {
                    throw new IllegalArgumentException(
                            "Produto #" + reqItem.produtoId() + " nao pertence a venda #" + venda.getIdVenda() + ".");
                }
                novoPorProduto.merge(reqItem.produtoId(), q, BigDecimal::add);
            }
        }

        if (totalComprometido.add(totalNovo).compareTo(totalVendido) > 0) {
            throw new IllegalArgumentException(
                    "Quantidade total solicitada para entrega excede a quantidade vendida na venda #" + venda.getIdVenda() + ".");
        }
        for (Map.Entry<Long, BigDecimal> e : novoPorProduto.entrySet()) {
            BigDecimal vendido = vendidoPorProduto.getOrDefault(e.getKey(), BigDecimal.ZERO);
            BigDecimal acumulado = comprometidoTotalPorProduto.getOrDefault(e.getKey(), BigDecimal.ZERO).add(e.getValue());
            if (acumulado.compareTo(vendido) > 0) {
                throw new IllegalArgumentException(
                        "Quantidade acumulada de entrega excede a quantidade vendida para o produto #" + e.getKey() + ".");
            }
        }
    }

    private void registrarOcorrenciaInterna(
            EntregaPedido pedido,
            EntregaOcorrenciaTipo tipo,
            String descricao,
            BigDecimal quantidadeAfetada,
            BigDecimal lat,
            BigDecimal lon,
            String userLogin) {
        registrarOcorrenciaInterna(pedido, tipo, descricao, quantidadeAfetada, lat, lon, null, userLogin);
    }

    private void registrarOcorrenciaInterna(
            EntregaPedido pedido,
            EntregaOcorrenciaTipo tipo,
            String descricao,
            BigDecimal quantidadeAfetada,
            BigDecimal lat,
            BigDecimal lon,
            String idempotencyKey,
            String userLogin) {
        EntregaOcorrencia occ = new EntregaOcorrencia();
        occ.setEntregaId(pedido.getIdEntregaPedido());
        occ.setEmpresaId(pedido.getEmpresaId());
        occ.setFilialId(pedido.getFilialId());
        occ.setTipo(tipo);
        occ.setDescricao(descricao);
        occ.setQuantidadeAfetada(quantidadeAfetada != null ? quantidadeAfetada.setScale(4, RoundingMode.HALF_UP) : null);
        occ.setLatitude(lat);
        occ.setLongitude(lon);
        occ.setIdempotencyKey(idempotencyKey);
        occ.setRegistradoPor(userLogin);
        ocorrenciaRepository.save(occ);
    }

    private EntregaPedidoResponse toResponse(EntregaPedido pedido) {
        List<EntregaPedidoItem> itens = itemRepository
                .findByEntregaIdAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(
                        pedido.getIdEntregaPedido(), pedido.getEmpresaId(), pedido.getFilialId());
        List<EntregaOcorrencia> ocorrencias = ocorrenciaRepository
                .findByEntregaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmAsc(
                        pedido.getIdEntregaPedido(), pedido.getEmpresaId(), pedido.getFilialId());
        return EntregaPedidoResponse.from(pedido, itens, ocorrencias);
    }

    private EntregaPedido findScoped(Long id, Long empresaId, Long filialId) {
        return pedidoRepository.findByIdEntregaPedidoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Pedido de entrega nao encontrado."));
    }

    private EntregaPedido findLockedScoped(Long id, Long empresaId, Long filialId) {
        return pedidoRepository.findLockedByIdEntregaPedidoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Pedido de entrega nao encontrado."));
    }

    private String gerarCodigoRastreio() {
        return "ENT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
