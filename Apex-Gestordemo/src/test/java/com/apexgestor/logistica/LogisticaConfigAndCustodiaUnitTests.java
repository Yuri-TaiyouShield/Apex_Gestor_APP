package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import Model.Cliente;
import Model.ModalidadeEntrega;
import Model.Produto;
import Model.ProdutoVenda;
import Model.Usuario;
import Model.Venda;
import Model.VendaDevolucao;
import Model.VendaStatus;
import Repository.ProdutoRepository;
import Repository.VendaDevolucaoRepository;
import Repository.VendaRepository;
import Service.AuthorizationService;
import Service.EstoqueMovimentacaoService;
import Service.FinanceiroOperacionalService;
import Service.PrivacyGuardService;
import Service.VendaService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarItemRequest;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarModalidadeRequest;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarModalidadeResponse;
import com.apexgestor.logistica.config.LogisticaConfigService;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import DTO.VendaDevolucaoRequestDTO;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class LogisticaConfigAndCustodiaUnitTests {

    @Test
    void rbacEFeatureLogisticsDeliveryMapeadosParaPerfisOperacionais() {
        AuthorizationService auth = new AuthorizationService();

        assertThat(auth.roleHasPermission("MOTORISTA", ApexPermission.DELIVERY_VIEW)).isTrue();
        assertThat(auth.roleHasPermission("MOTORISTA", ApexPermission.POD_REGISTER)).isTrue();
        assertThat(auth.roleHasPermission("MOTORISTA", ApexPermission.OCCURRENCE_MANAGE)).isTrue();
        assertThat(auth.roleHasPermission("MOTORISTA", ApexPermission.FLEET_MANAGE)).isFalse();

        assertThat(auth.roleHasPermission("SEPARADOR", ApexPermission.PICKING_VIEW)).isTrue();
        assertThat(auth.roleHasPermission("SEPARADOR", ApexPermission.PICKING_EXECUTE)).isTrue();
        assertThat(auth.roleHasPermission("SEPARADOR", ApexPermission.PICKING_DIVERGENCE)).isTrue();
        assertThat(auth.roleHasPermission("SEPARADOR", ApexPermission.DISPATCH_AUTHORIZE)).isFalse();

        assertThat(auth.roleHasPermission("CONFERENTE", ApexPermission.CONFERENCE_EXECUTE)).isTrue();
        assertThat(auth.roleHasPermission("CONFERENTE", ApexPermission.CONFERENCE_APPROVE_DIVERGENCE)).isFalse();
        assertThat(auth.roleHasPermission("CONFERENTE", ApexPermission.LOADING_CONFIRM)).isTrue();
        assertThat(auth.roleHasPermission("SUPERVISOR", ApexPermission.CONFERENCE_APPROVE_DIVERGENCE)).isTrue();
        assertThat(auth.roleHasPermission("GERENTE", ApexPermission.CONFERENCE_APPROVE_DIVERGENCE)).isTrue();

        assertThat(auth.roleHasPermission("DESPACHANTE", ApexPermission.MANIFEST_MANAGE)).isTrue();
        assertThat(auth.roleHasPermission("DESPACHANTE", ApexPermission.DELIVERY_DISPATCH)).isTrue();
        assertThat(auth.roleHasPermission("ESTOQUISTA", ApexPermission.PICKING_EXECUTE)).isTrue();
        assertThat(auth.roleHasPermission("VENDEDOR", ApexPermission.DELIVERY_SCHEDULE)).isTrue();
        assertThat(auth.roleHasPermission("CAIXA", ApexPermission.DELIVERY_SCHEDULE)).isTrue();
        assertThat(auth.roleHasPermission("GERENTE", ApexPermission.LOGISTICS_CONFIG_MANAGE)).isTrue();
        assertThat(ApexFeature.fromCode("logistics_delivery")).isEqualTo(ApexFeature.LOGISTICS_DELIVERY);
    }

    @Test
    void classificarModalidadeDirecionaPesoOuExigeExpedicaoParaExpedicaoESeparaHibrido() {
        LogisticaParametroFilialRepository paramRepo = mock(LogisticaParametroFilialRepository.class);
        ProdutoRepository produtoRepo = mock(ProdutoRepository.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        LogisticaConfigService service = new LogisticaConfigService(paramRepo, produtoRepo, tenantSupport);

        LogisticaParametroFilial param = new LogisticaParametroFilial();
        param.setPesoLimiteRetiradaImediataKg(new BigDecimal("30.0000"));
        param.setVolumeLimiteRetiradaImediataM3(new BigDecimal("0.150000"));
        when(paramRepo.findByEmpresaIdAndFilialId(1L, 1L)).thenReturn(Optional.of(param));

        Produto parafuso = new Produto();
        parafuso.setIdProduto(10L);
        parafuso.setDescricao("Caixa Parafuso");
        parafuso.setQuantidadeEstoque(new BigDecimal("50.0000"));
        parafuso.setQuantidadeReservada(new BigDecimal("5.0000"));
        parafuso.setPesoBrutoKg(new BigDecimal("1.5000"));
        parafuso.setVolumeM3(new BigDecimal("0.002000"));
        parafuso.setDisponivelAreaVenda(true);
        parafuso.setExigeExpedicao(false);

        Produto cimento = new Produto();
        cimento.setIdProduto(20L);
        cimento.setDescricao("Saco Cimento 50kg");
        cimento.setQuantidadeEstoque(new BigDecimal("100.0000"));
        cimento.setQuantidadeReservada(BigDecimal.ZERO);
        cimento.setPesoBrutoKg(new BigDecimal("50.0000"));
        cimento.setVolumeM3(new BigDecimal("0.040000"));
        cimento.setDisponivelAreaVenda(false);
        cimento.setExigeExpedicao(true);

        when(produtoRepo.findFirstByIdProdutoAndEmpresaIdAndFilialId(10L, 1L, 1L)).thenReturn(Optional.of(parafuso));
        when(produtoRepo.findFirstByIdProdutoAndEmpresaIdAndFilialId(20L, 1L, 1L)).thenReturn(Optional.of(cimento));
        when(produtoRepo.findByIdProdutoInAndEmpresaIdAndFilialId(
                org.mockito.ArgumentMatchers.anyCollection(),
                org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.eq(1L)))
                .thenReturn(List.of(parafuso, cimento));

        ClassificarModalidadeResponse resp = service.classificarModalidade(
                new ClassificarModalidadeRequest(false, List.of(
                        new ClassificarItemRequest(10L, new BigDecimal("2.0000"), null),
                        new ClassificarItemRequest(20L, new BigDecimal("2.0000"), ModalidadeEntrega.RETIRADA_IMEDIATA))),
                1L, 1L);

        assertThat(resp.pedidoHibrido()).isTrue();
        assertThat(resp.modalidadeDominante()).isEqualTo(ModalidadeEntrega.RETIRADA_EXPEDICAO);
        assertThat(resp.itens()).hasSize(2);
        assertThat(resp.itens().get(0).modalidadeSugerida()).isEqualTo(ModalidadeEntrega.RETIRADA_IMEDIATA);
        assertThat(resp.itens().get(0).saldoVendavel()).isEqualByComparingTo("45.0000");
        assertThat(resp.itens().get(1).modalidadeSugerida()).isEqualTo(ModalidadeEntrega.RETIRADA_EXPEDICAO);
    }

    @Test
    void devolucaoParcialComFreteNaVendaNaoDistorceFatorLiquidoVenda() {
        VendaService vendaService = new VendaService();
        VendaRepository vendaRepo = mock(VendaRepository.class);
        VendaDevolucaoRepository devRepo = mock(VendaDevolucaoRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        EstoqueMovimentacaoService estSvc = mock(EstoqueMovimentacaoService.class);
        FinanceiroOperacionalService finSvc = mock(FinanceiroOperacionalService.class);
        Service.CreditoClienteService credSvc = mock(Service.CreditoClienteService.class);
        Service.AuditTrailService auditSvc = mock(Service.AuditTrailService.class);
        PrivacyGuardService privSvc = mock(PrivacyGuardService.class);
        Repository.VendaEventoRepository eventoRepo = mock(Repository.VendaEventoRepository.class);

        ReflectionTestUtils.setField(vendaService, "vendaRepository", vendaRepo);
        ReflectionTestUtils.setField(vendaService, "vendaDevolucaoRepository", devRepo);
        ReflectionTestUtils.setField(vendaService, "produtoRepository", prodRepo);
        ReflectionTestUtils.setField(vendaService, "estoqueMovimentacaoService", estSvc);
        ReflectionTestUtils.setField(vendaService, "financeiroOperacionalService", finSvc);
        ReflectionTestUtils.setField(vendaService, "creditoClienteService", credSvc);
        ReflectionTestUtils.setField(vendaService, "auditTrailService", auditSvc);
        ReflectionTestUtils.setField(vendaService, "privacyGuardService", privSvc);
        ReflectionTestUtils.setField(vendaService, "vendaEventoRepository", eventoRepo);

        Produto prod = new Produto();
        prod.setIdProduto(7L);
        prod.setDescricao("Piso Ceramico");
        prod.setCodigoBarras("7890000000007");
        prod.setStatus(1);
        prod.setQuantidadeEstoque(new BigDecimal("10.0000"));
        prod.setQuantidadeReservada(BigDecimal.ZERO);
        prod.setValorVenda(new BigDecimal("100.00"));
        prod.setCusto(new BigDecimal("60.00"));

        Venda venda = new Venda();
        venda.setIdVenda(50L);
        venda.setEmpresaId(1L);
        venda.setFilialId(1L);
        venda.setStatus(1);
        venda.setStatusOperacional(VendaStatus.FINALIZADA);
        venda.setCliente(new Cliente());
        venda.setUsuario(new Usuario());
        venda.setPagamentos(new ArrayList<>());
        venda.setValorFrete(new BigDecimal("50.00"));
        venda.setValorTotal(new BigDecimal("250.00")); // 200 mercadoria + 50 frete

        ProdutoVenda pv = new ProdutoVenda();
        pv.setProduto(prod);
        pv.setVenda(venda);
        pv.setQuantidade(new BigDecimal("2.0000"));
        pv.setPrecoUnitario(new BigDecimal("100.00"));
        pv.setPrecoTotal(new BigDecimal("200.00"));
        venda.setItens(List.of(pv));

        when(vendaRepo.findByIdVendaAndEmpresaIdAndFilialId(50L, 1L, 1L)).thenReturn(Optional.of(venda));
        when(prodRepo.findByIdProdutoAndEmpresaIdAndFilialId(7L, 1L, 1L)).thenReturn(Optional.of(prod));
        when(devRepo.findByVendaOriginalIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(50L, 1L, 1L))
                .thenReturn(List.of());
        when(devRepo.save(org.mockito.ArgumentMatchers.any(VendaDevolucao.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(privSvc.currentUserLogin(null)).thenReturn("gerente");

        VendaDevolucao dev = vendaService.registrarDevolucao(
                50L,
                new VendaDevolucaoRequestDTO("PARCIAL", "Avaria na unidade",
                        List.of(new VendaDevolucaoRequestDTO.ItemDTO(7L, null, BigDecimal.ONE))),
                1L, 1L, null, null);

        // 1 unidade de 100.00 deve gerar 100.00 de ajuste (sem embutir os 50.00 de frete!)
        assertThat(dev.getValorAjuste()).isEqualByComparingTo("100.00");
    }
}
