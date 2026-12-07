package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:apex_flyway_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "apex.jwt.secret=flyway-runtime-test-secret-with-32-chars",
        "apex.security.require-auth=true"
})
class FlywayRuntimeTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayExecutaMigrationVersionadaNoRuntime() {
        Integer historico = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_NAME = 'flyway_schema_history'
                """, Integer.class);
        Integer migrations = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE success = TRUE
                  AND version IN ('2', '3', '4', '5', '6', '7', '8', '9', '10', '11', '12', '13', '14', '15', '16', '17', '18', '19', '20', '21', '22', '23', '24', '25', '26', '27', '28', '29', '30')
                """, Integer.class);
        Integer caixaSessao = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_NAME = 'caixa_sessao'
                """, Integer.class);
        Integer condicoesPagamento = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_NAME = 'condicoes_pagamento'
                """, Integer.class);
        Integer categoriaEmpresa = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'categoria'
                  AND COLUMN_NAME = 'empresa_id'
                """, Integer.class);
        Integer zombieProduto = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_NAME = 'produto'
                """, Integer.class);
        Integer zombieVendaFormas = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_NAME = 'venda_formaspagamento'
                """, Integer.class);
        Integer produtosCodigoBarras = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'produtos'
                  AND COLUMN_NAME = 'codigo_barras'
                  AND CHARACTER_MAXIMUM_LENGTH = 32
                """, Integer.class);
        Integer produtosBarcodeIndex = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.INDEXES
                WHERE TABLE_NAME = 'produtos'
                  AND INDEX_NAME IN ('idx_produtos_tenant_codigo_barras', 'uk_produtos_tenant_codigo_barras')
                """, Integer.class);
        Integer unidadeMedida = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'unidade_medida'
                """, Integer.class);
        Integer produtoUnidadeConversao = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'produto_unidade_conversao'
                """, Integer.class);
        Integer usuarioAud = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'usuario_aud'
                """, Integer.class);
        Integer vendaStatusOperacional = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'venda' AND COLUMN_NAME = 'status_operacional'
                """, Integer.class);
        Integer contaReceber = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'conta_receber'
                """, Integer.class);
        Integer devolucao = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'venda_devolucao'
                """, Integer.class);
        Integer credito = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'credito_cliente'
                """, Integer.class);
        Integer saldoReceber = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'conta_receber' AND COLUMN_NAME = 'saldo'
                """, Integer.class);
        Integer empresaPlanoLicenca = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'empresa_plano_licenca'
                """, Integer.class);
        Integer politicaSod = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'politica_segregacao_aprovacao'
                """, Integer.class);
        Integer orcamentoEmpresarial = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'orcamento_empresarial'
                """, Integer.class);
        Integer orcamentoItem = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'orcamento_item'
                """, Integer.class);
        Integer forecastPlanejamento = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'forecast_planejamento'
                """, Integer.class);
        Integer forecastVersao = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'forecast_versao'
                """, Integer.class);
        Integer forecastLinha = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'forecast_linha_dre_mensal'
                """, Integer.class);

        Integer politicaSodCol = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'politica_segregacao_aprovacao' AND COLUMN_NAME = 'exigir_aprovador_diferente'
                """, Integer.class);
        Integer v21Operacao = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'caixa_operacao_filial'
                """, Integer.class);
        Integer v22DePara = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'produto_fornecedor'
                """, Integer.class);

        Integer v30EstoqueCols = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'estoque_movimentacao'
                  AND COLUMN_NAME IN ('filial_destino_id', 'produto_destino_id', 'movimentacao_relacionada_id', 'estornada', 'estornada_em', 'estornada_por_usuario_id')
                """, Integer.class);

        assertThat(historico).isEqualTo(1);
        assertThat(migrations).isEqualTo(29);
        assertThat(v30EstoqueCols).isEqualTo(6);
        assertThat(politicaSodCol).isEqualTo(1);
        assertThat(v21Operacao).isEqualTo(1);
        assertThat(v22DePara).isEqualTo(1);
        assertThat(caixaSessao).isEqualTo(1);
        assertThat(condicoesPagamento).isEqualTo(1);
        assertThat(categoriaEmpresa).isEqualTo(1);
        assertThat(zombieProduto).isZero();
        assertThat(zombieVendaFormas).isZero();
        assertThat(produtosCodigoBarras).isEqualTo(1);
        assertThat(produtosBarcodeIndex).isGreaterThanOrEqualTo(1);
        assertThat(unidadeMedida).isEqualTo(1);
        assertThat(produtoUnidadeConversao).isEqualTo(1);
        assertThat(usuarioAud).isEqualTo(1);
        assertThat(vendaStatusOperacional).isEqualTo(1);
        assertThat(contaReceber).isEqualTo(1);
        assertThat(devolucao).isEqualTo(1);
        assertThat(credito).isEqualTo(1);
        assertThat(saldoReceber).isEqualTo(1);
        assertThat(empresaPlanoLicenca).isEqualTo(1);
        assertThat(politicaSod).isEqualTo(1);
        assertThat(orcamentoEmpresarial).isEqualTo(1);
        assertThat(orcamentoItem).isEqualTo(1);
        assertThat(forecastPlanejamento).isEqualTo(1);
        assertThat(forecastVersao).isEqualTo(1);
        assertThat(forecastLinha).isEqualTo(1);
    }
}
