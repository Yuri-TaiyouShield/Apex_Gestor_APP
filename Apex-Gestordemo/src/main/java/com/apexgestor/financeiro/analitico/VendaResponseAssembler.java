package com.apexgestor.financeiro.analitico;

import DTO.VendaResponseDTO;
import Model.ProdutoVenda;
import Model.Venda;
import Model.VendaPagamento;
import Repository.VendaRepository;
import com.apexgestor.shared.pagination.PageResponse;
import java.util.List;
import java.util.Objects;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Montador transacional de {@link VendaResponseDTO} que inicializa colecoes lazy
 * dentro de transacao read-only sem mascarar excecoes em catch generico.
 */
@Component
public class VendaResponseAssembler {

    private final VendaQueryRepository vendaQueryRepository;
    private final VendaRepository vendaRepository;

    public VendaResponseAssembler(
            VendaQueryRepository vendaQueryRepository,
            VendaRepository vendaRepository) {
        this.vendaQueryRepository = vendaQueryRepository;
        this.vendaRepository = vendaRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<VendaResponseDTO> listarPaginado(Specification<Venda> spec, Pageable pageable) {
        Page<Venda> page = vendaQueryRepository.findAll(spec, pageable);
        page.getContent().forEach(this::initializeIfPersistent);
        return PageResponse.from(page, this::mapToDto);
    }

    @Transactional(readOnly = true)
    public VendaResponseDTO toResponse(Venda venda) {
        Objects.requireNonNull(venda, "venda obrigatoria");
        Venda resolved = venda;
        if (venda.getIdVenda() != null
                && (!Hibernate.isInitialized(venda.getItens()) || !Hibernate.isInitialized(venda.getPagamentos()))) {
            resolved = vendaRepository.findById(venda.getIdVenda()).orElse(venda);
        }
        initializeIfPersistent(resolved);
        return mapToDto(resolved);
    }

    private void initializeIfPersistent(Venda venda) {
        if (venda.getCliente() != null) {
            Hibernate.initialize(venda.getCliente());
        }
        if (venda.getUsuario() != null) {
            Hibernate.initialize(venda.getUsuario());
        }
        if (venda.getItens() != null) {
            Hibernate.initialize(venda.getItens());
            for (ProdutoVenda item : venda.getItens()) {
                if (item.getProduto() != null) {
                    Hibernate.initialize(item.getProduto());
                }
            }
        }
        if (venda.getPagamentos() != null) {
            Hibernate.initialize(venda.getPagamentos());
            for (VendaPagamento pagamento : venda.getPagamentos()) {
                if (pagamento.getFormaPagamento() != null) {
                    Hibernate.initialize(pagamento.getFormaPagamento());
                }
            }
        }
    }

    private VendaResponseDTO mapToDto(Venda venda) {
        List<VendaResponseDTO.ItemDTO> itens = venda.getItens() == null
                ? List.of()
                : venda.getItens().stream()
                        .map(item -> new VendaResponseDTO.ItemDTO(
                                item.getProduto() == null ? null : item.getProduto().getIdProduto(),
                                item.getProduto() == null ? null : item.getProduto().getDescricao(),
                                item.getQuantidade(),
                                item.getPrecoUnitario(),
                                item.getPrecoTotal(),
                                item.getValorBruto(),
                                item.getDescontoTipo(),
                                item.getDescontoPercentual(),
                                item.getDescontoValor(),
                                item.getUnidadeVenda(),
                                item.getFatorConversaoVenda(),
                                item.getQuantidadeEstoqueBaixada(),
                                item.getModalidadeEntrega(),
                                item.getQtdRetiradaImediata(),
                                item.getQtdRetiradaExpedicao(),
                                item.getQtdEntregaDomicilio()))
                        .toList();

        List<VendaResponseDTO.PagamentoDTO> pagamentos = venda.getPagamentos() == null
                ? List.of()
                : venda.getPagamentos().stream()
                        .map(pagamento -> new VendaResponseDTO.PagamentoDTO(
                                pagamento.getIdVendaPagamento(),
                                pagamento.getFormaPagamento() == null ? null : pagamento.getFormaPagamento().getIdFormaPagamento(),
                                pagamento.getFormaPagamento() == null ? null : pagamento.getFormaPagamento().getNome(),
                                pagamento.getValorPago(),
                                pagamento.getNumeroParcelas(),
                                pagamento.getCreditoId(),
                                pagamento.getStatusPagamento(),
                                pagamento.getTaxaPercentual(),
                                pagamento.getValorTaxa(),
                                pagamento.getValorLiquido(),
                                pagamento.getBandeira(),
                                pagamento.getCodigoAutorizacao(),
                                pagamento.getNsu(),
                                pagamento.getDataVencimento()))
                        .toList();

        return new VendaResponseDTO(
                venda.getIdVenda(),
                venda.getCliente() == null ? null : venda.getCliente().getIdCliente(),
                venda.getCliente() == null ? null : venda.getCliente().getNomeRazao(),
                venda.getUsuario() == null ? null : venda.getUsuario().getIdUsuario(),
                venda.getUsuario() == null ? null : venda.getUsuario().getNome(),
                venda.getNumeroVenda(),
                status(venda),
                venda.getValorTotal(),
                venda.getDesconto(),
                venda.getObservacao(),
                venda.getEmpresaId(),
                venda.getFilialId(),
                venda.getCaixaSessaoId(),
                venda.getCondicaoPagamentoId(),
                venda.getFormaPagamentoRealId(),
                venda.getValorRecebido(),
                venda.getTroco(),
                venda.getDiferenca(),
                venda.getDataVenda(),
                venda.getEnviadoCaixaEm(),
                venda.getRecebidoCaixaEm(),
                venda.getFinalizadoEm(),
                venda.getMotivoRecusa(),
                itens,
                pagamentos,
                venda.getValorBruto(),
                venda.getDescontoTipo(),
                venda.getDescontoPercentual(),
                venda.getMotivoDesconto(),
                venda.getObservacaoEntrega(),
                venda.getObservacaoFinanceira(),
                venda.getValorPagoParcial(),
                venda.getValorSaldoPendente(),
                venda.getValorFrete(),
                venda.getTipoEntrega(),
                venda.getEnderecoEntregaId());
    }

    private String status(Venda venda) {
        return venda.getStatusOperacional() == null
                ? (venda.getStatus() == 0 ? "CANCELADA" : "FINALIZADA")
                : venda.getStatusOperacional().name();
    }
}
