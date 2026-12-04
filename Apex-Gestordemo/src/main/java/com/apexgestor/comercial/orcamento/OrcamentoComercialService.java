package com.apexgestor.comercial.orcamento;

import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.ConverterOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.CriarOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.EnviarWhatsAppOrcamentoRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoConversaoVendaPayload;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoItemRequest;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoItemResponse;
import com.apexgestor.comercial.orcamento.OrcamentoDtos.OrcamentoResponse;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrcamentoComercialService {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final BigDecimal DEFAULT_MAX_DESCONTO = new BigDecimal("15.0000");

    private final OrcamentoComercialRepository orcamentoRepository;
    private final OrcamentoComercialItemRepository itemRepository;
    private final WhatsAppAdapters whatsAppAdapters;
    private final OrcamentoPdfGenerator pdfGenerator;
    private final ComercialTenantSupport tenantSupport;

    public OrcamentoComercialService(
            OrcamentoComercialRepository orcamentoRepository,
            OrcamentoComercialItemRepository itemRepository,
            WhatsAppAdapters whatsAppAdapters,
            OrcamentoPdfGenerator pdfGenerator,
            ComercialTenantSupport tenantSupport) {
        this.orcamentoRepository = orcamentoRepository;
        this.itemRepository = itemRepository;
        this.whatsAppAdapters = whatsAppAdapters;
        this.pdfGenerator = pdfGenerator;
        this.tenantSupport = tenantSupport;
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

        BigDecimal limiteDesconto = request.descontoAutorizadoPct() != null
                ? request.descontoAutorizadoPct().setScale(4, RoundingMode.HALF_UP)
                : DEFAULT_MAX_DESCONTO;
        BigDecimal descontoGeralPct = request.descontoGeralPct() != null
                ? request.descontoGeralPct().setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        if (descontoGeralPct.compareTo(limiteDesconto) > 0) {
            throw new IllegalArgumentException(
                    "Desconto geral (" + descontoGeralPct + "%) excede o limite autorizado (" + limiteDesconto + "%).");
        }

        BigDecimal valorBruto = BigDecimal.ZERO;
        BigDecimal descontoItensTotal = BigDecimal.ZERO;
        List<OrcamentoComercialItem> itensPreparados = new ArrayList<>(request.itens().size());
        int ordem = 1;

        for (OrcamentoItemRequest itemReq : request.itens()) {
            BigDecimal itemDescPct = itemReq.descontoPercentual() != null
                    ? itemReq.descontoPercentual().setScale(4, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            if (itemDescPct.compareTo(limiteDesconto) > 0) {
                throw new IllegalArgumentException(
                        "Desconto no item '" + itemReq.descricaoItem() + "' (" + itemDescPct
                                + "%) excede o limite autorizado (" + limiteDesconto + "%).");
            }
            BigDecimal qtd = itemReq.quantidade().setScale(4, RoundingMode.HALF_UP);
            BigDecimal unit = itemReq.valorUnitario().setScale(4, RoundingMode.HALF_UP);
            BigDecimal itemBruto = qtd.multiply(unit).setScale(2, RoundingMode.HALF_UP);
            BigDecimal itemDescValor = itemBruto.multiply(itemDescPct).divide(CEM, 2, RoundingMode.HALF_UP);
            BigDecimal itemTotal = itemBruto.subtract(itemDescValor).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

            valorBruto = valorBruto.add(itemBruto);
            descontoItensTotal = descontoItensTotal.add(itemDescValor);

            OrcamentoComercialItem item = new OrcamentoComercialItem();
            item.setEmpresaId(empresaId);
            item.setFilialId(filialId);
            item.setOrdem(ordem++);
            item.setProdutoId(itemReq.produtoId());
            item.setCodigoItem(trimOrNull(itemReq.codigoItem()));
            item.setDescricaoItem(itemReq.descricaoItem().trim());
            item.setUnidadeMedida(itemReq.unidadeMedida() != null && !itemReq.unidadeMedida().isBlank()
                    ? itemReq.unidadeMedida().trim().toUpperCase(Locale.ROOT)
                    : "UN");
            item.setQuantidade(qtd);
            item.setValorUnitario(unit);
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
        if (descontoEfetivoPct.compareTo(limiteDesconto) > 0) {
            throw new IllegalArgumentException(
                    "Desconto efetivo combinado (" + descontoEfetivoPct
                            + "%) excede o limite autorizado (" + limiteDesconto + "%).");
        }

        OrcamentoComercial orc = new OrcamentoComercial();
        orc.setEmpresaId(empresaId);
        orc.setFilialId(filialId);
        orc.setNumeroOrcamento(gerarNumeroOrcamento());
        orc.setClienteId(request.clienteId());
        orc.setClienteNome(request.clienteNome().trim());
        orc.setClienteDocumento(trimOrNull(request.clienteDocumento()));
        orc.setClienteTelefone(trimOrNull(request.clienteTelefone()));
        orc.setVendedorUsuarioId(request.vendedorUsuarioId() != null
                ? request.vendedorUsuarioId()
                : (userId != null ? userId : 1L));
        orc.setValidade(request.validade());
        orc.setDescontoAutorizado(limiteDesconto);
        orc.setDescontoAplicadoPct(descontoEfetivoPct);
        orc.setValorBruto(valorBruto.setScale(2, RoundingMode.HALF_UP));
        orc.setValorDesconto(totalDesconto);
        orc.setValorFrete(frete);
        orc.setValorLiquido(valorLiquido);
        orc.setStatus(OrcamentoStatus.RASCUNHO);
        orc.setObservacoes(trimOrNull(request.observacoes()));
        orc.setCondicaoPagamentoDescricao(trimOrNull(request.condicaoPagamentoDescricao()));
        orc.setIdempotencyKey(trimOrNull(request.idempotencyKey()));
        orc.setCriadoPor(userLogin);

        OrcamentoComercial saved = orcamentoRepository.save(orc);
        for (OrcamentoComercialItem item : itensPreparados) {
            item.setOrcamentoId(saved.getIdOrcamentoComercial());
        }
        List<OrcamentoComercialItem> savedItens = itemRepository.saveAll(itensPreparados);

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
    public OrcamentoResponse aprovar(
            Long id, Long empresaId, Long filialId, String userLogin, HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        verificarExpiracao(orc);
        if (orc.getStatus() == OrcamentoStatus.APROVADO) {
            return toResponse(orc);
        }
        if (orc.getStatus() != OrcamentoStatus.RASCUNHO && orc.getStatus() != OrcamentoStatus.ENVIADO) {
            throw new IllegalStateException("Orcamento com status " + orc.getStatus() + " nao pode ser aprovado.");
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
    public OrcamentoResponse cancelar(
            Long id, Long empresaId, Long filialId, HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        if (orc.getStatus() == OrcamentoStatus.CONVERTIDO) {
            throw new IllegalStateException("Orcamento ja convertido em venda nao pode ser cancelado.");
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
        if (orc.getStatus() == OrcamentoStatus.CANCELADO || orc.getStatus() == OrcamentoStatus.CONVERTIDO) {
            throw new IllegalStateException("Orcamento com status " + orc.getStatus() + " nao pode ser enviado.");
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
            HttpServletRequest httpRequest) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);

        if (orc.getStatus() == OrcamentoStatus.CONVERTIDO) {
            List<OrcamentoItemResponse> itens = itemRepository
                    .findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByOrdemAsc(id, empresaId, filialId)
                    .stream()
                    .map(OrcamentoItemResponse::from)
                    .toList();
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
                    itens);
        }

        verificarExpiracao(orc);
        if (orc.getStatus() != OrcamentoStatus.APROVADO) {
            throw new IllegalStateException(
                    "Somente orcamentos APROVADOS podem ser convertidos em venda. Status atual: " + orc.getStatus());
        }

        orc.setStatus(OrcamentoStatus.CONVERTIDO);
        orc.setVendaConvertidaId(request.vendaConvertidaId());
        orc.setConvertidoEm(LocalDateTime.now());
        OrcamentoComercial saved = orcamentoRepository.save(orc);

        List<OrcamentoItemResponse> itens = itemRepository
                .findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByOrdemAsc(id, empresaId, filialId)
                .stream()
                .map(OrcamentoItemResponse::from)
                .toList();

        tenantSupport.audit(
                "ORCAMENTO_CONVERTIDO_VENDA",
                "OrcamentoComercial",
                saved.getIdOrcamentoComercial(),
                OrcamentoStatus.APROVADO.name(),
                "vendaConvertidaId=" + saved.getVendaConvertidaId(),
                httpRequest,
                "Conversao idempotente de orcamento aprovado em venda.");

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
                itens);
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
            OrcamentoStatus status, Long empresaId, Long filialId, Pageable pageable) {
        Page<OrcamentoComercial> page = status == null
                ? orcamentoRepository.findByEmpresaIdAndFilialId(empresaId, filialId, pageable)
                : orcamentoRepository.findByEmpresaIdAndFilialIdAndStatus(empresaId, filialId, status, pageable);
        return PageResponse.from(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public byte[] gerarPropostaPdf(Long id, Long empresaId, Long filialId) {
        OrcamentoComercial orc = findScoped(id, empresaId, filialId);
        List<OrcamentoComercialItem> itens = itemRepository
                .findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByOrdemAsc(id, empresaId, filialId);
        return pdfGenerator.gerarProposta(orc, itens);
    }

    private void verificarExpiracao(OrcamentoComercial orc) {
        if (orc.getStatus() == OrcamentoStatus.EXPIRADO) {
            throw new IllegalStateException("Orcamento comercial expirado em " + orc.getValidade() + ".");
        }
        if (LocalDate.now().isAfter(orc.getValidade())
                && orc.getStatus() != OrcamentoStatus.CONVERTIDO
                && orc.getStatus() != OrcamentoStatus.CANCELADO) {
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

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
