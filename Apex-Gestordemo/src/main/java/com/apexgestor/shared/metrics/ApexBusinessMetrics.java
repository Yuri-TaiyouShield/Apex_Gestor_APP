package com.apexgestor.shared.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Contadores de negocio e confiabilidade operacional expostos via Micrometer/Prometheus.
 */
@Component
public class ApexBusinessMetrics {

    public static final String METRIC_PDV_SYNC_FAILURES = "apex_pdv_sync_failures_total";
    public static final String METRIC_FISCAL_FAILURES = "apex_fiscal_failures_total";
    public static final String METRIC_ORCAMENTO_CONVERTIDO = "apex_orcamento_convertido_total";
    public static final String METRIC_DB_DEADLOCKS = "apex_db_deadlocks_total";

    private final Counter pdvSyncFailures;
    private final Counter fiscalFailures;
    private final Counter orcamentoConvertido;
    private final Counter dbDeadlocks;

    @Autowired
    public ApexBusinessMetrics(ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this(meterRegistryProvider != null ? meterRegistryProvider.getIfAvailable() : null);
    }

    public ApexBusinessMetrics(MeterRegistry meterRegistry) {
        MeterRegistry registry = meterRegistry != null ? meterRegistry : new SimpleMeterRegistry();
        this.pdvSyncFailures = Counter.builder(METRIC_PDV_SYNC_FAILURES)
                .description("Total de falhas persistentes ou conflitos na sincronizacao offline do PDV")
                .register(registry);
        this.fiscalFailures = Counter.builder(METRIC_FISCAL_FAILURES)
                .description("Total de falhas em emissao, contingencia ou comunicacao fiscal SEFAZ")
                .register(registry);
        this.orcamentoConvertido = Counter.builder(METRIC_ORCAMENTO_CONVERTIDO)
                .description("Total de orcamentos comerciais convertidos em venda")
                .register(registry);
        this.dbDeadlocks = Counter.builder(METRIC_DB_DEADLOCKS)
                .description("Total de deadlocks ou falhas transitorias de lock no banco de dados")
                .register(registry);
    }

    public void incrementPdvSyncFailure() {
        pdvSyncFailures.increment();
    }

    public void incrementFiscalFailure() {
        fiscalFailures.increment();
    }

    public void incrementOrcamentoConvertido() {
        orcamentoConvertido.increment();
    }

    public void incrementDbDeadlock() {
        dbDeadlocks.increment();
    }
}
