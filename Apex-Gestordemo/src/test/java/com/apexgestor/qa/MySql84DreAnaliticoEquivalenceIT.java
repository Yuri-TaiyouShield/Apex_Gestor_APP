package com.apexgestor.qa;

import static org.assertj.core.api.Assertions.assertThat;

import Model.CaixaMovimentacao;
import Model.CaixaSessao;
import Model.CaixaStatus;
import Model.Categoria;
import Model.Cliente;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.Empresa;
import Model.Endereco;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.Fornecedor;
import Model.NotaFiscalEntrada;
import Model.Perfil;
import Model.PlanoContasGerencial;
import Model.Produto;
import Model.ProdutoVenda;
import Model.ProdutoVendaId;
import Model.TipoDespesa;
import Model.Usuario;
import Model.Venda;
import Model.VendaStatus;
import Repository.CaixaMovimentacaoRepository;
import Repository.CaixaSessaoRepository;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.FornecedorRepository;
import Repository.NotaFiscalEntradaRepository;
import Repository.PerfilRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.ProdutoRepository;
import Repository.TipoDespesaRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import Service.PlanoContasService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.apexgestor.financeiro.dre.DreApuracaoCollector;
import com.apexgestor.financeiro.dre.DreEstruturaAggregator;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.ApuracaoBruta;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.Totais17Linhas;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

/**
 * Integracao real contra MySQL 8.4 (Testcontainers ou instancia local via APEX_MYSQL_IT_JDBC_URL)
 * provando equivalencia contabil 1-para-1 entre o caminho SQL agregado e o caminho detalhado da DRE,
 * incluindo fronteiras DATETIME [inicio, fimExclusivo) e deduplicacao de CaixaMovimentacao.
 */
@Tag("mysql-integration")
@ActiveProfiles("local")
@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "apex.seed.homologacao=false",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false",
                "spring.jpa.hibernate.ddl-auto=validate",
                "apex.jwt.secret=mysql-integration-test-secret-32-chars",
                "apex.jwt.issuer=apex-gestor-test",
                "apex.jwt.audience=apex-api-test"
        })
class MySql84DreAnaliticoEquivalenceIT {

    private static final AtomicLong SEQ = new AtomicLong(95000L);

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
                    .withDatabaseName("apex_dre_mysql_it")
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

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PlanoContasService planoContasService;
    @Autowired private PlanoContasGerencialRepository planoContasRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private FornecedorRepository fornecedorRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private VendaRepository vendaRepository;
    @Autowired private TipoDespesaRepository tipoDespesaRepository;
    @Autowired private DespesaRepository despesaRepository;
    @Autowired private ContaPagarRepository contaPagarRepository;
    @Autowired private ContaReceberRepository contaReceberRepository;
    @Autowired private CaixaSessaoRepository caixaSessaoRepository;
    @Autowired private CaixaMovimentacaoRepository caixaMovimentacaoRepository;
    @Autowired private NotaFiscalEntradaRepository notaFiscalEntradaRepository;
    @Autowired private DreApuracaoCollector dreApuracaoCollector;
    @Autowired private DreEstruturaAggregator dreEstruturaAggregator;

    @Test
    void dreSqlEquivalenceDatetimeBoundariesAndCaixaDedupOnRealMySql84() {
        String mysqlVersion = jdbc.queryForObject("SELECT VERSION()", String.class);
        assertThat(mysqlVersion).isNotNull().startsWith("8.4");

        TenantSeed tenantA = seedTenant();
        TenantSeed tenantB = seedTenant();

        YearMonth ym = YearMonth.of(2026, 11);
        LocalDate inicio = ym.atDay(1);
        LocalDate fim = ym.atEndOfMonth();
        LocalDate diaSeguinte = fim.plusDays(1);
        YearMonth mesVazio = YearMonth.of(2025, 2);

        Empresa empA = empresaRepository.findById(tenantA.empresaId()).orElseThrow();
        long seqFil2 = SEQ.incrementAndGet();
        Filial filial2 = new Filial();
        filial2.setEmpresa(empA);
        filial2.setCodigo("MFIL2-" + seqFil2);
        filial2.setNome("Filial MySQL 2 " + seqFil2);
        filial2.setStatus(1);
        filial2 = filialRepository.save(filial2);
        planoContasService.inicializarPadrao(tenantA.empresaId(), filial2.getIdFilial(), null);

        PlanoContasGerencial recA = planoContasRepository
                .findByCodigoAndEmpresaIdAndFilialId("1.01", tenantA.empresaId(), tenantA.filialId())
                .orElseThrow();
        PlanoContasGerencial despA = planoContasRepository
                .findByCodigoAndEmpresaIdAndFilialId("5.01", tenantA.empresaId(), tenantA.filialId())
                .orElseThrow();
        PlanoContasGerencial recA2 = planoContasRepository
                .findByCodigoAndEmpresaIdAndFilialId("1.01", tenantA.empresaId(), filial2.getIdFilial())
                .orElseThrow();

        Produto prodComCusto = salvarProduto(tenantA, new BigDecimal("33.33"), new BigDecimal("100.00"), BigDecimal.TEN);
        Produto prodSemCusto = salvarProduto(tenantA, BigDecimal.ZERO, new BigDecimal("50.00"), BigDecimal.TEN);

        // 1. Vendas: inicio do primeiro dia, meio do ultimo dia, ultimo segundo do mes (23:59:59) e meia-noite seguinte (excluida)
        Venda vInicio = salvarVenda(tenantA, tenantA.filialId(), prodComCusto, new BigDecimal("180.45"),
                new BigDecimal("19.55"), recA.getIdPlanoConta(), inicio.atStartOfDay(), inicio, 1, VendaStatus.FINALIZADA);
        Venda vMeioUltimo = salvarVenda(tenantA, tenantA.filialId(), prodSemCusto, new BigDecimal("75.33"),
                BigDecimal.ZERO, null, fim.atTime(12, 0, 0), null, 1, VendaStatus.PAGA);
        Venda vUltimoInstante = salvarVenda(tenantA, tenantA.filialId(), prodComCusto, new BigDecimal("100.00"),
                BigDecimal.ZERO, recA.getIdPlanoConta(), fim.atTime(23, 59, 59), fim, 1, VendaStatus.FINALIZADA);
        // Meia-noite do dia seguinte: NAO pode entrar no periodo de novembro
        salvarVenda(tenantA, tenantA.filialId(), prodComCusto, new BigDecimal("444.44"),
                BigDecimal.ZERO, recA.getIdPlanoConta(), diaSeguinte.atStartOfDay(), diaSeguinte, 1, VendaStatus.FINALIZADA);
        // Venda cancelada: NAO entra
        salvarVenda(tenantA, tenantA.filialId(), prodComCusto, new BigDecimal("999.99"),
                new BigDecimal("50.00"), recA.getIdPlanoConta(), fim.atTime(10, 0), fim, 0, VendaStatus.CANCELADA);
        // Filial 2 com mesmo valor (100.00) para provar que valores iguais de vendas distintas somam corretamente
        salvarVenda(tenantA, filial2.getIdFilial(), prodComCusto, new BigDecimal("100.00"),
                new BigDecimal("10.00"), recA2.getIdPlanoConta(), fim.atTime(14, 30), fim, 1, VendaStatus.FINALIZADA);
        // Ruido de outro tenant (isolamento multiempresa)
        salvarVenda(tenantB, tenantB.filialId(), prodComCusto, new BigDecimal("7777.77"),
                BigDecimal.ZERO, null, fim.atTime(11, 0), fim, 1, VendaStatus.FINALIZADA);

        // 2. Despesas (competencia + caixa + cancelada + sem classificacao)
        salvarDespesa(tenantA, new BigDecimal("42.75"), despA.getIdPlanoConta(), inicio, inicio, 1);
        salvarDespesa(tenantA, new BigDecimal("17.25"), null, null, null, 1, fim);
        salvarDespesa(tenantA, new BigDecimal("333.33"), despA.getIdPlanoConta(), fim, fim, 0);

        // 3. Contas a pagar (paga no ultimo segundo + paga na meia-noite seguinte + cancelada)
        salvarContaPagar(tenantA, new BigDecimal("31.10"), despA.getIdPlanoConta(), fim, fim.atTime(23, 59, 59), FinanceiroStatus.PAGO);
        salvarContaPagar(tenantA, new BigDecimal("61.20"), despA.getIdPlanoConta(), diaSeguinte, diaSeguinte.atStartOfDay(), FinanceiroStatus.PAGO);
        salvarContaPagar(tenantA, new BigDecimal("888.88"), despA.getIdPlanoConta(), fim, null, FinanceiroStatus.CANCELADO);

        // 4. Contas a receber (avulsa paga no ultimo segundo + avulsa na meia-noite seguinte)
        salvarContaReceberAvulsa(tenantA, new BigDecimal("110.00"), new BigDecimal("10.00"), new BigDecimal("100.00"),
                fim, fim.atTime(23, 59, 59), FinanceiroStatus.PAGO);
        salvarContaReceberAvulsa(tenantA, new BigDecimal("250.00"), BigDecimal.ZERO, new BigDecimal("250.00"),
                diaSeguinte, diaSeguinte.atStartOfDay(), FinanceiroStatus.PAGO);

        // 5. CaixaMovimentacao: duplicidade controlada para mesmo referenciaId + duas vendas distintas com mesmo valor
        CaixaSessao sessao = salvarCaixaSessao(tenantA, inicio.atTime(8, 0));
        // Duas movimentacoes VENDA para o mesmo referenciaId (vInicio): deve contar apenas a mais recente (180.45)
        salvarCaixaMov(sessao, tenantA, new BigDecimal("90.00"), vInicio.getIdVenda(), inicio.atTime(9, 0));
        salvarCaixaMov(sessao, tenantA, new BigDecimal("180.45"), vInicio.getIdVenda(), inicio.atTime(9, 5));
        // Movimentacao no ultimo segundo do mes para vUltimoInstante (100.00)
        salvarCaixaMov(sessao, tenantA, new BigDecimal("100.00"), vUltimoInstante.getIdVenda(), fim.atTime(23, 59, 59));
        // Movimentacao na meia-noite do dia seguinte (excluida)
        salvarCaixaMov(sessao, tenantA, new BigDecimal("500.00"), vMeioUltimo.getIdVenda(), diaSeguinte.atStartOfDay());

        // 6. Nota fiscal de entrada no periodo
        NotaFiscalEntrada nf = new NotaFiscalEntrada();
        nf.setEmpresaId(tenantA.empresaId());
        nf.setFilialId(tenantA.filialId());
        nf.setFornecedor(tenantA.fornecedor());
        nf.setNumero("NF-" + SEQ.incrementAndGet());
        nf.setSerie("1");
        nf.setDataEmissao(inicio.atTime(10, 0));
        nf.setDataEntrada(inicio.atTime(11, 0));
        nf.setDataCompetencia(inicio);
        nf.setValorTotal(new BigDecimal("300.00"));
        notaFiscalEntradaRepository.save(nf);

        List<Long> filiaisConsolidadas = List.of(tenantA.filialId(), filial2.getIdFilial());
        ApuracaoBruta viaSql = dreApuracaoCollector.apurarIntervalo(
                tenantA.empresaId(), filiaisConsolidadas, tenantA.filialId(), null, inicio, fim, false);
        ApuracaoBruta viaDetalhado = dreApuracaoCollector.apurarIntervalo(
                tenantA.empresaId(), filiaisConsolidadas, tenantA.filialId(), null, inicio, fim, true);

        Totais17Linhas totaisSql = dreEstruturaAggregator.calcularTotais17Linhas(viaSql);
        Totais17Linhas totaisDetalhado = dreEstruturaAggregator.calcularTotais17Linhas(viaDetalhado);

        assertThat(viaSql.lancamentos()).isEmpty();
        assertThat(viaDetalhado.lancamentos()).isNotEmpty();
        for (int linha = 1; linha <= 17; linha++) {
            assertThat(totaisSql.porLinha().get(linha))
                    .as("MySQL 8.4 - Linha %d deve coincidir entre SQL e detalhado", linha)
                    .isEqualByComparingTo(totaisDetalhado.porLinha().get(linha));
        }
        assertThat(viaSql.lancamentosSemClassificacao()).isEqualTo(viaDetalhado.lancamentosSemClassificacao());
        assertThat(viaSql.valorSemClassificacao()).isEqualByComparingTo(viaDetalhado.valorSemClassificacao());
        assertThat(viaSql.entradasRealizadasCaixa()).isEqualByComparingTo(viaDetalhado.entradasRealizadasCaixa());
        assertThat(viaSql.saidasRealizadasCaixa()).isEqualByComparingTo(viaDetalhado.saidasRealizadasCaixa());
        assertThat(viaSql.avisos()).containsExactlyElementsOf(viaDetalhado.avisos());

        // Periodo vazio no MySQL 8.4: zero NPE e equivalencia total
        ApuracaoBruta vazioSql = dreApuracaoCollector.apurarIntervalo(
                tenantA.empresaId(), filiaisConsolidadas, tenantA.filialId(), null,
                mesVazio.atDay(1), mesVazio.atEndOfMonth(), false);
        ApuracaoBruta vazioDetalhado = dreApuracaoCollector.apurarIntervalo(
                tenantA.empresaId(), filiaisConsolidadas, tenantA.filialId(), null,
                mesVazio.atDay(1), mesVazio.atEndOfMonth(), true);
        assertThat(dreEstruturaAggregator.calcularTotais17Linhas(vazioSql).resultadoLiquidoGerencial())
                .isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(vazioSql.entradasRealizadasCaixa()).isEqualByComparingTo(vazioDetalhado.entradasRealizadasCaixa());
        assertThat(vazioSql.saidasRealizadasCaixa()).isEqualByComparingTo(vazioDetalhado.saidasRealizadasCaixa());
    }

    private record TenantSeed(Long empresaId, Long filialId, Usuario usuario, Cliente cliente,
                              Fornecedor fornecedor, Categoria categoria, TipoDespesa tipoDespesa) {
    }

    private TenantSeed seedTenant() {
        long seq = SEQ.incrementAndGet();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa MySQL DRE " + seq);
        emp.setNomeFantasia("Apex MySQL " + seq);
        emp.setCnpj(String.format("94%012d", seq));
        emp.setStatus(1);
        emp.setCriadoEm(LocalDateTime.now());
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setCodigo("MFIL-" + seq);
        fil.setNome("Filial MySQL " + seq);
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        planoContasService.inicializarPadrao(emp.getIdEmpresa(), fil.getIdFilial(), null);

        Perfil perfil = perfilRepository.findByNome("DONO").orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome("DONO");
            p.setStatus(1);
            return perfilRepository.save(p);
        });

        Usuario user = new Usuario();
        user.setNome("User MySQL " + seq);
        user.setLogin("user_mysql_dre_" + seq);
        user.setSenha("$2a$10$hashplaceholderparatestesunitarios000000000000000");
        user.setDataNascimento(LocalDate.of(1990, 1, 1));
        user.setStatus(1);
        user.setEmpresaId(emp.getIdEmpresa());
        user.setFilialId(fil.getIdFilial());
        user.setPerfil(perfil);
        user = usuarioRepository.save(user);

        Cliente cli = new Cliente();
        cli.setNomeRazao("Cliente MySQL " + seq);
        cli.setTelefone("1133334444");
        cli.setTipoDocumento(1);
        cli.setCpfCnpj(String.format("%011d", seq));
        cli.setStatus(1);
        cli.setEmpresaId(emp.getIdEmpresa());
        cli.setFilialId(fil.getIdFilial());
        cli.setDataCadastro(LocalDateTime.now());
        cli = clienteRepository.save(cli);

        Endereco end = new Endereco();
        end.setEstado("SP");
        end.setCidade("Sao Paulo");
        end.setCep("01000-000");
        end.setBairro("Centro");
        end.setLogradouro("Rua MySQL");
        end.setUf("SP");
        end.setNumero("10");
        end.setEmpresaId(emp.getIdEmpresa());
        end.setFilialId(fil.getIdFilial());

        Fornecedor forn = new Fornecedor();
        forn.setStatus(1);
        forn.setRazaoSocial("Fornecedor MySQL " + seq);
        forn.setNomeFantasia("Forn MySQL " + seq);
        forn.setCnpj(String.format("95%012d", seq));
        forn.setTelefone("1133335555");
        forn.setDataCadastro(LocalDateTime.now());
        forn.setEmpresaId(emp.getIdEmpresa());
        forn.setFilialId(fil.getIdFilial());
        forn.setEndereco(end);
        forn = fornecedorRepository.save(forn);

        Categoria cat = new Categoria();
        cat.setDescricao("Cat MySQL " + seq);
        cat.setStatus(1);
        cat.setEmpresaId(emp.getIdEmpresa());
        cat.setFilialId(fil.getIdFilial());
        cat = categoriaRepository.save(cat);

        TipoDespesa td = new TipoDespesa();
        td.setNome("TipoDesp MySQL " + seq);
        td.setStatus(1);
        td.setEmpresaId(emp.getIdEmpresa());
        td.setFilialId(fil.getIdFilial());
        td = tipoDespesaRepository.save(td);

        return new TenantSeed(emp.getIdEmpresa(), fil.getIdFilial(), user, cli, forn, cat, td);
    }

    private Produto salvarProduto(TenantSeed t, BigDecimal custo, BigDecimal venda, BigDecimal estoque) {
        long seq = SEQ.incrementAndGet();
        Produto p = new Produto();
        p.setDescricao("Prod MySQL " + seq);
        p.setCusto(custo);
        p.setValorVenda(venda);
        p.setQuantidadeEstoque(estoque);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setCodigoBarras("789" + String.format("%010d", seq));
        p.setCodigoInterno("MSQL-" + seq);
        p.setStatus(1);
        p.setEmpresaId(t.empresaId());
        p.setFilialId(t.filialId());
        p.setCategoria(t.categoria());
        p.setFornecedor(t.fornecedor());
        return produtoRepository.save(p);
    }

    private Venda salvarVenda(
            TenantSeed t,
            Long filialId,
            Produto p,
            BigDecimal valorTotal,
            BigDecimal desconto,
            Long planoContaId,
            LocalDateTime dataHora,
            LocalDate dataCompetencia,
            int status,
            VendaStatus statusOp) {
        Venda v = new Venda();
        v.setEmpresaId(t.empresaId());
        v.setFilialId(filialId);
        v.setUsuario(t.usuario());
        v.setCliente(t.cliente());
        v.setStatus(status);
        v.setStatusOperacional(statusOp);
        v.setNumeroVenda("VMY-" + SEQ.incrementAndGet());
        v.setValorTotal(valorTotal);
        v.setValorBruto(valorTotal.add(desconto));
        v.setDesconto(desconto);
        v.setDataVenda(dataHora);
        v.setFinalizadoEm(dataHora);
        v.setDataCompetencia(dataCompetencia);
        v.setDataEmissao(dataHora.toLocalDate());
        v.setPlanoContaId(planoContaId);
        v.setItens(new ArrayList<>());
        v = vendaRepository.save(v);

        ProdutoVenda pv = new ProdutoVenda();
        pv.setId(new ProdutoVendaId(p.getIdProduto(), v.getIdVenda()));
        pv.setVenda(v);
        pv.setProduto(p);
        pv.setQuantidade(BigDecimal.ONE);
        pv.setPrecoUnitario(valorTotal);
        pv.setCustoUnitario(p.getCusto());
        pv.setPrecoTotal(valorTotal);
        v.getItens().add(pv);
        return vendaRepository.save(v);
    }

    private void salvarDespesa(TenantSeed t, BigDecimal valor, Long planoContaId, LocalDate comp, LocalDate pagto, int status) {
        salvarDespesa(t, valor, planoContaId, comp, pagto, status, comp);
    }

    private void salvarDespesa(TenantSeed t, BigDecimal valor, Long planoContaId, LocalDate comp, LocalDate pagto, int status, LocalDate venc) {
        Despesa d = new Despesa();
        d.setEmpresaId(t.empresaId());
        d.setFilialId(t.filialId());
        d.setTipoDespesa(t.tipoDespesa());
        d.setDescricao("Desp MySQL " + SEQ.incrementAndGet());
        d.setValor(valor);
        d.setStatus(status);
        d.setDataCompetencia(comp);
        d.setDataEmissao(comp);
        d.setDataVencimento(venc);
        d.setDataPagamento(pagto);
        d.setPlanoContaId(planoContaId);
        despesaRepository.save(d);
    }

    private void salvarContaPagar(TenantSeed t, BigDecimal valor, Long planoContaId, LocalDate comp, LocalDateTime pagoEm, FinanceiroStatus status) {
        ContaPagar cp = new ContaPagar();
        cp.setEmpresaId(t.empresaId());
        cp.setFilialId(t.filialId());
        cp.setDescricao("CP MySQL " + SEQ.incrementAndGet());
        cp.setValor(valor);
        cp.setValorPago(status == FinanceiroStatus.PAGO ? valor : BigDecimal.ZERO);
        cp.setSaldo(status == FinanceiroStatus.PAGO ? BigDecimal.ZERO : valor);
        cp.setVencimento(comp);
        cp.setDataCompetencia(comp);
        cp.setDataEmissao(comp);
        cp.setPagoEm(pagoEm);
        cp.setStatus(status);
        cp.setCriadoEm(comp.atTime(9, 0));
        cp.setPlanoContaId(planoContaId);
        contaPagarRepository.save(cp);
    }

    private void salvarContaReceberAvulsa(
            TenantSeed t,
            BigDecimal bruto,
            BigDecimal desconto,
            BigDecimal liquido,
            LocalDate comp,
            LocalDateTime pagoEm,
            FinanceiroStatus status) {
        ContaReceber cr = new ContaReceber();
        cr.setEmpresaId(t.empresaId());
        cr.setFilialId(t.filialId());
        cr.setClienteId(t.cliente().getIdCliente());
        cr.setDescricao("CR MySQL " + SEQ.incrementAndGet());
        cr.setValorBruto(bruto);
        cr.setDesconto(desconto);
        cr.setValorLiquido(liquido);
        cr.setValorPago(status == FinanceiroStatus.PAGO ? liquido : BigDecimal.ZERO);
        cr.setSaldo(status == FinanceiroStatus.PAGO ? BigDecimal.ZERO : liquido);
        cr.setVencimento(comp);
        cr.setDataCompetencia(comp);
        cr.setDataEmissao(comp);
        cr.setPagoEm(pagoEm);
        cr.setStatus(status);
        cr.setCriadoEm(comp.atTime(9, 0));
        contaReceberRepository.save(cr);
    }

    private CaixaSessao salvarCaixaSessao(TenantSeed t, LocalDateTime abertoEm) {
        CaixaSessao s = new CaixaSessao();
        s.setEmpresaId(t.empresaId());
        s.setFilialId(t.filialId());
        s.setOperadorLogin(t.usuario().getLogin());
        s.setStatus(CaixaStatus.ABERTO);
        s.setSaldoInicial(BigDecimal.ZERO);
        s.setTotalVendas(BigDecimal.ZERO);
        s.setTotalSuprimentos(BigDecimal.ZERO);
        s.setTotalSangrias(BigDecimal.ZERO);
        s.setAbertoEm(abertoEm);
        return caixaSessaoRepository.save(s);
    }

    private void salvarCaixaMov(CaixaSessao sessao, TenantSeed t, BigDecimal valor, Long referenciaId, LocalDateTime criadoEm) {
        CaixaMovimentacao mov = new CaixaMovimentacao();
        mov.setCaixaSessao(sessao);
        mov.setEmpresaId(t.empresaId());
        mov.setFilialId(t.filialId());
        mov.setTipo("VENDA");
        mov.setValor(valor);
        mov.setReferenciaTipo("VENDA");
        mov.setReferenciaId(referenciaId);
        mov.setOperadorLogin(t.usuario().getLogin());
        mov.setCriadoEm(criadoEm);
        caixaMovimentacaoRepository.save(mov);
    }
}
