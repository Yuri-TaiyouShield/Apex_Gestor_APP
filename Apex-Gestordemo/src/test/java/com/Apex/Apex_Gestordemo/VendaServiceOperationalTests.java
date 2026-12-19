package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import DTO.RecebimentoVendaRequestDTO;
import Model.*;
import Repository.*;
import Service.*;
import com.apexgestor.shared.web.TenantContextMissingException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

@ExtendWith(MockitoExtension.class)
class VendaServiceOperationalTests {
    @InjectMocks private VendaService service;
    @Mock private VendaRepository vendaRepository;
    @Mock private ProdutoRepository produtoRepository;
    @Mock private ClienteRepository clienteRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private FormaPagamentoRepository formaPagamentoRepository;
    @Mock private CondicaoPagamentoRepository condicaoPagamentoRepository;
    @Mock private VendaPagamentoRepository vendaPagamentoRepository;
    @Mock private VendaEventoRepository vendaEventoRepository;
    @Mock private VendaDevolucaoRepository vendaDevolucaoRepository;
    @Mock private EstoqueMovimentacaoService estoqueMovimentacaoService;
    @Mock private CaixaService caixaService;
    @Mock private FinanceiroOperacionalService financeiroOperacionalService;
    @Mock private CreditoClienteService creditoClienteService;
    @Mock private AuditTrailService auditTrailService;
    @Mock private PrivacyGuardService privacyGuardService;

    private Produto produto;
    private Cliente cliente;
    private Usuario vendedor;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        produto = new Produto();
        produto.setIdProduto(3L);
        produto.setDescricao("Produto testavel");
        produto.setCodigoBarras("7890000000001");
        produto.setStatus(1);
        produto.setQuantidadeEstoque(BigDecimal.valueOf(10));
        produto.setCusto(new BigDecimal("4.00"));
        produto.setValorVenda(new BigDecimal("10.00"));
        produto.setEmpresaId(1L);
        produto.setFilialId(2L);
        cliente = new Cliente(); cliente.setIdCliente(4L); cliente.setNomeRazao("Cliente");
        vendedor = new Usuario(); vendedor.setIdUsuario(5L); vendedor.setNome("Vendedor");
        request = new MockHttpServletRequest();
        lenient().when(privacyGuardService.currentUserLogin(any())).thenReturn("vendedor");
        lenient().when(vendaRepository.save(any(Venda.class))).thenAnswer(invocation -> {
            Venda venda = invocation.getArgument(0);
            if (venda.getIdVenda() == null) venda.setIdVenda(11L);
            return venda;
        });
    }

    @Test
    void vendedorEnviaAoCaixaSemBaixarEstoque() {
        when(clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(4L, 1L, 2L)).thenReturn(Optional.of(cliente));
        when(usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(5L, 1L, 2L)).thenReturn(Optional.of(vendedor));
        when(produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(3L, 1L, 2L)).thenReturn(Optional.of(produto));
        Venda venda = vendaParaTeste();

        Venda criada = service.realizarVenda(venda, 1L, 2L, request);

        assertThat(criada.getStatusOperacional()).isEqualTo(VendaStatus.AGUARDANDO_CAIXA);
        assertThat(criada.getNumeroVenda()).isEqualTo("V-2-00000011");
        assertThat(criada.getValorTotal()).isEqualByComparingTo("20.00");
        assertThat(produto.getQuantidadeEstoque()).isEqualByComparingTo("10");
        verify(estoqueMovimentacaoService, never()).registrar(any(), any(), any(BigDecimal.class), any(BigDecimal.class), any(BigDecimal.class), any(), any(), any());
        verify(vendaEventoRepository).save(argThat(e -> "ENVIADA_CAIXA".equals(e.getEvento())));
        verify(auditTrailService).registrarPrivacidadeNaTransacaoAtual(
                eq("VENDA_ENVIADA_CAIXA"), eq("Venda"), eq(11L), eq("Vendas"), isNull(), anyString(), eq(request), anyString());
        verify(auditTrailService, never()).registrarPrivacidade(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void caixaFinalizaPagamentoBaixaEstoqueEGeraFinanceiro() {
        Venda venda = vendaParaTeste();
        venda.setIdVenda(11L); venda.setEmpresaId(1L); venda.setFilialId(2L);
        venda.setCliente(cliente); venda.setUsuario(vendedor); venda.setValorTotal(new BigDecimal("20.00"));
        venda.setStatusOperacional(VendaStatus.AGUARDANDO_CAIXA); venda.setPagamentos(new ArrayList<>());
        venda.getItens().get(0).setVenda(venda); venda.getItens().get(0).setProduto(produto);
        when(vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(11L, 1L, 2L)).thenReturn(Optional.of(venda));
        when(produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(3L, 1L, 2L)).thenReturn(Optional.of(produto));
        CaixaSessao caixa = new CaixaSessao(); caixa.setIdCaixaSessao(8L); caixa.setStatus(CaixaStatus.ABERTO);
        when(caixaService.caixaAberto(request)).thenReturn(Optional.of(caixa));
        FormaPagamento forma = new FormaPagamento(); forma.setIdFormaPagamento(9L); forma.setNome("Dinheiro");
        when(formaPagamentoRepository.findVisibleById(9L, 1L, 2L)).thenReturn(Optional.of(forma));

        Venda finalizada = service.receberNoCaixa(11L,
                new RecebimentoVendaRequestDTO(9L, new BigDecimal("25.00"), 1), 1L, 2L, request);

        assertThat(finalizada.getStatusOperacional()).isEqualTo(VendaStatus.FINALIZADA);
        assertThat(finalizada.getTroco()).isEqualByComparingTo("5.00");
        assertThat(finalizada.isEstoqueMovimentado()).isTrue();
        assertThat(produto.getQuantidadeEstoque()).isEqualByComparingTo("8");
        verify(caixaService).registrarVenda(new BigDecimal("20.00"), 11L, request);
        verify(financeiroOperacionalService).registrarVendaFinalizada(venda, request);
        assertThat(finalizada.getPagamentos()).hasSize(1);
    }

    @Test
    void caixaRecusaComMotivoEDevolveParaAtendimento() {
        Venda venda = vendaParaTeste(); venda.setIdVenda(11L); venda.setEmpresaId(1L); venda.setFilialId(2L);
        venda.setStatusOperacional(VendaStatus.AGUARDANDO_CAIXA);
        when(vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(11L, 1L, 2L)).thenReturn(Optional.of(venda));

        Venda recusada = service.recusarNoCaixa(11L, "Preço divergente", 1L, 2L, request);

        assertThat(recusada.getStatusOperacional()).isEqualTo(VendaStatus.EM_ATENDIMENTO);
        assertThat(recusada.getMotivoRecusa()).isEqualTo("Preço divergente");
        verify(vendaEventoRepository).save(argThat(e -> "RECUSADA_CAIXA".equals(e.getEvento())));
    }

    @Test
    void cancelarVendaSemTenantFalhaFechadoComTenantContextMissingException() {
        assertThatThrownBy(() -> service.cancelarVenda(11L))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> service.cancelarVenda(11L, null, 2L))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> service.cancelarVenda(11L, 1L, 0L, "Erro", request))
                .isInstanceOf(TenantContextMissingException.class);
        verify(vendaRepository, never()).findById(any());
        verify(caixaService, never()).registrarEstornoVenda(any(), any(), any(), any(), any(), any());
    }

    @Test
    void cancelarVendaEmDinheiroComTrocoEstornaLiquidoSemSuperEstornarCaixa() {
        FormaPagamento dinheiro = new FormaPagamento();
        dinheiro.setIdFormaPagamento(9L);
        dinheiro.setNome("Dinheiro");
        dinheiro.setModalidadePadrao("DINHEIRO");

        // Caso 1: registro legado/bruto em que valorPago (100.00) inclui valorTroco (20.00) sobre venda de 80.00
        Venda vendaBruta = vendaParaTeste();
        vendaBruta.setIdVenda(11L);
        vendaBruta.setEmpresaId(1L);
        vendaBruta.setFilialId(2L);
        vendaBruta.setCaixaSessaoId(8L);
        vendaBruta.setValorTotal(new BigDecimal("80.00"));
        vendaBruta.setStatusOperacional(VendaStatus.FINALIZADA);
        VendaPagamento pagBruto = new VendaPagamento();
        pagBruto.setVenda(vendaBruta);
        pagBruto.setFormaPagamento(dinheiro);
        pagBruto.setValorPago(new BigDecimal("100.00"));
        pagBruto.setValorTroco(new BigDecimal("20.00"));
        pagBruto.setStatusPagamento("RECEBIDO");
        vendaBruta.setPagamentos(new ArrayList<>(List.of(pagBruto)));
        when(vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(11L, 1L, 2L)).thenReturn(Optional.of(vendaBruta));

        Venda canceladaBruta = service.cancelarVenda(11L, 1L, 2L, "Desistencia do cliente", request);

        assertThat(canceladaBruta.getStatusOperacional()).isEqualTo(VendaStatus.CANCELADA);
        assertThat(pagBruto.getStatusPagamento()).isEqualTo("CANCELADO");
        verify(caixaService).registrarEstornoVenda(
                8L, new BigDecimal("80.00"), 11L, 1L, 2L, request);

        // Caso 2: fluxo receberNoCaixa onde valorPago ja foi salvo liquido (20.00) com valorTroco (5.00)
        Venda vendaLiquida = vendaParaTeste();
        vendaLiquida.setIdVenda(12L);
        vendaLiquida.setEmpresaId(1L);
        vendaLiquida.setFilialId(2L);
        vendaLiquida.setCaixaSessaoId(8L);
        vendaLiquida.setValorTotal(new BigDecimal("20.00"));
        vendaLiquida.setStatusOperacional(VendaStatus.FINALIZADA);
        VendaPagamento pagLiquido = new VendaPagamento();
        pagLiquido.setVenda(vendaLiquida);
        pagLiquido.setFormaPagamento(dinheiro);
        pagLiquido.setValorPago(new BigDecimal("20.00"));
        pagLiquido.setValorTroco(new BigDecimal("5.00"));
        pagLiquido.setStatusPagamento("RECEBIDO");
        vendaLiquida.setPagamentos(new ArrayList<>(List.of(pagLiquido)));
        when(vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(12L, 1L, 2L)).thenReturn(Optional.of(vendaLiquida));

        service.cancelarVenda(12L, 1L, 2L, "Estorno exato", request);

        verify(caixaService).registrarEstornoVenda(
                8L, new BigDecimal("20.00"), 12L, 1L, 2L, request);
    }

    private Venda vendaParaTeste() {
        Venda venda = new Venda(); venda.setCliente(cliente); venda.setUsuario(vendedor); venda.setDesconto(BigDecimal.ZERO);
        Produto referencia = new Produto(); referencia.setIdProduto(3L);
        ProdutoVenda item = new ProdutoVenda(); item.setProduto(referencia); item.setQuantidade(BigDecimal.valueOf(2));
        venda.setItens(new ArrayList<>(List.of(item))); venda.setPagamentos(new ArrayList<>());
        return venda;
    }
}
