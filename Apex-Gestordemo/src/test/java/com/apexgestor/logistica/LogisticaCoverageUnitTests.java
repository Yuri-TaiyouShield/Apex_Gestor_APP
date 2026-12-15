package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import Model.ModalidadeEntrega;
import Model.Notificacao;
import Model.Produto;
import Model.TipoMovimentacaoEstoque;
import Model.Usuario;
import Model.Venda;
import Repository.ClienteRepository;
import Repository.EnderecoRepository;
import Repository.NotificacaoRepository;
import Repository.ProdutoRepository;
import Repository.ProdutoVendaRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import Service.EstoqueMovimentacaoService;
import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.config.ComercialTenantSupport.TenantScope;
import com.apexgestor.fiscal.repository.NotaFiscalSaidaRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItem;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItemRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.*;
import com.apexgestor.logistica.cadastro.LogisticaCadastroDtos.*;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.LogisticaCargaParadaRepository;
import com.apexgestor.logistica.carga.LogisticaCargaRepository;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ParametroFilialRequest;
import com.apexgestor.logistica.config.LogisticaConfigService;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.custodia.*;
import com.apexgestor.logistica.integracao.*;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.EnfileirarNotificacaoCommand;
import com.apexgestor.logistica.ocorrencia.*;
import com.apexgestor.logistica.ocorrencia.OcorrenciaRetornoDtos.*;
import com.apexgestor.logistica.ordem.*;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.*;
import com.apexgestor.logistica.ports.LocalTenantBinaryStorageAdapter;
import com.apexgestor.logistica.separacao.LogisticaConferenciaRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoItemRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoLoteRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoRateioRepository;
import com.apexgestor.logistica.transporte.AcompanhamentoEntregaService;
import com.apexgestor.logistica.transporte.EtapaHistoricoLogistico;
import com.apexgestor.logistica.transporte.LogisticaEvidenciaArquivoRepository;
import com.apexgestor.logistica.transporte.LogisticaHistoricoEvento;
import com.apexgestor.logistica.transporte.LogisticaHistoricoEventoRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class LogisticaCoverageUnitTests {

    @Test
    @SuppressWarnings("unchecked")
    void cadastroServiceEControllerCobremTodosOsCadastrosEValidacoes() {
        LogisticaVeiculoRepository veicRepo = mock(LogisticaVeiculoRepository.class);
        LogisticaMotoristaRepository motRepo = mock(LogisticaMotoristaRepository.class);
        LogisticaAjudanteRepository ajudRepo = mock(LogisticaAjudanteRepository.class);
        LogisticaRegiaoEntregaRepository regRepo = mock(LogisticaRegiaoEntregaRepository.class);
        LogisticaRotaRepository rotaRepo = mock(LogisticaRotaRepository.class);
        LogisticaRotaBairroRepository bairroRepo = mock(LogisticaRotaBairroRepository.class);
        LogisticaDepositoEnderecoRepository depRepo = mock(LogisticaDepositoEnderecoRepository.class);
        LogisticaJanelaAtendimentoRepository janRepo = mock(LogisticaJanelaAtendimentoRepository.class);
        LogisticaBloqueioCalendarioRepository bloqRepo = mock(LogisticaBloqueioCalendarioRepository.class);
        LogisticaMotivoOcorrenciaRepository motOcRepo = mock(LogisticaMotivoOcorrenciaRepository.class);
        UsuarioRepository userRepo = mock(UsuarioRepository.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        TenantFeatureGuardService featureGuard = mock(TenantFeatureGuardService.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        when(tenantSupport.requireScope(req)).thenReturn(new TenantScope(1L, 1L, 10L, "admin"));

        LogisticaCadastroService service = new LogisticaCadastroService(
                veicRepo, motRepo, ajudRepo, regRepo, rotaRepo, bairroRepo,
                depRepo, janRepo, bloqRepo, motOcRepo, userRepo, tenantSupport);
        LogisticaCadastroController controller = new LogisticaCadastroController(service, tenantSupport, featureGuard);

        // Veiculo
        LogisticaVeiculo v = new LogisticaVeiculo();
        v.setIdLogisticaVeiculo(1L);
        v.setEmpresaId(1L);
        v.setFilialId(1L);
        v.setPlaca("ABC1234");
        v.setModelo("HR");
        v.setTipoVeiculo("VUC");
        v.setCapacidadePesoKg(new BigDecimal("1500"));
        v.setCapacidadeVolumeM3(new BigDecimal("10"));
        when(veicRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(v)));
        when(veicRepo.findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(1L, 1L, 1L)).thenReturn(Optional.of(v));
        when(veicRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(controller.listarVeiculos("ABC", true, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.obterVeiculo(1L, req).placa()).isEqualTo("ABC1234");
        VeiculoRequest vReq = new VeiculoRequest("abc1234", "HR", "VUC", BigDecimal.TEN,
                new BigDecimal("1500"), new BigDecimal("10"), 4, "ATIVO", "obs", true);
        assertThat(controller.criarVeiculo(vReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarVeiculo(1L, vReq, req).placa()).isEqualTo("ABC1234");
        assertThat(controller.desativarVeiculo(1L, req).ativo()).isFalse();

        when(veicRepo.existsByPlacaAndEmpresaIdAndFilialId("DUP1234", 1L, 1L)).thenReturn(true);
        VeiculoRequest dupVReq = new VeiculoRequest("DUP1234", "HR", null, null,
                BigDecimal.ONE, BigDecimal.ONE, null, null, null, null);
        assertThatThrownBy(() -> service.salvarVeiculo(null, dupVReq, 1L, 1L, "u", req))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.obterVeiculo(99L, 1L, 1L)).isInstanceOf(EntityNotFoundException.class);

        // Motorista
        Usuario u = new Usuario();
        u.setIdUsuario(7L);
        when(userRepo.findByIdUsuarioAndEmpresaIdAndFilialId(7L, 1L, 1L)).thenReturn(Optional.of(u));
        LogisticaMotorista m = new LogisticaMotorista();
        m.setIdLogisticaMotorista(2L);
        m.setEmpresaId(1L);
        m.setFilialId(1L);
        m.setNome("Joao");
        m.setCpf("12345678901");
        m.setCnh("CNH1");
        m.setCategoriaCnh("D");
        m.setValidadeCnh(LocalDate.now().plusYears(1));
        when(motRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(m)));
        when(motRepo.findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(2L, 1L, 1L)).thenReturn(Optional.of(m));
        when(motRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(controller.listarMotoristas("Joao", true, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.obterMotorista(2L, req).nome()).isEqualTo("Joao");
        MotoristaRequest mReq = new MotoristaRequest(7L, "Joao", "123.456.789-01", "cnh1", "d",
                LocalDate.now().plusYears(1), "6199999", "ATIVO", true);
        assertThat(controller.criarMotorista(mReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarMotorista(2L, mReq, req).cpf()).isEqualTo("12345678901");
        assertThat(controller.desativarMotorista(2L, req).ativo()).isFalse();
        assertThatThrownBy(() -> service.salvarMotorista(null, new MotoristaRequest(null, "X", "123", "C", "B",
                LocalDate.now(), null, null, null), 1L, 1L, "u", req)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.salvarMotorista(null, new MotoristaRequest(99L, "X", "12345678901", "C", "B",
                LocalDate.now(), null, null, null), 1L, 1L, "u", req)).isInstanceOf(IllegalArgumentException.class);

        // Ajudante
        LogisticaAjudante aj = new LogisticaAjudante();
        aj.setIdLogisticaAjudante(3L);
        aj.setNome("Carlos");
        when(ajudRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(aj)));
        when(ajudRepo.findByIdLogisticaAjudanteAndEmpresaIdAndFilialId(3L, 1L, 1L)).thenReturn(Optional.of(aj));
        when(ajudRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        AjudanteRequest ajReq = new AjudanteRequest(null, "Carlos", "111", "6198888", "ATIVO", true);
        assertThat(controller.listarAjudantes(null, null, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.obterAjudante(3L, req).nome()).isEqualTo("Carlos");
        assertThat(controller.criarAjudante(ajReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarAjudante(3L, ajReq, req).nome()).isEqualTo("Carlos");
        assertThat(controller.desativarAjudante(3L, req).ativo()).isFalse();

        // Regiao
        LogisticaRegiaoEntrega reg = new LogisticaRegiaoEntrega();
        reg.setIdLogisticaRegiaoEntrega(4L);
        reg.setCodigo("DF-NORTE");
        reg.setNome("Asa Norte");
        when(regRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(reg)));
        when(regRepo.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(4L, 1L, 1L)).thenReturn(Optional.of(reg));
        when(regRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        RegiaoEntregaRequest regReq = new RegiaoEntregaRequest("df-norte", "Asa Norte", "Brasilia", "df",
                "70000", "70999", BigDecimal.TEN, 2, 15, new BigDecimal("1000"), new BigDecimal("5"), true);
        assertThat(controller.listarRegioes("DF", true, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.obterRegiao(4L, req).codigo()).isEqualTo("DF-NORTE");
        assertThat(controller.criarRegiao(regReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarRegiao(4L, regReq, req).uf()).isEqualTo("DF");
        assertThat(controller.desativarRegiao(4L, req).ativo()).isFalse();

        // Rota e Bairros
        LogisticaRota rota = new LogisticaRota();
        rota.setIdLogisticaRota(5L);
        rota.setCodigo("R1");
        rota.setNome("Rota Centro");
        when(rotaRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(rota)));
        when(rotaRepo.findByIdLogisticaRotaAndEmpresaIdAndFilialId(5L, 1L, 1L)).thenReturn(Optional.of(rota));
        when(rotaRepo.save(any())).thenAnswer(i -> {
            LogisticaRota r = i.getArgument(0);
            if (r.getIdLogisticaRota() == null) r.setIdLogisticaRota(5L);
            return r;
        });
        when(bairroRepo.saveAll(any())).thenAnswer(i -> i.getArgument(0));
        RotaRequest rotaReq = new RotaRequest(4L, "r1", "Rota Centro", "SEG,QUA", "TARDE",
                new BigDecimal("12.5"), 45, true,
                List.of(new RotaBairroRequest("Centro", "Brasilia", "df", "700", 1)));
        assertThat(controller.listarRotas("R1", true, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.obterRota(5L, req).codigo()).isEqualTo("R1");
        assertThat(controller.criarRota(rotaReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarRota(5L, rotaReq, req).bairros()).hasSize(1);
        assertThat(controller.desativarRota(5L, req).ativo()).isFalse();

        // Endereco Estoque
        LogisticaDepositoEndereco dep = new LogisticaDepositoEndereco();
        dep.setIdLogisticaDepositoEndereco(6L);
        dep.setCodigo("A-01");
        when(depRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(dep)));
        when(depRepo.findByIdLogisticaDepositoEnderecoAndEmpresaIdAndFilialId(6L, 1L, 1L)).thenReturn(Optional.of(dep));
        when(depRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        DepositoEnderecoRequest depReq = new DepositoEnderecoRequest("a-01", "CD1", "R1", "P1", "N1", "AP1",
                "PICKING", BigDecimal.TEN, BigDecimal.ONE, 1, true);
        assertThat(controller.listarEnderecosEstoque(null, true, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.obterEnderecoEstoque(6L, req).codigo()).isEqualTo("A-01");
        assertThat(controller.criarEnderecoEstoque(depReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarEnderecoEstoque(6L, depReq, req).codigo()).isEqualTo("A-01");
        assertThat(controller.desativarEnderecoEstoque(6L, req).ativo()).isFalse();

        // Janela
        LogisticaJanelaAtendimento jan = new LogisticaJanelaAtendimento();
        jan.setIdLogisticaJanelaAtendimento(7L);
        jan.setCodigo("MANHA");
        when(janRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(jan)));
        when(janRepo.findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(7L, 1L, 1L)).thenReturn(Optional.of(jan));
        when(janRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        JanelaAtendimentoRequest janReq = new JanelaAtendimentoRequest("manha", "Manha",
                LocalTime.of(8, 0), LocalTime.of(12, 0), ModalidadeEntrega.ENTREGA_DOMICILIO,
                10, new BigDecimal("500"), new BigDecimal("5"), true);
        assertThat(controller.listarJanelas(null, true, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.obterJanela(7L, req).codigo()).isEqualTo("MANHA");
        assertThat(controller.criarJanela(janReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarJanela(7L, janReq, req).codigo()).isEqualTo("MANHA");
        assertThat(controller.desativarJanela(7L, req).ativo()).isFalse();
        assertThatThrownBy(() -> service.salvarJanela(null, new JanelaAtendimentoRequest("X", "X",
                LocalTime.of(12, 0), LocalTime.of(8, 0), null, 1, BigDecimal.ONE, BigDecimal.ONE, true),
                1L, 1L, "u", req)).isInstanceOf(IllegalArgumentException.class);

        // Bloqueio
        LogisticaBloqueioCalendario bloq = new LogisticaBloqueioCalendario();
        bloq.setIdLogisticaBloqueioCalendario(8L);
        bloq.setDataBloqueio(LocalDate.now());
        when(bloqRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(bloq)));
        when(bloqRepo.findByIdLogisticaBloqueioCalendarioAndEmpresaIdAndFilialId(8L, 1L, 1L)).thenReturn(Optional.of(bloq));
        when(bloqRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        BloqueioCalendarioRequest bloqReq = new BloqueioCalendarioRequest(LocalDate.now(), 7L, 4L, "Feriado", "FERIADO");
        assertThat(controller.listarBloqueios(LocalDate.now(), LocalDate.now(), true, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.criarBloqueio(bloqReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarBloqueio(8L, bloqReq, req).motivo()).isEqualTo("Feriado");
        assertThat(service.criarBloqueio(bloqReq, 1L, 1L, "u", req).motivo()).isEqualTo("Feriado");
        controller.removerBloqueio(8L, req);
        assertThat(bloq.isAtivo()).isFalse();

        // Motivo Ocorrencia
        LogisticaMotivoOcorrencia motOc = new LogisticaMotivoOcorrencia();
        motOc.setIdLogisticaMotivoOcorrencia(9L);
        motOc.setCodigo("AUSENTE");
        when(motOcRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(motOc)));
        when(motOcRepo.findByIdLogisticaMotivoOcorrenciaAndEmpresaIdAndFilialId(9L, 1L, 1L)).thenReturn(Optional.of(motOc));
        when(motOcRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        MotivoOcorrenciaRequest motOcReq = new MotivoOcorrenciaRequest("ausente", "Cliente ausente", "ENTREGA",
                true, true, false, true);
        assertThat(controller.listarMotivos(null, true, 0, 10, null, req).content()).hasSize(1);
        assertThat(controller.obterMotivo(9L, req).codigo()).isEqualTo("AUSENTE");
        assertThat(controller.criarMotivo(motOcReq, req).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(controller.atualizarMotivo(9L, motOcReq, req).exigeFoto()).isTrue();
        assertThat(controller.desativarMotivo(9L, req).ativo()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void retornoMercadoriaServiceCobreBranchesDeAberturaConferenciaEEncerramento() {
        LogisticaRetornoMercadoriaRepository retRepo = mock(LogisticaRetornoMercadoriaRepository.class);
        LogisticaRetornoItemRepository retItemRepo = mock(LogisticaRetornoItemRepository.class);
        LogisticaCargaRepository cargaRepo = mock(LogisticaCargaRepository.class);
        LogisticaCargaParadaRepository paradaRepo = mock(LogisticaCargaParadaRepository.class);
        LogisticaOrdemEntregaRepository ordemRepo = mock(LogisticaOrdemEntregaRepository.class);
        LogisticaOrdemEntregaItemRepository ordemItemRepo = mock(LogisticaOrdemEntregaItemRepository.class);
        LogisticaAgendamentoRepository agRepo = mock(LogisticaAgendamentoRepository.class);
        LogisticaCustodiaMovimentoRepository custRepo = mock(LogisticaCustodiaMovimentoRepository.class);
        LogisticaHistoricoEventoRepository histRepo = mock(LogisticaHistoricoEventoRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        VendaRepository vendaRepo = mock(VendaRepository.class);
        ProdutoVendaRepository pvRepo = mock(ProdutoVendaRepository.class);
        CustodiaLogisticaService custSvc = mock(CustodiaLogisticaService.class);
        EstoqueMovimentacaoService estSvc = mock(EstoqueMovimentacaoService.class);
        AcompanhamentoEntregaService acompSvc = mock(AcompanhamentoEntregaService.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        RetornoMercadoriaService service = new RetornoMercadoriaService(
                retRepo, retItemRepo, cargaRepo, paradaRepo, ordemRepo, ordemItemRepo, agRepo, custRepo, histRepo,
                prodRepo, vendaRepo, pvRepo, custSvc, estSvc, acompSvc, tenantSupport);

        // listar / obter / toResponses vazio
        when(retRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        assertThat(service.listar(null, null, null, null, null, 1L, 1L, PageRequest.of(0, 10)).content()).isEmpty();
        assertThat(service.toResponses(List.of(), 1L, 1L)).isEmpty();
        assertThatThrownBy(() -> service.obter(99L, 1L, 1L)).isInstanceOf(EntityNotFoundException.class);

        // Idempotencia filial divergente em abrirRetorno
        LogisticaRetornoMercadoria existingRet = new LogisticaRetornoMercadoria();
        existingRet.setIdLogisticaRetornoMercadoria(10L);
        existingRet.setEmpresaId(1L);
        existingRet.setFilialId(2L);
        existingRet.setCargaId(50L);
        existingRet.setStatus(StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA);
        when(retRepo.findByIdempotencyKeyAndEmpresaId("K1", 1L)).thenReturn(Optional.of(existingRet));
        assertThatThrownBy(() -> service.abrirRetorno(
                new AbrirRetornoRequest(50L, null, null, null, List.of(), "K1"), 1L, 1L, 1L, "u", req))
                .isInstanceOf(ResponseStatusException.class);

        // Replay mesma filial em abrirRetorno
        existingRet.setFilialId(1L);
        when(cargaRepo.findByIdLogisticaCargaInAndEmpresaIdAndFilialId(anyCollection(), eq(1L), eq(1L)))
                .thenReturn(List.of());
        when(retItemRepo.findByRetornoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(anyCollection(), eq(1L), eq(1L)))
                .thenReturn(List.of());
        assertThat(service.abrirRetorno(
                new AbrirRetornoRequest(50L, null, null, null, List.of(), "K1"), 1L, 1L, 1L, "u", req).id())
                .isEqualTo(10L);

        // Carga CANCELADA
        LogisticaCarga cargaCanc = new LogisticaCarga();
        cargaCanc.setIdLogisticaCarga(51L);
        cargaCanc.setStatus(CargaStatus.CANCELADA);
        when(cargaRepo.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(51L, 1L, 1L)).thenReturn(Optional.of(cargaCanc));
        assertThatThrownBy(() -> service.abrirRetorno(
                new AbrirRetornoRequest(51L, null, null, null, List.of(), null), 1L, 1L, 1L, "u", req))
                .isInstanceOf(ResponseStatusException.class);

        // Avulso sem ordemEntregaId com ordemEntregaItemId informado -> 422
        LogisticaCarga cargaAtiva = new LogisticaCarga();
        cargaAtiva.setIdLogisticaCarga(52L);
        cargaAtiva.setStatus(CargaStatus.EM_TRANSITO);
        when(cargaRepo.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(52L, 1L, 1L)).thenReturn(Optional.of(cargaAtiva));
        Produto prod = new Produto();
        prod.setIdProduto(100L);
        prod.setDescricao("Prod 100");
        prod.setQuantidadeEstoque(new BigDecimal("10"));
        prod.setCusto(new BigDecimal("5"));
        when(prodRepo.findByIdProdutoInAndEmpresaIdAndFilialId(anyCollection(), eq(1L), eq(1L))).thenReturn(List.of(prod));
        when(prodRepo.findByIdProdutoAndEmpresaIdAndFilialId(100L, 1L, 1L)).thenReturn(Optional.of(prod));

        assertThatThrownBy(() -> service.abrirRetorno(
                new AbrirRetornoRequest(52L, null, null, null,
                        List.of(new RetornoItemInput(999L, 100L, BigDecimal.ONE, null)), null),
                1L, 1L, 1L, "u", req))
                .isInstanceOf(ResponseStatusException.class);

        // Avulso valido (ordem == null, itens explicitos sem ordemEntregaItemId)
        when(retRepo.save(any())).thenAnswer(i -> {
            LogisticaRetornoMercadoria r = i.getArgument(0);
            if (r.getIdLogisticaRetornoMercadoria() == null) r.setIdLogisticaRetornoMercadoria(20L);
            return r;
        });
        when(retItemRepo.saveAll(any())).thenAnswer(i -> i.getArgument(0));
        RetornoMercadoriaResponse retAvulso = service.abrirRetorno(
                new AbrirRetornoRequest(52L, null, null, "avulso",
                        List.of(new RetornoItemInput(null, 100L, new BigDecimal("2.0000"), "sobra")), null),
                1L, 1L, 1L, "u", req);
        assertThat(retAvulso.id()).isEqualTo(20L);

        // Conferir retorno branches: CANCELADO / CONCLUIDO / QUARENTENA / REAGENDAR / REGISTRAR_PERDA
        LogisticaRetornoMercadoria retConf = new LogisticaRetornoMercadoria();
        retConf.setIdLogisticaRetornoMercadoria(30L);
        retConf.setEmpresaId(1L);
        retConf.setFilialId(1L);
        retConf.setCargaId(52L);
        retConf.setStatus(StatusRetornoMercadoria.CANCELADO);
        when(retRepo.findByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(30L, 1L, 1L))
                .thenReturn(Optional.of(retConf));
        when(retRepo.findLockedByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(30L, 1L, 1L))
                .thenReturn(Optional.of(retConf));
        assertThatThrownBy(() -> service.conferirRetorno(30L,
                new ConferirRetornoRequest(List.of(new ConferirRetornoItemInput(1L, CondicaoFisicaRetorno.AVARIADO,
                        AcaoDestinoRetorno.QUARENTENA, null)), null, null, false, null),
                1L, 1L, 1L, "u", req)).isInstanceOf(ResponseStatusException.class);

        retConf.setStatus(StatusRetornoMercadoria.CONCLUIDO);
        when(histRepo.findByEmpresaIdAndFilialIdAndClientEventIdAndEtapa(1L, 1L, "RET-CONF-30-CK1",
                EtapaHistoricoLogistico.EM_RETORNO)).thenReturn(Optional.of(new LogisticaHistoricoEvento()));
        assertThat(service.conferirRetorno(30L,
                new ConferirRetornoRequest(List.of(new ConferirRetornoItemInput(1L, CondicaoFisicaRetorno.AVARIADO,
                        AcaoDestinoRetorno.QUARENTENA, null)), null, null, false, "CK1"),
                1L, 1L, 1L, "u", req).status()).isEqualTo(StatusRetornoMercadoria.CONCLUIDO);
        assertThatThrownBy(() -> service.conferirRetorno(30L,
                new ConferirRetornoRequest(List.of(new ConferirRetornoItemInput(1L, CondicaoFisicaRetorno.AVARIADO,
                        AcaoDestinoRetorno.QUARENTENA, null)), null, null, false, null),
                1L, 1L, 1L, "u", req)).isInstanceOf(ResponseStatusException.class);

        // Conferir com REAGENDAR + REGISTRAR_PERDA + QUARENTENA
        retConf.setStatus(StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA);
        retConf.setOrdemEntregaId(70L);
        LogisticaOrdemEntrega oe = new LogisticaOrdemEntrega();
        oe.setIdLogisticaOrdemEntrega(70L);
        oe.setAgendamentoId(80L);
        oe.setVendaId(90L);
        oe.setStatus(OrdemEntregaStatus.EM_RETORNO);
        when(ordemRepo.findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(70L, 1L, 1L)).thenReturn(Optional.of(oe));
        when(ordemRepo.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(70L, 1L, 1L)).thenReturn(Optional.of(oe));
        LogisticaAgendamento ag = new LogisticaAgendamento();
        ag.setIdLogisticaAgendamento(80L);
        when(agRepo.findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(80L, 1L, 1L)).thenReturn(Optional.of(ag));

        LogisticaRetornoItem ri1 = new LogisticaRetornoItem();
        ri1.setIdLogisticaRetornoItem(101L);
        ri1.setProdutoId(100L);
        ri1.setQuantidadeRetornada(BigDecimal.ONE);
        LogisticaRetornoItem ri2 = new LogisticaRetornoItem();
        ri2.setIdLogisticaRetornoItem(102L);
        ri2.setProdutoId(100L);
        ri2.setQuantidadeRetornada(BigDecimal.ONE);
        LogisticaRetornoItem ri3 = new LogisticaRetornoItem();
        ri3.setIdLogisticaRetornoItem(103L);
        ri3.setProdutoId(100L);
        ri3.setQuantidadeRetornada(BigDecimal.ONE);
        when(retItemRepo.findByRetornoIdAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(30L, 1L, 1L))
                .thenReturn(List.of(ri1, ri2, ri3));
        Model.EstoqueMovimentacao movMock = new Model.EstoqueMovimentacao();
        movMock.setIdMovimentacao(555L);
        when(estSvc.registrar(any(), eq(TipoMovimentacaoEstoque.PERDA), any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any())).thenReturn(movMock);

        RetornoMercadoriaResponse resConf = service.conferirRetorno(30L,
                new ConferirRetornoRequest(List.of(
                        new ConferirRetornoItemInput(101L, CondicaoFisicaRetorno.INTEGRO_COMERCIALIZAVEL,
                                AcaoDestinoRetorno.REAGENDAR, "reag"),
                        new ConferirRetornoItemInput(102L, CondicaoFisicaRetorno.AVARIADO,
                                AcaoDestinoRetorno.REGISTRAR_PERDA, "perda"),
                        new ConferirRetornoItemInput(103L, CondicaoFisicaRetorno.QUARENTENA,
                                AcaoDestinoRetorno.QUARENTENA, null)),
                        LocalDate.now().plusDays(2), "obs", false, null),
                1L, 1L, 1L, "u", req);
        assertThat(resConf.status()).isEqualTo(StatusRetornoMercadoria.CONCLUIDO);
        assertThat(oe.getStatus()).isEqualTo(OrdemEntregaStatus.REAGENDADA);

        // encerrarCargaRetorno: ja ENCERRADA sem retornos e status invalido
        LogisticaCarga cargaEnc = new LogisticaCarga();
        cargaEnc.setIdLogisticaCarga(60L);
        cargaEnc.setNumeroRomaneio("ROM-60");
        cargaEnc.setStatus(CargaStatus.ENCERRADA);
        when(cargaRepo.findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(60L, 1L, 1L)).thenReturn(Optional.of(cargaEnc));
        when(retRepo.findByCargaIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(60L, 1L, 1L)).thenReturn(List.of());
        assertThat(service.encerrarCargaRetorno(60L, 1L, 1L, 1L, req).cargaEncerrada()).isTrue();

        cargaEnc.setStatus(CargaStatus.PLANEJADA);
        assertThatThrownBy(() -> service.encerrarCargaRetorno(60L, 1L, 1L, 1L, req))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ocorrenciaCustodiaOutboxEStorageCobremBranchesPrincipais() {
        // 1. OcorrenciaLogisticaService
        LogisticaOcorrenciaRepository ocRepo = mock(LogisticaOcorrenciaRepository.class);
        LogisticaMotivoOcorrenciaRepository motivoRepo = mock(LogisticaMotivoOcorrenciaRepository.class);
        LogisticaOrdemEntregaRepository ordemRepo = mock(LogisticaOrdemEntregaRepository.class);
        LogisticaOrdemEntregaItemRepository ordemItemRepo = mock(LogisticaOrdemEntregaItemRepository.class);
        LogisticaCargaRepository cargaRepo = mock(LogisticaCargaRepository.class);
        LogisticaCargaParadaRepository paradaRepo = mock(LogisticaCargaParadaRepository.class);
        LogisticaAgendamentoRepository agRepo = mock(LogisticaAgendamentoRepository.class);
        LogisticaJanelaAtendimentoRepository janRepo = mock(LogisticaJanelaAtendimentoRepository.class);
        LogisticaEvidenciaArquivoRepository evRepo = mock(LogisticaEvidenciaArquivoRepository.class);
        LogisticaRetornoMercadoriaRepository retRepo = mock(LogisticaRetornoMercadoriaRepository.class);
        RetornoMercadoriaService retSvc = mock(RetornoMercadoriaService.class);
        AcompanhamentoEntregaService acompSvc = mock(AcompanhamentoEntregaService.class);
        LogisticsNotificationOutboxService outboxSvc = mock(LogisticsNotificationOutboxService.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        OcorrenciaLogisticaService ocSvc = new OcorrenciaLogisticaService(
                ocRepo, retRepo, motivoRepo, ordemRepo, ordemItemRepo, cargaRepo, paradaRepo, agRepo, janRepo,
                evRepo, retSvc, acompSvc, outboxSvc, tenantSupport);

        when(ocRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        assertThat(ocSvc.listar(null, null, null, null, null, null, null, null, 1L, 1L, PageRequest.of(0, 10)).content())
                .isEmpty();
        assertThatThrownBy(() -> ocSvc.obter(1L, 1L, 1L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> ocSvc.criarOcorrencia(
                new CriarOcorrenciaRequest(null, null, null, null, "OUTROS", "desc",
                        EncaminhamentoOcorrencia.ANALISE_GESTOR, null, null, null, null, null, null),
                1L, 1L, 1L, "u", req)).isInstanceOf(IllegalArgumentException.class);

        LogisticaMotivoOcorrencia motFoto = new LogisticaMotivoOcorrencia();
        motFoto.setIdLogisticaMotivoOcorrencia(1L);
        motFoto.setCodigo("AVARIA");
        motFoto.setDescricao("Avaria");
        motFoto.setExigeFoto(true);
        when(motivoRepo.findByIdLogisticaMotivoOcorrenciaAndEmpresaIdAndFilialId(1L, 1L, 1L))
                .thenReturn(Optional.of(motFoto));
        assertThatThrownBy(() -> ocSvc.criarOcorrencia(
                new CriarOcorrenciaRequest(null, null, 10L, 1L, null, "desc",
                        EncaminhamentoOcorrencia.ANALISE_GESTOR, null, null, null, null, null, null),
                1L, 1L, 1L, "u", req)).isInstanceOf(ResponseStatusException.class);

        // tratarOcorrencia -> NOVA_SEPARACAO
        LogisticaOcorrencia oc = new LogisticaOcorrencia();
        oc.setIdLogisticaOcorrencia(5L);
        oc.setEmpresaId(1L);
        oc.setFilialId(1L);
        oc.setOrdemEntregaId(70L);
        oc.setTipoCodigo("RECUSA");
        oc.setStatus(StatusOcorrenciaLogistica.ABERTA);
        oc.setEncaminhamento(EncaminhamentoOcorrencia.ANALISE_GESTOR);
        LogisticaOrdemEntrega oe = new LogisticaOrdemEntrega();
        oe.setIdLogisticaOrdemEntrega(70L);
        oe.setStatus(OrdemEntregaStatus.NAO_REALIZADA);
        when(ocRepo.findByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(5L, 1L, 1L)).thenReturn(Optional.of(oc));
        when(ocRepo.findLockedByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(5L, 1L, 1L)).thenReturn(Optional.of(oc));
        when(ordemRepo.findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(70L, 1L, 1L)).thenReturn(Optional.of(oe));
        when(ordemRepo.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(70L, 1L, 1L)).thenReturn(Optional.of(oe));
        when(ocRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(ordemRepo.findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(anyCollection(), eq(1L), eq(1L)))
                .thenReturn(List.of(oe));
        assertThat(ocSvc.tratarOcorrencia(5L,
                new TratarOcorrenciaRequest(StatusOcorrenciaLogistica.EM_TRATAMENTO,
                        EncaminhamentoOcorrencia.NOVA_SEPARACAO, "reabrir", null, null, false),
                1L, 1L, 1L, "u", req).encaminhamento()).isEqualTo(EncaminhamentoOcorrencia.NOVA_SEPARACAO);
        assertThat(oe.getStatus()).isEqualTo(OrdemEntregaStatus.REAGENDADA);

        // 2. CustodiaLogisticaService
        LogisticaCustodiaMovimentoRepository custRepo = mock(LogisticaCustodiaMovimentoRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        LogisticaAgendamentoRepository agRepo2 = mock(LogisticaAgendamentoRepository.class);
        LogisticaAgendamentoItemRepository agItemRepo2 = mock(LogisticaAgendamentoItemRepository.class);
        LogisticaCapacidadeDiaRepository capRepo = mock(LogisticaCapacidadeDiaRepository.class);
        CustodiaLogisticaService custSvc = new CustodiaLogisticaService(
                custRepo, prodRepo, agRepo2, agItemRepo2, capRepo);

        Venda venda = new Venda();
        venda.setIdVenda(10L);
        venda.setEmpresaId(1L);
        venda.setFilialId(1L);
        venda.setEstoqueMovimentado(false);
        LogisticaCustodiaMovimento resMov = new LogisticaCustodiaMovimento();
        resMov.setProdutoId(100L);
        resMov.setTipoMovimento(TipoMovimentoCustodia.RESERVA_PRE_CAIXA);
        resMov.setStatusCustodia(CustodiaStatus.RESERVADO);
        resMov.setQuantidade(new BigDecimal("5.0000"));
        when(custRepo.findByVendaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(10L, 1L, 1L))
                .thenReturn(List.of(resMov));
        Produto prod = new Produto();
        prod.setIdProduto(100L);
        prod.setQuantidadeReservada(new BigDecimal("5.0000"));
        when(prodRepo.findLockedByIdProdutoAndEmpresaIdAndFilialId(100L, 1L, 1L)).thenReturn(Optional.of(prod));
        when(custRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        custSvc.liberarReservaECustodiaRetornoPreCaixa(venda, 1L, 2L, 3L, 100L, new BigDecimal("2.0000"),
                BigDecimal.ONE, "u");
        assertThat(prod.getQuantidadeReservada()).isEqualByComparingTo("3.0000");

        LogisticaAgendamento ag2 = new LogisticaAgendamento();
        ag2.setIdLogisticaAgendamento(4L);
        ag2.setEmpresaId(1L);
        ag2.setFilialId(1L);
        ag2.setVendaId(10L);
        ag2.setCapacidadeDiaId(99L);
        ag2.setPesoTotalKg(BigDecimal.TEN);
        ag2.setVolumeTotalM3(BigDecimal.ONE);
        LogisticaCapacidadeDia cap = new LogisticaCapacidadeDia();
        cap.setPedidosAlocados(2);
        cap.setPesoAlocadoKg(new BigDecimal("20"));
        cap.setVolumeAlocadoM3(new BigDecimal("2"));
        when(capRepo.findLockedByIdLogisticaCapacidadeDiaAndEmpresaIdAndFilialId(99L, 1L, 1L))
                .thenReturn(Optional.of(cap));
        custSvc.liberarSlotCapacidade(ag2);
        assertThat(cap.getPedidosAlocados()).isEqualTo(1);
        custSvc.registrarBaixaRetiradaExpedicao(ag2, Map.of(100L, BigDecimal.ONE), "RET-1", "Maria", "u");
        custSvc.registrarDespachoTransito(1L, 1L, 2L, 3L, 10L, 4L, 100L, BigDecimal.ONE, "ROM-1", "u");

        // 3. LogisticsNotificationOutboxService
        LogisticaNotificacaoOutboxRepository outRepo = mock(LogisticaNotificacaoOutboxRepository.class);
        NotificacaoRepository notifRepo = mock(NotificacaoRepository.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> mailProv = mock(ObjectProvider.class);
        JavaMailSender mailSender = mock(JavaMailSender.class);
        when(mailProv.getIfAvailable()).thenReturn(mailSender);
        ApplicationEventPublisher pub = mock(ApplicationEventPublisher.class);
        LogisticsNotificationOutboxService outSvc = new LogisticsNotificationOutboxService(
                outRepo, notifRepo, mailProv, null, pub);
        ReflectionTestUtils.setField(outSvc, "emailEnabled", true);
        when(outRepo.save(any())).thenAnswer(i -> {
            LogisticaNotificacaoOutbox r = i.getArgument(0);
            if (r.getIdLogisticaNotificacaoOutbox() == null) r.setIdLogisticaNotificacaoOutbox(1L);
            return r;
        });

        List<LogisticaNotificacaoOutbox> enq = outSvc.enfileirar(new EnfileirarNotificacaoCommand(
                1L, 1L, NotificacaoLogisticaEventoTipo.ENTREGA_EM_TRANSPORTE, "Ordem", 1L,
                "cli@apex.com\r\nBcc:evil@x.com", "61999999999", "Saiu\r\nHeader", "Msg", Map.of("k", "v"), "BK1"));
        assertThat(enq).hasSize(3);

        ReflectionTestUtils.setField(enq.get(0), "canal", NotificacaoLogisticaCanal.IN_APP);
        ReflectionTestUtils.setField(enq.get(1), "canal", NotificacaoLogisticaCanal.EMAIL);
        ReflectionTestUtils.setField(enq.get(2), "canal", NotificacaoLogisticaCanal.WHATSAPP);
        when(outRepo.findTop50ByStatusInAndProximaTentativaEmLessThanEqualOrderByCriadoEmAsc(any(), any()))
                .thenReturn(enq);
        assertThat(outSvc.processarPendentes()).isEqualTo(3);
        verify(mailSender).send(any(SimpleMailMessage.class));
        verify(notifRepo).save(any(Notificacao.class));

        // Falha no envio -> FALHA e DEAD_LETTER
        doThrow(new RuntimeException("SMTP down")).when(mailSender).send(any(SimpleMailMessage.class));
        enq.get(1).setStatus(NotificacaoOutboxStatus.FALHA);
        enq.get(1).setTentativas(4);
        when(outRepo.findById(enq.get(1).getIdLogisticaNotificacaoOutbox())).thenReturn(Optional.of(enq.get(1)));
        outSvc.processarRegistro(enq.get(1).getIdLogisticaNotificacaoOutbox());
        assertThat(enq.get(1).getStatus()).isEqualTo(NotificacaoOutboxStatus.DEAD_LETTER);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ordemEntregaServiceCobreOperacoesEValidacoes() {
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
        OrdemEntregaQrSupport qrSupport = new OrdemEntregaQrSupport("test-secret-key-32-bytes-minimum!!");
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        OrdemEntregaService service = new OrdemEntregaService(
                ordemRepo, itemRepo, volRepo, docRepo, agRepo, agItemRepo, sepLoteRepo, sepItemRepo,
                sepRatRepo, confRepo, janRepo, paradaRepo, cargaRepo, paramRepo, vendaRepo, pvRepo,
                prodRepo, cliRepo, endRepo, nfRepo, qrSupport, tenantSupport);

        LogisticaOrdemEntrega oe = new LogisticaOrdemEntrega();
        oe.setIdLogisticaOrdemEntrega(1L);
        oe.setEmpresaId(1L);
        oe.setFilialId(1L);
        oe.setNumeroOrdem("OE-0001");
        oe.setStatus(OrdemEntregaStatus.SEPARADA);
        oe.setQrTokenHash(qrSupport.sha256Hex("tok-1"));
        oe.setQuantidadeVolumes(1);
        oe.setPesoTotalKg(new BigDecimal("10"));
        oe.setVolumeTotalM3(new BigDecimal("0.5"));

        when(ordemRepo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(oe)));
        when(ordemRepo.findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(1L, 1L, 1L)).thenReturn(Optional.of(oe));
        when(ordemRepo.findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(1L, 1L, 1L)).thenReturn(Optional.of(oe));
        when(ordemRepo.findByQrTokenHashAndEmpresaIdAndFilialId(qrSupport.sha256Hex("tok-1"), 1L, 1L))
                .thenReturn(Optional.of(oe));
        when(ordemRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(paradaRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialId(1L, 1L, 1L)).thenReturn(List.of());
        when(paradaRepo.findByOrdemEntregaIdInAndEmpresaIdAndFilialId(anyCollection(), eq(1L), eq(1L)))
                .thenReturn(List.of());

        assertThat(service.listar(OrdemEntregaStatus.SEPARADA, null, null, null, LocalDate.now(), LocalDate.now(),
                "OE", 1L, 1L, PageRequest.of(0, 10)).content()).hasSize(1);
        assertThat(service.obter(1L, 1L, 1L).numeroOrdem()).isEqualTo("OE-0001");
        assertThat(service.obterPorQrToken("tok-1", 1L, 1L).id()).isEqualTo(1L);

        // Volumes: gerar, adicionar, remover
        LogisticaOrdemVolume v1 = new LogisticaOrdemVolume();
        v1.setIdLogisticaOrdemVolume(10L);
        v1.setOrdemEntregaId(1L);
        v1.setNumeroSequencia(1);
        v1.setTotalVolumes(1);
        v1.setCodigoVolume("OE-0001-V01");
        v1.setEtiquetaCodigo("ETQ-1");
        when(volRepo.findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
                1L, 1L, 1L)).thenReturn(List.of(v1));
        when(volRepo.findLockedByIdLogisticaOrdemVolumeAndOrdemEntregaIdAndEmpresaIdAndFilialId(
                10L, 1L, 1L, 1L)).thenReturn(Optional.of(v1));
        when(volRepo.saveAll(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(service.gerarVolumes(1L, new GerarVolumesRequest(2, "Caixa"), 1L, 1L, req).quantidadeVolumes())
                .isEqualTo(2);
        assertThat(service.adicionarVolume(1L, new CriarVolumeRequest(BigDecimal.ONE, BigDecimal.ONE, "Extra"),
                1L, 1L, req).quantidadeVolumes()).isEqualTo(2);
        assertThat(service.removerVolume(1L, 10L, 1L, 1L, req)).isNotNull();

        v1.setCarregado(true);
        assertThatThrownBy(() -> service.gerarVolumes(1L, new GerarVolumesRequest(1, null), 1L, 1L, req))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.removerVolume(1L, 10L, 1L, 1L, req))
                .isInstanceOf(ResponseStatusException.class);

        // Documentos: vincular (novo + idempotente), remover
        LogisticaOrdemDocumento doc = new LogisticaOrdemDocumento();
        doc.setIdLogisticaOrdemDocumento(20L);
        doc.setTipoDocumento(TipoDocumentoOrdem.DANFE);
        doc.setNumeroDocumento("NF-1");
        when(docRepo.findByIdLogisticaOrdemDocumentoAndOrdemEntregaIdAndEmpresaIdAndFilialId(20L, 1L, 1L, 1L))
                .thenReturn(Optional.of(doc));
        assertThat(service.vincularDocumento(1L, new VincularDocumentoRequest(TipoDocumentoOrdem.DANFE,
                55L, "NF-1", "CHAVE", "obs"), 1L, 1L, req)).isNotNull();
        when(docRepo.existsByOrdemEntregaIdAndTipoDocumentoAndReferenciaIdAndEmpresaIdAndFilialId(
                1L, TipoDocumentoOrdem.DANFE, 55L, 1L, 1L)).thenReturn(true);
        assertThat(service.vincularDocumento(1L, new VincularDocumentoRequest(TipoDocumentoOrdem.DANFE,
                55L, "NF-1", "CHAVE", "obs"), 1L, 1L, req)).isNotNull();
        assertThat(service.removerDocumento(1L, 20L, 1L, 1L, req)).isNotNull();

        // Reimpressao + Cancelar
        assertThat(service.registrarReimpressaoPdf(1L, 1L, 1L, req).reimpressoesCount()).isEqualTo(1);
        assertThat(service.cancelar(1L, new CancelarOrdemEntregaRequest("Cancelamento teste"), 1L, 1L, req).status())
                .isEqualTo(OrdemEntregaStatus.CANCELADA);
        assertThat(service.cancelar(1L, new CancelarOrdemEntregaRequest("Replay cancelado"), 1L, 1L, req).status())
                .isEqualTo(OrdemEntregaStatus.CANCELADA);
    }

    @Test
    void logisticaConfigServiceCobreParametrosEAtualizacao() {
        LogisticaParametroFilialRepository paramRepo = mock(LogisticaParametroFilialRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);
        LogisticaConfigService service = new LogisticaConfigService(paramRepo, prodRepo, tenantSupport);

        when(paramRepo.findByEmpresaIdAndFilialId(1L, 1L)).thenReturn(Optional.empty());
        when(paramRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        var init = service.obterOuInicializar(1L, 1L, "admin");
        assertThat(init.reservarPreCaixa()).isTrue();

        var upd = service.atualizar(new ParametroFilialRequest(
                "RESERVAR_PRE_CAIXA", false, true, true, new BigDecimal("5.00"),
                true, 2, 7, 30, 30,
                new BigDecimal("25.0000"), new BigDecimal("0.200000"), true), 1L, 1L, "admin", req);
        assertThat(upd.reservarPreCaixa()).isFalse();
        assertThat(upd.exigirConferenciaCega()).isTrue();
    }

    @Test
    void localTenantBinaryStorageAdapterCobreWebpValidacoesEPathTraversal(@TempDir Path tempDir) {
        LocalTenantBinaryStorageAdapter adapter = new LocalTenantBinaryStorageAdapter(tempDir.toString());
        byte[] validWebp = new byte[]{'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P', 0, 0};

        var stored = adapter.store(1L, 2L, "Assinatura", "sig.webp", "image/webp", validWebp);
        assertThat(stored.mimeType()).isEqualTo("image/webp");
        assertThat(adapter.exists(1L, 2L, stored.storageKey())).isTrue();
        assertThat(adapter.load(1L, 2L, stored.storageKey())).isEqualTo(validWebp);
        assertThat(adapter.delete(1L, 2L, stored.storageKey())).isTrue();

        assertThatThrownBy(() -> adapter.store(1L, 2L, "x", "a.png", "image/png", new byte[0]))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.store(1L, 2L, "x", "a.png", "image/png", new byte[5 * 1024 * 1024 + 1]))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.store(1L, 2L, "x", "a.txt", "text/plain", new byte[]{1, 2, 3, 4}))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.store(1L, 2L, "x", "a.png", "image/png", validWebp))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.load(1L, 2L, "empresa-1/filial-2/../outro/a.webp"))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.load(1L, 3L, stored.storageKey()))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.load(0L, 1L, stored.storageKey()))
                .isInstanceOf(ResponseStatusException.class);
    }
}
