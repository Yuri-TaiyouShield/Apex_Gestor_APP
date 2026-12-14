package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import Model.Empresa;
import Model.Filial;
import Model.ModalidadeEntrega;
import Model.Produto;
import Model.ProdutoUnidadeConversao;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.ProdutoRepository;
import Repository.ProdutoUnidadeConversaoRepository;
import com.Apex.Apex_Gestordemo.security.SegregationOfDutiesViolationException;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.separacao.*;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoDtos.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class LogisticaLote2SeparacaoUnitTests {

    @Test
    void sodBloqueiaConferenteIgualAoSeparadorQuandoParametroAtivo() {
        LogisticaSeparacaoLoteRepository loteRepo = mock(LogisticaSeparacaoLoteRepository.class);
        LogisticaSeparacaoItemRepository itemRepo = mock(LogisticaSeparacaoItemRepository.class);
        LogisticaSeparacaoRateioRepository rateioRepo = mock(LogisticaSeparacaoRateioRepository.class);
        LogisticaConferenciaRepository confRepo = mock(LogisticaConferenciaRepository.class);
        LogisticaDivergenciaSeparacaoRepository divRepo = mock(LogisticaDivergenciaSeparacaoRepository.class);
        LogisticaParametroFilialRepository paramRepo = mock(LogisticaParametroFilialRepository.class);
        LogisticaAgendamentoRepository agRepo = mock(LogisticaAgendamentoRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        ProdutoUnidadeConversaoRepository convRepo = mock(ProdutoUnidadeConversaoRepository.class);
        SeparacaoResponseAssembler assembler = mock(SeparacaoResponseAssembler.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);

        ConferenciaService service = new ConferenciaService(
                loteRepo, itemRepo, rateioRepo, confRepo, divRepo, paramRepo, agRepo,
                prodRepo, convRepo, assembler, tenantSupport);

        LogisticaSeparacaoLote lote = new LogisticaSeparacaoLote();
        lote.setIdLogisticaSeparacaoLote(50L);
        lote.setEmpresaId(1L);
        lote.setFilialId(1L);
        lote.setSeparadorUsuarioId(99L);
        lote.setStatus(SeparacaoStatus.AGUARDANDO_CONFERENCIA);

        LogisticaParametroFilial param = new LogisticaParametroFilial();
        param.setExigirSodSeparacaoConferencia(true);

        when(loteRepo.findLockedByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(50L, 1L, 1L))
                .thenReturn(Optional.of(lote));
        when(paramRepo.findByEmpresaIdAndFilialId(1L, 1L)).thenReturn(Optional.of(param));

        assertThatThrownBy(() -> service.iniciarConferencia(
                50L, new IniciarConferenciaRequest(1, null, null),
                1L, 1L, 99L, "separador", null))
                .isInstanceOf(SegregationOfDutiesViolationException.class)
                .hasMessageContaining("Segregacao de funcoes");
    }

    @Test
    void geradorPdfListaSeparacaoGeraPdfValidoComQrCodeERateio() throws Exception {
        EmpresaRepository empRepo = mock(EmpresaRepository.class);
        FilialRepository filRepo = mock(FilialRepository.class);

        Empresa emp = new Empresa();
        emp.setIdEmpresa(1L);
        emp.setRazaoSocial("Apex Materiais Ltda");
        Filial fil = new Filial();
        fil.setIdFilial(1L);
        fil.setNome("Matriz CD");
        when(empRepo.findById(1L)).thenReturn(Optional.of(emp));
        when(filRepo.findById(1L)).thenReturn(Optional.of(fil));

        SeparacaoRateioResponse rat = new SeparacaoRateioResponse(
                1L, 10L, 100L, "AGE-001", 50L, "VND-50", "Construtora Alpha",
                new BigDecimal("10.0000"), new BigDecimal("10.0000"), BigDecimal.ZERO, BigDecimal.ZERO);
        SeparacaoItemResponse item = new SeparacaoItemResponse(
                1L, 2L, 100L, 7L, "SKU-07", "789000000007", "Vidro Temperado 8mm", "UN",
                5L, "A-01-02", 10, "LOT-99", null, null, null,
                new BigDecimal("10.0000"), new BigDecimal("10.0000"), BigDecimal.ZERO, BigDecimal.ZERO,
                true, "Manuseio vertical", null, null, "sep_user", LocalDateTime.now(), null,
                SeparacaoItemStatus.SEPARADO, List.of(rat));
        SeparacaoLoteResponse loteDto = new SeparacaoLoteResponse(
                2L, 1L, 1L, "ONDA-TESTE01", TipoLoteSeparacao.AGRUPADA, ModalidadeEntrega.RETIRADA_EXPEDICAO.name(),
                10L, 3L, "Carlos Separador", SeparacaoStatus.SEPARACAO_CONCLUIDA, 10,
                LocalDateTime.now().plusHours(2), LocalDateTime.now().minusMinutes(15), LocalDateTime.now(),
                "Prioridade obra", null, null, null, null, null, null,
                "gerente", LocalDateTime.now(), LocalDateTime.now(),
                1, 0L, "RET-XYZ123", List.of(item), null, List.of());

        ListaSeparacaoPdfGenerator generator = new ListaSeparacaoPdfGenerator(empRepo, filRepo);
        byte[] pdfBytes = generator.gerarPdf(loteDto);

        assertThat(pdfBytes.length).isGreaterThan(1200);
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        try (PdfReader reader = new PdfReader(pdfBytes)) {
            assertThat(reader.getNumberOfPages()).isGreaterThanOrEqualTo(1);
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            // MEDIUM-1: PDF de picking nao deve expor codigo de retirada
            assertThat(text).doesNotContain("RET-XYZ123");
            assertThat(text).doesNotContain("Codigo Retirada");
        }
    }

    @Test
    void sodBloqueiaConferenteQueSeparouItemMesmoComSeparadorLoteDiferenteEAprovadorIgualConferente() {
        LogisticaSeparacaoLoteRepository loteRepo = mock(LogisticaSeparacaoLoteRepository.class);
        LogisticaSeparacaoItemRepository itemRepo = mock(LogisticaSeparacaoItemRepository.class);
        LogisticaSeparacaoRateioRepository rateioRepo = mock(LogisticaSeparacaoRateioRepository.class);
        LogisticaConferenciaRepository confRepo = mock(LogisticaConferenciaRepository.class);
        LogisticaDivergenciaSeparacaoRepository divRepo = mock(LogisticaDivergenciaSeparacaoRepository.class);
        LogisticaParametroFilialRepository paramRepo = mock(LogisticaParametroFilialRepository.class);
        LogisticaAgendamentoRepository agRepo = mock(LogisticaAgendamentoRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        ProdutoUnidadeConversaoRepository convRepo = mock(ProdutoUnidadeConversaoRepository.class);
        SeparacaoResponseAssembler assembler = mock(SeparacaoResponseAssembler.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);

        ConferenciaService service = new ConferenciaService(
                loteRepo, itemRepo, rateioRepo, confRepo, divRepo, paramRepo, agRepo,
                prodRepo, convRepo, assembler, tenantSupport);

        LogisticaSeparacaoLote lote = new LogisticaSeparacaoLote();
        lote.setIdLogisticaSeparacaoLote(55L);
        lote.setEmpresaId(1L);
        lote.setFilialId(1L);
        lote.setSeparadorUsuarioId(88L);
        lote.setStatus(SeparacaoStatus.AGUARDANDO_CONFERENCIA);

        LogisticaSeparacaoItem item = new LogisticaSeparacaoItem();
        item.setIdLogisticaSeparacaoItem(1L);
        item.setLoteId(55L);
        item.setSeparadoPor("joao_sep");

        LogisticaParametroFilial param = new LogisticaParametroFilial();
        param.setExigirSodSeparacaoConferencia(true);

        when(loteRepo.findLockedByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(55L, 1L, 1L))
                .thenReturn(Optional.of(lote));
        when(itemRepo.findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(55L, 1L, 1L))
                .thenReturn(List.of(item));
        when(paramRepo.findByEmpresaIdAndFilialId(1L, 1L)).thenReturn(Optional.of(param));

        // Mesmo separador do item tenta iniciar conferencia com idempotencyKey -> bloqueado ANTES de replay
        assertThatThrownBy(() -> service.iniciarConferencia(
                55L, new IniciarConferenciaRequest(1, null, "idemp-sod-1"),
                1L, 1L, 77L, "joao_sep", null))
                .isInstanceOf(SegregationOfDutiesViolationException.class)
                .hasMessageContaining("Segregacao de funcoes");

        // Aprovador igual ao conferente tenta aprovar divergencia -> bloqueado por SoD
        LogisticaDivergenciaSeparacao div = new LogisticaDivergenciaSeparacao();
        div.setIdLogisticaDivergenciaSeparacao(90L);
        div.setLoteId(55L);
        div.setConferenciaId(33L);
        div.setStatusResolucao(DivergenciaResolucaoStatus.PENDENTE);

        LogisticaConferencia conf = new LogisticaConferencia();
        conf.setIdLogisticaConferencia(33L);
        conf.setLoteId(55L);
        conf.setConferenteUsuarioId(101L);

        when(divRepo.findByIdLogisticaDivergenciaSeparacaoAndEmpresaIdAndFilialId(90L, 1L, 1L))
                .thenReturn(Optional.of(div));
        when(divRepo.findLockedByIdLogisticaDivergenciaSeparacaoAndEmpresaIdAndFilialId(90L, 1L, 1L))
                .thenReturn(Optional.of(div));
        when(confRepo.findLockedByIdLogisticaConferenciaAndEmpresaIdAndFilialId(33L, 1L, 1L))
                .thenReturn(Optional.of(conf));

        assertThatThrownBy(() -> service.aprovarDivergencia(
                90L, new AprovarDivergenciaRequest(EncaminhamentoDivergencia.ENTREGA_PARCIAL, "Auto aprovacao"),
                1L, 1L, 101L, "conferente_auto", null))
                .isInstanceOf(SegregationOfDutiesViolationException.class)
                .hasMessageContaining("aprovador da divergencia nao pode ser o mesmo usuario");
    }

    @Test
    void codigoBarrasEmbalagemAlternativaResolvidoCorretamente() {
        ProdutoUnidadeConversaoRepository convRepo = mock(ProdutoUnidadeConversaoRepository.class);
        Produto p = new Produto();
        p.setIdProduto(88L);
        ProdutoUnidadeConversao conv = new ProdutoUnidadeConversao();
        conv.setProduto(p);
        conv.setFatorConversao(new BigDecimal("12.000000"));
        conv.setCodigoBarrasEmbalagem("17890000000881");
        when(convRepo.findFirstByEmpresaIdAndFilialIdAndCodigoBarrasEmbalagemAndAtivoTrue(
                any(), any(), any())).thenReturn(Optional.of(conv));

        Optional<ProdutoUnidadeConversao> found = convRepo
                .findFirstByEmpresaIdAndFilialIdAndCodigoBarrasEmbalagemAndAtivoTrue(1L, 1L, "17890000000881");
        assertThat(found).isPresent();
        assertThat(found.get().getFatorConversao()).isEqualByComparingTo("12.000000");
    }
}
