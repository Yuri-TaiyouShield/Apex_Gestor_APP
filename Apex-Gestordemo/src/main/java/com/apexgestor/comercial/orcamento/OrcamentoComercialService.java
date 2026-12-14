package com.apexgestor.comercial.orcamento;

import Model.Cliente;
import Model.Empresa;
import Model.Filial;
import Model.Produto;
import Model.ProdutoVenda;
import Model.Usuario;
import Model.Venda;
import Repository.ClienteRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import Service.AuthorizationService;
import Service.VendaService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.ConverterOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.CriarOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.EnviarWhatsAppOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoConversaoVendaPayload;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoItemRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoItemResponse;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoResponse;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.RecusarOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoPdfGenerator.OrcamentoPdfContext;
import com.apexgestor.estoque.UnidadeMedidaConversaoService;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.repository.ConfiguracaoFiscalFilialRepository;
import com.apexgestor.shared.metrics.ApexBusinessMetrics;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrcamentoComercialService {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final BigDecimal SELLER_MAX_DESCONTO_PCT = new BigDecimal("10.0000");
    private static final BigDecimal APPROVER_MAX_DESCONTO_PCT = new BigDecimal("100.0000");

    private final OrcamentoComercialRepository orcamentoRepository;
    private final OrcamentoComercialItemRepository itemRepository;
    private final WhatsAppAdapters whatsAppAdapters;
    private final OrcamentoPdfGenerator pdfGenerator;
    private final ComercialTenantSupport tenantSupport;
    private final AuthorizationService authorizationService;
    private final ClienteRepository clienteRepository;
    private final ProdutoRepository produtoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EmpresaRepository empresaRepository;
    private final FilialRepository filialRepository;
    private final ConfiguracaoFiscalFilialRepository configFiscalRepository;
    private final VendaService vendaService;
    private final VendaRepository vendaRepository;
    private final UnidadeMedidaConversaoService unidadeMedidaConversaoService;
    private final ApexBusinessMetrics businessMetrics;

    public OrcamentoComercialService(
            OrcamentoComercialRepository orcamentoRepository,
            OrcamentoComercialItemRepository itemRepository,
            WhatsAppAdapters whatsAppAdapters,
            OrcamentoPdfGenerator pdfGenerator,
            ComercialTenantSupport tenantSupport,
            AuthorizationService authorizationService,
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository,
            UsuarioRepository usuarioRepository,
            EmpresaRepository empresaRepository,
            FilialRepository filialRepository,
            ConfiguracaoFiscalFilialRepository configFiscalRepository,
            VendaService vendaService,
            VendaRepository vendaRepository,
            UnidadeMedidaConversaoService unidadeMedidaConversaoService,
            ApexBusinessMetrics businessMetrics) {
        this.orcamentoRepository = orcamentoRepository;
        this.itemRepository = itemRepository;
        this.whatsAppAdapters = whatsAppAdapters;
        this.pdfGenerator = pdfGenerator;
        this.tenantSupport = tenantSupport;
        this.authorizationService = authorizationService;
        this.clienteRepository = clienteRepository;
        this.produtoRepository = produtoRepository;
        this.usuarioRepository = usuarioRepository;
        this.empresaRepository = empresaRepository;
        this.filialRepository = filialRepository;
        this.configFiscalRepository = configFiscalRepository;
        this.vendaService = vendaService;
        this.vendaRepository = vendaRepository;
        this.unidadeMedidaConversaoService = unidadeMedidaConversaoService;
        this.businessMetrics = businessMetrics;
    }

    @Transactional
    public OrcamentoResponse criarOrcamento(
            CriarOrcamentoRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<OrcamentoComercial> existing = orcamentoRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(request.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                return toResponse(existing.get());
            }
        }

        if (request.validade().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Data de validade do orcamento nao pode estar no passado.");
        }

        Long authenticatedUserId = resolverUsuarioAutenticado(userId, userLogin, empresaId, filialId);
        Long vendedorId = resolverVendedor(request.vendedorUsuarioId(), authenticatedUserId, empresaId, filialId);
        ClienteSnapshot clienteSnapshot = resolverClienteSnapshot(request, empresaId, filialId);

        OrcamentoComercial orc = new OrcamentoComercial();
        orc.setEmpresaId(empresaId);
        orc.setFilialId(filialId);
        orc.setNumeroOrcamento(gerarNumeroOrcamento());
        orc.setStatus(OrcamentoStatus.RASCUNHO);
        orc.setIdempotencyKey(trimOrNull(request.idempotencyKey()));
        orc.setCriadoPor(userLogin);

        PreparedOrcamento prepared = prepararItensETotais(orc, request, clienteSnapshot, vendedorId, empresaId, filialId, httpRequest);
        OrcamentoComercial saved = orcamentoRepository.save(prepared.orcamento());
        for (OrcamentoComercialItem item : prepared.itens()) {
            item.setOrcamentoId(saved.getIdOrcamentoComercial());
        }
        List<OrcamentoComercialItem> savedItens = itemRepository.saveAll(prepared.itens());

        tenantSupport.audit(
                "ORCAMENTO_CRIADO",
                "OrcamentoComercial",
                saved.getIdOrcamentoComercial(),
                null,
                "numero=" + saved.getNumeroOrcamento() + ";liquido=" + saved.getValorLiquido(),
                httpRequest,
                "Criacao de orcamento comercial.");

        return OrcamentoResponse.from(saved, savedItens);
    }

    @Transactional
    public OrcamentoResponse atualizarOrcamento(
            Long id,
            CriarOrcamentoRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        if (orc.getStatus() == OrcamentoStatus.EXPIRADO
                || ((orc.getStatus() == OrcamentoStatus.RASCUNHO || orc.getStatus() == OrcamentoStatus.ENVIADO)
                        && LocalDate.now().isAfter(orc.getValidade()))) {
            if (orc.getStatus() != OrcamentoStatus.EXPIRADO) {
                orc.setStatus(OrcamentoStatus.EXPIRADO);
                orcamentoRepository.save(orc);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Orcamento expirado nao pode ser editado.");
        }
        if (orc.getStatus() != OrcamentoStatus.RASCUNHO && orc.getStatus() != OrcamentoStatus.ENVIADO) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Orcamento com status " + orc.getStatus() + " nao pode ser editado.");
        }
        if (request.validade().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Data de validade do orcamento nao pode estar no passado.");
        }

        Long authenticatedUserId = resolverUsuarioAutenticado(userId, userLogin, empresaId, filialId);
        Long vendedorId = request.vendedorUsuarioId() != null
                ? resolverVendedor(request.vendedorUsuarioId(), authenticatedUserId, empresaId, filialId)
                : orc.getVendedorUsuarioId();
        ClienteSnapshot clienteSnapshot = resolverClienteSnapshot(request, empresaId, filialId);

        String estadoAnterior = "liquido=" + orc.getValorLiquido() + ";status=" + orc.getStatus();
        PreparedOrcamento prepared = prepararItensETotais(orc, request, clienteSnapshot, vendedorId, empresaId, filialId, httpRequest);
        OrcamentoComercial saved = orcamentoRepository.save(prepared.orcamento());

        List<OrcamentoComercialItem> existingItens = itemRepository
                .findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByOrdemAsc(id, empresaId, filialId);
        if (!existingItens.isEmpty()) {
            itemRepository.deleteAll(existingItens);
            itemRepository.flush();
        }
        for (OrcamentoComercialItem item : prepared.itens()) {
            item.setOrcamentoId(saved.getIdOrcamentoComercial());
        }
        List<OrcamentoComercialItem> savedItens = itemRepository.saveAll(prepared.itens());

        tenantSupport.audit(
                "ORCAMENTO_ATUALIZADO",
                "OrcamentoComercial",
                saved.getIdOrcamentoComercial(),
                estadoAnterior,
                "liquido=" + saved.getValorLiquido() + ";itens=" + savedItens.size(),
                httpRequest,
                "Atualizacao de orcamento comercial.");

        return OrcamentoResponse.from(saved, savedItens);
    }

    @Transactional
    public OrcamentoResponse aprovar(
            Long id, Long empresaId, Long filialId, String userLogin, HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        verificarExpiracao(orc);
        if (orc.getStatus() == OrcamentoStatus.APROVADO) {
            return toResponse(orc);
        }
        if (orc.getStatus() != OrcamentoStatus.RASCUNHO && orc.getStatus() != OrcamentoStatus.ENVIADO) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Orcamento com status " + orc.getStatus() + " nao pode ser aprovado.");
        }
        String anterior = orc.getStatus().name();
        orc.setStatus(OrcamentoStatus.APROVADO);
        orc.setAprovadoPor(userLogin);
        orc.setAprovadoEm(LocalDateTime.now());
        OrcamentoComercial saved = orcamentoRepository.save(orc);

        tenantSupport.audit(
                "ORCAMENTO_APROVADO",
                "OrcamentoComercial",
                saved.getIdOrcamentoComercial(),
                anterior,
                OrcamentoStatus.APROVADO.name(),
                httpRequest,
                "Aprovacao de orcamento comercial.");
        return toResponse(saved);
    }

    @Transactional
    public OrcamentoResponse recusar(
            Long id,
            RecusarOrcamentoRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        if (orc.getStatus() == OrcamentoStatus.RECUSADO) {
            return toResponse(orc);
        }
        if (orc.getStatus() == OrcamentoStatus.CONVERTIDO || orc.getStatus() == OrcamentoStatus.CANCELADO) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Orcamento com status " + orc.getStatus() + " nao pode ser recusado.");
        }
        verificarExpiracao(orc);
        String anterior = orc.getStatus().name();
        orc.setStatus(OrcamentoStatus.RECUSADO);
        String motivo = request != null ? trimOrNull(request.motivo()) : null;
        if (motivo != null) {
            String obsAtual = trimOrNull(orc.getObservacoes());
            orc.setObservacoes(obsAtual == null ? "[Recusa] " + motivo : obsAtual + "\n[Recusa] " + motivo);
        }
        OrcamentoComercial saved = orcamentoRepository.save(orc);

        tenantSupport.audit(
                "ORCAMENTO_RECUSADO",
                "OrcamentoComercial",
                saved.getIdOrcamentoComercial(),
                anterior,
                "RECUSADO" + (motivo != null ? ";motivo=" + motivo : ""),
                httpRequest,
                "Recusa comercial do orcamento pelo cliente ou vendedor.");
        return toResponse(saved);
    }

    @Transactional
    public OrcamentoResponse cancelar(
            Long id, Long empresaId, Long filialId, HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        if (orc.getStatus() == OrcamentoStatus.CANCELADO) {
            return toResponse(orc);
        }
        if (orc.getStatus() == OrcamentoStatus.CONVERTIDO) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Orcamento ja convertido em venda nao pode ser cancelado.");
        }
        String anterior = orc.getStatus().name();
        orc.setStatus(OrcamentoStatus.CANCELADO);
        OrcamentoComercial saved = orcamentoRepository.save(orc);

        tenantSupport.audit(
                "ORCAMENTO_CANCELADO",
                "OrcamentoComercial",
                saved.getIdOrcamentoComercial(),
                anterior,
                OrcamentoStatus.CANCELADO.name(),
                httpRequest,
                "Cancelamento de orcamento comercial.");
        return toResponse(saved);
    }

    @Transactional
    public OrcamentoResponse enviarWhatsApp(
            Long id,
            EnviarWhatsAppOrcamentoRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        verificarExpiracao(orc);
        if (orc.getStatus() == OrcamentoStatus.CANCELADO
                || orc.getStatus() == OrcamentoStatus.CONVERTIDO
                || orc.getStatus() == OrcamentoStatus.RECUSADO) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Orcamento com status " + orc.getStatus() + " nao pode ser enviado.");
        }

        String telefone = (request != null && request.telefoneDestino() != null && !request.telefoneDestino().isBlank())
                ? request.telefoneDestino().trim()
                : orc.getClienteTelefone();
        if (telefone == null || telefone.isBlank()) {
            throw new IllegalArgumentException("Telefone do cliente obrigatorio para envio via WhatsApp.");
        }

        WhatsAppProviderPort port = whatsAppAdapters.resolve(request != null ? request.provedor() : null);
        String msg = "Orcamento " + orc.getNumeroOrcamento() + " no valor de R$ " + orc.getValorLiquido()
                + ", valido ate " + orc.getValidade()
                + (request != null && request.mensagemAdicional() != null ? ". " + request.mensagemAdicional() : "");

        WhatsAppProviderPort.EnviarMensagemResult result = port.enviarProposta(
                new WhatsAppProviderPort.EnviarMensagemCommand(
                        empresaId,
                        filialId,
                        telefone,
                        orc.getClienteNome(),
                        orc.getNumeroOrcamento(),
                        msg,
                        request != null ? request.templateName() : null));

        orc.setWhatsappMensagemId(result.mensagemId());
        orc.setWhatsappStatus(result.status());
        if (orc.getStatus() == OrcamentoStatus.RASCUNHO) {
            orc.setStatus(OrcamentoStatus.ENVIADO);
        }
        OrcamentoComercial saved = orcamentoRepository.save(orc);

        tenantSupport.audit(
                "ORCAMENTO_ENVIADO_WHATSAPP",
                "OrcamentoComercial",
                saved.getIdOrcamentoComercial(),
                null,
                "wamid=" + result.mensagemId() + ";status=" + result.status(),
                httpRequest,
                "Envio oficial de proposta comercial via WhatsApp Cloud API.");
        return toResponse(saved);
    }

    @Transactional
    public OrcamentoConversaoVendaPayload converterParaVenda(
            Long id,
            ConverterOrcamentoRequest request,
            Long empresaId,
            Long filialId,
            Long userId,
            String userLogin,
            HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        List<OrcamentoComercialItem> itens = itemRepository
                .findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByOrdemAsc(id, empresaId, filialId);
        List<OrcamentoItemResponse> itemResponses = itens.stream().map(OrcamentoItemResponse::from).toList();

        if (orc.getStatus() == OrcamentoStatus.CONVERTIDO) {
            if (orc.getVendaConvertidaId() == null) {
                throw new IllegalStateException("Orcamento convertido sem referencia de venda.");
            }
            String numeroVendaExistente = vendaRepository.findById(orc.getVendaConvertidaId())
                    .filter(v -> empresaId.equals(v.getEmpresaId()) && filialId.equals(v.getFilialId()))
                    .map(Venda::getNumeroVenda)
                    .orElse(null);
            return new OrcamentoConversaoVendaPayload(
                    orc.getIdOrcamentoComercial(),
                    orc.getNumeroOrcamento(),
                    orc.getVendaConvertidaId(),
                    orc.getClienteId(),
                    orc.getVendedorUsuarioId(),
                    orc.getValorBruto(),
                    orc.getValorDesconto(),
                    orc.getValorFrete(),
                    orc.getValorLiquido(),
                    orc.getStatus(),
                    true,
                    itemResponses,
                    numeroVendaExistente);
        }

        verificarExpiracao(orc);
        if (orc.getStatus() == OrcamentoStatus.CANCELADO || orc.getStatus() == OrcamentoStatus.RECUSADO) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Orcamento com status " + orc.getStatus() + " nao pode ser convertido em venda.");
        }

        if (orc.getStatus() != OrcamentoStatus.APROVADO) {
            boolean podeAprovarDesconto = canApproveDiscount(httpRequest);
            boolean excedeAlcadaVendedor = nvl(orc.getDescontoAplicadoPct()).compareTo(SELLER_MAX_DESCONTO_PCT) > 0
                    || itens.stream().anyMatch(i -> nvl(i.getDescontoPercentual()).compareTo(SELLER_MAX_DESCONTO_PCT) > 0);
            if (excedeAlcadaVendedor && !podeAprovarDesconto) {
                throw new AccessDeniedException(
                        "Orcamento com desconto acima da alcada do vendedor exige aprovacao (DISCOUNT_APPROVE) antes de converter em venda.");
            }
        }

        Long clienteIdEfetivo = orc.getClienteId() != null
                ? orc.getClienteId()
                : (request != null ? request.clienteId() : null);
        if (clienteIdEfetivo == null) {
            throw new IllegalArgumentException(
                    "Cliente cadastrado (clienteId) obrigatorio para converter orcamento em venda.");
        }
        Cliente cliente = clienteRepository
                .findByIdClienteAndEmpresaIdAndFilialIdAndAnonimizadoEmIsNull(clienteIdEfetivo, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Cliente nao encontrado no escopo da empresa/filial."));
        if (orc.getClienteId() == null) {
            orc.setClienteId(cliente.getIdCliente());
            if (orc.getClienteNome() == null || orc.getClienteNome().isBlank()) {
                orc.setClienteNome(cliente.getNomeRazao());
            }
            if (orc.getClienteDocumento() == null || orc.getClienteDocumento().isBlank()) {
                orc.setClienteDocumento(cliente.getCpfCnpj());
            }
            if (orc.getClienteTelefone() == null || orc.getClienteTelefone().isBlank()) {
                orc.setClienteTelefone(cliente.getTelefone());
            }
        }

        if (itens.isEmpty()) {
            throw new IllegalArgumentException("Orcamento sem itens nao pode ser convertido em venda.");
        }
        for (OrcamentoComercialItem item : itens) {
            if (item.getProdutoId() == null) {
                throw new IllegalArgumentException(
                        "Item '" + item.getDescricaoItem() + "' sem produtoId do catalogo nao pode ser convertido em venda.");
            }
        }

        Long vendedorId = orc.getVendedorUsuarioId() != null
                ? orc.getVendedorUsuarioId()
                : resolverUsuarioAutenticado(userId, userLogin, empresaId, filialId);
        Usuario vendedor = usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(vendedorId, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Vendedor do orcamento nao encontrado na filial."));

        Venda vendaParaCriar = construirVendaDoOrcamento(orc, itens, cliente, vendedor, request);
        Venda vendaCriada = vendaService.realizarVenda(
                vendaParaCriar,
                empresaId,
                filialId,
                httpRequest,
                "orc-" + orc.getIdOrcamentoComercial());

        reconciliarSnapshotCongelado(vendaCriada, orc, itens);

        String statusAnterior = orc.getStatus().name();
        orc.setStatus(OrcamentoStatus.CONVERTIDO);
        orc.setVendaConvertidaId(vendaCriada.getIdVenda());
        orc.setConvertidoEm(LocalDateTime.now());
        OrcamentoComercial saved = orcamentoRepository.save(orc);

        businessMetrics.incrementOrcamentoConvertido();

        tenantSupport.audit(
                "ORCAMENTO_CONVERTIDO_VENDA",
                "OrcamentoComercial",
                saved.getIdOrcamentoComercial(),
                statusAnterior,
                "vendaConvertidaId=" + saved.getVendaConvertidaId() + ";numeroVenda=" + vendaCriada.getNumeroVenda(),
                httpRequest,
                "Conversao transacional idempotente de orcamento em venda real.");

        return new OrcamentoConversaoVendaPayload(
                saved.getIdOrcamentoComercial(),
                saved.getNumeroOrcamento(),
                saved.getVendaConvertidaId(),
                saved.getClienteId(),
                saved.getVendedorUsuarioId(),
                saved.getValorBruto(),
                saved.getValorDesconto(),
                saved.getValorFrete(),
                saved.getValorLiquido(),
                saved.getStatus(),
                false,
                itemResponses,
                vendaCriada.getNumeroVenda());
    }

    @Transactional
    public OrcamentoResponse consultar(Long id, Long empresaId, Long filialId) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        if ((orc.getStatus() == OrcamentoStatus.RASCUNHO
                || orc.getStatus() == OrcamentoStatus.ENVIADO
                || orc.getStatus() == OrcamentoStatus.APROVADO)
                && LocalDate.now().isAfter(orc.getValidade())) {
            orc.setStatus(OrcamentoStatus.EXPIRADO);
            orc = orcamentoRepository.save(orc);
        }
        return toResponse(orc);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrcamentoResponse> listar(
            OrcamentoStatus status,
            Long clienteId,
            String q,
            LocalDate dataInicio,
            LocalDate dataFim,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Specification<OrcamentoComercial> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("empresaId"), empresaId));
            predicates.add(cb.equal(root.get("filialId"), filialId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (clienteId != null) {
                predicates.add(cb.equal(root.get("clienteId"), clienteId));
            }
            if (dataInicio != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("criadoEm"), dataInicio.atStartOfDay()));
            }
            if (dataFim != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("criadoEm"), dataFim.atTime(LocalTime.MAX)));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("numeroOrcamento")), pattern),
                        cb.like(cb.lower(root.get("clienteNome")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("clienteDocumento"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("observacoes"), "")), pattern)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<OrcamentoComercial> page = orcamentoRepository.findAll(spec, pageable);
        return PageResponse.from(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public byte[] gerarPropostaPdf(Long id, Long empresaId, Long filialId) {
        return gerarPropostaPdf(id, empresaId, filialId, false);
    }

    @Transactional(readOnly = true)
    public byte[] gerarPropostaPdf(Long id, Long empresaId, Long filialId, boolean segundaVia) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        List<OrcamentoComercialItem> itens = itemRepository
                .findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByOrdemAsc(id, empresaId, filialId);

        Optional<Empresa> empresaOpt = empresaRepository.findById(empresaId);
        Optional<Filial> filialOpt = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId);
        Optional<ConfiguracaoFiscalFilial> cfgFiscalOpt = configFiscalRepository.findByEmpresaIdAndFilialId(empresaId, filialId);
        String vendedorNome = orc.getVendedorUsuarioId() != null
                ? usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(orc.getVendedorUsuarioId(), empresaId, filialId)
                        .map(Usuario::getNome)
                        .orElse(null)
                : null;

        String razao = filialOpt.map(Filial::getRazaoSocial).filter(s -> s != null && !s.isBlank())
                .orElseGet(() -> empresaOpt.map(Empresa::getRazaoSocial).orElse("APEX GESTOR"));
        String cnpj = filialOpt.map(Filial::getCnpj).filter(s -> s != null && !s.isBlank())
                .orElseGet(() -> empresaOpt.map(Empresa::getCnpj).orElse(null));
        String filialNome = filialOpt.map(Filial::getNome).orElse(null);
        String endereco = cfgFiscalOpt.map(this::formatEnderecoFilial).orElse(null);

        return pdfGenerator.gerarProposta(
                orc,
                itens,
                new OrcamentoPdfContext(razao, cnpj, filialNome, endereco, vendedorNome, segundaVia));
    }

    private PreparedOrcamento prepararItensETotais(
            OrcamentoComercial orc,
            CriarOrcamentoRequest request,
            ClienteSnapshot clienteSnapshot,
            Long vendedorId,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        boolean podeAprovarDesconto = canApproveDiscount(httpRequest);
        BigDecimal limiteDescontoServidor = podeAprovarDesconto ? APPROVER_MAX_DESCONTO_PCT : SELLER_MAX_DESCONTO_PCT;
        BigDecimal descontoGeralPct = request.descontoGeralPct() != null
                ? request.descontoGeralPct().setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        boolean temDescontoSolicitado = descontoGeralPct.signum() > 0 || request.itens().stream()
                .anyMatch(i -> i.descontoPercentual() != null && i.descontoPercentual().signum() > 0);
        if (temDescontoSolicitado && httpRequest != null) {
            tenantSupport.requirePermission(
                    httpRequest, ApexPermission.SALE_DISCOUNT_APPLY, "ComercialOrcamento", "aplicar desconto");
        }
        if (descontoGeralPct.compareTo(limiteDescontoServidor) > 0) {
            throw new AccessDeniedException(
                    "Desconto geral (" + descontoGeralPct + "%) excede a alcada do vendedor ("
                            + limiteDescontoServidor + "%). Requer permissao DISCOUNT_APPROVE.");
        }

        boolean podeAlterarPreco = canOverridePrice(httpRequest);
        BigDecimal valorBruto = BigDecimal.ZERO;
        BigDecimal descontoItensTotal = BigDecimal.ZERO;
        List<OrcamentoComercialItem> itensPreparados = new ArrayList<>(request.itens().size());
        int ordem = 1;

        for (OrcamentoItemRequest itemReq : request.itens()) {
            BigDecimal itemDescPct = itemReq.descontoPercentual() != null
                    ? itemReq.descontoPercentual().setScale(4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            if (itemDescPct.compareTo(limiteDescontoServidor) > 0) {
                throw new AccessDeniedException(
                        "Desconto no item excede a alcada do vendedor (" + limiteDescontoServidor
                                + "%). Requer permissao DISCOUNT_APPROVE.");
            }

            String codigoItem;
            String descricaoItem;
            String unidadeMedida;
            BigDecimal unitarioCongelado;

            if (itemReq.produtoId() != null) {
                Produto produto = produtoRepository
                        .findByIdProdutoAndEmpresaIdAndFilialId(itemReq.produtoId(), empresaId, filialId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Produto #" + itemReq.produtoId() + " nao encontrado no escopo da empresa/filial."));
                if (produto.getStatus() != 1) {
                    throw new IllegalArgumentException(
                            "Produto '" + produto.getDescricao() + "' esta inativo e nao pode ser orcado.");
                }
                unidadeMedida = resolveUnidadeItem(itemReq.unidadeMedida(), produto);
                unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                        empresaId, filialId, produto, unidadeMedida, itemReq.quantidade());

                BigDecimal precoCatalogo = produto.getValorVenda() != null
                        ? produto.getValorVenda().setScale(4, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                if (itemReq.valorUnitario() == null) {
                    if (precoCatalogo.signum() <= 0) {
                        throw new IllegalArgumentException(
                                "Produto '" + produto.getDescricao() + "' nao possui preco de venda configurado.");
                    }
                    unitarioCongelado = precoCatalogo;
                } else {
                    BigDecimal solicitado = itemReq.valorUnitario().setScale(4, RoundingMode.HALF_UP);
                    boolean precoDiferente = precoCatalogo.setScale(2, RoundingMode.HALF_UP)
                            .compareTo(solicitado.setScale(2, RoundingMode.HALF_UP)) != 0;
                    if (precoDiferente && !podeAlterarPreco) {
                        throw new AccessDeniedException(
                                "Alteracao manual do preco unitario de '" + produto.getDescricao()
                                        + "' exige permissao PRODUCT_PRICE_UPDATE.");
                    }
                    unitarioCongelado = solicitado;
                }
                codigoItem = trimOrNull(itemReq.codigoItem()) != null
                        ? trimOrNull(itemReq.codigoItem())
                        : trimOrNull(produto.getCodigoInterno());
                descricaoItem = trimOrNull(itemReq.descricaoItem()) != null
                        ? trimOrNull(itemReq.descricaoItem())
                        : produto.getDescricao();
            } else {
                if (itemReq.descricaoItem() == null || itemReq.descricaoItem().isBlank()) {
                    throw new IllegalArgumentException("Descricao do item obrigatoria quando produtoId nao informado.");
                }
                if (itemReq.valorUnitario() == null || itemReq.valorUnitario().signum() <= 0) {
                    throw new IllegalArgumentException("Valor unitario obrigatorio quando produtoId nao informado.");
                }
                codigoItem = trimOrNull(itemReq.codigoItem());
                descricaoItem = itemReq.descricaoItem().trim();
                unidadeMedida = itemReq.unidadeMedida() != null && !itemReq.unidadeMedida().isBlank()
                        ? itemReq.unidadeMedida().trim().toUpperCase(Locale.ROOT)
                        : "UN";
                unitarioCongelado = itemReq.valorUnitario().setScale(4, RoundingMode.HALF_UP);
            }

            BigDecimal qtd = itemReq.quantidade().setScale(4, RoundingMode.HALF_UP);
            BigDecimal itemBruto = qtd.multiply(unitarioCongelado).setScale(2, RoundingMode.HALF_UP);
            BigDecimal itemDescValor = itemBruto.multiply(itemDescPct).divide(CEM, 2, RoundingMode.HALF_UP);
            BigDecimal itemTotal = itemBruto.subtract(itemDescValor).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

            valorBruto = valorBruto.add(itemBruto);
            descontoItensTotal = descontoItensTotal.add(itemDescValor);

            OrcamentoComercialItem item = new OrcamentoComercialItem();
            item.setEmpresaId(empresaId);
            item.setFilialId(filialId);
            item.setOrdem(ordem++);
            item.setProdutoId(itemReq.produtoId());
            item.setCodigoItem(codigoItem);
            item.setDescricaoItem(descricaoItem);
            item.setUnidadeMedida(unidadeMedida);
            item.setQuantidade(qtd);
            item.setValorUnitario(unitarioCongelado);
            item.setDescontoPercentual(itemDescPct);
            item.setValorDesconto(itemDescValor);
            item.setValorTotal(itemTotal);
            itensPreparados.add(item);
        }

        BigDecimal subtotalAposItens = valorBruto.subtract(descontoItensTotal).max(BigDecimal.ZERO);
        BigDecimal descontoGeralValor = subtotalAposItens.multiply(descontoGeralPct)
                .divide(CEM, 2, RoundingMode.HALF_UP);
        BigDecimal totalDesconto = descontoItensTotal.add(descontoGeralValor).setScale(2, RoundingMode.HALF_UP);
        BigDecimal frete = request.valorFrete() != null
                ? request.valorFrete().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal valorLiquido = subtotalAposItens.subtract(descontoGeralValor).add(frete)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal descontoEfetivoPct = valorBruto.signum() > 0
                ? totalDesconto.multiply(CEM).divide(valorBruto, 4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        if (descontoEfetivoPct.compareTo(limiteDescontoServidor) > 0) {
            throw new AccessDeniedException(
                    "Desconto efetivo combinado (" + descontoEfetivoPct
                            + "%) excede a alcada do vendedor (" + limiteDescontoServidor + "%).");
        }

        orc.setClienteId(clienteSnapshot.clienteId());
        orc.setClienteNome(clienteSnapshot.nome());
        orc.setClienteDocumento(clienteSnapshot.documento());
        orc.setClienteTelefone(clienteSnapshot.telefone());
        orc.setVendedorUsuarioId(vendedorId);
        orc.setValidade(request.validade());
        orc.setDescontoAutorizado(limiteDescontoServidor);
        orc.setDescontoAplicadoPct(descontoEfetivoPct);
        orc.setValorBruto(valorBruto.setScale(2, RoundingMode.HALF_UP));
        orc.setValorDesconto(totalDesconto);
        orc.setValorFrete(frete);
        orc.setValorLiquido(valorLiquido);
        orc.setObservacoes(trimOrNull(request.observacoes()));
        orc.setCondicaoPagamentoDescricao(trimOrNull(request.condicaoPagamentoDescricao()));
        return new PreparedOrcamento(orc, itensPreparados);
    }

    private Venda construirVendaDoOrcamento(
            OrcamentoComercial orc,
            List<OrcamentoComercialItem> itens,
            Cliente cliente,
            Usuario vendedor,
            ConverterOrcamentoRequest request) {
        Venda venda = new Venda();
        venda.setCliente(cliente);
        venda.setUsuario(vendedor);
        venda.setCondicaoPagamentoId(request != null ? request.condicaoPagamentoId() : null);

        String obsBase = request != null && trimOrNull(request.observacao()) != null
                ? trimOrNull(request.observacao())
                : trimOrNull(orc.getObservacoes());
        String obsTag = "Convertido do orcamento " + orc.getNumeroOrcamento();
        venda.setObservacao(obsBase == null ? obsTag : obsTag + " | " + obsBase);
        venda.setObservacaoEntrega(request != null ? trimOrNull(request.observacaoEntrega()) : null);
        venda.setObservacaoFinanceira(request != null && trimOrNull(request.observacaoFinanceira()) != null
                ? trimOrNull(request.observacaoFinanceira())
                : trimOrNull(orc.getCondicaoPagamentoDescricao()));
        venda.setValorFrete(nvl(orc.getValorFrete()).setScale(2, RoundingMode.HALF_UP));

        BigDecimal totalDescontoItens = BigDecimal.ZERO;
        Map<Long, ProdutoVenda> agrupados = new LinkedHashMap<>();
        for (OrcamentoComercialItem item : itens) {
            totalDescontoItens = totalDescontoItens.add(nvl(item.getValorDesconto()));
            ProdutoVenda existing = agrupados.get(item.getProdutoId());
            if (existing == null) {
                Produto p = new Produto();
                p.setIdProduto(item.getProdutoId());
                ProdutoVenda pv = new ProdutoVenda();
                pv.setProduto(p);
                pv.setQuantidade(item.getQuantidade());
                pv.setUnidadeVenda(item.getUnidadeMedida());
                pv.setDescontoTipo("PERCENTUAL");
                pv.setDescontoPercentual(nvl(item.getDescontoPercentual()));
                pv.setDescontoValor(nvl(item.getValorDesconto()));
                agrupados.put(item.getProdutoId(), pv);
            } else {
                existing.setQuantidade(existing.getQuantidade().add(item.getQuantidade()));
                existing.setDescontoValor(nvl(existing.getDescontoValor()).add(nvl(item.getValorDesconto())));
                existing.setDescontoTipo("VALOR");
                existing.setDescontoPercentual(null);
            }
        }
        venda.setItens(new ArrayList<>(agrupados.values()));

        BigDecimal descontoGeralValor = nvl(orc.getValorDesconto())
                .subtract(totalDescontoItens)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        if (descontoGeralValor.signum() > 0) {
            venda.setDescontoTipo("VALOR");
            venda.setDesconto(descontoGeralValor);
        } else {
            venda.setDescontoTipo("NENHUM");
            venda.setDesconto(BigDecimal.ZERO);
        }
        return venda;
    }

    private void reconciliarSnapshotCongelado(
            Venda vendaCriada,
            OrcamentoComercial orc,
            List<OrcamentoComercialItem> orcItens) {
        Map<Long, List<OrcamentoComercialItem>> itensPorProduto = new LinkedHashMap<>();
        for (OrcamentoComercialItem item : orcItens) {
            itensPorProduto.computeIfAbsent(item.getProdutoId(), ignored -> new ArrayList<>()).add(item);
        }

        boolean alterado = false;
        for (ProdutoVenda pv : vendaCriada.getItens()) {
            List<OrcamentoComercialItem> grupo = itensPorProduto.get(pv.getProduto().getIdProduto());
            if (grupo == null || grupo.isEmpty()) {
                continue;
            }
            BigDecimal brutoGrupo = grupo.stream()
                    .map(i -> i.getQuantidade().multiply(i.getValorUnitario()).setScale(2, RoundingMode.HALF_UP))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal descGrupo = grupo.stream()
                    .map(i -> nvl(i.getValorDesconto()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal totalGrupo = grupo.stream()
                    .map(i -> nvl(i.getValorTotal()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal unitCongelado = grupo.size() == 1
                    ? grupo.get(0).getValorUnitario().setScale(2, RoundingMode.HALF_UP)
                    : (pv.getQuantidade().signum() > 0
                            ? brutoGrupo.divide(pv.getQuantidade(), 2, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO);

            if (pv.getPrecoUnitario() == null || pv.getPrecoUnitario().compareTo(unitCongelado) != 0
                    || pv.getPrecoTotal() == null || pv.getPrecoTotal().compareTo(totalGrupo) != 0) {
                pv.setPrecoUnitario(unitCongelado);
                pv.setValorBruto(brutoGrupo);
                pv.setDescontoValor(descGrupo);
                pv.setPrecoTotal(totalGrupo);
                alterado = true;
            }
        }

        BigDecimal freteEsperado = nvl(orc.getValorFrete()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal liquidoEsperado = nvl(orc.getValorLiquido()).max(BigDecimal.ZERO);
        if (vendaCriada.getValorTotal() == null || vendaCriada.getValorTotal().compareTo(liquidoEsperado) != 0
                || vendaCriada.getDesconto() == null || vendaCriada.getDesconto().compareTo(nvl(orc.getValorDesconto())) != 0
                || vendaCriada.getValorFrete() == null || vendaCriada.getValorFrete().compareTo(freteEsperado) != 0) {
            vendaCriada.setValorBruto(nvl(orc.getValorBruto()));
            vendaCriada.setDesconto(nvl(orc.getValorDesconto()));
            vendaCriada.setValorFrete(freteEsperado);
            vendaCriada.setValorTotal(liquidoEsperado);
            alterado = true;
        }
        if (alterado) {
            vendaRepository.save(vendaCriada);
        }
    }

    private Long resolverUsuarioAutenticado(Long userId, String userLogin, Long empresaId, Long filialId) {
        if (userId != null && userId > 0) {
            return usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(userId, empresaId, filialId)
                    .map(Usuario::getIdUsuario)
                    .orElseThrow(() -> new AccessDeniedException(
                            "Usuario autenticado nao pertence ao escopo da empresa/filial."));
        }
        if (userLogin != null && !userLogin.isBlank() && !"sistema".equalsIgnoreCase(userLogin)) {
            return usuarioRepository.findByLogin(userLogin.trim())
                    .filter(u -> empresaId.equals(u.getEmpresaId()) && filialId.equals(u.getFilialId()))
                    .map(Usuario::getIdUsuario)
                    .orElseThrow(() -> new AccessDeniedException("Usuario autenticado nao encontrado no tenant."));
        }
        throw new AccessDeniedException("Usuario autenticado obrigatorio para operar orcamentos comerciais.");
    }

    private Long resolverVendedor(
            Long requestedVendedorId, Long authenticatedUserId, Long empresaId, Long filialId) {
        if (requestedVendedorId == null) {
            return authenticatedUserId;
        }
        return usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(requestedVendedorId, empresaId, filialId)
                .map(Usuario::getIdUsuario)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Vendedor #" + requestedVendedorId + " nao encontrado no escopo da empresa/filial."));
    }

    private ClienteSnapshot resolverClienteSnapshot(CriarOrcamentoRequest request, Long empresaId, Long filialId) {
        if (request.clienteId() == null) {
            String nome = trimOrNull(request.clienteNome());
            if (nome == null) {
                throw new IllegalArgumentException("Nome do cliente obrigatorio quando clienteId nao informado.");
            }
            return new ClienteSnapshot(
                    null,
                    nome,
                    trimOrNull(request.clienteDocumento()),
                    trimOrNull(request.clienteTelefone()));
        }
        Cliente cliente = clienteRepository
                .findByIdClienteAndEmpresaIdAndFilialIdAndAnonimizadoEmIsNull(request.clienteId(), empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Cliente #" + request.clienteId() + " nao encontrado no escopo da empresa/filial."));
        if (cliente.getDeletedAt() != null || cliente.getStatus() == 0) {
            throw new IllegalArgumentException("Cliente inativo ou removido.");
        }
        String nome = trimOrNull(request.clienteNome()) != null
                ? trimOrNull(request.clienteNome())
                : cliente.getNomeRazao();
        String doc = trimOrNull(request.clienteDocumento()) != null
                ? trimOrNull(request.clienteDocumento())
                : trimOrNull(cliente.getCpfCnpj());
        String tel = trimOrNull(request.clienteTelefone()) != null
                ? trimOrNull(request.clienteTelefone())
                : trimOrNull(cliente.getTelefone());
        return new ClienteSnapshot(cliente.getIdCliente(), nome, doc, tel);
    }

    private String resolveUnidadeItem(String unidadeSolicitada, Produto produto) {
        if (unidadeSolicitada != null && !unidadeSolicitada.isBlank()) {
            return unidadeSolicitada.trim().toUpperCase(Locale.ROOT);
        }
        if (produto.getUnidadeVenda() != null && !produto.getUnidadeVenda().isBlank()) {
            return produto.getUnidadeVenda().trim().toUpperCase(Locale.ROOT);
        }
        if (produto.getUnidadeMedida() != null && !produto.getUnidadeMedida().isBlank()) {
            return produto.getUnidadeMedida().trim().toUpperCase(Locale.ROOT);
        }
        return "UN";
    }

    private boolean canApproveDiscount(HttpServletRequest httpRequest) {
        if (httpRequest == null) {
            return false;
        }
        return authorizationService.can(httpRequest, ApexPermission.DISCOUNT_APPROVE)
                || authorizationService.can(httpRequest, ApexPermission.SALE_DISCOUNT_OVERRIDE);
    }

    private boolean canOverridePrice(HttpServletRequest httpRequest) {
        if (httpRequest == null) {
            return false;
        }
        return authorizationService.can(httpRequest, ApexPermission.PRODUCT_PRICE_UPDATE)
                || authorizationService.can(httpRequest, ApexPermission.PRICING_MANAGE)
                || authorizationService.can(httpRequest, ApexPermission.DISCOUNT_APPROVE);
    }

    private String formatEnderecoFilial(ConfiguracaoFiscalFilial cfg) {
        List<String> parts = new ArrayList<>();
        if (cfg.getLogradouro() != null && !cfg.getLogradouro().isBlank()) {
            String log = cfg.getLogradouro().trim();
            if (cfg.getNumero() != null && !cfg.getNumero().isBlank()) {
                log += ", " + cfg.getNumero().trim();
            }
            parts.add(log);
        }
        if (cfg.getBairro() != null && !cfg.getBairro().isBlank()) {
            parts.add(cfg.getBairro().trim());
        }
        if (cfg.getCidade() != null && !cfg.getCidade().isBlank()) {
            String cid = cfg.getCidade().trim();
            if (cfg.getUf() != null && !cfg.getUf().isBlank()) {
                cid += "/" + cfg.getUf().trim().toUpperCase(Locale.ROOT);
            }
            parts.add(cid);
        }
        if (cfg.getCep() != null && !cfg.getCep().isBlank()) {
            parts.add("CEP " + cfg.getCep().trim());
        }
        return parts.isEmpty() ? null : String.join(" - ", parts);
    }

    private void verificarExpiracao(OrcamentoComercial orc) {
        if (orc.getStatus() == OrcamentoStatus.EXPIRADO) {
            throw new IllegalStateException("Orcamento comercial expirado em " + orc.getValidade() + ".");
        }
        if (LocalDate.now().isAfter(orc.getValidade())
                && orc.getStatus() != OrcamentoStatus.CONVERTIDO
                && orc.getStatus() != OrcamentoStatus.CANCELADO
                && orc.getStatus() != OrcamentoStatus.RECUSADO) {
            orc.setStatus(OrcamentoStatus.EXPIRADO);
            orcamentoRepository.save(orc);
            throw new IllegalStateException("Orcamento comercial expirado em " + orc.getValidade() + ".");
        }
    }

    private OrcamentoResponse toResponse(OrcamentoComercial orc) {
        List<OrcamentoComercialItem> itens = itemRepository
                .findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByOrdemAsc(
                        orc.getIdOrcamentoComercial(), orc.getEmpresaId(), orc.getFilialId());
        return OrcamentoResponse.from(orc, itens);
    }

    private OrcamentoComercial findScoped(Long id, Long empresaId, Long filialId) {
        return orcamentoRepository.findByIdOrcamentoComercialAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Orcamento comercial nao encontrado."));
    }

    private String gerarNumeroOrcamento() {
        return "ORC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
    }

    private static BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record ClienteSnapshot(Long clienteId, String nome, String documento, String telefone) {
    }

    private record PreparedOrcamento(OrcamentoComercial orcamento, List<OrcamentoComercialItem> itens) {
    }
}
