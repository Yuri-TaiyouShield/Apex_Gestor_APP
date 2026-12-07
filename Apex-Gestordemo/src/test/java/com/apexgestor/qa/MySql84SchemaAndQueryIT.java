package com.apexgestor.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

/**
 * Integracao real contra MySQL 8.4 (Testcontainers ou instancia local via APEX_MYSQL_IT_JDBC_URL).
 * Valida Flyway V2..V30 (29 scripts), artefatos criticos V28/V29/V30 (pdv_sync_operacao,
 * forecast_versao DECIMAL(19,2), refresh_token.version, idx_consentimento_privacidade_revogacao,
 * estoque_movimentacao ARC-07 transferencia/estorno),
 * Hibernate validate, integridade referencial (FK), constraints UNIQUE de idempotencia
 * e uso efetivo de indices via EXPLAIN em produtos, venda, estoque_movimentacao,
 * pdv_sync_operacao e consentimento_privacidade.
 */
@Tag("mysql-integration")
@ActiveProfiles("local")
@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false",
                "spring.jpa.hibernate.ddl-auto=validate",
                "apex.jwt.secret=mysql-integration-test-secret-32-chars",
                "apex.jwt.issuer=apex-gestor-test",
                "apex.jwt.audience=apex-api-test"
        })
class MySql84SchemaAndQueryIT {

    private static final Logger log = LoggerFactory.getLogger(MySql84SchemaAndQueryIT.class);

    private static final String JDBC_URL;
    private static final String JDBC_USER;
    private static final String JDBC_PASS;
    private static final MySQLContainer<?> MYSQL_CONTAINER;

    static {
        String externalUrl = resolvePropOrEnv("apex.mysql.it.jdbcUrl", "APEX_MYSQL_IT_JDBC_URL");
        if (externalUrl != null && !externalUrl.isBlank()) {
            JDBC_URL = externalUrl.trim();
            JDBC_USER = resolvePropOrEnv("apex.mysql.it.username", "APEX_MYSQL_IT_USERNAME");
            JDBC_PASS = resolvePropOrEnv("apex.mysql.it.password", "APEX_MYSQL_IT_PASSWORD");
            MYSQL_CONTAINER = null;
        } else {
            if (!DockerClientFactory.instance().isDockerAvailable()) {
                throw new IllegalStateException(
                        "Docker daemon indisponivel e APEX_MYSQL_IT_JDBC_URL nao definido para @Tag(\"mysql-integration\").");
            }
            MYSQL_CONTAINER = new MySQLContainer<>("mysql:8.4.0")
                    .withDatabaseName("apex_qa_it")
                    .withUsername("apex")
                    .withPassword("apex_test_only");
            MYSQL_CONTAINER.start();
            JDBC_URL = MYSQL_CONTAINER.getJdbcUrl();
            JDBC_USER = MYSQL_CONTAINER.getUsername();
            JDBC_PASS = MYSQL_CONTAINER.getPassword();
        }
    }

    private static String resolvePropOrEnv(String sysProp, String envVar) {
        String prop = System.getProperty(sysProp);
        if (prop != null && !prop.isBlank()) {
            return prop;
        }
        return System.getenv(envVar);
    }

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> JDBC_URL);
        registry.add("spring.datasource.username", () -> JDBC_USER);
        registry.add("spring.datasource.password", () -> JDBC_PASS);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.MySQLDialect");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration-mysql");
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void mysql84ValidatesFlywayV2ToV30ForeignKeysUniqueIdempotencyAndExplainIndexes() {
        // 1. Flyway V2..V30 applied cleanly (29 migration scripts, zero failures)
        Integer appliedCount = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE success = 1
                  AND version IN ('2','3','4','5','6','7','8','9','10','11','12','13','14','15','16','17','18','19','20','21','22','23','24','25','26','27','28','29','30')
                """,
                Integer.class);
        assertThat(appliedCount).isEqualTo(29);
        Integer failedCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0",
                Integer.class);
        assertThat(failedCount).isZero();

        // 1b. V28 & V29 schema artifacts on real MySQL 8.4
        List<String> forecastDecimalCols = List.of(
                "receita_bruta_projetada",
                "deducoes_projetadas",
                "receita_liquida_projetada",
                "cmv_projetado",
                "despesas_projetadas",
                "resultado_operacional_projetado",
                "lucro_liquido_projetado",
                "geracao_caixa_acumulada",
                "saldo_caixa_final_projetado",
                "ncg_final_projetada");
        for (String tbl : List.of("forecast_versao", "forecast_versao_aud")) {
            List<Map<String, Object>> cols = jdbc.queryForList(
                    """
                    SELECT LOWER(column_name) AS col, DATA_TYPE AS dt, NUMERIC_PRECISION AS prec, NUMERIC_SCALE AS scl
                    FROM information_schema.COLUMNS
                    WHERE table_schema = DATABASE()
                      AND LOWER(table_name) = ?
                      AND LOWER(column_name) IN (
                        'receita_bruta_projetada','deducoes_projetadas','receita_liquida_projetada',
                        'cmv_projetado','despesas_projetadas','resultado_operacional_projetado',
                        'lucro_liquido_projetado','geracao_caixa_acumulada','saldo_caixa_final_projetado',
                        'ncg_final_projetada')
                    """,
                    tbl);
            assertThat(cols).as("10 DECIMAL(19,2) columns on %s", tbl).hasSize(forecastDecimalCols.size());
            for (Map<String, Object> row : cols) {
                assertThat(String.valueOf(row.get("dt")).toLowerCase()).isEqualTo("decimal");
                assertThat(((Number) row.get("prec")).intValue()).isEqualTo(19);
                assertThat(((Number) row.get("scl")).intValue()).isEqualTo(2);
            }
        }

        Map<String, Object> refreshVersionCol = jdbc.queryForMap(
                """
                SELECT DATA_TYPE AS dt, IS_NULLABLE AS nullable
                FROM information_schema.COLUMNS
                WHERE table_schema = DATABASE()
                  AND LOWER(table_name) = 'refresh_token'
                  AND LOWER(column_name) = 'version'
                """);
        assertThat(String.valueOf(refreshVersionCol.get("dt")).toLowerCase()).isEqualTo("bigint");
        assertThat(String.valueOf(refreshVersionCol.get("nullable"))).isEqualTo("NO");

        Integer lgpdIdxCols = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE table_schema = DATABASE()
                  AND LOWER(table_name) = 'consentimento_privacidade'
                  AND index_name = 'idx_consentimento_privacidade_revogacao'
                """,
                Integer.class);
        assertThat(lgpdIdxCols).isEqualTo(2);

        Integer pdvSyncTables = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.TABLES
                WHERE table_schema = DATABASE()
                  AND LOWER(table_name) IN ('pdv_sync_operacao', 'pdv_sync_audit')
                """,
                Integer.class);
        assertThat(pdvSyncTables).isEqualTo(2);

        // 1c. V30 ARC-07 estoque_movimentacao columns & indexes on real MySQL 8.4
        Integer v30EstoqueCols = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.COLUMNS
                WHERE table_schema = DATABASE()
                  AND LOWER(table_name) = 'estoque_movimentacao'
                  AND LOWER(column_name) IN (
                    'filial_destino_id', 'produto_destino_id', 'movimentacao_relacionada_id',
                    'estornada', 'estornada_em', 'estornada_por_usuario_id')
                """,
                Integer.class);
        assertThat(v30EstoqueCols).isEqualTo(6);

        Integer v30EstoqueIndexes = jdbc.queryForObject(
                """
                SELECT COUNT(DISTINCT index_name) FROM information_schema.STATISTICS
                WHERE table_schema = DATABASE()
                  AND LOWER(table_name) = 'estoque_movimentacao'
                  AND index_name IN ('idx_estoque_mov_relacionada', 'idx_estoque_mov_filial_destino')
                """,
                Integer.class);
        assertThat(v30EstoqueIndexes).isEqualTo(2);

        // 2. Foreign Key constraint rejection proof (orphan insert must fail with DataIntegrityViolationException)
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO produtos (descricao, custo, codigo_barras, codigo_interno, quantidade_estoque,
                    quantidade_reservada, estoque_minimo, valor_venda, status, categoria_id, empresa_id, filial_id, version)
                VALUES ('ORPHAN PROD', 1.0000, '7890000888777', 'ORPHAN-CAT', 1.0000,
                    0.0000, 0.0000, 2.00, 1, 99999999, 1, 1, 0)
                """))
                .isInstanceOf(DataIntegrityViolationException.class);

        Long existingProductId = jdbc.queryForObject("SELECT id_produto FROM produtos LIMIT 1", Long.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO estoque_movimentacao (produto_id, empresa_id, filial_id, tipo, quantidade,
                    saldo_anterior, saldo_posterior, fator_conversao, criado_em)
                VALUES (?, 1, 1, 'ENTRADA', 1.0000, 0.0000, 1.0000, 1.000000, NOW())
                """, 99999999L))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(existingProductId).isPositive();

        // 3. UNIQUE idempotency constraint proof on venda (uk_venda_tenant_idemp)
        Long clientId = jdbc.queryForObject("SELECT id_cliente FROM cliente WHERE empresa_id=1 AND filial_id=1 LIMIT 1", Long.class);
        Long userId = jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE empresa_id=1 AND filial_id=1 LIMIT 1", Long.class);
        String uniqueKey = "mysql-it-uk-" + System.nanoTime();
        jdbc.update("""
                INSERT INTO venda (cliente_id, usuario_id, empresa_id, filial_id, data_venda, valor_total, desconto,
                    status, status_operacional, estoque_movimentado, idempotency_key, idempotency_payload_hash, version)
                VALUES (?, ?, 1, 1, NOW(), 10.00, 0.00, 1, 'AGUARDANDO_CAIXA', 0, ?, 'hash1', 0)
                """, clientId, userId, uniqueKey);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO venda (cliente_id, usuario_id, empresa_id, filial_id, data_venda, valor_total, desconto,
                    status, status_operacional, estoque_movimentado, idempotency_key, idempotency_payload_hash, version)
                VALUES (?, ?, 1, 1, NOW(), 10.00, 0.00, 1, 'AGUARDANDO_CAIXA', 0, ?, 'hash1', 0)
                """, clientId, userId, uniqueKey))
                .isInstanceOf(DataIntegrityViolationException.class);

        String pdvSyncKey = "pdv-sync-uk-" + System.nanoTime();
        jdbc.update("""
                INSERT INTO pdv_sync_operacao (empresa_id, filial_id, terminal_codigo, operador_login, idempotency_key,
                    payload_hash, operation_type, fiscal_mode, offline_created_at, status, payload_json, criado_em, atualizado_em, version)
                VALUES (1, 1, 'PDV-01', 'v5_caixa', ?, 'hash-sync-1', 'VENDA_OFFLINE', 'OFFLINE_CAPABLE',
                    NOW(), 'CONCLUIDA', '{}', NOW(), NOW(), 0)
                """, pdvSyncKey);

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO pdv_sync_operacao (empresa_id, filial_id, terminal_codigo, operador_login, idempotency_key,
                    payload_hash, operation_type, fiscal_mode, offline_created_at, status, payload_json, criado_em, atualizado_em, version)
                VALUES (1, 1, 'PDV-01', 'v5_caixa', ?, 'hash-sync-1', 'VENDA_OFFLINE', 'OFFLINE_CAPABLE',
                    NOW(), 'CONCLUIDA', '{}', NOW(), NOW(), 0)
                """, pdvSyncKey))
                .isInstanceOf(DataIntegrityViolationException.class);

        // 4. EXPLAIN index usage verification on produtos, venda, estoque_movimentacao, pdv_sync_operacao, consentimento_privacidade
        // Seed extra rows so MySQL optimizer chooses index over tiny-table full scan when appropriate
        Long catId = jdbc.queryForObject("SELECT categoria_id FROM produtos LIMIT 1", Long.class);
        for (int i = 0; i < 40; i++) {
            jdbc.update("""
                    INSERT INTO produtos (descricao, custo, codigo_barras, codigo_interno, quantidade_estoque,
                        quantidade_reservada, estoque_minimo, valor_venda, status, categoria_id, empresa_id, filial_id, version)
                    VALUES (?, 5.0000, ?, ?, 10.0000, 0.0000, 1.0000, 12.00, 1, ?, 2, 2, 0)
                    """, "Prod Explain " + i, "78988000" + String.format("%05d", i), "EXP-" + i, catId);
        }
        for (int i = 0; i < 40; i++) {
            jdbc.update("""
                    INSERT INTO estoque_movimentacao (produto_id, empresa_id, filial_id, tipo, quantidade,
                        saldo_anterior, saldo_posterior, fator_conversao, criado_em)
                    VALUES (?, 2, 2, 'ENTRADA', 1.0000, 0.0000, 1.0000, 1.000000, NOW())
                    """, existingProductId);
        }
        jdbc.update("""
                INSERT INTO estoque_movimentacao (produto_id, empresa_id, filial_id, tipo, quantidade,
                    saldo_anterior, saldo_posterior, fator_conversao, criado_em)
                VALUES (?, 1, 1, 'ENTRADA', 1.0000, 0.0000, 1.0000, 1.000000, NOW())
                """, existingProductId);
        for (int i = 0; i < 30; i++) {
            jdbc.update("""
                    INSERT INTO consentimento_privacidade (titular_id, tipo_titular, finalidade, versao_termo,
                        origem, status, aceito_em, revogado_em, empresa_id, filial_id)
                    VALUES (?, 'USUARIO', 'ACESSO_SISTEMA', '1.0', 'LOGIN', 'ATIVO', NOW(), NULL, 2, 2)
                    """, "titular-exp-" + i);
        }
        for (int i = 0; i < 20; i++) {
            jdbc.update("""
                    INSERT INTO consentimento_privacidade (titular_id, tipo_titular, finalidade, versao_termo,
                        origem, status, aceito_em, revogado_em, empresa_id, filial_id)
                    VALUES (?, 'USUARIO', 'ACESSO_SISTEMA', '1.0', 'LOGIN', 'REVOGADO',
                        '2026-01-01 00:00:00', '2026-06-01 00:00:00', 2, 2)
                    """, "titular-rev-recent-" + i);
        }
        jdbc.update("""
                INSERT INTO consentimento_privacidade (titular_id, tipo_titular, finalidade, versao_termo,
                    origem, status, aceito_em, revogado_em, empresa_id, filial_id)
                VALUES ('titular-rev-1', 'USUARIO', 'ACESSO_SISTEMA', '1.0', 'LOGIN', 'REVOGADO',
                    '2023-01-01 00:00:00', '2023-06-01 00:00:00', 1, 1)
                """);
        jdbc.execute("ANALYZE TABLE produtos, venda, estoque_movimentacao, pdv_sync_operacao, consentimento_privacidade");

        List<Map<String, Object>> explainProdutos = jdbc.queryForList(
                "EXPLAIN SELECT id_produto, descricao FROM produtos WHERE empresa_id = 1 AND filial_id = 1 AND status = 1");
        log.info("EXPLAIN_PRODUTOS={}", explainProdutos);
        assertThat(explainProdutos).isNotEmpty();
        assertThat(String.valueOf(explainProdutos.get(0).get("key")))
                .as("produtos query must use tenant/status index: %s", explainProdutos.get(0))
                .isIn("idx_produtos_tenant_status", "uk_produtos_tenant_codigo_barras", "uk_produtos_tenant_codigo_interno");

        List<Map<String, Object>> explainVenda = jdbc.queryForList(
                "EXPLAIN SELECT id_venda FROM venda WHERE empresa_id = 1 AND filial_id = 1 AND idempotency_key = ?",
                uniqueKey);
        log.info("EXPLAIN_VENDA={}", explainVenda);
        assertThat(explainVenda).isNotEmpty();
        assertThat(String.valueOf(explainVenda.get(0).get("key")))
                .as("venda idempotency query must use index: %s", explainVenda.get(0))
                .isIn("uk_venda_tenant_idemp", "idx_venda_idempotency");

        List<Map<String, Object>> explainEstoque = jdbc.queryForList(
                "EXPLAIN SELECT id_movimentacao FROM estoque_movimentacao WHERE empresa_id = 1 AND filial_id = 1 AND criado_em >= '2020-01-01 00:00:00' ORDER BY criado_em DESC");
        log.info("EXPLAIN_ESTOQUE_MOV={}", explainEstoque);
        assertThat(explainEstoque).isNotEmpty();
        assertThat(String.valueOf(explainEstoque.get(0).get("possible_keys")))
                .contains("idx_estoque_movimentacao_tenant_data");
        assertThat(String.valueOf(explainEstoque.get(0).get("key")))
                .as("estoque_movimentacao query must use tenant/date index: %s", explainEstoque.get(0))
                .isEqualTo("idx_estoque_movimentacao_tenant_data");

        List<Map<String, Object>> explainPdvSync = jdbc.queryForList(
                "EXPLAIN SELECT id_pdv_sync_operacao FROM pdv_sync_operacao WHERE empresa_id = 1 AND idempotency_key = ?",
                pdvSyncKey);
        log.info("EXPLAIN_PDV_SYNC={}", explainPdvSync);
        assertThat(explainPdvSync).isNotEmpty();
        assertThat(String.valueOf(explainPdvSync.get(0).get("key")))
                .as("pdv_sync_operacao idempotency query must use uk_pdv_sync_empresa_idem: %s", explainPdvSync.get(0))
                .isEqualTo("uk_pdv_sync_empresa_idem");

        List<Map<String, Object>> explainLgpdRetention = jdbc.queryForList(
                "EXPLAIN SELECT id_consentimento FROM consentimento_privacidade WHERE status = 'REVOGADO' AND revogado_em <= '2024-01-01 00:00:00'");
        log.info("EXPLAIN_LGPD_RETENTION={}", explainLgpdRetention);
        assertThat(explainLgpdRetention).isNotEmpty();
        assertThat(String.valueOf(explainLgpdRetention.get(0).get("possible_keys")))
                .contains("idx_consentimento_privacidade_revogacao");
        assertThat(String.valueOf(explainLgpdRetention.get(0).get("key")))
                .as("consentimento_privacidade retention query must use idx_consentimento_privacidade_revogacao: %s",
                        explainLgpdRetention.get(0))
                .isEqualTo("idx_consentimento_privacidade_revogacao");
    }
}
