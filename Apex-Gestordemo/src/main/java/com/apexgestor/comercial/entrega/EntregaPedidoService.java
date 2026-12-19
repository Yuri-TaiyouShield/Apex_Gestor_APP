package com.apexgestor.comercial.entrega;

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
import com.apexgestor.comercial.entrega.EntregaDtos.RegistrarOcorrenciaRequest;
import com.apexgestor.comercial.orcamento.OrcamentoComercialRepository;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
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
        this.pedidoRepository = pedidoRepository;
        this.itemRepository = itemRepository;
        this.ocorrenciaRepository = ocorrenciaRepository;
        this.integracaoHook = integracaoHook;
        this.tenantSupport = tenantSupport;
        this.vendaRepository = vendaRepository;
        this.orcamentoRepository = orcamentoRepository;
        this.clienteRepository = clienteRepository;
        this.produtoRepository = produtoRepository;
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

        validarReferenciasTenant(request, empresaId, filialId);

        BigDecimal totalItens = BigDecimal.ZERO;
        List<EntregaPedidoItem> itens = new ArrayList<>(request.itens().size());
        for (EntregaItemRequest itemReq : request.itens()) {
            if (itemReq.produtoId() != null) {
                produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(itemReq.produtoId(), empresaId, filialId)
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
        EntregaPedido pedido = findScoped(id, empresaId, filialId);
        if (pedido.getStatus() != EntregaStatus.PENDENTE && pedido.getStatus() != EntregaStatus.OCORRENCIA) {
            throw new IllegalStateException("Apenas entregas PENDENTE ou com OCORRENCIA podem entrar em rota.");
        }

        String anterior = pedido.getStatus().name();
        pedido.setStatus(EntregaStatus.EM_ROTA);
        pedido.setResponsavel(request.responsavel().trim());
        pedido.setVeiculoPlaca(trimOrNull(request.veiculoPlaca()));
        pedido.setRotaCodigo(trimOrNull(request.rotaCodigo()));
        pedido.setDespachadoEm(LocalDateTime.now());
        pedido.setEstoqueReservadoBaixado(true);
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
        EntregaPedido pedido = findScoped(id, empresaId, filialId);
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
        EntregaPedido pedido = findScoped(id, empresaId, filialId);
        if (pedido.getStatus() == EntregaStatus.ENTREGUE) {
            return toResponse(pedido);
        }
        if (pedido.getStatus() == EntregaStatus.CANCELADA) {
            throw new IllegalStateException("Entrega cancelada nao pode ser confirmada.");
        }

        String anterior = pedido.getStatus().name();
        pedido.setStatus(EntregaStatus.ENTREGUE);
        pedido.setRecebedorNome(request.recebedorNome().trim());
        pedido.setRecebedorDocumento(trimOrNull(request.recebedorDocumento()));
        pedido.setComprovanteUrl(trimOrNull(request.comprovanteUrl()));
        pedido.setEntregueEm(LocalDateTime.now());
        pedido.setEstoqueReservadoBaixado(true);
        EntregaPedido saved = pedidoRepository.save(pedido);

        List<EntregaPedidoItem> itens = itemRepository
                .findByEntregaIdAndEmpresaIdAndFilialIdOrderByIdEntregaPedidoItemAsc(id, empresaId, filialId);
        for (EntregaPedidoItem item : itens) {
            item.setQuantidadeEntregue(item.getQuantidade());
        }
        itemRepository.saveAll(itens);

        registrarOcorrenciaInterna(
                saved,
                EntregaOcorrenciaTipo.ENTREGUE,
                request.observacao() != null && !request.observacao().isBlank()
                        ? request.observacao().trim()
                        : "Entregue para " + saved.getRecebedorNome(),
                saved.getQuantidadeTotalItens(),
                null,
                null,
                userLogin);

        integracaoHook.onEntregaConcluida(saved, itens);

        tenantSupport.audit(
                "ENTREGA_CONFIRMADA",
                "EntregaPedido",
                saved.getIdEntregaPedido(),
                anterior,
                "status=ENTREGUE;recebedor=" + saved.getRecebedorNome(),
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
        EntregaPedido pedido = findScoped(id, empresaId, filialId);
        if (pedido.getStatus() == EntregaStatus.CANCELADA) {
            return toResponse(pedido);
        }
        if (pedido.getStatus() == EntregaStatus.ENTREGUE) {
            throw new IllegalStateException("Entrega ja concluida nao pode ser cancelada.");
        }

        String anterior = pedido.getStatus().name();
        pedido.setStatus(EntregaStatus.CANCELADA);
        pedido.setCanceladoEm(LocalDateTime.now());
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
        return PageResponse.from(page, this::toResponse);
    }

    private void validarReferenciasTenant(CriarEntregaRequest request, Long empresaId, Long filialId) {
        vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(request.vendaId(), empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Venda #" + request.vendaId() + " nao encontrada no escopo da empresa/filial."));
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
    }

    private void registrarOcorrenciaInterna(
            EntregaPedido pedido,
            EntregaOcorrenciaTipo tipo,
            String descricao,
            BigDecimal quantidadeAfetada,
            BigDecimal lat,
            BigDecimal lon,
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

    private String gerarCodigoRastreio() {
        return "ENT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
