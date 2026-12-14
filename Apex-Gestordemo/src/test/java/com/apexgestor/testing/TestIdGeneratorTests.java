package com.apexgestor.testing;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TestIdGeneratorTests {

    private static final Pattern UPPER_ALPHANUM = Pattern.compile("^[A-Z0-9-]+$");
    private static final Pattern DIGITS_ONLY = Pattern.compile("^\\d+$");

    @Test
    void shortCodeRespeitaTamanhoMaximoEFormatoIndependenteDePlataforma() {
        for (int i = 0; i < 200; i++) {
            String unitCode = TestIdGenerator.shortCode("U", 10);
            assertThat(unitCode)
                    .startsWith("U")
                    .hasSize(10)
                    .matches(UPPER_ALPHANUM);

            String terminalCode = TestIdGenerator.shortCode("T-", 10);
            assertThat(terminalCode)
                    .startsWith("T-")
                    .hasSize(10)
                    .matches(UPPER_ALPHANUM);
        }

        assertThatThrownBy(() -> TestIdGenerator.shortCode("UNIT123456", 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ean13ECpf11GeramDigitosExatosSemprePositivos() {
        for (int i = 0; i < 200; i++) {
            String ean = TestIdGenerator.ean13();
            assertThat(ean)
                    .startsWith("789")
                    .hasSize(13)
                    .matches(DIGITS_ONLY);

            String cpf = TestIdGenerator.cpf11();
            assertThat(cpf)
                    .hasSize(11)
                    .matches(DIGITS_ONLY);

            String num = TestIdGenerator.numericSuffix(5);
            assertThat(num)
                    .hasSize(5)
                    .matches(DIGITS_ONLY);
        }
    }

    @Test
    void geracaoConcorrenteEm16ThreadsNaoProduzColisoes() throws Exception {
        int threads = 16;
        int perThread = 250;
        int total = threads * perThread;

        Set<String> shortCodes = ConcurrentHashMap.newKeySet();
        Set<String> tags = ConcurrentHashMap.newKeySet();
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int t = 0; t < threads; t++) {
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        for (int i = 0; i < perThread; i++) {
                            shortCodes.add(TestIdGenerator.shortCode("U", 10));
                            tags.add(TestIdGenerator.uniqueTag("DOC"));
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(done.await(15, TimeUnit.SECONDS)).isTrue();
        } finally {
            pool.shutdownNow();
        }

        assertThat(shortCodes).hasSize(total);
        assertThat(tags).hasSize(total);
    }
}
