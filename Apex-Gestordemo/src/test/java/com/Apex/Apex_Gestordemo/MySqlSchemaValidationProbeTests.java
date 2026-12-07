package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.net.Socket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@Tag("mysql-schema-probe")
@SpringBootTest(properties = {
        "spring.datasource.url=${DB_URL:jdbc:mysql://127.0.0.1:3306/apex_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC}",
        "spring.datasource.username=${DB_USERNAME:root}",
        "spring.datasource.password=${DB_PASSWORD:apex_dev_2026}",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration-mysql",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect",
        "apex.jwt.secret=mysql-schema-probe-secret-with-32-chars",
        "apex.security.require-auth=true"
})
class MySqlSchemaValidationProbeTests {

    @BeforeAll
    static void requireLocalMySql() {
        try (var socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", 3306), 1000);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "MySQL local em 127.0.0.1:3306 indisponivel para @Tag(\"mysql-schema-probe\"). Fail-fast ativo.", e);
        }
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void mysqlAplicaFlywayEValidaContratoJpa() {
        Integer migrations = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE success = 1
                  AND version IN ('2', '3', '4', '5', '6', '7', '8', '9', '10', '11', '12', '13', '14', '15', '16', '17', '18', '19', '20', '21', '22', '23', '24', '25', '26', '27', '28', '29', '30')
                """, Integer.class);
        Integer v23V25Tables = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                  AND table_name IN ('unidade_medida', 'produto_unidade_conversao', 'usuario_aud', 'caixa_sessao_aud')
                """, Integer.class);
        Integer auditRevision = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                  AND table_name = 'audit_revision'
                """, Integer.class);
        Integer forecastTables = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                  AND table_name IN (
                    'forecast_planejamento', 'forecast_versao', 'forecast_premissa',
                    'forecast_linha_dre_mensal', 'forecast_fluxo_ncg_mensal'
                  )
                """, Integer.class);
        Integer politicaSodCol = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = DATABASE()
                  AND table_name = 'politica_segregacao_aprovacao'
                  AND column_name = 'exigir_aprovador_diferente'
                """, Integer.class);
        Integer v21V22Tables = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                  AND table_name IN ('caixa_operacao_filial', 'caixa_terminal', 'usuario_filial', 'produto_fornecedor')
                """, Integer.class);

        Integer v30EstoqueCols = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = DATABASE()
                  AND LOWER(table_name) = 'estoque_movimentacao'
                  AND LOWER(column_name) IN ('filial_destino_id', 'produto_destino_id', 'movimentacao_relacionada_id', 'estornada', 'estornada_em', 'estornada_por_usuario_id')
                """, Integer.class);

        assertThat(migrations).isEqualTo(29);
        assertThat(v30EstoqueCols).isEqualTo(6);
        assertThat(v23V25Tables).isEqualTo(4);
        assertThat(auditRevision).isEqualTo(1);
        assertThat(forecastTables).isEqualTo(5);
        assertThat(politicaSodCol).isEqualTo(1);
        assertThat(v21V22Tables).isEqualTo(4);
    }
}
