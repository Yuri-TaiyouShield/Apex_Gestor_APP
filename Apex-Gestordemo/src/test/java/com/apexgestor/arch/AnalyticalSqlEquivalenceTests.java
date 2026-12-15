package com.apexgestor.arch;

import static org.assertj.core.api.Assertions.assertThat;

import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.ContaFinanceiraRequestDTO;
import DTO.ContaFinanceiraResponseDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLinhaDTO;
import Model.Categoria;
import Model.CentroCusto;
import Model.Cliente;
import Model.ContaFinanceira;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.Empresa;
import Model.Endereco;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.Fornecedor;
import Model.MovimentacaoFinanceira;
import Model.OrigemMovimentacaoFinanceira;
import Model.Perfil;
import Model.PlanoContasGerencial;
import Model.Produto;
import Model.ProdutoVenda;
import Model.ProdutoVendaId;
import Model.TipoCentroCusto;
import Model.TipoContaFinanceira;
import Model.TipoDespesa;
import Model.TipoMovimentacaoFinanceira;
import Model.Usuario;
import Model.Venda;
import Model.VendaStatus;
import Repository.CategoriaRepository;
import Repository.CentroCustoRepository;
import Repository.ClienteRepository;
import Repository.ContaFinanceiraRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.FornecedorRepository;
import Repository.MovimentacaoFinanceiraRepository;
import Repository.PerfilRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.ProdutoRepository;
import Repository.TipoDespesaRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import Service.DreGerencialService;
import Service.DreGerencialService.FiltroDreRequest;
import Service.FluxoCaixaService;
import Service.IndicadoresAdministrativosService;
import Service.PlanoContasService;
import com.apexgestor.financeiro.analitico.DreAnaliticoRepository;
import com.apexgestor.financeiro.analitico.DreMovimentoResumoDTO;
import com.apexgestor.financeiro.analitico.FluxoCaixaAnaliticoRepository;
import com.apexgestor.financeiro.analitico.FluxoMovimentacaoTipoResumoDTO;
import com.apexgestor.financeiro.analitico.IndicadoresAnaliticoRepository;
import com.apexgestor.financeiro.analitico.SaldoValorResumoDTO;
import com.apexgestor.financeiro.analitico.TituloAbertoResumoDTO;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(
        classes = com.Apex.Apex_Gestordemo.ApexGestordemoApplication.class,
        properties = {
        "spring.datasource.url=jdbc:h2:mem:apex_arch_suite;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "apex.license.enforcement.enabled=false",
        "apex.license.grace-period-hours=72",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
class AnalyticalSqlEquivalenceTests {

    private static final AtomicLong SEQ = new AtomicLong(81000L);

    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PlanoContasService planoContasService;
    @Autowired private PlanoContasGerencialRepository planoContasRepository;
    @Autowired private CentroCustoRepository centroCustoRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private FornecedorRepository fornecedorRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private VendaRepository vendaRepository;
    @Autowired private TipoDespesaRepository tipoDespesaRepository;
    @Autowired private DespesaRepository despesaRepository;
    @Autowired private ContaReceberRepository contaReceberRepository;
    @Autowired private ContaPagarRepository contaPagarRepository;
    @Autowired private ContaFinanceiraRepository contaFinanceiraRepository;
    @Autowired private MovimentacaoFinanceiraRepository movimentacaoFinanceiraRepository;
    @Autowired private DreAnaliticoRepository dreAnaliticoRepository;
    @Autowired private FluxoCaixaAnaliticoRepository fluxoCaixaAnaliticoRepository;
    @Autowired private IndicadoresAnaliticoRepository indicadoresAnaliticoRepository;
    @Autowired private DreGerencialService dreGerencialService;
    @Autowired private FluxoCaixaService fluxoCaixaService;
    @Autowired private IndicadoresAdministrativosService indicadoresService;

    @Test
    void analyticalSqlProjectionsMatchExpectedPrecisionAndIsolateTenants() {
        TenantSeed tenantA = seedTenant();
        TenantSeed tenantB = seedTenant();
        LocalDate hoje = LocalDate.now();
        YearMonth ym = YearMonth.from(hoje);

        PlanoContasGerencial recA = planoContasRepository
                .findByCodigoAndEmpresaIdAndFilialId("1.01", tenantA.empresaId(), tenantA.filialId())
                .orElseThrow();
        PlanoContasGerencial despA = planoContasRepository
                .findByCodigoAndEmpresaIdAndFilialId("5.01", tenantA.empresaId(), tenantA.filialId())
                .orElseThrow();
        PlanoContasGerencial recB = planoContasRepository
                .findByCodigoAndEmpresaIdAndFilialId("1.01", tenantB.empresaId(), tenantB.filialId())
                .orElseThrow();

        Produto prodA = salvarProduto(tenantA, new BigDecimal("40.00"), new BigDecimal("100.00"), BigDecimal.TEN);
        salvarProduto(tenantB, new BigDecimal("99.00"), new BigDecimal("199.00"), BigDecimal.TEN);

        // Tenant A: 2 vendas (R$ 200.00 + R$ 150.00 = R$ 350.00) + 1 despesa (R$ 85.50) + 1 conta a pagar (R$ 64.50)
        salvarVenda(tenantA, prodA, new BigDecimal("200.00"), recA.getIdPlanoConta(), hoje);
        salvarVenda(tenantA, prodA, new BigDecimal("150.00"), recA.getIdPlanoConta(), hoje);
        salvarDespesa(tenantA, new BigDecimal("85.50"), despA.getIdPlanoConta(), hoje);
        salvarContaPagar(tenantA, new BigDecimal("64.50"), new BigDecimal("64.50"), despA.getIdPlanoConta(), hoje);
        salvarContaReceber(tenantA, new BigDecimal("120.25"), new BigDecimal("120.25"), hoje);

        // Tenant B noise (must never leak into Tenant A SQL queries)
        salvarVenda(tenantB, prodA, new BigDecimal("9999.00"), recB.getIdPlanoConta(), hoje);
        salvarContaPagar(tenantB, new BigDecimal("8888.00"), new BigDecimal("8888.00"), recB.getIdPlanoConta(), hoje);
        salvarContaReceber(tenantB, new BigDecimal("7777.00"), new BigDecimal("7777.00"), hoje);

        // Conta financeira e movimentacoes no Tenant A e B
        ContaFinanceira contaA = salvarContaFinanceira(tenantA, new BigDecimal("500.00"), true);
        salvarContaFinanceira(tenantA, new BigDecimal("300.00"), false); // inativa nao soma
        salvarContaFinanceira(tenantB, new BigDecimal("9000.00"), true);

        salvarMovimento(tenantA, contaA.getIdContaFinanceira(), TipoMovimentacaoFinanceira.ENTRADA,
                new BigDecimal("250.00"), new BigDecimal("5.00"), hoje, false);
        salvarMovimento(tenantA, contaA.getIdContaFinanceira(), TipoMovimentacaoFinanceira.SAIDA,
                new BigDecimal("50.00"), BigDecimal.ZERO, hoje, false);
        salvarMovimento(tenantA, contaA.getIdContaFinanceira(), TipoMovimentacaoFinanceira.ENTRADA,
                new BigDecimal("1000.00"), BigDecimal.ZERO, hoje, true); // estornada nao soma

        // 1. DreAnaliticoRepository
        List<DreMovimentoResumoDTO> vendasResumo = dreAnaliticoRepository.resumirVendasPorConta(
                tenantA.empresaId(),
                List.of(tenantA.filialId()),
                EnumSet.of(VendaStatus.PAGA, VendaStatus.FINALIZADA, VendaStatus.DEVOLVIDA,
                        VendaStatus.TROCA_PARCIAL, VendaStatus.TROCA_TOTAL),
                ym.atDay(1), ym.atEndOfMonth(), null);
        assertThat(vendasResumo).hasSize(1);
        assertThat(vendasResumo.getFirst().planoContaId()).isEqualTo(recA.getIdPlanoConta());
        assertThat(vendasResumo.getFirst().totalValor()).isEqualByComparingTo("350.00");
        assertThat(vendasResumo.getFirst().quantidade()).isEqualTo(2L);

        List<DreMovimentoResumoDTO> despResumo = dreAnaliticoRepository.resumirDespesasPorConta(
                tenantA.empresaId(), List.of(tenantA.filialId()), ym.atDay(1), ym.atEndOfMonth(), null);
        assertThat(despResumo).hasSize(1);
        assertThat(despResumo.getFirst().totalValor()).isEqualByComparingTo("85.50");

        List<DreMovimentoResumoDTO> cpResumo = dreAnaliticoRepository.resumirContasPagarPorConta(
                tenantA.empresaId(), List.of(tenantA.filialId()),
                EnumSet.of(FinanceiroStatus.CANCELADO, FinanceiroStatus.DEVOLVIDO),
                ym.atDay(1), ym.atEndOfMonth(), null);
        assertThat(cpResumo).hasSize(1);
        assertThat(cpResumo.getFirst().totalValor()).isEqualByComparingTo("64.50");

        // 2. FluxoCaixaAnaliticoRepository
        SaldoValorResumoDTO saldoAtivoA = fluxoCaixaAnaliticoRepository.somarSaldoAtualContasAtivas(
                tenantA.empresaId(), List.of(tenantA.filialId()), null);
        assertThat(saldoAtivoA.total()).isEqualByComparingTo("500.00");

        List<FluxoMovimentacaoTipoResumoDTO> resumoFluxo = fluxoCaixaService.resumirMovimentacoesSql(
                tenantA.empresaId(), List.of(tenantA.filialId()), hoje, hoje, null, null);
        BigDecimal totalEntradasSql = resumoFluxo.stream()
                .filter(r -> r.tipoMovimentacao() == TipoMovimentacaoFinanceira.ENTRADA)
                .map(FluxoMovimentacaoTipoResumoDTO::totalLiquido)
                .findFirst()
                .orElse(BigDecimal.ZERO);
        BigDecimal totalSaidasSql = resumoFluxo.stream()
                .filter(r -> r.tipoMovimentacao() == TipoMovimentacaoFinanceira.SAIDA)
                .map(FluxoMovimentacaoTipoResumoDTO::totalLiquido)
                .findFirst()
                .orElse(BigDecimal.ZERO);
        assertThat(totalEntradasSql).isEqualByComparingTo("250.00");
        assertThat(totalSaidasSql).isEqualByComparingTo("50.00");

        // 3. IndicadoresAnaliticoRepository + Balanco hot-path equivalence
        assertThat(indicadoresAnaliticoRepository.somarDisponibilidadesAtivas(
                tenantA.empresaId(), List.of(tenantA.filialId())).total()).isEqualByComparingTo("500.00");
        assertThat(indicadoresAnaliticoRepository.somarEstoqueCustoAtivo(
                tenantA.empresaId(), List.of(tenantA.filialId()), BigDecimal.ZERO).total())
                .isEqualByComparingTo("400.00");
        List<TituloAbertoResumoDTO> receberAbertos = indicadoresAnaliticoRepository.listarTitulosReceberAbertos(
                tenantA.empresaId(), List.of(tenantA.filialId()),
                List.of(FinanceiroStatus.ABERTO, FinanceiroStatus.PARCIAL));
        assertThat(receberAbertos).hasSize(1);
        assertThat(receberAbertos.getFirst().calcularSaldoAberto()).isEqualByComparingTo("120.25");

        BalancoPatrimonialGerencialResponseDTO balancoA = indicadoresService.consultarBalancoPatrimonial(
                ym.toString(), tenantA.empresaId(), tenantA.filialId());
        assertThat(balancoA.disponibilidadesCaixaBancos()).isEqualByComparingTo("500.00");
        assertThat(balancoA.contasReceberOperacionais()).isEqualByComparingTo("120.25");
        assertThat(balancoA.estoquesOperacionais()).isEqualByComparingTo("400.00");
        assertThat(balancoA.fornecedoresOperacionaisCp()).isEqualByComparingTo("64.50");

        // 4. End-to-end DRE numeric equivalence
        DreGerencialResponseDTO dreA = dreGerencialService.apurarDre(
                new FiltroDreRequest("MENSAL", ym.toString(), null, null, null,
                        null, null, false, null, null, null, null, null, false),
                tenantA.empresaId(), tenantA.filialId());
        DreLinhaDTO receitaBruta = dreA.linhas().stream()
                .filter(l -> l.numeroLinha() == 1)
                .findFirst()
                .orElseThrow();
        // Vendas (350.00) + ContaReceber avulsa sem vendaId (120.25) = 470.25 na Receita Bruta da DRE
        assertThat(receitaBruta.valor()).isEqualByComparingTo("470.25");
    }

    private record TenantSeed(Long empresaId, Long filialId, Usuario usuario, Cliente cliente,
                              Fornecedor fornecedor, Categoria categoria, TipoDespesa tipoDespesa) {
    }

    private TenantSeed seedTenant() {
        long seq = SEQ.incrementAndGet();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa SQL " + seq);
        emp.setNomeFantasia("Apex SQL " + seq);
        emp.setCnpj(String.format("92%012d", seq));
        emp.setStatus(1);
        emp.setCriadoEm(LocalDateTime.now());
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setCodigo("FIL-" + seq);
        fil.setNome("Filial " + seq);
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
        user.setNome("User " + seq);
        user.setLogin("user_sql_" + seq);
        user.setSenha("$2a$10$hashplaceholderparatestesunitarios000000000000000");
        user.setDataNascimento(LocalDate.of(1990, 1, 1));
        user.setStatus(1);
        user.setEmpresaId(emp.getIdEmpresa());
        user.setFilialId(fil.getIdFilial());
        user.setPerfil(perfil);
        user = usuarioRepository.save(user);

        Cliente cli = new Cliente();
        cli.setNomeRazao("Cliente SQL " + seq);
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
        end.setLogradouro("Rua SQL");
        end.setUf("SP");
        end.setNumero("10");
        end.setEmpresaId(emp.getIdEmpresa());
        end.setFilialId(fil.getIdFilial());

        Fornecedor forn = new Fornecedor();
        forn.setStatus(1);
        forn.setRazaoSocial("Fornecedor SQL " + seq);
        forn.setNomeFantasia("Forn SQL " + seq);
        forn.setCnpj(String.format("93%012d", seq));
        forn.setTelefone("1133335555");
        forn.setDataCadastro(LocalDateTime.now());
        forn.setEmpresaId(emp.getIdEmpresa());
        forn.setFilialId(fil.getIdFilial());
        forn.setEndereco(end);
        forn = fornecedorRepository.save(forn);

        Categoria cat = new Categoria();
        cat.setDescricao("Cat SQL " + seq);
        cat.setStatus(1);
        cat.setEmpresaId(emp.getIdEmpresa());
        cat.setFilialId(fil.getIdFilial());
        cat = categoriaRepository.save(cat);

        TipoDespesa td = new TipoDespesa();
        td.setNome("TipoDesp SQL " + seq);
        td.setStatus(1);
        td.setEmpresaId(emp.getIdEmpresa());
        td.setFilialId(fil.getIdFilial());
        td = tipoDespesaRepository.save(td);

        return new TenantSeed(emp.getIdEmpresa(), fil.getIdFilial(), user, cli, forn, cat, td);
    }

    private Produto salvarProduto(TenantSeed t, BigDecimal custo, BigDecimal venda, BigDecimal estoque) {
        long seq = SEQ.incrementAndGet();
        Produto p = new Produto();
        p.setDescricao("Produto SQL " + seq);
        p.setCusto(custo);
        p.setValorVenda(venda);
        p.setQuantidadeEstoque(estoque);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setCodigoBarras("789" + String.format("%010d", seq));
        p.setCodigoInterno("SQL-" + seq);
        p.setStatus(1);
        p.setEmpresaId(t.empresaId());
        p.setFilialId(t.filialId());
        p.setCategoria(t.categoria());
        p.setFornecedor(t.fornecedor());
        return produtoRepository.save(p);
    }

    private void salvarVenda(TenantSeed t, Produto p, BigDecimal valor, Long planoContaId, LocalDate comp) {
        Venda v = new Venda();
        v.setEmpresaId(t.empresaId());
        v.setFilialId(t.filialId());
        v.setUsuario(t.usuario());
        v.setCliente(t.cliente());
        v.setStatus(1);
        v.setStatusOperacional(VendaStatus.FINALIZADA);
        v.setNumeroVenda("VSQL-" + SEQ.incrementAndGet());
        v.setValorTotal(valor);
        v.setValorBruto(valor);
        v.setDesconto(BigDecimal.ZERO);
        v.setDataVenda(comp.atTime(10, 0));
        v.setDataCompetencia(comp);
        v.setDataEmissao(comp);
        v.setPlanoContaId(planoContaId);
        v.setItens(new ArrayList<>());
        v = vendaRepository.save(v);

        ProdutoVenda pv = new ProdutoVenda();
        pv.setId(new ProdutoVendaId(p.getIdProduto(), v.getIdVenda()));
        pv.setVenda(v);
        pv.setProduto(p);
        pv.setQuantidade(BigDecimal.ONE);
        pv.setPrecoUnitario(valor);
        pv.setCustoUnitario(p.getCusto());
        pv.setPrecoTotal(valor);
        v.getItens().add(pv);
        vendaRepository.save(v);
    }

    private void salvarDespesa(TenantSeed t, BigDecimal valor, Long planoContaId, LocalDate comp) {
        Despesa d = new Despesa();
        d.setEmpresaId(t.empresaId());
        d.setFilialId(t.filialId());
        d.setTipoDespesa(t.tipoDespesa());
        d.setDescricao("Despesa SQL " + SEQ.incrementAndGet());
        d.setValor(valor);
        d.setStatus(1);
        d.setDataCompetencia(comp);
        d.setDataEmissao(comp);
        d.setDataVencimento(comp);
        d.setPlanoContaId(planoContaId);
        despesaRepository.save(d);
    }

    private void salvarContaPagar(TenantSeed t, BigDecimal valor, BigDecimal saldo, Long planoContaId, LocalDate venc) {
        ContaPagar cp = new ContaPagar();
        cp.setEmpresaId(t.empresaId());
        cp.setFilialId(t.filialId());
        cp.setDescricao("CP SQL " + SEQ.incrementAndGet());
        cp.setValor(valor);
        cp.setValorPago(BigDecimal.ZERO);
        cp.setSaldo(saldo);
        cp.setVencimento(venc);
        cp.setDataCompetencia(venc);
        cp.setDataEmissao(venc);
        cp.setStatus(FinanceiroStatus.ABERTO);
        cp.setCriadoEm(LocalDateTime.now());
        cp.setPlanoContaId(planoContaId);
        contaPagarRepository.save(cp);
    }

    private void salvarContaReceber(TenantSeed t, BigDecimal valor, BigDecimal saldo, LocalDate venc) {
        ContaReceber cr = new ContaReceber();
        cr.setEmpresaId(t.empresaId());
        cr.setFilialId(t.filialId());
        cr.setClienteId(t.cliente().getIdCliente());
        cr.setDescricao("CR SQL " + SEQ.incrementAndGet());
        cr.setValorBruto(valor);
        cr.setDesconto(BigDecimal.ZERO);
        cr.setValorLiquido(valor);
        cr.setValorPago(BigDecimal.ZERO);
        cr.setSaldo(saldo);
        cr.setVencimento(venc);
        cr.setDataCompetencia(venc);
        cr.setDataEmissao(venc);
        cr.setStatus(FinanceiroStatus.ABERTO);
        cr.setCriadoEm(LocalDateTime.now());
        contaReceberRepository.save(cr);
    }

    private ContaFinanceira salvarContaFinanceira(TenantSeed t, BigDecimal saldo, boolean ativo) {
        long seq = SEQ.incrementAndGet();
        ContaFinanceira cf = new ContaFinanceira();
        cf.setEmpresaId(t.empresaId());
        cf.setFilialId(t.filialId());
        cf.setCodigo("CF-" + seq);
        cf.setNome("Conta " + seq);
        cf.setTipoConta(TipoContaFinanceira.CONTA_CORRENTE);
        cf.setSaldoInicial(saldo);
        cf.setSaldoAtual(saldo);
        cf.setDataSaldoInicial(LocalDate.now());
        cf.setPadrao(ativo);
        cf.setAtivo(ativo);
        cf.setCriadoEm(LocalDateTime.now());
        return contaFinanceiraRepository.save(cf);
    }

    private void salvarMovimento(
            TenantSeed t,
            Long contaId,
            TipoMovimentacaoFinanceira tipo,
            BigDecimal valor,
            BigDecimal taxa,
            LocalDate data,
            boolean estornado) {
        MovimentacaoFinanceira m = new MovimentacaoFinanceira();
        m.setEmpresaId(t.empresaId());
        m.setFilialId(t.filialId());
        m.setContaFinanceiraId(contaId);
        m.setTipoMovimentacao(tipo);
        m.setOrigemTipo(OrigemMovimentacaoFinanceira.LANCAMENTO_MANUAL);
        m.setDescricao("Mov SQL " + SEQ.incrementAndGet());
        m.setValorBruto(valor.add(taxa));
        m.setValorTaxa(taxa);
        m.setValorLiquido(valor);
        m.setDataMovimentacao(data);
        m.setDataHoraRegistro(LocalDateTime.now());
        m.setEstornado(estornado);
        m.setConciliado(false);
        movimentacaoFinanceiraRepository.save(m);
    }
}
