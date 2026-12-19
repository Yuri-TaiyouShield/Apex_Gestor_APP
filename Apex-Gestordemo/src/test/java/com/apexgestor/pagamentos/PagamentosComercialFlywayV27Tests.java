package com.apexgestor.pagamentos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(
        classes = com.Apex.Apex_Gestordemo.ApexGestordemoApplication.class,
        properties = {
        "spring.datasource.url=jdbc:h2:mem:apex_v27_flyway_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "apex.jwt.secret=flyway-v27-test-secret-with-32-chars",
        "apex.security.require-auth=true"
})
class PagamentosComercialFlywayV27Tests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void migrationV27AplicaLimpaEPassaHibernateValidate() {
        Integer v27Applied = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE version = '27' AND success = TRUE
                """, Integer.class);
        assertThat(v27Applied).isEqualTo(1);

        List<String> tabelasEsperadas = List.of(
                "pix_cobranca",
                "pix_devolucao",
                "tef_transacao",
                "cnab_arquivo_lote",
                "boleto_titulo",
                "crediario_limite_cliente",
                "crediario_bloqueio_auditoria",
                "crediario_contrato",
                "crediario_parcela",
                "comissao_regra",
                "comissao_apuracao",
                "orcamento_comercial",
                "orcamento_comercial_item",
                "entrega_pedido",
                "entrega_pedido_item",
                "entrega_ocorrencia");

        for (String tabela : tabelasEsperadas) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = ?",
                    Integer.class,
                    tabela);
            assertThat(count).as("Tabela V27 %s", tabela).isEqualTo(1);
        }
    }
}
