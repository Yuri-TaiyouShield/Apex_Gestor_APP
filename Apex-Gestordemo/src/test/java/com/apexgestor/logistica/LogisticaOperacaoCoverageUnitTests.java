package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import Model.EstoqueMovimentacao;
import Model.ModalidadeEntrega;
import Model.Produto;
import Model.TipoMovimentacaoEstoque;
import Model.Usuario;
import Model.Venda;
import Repository.ClienteRepository;
import Repository.EnderecoRepository;
import Repository.FilialRepository;
import Repository.ProdutoRepository;
import Repository.ProdutoVendaRepository;
import Repository.UsuarioRepository;
import com.apexgestor.financeiro.analitico.VendaQueryRepository;
import Repository.VendaRepository;
import Service.EstoqueMovimentacaoService;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.entrega.EntregaPedidoItemRepository;
import com.apexgestor.comercial.entrega.EntregaPedidoRepository;
import com.apexgestor.fiscal.repository.NotaFiscalSaidaRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoDtos.CalendarioAgendamentoDiaResponse;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItemRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoService;
import com.apexgestor.logistica.cadastro.LogisticaAjudanteRepository;
import com.apexgestor.logistica.cadastro.LogisticaBloqueioCalendario;
import com.apexgestor.logistica.cadastro.LogisticaBloqueioCalendarioRepository;
import com.apexgestor.logistica.cadastro.LogisticaJanelaAtendimento;
import com.apexgestor.logistica.cadastro.LogisticaJanelaAtendimentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotivoOcorrenciaRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotoristaRepository;
import com.apexgestor.logistica.cadastro.LogisticaRegiaoEntregaRepository;
import com.apexgestor.logistica.cadastro.LogisticaRotaRepository;
import com.apexgestor.logistica.cadastro.LogisticaVeiculoRepository;
import com.apexgestor.logistica.cadastro.LogisticaCapacidadeDia;
import com.apexgestor.logistica.cadastro.LogisticaCapacidadeDiaRepository;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.*;
import com.apexgestor.logistica.carga.CargaRomaneioService;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaAjudante;
import com.apexgestor.logistica.carga.LogisticaCargaAjudanteRepository;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.LogisticaCargaParadaRepository;
import com.apexgestor.logistica.carga.LogisticaCargaRepository;
import com.apexgestor.logistica.carga.LogisticaCarregamentoRegistroRepository;
import com.apexgestor.logistica.carga.ParadaStatus;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.logistica.custodia.CustodiaLogisticaService;
import com.apexgestor.logistica.custodia.CustodiaStatus;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimento;
import com.apexgestor.logistica.custodia.LogisticaCustodiaMovimentoRepository;
import com.apexgestor.logistica.custodia.TipoMovimentoCustodia;
import com.apexgestor.logistica.integracao.LogisticsNotificationOutboxService;
import com.apexgestor.logistica.ocorrencia.AcaoDestinoRetorno;
import com.apexgestor.logistica.ocorrencia.CondicaoFisicaRetorno;
import com.apexgestor.logistica.ocorrencia.EncaminhamentoOcorrencia;
import com.apexgestor.logistica.ocorrencia.LogisticaOcorrencia;
import com.apexgestor.logistica.ocorrencia.LogisticaOcorrenciaRepository;
import com.apexgestor.logistica.ocorrencia.LogisticaRetornoItem;
import com.apexgestor.logistica.ocorrencia.LogisticaRetornoItemRepository;
import com.apexgestor.logistica.ocorrencia.LogisticaRetornoMercadoria;
import com.apexgestor.logistica.ocorrencia.LogisticaRetornoMercadoriaRepository;
import com.apexgestor.logistica.ocorrencia.OcorrenciaLogisticaService;
import com.apexgestor.logistica.ocorrencia.OcorrenciaRetornoDtos.*;
import com.apexgestor.logistica.ocorrencia.RetornoMercadoriaService;
import com.apexgestor.logistica.ocorrencia.StatusOcorrenciaLogistica;
import com.apexgestor.logistica.ocorrencia.StatusRetornoMercadoria;
import com.apexgestor.logistica.ordem.LogisticaOrdemDocumento;
import com.apexgestor.logistica.ordem.LogisticaOrdemDocumentoRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntrega;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItem;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaItemRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemEntregaRepository;
import com.apexgestor.logistica.ordem.LogisticaOrdemVolume;
import com.apexgestor.logistica.ordem.LogisticaOrdemVolumeRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.*;
import com.apexgestor.logistica.ordem.OrdemEntregaQrSupport;
import com.apexgestor.logistica.ordem.OrdemEntregaService;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.ordem.TipoDocumentoOrdem;
import com.apexgestor.logistica.relatorio.LogisticaAnaliticoRepository;
import com.apexgestor.logistica.relatorio.LogisticaKpiService;
import com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos.*;
import com.apexgestor.logistica.separacao.LogisticaConferenciaRepository;
import com.apexgestor.logistica.separacao.LogisticaDivergenciaSeparacao;
import com.apexgestor.logistica.separacao.LogisticaDivergenciaSeparacaoRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItem;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItemRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLote;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLoteRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoRateioRepository;
import com.apexgestor.logistica.separacao.SeparacaoStatus;
import com.apexgestor.logistica.transporte.AcompanhamentoEntregaService;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntregaRepository;
import com.apexgestor.logistica.transporte.LogisticaEvidenciaArquivoRepository;
import com.apexgestor.logistica.transporte.LogisticaHistoricoEventoRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.server.ResponseStatusException;

class LogisticaOperacaoCoverageUnitTests {

    private static final Long EMP = 1L;
    private static final Long FIL = 2L;
    private static final Long UID = 10L;
    private static final String LOGIN = "op.log";

    @Test
    void custodiaEstornarPorCancelamentoVendaLiberaReservaCustodiaEAgendamentos() {
        LogisticaCustodiaMovimentoRepository custodiaRepo = mock(LogisticaCustodiaMovimentoRepository.class);
        ProdutoRepository produtoRepo = mock(ProdutoRepository.class);
        LogisticaAgendamentoRepository agRepo = mock(LogisticaAgendamentoRepository.class);
        LogisticaAgendamentoItemRepository agItemRepo = mock(LogisticaAgendamentoItemRepository.class);
        LogisticaCapacidadeDiaRepository capRepo = mock(LogisticaCapacidadeDiaRepository.class);

        CustodiaLogisticaService service = new CustodiaLogisticaService(
                custodiaRepo, produtoRepo, agRepo, agItemRepo, capRepo);

        service.estornarPorCancelamentoVenda(null, LOGIN);

        Venda venda = new Venda();
        venda.setIdVenda(50L);
        venda.setEmpresaId(EMP);
        venda.setFilialId(FIL);

        LogisticaCustodiaMovimento mRes = new LogisticaCustodiaMovimento();
        mRes.setProdutoId(100L);
        mRes.setTipoMovimento(TipoMovimentoCustodia.RESERVA_PRE_CAIXA);
        mRes.setStatusCustodia(CustodiaStatus.RESERVADO);
        mRes.setQuantidade(new BigDecimal("4.0000"));

        LogisticaCustodiaMovimento mCust = new LogisticaCustodiaMovimento();
        mCust.setProdutoId(100L);
        mCust.setTipoMovimento(TipoMovimentoCustodia.ENTRADA_CUSTODIA_CAIXA);
        mCust.setStatusCustodia(CustodiaStatus.EM_CUSTODIA);
        mCust.setQuantidade(new BigDecimal("4.0000"));

        LogisticaCustodiaMovimento mEstParcial = new LogisticaCustodiaMovimento();
        mEstParcial.setProdutoId(100L);
        mEstParcial.setTipoMovimento(TipoMovimentoCustodia.ESTORNO_CANCELAMENTO);
        mEstParcial.setStatusCustodia(CustodiaStatus.ESTORNADO);
        mEstParcial.setQuantidade(new BigDecimal("1.0000"));

        when(custodiaRepo.findByVendaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(50L, EMP, FIL))
                .thenReturn(List.of(mRes, mCust, mEstParcial));
        when(custodiaRepo.findByEmpresaIdAndIdempotencyKey(eq(EMP), any())).thenReturn(Optional.empty());

        Produto prod = new Produto();
        prod.setIdProduto(100L);
        prod.setQuantidadeReservada(new BigDecimal("4.0000"));
        when(produtoRepo.findLockedByIdProdutoAndEmpresaIdAndFilialId(100L, EMP, FIL)).thenReturn(Optional.of(prod));

        LogisticaAgendamento agAtivo = new LogisticaAgendamento();
        agAtivo.setIdLogisticaAgendamento(70L);
        agAtivo.setEmpresaId(EMP);
        agAtivo.setFilialId(FIL);
        agAtivo.setStatus(AgendamentoStatus.AGENDADO);
        agAtivo.setCapacidadeDiaId(88L);
        agAtivo.setPesoTotalKg(new BigDecimal("20"));
        agAtivo.setVolumeTotalM3(new BigDecimal("0.5"));

        LogisticaAgendamento agConc = new LogisticaAgendamento();
        agConc.setIdLogisticaAgendamento(71L);
        agConc.setStatus(AgendamentoStatus.CONCLUIDO);

        when(agRepo.findByVendaIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmAsc(
                50L, EMP, FIL, AgendamentoStatus.CANCELADO)).thenReturn(List.of(agAtivo, agConc));

        LogisticaCapacidadeDia slot = new LogisticaCapacidadeDia();
        slot.setIdLogisticaCapacidadeDia(88L);
        slot.setPedidosAlocados(2);
        slot.setPesoAlocadoKg(new BigDecimal("50"));
        slot.setVolumeAlocadoM3(new BigDecimal("1.0"));
        when(capRepo.findLockedByIdLogisticaCapacidadeDiaAndEmpresaIdAndFilialId(88L, EMP, FIL))
                .thenReturn(Optional.of(slot));

        service.estornarPorCancelamentoVenda(venda, LOGIN);

        assertThat(prod.getQuantidadeReservada()).isEqualByComparingTo("0.0000");
        assertThat(agAtivo.getStatus()).isEqualTo(AgendamentoStatus.CANCELADO);
        assertThat(agConc.getStatus()).isEqualTo(AgendamentoStatus.CONCLUIDO);
        assertThat(slot.getPedidosAlocados()).isEqualTo(1);
        verify(produtoRepo).save(prod);
        verify(agRepo).save(agAtivo);
    }

    @SuppressWarnings("unchecked")
    @Test
    void ordemEntregaServiceCobreListarVolumesDocumentosCancelarEReimpressao() {
        LogisticaOrdemEntregaRepository ordemRepo = mock(LogisticaOrdemEntregaRepository.class);
        LogisticaOrdemEntregaItemRepository itemRepo = mock(LogisticaOrdemEntregaItemRepository.class);
        LogisticaOrdemVolumeRepository volRepo = mock(LogisticaOrdemVolumeRepository.class);
        LogisticaOrdemDocumentoRepository docRepo = mock(LogisticaOrdemDocumentoRepository.class);
        LogisticaAgendamentoRepository agRepo = mock(LogisticaAgendamentoRepository.class);
        LogisticaAgendamentoItemRepository agItemRepo = mock(LogisticaAgendamentoItemRepository.class);
        LogisticaSeparacaoLoteRepository sepLoteRepo = mock(LogisticaSeparacaoLoteRepository.class);
        LogisticaSeparacaoItemRepository sepItemRepo = mock(LogisticaSeparacaoItemRepository.class);
        LogisticaSeparacaoRateioRepository sepRatRepo = mock(LogisticaSeparacaoRateioRepository.class);
        LogisticaConferenciaRepository confRepo = mock(LogisticaConferenciaRepository.class);
        LogisticaJanelaAtendimentoRepository janRepo = mock(LogisticaJanelaAtendimentoRepository.class);
        LogisticaCargaParadaRepository paradaRepo = mock(LogisticaCargaParadaRepository.class);
        LogisticaCargaRepository cargaRepo = mock(LogisticaCargaRepository.class);
        LogisticaParametroFilialRepository paramRepo = mock(LogisticaParametroFilialRepository.class);
        VendaRepository vendaRepo = mock(VendaRepository.class);
        ProdutoVendaRepository pvRepo = mock(ProdutoVendaRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        ClienteRepository cliRepo = mock(ClienteRepository.class);
        EnderecoRepository endRepo = mock(EnderecoRepository.class);
        NotaFiscalSaidaRepository nfRepo = mock(NotaFiscalSaidaRepository.class);
        OrdemEntregaQrSupport qrSupport = new OrdemEntregaQrSupport("test-hmac-secret-logistica-2026");
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        OrdemEntregaService service = new OrdemEntregaService(
                ordemRepo, itemRepo, volRepo, docRepo, agRepo, agItemRepo, sepLoteRepo, sepItemRepo,
                sepRatRepo, confRepo, janRepo, paradaRepo, cargaRepo, paramRepo, vendaRepo, pvRepo,
                prodRepo, cliRepo, endRepo, nfRepo, qrSupport, tenantSupport);

        LogisticaOrdemEntrega oe = new LogisticaOrdemEntrega();
        oe.setIdLogisticaOrdemEntrega(11L);
        oe.setEmpresaId(EMP);
        oe.setFilialId(FIL);
        oe.setNumeroOrdem("OE-0011");
        oe.setQrTokenSalt("salt11");
        oe.setStatus(OrdemEntregaStatus.AGUARDANDO_CARREGAMENTO);
        oe.setQuantidadeVolumes(1);

        LogisticaOrdemEntregaItem oei = new LogisticaOrdemEntregaItem();
        oei.setIdLogisticaOrdemEntregaItem(21L);
        oei.setOrdemEntregaId(11L);
        oei.setVendaId(300L);
        oei.setProdutoId(400L);
        oei.setDescricaoProduto("Piso");
        oei.setQuantidadeProgramada(new BigDecimal("2.0000"));

        Venda venda = new Venda();
        venda.setIdVenda(300L);
        venda.setNumeroVenda("VD-300");

        LogisticaOrdemVolume v1 = new LogisticaOrdemVolume();
        v1.setIdLogisticaOrdemVolume(31L);
        v1.setOrdemEntregaId(11L);
        v1.setCodigoVolume("OE-0011-V01");
        v1.setNumeroSequencia(1);
        v1.setTotalVolumes(1);
        v1.setCarregado(false);

        LogisticaOrdemDocumento doc1 = new LogisticaOrdemDocumento();
        doc1.setIdLogisticaOrdemDocumento(41L);
        doc1.setOrdemEntregaId(11L);
        doc1.setTipoDocumento(TipoDocumentoOrdem.NFE);
        doc1.setNumeroDocumento("12345");

        Pageable pageable = PageRequest.of(0, 10);
        when(itemRepo.findByVendaIdInAndEmpresaIdAndFilialId(List.of(999L), EMP, FIL)).thenReturn(List.of());
        assertThat(service.listar(null, null, 999L, null, null, null, null, EMP, FIL, pageable).content()).isEmpty();

        when(itemRepo.findByVendaIdInAndEmpresaIdAndFilialId(List.of(300L), EMP, FIL)).thenReturn(List.of(oei));
        when(ordemRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(oe)));
        when(itemRepo.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(List.of(11L), EMP, FIL))
                .thenReturn(List.of(oei));
        when(volRepo.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(List.of(11L), EMP, FIL))
                .thenReturn(List.of(v1));
        when(docRepo.findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemDocumentoAsc(List.of(11L), EMP, FIL))
                .thenReturn(List.of(doc1));
        when(vendaRepo.findByIdVendaInAndEmpresaIdAndFilialId(anyCollection(), eq(EMP), eq(FIL))).thenReturn(List.of(venda));

        assertThat(service.listar(OrdemEntregaStatus.AGUARDANDO_CARREGAMENTO, 1L, 300L, 2L,
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), "OE-0011", EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.toResponses(List.of(), EMP, FIL)).isEmpty();

        when(ordemRepo.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(11L, EMP, FIL)).thenReturn(Optional.of(oe));
        when(paradaRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialId(11L, EMP, FIL)).thenReturn(List.of());
        when(itemRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(11L, EMP, FIL))
                .thenReturn(List.of(oei));
        when(volRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(11L, EMP, FIL))
                .thenReturn(List.of(v1));
        when(docRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemDocumentoAsc(11L, EMP, FIL))
                .thenReturn(List.of(doc1));

        // Adicionar volume
        OrdemEntregaResponse addVol = service.adicionarVolume(11L,
                new CriarVolumeRequest(new BigDecimal("10"), new BigDecimal("0.1"), "Caixa extra"), EMP, FIL, req);
        assertThat(addVol.quantidadeVolumes()).isEqualTo(2);

        // Remover volume (sucesso e conflito carregado)
        when(volRepo.findLockedByIdLogisticaOrdemVolumeAndOrdemEntregaIdAndEmpresaIdAndFilialId(31L, 11L, EMP, FIL))
                .thenReturn(Optional.of(v1));
        service.removerVolume(11L, 31L, EMP, FIL, req);
        verify(volRepo).delete(v1);

        v1.setCarregado(true);
        assertThatThrownBy(() -> service.removerVolume(11L, 31L, EMP, FIL, req))
                .isInstanceOf(ResponseStatusException.class);

        // Vincular / Remover documento
        VincularDocumentoRequest docReq = new VincularDocumentoRequest(TipoDocumentoOrdem.NFE, 77L, "98765", "chave", "obs");
        service.vincularDocumento(11L, docReq, EMP, FIL, req);
        verify(docRepo).save(any(LogisticaOrdemDocumento.class));

        when(docRepo.existsByOrdemEntregaIdAndTipoDocumentoAndReferenciaIdAndEmpresaIdAndFilialId(
                11L, TipoDocumentoOrdem.NFE, 77L, EMP, FIL)).thenReturn(true);
        service.vincularDocumento(11L, docReq, EMP, FIL, req);

        when(docRepo.findByIdLogisticaOrdemDocumentoAndOrdemEntregaIdAndEmpresaIdAndFilialId(41L, 11L, EMP, FIL))
                .thenReturn(Optional.of(doc1));
        service.removerDocumento(11L, 41L, EMP, FIL, req);
        verify(docRepo).delete(doc1);

        // Reimpressao PDF
        assertThat(service.registrarReimpressaoPdf(11L, EMP, FIL, req).reimpressoesCount()).isEqualTo(1);

        // Cancelar: bloqueado por carga ativa -> sucesso -> ja cancelada idempotente -> vincular doc em cancelada
        LogisticaCargaParada paradaAtiva = new LogisticaCargaParada();
        paradaAtiva.setCargaId(500L);
        LogisticaCarga cargaAtiva = new LogisticaCarga();
        cargaAtiva.setIdLogisticaCarga(500L);
        cargaAtiva.setStatus(CargaStatus.PLANEJADA);
        when(paradaRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialId(11L, EMP, FIL)).thenReturn(List.of(paradaAtiva));
        when(cargaRepo.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(500L, EMP, FIL)).thenReturn(Optional.of(cargaAtiva));
        assertThatThrownBy(() -> service.cancelar(11L, new CancelarOrdemEntregaRequest("Cliente desistiu"), EMP, FIL, req))
                .isInstanceOf(ResponseStatusException.class);

        when(paradaRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialId(11L, EMP, FIL)).thenReturn(List.of());
        OrdemEntregaResponse cancResp = service.cancelar(11L, new CancelarOrdemEntregaRequest("Cliente desistiu"), EMP, FIL, req);
        assertThat(cancResp.status()).isEqualTo(OrdemEntregaStatus.CANCELADA);
        assertThat(service.cancelar(11L, new CancelarOrdemEntregaRequest("Retry"), EMP, FIL, req).status())
                .isEqualTo(OrdemEntregaStatus.CANCELADA);
        assertThatThrownBy(() -> service.vincularDocumento(11L, docReq, EMP, FIL, req))
                .isInstanceOf(IllegalStateException.class);

        oe.setStatus(OrdemEntregaStatus.ENTREGUE);
        assertThatThrownBy(() -> service.cancelar(11L, new CancelarOrdemEntregaRequest("Nao pode"), EMP, FIL, req))
                .isInstanceOf(ResponseStatusException.class);
    }

    @SuppressWarnings("unchecked")
    @Test
    void retornoEOcorrenciaServicesCobremRamosRestantesDeTriagemEncerramentoEListagem() {
        LogisticaRetornoMercadoriaRepository retRepo = mock(LogisticaRetornoMercadoriaRepository.class);
        LogisticaRetornoItemRepository retItemRepo = mock(LogisticaRetornoItemRepository.class);
        LogisticaCargaRepository cargaRepo = mock(LogisticaCargaRepository.class);
        LogisticaCargaParadaRepository paradaRepo = mock(LogisticaCargaParadaRepository.class);
        LogisticaOrdemEntregaRepository ordemRepo = mock(LogisticaOrdemEntregaRepository.class);
        LogisticaOrdemEntregaItemRepository oeItemRepo = mock(LogisticaOrdemEntregaItemRepository.class);
        LogisticaAgendamentoRepository agRepo = mock(LogisticaAgendamentoRepository.class);
        LogisticaCustodiaMovimentoRepository custRepo = mock(LogisticaCustodiaMovimentoRepository.class);
        LogisticaHistoricoEventoRepository histRepo = mock(LogisticaHistoricoEventoRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        VendaRepository vendaRepo = mock(VendaRepository.class);
        ProdutoVendaRepository pvRepo = mock(ProdutoVendaRepository.class);
        CustodiaLogisticaService custService = mock(CustodiaLogisticaService.class);
        EstoqueMovimentacaoService estService = mock(EstoqueMovimentacaoService.class);
        AcompanhamentoEntregaService acompService = mock(AcompanhamentoEntregaService.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        RetornoMercadoriaService retService = new RetornoMercadoriaService(
                retRepo, retItemRepo, cargaRepo, paradaRepo, ordemRepo, oeItemRepo, agRepo, custRepo,
                histRepo, prodRepo, vendaRepo, pvRepo, custService, estService, acompService, tenantSupport);

        // Retorno listar + encerrarCargaRetorno (ja encerrada sem retornos, status invalido, encerrar com sucesso sem retornos)
        LogisticaRetornoMercadoria ret = new LogisticaRetornoMercadoria();
        ret.setIdLogisticaRetornoMercadoria(1L);
        ret.setEmpresaId(EMP);
        ret.setFilialId(FIL);
        ret.setCargaId(50L);
        ret.setStatus(StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA);

        when(retRepo.findAll(any(Specification.class), eq(PageRequest.of(0, 10)))).thenReturn(new PageImpl<>(List.of(ret)));
        when(retItemRepo.findByRetornoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(any(), eq(EMP), eq(FIL)))
                .thenReturn(List.of());
        assertThat(retService.listar(StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA, 50L, 10L,
                LocalDate.now(), LocalDate.now(), EMP, FIL, PageRequest.of(0, 10)).content()).hasSize(1);
        assertThat(retService.toResponses(List.of(), EMP, FIL)).isEmpty();

        LogisticaCarga carga = new LogisticaCarga();
        carga.setIdLogisticaCarga(50L);
        carga.setEmpresaId(EMP);
        carga.setFilialId(FIL);
        carga.setNumeroRomaneio("ROM-50");
        carga.setStatus(CargaStatus.ENCERRADA);
        when(cargaRepo.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(50L, EMP, FIL)).thenReturn(Optional.of(carga));
        when(retRepo.findByCargaIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(50L, EMP, FIL)).thenReturn(List.of());
        assertThat(retService.encerrarCargaRetorno(50L, EMP, FIL, UID, req).cargaEncerrada()).isTrue();

        carga.setStatus(CargaStatus.PLANEJADA);
        assertThatThrownBy(() -> retService.encerrarCargaRetorno(50L, EMP, FIL, UID, req))
                .isInstanceOf(ResponseStatusException.class);

        carga.setStatus(CargaStatus.EM_CONFERENCIA_RETORNO);
        when(retRepo.countByCargaIdAndEmpresaIdAndFilialIdAndStatusIn(eq(50L), eq(EMP), eq(FIL), any())).thenReturn(0L);
        when(paradaRepo.findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(50L, EMP, FIL))
                .thenReturn(List.of());
        assertThat(retService.encerrarCargaRetorno(50L, EMP, FIL, UID, req).statusCarga()).isEqualTo(CargaStatus.ENCERRADA);

        // abrirRetorno: idempotency cross-filial conflict + carga cancelada + validacoes de itens
        LogisticaRetornoMercadoria retOutraFilial = new LogisticaRetornoMercadoria();
        retOutraFilial.setFilialId(99L);
        when(retRepo.findByIdempotencyKeyAndEmpresaId("K-CROSS", EMP)).thenReturn(Optional.of(retOutraFilial));
        assertThatThrownBy(() -> retService.abrirRetorno(
                new AbrirRetornoRequest(50L, null, null, null, List.of(), "K-CROSS"), EMP, FIL, UID, LOGIN, req))
                .isInstanceOf(ResponseStatusException.class);

        carga.setStatus(CargaStatus.CANCELADA);
        assertThatThrownBy(() -> retService.abrirRetorno(
                new AbrirRetornoRequest(50L, null, null, null, List.of(), null), EMP, FIL, UID, LOGIN, req))
                .isInstanceOf(ResponseStatusException.class);

        carga.setStatus(CargaStatus.EM_TRANSITO);
        assertThatThrownBy(() -> retService.abrirRetorno(
                new AbrirRetornoRequest(50L, null, null, null,
                        List.of(new RetornoItemInput(null, 100L, BigDecimal.ZERO, null)), null),
                EMP, FIL, UID, LOGIN, req)).isInstanceOf(ResponseStatusException.class);

        Produto prod = new Produto();
        prod.setIdProduto(100L);
        prod.setDescricao("P100");
        prod.setQuantidadeEstoque(new BigDecimal("10"));
        prod.setCusto(new BigDecimal("15"));
        when(prodRepo.findByIdProdutoInAndEmpresaIdAndFilialId(anyCollection(), eq(EMP), eq(FIL))).thenReturn(List.of(prod));
        when(prodRepo.findByIdProdutoAndEmpresaIdAndFilialId(100L, EMP, FIL)).thenReturn(Optional.of(prod));
        assertThatThrownBy(() -> retService.abrirRetorno(
                new AbrirRetornoRequest(50L, null, null, null,
                        List.of(new RetornoItemInput(999L, 100L, BigDecimal.ONE, null)), null),
                EMP, FIL, UID, LOGIN, req)).isInstanceOf(ResponseStatusException.class);

        // conferirRetorno: REAGENDAR + REGISTRAR_PERDA + QUARENTENA + erros de duplicidade/incompleto/cancelado
        LogisticaRetornoItem ri1 = new LogisticaRetornoItem();
        ri1.setIdLogisticaRetornoItem(11L);
        ri1.setRetornoId(1L);
        ri1.setProdutoId(100L);
        ri1.setQuantidadeRetornada(new BigDecimal("1.0000"));
        LogisticaRetornoItem ri2 = new LogisticaRetornoItem();
        ri2.setIdLogisticaRetornoItem(12L);
        ri2.setRetornoId(1L);
        ri2.setProdutoId(100L);
        ri2.setQuantidadeRetornada(new BigDecimal("1.0000"));
        LogisticaRetornoItem ri3 = new LogisticaRetornoItem();
        ri3.setIdLogisticaRetornoItem(13L);
        ri3.setRetornoId(1L);
        ri3.setProdutoId(100L);
        ri3.setQuantidadeRetornada(new BigDecimal("1.0000"));

        when(retRepo.findByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(1L, EMP, FIL)).thenReturn(Optional.of(ret));
        when(retRepo.findLockedByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(1L, EMP, FIL)).thenReturn(Optional.of(ret));
        when(retItemRepo.findByRetornoIdAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(1L, EMP, FIL))
                .thenReturn(List.of(ri1, ri2, ri3));
        EstoqueMovimentacao movPerda = new EstoqueMovimentacao();
        movPerda.setIdMovimentacao(777L);
        when(estService.registrar(any(), eq(TipoMovimentacaoEstoque.PERDA), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(movPerda);

        // Erro: incompleto
        assertThatThrownBy(() -> retService.conferirRetorno(1L,
                new ConferirRetornoRequest(List.of(new ConferirRetornoItemInput(11L, CondicaoFisicaRetorno.INTEGRO_COMERCIALIZAVEL, AcaoDestinoRetorno.REAGENDAR, null)),
                        null, null, false, null), EMP, FIL, UID, LOGIN, req))
                .isInstanceOf(ResponseStatusException.class);
        // Erro: item duplicado
        assertThatThrownBy(() -> retService.conferirRetorno(1L,
                new ConferirRetornoRequest(List.of(
                        new ConferirRetornoItemInput(11L, CondicaoFisicaRetorno.INTEGRO_COMERCIALIZAVEL, AcaoDestinoRetorno.REAGENDAR, null),
                        new ConferirRetornoItemInput(11L, CondicaoFisicaRetorno.INTEGRO_COMERCIALIZAVEL, AcaoDestinoRetorno.REAGENDAR, null)),
                        null, null, false, null), EMP, FIL, UID, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);

        // Sucesso sem ordem vinculada + clientEventKey + REAGENDAR/PERDA/QUARENTENA
        retService.conferirRetorno(1L,
                new ConferirRetornoRequest(List.of(
                        new ConferirRetornoItemInput(11L, CondicaoFisicaRetorno.INTEGRO_COMERCIALIZAVEL, AcaoDestinoRetorno.REAGENDAR, "ok"),
                        new ConferirRetornoItemInput(12L, CondicaoFisicaRetorno.INCOMPLETO, AcaoDestinoRetorno.REGISTRAR_PERDA, "perda"),
                        new ConferirRetornoItemInput(13L, CondicaoFisicaRetorno.QUARENTENA, AcaoDestinoRetorno.QUARENTENA, "quar")),
                        LocalDate.now().plusDays(2), "obs final", false, "CONF-K1"), EMP, FIL, UID, LOGIN, req);
        assertThat(ret.getStatus()).isEqualTo(StatusRetornoMercadoria.CONCLUIDO);
        assertThat(ri2.getEstoqueMovimentacaoId()).isEqualTo(777L);

        ret.setStatus(StatusRetornoMercadoria.CANCELADO);
        assertThatThrownBy(() -> retService.conferirRetorno(1L,
                new ConferirRetornoRequest(List.of(new ConferirRetornoItemInput(11L, CondicaoFisicaRetorno.AVARIADO, AcaoDestinoRetorno.QUARENTENA, null)),
                        null, null, false, null), EMP, FIL, UID, LOGIN, req))
                .isInstanceOf(ResponseStatusException.class);

        // OcorrenciaLogisticaService: listar + REAGENDAR + NOVA_SEPARACAO + ANALISE_GESTOR
        LogisticaOcorrenciaRepository ocRepo = mock(LogisticaOcorrenciaRepository.class);
        LogisticaMotivoOcorrenciaRepository motRepo = mock(LogisticaMotivoOcorrenciaRepository.class);
        LogisticaJanelaAtendimentoRepository janRepo = mock(LogisticaJanelaAtendimentoRepository.class);
        LogisticaEvidenciaArquivoRepository evRepo = mock(LogisticaEvidenciaArquivoRepository.class);
        LogisticsNotificationOutboxService outbox = mock(LogisticsNotificationOutboxService.class);

        OcorrenciaLogisticaService ocService = new OcorrenciaLogisticaService(
                ocRepo, retRepo, motRepo, ordemRepo, oeItemRepo, cargaRepo, paradaRepo,
                agRepo, janRepo, evRepo, retService, acompService, outbox, tenantSupport);

        LogisticaOcorrencia oc = new LogisticaOcorrencia();
        oc.setIdLogisticaOcorrencia(2L);
        oc.setEmpresaId(EMP);
        oc.setFilialId(FIL);
        oc.setOrdemEntregaId(10L);
        oc.setTipoCodigo("CLIENTE_AUSENTE");
        oc.setStatus(StatusOcorrenciaLogistica.ABERTA);
        oc.setEncaminhamento(EncaminhamentoOcorrencia.ANALISE_GESTOR);
        when(ocRepo.findAll(any(Specification.class), eq(PageRequest.of(0, 10)))).thenReturn(new PageImpl<>(List.of(oc)));
        when(retRepo.findByOcorrenciaIdInAndEmpresaIdAndFilialId(any(), eq(EMP), eq(FIL))).thenReturn(List.of());
        when(ordemRepo.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(any(), eq(EMP), eq(FIL))).thenReturn(List.of());
        assertThat(ocService.listar(StatusOcorrenciaLogistica.ABERTA, "CLIENTE_AUSENTE",
                EncaminhamentoOcorrencia.ANALISE_GESTOR, 10L, 50L, LocalDate.now(), LocalDate.now(), "ausente",
                EMP, FIL, PageRequest.of(0, 10)).content()).hasSize(1);

        LogisticaOrdemEntrega oe = new LogisticaOrdemEntrega();
        oe.setIdLogisticaOrdemEntrega(10L);
        oe.setEmpresaId(EMP);
        oe.setFilialId(FIL);
        oe.setStatus(OrdemEntregaStatus.EM_TRANSPORTE);
        oe.setAgendamentoId(70L);
        LogisticaAgendamento ag = new LogisticaAgendamento();
        ag.setIdLogisticaAgendamento(70L);
        ag.setStatus(AgendamentoStatus.AGENDADO);
        LogisticaJanelaAtendimento jan = new LogisticaJanelaAtendimento();
        jan.setIdLogisticaJanelaAtendimento(5L);
        jan.setNome("Tarde");

        when(ocRepo.findByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(2L, EMP, FIL)).thenReturn(Optional.of(oc));
        when(ocRepo.findLockedByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(2L, EMP, FIL)).thenReturn(Optional.of(oc));
        when(ordemRepo.findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(10L, EMP, FIL)).thenReturn(Optional.of(oe));
        when(ordemRepo.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(10L, EMP, FIL)).thenReturn(Optional.of(oe));
        when(oeItemRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(10L, EMP, FIL))
                .thenReturn(List.of());
        when(agRepo.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(70L, EMP, FIL)).thenReturn(Optional.of(ag));
        when(janRepo.findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(5L, EMP, FIL)).thenReturn(Optional.of(jan));

        ocService.tratarOcorrencia(2L, new TratarOcorrenciaRequest(
                StatusOcorrenciaLogistica.EM_TRATAMENTO, EncaminhamentoOcorrencia.REAGENDAR,
                "Reagendando entrega", LocalDate.now().plusDays(1), 5L, false), EMP, FIL, UID, LOGIN, req);
        assertThat(oe.getStatus()).isEqualTo(OrdemEntregaStatus.REAGENDADA);
        assertThat(ag.getStatus()).isEqualTo(AgendamentoStatus.REAGENDADO);

        ocService.tratarOcorrencia(2L, new TratarOcorrenciaRequest(
                StatusOcorrenciaLogistica.EM_TRATAMENTO, EncaminhamentoOcorrencia.NOVA_SEPARACAO,
                "Nova separacao", null, null, false), EMP, FIL, UID, LOGIN, req);
        ocService.tratarOcorrencia(2L, new TratarOcorrenciaRequest(
                StatusOcorrenciaLogistica.RESOLVIDA, EncaminhamentoOcorrencia.ANALISE_GESTOR,
                "Analise concluida", null, null, false), EMP, FIL, UID, LOGIN, req);
        assertThat(oc.getStatus()).isEqualTo(StatusOcorrenciaLogistica.RESOLVIDA);
    }

    @SuppressWarnings("unchecked")
    @Test
    void kpiProdutividadeCargaRemoverReordenarEAgendamentoCalendario() {
        // 1. LogisticaKpiService: produtividade por funcionario + ocupacao media ramos
        LogisticaAnaliticoRepository analiticoRepo = mock(LogisticaAnaliticoRepository.class);
        LogisticaOrdemEntregaRepository ordemRepo = mock(LogisticaOrdemEntregaRepository.class);
        LogisticaOrdemEntregaItemRepository oeItemRepo = mock(LogisticaOrdemEntregaItemRepository.class);
        LogisticaCargaRepository cargaRepo = mock(LogisticaCargaRepository.class);
        LogisticaCargaParadaRepository paradaRepo = mock(LogisticaCargaParadaRepository.class);
        LogisticaCarregamentoRegistroRepository carregRepo = mock(LogisticaCarregamentoRegistroRepository.class);
        LogisticaAgendamentoRepository agRepo = mock(LogisticaAgendamentoRepository.class);
        LogisticaSeparacaoLoteRepository sepLoteRepo = mock(LogisticaSeparacaoLoteRepository.class);
        LogisticaSeparacaoItemRepository sepItemRepo = mock(LogisticaSeparacaoItemRepository.class);
        LogisticaConferenciaRepository confRepo = mock(LogisticaConferenciaRepository.class);
        LogisticaDivergenciaSeparacaoRepository divRepo = mock(LogisticaDivergenciaSeparacaoRepository.class);
        LogisticaComprovanteEntregaRepository podRepo = mock(LogisticaComprovanteEntregaRepository.class);
        LogisticaOcorrenciaRepository ocRepo = mock(LogisticaOcorrenciaRepository.class);
        LogisticaMotoristaRepository motRepo = mock(LogisticaMotoristaRepository.class);
        LogisticaVeiculoRepository veicRepo = mock(LogisticaVeiculoRepository.class);
        LogisticaRegiaoEntregaRepository regRepo = mock(LogisticaRegiaoEntregaRepository.class);
        VendaRepository vendaRepo = mock(VendaRepository.class);
        FilialRepository filRepo = mock(FilialRepository.class);
        UsuarioRepository userRepo = mock(UsuarioRepository.class);

        LogisticaKpiService kpi = new LogisticaKpiService(
                analiticoRepo, ordemRepo, oeItemRepo, cargaRepo, paradaRepo, carregRepo, agRepo,
                sepLoteRepo, sepItemRepo, confRepo, divRepo, podRepo, ocRepo, motRepo, veicRepo,
                regRepo, vendaRepo, filRepo, userRepo);

        LogisticaSeparacaoLote l1 = new LogisticaSeparacaoLote();
        l1.setIdLogisticaSeparacaoLote(1L);
        l1.setSeparadorUsuarioId(UID);
        l1.setStatus(SeparacaoStatus.SEPARACAO_CONCLUIDA);
        l1.setIniciadoEm(LocalDateTime.now().minusHours(2));
        l1.setConcluidoEm(LocalDateTime.now().minusHours(1));

        LogisticaSeparacaoItem si1 = new LogisticaSeparacaoItem();
        si1.setLoteId(1L);
        si1.setQuantidadeSeparada(new BigDecimal("10"));
        LogisticaDivergenciaSeparacao div1 = new LogisticaDivergenciaSeparacao();
        div1.setLoteId(1L);
        Usuario u = new Usuario();
        u.setIdUsuario(UID);
        u.setNome("Operador Sep");

        when(ordemRepo.findAll(any(Specification.class))).thenReturn(List.of());
        when(sepLoteRepo.findAll(any(Specification.class))).thenReturn(List.of(l1));
        when(ocRepo.findAll(any(Specification.class))).thenReturn(List.of());
        when(sepItemRepo.findByLoteIdInAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(List.of(1L), EMP, FIL))
                .thenReturn(List.of(si1));
        when(divRepo.findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(List.of(1L), EMP, FIL))
                .thenReturn(List.of(div1));
        when(userRepo.findAllById(any())).thenReturn(List.of(u));
        when(analiticoRepo.listarCargasParaOcupacao(eq(EMP), eq(FIL), any(), any(), anyCollection()))
                .thenReturn(List.of(
                        new CargaOcupacaoResumo(1L, 1L, 1L, 1L, LocalDate.now(), new BigDecimal("500"), new BigDecimal("1000"), null, BigDecimal.ZERO, null, null),
                        new CargaOcupacaoResumo(2L, 1L, 1L, 1L, LocalDate.now(), null, BigDecimal.ZERO, new BigDecimal("5"), new BigDecimal("10"), null, null)));

        IndicadoresLogisticaResponse ind = kpi.calcularIndicadores(LocalDate.now().minusDays(2), LocalDate.now(), EMP, FIL);
        assertThat(ind.produtividadePorFuncionario()).hasSize(1);
        assertThat(ind.produtividadePorFuncionario().get(0).nome()).isEqualTo("Operador Sep");
        assertThat(LogisticaKpiService.percentual(1, 0)).isEqualByComparingTo("0.00");
        assertThat(LogisticaKpiService.percentualBigDecimal(null, BigDecimal.TEN)).isEqualByComparingTo("0.00");
        assertThat(LogisticaKpiService.media(List.of())).isEqualByComparingTo("0.00");

        // 2. CargaRomaneioService: removerOrdem + reordenarParadas + LogisticaCargaAjudante getters/setters
        LogisticaCargaAjudante aj = new LogisticaCargaAjudante();
        aj.setIdLogisticaCargaAjudante(1L);
        aj.setEmpresaId(EMP);
        aj.setFilialId(FIL);
        aj.setCargaId(50L);
        aj.setAjudanteId(30L);
        assertThat(aj.getAjudanteId()).isEqualTo(30L);

        LogisticaCargaAjudanteRepository cargaAjuRepo = mock(LogisticaCargaAjudanteRepository.class);
        LogisticaOrdemVolumeRepository volRepo = mock(LogisticaOrdemVolumeRepository.class);
        LogisticaOrdemDocumentoRepository docRepo = mock(LogisticaOrdemDocumentoRepository.class);
        LogisticaAjudanteRepository ajuRepo = mock(LogisticaAjudanteRepository.class);
        LogisticaRotaRepository rotaRepo = mock(LogisticaRotaRepository.class);
        LogisticaParametroFilialRepository paramRepo = mock(LogisticaParametroFilialRepository.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        CargaRomaneioService cargaService = new CargaRomaneioService(
                cargaRepo, cargaAjuRepo, paradaRepo, carregRepo, ordemRepo, oeItemRepo, volRepo, docRepo,
                veicRepo, motRepo, ajuRepo, rotaRepo, regRepo, paramRepo, vendaRepo, tenantSupport);

        LogisticaCarga carga = new LogisticaCarga();
        carga.setIdLogisticaCarga(50L);
        carga.setEmpresaId(EMP);
        carga.setFilialId(FIL);
        carga.setNumeroRomaneio("ROM-50");
        carga.setStatus(CargaStatus.PLANEJADA);
        LogisticaCargaParada p1 = new LogisticaCargaParada();
        p1.setIdLogisticaCargaParada(1L);
        p1.setCargaId(50L);
        p1.setOrdemEntregaId(10L);
        p1.setStatusParada(ParadaStatus.PENDENTE);
        p1.setCarregada(false);
        LogisticaCargaParada p2 = new LogisticaCargaParada();
        p2.setIdLogisticaCargaParada(2L);
        p2.setCargaId(50L);
        p2.setOrdemEntregaId(11L);
        p2.setStatusParada(ParadaStatus.PENDENTE);

        when(cargaRepo.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(50L, EMP, FIL)).thenReturn(Optional.of(carga));
        when(paradaRepo.findByCargaIdAndOrdemEntregaIdAndEmpresaIdAndFilialId(50L, 10L, EMP, FIL)).thenReturn(Optional.of(p1));
        when(paradaRepo.findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(50L, EMP, FIL))
                .thenReturn(List.of(p2));
        when(ordemRepo.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(any(), eq(EMP), eq(FIL))).thenReturn(List.of());
        when(cargaAjuRepo.findByCargaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaCargaAjudanteAsc(any(), eq(EMP), eq(FIL))).thenReturn(List.of());
        when(paradaRepo.findByCargaIdInAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(any(), eq(EMP), eq(FIL)))
                .thenReturn(List.of(p2));

        cargaService.removerOrdem(50L, 10L, EMP, FIL, req);
        verify(paradaRepo).delete(p1);

        p1.setCarregada(true);
        assertThatThrownBy(() -> cargaService.removerOrdem(50L, 10L, EMP, FIL, req))
                .isInstanceOf(ResponseStatusException.class);
        when(paradaRepo.findByCargaIdAndOrdemEntregaIdAndEmpresaIdAndFilialId(50L, 999L, EMP, FIL)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> cargaService.removerOrdem(50L, 999L, EMP, FIL, req))
                .isInstanceOf(EntityNotFoundException.class);

        when(paradaRepo.findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(50L, EMP, FIL))
                .thenReturn(List.of(p1, p2));
        assertThatThrownBy(() -> cargaService.reordenarParadas(50L,
                new ReordenarParadasRequest(List.of(new ParadaOrdemInput(10L, LocalTime.NOON, 1))), EMP, FIL, req))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cargaService.reordenarParadas(50L,
                new ReordenarParadasRequest(List.of(
                        new ParadaOrdemInput(10L, LocalTime.NOON, 1),
                        new ParadaOrdemInput(10L, LocalTime.NOON, 2))), EMP, FIL, req))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cargaService.reordenarParadas(50L,
                new ReordenarParadasRequest(List.of(
                        new ParadaOrdemInput(10L, LocalTime.NOON, 1),
                        new ParadaOrdemInput(999L, LocalTime.NOON, 2))), EMP, FIL, req))
                .isInstanceOf(IllegalArgumentException.class);

        // 3. LogisticaAgendamentoService.calendario
        LogisticaAgendamentoItemRepository agItemRepo = mock(LogisticaAgendamentoItemRepository.class);
        VendaQueryRepository vqRepo = mock(VendaQueryRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        ProdutoVendaRepository pvRepo = mock(ProdutoVendaRepository.class);
        ClienteRepository cliRepo = mock(ClienteRepository.class);
        EnderecoRepository endRepo = mock(EnderecoRepository.class);
        LogisticaJanelaAtendimentoRepository janRepo = mock(LogisticaJanelaAtendimentoRepository.class);
        LogisticaCapacidadeDiaRepository capRepo = mock(LogisticaCapacidadeDiaRepository.class);
        LogisticaBloqueioCalendarioRepository bloqRepo = mock(LogisticaBloqueioCalendarioRepository.class);
        LogisticaCustodiaMovimentoRepository custRepo = mock(LogisticaCustodiaMovimentoRepository.class);
        EntregaPedidoRepository entRepo = mock(EntregaPedidoRepository.class);
        EntregaPedidoItemRepository entItemRepo = mock(EntregaPedidoItemRepository.class);
        CustodiaLogisticaService custSvc = mock(CustodiaLogisticaService.class);
        LogisticaSeparacaoRateioRepository sepRatRepo = mock(LogisticaSeparacaoRateioRepository.class);

        LogisticaAgendamentoService agService = new LogisticaAgendamentoService(
                agRepo, agItemRepo, vendaRepo, vqRepo, prodRepo, pvRepo, cliRepo, endRepo, janRepo,
                capRepo, bloqRepo, regRepo, rotaRepo, custRepo, entRepo, entItemRepo, custSvc,
                tenantSupport, sepLoteRepo, sepItemRepo, sepRatRepo);

        LocalDate hoje = LocalDate.now();
        assertThatThrownBy(() -> agService.calendario(hoje, hoje.minusDays(1), null, null, EMP, FIL))
                .isInstanceOf(IllegalArgumentException.class);

        LogisticaAgendamento ag = new LogisticaAgendamento();
        ag.setIdLogisticaAgendamento(1L);
        ag.setEmpresaId(EMP);
        ag.setFilialId(FIL);
        ag.setVendaId(300L);
        ag.setRegiaoId(40L);
        ag.setDataAgendada(hoje);
        ag.setModalidade(ModalidadeEntrega.ENTREGA_DOMICILIO);
        ag.setStatus(AgendamentoStatus.AGENDADO);

        Venda v = new Venda();
        v.setIdVenda(300L);
        LogisticaBloqueioCalendario bloq = new LogisticaBloqueioCalendario();
        bloq.setDataBloqueio(hoje.plusDays(1));
        bloq.setMotivo("Feriado");

        when(agRepo.findByEmpresaIdAndFilialIdAndDataAgendadaBetweenOrderByDataAgendadaAscCriadoEmAsc(EMP, FIL, hoje, hoje.plusDays(1)))
                .thenReturn(List.of(ag));
        when(vendaRepo.findByUsuarioIdUsuarioAndEmpresaIdAndFilialId(UID, EMP, FIL)).thenReturn(List.of(v));
        when(bloqRepo.findByEmpresaIdAndFilialIdAndDataBloqueioBetweenAndAtivoTrue(EMP, FIL, hoje, hoje.plusDays(1)))
                .thenReturn(List.of(bloq));
        when(agItemRepo.findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(any(), eq(EMP), eq(FIL)))
                .thenReturn(List.of());
        when(vendaRepo.findByIdVendaInAndEmpresaIdAndFilialId(any(), eq(EMP), eq(FIL))).thenReturn(List.of(v));

        List<CalendarioAgendamentoDiaResponse> cal = agService.calendario(hoje, hoje.plusDays(1), 40L, UID, EMP, FIL);
        assertThat(cal).hasSize(2);
        assertThat(cal.get(0).totalAgendamentos()).isEqualTo(1);
        assertThat(cal.get(1).bloqueado()).isTrue();
    }
}
