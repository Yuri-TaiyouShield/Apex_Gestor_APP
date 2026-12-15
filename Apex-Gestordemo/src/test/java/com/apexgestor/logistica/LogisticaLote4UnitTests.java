package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import Model.Notificacao;
import Repository.NotificacaoRepository;
import com.apexgestor.logistica.integracao.LogisticaNotificacaoOutbox;
import com.apexgestor.logistica.integracao.LogisticaNotificacaoOutboxRepository;
import com.apexgestor.logistica.integracao.LogisticsNotificationOutboxService;
import com.apexgestor.logistica.integracao.NotificacaoLogisticaCanal;
import com.apexgestor.logistica.integracao.NotificacaoLogisticaEventoTipo;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.EnfileirarNotificacaoCommand;
import com.apexgestor.logistica.integracao.NotificacaoOutboxStatus;
import com.apexgestor.logistica.ports.BinaryStoragePort;
import com.apexgestor.logistica.ports.LocalTenantBinaryStorageAdapter;
import com.apexgestor.logistica.ports.ManualSequenceStrategy;
import com.apexgestor.logistica.ports.RouteOptimizationPort.SequencedStop;
import com.apexgestor.logistica.ports.RouteOptimizationPort.StopCandidate;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.server.ResponseStatusException;

class LogisticaLote4UnitTests {

    private static final byte[] VALID_PNG = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    private static final byte[] VALID_JPEG = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    private static final byte[] VALID_WEBP = new byte[] {
            'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00,
            'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
    };

    @TempDir
    Path tempDir;

    @Test
    void binaryStorage_armazenaValidaSha256LeEExpurgaComIsolamentoDeTenant() {
        LocalTenantBinaryStorageAdapter adapter = new LocalTenantBinaryStorageAdapter(tempDir.toString());

        BinaryStoragePort.StoredBinary storedPng = adapter.store(
                10L, 20L, "ASSINATURA_POD", "assinatura.png", "image/png", VALID_PNG);
        assertThat(storedPng.mimeType()).isEqualTo("image/png");
        assertThat(storedPng.tamanhoBytes()).isEqualTo(VALID_PNG.length);
        assertThat(storedPng.sha256()).hasSize(64);
        assertThat(storedPng.storageKey()).startsWith("empresa-10/filial-20/assinatura_pod/");
        assertThat(adapter.exists(10L, 20L, storedPng.storageKey())).isTrue();
        assertThat(adapter.load(10L, 20L, storedPng.storageKey())).isEqualTo(VALID_PNG);

        BinaryStoragePort.StoredBinary storedJpeg = adapter.store(
                10L, 20L, "FOTO_POD", "foto.jpg", "image/jpeg", VALID_JPEG);
        assertThat(storedJpeg.mimeType()).isEqualTo("image/jpeg");

        BinaryStoragePort.StoredBinary storedWebp = adapter.store(
                10L, 20L, "FOTO_POD", "foto.webp", "image/webp", VALID_WEBP);
        assertThat(storedWebp.mimeType()).isEqualTo("image/webp");

        // Bloqueia acesso cross-tenant no proprio storage adapter
        assertThatThrownBy(() -> adapter.load(99L, 20L, storedPng.storageKey()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.FORBIDDEN));

        // Expurgo LGPD remove fisicamente o arquivo
        assertThat(adapter.delete(10L, 20L, storedPng.storageKey())).isTrue();
        assertThat(adapter.exists(10L, 20L, storedPng.storageKey())).isFalse();
    }

    @Test
    void binaryStorage_rejeitaMagicBytesFalsosMimeInvalidoTamanhoExcessivoEPathTraversal() {
        LocalTenantBinaryStorageAdapter adapter = new LocalTenantBinaryStorageAdapter(tempDir.toString());

        // Script HTML/JS disfarcado de PNG -> 422
        byte[] fakePng = "<script>alert('xss')</script>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> adapter.store(1L, 1L, "FOTO_POD", "evil.png", "image/png", fakePng))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

        // MIME declarado diverge dos magic bytes reais (PNG declarado como JPEG) -> 422
        assertThatThrownBy(() -> adapter.store(1L, 1L, "FOTO_POD", "swap.jpg", "image/jpeg", VALID_PNG))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

        // MIME fora da allowlist -> 422
        assertThatThrownBy(() -> adapter.store(1L, 1L, "FOTO_POD", "doc.pdf", "application/pdf", VALID_PNG))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

        // Arquivo maior que 5MB -> 413
        byte[] oversized = new byte[(int) BinaryStoragePort.MAX_FILE_SIZE_BYTES + 1];
        System.arraycopy(VALID_PNG, 0, oversized, 0, VALID_PNG.length);
        assertThatThrownBy(() -> adapter.store(1L, 1L, "FOTO_POD", "grande.png", "image/png", oversized))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));

        // Path traversal no nome original -> 400
        assertThatThrownBy(() -> adapter.store(1L, 1L, "FOTO_POD", "../../etc/passwd.png", "image/png", VALID_PNG))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));

        // Path traversal na storageKey ao carregar -> 400
        assertThatThrownBy(() -> adapter.load(1L, 1L, "empresa-1/filial-1/../../secret.png"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void manualSequenceStrategy_preservaFifoECalculaLifoInverso() {
        ManualSequenceStrategy strategy = new ManualSequenceStrategy();
        assertThat(strategy.getStrategyCode()).isEqualTo("MANUAL_FIFO_LIFO");

        List<StopCandidate> candidates = List.of(
                new StopCandidate(300L, 3, 100, "70000-003", BigDecimal.ZERO, BigDecimal.ZERO),
                new StopCandidate(100L, 1, 100, "70000-001", BigDecimal.ZERO, BigDecimal.ZERO),
                new StopCandidate(200L, 2, 100, "70000-002", BigDecimal.ZERO, BigDecimal.ZERO));

        List<SequencedStop> sequenced = strategy.sequenciarParadas(1L, 1L, candidates);
        assertThat(sequenced).containsExactly(
                new SequencedStop(100L, 1, 3),
                new SequencedStop(200L, 2, 2),
                new SequencedStop(300L, 3, 1));
    }

    @Test
    @SuppressWarnings("unchecked")
    void outboxService_enviaInAppEIgnoraEmailEWhatsappSemIntegracaoSemErro() {
        LogisticaNotificacaoOutboxRepository outboxRepo = mock(LogisticaNotificacaoOutboxRepository.class);
        NotificacaoRepository notifRepo = mock(NotificacaoRepository.class);
        ObjectProvider<JavaMailSender> mailProvider = mock(ObjectProvider.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

        AtomicLong idGen = new AtomicLong(1);
        when(outboxRepo.findByIdempotencyKeyAndEmpresaId(any(), any())).thenReturn(Optional.empty());
        when(outboxRepo.save(any())).thenAnswer(inv -> {
            LogisticaNotificacaoOutbox row = inv.getArgument(0);
            if (row.getIdLogisticaNotificacaoOutbox() == null) {
                row.setIdLogisticaNotificacaoOutbox(idGen.getAndIncrement());
            }
            return row;
        });
        when(mailProvider.getIfAvailable()).thenReturn(null);

        LogisticsNotificationOutboxService service = new LogisticsNotificationOutboxService(
                outboxRepo, notifRepo, mailProvider, null, publisher);

        List<LogisticaNotificacaoOutbox> created = service.enfileirar(new EnfileirarNotificacaoCommand(
                1L, 2L, NotificacaoLogisticaEventoTipo.ENTREGA_CONCLUIDA,
                "COMPROVANTE_ENTREGA", 55L,
                "cliente@exemplo.com", "61999990000",
                "Entrega concluida", "Sua entrega foi concluida com sucesso.",
                Map.of("ordemEntregaId", 10L), "POD-55-ENTREGA_CONCLUIDA"));

        assertThat(created).hasSize(3);

        // Simula despacho pos-commit para os 3 canais
        for (LogisticaNotificacaoOutbox row : created) {
            when(outboxRepo.findById(row.getIdLogisticaNotificacaoOutbox())).thenReturn(Optional.of(row));
            service.processarRegistro(row.getIdLogisticaNotificacaoOutbox());
        }

        LogisticaNotificacaoOutbox inApp = created.stream()
                .filter(r -> r.getCanal() == NotificacaoLogisticaCanal.IN_APP).findFirst().orElseThrow();
        LogisticaNotificacaoOutbox email = created.stream()
                .filter(r -> r.getCanal() == NotificacaoLogisticaCanal.EMAIL).findFirst().orElseThrow();
        LogisticaNotificacaoOutbox whatsapp = created.stream()
                .filter(r -> r.getCanal() == NotificacaoLogisticaCanal.WHATSAPP).findFirst().orElseThrow();

        assertThat(inApp.getStatus()).isEqualTo(NotificacaoOutboxStatus.ENVIADA);
        assertThat(inApp.getEnviadaEm()).isNotNull();
        assertThat(email.getStatus()).isEqualTo(NotificacaoOutboxStatus.IGNORADA_SEM_INTEGRACAO);
        assertThat(whatsapp.getStatus()).isEqualTo(NotificacaoOutboxStatus.IGNORADA_SEM_INTEGRACAO);
        verify(notifRepo).save(any(Notificacao.class));
        verify(mailProvider, never()).getObject();
    }
}
