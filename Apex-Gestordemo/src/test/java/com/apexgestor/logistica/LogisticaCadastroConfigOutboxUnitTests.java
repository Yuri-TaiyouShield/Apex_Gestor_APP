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
import Model.Usuario;
import Repository.NotificacaoRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import Service.TenantFeatureGuardService;
import com.apexgestor.comercial.config.ComercialProperties;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.cadastro.LogisticaAjudante;
import com.apexgestor.logistica.cadastro.LogisticaAjudanteRepository;
import com.apexgestor.logistica.cadastro.LogisticaBloqueioCalendario;
import com.apexgestor.logistica.cadastro.LogisticaBloqueioCalendarioRepository;
import com.apexgestor.logistica.cadastro.LogisticaCadastroController;
import com.apexgestor.logistica.cadastro.LogisticaCadastroDtos.*;
import com.apexgestor.logistica.cadastro.LogisticaCadastroService;
import com.apexgestor.logistica.cadastro.LogisticaDepositoEndereco;
import com.apexgestor.logistica.cadastro.LogisticaDepositoEnderecoRepository;
import com.apexgestor.logistica.cadastro.LogisticaJanelaAtendimento;
import com.apexgestor.logistica.cadastro.LogisticaJanelaAtendimentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotivoOcorrencia;
import com.apexgestor.logistica.cadastro.LogisticaMotivoOcorrenciaRepository;
import com.apexgestor.logistica.cadastro.LogisticaMotorista;
import com.apexgestor.logistica.cadastro.LogisticaMotoristaRepository;
import com.apexgestor.logistica.cadastro.LogisticaRegiaoEntrega;
import com.apexgestor.logistica.cadastro.LogisticaRegiaoEntregaRepository;
import com.apexgestor.logistica.cadastro.LogisticaRota;
import com.apexgestor.logistica.cadastro.LogisticaRotaBairro;
import com.apexgestor.logistica.cadastro.LogisticaRotaBairroRepository;
import com.apexgestor.logistica.cadastro.LogisticaRotaRepository;
import com.apexgestor.logistica.cadastro.LogisticaVeiculo;
import com.apexgestor.logistica.cadastro.LogisticaVeiculoRepository;
import com.apexgestor.logistica.config.LogisticaConfigDtos.*;
import com.apexgestor.logistica.config.LogisticaConfigService;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import com.apexgestor.logistica.integracao.LogisticaNotificacaoOutbox;
import com.apexgestor.logistica.integracao.LogisticaNotificacaoOutboxRepository;
import com.apexgestor.logistica.integracao.LogisticsNotificationOutboxService;
import com.apexgestor.logistica.integracao.NotificacaoLogisticaCanal;
import com.apexgestor.logistica.integracao.NotificacaoLogisticaEventoTipo;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.*;
import com.apexgestor.logistica.integracao.NotificacaoOutboxStatus;
import com.apexgestor.logistica.ocorrencia.TipoOcorrenciaLogistica;
import com.apexgestor.logistica.ports.BinaryStoragePort;
import com.apexgestor.logistica.ports.LocalTenantBinaryStorageAdapter;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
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
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class LogisticaCadastroConfigOutboxUnitTests {

    private static final Long EMP = 1L;
    private static final Long FIL = 2L;
    private static final String LOGIN = "admin.log";

    @SuppressWarnings("unchecked")
    @Test
    void cadastroServiceCobreTodosOsCrudValidacoesEDesativacoes() {
        LogisticaVeiculoRepository veicRepo = mock(LogisticaVeiculoRepository.class);
        LogisticaMotoristaRepository motRepo = mock(LogisticaMotoristaRepository.class);
        LogisticaAjudanteRepository ajuRepo = mock(LogisticaAjudanteRepository.class);
        LogisticaRegiaoEntregaRepository regRepo = mock(LogisticaRegiaoEntregaRepository.class);
        LogisticaRotaRepository rotaRepo = mock(LogisticaRotaRepository.class);
        LogisticaRotaBairroRepository bairroRepo = mock(LogisticaRotaBairroRepository.class);
        LogisticaDepositoEnderecoRepository endRepo = mock(LogisticaDepositoEnderecoRepository.class);
        LogisticaJanelaAtendimentoRepository janRepo = mock(LogisticaJanelaAtendimentoRepository.class);
        LogisticaBloqueioCalendarioRepository bloqRepo = mock(LogisticaBloqueioCalendarioRepository.class);
        LogisticaMotivoOcorrenciaRepository motOcRepo = mock(LogisticaMotivoOcorrenciaRepository.class);
        UsuarioRepository userRepo = mock(UsuarioRepository.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        LogisticaCadastroService service = new LogisticaCadastroService(
                veicRepo, motRepo, ajuRepo, regRepo, rotaRepo, bairroRepo, endRepo,
                janRepo, bloqRepo, motOcRepo, userRepo, tenantSupport);

        Pageable pageable = PageRequest.of(0, 10);

        // Veiculos
        LogisticaVeiculo veic = new LogisticaVeiculo();
        veic.setIdLogisticaVeiculo(10L);
        veic.setEmpresaId(EMP);
        veic.setFilialId(FIL);
        veic.setPlaca("ABC1D23");
        veic.setModelo("VUC");
        veic.setCapacidadePesoKg(new BigDecimal("2000.0000"));
        veic.setCapacidadeVolumeM3(new BigDecimal("12.000000"));
        when(veicRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(veic)));
        when(veicRepo.findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(10L, EMP, FIL)).thenReturn(Optional.of(veic));
        when(veicRepo.save(any(LogisticaVeiculo.class))).thenAnswer(inv -> {
            LogisticaVeiculo v = inv.getArgument(0);
            if (v.getIdLogisticaVeiculo() == null) v.setIdLogisticaVeiculo(10L);
            return v;
        });

        assertThat(service.listarVeiculos("ABC", true, EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.obterVeiculo(10L, EMP, FIL).placa()).isEqualTo("ABC1D23");
        VeiculoRequest veicReq = new VeiculoRequest("abc1d23", "VUC Master", "VUC", BigDecimal.TEN,
                new BigDecimal("3000"), new BigDecimal("14"), 6, "DISPONIVEL", "obs", true);
        assertThat(service.salvarVeiculo(null, veicReq, EMP, FIL, LOGIN, req).placa()).isEqualTo("ABC1D23");
        assertThat(service.salvarVeiculo(10L, veicReq, EMP, FIL, LOGIN, req).modelo()).isEqualTo("VUC Master");
        when(veicRepo.existsByPlacaAndEmpresaIdAndFilialId("XYZ9999", EMP, FIL)).thenReturn(true);
        VeiculoRequest veicDup = new VeiculoRequest("XYZ9999", "Dup", null, null,
                new BigDecimal("1000"), new BigDecimal("5"), null, null, "  ", null);
        assertThatThrownBy(() -> service.salvarVeiculo(null, veicDup, EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.desativarVeiculo(10L, EMP, FIL, req).ativo()).isFalse();

        // Motoristas
        LogisticaMotorista mot = new LogisticaMotorista();
        mot.setIdLogisticaMotorista(20L);
        mot.setEmpresaId(EMP);
        mot.setFilialId(FIL);
        mot.setNome("Carlos");
        mot.setCpf("12345678901");
        when(motRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(mot)));
        when(motRepo.findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(20L, EMP, FIL)).thenReturn(Optional.of(mot));
        when(motRepo.save(any(LogisticaMotorista.class))).thenAnswer(inv -> {
            LogisticaMotorista m = inv.getArgument(0);
            if (m.getIdLogisticaMotorista() == null) m.setIdLogisticaMotorista(20L);
            return m;
        });
        Usuario u = new Usuario();
        u.setIdUsuario(99L);
        when(userRepo.findByIdUsuarioAndEmpresaIdAndFilialId(99L, EMP, FIL)).thenReturn(Optional.of(u));

        assertThat(service.listarMotoristas("Car", true, EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.obterMotorista(20L, EMP, FIL).nome()).isEqualTo("Carlos");
        MotoristaRequest motReq = new MotoristaRequest(99L, "Carlos Silva", "123.456.789-01", "cnh123", "d",
                LocalDate.now().plusYears(2), "61999990000", "DISPONIVEL", true);
        assertThat(service.salvarMotorista(null, motReq, EMP, FIL, LOGIN, req).cpf()).isEqualTo("12345678901");
        assertThat(service.salvarMotorista(20L, motReq, EMP, FIL, LOGIN, req).nome()).isEqualTo("Carlos Silva");
        MotoristaRequest cpfInv = new MotoristaRequest(null, "Bad", "123", "cnh", "B", LocalDate.now(), null, null, null);
        assertThatThrownBy(() -> service.salvarMotorista(null, cpfInv, EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        when(motRepo.existsByCpfAndEmpresaIdAndFilialId("99988877766", EMP, FIL)).thenReturn(true);
        MotoristaRequest cpfDup = new MotoristaRequest(null, "Dup", "99988877766", "cnh", "B", LocalDate.now(), null, null, null);
        assertThatThrownBy(() -> service.salvarMotorista(null, cpfDup, EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        when(userRepo.findByIdUsuarioAndEmpresaIdAndFilialId(888L, EMP, FIL)).thenReturn(Optional.empty());
        MotoristaRequest userInv = new MotoristaRequest(888L, "U", "12345678901", "cnh", "B", LocalDate.now(), null, null, null);
        assertThatThrownBy(() -> service.salvarMotorista(20L, userInv, EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.desativarMotorista(20L, EMP, FIL, req).ativo()).isFalse();

        // Ajudantes
        LogisticaAjudante aju = new LogisticaAjudante();
        aju.setIdLogisticaAjudante(30L);
        aju.setEmpresaId(EMP);
        aju.setFilialId(FIL);
        aju.setNome("Joao");
        when(ajuRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(aju)));
        when(ajuRepo.findByIdLogisticaAjudanteAndEmpresaIdAndFilialId(30L, EMP, FIL)).thenReturn(Optional.of(aju));
        when(ajuRepo.save(any(LogisticaAjudante.class))).thenAnswer(inv -> {
            LogisticaAjudante a = inv.getArgument(0);
            if (a.getIdLogisticaAjudante() == null) a.setIdLogisticaAjudante(30L);
            return a;
        });

        assertThat(service.listarAjudantes("Jo", null, EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.obterAjudante(30L, EMP, FIL).nome()).isEqualTo("Joao");
        AjudanteRequest ajuReq = new AjudanteRequest(99L, "Joao Pedro", "11122233344", "61988887777", "DISPONIVEL", true);
        assertThat(service.salvarAjudante(null, ajuReq, EMP, FIL, LOGIN, req).nome()).isEqualTo("Joao Pedro");
        assertThat(service.salvarAjudante(30L, ajuReq, EMP, FIL, LOGIN, req).status()).isEqualTo("DISPONIVEL");
        assertThat(service.desativarAjudante(30L, EMP, FIL, req).ativo()).isFalse();

        // Regioes
        LogisticaRegiaoEntrega reg = new LogisticaRegiaoEntrega();
        reg.setIdLogisticaRegiaoEntrega(40L);
        reg.setEmpresaId(EMP);
        reg.setFilialId(FIL);
        reg.setCodigo("SUL");
        reg.setNome("Zona Sul");
        when(regRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(reg)));
        when(regRepo.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(40L, EMP, FIL)).thenReturn(Optional.of(reg));
        when(regRepo.save(any(LogisticaRegiaoEntrega.class))).thenAnswer(inv -> {
            LogisticaRegiaoEntrega r = inv.getArgument(0);
            if (r.getIdLogisticaRegiaoEntrega() == null) r.setIdLogisticaRegiaoEntrega(40L);
            return r;
        });

        assertThat(service.listarRegioes("Sul", true, EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.obterRegiao(40L, EMP, FIL).codigo()).isEqualTo("SUL");
        RegiaoEntregaRequest regReq = new RegiaoEntregaRequest("sul", "Zona Sul DF", "Brasilia", "df",
                "70000000", "71999999", new BigDecimal("25.00"), 2, 30, new BigDecimal("6000"), new BigDecimal("40"), true);
        assertThat(service.salvarRegiao(null, regReq, EMP, FIL, LOGIN, req).uf()).isEqualTo("DF");
        assertThat(service.salvarRegiao(40L, new RegiaoEntregaRequest("sul", "Zona Sul", null, " ", null, null, null, null, null, null, null, null),
                EMP, FIL, LOGIN, req).prazoPadraoDias()).isEqualTo(1);
        when(regRepo.existsByCodigoAndEmpresaIdAndFilialId("DUP", EMP, FIL)).thenReturn(true);
        assertThatThrownBy(() -> service.salvarRegiao(null,
                new RegiaoEntregaRequest("DUP", "Dup", null, null, null, null, null, null, null, null, null, null),
                EMP, FIL, LOGIN, req)).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.desativarRegiao(40L, EMP, FIL, req).ativo()).isFalse();

        // Rotas e Bairros
        LogisticaRota rota = new LogisticaRota();
        rota.setIdLogisticaRota(50L);
        rota.setEmpresaId(EMP);
        rota.setFilialId(FIL);
        rota.setCodigo("R01");
        rota.setNome("Rota Sul");
        LogisticaRotaBairro rb = new LogisticaRotaBairro();
        rb.setIdLogisticaRotaBairro(51L);
        rb.setRotaId(50L);
        rb.setBairro("Asa Sul");
        rb.setCidade("Brasilia");
        rb.setUf("DF");
        when(rotaRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(rota)));
        when(rotaRepo.findByIdLogisticaRotaAndEmpresaIdAndFilialId(50L, EMP, FIL)).thenReturn(Optional.of(rota));
        when(rotaRepo.save(any(LogisticaRota.class))).thenAnswer(inv -> {
            LogisticaRota r = inv.getArgument(0);
            if (r.getIdLogisticaRota() == null) r.setIdLogisticaRota(50L);
            return r;
        });
        when(bairroRepo.findByRotaIdInAndEmpresaIdAndFilialIdOrderByOrdemAtendimentoAsc(anyCollection(), eq(EMP), eq(FIL)))
                .thenReturn(List.of(rb));
        when(bairroRepo.findByRotaIdAndEmpresaIdAndFilialIdOrderByOrdemAtendimentoAsc(50L, EMP, FIL)).thenReturn(List.of(rb));
        when(bairroRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.listarRotas("R01", true, EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.obterRota(50L, EMP, FIL).bairros()).hasSize(1);
        RotaRequest rotaComBairros = new RotaRequest(40L, "r01", "Rota Sul", "seg,qua", "tarde",
                new BigDecimal("35.50"), 90, true,
                List.of(new RotaBairroRequest("Asa Sul", "Brasilia", "df", "702", null),
                        new RotaBairroRequest("Lago Sul", "Brasilia", "DF", "716", 2)));
        assertThat(service.salvarRota(null, rotaComBairros, EMP, FIL, LOGIN, req).bairros()).hasSize(2);
        assertThat(service.salvarRota(50L, rotaComBairros, EMP, FIL, LOGIN, req).codigo()).isEqualTo("R01");
        verify(bairroRepo).deleteByRotaIdAndEmpresaIdAndFilialId(50L, EMP, FIL);
        RotaRequest rotaSemBairros = new RotaRequest(null, "R01", "Rota Sul Sem", null, null, null, null, null, null);
        assertThat(service.salvarRota(50L, rotaSemBairros, EMP, FIL, LOGIN, req).bairros()).hasSize(1);
        when(regRepo.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(999L, EMP, FIL)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.salvarRota(null,
                new RotaRequest(999L, "R02", "Bad", null, null, null, null, null, null), EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        when(rotaRepo.existsByCodigoAndEmpresaIdAndFilialId("R99", EMP, FIL)).thenReturn(true);
        assertThatThrownBy(() -> service.salvarRota(null,
                new RotaRequest(null, "R99", "Dup", null, null, null, null, null, null), EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.desativarRota(50L, EMP, FIL, req).ativo()).isFalse();

        // Enderecos de estoque
        LogisticaDepositoEndereco end = new LogisticaDepositoEndereco();
        end.setIdLogisticaDepositoEndereco(60L);
        end.setEmpresaId(EMP);
        end.setFilialId(FIL);
        end.setCodigo("DEP-A1");
        end.setRua("A");
        when(endRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(end)));
        when(endRepo.findByIdLogisticaDepositoEnderecoAndEmpresaIdAndFilialId(60L, EMP, FIL)).thenReturn(Optional.of(end));
        when(endRepo.save(any(LogisticaDepositoEndereco.class))).thenAnswer(inv -> {
            LogisticaDepositoEndereco e = inv.getArgument(0);
            if (e.getIdLogisticaDepositoEndereco() == null) e.setIdLogisticaDepositoEndereco(60L);
            return e;
        });

        assertThat(service.listarEnderecosEstoque("DEP", true, EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.obterEnderecoEstoque(60L, EMP, FIL).codigo()).isEqualTo("DEP-A1");
        DepositoEnderecoRequest endReq = new DepositoEnderecoRequest("dep-a1", "central", "a", "p1", "n1", "ap1",
                "picking", new BigDecimal("500"), new BigDecimal("2"), 10, true);
        assertThat(service.salvarEnderecoEstoque(null, endReq, EMP, FIL, LOGIN, req).deposito()).isEqualTo("CENTRAL");
        assertThat(service.salvarEnderecoEstoque(60L, new DepositoEnderecoRequest("dep-a1", null, "a", null, null, null,
                null, null, null, null, null), EMP, FIL, LOGIN, req).ordemPicking()).isEqualTo(100);
        when(endRepo.existsByCodigoAndEmpresaIdAndFilialId("DUP-E", EMP, FIL)).thenReturn(true);
        assertThatThrownBy(() -> service.salvarEnderecoEstoque(null,
                new DepositoEnderecoRequest("DUP-E", null, "B", null, null, null, null, null, null, null, null),
                EMP, FIL, LOGIN, req)).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.desativarEnderecoEstoque(60L, EMP, FIL, req).ativo()).isFalse();

        // Janelas
        LogisticaJanelaAtendimento jan = new LogisticaJanelaAtendimento();
        jan.setIdLogisticaJanelaAtendimento(70L);
        jan.setEmpresaId(EMP);
        jan.setFilialId(FIL);
        jan.setCodigo("MANHA");
        jan.setNome("Manha");
        jan.setHoraInicio(LocalTime.of(8, 0));
        jan.setHoraFim(LocalTime.of(12, 0));
        when(janRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(jan)));
        when(janRepo.findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(70L, EMP, FIL)).thenReturn(Optional.of(jan));
        when(janRepo.save(any(LogisticaJanelaAtendimento.class))).thenAnswer(inv -> {
            LogisticaJanelaAtendimento j = inv.getArgument(0);
            if (j.getIdLogisticaJanelaAtendimento() == null) j.setIdLogisticaJanelaAtendimento(70L);
            return j;
        });

        assertThat(service.listarJanelas("MAN", true, EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.obterJanela(70L, EMP, FIL).codigo()).isEqualTo("MANHA");
        JanelaAtendimentoRequest janReq = new JanelaAtendimentoRequest("manha", "Turno Manha", LocalTime.of(8, 0),
                LocalTime.of(12, 0), ModalidadeEntrega.ENTREGA_DOMICILIO, 15, new BigDecimal("5000"), new BigDecimal("25"), true);
        assertThat(service.salvarJanela(null, janReq, EMP, FIL, LOGIN, req).codigo()).isEqualTo("MANHA");
        assertThat(service.salvarJanela(70L, janReq, EMP, FIL, LOGIN, req).nome()).isEqualTo("Turno Manha");
        assertThatThrownBy(() -> service.salvarJanela(null,
                new JanelaAtendimentoRequest("INV", "Inv", LocalTime.of(12, 0), LocalTime.of(8, 0), null, 5, BigDecimal.TEN, BigDecimal.ONE, null),
                EMP, FIL, LOGIN, req)).isInstanceOf(IllegalArgumentException.class);
        when(janRepo.existsByCodigoAndEmpresaIdAndFilialId("DUP-J", EMP, FIL)).thenReturn(true);
        assertThatThrownBy(() -> service.salvarJanela(null,
                new JanelaAtendimentoRequest("DUP-J", "Dup", LocalTime.of(8, 0), LocalTime.of(10, 0), null, 5, BigDecimal.TEN, BigDecimal.ONE, null),
                EMP, FIL, LOGIN, req)).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.desativarJanela(70L, EMP, FIL, req).ativo()).isFalse();

        // Bloqueios
        LogisticaBloqueioCalendario bloq = new LogisticaBloqueioCalendario();
        bloq.setIdLogisticaBloqueioCalendario(80L);
        bloq.setEmpresaId(EMP);
        bloq.setFilialId(FIL);
        bloq.setDataBloqueio(LocalDate.now().plusDays(1));
        bloq.setMotivo("Feriado");
        when(bloqRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(bloq)));
        when(bloqRepo.findByIdLogisticaBloqueioCalendarioAndEmpresaIdAndFilialId(80L, EMP, FIL)).thenReturn(Optional.of(bloq));
        when(bloqRepo.save(any(LogisticaBloqueioCalendario.class))).thenAnswer(inv -> {
            LogisticaBloqueioCalendario b = inv.getArgument(0);
            if (b.getIdLogisticaBloqueioCalendario() == null) b.setIdLogisticaBloqueioCalendario(80L);
            return b;
        });

        assertThat(service.listarBloqueios(LocalDate.now(), LocalDate.now().plusDays(5), true, EMP, FIL, pageable).content()).hasSize(1);
        BloqueioCalendarioRequest bloqReq = new BloqueioCalendarioRequest(LocalDate.now().plusDays(1), 70L, 40L, "Feriado Local", "feriado");
        assertThat(service.criarBloqueio(bloqReq, EMP, FIL, LOGIN, req).tipoBloqueio()).isEqualTo("FERIADO");
        assertThat(service.salvarBloqueio(80L, bloqReq, EMP, FIL, LOGIN, req).motivo()).isEqualTo("Feriado Local");
        when(janRepo.findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(999L, EMP, FIL)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.salvarBloqueio(null,
                new BloqueioCalendarioRequest(LocalDate.now(), 999L, null, "X", null), EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.salvarBloqueio(null,
                new BloqueioCalendarioRequest(LocalDate.now(), null, 999L, "X", null), EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        service.removerBloqueio(80L, EMP, FIL, req);
        assertThat(bloq.isAtivo()).isFalse();

        // Motivos de Ocorrencia
        LogisticaMotivoOcorrencia motOc = new LogisticaMotivoOcorrencia();
        motOc.setIdLogisticaMotivoOcorrencia(90L);
        motOc.setEmpresaId(EMP);
        motOc.setFilialId(FIL);
        motOc.setCodigo("AUSENTE");
        motOc.setDescricao("Cliente ausente");
        when(motOcRepo.findAll(any(Specification.class), eq(pageable))).thenReturn(new PageImpl<>(List.of(motOc)));
        when(motOcRepo.findByIdLogisticaMotivoOcorrenciaAndEmpresaIdAndFilialId(90L, EMP, FIL)).thenReturn(Optional.of(motOc));
        when(motOcRepo.save(any(LogisticaMotivoOcorrencia.class))).thenAnswer(inv -> {
            LogisticaMotivoOcorrencia m = inv.getArgument(0);
            if (m.getIdLogisticaMotivoOcorrencia() == null) m.setIdLogisticaMotivoOcorrencia(90L);
            return m;
        });

        assertThat(service.listarMotivos("AUS", true, EMP, FIL, pageable).content()).hasSize(1);
        assertThat(service.obterMotivo(90L, EMP, FIL).codigo()).isEqualTo("AUSENTE");
        MotivoOcorrenciaRequest motOcReq = new MotivoOcorrenciaRequest("ausente", "Cliente ausente no local", "entrega",
                true, true, false, true);
        assertThat(service.salvarMotivo(null, motOcReq, EMP, FIL, LOGIN, req).exigeFoto()).isTrue();
        assertThat(service.salvarMotivo(90L, motOcReq, EMP, FIL, LOGIN, req).categoria()).isEqualTo("ENTREGA");
        when(motOcRepo.existsByCodigoAndEmpresaIdAndFilialId("DUP-M", EMP, FIL)).thenReturn(true);
        assertThatThrownBy(() -> service.salvarMotivo(null,
                new MotivoOcorrenciaRequest("DUP-M", "Dup", null, null, null, null, null), EMP, FIL, LOGIN, req))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.desativarMotivo(90L, EMP, FIL, req).ativo()).isFalse();

        // EntityNotFoundException
        assertThatThrownBy(() -> service.obterVeiculo(999L, EMP, FIL)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.obterMotorista(999L, EMP, FIL)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.obterAjudante(999L, EMP, FIL)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.obterRegiao(999L, EMP, FIL)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.obterRota(999L, EMP, FIL)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.obterEnderecoEstoque(999L, EMP, FIL)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.obterJanela(999L, EMP, FIL)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.obterMotivo(999L, EMP, FIL)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void cadastroControllerDelegaTodosOsEndpointsCorretamente() {
        LogisticaCadastroService service = mock(LogisticaCadastroService.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        TenantFeatureGuardService featureGuard = mock(TenantFeatureGuardService.class);
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(tenantSupport.requireScope(req)).thenReturn(new ComercialTenantSupport.TenantScope(EMP, FIL, 7L, LOGIN));

        LogisticaCadastroController ctrl = new LogisticaCadastroController(service, tenantSupport, featureGuard);

        PageResponse<VeiculoResponse> emptyV = new PageResponse<>(List.of(), 0, 10, 0, 0, true, true, null);
        when(service.listarVeiculos(any(), any(), eq(EMP), eq(FIL), any())).thenReturn(emptyV);
        assertThat(ctrl.listarVeiculos(null, true, 0, 10, null, req)).isSameAs(emptyV);
        ctrl.obterVeiculo(1L, req);
        assertThat(ctrl.criarVeiculo(mock(VeiculoRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarVeiculo(1L, mock(VeiculoRequest.class), req);
        ctrl.desativarVeiculo(1L, req);

        ctrl.listarMotoristas(null, true, 0, 10, null, req);
        ctrl.obterMotorista(1L, req);
        assertThat(ctrl.criarMotorista(mock(MotoristaRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarMotorista(1L, mock(MotoristaRequest.class), req);
        ctrl.desativarMotorista(1L, req);

        ctrl.listarAjudantes(null, true, 0, 10, null, req);
        ctrl.obterAjudante(1L, req);
        assertThat(ctrl.criarAjudante(mock(AjudanteRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarAjudante(1L, mock(AjudanteRequest.class), req);
        ctrl.desativarAjudante(1L, req);

        ctrl.listarRegioes(null, true, 0, 10, null, req);
        ctrl.obterRegiao(1L, req);
        assertThat(ctrl.criarRegiao(mock(RegiaoEntregaRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarRegiao(1L, mock(RegiaoEntregaRequest.class), req);
        ctrl.desativarRegiao(1L, req);

        ctrl.listarRotas(null, true, 0, 10, null, req);
        ctrl.obterRota(1L, req);
        assertThat(ctrl.criarRota(mock(RotaRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarRota(1L, mock(RotaRequest.class), req);
        ctrl.desativarRota(1L, req);

        ctrl.listarEnderecosEstoque(null, true, 0, 10, null, req);
        ctrl.obterEnderecoEstoque(1L, req);
        assertThat(ctrl.criarEnderecoEstoque(mock(DepositoEnderecoRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarEnderecoEstoque(1L, mock(DepositoEnderecoRequest.class), req);
        ctrl.desativarEnderecoEstoque(1L, req);

        ctrl.listarJanelas(null, true, 0, 10, null, req);
        ctrl.obterJanela(1L, req);
        assertThat(ctrl.criarJanela(mock(JanelaAtendimentoRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarJanela(1L, mock(JanelaAtendimentoRequest.class), req);
        ctrl.desativarJanela(1L, req);

        ctrl.listarBloqueios(LocalDate.now(), LocalDate.now().plusDays(1), true, 0, 10, null, req);
        assertThat(ctrl.criarBloqueio(mock(BloqueioCalendarioRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarBloqueio(1L, mock(BloqueioCalendarioRequest.class), req);
        ctrl.removerBloqueio(1L, req);

        ctrl.listarMotivos(null, true, 0, 10, null, req);
        ctrl.obterMotivo(1L, req);
        assertThat(ctrl.criarMotivo(mock(MotivoOcorrenciaRequest.class), req).getStatusCode().value()).isEqualTo(201);
        ctrl.atualizarMotivo(1L, mock(MotivoOcorrenciaRequest.class), req);
        ctrl.desativarMotivo(1L, req);

        verify(service).removerBloqueio(1L, EMP, FIL, req);
    }

    @Test
    void configServiceCobreParametrosEClassificacaoDeModalidade() {
        LogisticaParametroFilialRepository paramRepo = mock(LogisticaParametroFilialRepository.class);
        ProdutoRepository prodRepo = mock(ProdutoRepository.class);
        ComercialTenantSupport tenantSupport = mock(ComercialTenantSupport.class);
        HttpServletRequest req = mock(HttpServletRequest.class);

        LogisticaConfigService service = new LogisticaConfigService(paramRepo, prodRepo, tenantSupport);

        when(paramRepo.findByEmpresaIdAndFilialId(EMP, FIL)).thenReturn(Optional.empty());
        when(paramRepo.save(any(LogisticaParametroFilial.class))).thenAnswer(inv -> {
            LogisticaParametroFilial p = inv.getArgument(0);
            if (p.getIdLogisticaParametroFilial() == null) p.setIdLogisticaParametroFilial(1L);
            return p;
        });

        ParametroFilialResponse init = service.obterOuInicializar(EMP, FIL, LOGIN);
        assertThat(init.id()).isEqualTo(1L);

        ParametroFilialRequest updReq = new ParametroFilialRequest(
                "custodia_caixa", true, true, true, new BigDecimal("5.00"),
                true, 2, 10, 45, 30, new BigDecimal("25.0000"), new BigDecimal("0.200000"), true);
        ParametroFilialResponse updated = service.atualizar(updReq, EMP, FIL, LOGIN, req);
        assertThat(updated.politicaEstoque()).isEqualTo("CUSTODIA_CAIXA");
        assertThat(updated.exigirSodSeparacaoConferencia()).isTrue();

        // Classificacao com 3 produtos (leve dimensao cm, pesado exige expedicao, entrega domicilio)
        LogisticaParametroFilial param = new LogisticaParametroFilial();
        param.setPesoLimiteRetiradaImediataKg(new BigDecimal("20.0000"));
        param.setVolumeLimiteRetiradaImediataM3(new BigDecimal("0.500000"));
        when(paramRepo.findByEmpresaIdAndFilialId(EMP, FIL)).thenReturn(Optional.of(param));

        Produto pLeve = new Produto();
        pLeve.setIdProduto(101L);
        pLeve.setDescricao("Parafuso");
        pLeve.setPesoBrutoKg(new BigDecimal("1.0"));
        pLeve.setAlturaCm(new BigDecimal("10"));
        pLeve.setLarguraCm(new BigDecimal("10"));
        pLeve.setComprimentoCm(new BigDecimal("10"));
        pLeve.setQuantidadeEstoque(new BigDecimal("50"));
        pLeve.setQuantidadeReservada(new BigDecimal("5"));
        pLeve.setExigeExpedicao(false);
        pLeve.setDisponivelAreaVenda(true);

        Produto pPesado = new Produto();
        pPesado.setIdProduto(102L);
        pPesado.setDescricao("Cimento");
        pPesado.setPesoBrutoKg(new BigDecimal("50.0"));
        pPesado.setVolumeM3(new BigDecimal("0.04"));
        pPesado.setExigeExpedicao(true);
        pPesado.setDisponivelAreaVenda(false);

        when(prodRepo.findByIdProdutoInAndEmpresaIdAndFilialId(anyCollection(), eq(EMP), eq(FIL)))
                .thenReturn(List.of(pLeve, pPesado));

        ClassificarModalidadeResponse respMisto = service.classificarModalidade(
                new ClassificarModalidadeRequest(false, List.of(
                        new ClassificarItemRequest(101L, new BigDecimal("2"), null),
                        new ClassificarItemRequest(102L, new BigDecimal("1"), ModalidadeEntrega.RETIRADA_IMEDIATA))),
                EMP, FIL);
        assertThat(respMisto.pedidoHibrido()).isTrue();
        assertThat(respMisto.modalidadeDominante()).isEqualTo(ModalidadeEntrega.RETIRADA_EXPEDICAO);

        ClassificarModalidadeResponse respEnt = service.classificarModalidade(
                new ClassificarModalidadeRequest(true, List.of(
                        new ClassificarItemRequest(101L, BigDecimal.ONE, null),
                        new ClassificarItemRequest(102L, BigDecimal.ONE, ModalidadeEntrega.ENTREGA_DOMICILIO))),
                EMP, FIL);
        assertThat(respEnt.modalidadeDominante()).isEqualTo(ModalidadeEntrega.ENTREGA_DOMICILIO);

        ClassificarModalidadeResponse respImed = service.classificarModalidade(
                new ClassificarModalidadeRequest(false, List.of(
                        new ClassificarItemRequest(101L, BigDecimal.ONE, null))),
                EMP, FIL);
        assertThat(respImed.modalidadeDominante()).isEqualTo(ModalidadeEntrega.RETIRADA_IMEDIATA);

        assertThatThrownBy(() -> service.classificarModalidade(
                new ClassificarModalidadeRequest(false, List.of(new ClassificarItemRequest(999L, BigDecimal.ONE, null))),
                EMP, FIL)).isInstanceOf(IllegalArgumentException.class);
    }

    @SuppressWarnings("unchecked")
    @Test
    void outboxServiceCobreCanaisRetryDeadLetterEListar() {
        LogisticaNotificacaoOutboxRepository outboxRepo = mock(LogisticaNotificacaoOutboxRepository.class);
        NotificacaoRepository notifRepo = mock(NotificacaoRepository.class);
        ObjectProvider<JavaMailSender> mailProvider = mock(ObjectProvider.class);
        ObjectProvider<ComercialProperties> propsProvider = mock(ObjectProvider.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

        LogisticsNotificationOutboxService service = new LogisticsNotificationOutboxService(
                outboxRepo, notifRepo, mailProvider, propsProvider, publisher);

        assertThat(service.enfileirar(null)).isEmpty();

        when(outboxRepo.save(any(LogisticaNotificacaoOutbox.class))).thenAnswer(inv -> {
            LogisticaNotificacaoOutbox r = inv.getArgument(0);
            if (r.getIdLogisticaNotificacaoOutbox() == null) r.setIdLogisticaNotificacaoOutbox(100L);
            return r;
        });

        EnfileirarNotificacaoCommand cmd = new EnfileirarNotificacaoCommand(
                EMP, FIL, NotificacaoLogisticaEventoTipo.ENTREGA_EM_TRANSPORTE, "ORDEM_ENTREGA", 55L,
                "cli@apex.com\r\nBcc:evil@x.com", "61999998888", "Saiu\nAssunto", "Pedido em rota",
                Map.of("ordem", "OE-1"), "KEY-1");
        List<LogisticaNotificacaoOutbox> created = service.enfileirar(cmd);
        assertThat(created).hasSize(3);

        // Processar IN_APP (enabled e disabled)
        LogisticaNotificacaoOutbox inApp = created.get(0);
        when(outboxRepo.findById(100L)).thenReturn(Optional.of(inApp));
        service.onOutboxDispatchRequested(new OutboxDispatchRequestedEvent(null));
        service.onOutboxDispatchRequested(new OutboxDispatchRequestedEvent(100L));
        assertThat(inApp.getStatus()).isEqualTo(NotificacaoOutboxStatus.ENVIADA);
        verify(notifRepo).save(any(Notificacao.class));

        ReflectionTestUtils.setField(service, "inAppEnabled", false);
        inApp.setStatus(NotificacaoOutboxStatus.PENDENTE);
        service.processarRegistro(100L);
        assertThat(inApp.getStatus()).isEqualTo(NotificacaoOutboxStatus.IGNORADA_SEM_INTEGRACAO);

        // EMAIL: disabled -> no sender -> invalid email -> success -> failure -> dead letter
        LogisticaNotificacaoOutbox emailRow = created.get(1);
        emailRow.setIdLogisticaNotificacaoOutbox(101L);
        when(outboxRepo.findById(101L)).thenReturn(Optional.of(emailRow));
        service.processarRegistro(101L);
        assertThat(emailRow.getStatus()).isEqualTo(NotificacaoOutboxStatus.IGNORADA_SEM_INTEGRACAO);

        ReflectionTestUtils.setField(service, "emailEnabled", true);
        emailRow.setStatus(NotificacaoOutboxStatus.PENDENTE);
        when(mailProvider.getIfAvailable()).thenReturn(null);
        service.processarRegistro(101L);
        assertThat(emailRow.getStatus()).isEqualTo(NotificacaoOutboxStatus.IGNORADA_SEM_INTEGRACAO);

        JavaMailSender mailSender = mock(JavaMailSender.class);
        when(mailProvider.getIfAvailable()).thenReturn(mailSender);
        emailRow.setStatus(NotificacaoOutboxStatus.PENDENTE);
        emailRow.setDestinatario("invalido");
        service.processarRegistro(101L);
        assertThat(emailRow.getStatus()).isEqualTo(NotificacaoOutboxStatus.IGNORADA_SEM_INTEGRACAO);

        emailRow.setStatus(NotificacaoOutboxStatus.PENDENTE);
        emailRow.setDestinatario("cli@apex.com\r\n");
        service.processarRegistro(101L);
        assertThat(emailRow.getStatus()).isEqualTo(NotificacaoOutboxStatus.ENVIADA);
        verify(mailSender).send(any(SimpleMailMessage.class));

        // Falha com backoff -> FALHA e depois DEAD_LETTER
        ReflectionTestUtils.setField(service, "maxAttempts", 2);
        emailRow.setStatus(NotificacaoOutboxStatus.PENDENTE);
        emailRow.setTentativas(0);
        doThrow(new RuntimeException("SMTP timeout")).when(mailSender).send(any(SimpleMailMessage.class));
        service.processarRegistro(101L);
        assertThat(emailRow.getStatus()).isEqualTo(NotificacaoOutboxStatus.FALHA);
        service.processarRegistro(101L);
        assertThat(emailRow.getStatus()).isEqualTo(NotificacaoOutboxStatus.DEAD_LETTER);

        // WHATSAPP: disabled -> enabled + configured (phone invalido e valido)
        LogisticaNotificacaoOutbox whatsRow = created.get(2);
        whatsRow.setIdLogisticaNotificacaoOutbox(102L);
        when(outboxRepo.findTop50ByStatusInAndProximaTentativaEmLessThanEqualOrderByCriadoEmAsc(any(), any()))
                .thenReturn(List.of(whatsRow));
        assertThat(service.processarPendentes()).isEqualTo(1);
        assertThat(whatsRow.getStatus()).isEqualTo(NotificacaoOutboxStatus.IGNORADA_SEM_INTEGRACAO);

        ReflectionTestUtils.setField(service, "whatsappEnabled", true);
        ComercialProperties cp = new ComercialProperties();
        cp.getOrcamento().setWhatsappPhoneNumberId("12345");
        cp.getOrcamento().setWhatsappBearerToken("tok-test");
        when(propsProvider.getIfAvailable()).thenReturn(cp);
        whatsRow.setStatus(NotificacaoOutboxStatus.PENDENTE);
        whatsRow.setDestinatario("123");
        service.processarPendentes();
        assertThat(whatsRow.getUltimoErro()).contains("telefone valido");

        whatsRow.setStatus(NotificacaoOutboxStatus.PENDENTE);
        whatsRow.setDestinatario("61999998888");
        service.processarPendentes();
        assertThat(whatsRow.getUltimoErro()).contains("modo passivo");

        // Listar
        when(outboxRepo.findAll(any(Specification.class), eq(PageRequest.of(0, 10))))
                .thenReturn(new PageImpl<>(List.of(inApp)));
        assertThat(service.listar(NotificacaoLogisticaEventoTipo.ENTREGA_EM_TRANSPORTE, NotificacaoLogisticaCanal.IN_APP,
                NotificacaoOutboxStatus.ENVIADA, "ORDEM_ENTREGA", 55L, EMP, FIL, PageRequest.of(0, 10)).content()).hasSize(1);
    }

    @Test
    void binaryStorageAdapterETipoOcorrenciaCobremValidacoesDeSeguranca(@TempDir Path tempDir) {
        assertThat(TipoOcorrenciaLogistica.values()).hasSize(11);
        assertThat(TipoOcorrenciaLogistica.valueOf("RECUSA_TOTAL")).isEqualTo(TipoOcorrenciaLogistica.RECUSA_TOTAL);

        assertThatThrownBy(() -> new LocalTenantBinaryStorageAdapter("   "))
                .isInstanceOf(IllegalArgumentException.class);

        LocalTenantBinaryStorageAdapter adapter = new LocalTenantBinaryStorageAdapter(tempDir.toString());
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0};
        byte[] webp = new byte[]{0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50};

        assertThat(LocalTenantBinaryStorageAdapter.detectAllowedImageMime(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}))
                .isEqualTo("image/jpeg");
        assertThat(LocalTenantBinaryStorageAdapter.detectAllowedImageMime(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}))
                .isEqualTo("image/png");
        assertThat(LocalTenantBinaryStorageAdapter.detectAllowedImageMime(webp)).isEqualTo("image/webp");
        assertThat(LocalTenantBinaryStorageAdapter.detectAllowedImageMime(new byte[]{1, 2, 3})).isNull();

        BinaryStoragePort.StoredBinary storedPng = adapter.store(EMP, FIL, "assinaturas", "sig.png", "image/png", png);
        BinaryStoragePort.StoredBinary storedJpeg = adapter.store(EMP, FIL, "fotos", "foto.jpg", "application/octet-stream", jpeg);
        BinaryStoragePort.StoredBinary storedWebp = adapter.store(EMP, FIL, null, null, "image/webp", webp);
        assertThat(adapter.exists(EMP, FIL, storedPng.storageKey())).isTrue();
        assertThat(adapter.load(EMP, FIL, storedJpeg.storageKey())).isEqualTo(jpeg);
        assertThat(adapter.delete(EMP, FIL, storedWebp.storageKey())).isTrue();

        assertThatThrownBy(() -> adapter.store(EMP, FIL, "a", "a.png", "image/png", new byte[0]))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.store(EMP, FIL, "a", "a.png", "image/png", new byte[(int) BinaryStoragePort.MAX_FILE_SIZE_BYTES + 1]))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.store(EMP, FIL, "a", "a.txt", "text/plain", new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12}))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.store(EMP, FIL, "a", "a.png", "application/pdf", png))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.store(EMP, FIL, "a", "a.png", "image/jpeg", png))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.resolveSafePath(EMP, FIL, "empresa-1/filial-2/../secret.png"))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.resolveSafePath(EMP, FIL, "empresa-9/filial-2/a.png"))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> adapter.load(EMP, FIL, "empresa-1/filial-2/inexistente.png"))
                .isInstanceOf(ResponseStatusException.class);
    }
}
