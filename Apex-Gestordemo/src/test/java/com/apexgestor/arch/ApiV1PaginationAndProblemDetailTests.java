package com.apexgestor.arch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.CaixaMovimentacao;
import Model.CaixaSessao;
import Model.CaixaStatus;
import Model.Categoria;
import Model.Cliente;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.Empresa;
import Model.EmpresaPlanoLicenca;
import Model.Endereco;
import Model.EstoqueMovimentacao;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.Fornecedor;
import Model.NotaFiscalEntrada;
import Model.Perfil;
import Model.Produto;
import Model.TipoDespesa;
import Model.TipoMovimentacaoEstoque;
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
import Repository.EmpresaPlanoLicencaRepository;
import Repository.EmpresaRepository;
import Repository.EstoqueMovimentacaoRepository;
import Repository.FilialRepository;
import Repository.FornecedorRepository;
import Repository.NotaFiscalEntradaRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.TipoDespesaRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import Service.JwtTokenService;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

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
@AutoConfigureMockMvc
class ApiV1PaginationAndProblemDetailTests {

    private static final AtomicLong SEQ = new AtomicLong(91000L);
    private static final Set<String> EXCLUDED_CONTROLLERS = Set.of(
            "AuthController.java", "PerfilController.java", "MenuController.java",
            "PrivacyConsentController.java", "NotificacaoController.java");

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private EmpresaPlanoLicencaRepository planoLicencaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private FornecedorRepository fornecedorRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private VendaRepository vendaRepository;
    @Autowired private NotaFiscalEntradaRepository nfRepository;
    @Autowired private EstoqueMovimentacaoRepository estoqueMovimentacaoRepository;
    @Autowired private TipoDespesaRepository tipoDespesaRepository;
    @Autowired private DespesaRepository despesaRepository;
    @Autowired private ContaReceberRepository contaReceberRepository;
    @Autowired private ContaPagarRepository contaPagarRepository;
    @Autowired private CaixaSessaoRepository caixaSessaoRepository;
    @Autowired private CaixaMovimentacaoRepository caixaMovimentacaoRepository;

    @Test
    void apiV1PaginadoEndpointsCapMaxSize100IsolateTenantsAndRejectInvalidSort() throws Exception {
        SeedCtx a = seedTenant("ALPHA");
        SeedCtx b = seedTenant("BETA");

        String tokenA = bearerToken(a);

        // Todos os 11 endpoints /api/v1/**/paginado devem responder 200 OK com PageResponse e isolar Tenant B
        List<String> paginatedPaths = List.of(
                "/api/v1/produtos/paginado",
                "/api/v1/clientes/paginado",
                "/api/v1/fornecedores/paginado",
                "/api/v1/vendas/paginado",
                "/api/v1/nfs/entrada/paginado",
                "/api/v1/estoque/movimentacoes/paginado",
                "/api/v1/despesas/paginado",
                "/api/v1/financeiro/operacional/contas-receber/paginado",
                "/api/v1/financeiro/operacional/contas-pagar/paginado",
                "/api/v1/caixa/sessoes/paginado",
                "/api/v1/caixa/movimentacoes/paginado"
        );

        for (String path : paginatedPaths) {
            mvc.perform(get(path)
                            .param("page", "0")
                            .param("size", "500") // deve ser limitado a 100
                            .header("Authorization", tokenA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(100))
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0]").exists())
                    .andExpect(jsonPath("$.first").value(true));
        }

        // Ordenacao invalida deve retornar 400 RFC 7807 ProblemDetail (nao 500!)
        mvc.perform(get("/api/v1/produtos/paginado")
                        .param("sort", "campoNaoPermitido,asc")
                        .header("Authorization", tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Rota /api/v1/* preserva paridade com /api/* (retorna lista)
        mvc.perform(get("/api/v1/produtos").header("Authorization", tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].descricao").value(a.produto().getDescricao()));

        // Busca textual q= funciona e nao retorna registros de Tenant B
        mvc.perform(get("/api/v1/clientes/paginado")
                        .param("q", "BETA")
                        .header("Authorization", tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // Confirma existencia do registro em B no proprio tenant B
        mvc.perform(get("/api/v1/clientes/paginado")
                        .param("q", "BETA")
                        .header("Authorization", bearerToken(b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void missingEntityReturnsRfc7807ProblemDetail404WithoutMasking() throws Exception {
        SeedCtx a = seedTenant("NF404");
        String tokenA = bearerToken(a);

        for (String missingPath : List.of(
                "/api/v1/clientes/9999999",
                "/api/v1/produtos/9999999",
                "/api/v1/fornecedores/9999999",
                "/api/v1/vendas/9999999",
                "/api/v1/despesas/9999999",
                "/api/v1/nfs/entrada/9999999")) {
            mvc.perform(get(missingPath).header("Authorization", tokenA))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.title").value("Registro nao encontrado"));
        }

        mvc.perform(patch("/api/v1/produtos/9999999/desativar").header("Authorization", tokenA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void controllersAndServicesMaintainConstructorDiV1AndExceptionHygiene() throws Exception {
        Path controllerDir = Path.of("src/main/java/Controller");
        Path serviceDir = Path.of("src/main/java/Service");
        if (!Files.isDirectory(controllerDir)) {
            controllerDir = Path.of("Apex-Gestordemo/src/main/java/Controller");
            serviceDir = Path.of("Apex-Gestordemo/src/main/java/Service");
        }

        Pattern fieldAutowiredPattern = Pattern.compile("@Autowired(?:\\([^)]*\\))?\\s+(?:private|protected|public)\\s+(?!\\w+\\s*\\()");
        Pattern genericCatchRuntime = Pattern.compile("catch\\s*\\(\\s*RuntimeException\\b");

        try (Stream<Path> files = Files.list(controllerDir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String name = file.getFileName().toString();
                if (EXCLUDED_CONTROLLERS.contains(name)) {
                    continue;
                }
                String src = Files.readString(file);
                assertThat(src).as("Controller %s deve expor /api/v1", name).contains("/api/v1/");
                assertThat(fieldAutowiredPattern.matcher(src).find())
                        .as("Controller %s nao deve usar @Autowired em campo", name).isFalse();
                assertThat(genericCatchRuntime.matcher(src).find())
                        .as("Controller %s nao deve conter catch(RuntimeException)", name).isFalse();
            }
        }

        try (Stream<Path> files = Files.list(serviceDir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String name = file.getFileName().toString();
                String src = Files.readString(file);
                assertThat(fieldAutowiredPattern.matcher(src).find())
                        .as("Service %s nao deve usar @Autowired em campo", name).isFalse();
            }
        }
    }

    private record SeedCtx(Long empresaId, Long filialId, Usuario usuario, Produto produto) {
    }

    private SeedCtx seedTenant(String tag) {
        long seq = SEQ.incrementAndGet();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa " + tag + " " + seq);
        emp.setNomeFantasia(tag + " " + seq);
        emp.setCnpj(String.format("94%012d", seq));
        emp.setStatus(1);
        emp.setCriadoEm(LocalDateTime.now());
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setCodigo("F-" + seq);
        fil.setNome("Filial " + tag);
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        EmpresaPlanoLicenca lic = new EmpresaPlanoLicenca();
        lic.setEmpresaId(emp.getIdEmpresa());
        lic.setTenantCode("ten-" + emp.getIdEmpresa());
        lic.setTenantName(emp.getNomeFantasia());
        lic.setSubscriptionTier("PREMIUM");
        lic.setFeaturesHabilitadas("BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        lic.setStatus("ATIVO");
        lic.setValidoAte(LocalDateTime.now().plusDays(30));
        lic.setUltimaValidacaoEm(LocalDateTime.now());
        lic.setGracePeriodHoras(72);
        lic.setContingenciaAte(LocalDateTime.now().plusDays(33));
        lic.setAtualizadoPor("TESTE");
        planoLicencaRepository.save(lic);

        Perfil perfil = perfilRepository.findByNome("DONO").orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome("DONO");
            p.setStatus(1);
            return perfilRepository.save(p);
        });

        Usuario user = new Usuario();
        user.setNome("Op " + tag);
        user.setLogin("op_" + tag.toLowerCase() + "_" + seq);
        user.setSenha("$2a$10$hashplaceholderparatestesunitarios000000000000000");
        user.setDataNascimento(LocalDate.of(1992, 2, 2));
        user.setStatus(1);
        user.setEmpresaId(emp.getIdEmpresa());
        user.setFilialId(fil.getIdFilial());
        user.setPerfil(perfil);
        user = usuarioRepository.save(user);

        Cliente cli = new Cliente();
        cli.setNomeRazao("Cliente " + tag + " " + seq);
        cli.setTelefone("1132221111");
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
        end.setLogradouro("Rua " + tag);
        end.setUf("SP");
        end.setNumero("10");
        end.setEmpresaId(emp.getIdEmpresa());
        end.setFilialId(fil.getIdFilial());

        Fornecedor forn = new Fornecedor();
        forn.setStatus(1);
        forn.setRazaoSocial("Fornecedor " + tag + " " + seq);
        forn.setNomeFantasia("Forn " + tag);
        forn.setCnpj(String.format("95%012d", seq));
        forn.setTelefone("1132223333");
        forn.setDataCadastro(LocalDateTime.now());
        forn.setEmpresaId(emp.getIdEmpresa());
        forn.setFilialId(fil.getIdFilial());
        forn.setEndereco(end);
        forn = fornecedorRepository.save(forn);

        Categoria cat = new Categoria();
        cat.setDescricao("Categoria " + tag);
        cat.setStatus(1);
        cat.setEmpresaId(emp.getIdEmpresa());
        cat.setFilialId(fil.getIdFilial());
        cat = categoriaRepository.save(cat);

        Produto prod = new Produto();
        prod.setDescricao("Produto " + tag + " " + seq);
        prod.setCusto(new BigDecimal("10.00"));
        prod.setValorVenda(new BigDecimal("25.00"));
        prod.setQuantidadeEstoque(new BigDecimal("50.0000"));
        prod.setEstoqueMinimo(BigDecimal.ONE);
        prod.setCodigoBarras("789" + String.format("%010d", seq));
        prod.setCodigoInterno("PAG-" + seq);
        prod.setStatus(1);
        prod.setEmpresaId(emp.getIdEmpresa());
        prod.setFilialId(fil.getIdFilial());
        prod.setCategoria(cat);
        prod.setFornecedor(forn);
        prod = produtoRepository.save(prod);

        Venda venda = new Venda();
        venda.setEmpresaId(emp.getIdEmpresa());
        venda.setFilialId(fil.getIdFilial());
        venda.setUsuario(user);
        venda.setCliente(cli);
        venda.setStatus(1);
        venda.setStatusOperacional(VendaStatus.FINALIZADA);
        venda.setNumeroVenda("VPAG-" + seq);
        venda.setValorTotal(new BigDecimal("25.00"));
        venda.setDesconto(BigDecimal.ZERO);
        venda.setDataVenda(LocalDateTime.now());
        vendaRepository.save(venda);

        NotaFiscalEntrada nf = new NotaFiscalEntrada();
        nf.setEmpresaId(emp.getIdEmpresa());
        nf.setFilialId(fil.getIdFilial());
        nf.setFornecedor(forn);
        nf.setNumero("NF" + seq);
        nf.setSerie("1");
        nf.setDataEmissao(LocalDateTime.now());
        nf.setDataEntrada(LocalDateTime.now());
        nf.setValorTotal(new BigDecimal("100.00"));
        nfRepository.save(nf);

        EstoqueMovimentacao estMov = new EstoqueMovimentacao();
        estMov.setEmpresaId(emp.getIdEmpresa());
        estMov.setFilialId(fil.getIdFilial());
        estMov.setProduto(prod);
        estMov.setTipo(TipoMovimentacaoEstoque.AJUSTE);
        estMov.setQuantidade(BigDecimal.TEN);
        estMov.setSaldoAnterior(new BigDecimal("40.0000"));
        estMov.setSaldoPosterior(new BigDecimal("50.0000"));
        estMov.setMotivo("Ajuste " + tag);
        estMov.setCriadoEm(LocalDateTime.now());
        estoqueMovimentacaoRepository.save(estMov);

        TipoDespesa td = new TipoDespesa();
        td.setNome("TipoDesp " + tag + " " + seq);
        td.setStatus(1);
        td.setEmpresaId(emp.getIdEmpresa());
        td.setFilialId(fil.getIdFilial());
        td = tipoDespesaRepository.save(td);

        Despesa desp = new Despesa();
        desp.setEmpresaId(emp.getIdEmpresa());
        desp.setFilialId(fil.getIdFilial());
        desp.setTipoDespesa(td);
        desp.setDescricao("Despesa " + tag);
        desp.setValor(new BigDecimal("30.00"));
        desp.setDataVencimento(LocalDate.now());
        desp.setStatus(1);
        despesaRepository.save(desp);

        ContaReceber cr = new ContaReceber();
        cr.setEmpresaId(emp.getIdEmpresa());
        cr.setFilialId(fil.getIdFilial());
        cr.setClienteId(cli.getIdCliente());
        cr.setDescricao("CR " + tag);
        cr.setValorBruto(new BigDecimal("25.00"));
        cr.setDesconto(BigDecimal.ZERO);
        cr.setValorLiquido(new BigDecimal("25.00"));
        cr.setValorPago(BigDecimal.ZERO);
        cr.setSaldo(new BigDecimal("25.00"));
        cr.setVencimento(LocalDate.now());
        cr.setStatus(FinanceiroStatus.ABERTO);
        cr.setCriadoEm(LocalDateTime.now());
        contaReceberRepository.save(cr);

        ContaPagar cp = new ContaPagar();
        cp.setEmpresaId(emp.getIdEmpresa());
        cp.setFilialId(fil.getIdFilial());
        cp.setFornecedorId(forn.getIdFornecedor());
        cp.setDescricao("CP " + tag);
        cp.setValor(new BigDecimal("45.00"));
        cp.setValorPago(BigDecimal.ZERO);
        cp.setSaldo(new BigDecimal("45.00"));
        cp.setVencimento(LocalDate.now());
        cp.setStatus(FinanceiroStatus.ABERTO);
        cp.setCriadoEm(LocalDateTime.now());
        contaPagarRepository.save(cp);

        CaixaSessao sessao = new CaixaSessao();
        sessao.setEmpresaId(emp.getIdEmpresa());
        sessao.setFilialId(fil.getIdFilial());
        sessao.setOperadorLogin(user.getLogin());
        sessao.setStatus(CaixaStatus.FECHADO);
        sessao.setSaldoInicial(new BigDecimal("100.00"));
        sessao.setTotalVendas(BigDecimal.ZERO);
        sessao.setTotalSuprimentos(BigDecimal.ZERO);
        sessao.setTotalSangrias(BigDecimal.ZERO);
        sessao.setAbertoEm(LocalDateTime.now());
        sessao = caixaSessaoRepository.save(sessao);

        CaixaMovimentacao cm = new CaixaMovimentacao();
        cm.setCaixaSessao(sessao);
        cm.setEmpresaId(emp.getIdEmpresa());
        cm.setFilialId(fil.getIdFilial());
        cm.setTipo("SUPRIMENTO");
        cm.setValor(new BigDecimal("50.00"));
        cm.setObservacao("Suprimento " + tag);
        cm.setOperadorLogin(user.getLogin());
        cm.setCriadoEm(LocalDateTime.now());
        caixaMovimentacaoRepository.save(cm);

        return new SeedCtx(emp.getIdEmpresa(), fil.getIdFilial(), user, prod);
    }

    private String bearerToken(SeedCtx ctx) {
        return "Bearer " + jwtTokenService.issueAccessToken(
                ctx.usuario().getIdUsuario(), ctx.usuario().getNome(), ctx.usuario().getLogin(),
                List.of("ROLE_DONO"), ctx.empresaId(), ctx.filialId(), Duration.ofMinutes(15));
    }
}
