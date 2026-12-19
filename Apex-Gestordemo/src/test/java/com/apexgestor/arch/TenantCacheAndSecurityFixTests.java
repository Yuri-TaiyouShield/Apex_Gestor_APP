package com.apexgestor.arch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import DTO.CentroCustoRequestDTO;
import DTO.ConciliacaoManualRequestDTO;
import DTO.ContaFinanceiraRequestDTO;
import DTO.ContaFinanceiraResponseDTO;
import DTO.CriarForecastRequestDTO;
import DTO.CriarOrcamentoRequestDTO;
import DTO.ImportacaoExtratoRequestDTO;
import DTO.OrcamentoDetalheResponseDTO;
import DTO.OrcamentoItemInputDTO;
import DTO.ParametroInteligenciaAdministrativaDTO;
import Model.Categoria;
import Model.CentroCusto;
import Model.ConciliacaoFinanceiraItem;
import Model.Despesa;
import Model.Empresa;
import Model.Filial;
import Model.FormaPagamento;
import Model.GrupoProduto;
import Model.MetodoForecast;
import Model.PlanoContasGerencial;
import Model.StatusConciliacaoFinanceira;
import Model.TipoCentroCusto;
import Model.TipoCenarioForecast;
import Model.TipoContaFinanceira;
import Model.TipoDespesa;
import Model.TipoPeriodicidadeOrcamento;
import Repository.CategoriaRepository;
import Repository.CentroCustoRepository;
import Repository.ConciliacaoFinanceiraItemRepository;
import Repository.DespesaRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.FormaPagamentoRepository;
import Repository.GrupoProdutoRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.TipoDespesaRepository;
import Service.CategoriaService;
import Service.CentroCustoService;
import Service.DreGerencialService;
import Service.DreGerencialService.FiltroDreRequest;
import Service.FluxoCaixaService;
import Service.ForecastEstrategicoService;
import Service.FormaPagamentoService;
import Service.GrupoProdutoService;
import Service.OrcamentoEmpresarialService;
import Service.PlanoContasService;
import com.apexgestor.financeiro.indicadores.BalancoParametroService;
import com.apexgestor.shared.cache.CacheConfig;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.security.access.AccessDeniedException;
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
class TenantCacheAndSecurityFixTests {

    private static final AtomicLong SEQ = new AtomicLong(95000L);

    @Autowired private CacheManager cacheManager;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private CategoriaService categoriaService;
    @Autowired private FormaPagamentoRepository formaPagamentoRepository;
    @Autowired private FormaPagamentoService formaPagamentoService;
    @Autowired private GrupoProdutoRepository grupoProdutoRepository;
    @Autowired private GrupoProdutoService grupoProdutoService;
    @Autowired private PlanoContasService planoContasService;
    @Autowired private PlanoContasGerencialRepository planoContasRepository;
    @Autowired private CentroCustoService centroCustoService;
    @Autowired private CentroCustoRepository centroCustoRepository;
    @Autowired private BalancoParametroService balancoParametroService;
    @Autowired private OrcamentoEmpresarialService orcamentoService;
    @Autowired private ForecastEstrategicoService forecastService;
    @Autowired private FluxoCaixaService fluxoCaixaService;
    @Autowired private DreGerencialService dreGerencialService;
    @Autowired private TipoDespesaRepository tipoDespesaRepository;
    @Autowired private DespesaRepository despesaRepository;
    @Autowired private ConciliacaoFinanceiraItemRepository conciliacaoRepository;

    @Test
    void tenantScopedCacheHitsEvictsOnMutationAndPreventsCrossTenantBleed() {
        TenantIds tA = seedEmpresaFilial("CACHE-A");
        TenantIds tB = seedEmpresaFilial("CACHE-B");

        Cache configCache = cacheManager.getCache(CacheConfig.CACHE_CONFIG_EMPRESA);
        assertThat(configCache).isNotNull();
        configCache.clear();

        // 1. CategoriaService: popula cache de Tenant A e Tenant B com chaves isoladas
        Categoria catA = new Categoria();
        catA.setDescricao("Cat Cache A");
        categoriaService.salvar(catA, tA.empresaId(), tA.filialId());

        Categoria catB = new Categoria();
        catB.setDescricao("Cat Cache B");
        categoriaService.salvar(catB, tB.empresaId(), tB.filialId());

        List<Categoria> firstA = categoriaService.listarTodos(tA.empresaId(), tA.filialId());
        List<Categoria> firstB = categoriaService.listarTodos(tB.empresaId(), tB.filialId());
        assertThat(firstA).extracting(Categoria::getDescricao).contains("Cat Cache A").doesNotContain("Cat Cache B");
        assertThat(firstB).extracting(Categoria::getDescricao).contains("Cat Cache B").doesNotContain("Cat Cache A");

        String keyA = CacheConfig.tenantKey(tA.empresaId(), tA.filialId(), "categorias");
        assertThat(configCache.get(keyA)).isNotNull();

        // Insere diretamente no DB sem passar pelo Service: segunda chamada deve ler do cache (sem ver Cat Direta)
        Categoria catDireta = new Categoria();
        catDireta.setDescricao("Cat Direta DB");
        catDireta.setStatus(1);
        catDireta.setEmpresaId(tA.empresaId());
        catDireta.setFilialId(tA.filialId());
        categoriaRepository.save(catDireta);

        List<Categoria> cachedA = categoriaService.listarTodos(tA.empresaId(), tA.filialId());
        assertThat(cachedA).extracting(Categoria::getDescricao).doesNotContain("Cat Direta DB");

        // Mutacao pelo Service evicta apenas Tenant A e reflete nova entrada na leitura seguinte
        Categoria catA2 = new Categoria();
        catA2.setDescricao("Cat Cache A2");
        categoriaService.salvar(catA2, tA.empresaId(), tA.filialId());
        List<Categoria> refreshedA = categoriaService.listarTodos(tA.empresaId(), tA.filialId());
        assertThat(refreshedA).extracting(Categoria::getDescricao)
                .contains("Cat Cache A", "Cat Direta DB", "Cat Cache A2");

        // 2. FormaPagamentoService & GrupoProdutoService cache + eviction
        FormaPagamento fpA = new FormaPagamento();
        fpA.setNome("PIX Cache A");
        fpA.setDescricao("PIX");
        fpA.setTipoPagamento(2);
        formaPagamentoService.salvar(fpA, tA.empresaId(), tA.filialId());
        assertThat(formaPagamentoService.listarTodos(tA.empresaId(), tA.filialId()))
                .extracting(FormaPagamento::getNome).contains("PIX Cache A");
        assertThat(formaPagamentoService.listarTodos(tB.empresaId(), tB.filialId()))
                .extracting(FormaPagamento::getNome).doesNotContain("PIX Cache A");

        GrupoProduto gpA = new GrupoProduto();
        gpA.setNome("Grupo Cache A");
        grupoProdutoService.salvar(gpA, tA.empresaId(), tA.filialId());
        assertThat(grupoProdutoService.listarTodos(tA.empresaId(), tA.filialId()))
                .extracting(GrupoProduto::getNome).contains("Grupo Cache A");
        assertThat(grupoProdutoService.listarTodos(tB.empresaId(), tB.filialId()))
                .extracting(GrupoProduto::getNome).doesNotContain("Grupo Cache A");

        // 3. BalancoParametroService cache + eviction por tenant
        ParametroInteligenciaAdministrativaDTO pA = balancoParametroService.consultarParametros(tA.empresaId(), tA.filialId());
        assertThat(pA).isNotNull();
        ParametroInteligenciaAdministrativaDTO updateA = new ParametroInteligenciaAdministrativaDTO(
                null, tA.empresaId(), tA.filialId(), "SERVICOS", new BigDecimal("5.5000"),
                null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null);
        balancoParametroService.salvarParametros(updateA, tA.empresaId(), tA.filialId(), null);
        assertThat(balancoParametroService.consultarParametros(tA.empresaId(), tA.filialId()).segmentoNegocio())
                .isEqualTo("SERVICOS");
        assertThat(balancoParametroService.consultarParametros(tB.empresaId(), tB.filialId()).segmentoNegocio())
                .isNotEqualTo("SERVICOS");

        // 4. PlanoContasService & CentroCustoService cache
        planoContasService.inicializarPadrao(tA.empresaId(), tA.filialId(), null);
        assertThat(planoContasService.listar(true, null, null, tA.empresaId(), tA.filialId())).isNotEmpty();
        assertThat(centroCustoService.listar(true, null, tA.empresaId(), tA.filialId())).isNotEmpty();
    }

    @Test
    void csvFormulaInjectionNeutralizedAndP2SecurityFixesEnforced() {
        TenantIds tA = seedEmpresaFilial("SEC-A");
        TenantIds tB = seedEmpresaFilial("SEC-B");
        planoContasService.inicializarPadrao(tA.empresaId(), tA.filialId(), null);

        // Segunda filial da mesma empresa A para testar isolamento de filial em Orcamento nao-multifilial
        Empresa empA = empresaRepository.findById(tA.empresaId()).orElseThrow();
        Filial filialA2 = new Filial();
        filialA2.setEmpresa(empA);
        filialA2.setCodigo("FA2-" + SEQ.incrementAndGet());
        filialA2.setNome("Filial A2");
        filialA2.setStatus(1);
        filialA2 = filialRepository.save(filialA2);

        CentroCusto ccFilialA2 = centroCustoRepository.save(buildCentroCusto(tA.empresaId(), filialA2.getIdFilial(), "CC-A2"));
        PlanoContasGerencial conta101 = planoContasRepository
                .findByCodigoAndEmpresaIdAndFilialId("1.01", tA.empresaId(), tA.filialId())
                .orElseThrow();
        YearMonth ym = YearMonth.now();

        // P2 #1: Orcamento nao-multifilial deve rejeitar centro de custo de outra filial da mesma empresa
        CriarOrcamentoRequestDTO orcCrossFilial = new CriarOrcamentoRequestDTO(
                "ORC-SEC-" + SEQ.incrementAndGet(),
                "Orcamento Teste Filial",
                null,
                TipoPeriodicidadeOrcamento.MENSAL,
                ym.getYear(),
                ym.getMonthValue(),
                false,
                ccFilialA2.getIdCentroCusto(),
                false,
                null,
                List.of(new OrcamentoItemInputDTO(conta101.getIdPlanoConta(), null, null,
                        ym.toString(), new BigDecimal("1000.00"), null)),
                null);
        assertThatThrownBy(() -> orcamentoService.criarOrcamento(
                orcCrossFilial, null, tA.empresaId(), tA.filialId(), null))
                .isInstanceOfAny(AccessDeniedException.class, IllegalArgumentException.class);

        // P2 #2: Orcamento + DRE CSV export neutralizam formulas =, +, -, @
        CriarOrcamentoRequestDTO orcFormula = new CriarOrcamentoRequestDTO(
                "ORC-CSV-" + SEQ.incrementAndGet(),
                "=SUM(1+1)",
                null,
                TipoPeriodicidadeOrcamento.MENSAL,
                ym.getYear(),
                ym.getMonthValue(),
                false,
                null,
                false,
                null,
                List.of(new OrcamentoItemInputDTO(conta101.getIdPlanoConta(), null, null,
                        ym.toString(), new BigDecimal("1200.00"), "@HYPERLINK(\"http://evil\")")),
                null);
        OrcamentoDetalheResponseDTO criado = orcamentoService.criarOrcamento(
                orcFormula, null, tA.empresaId(), tA.filialId(), null);
        String nomeContaOriginal = conta101.getNome();
        try {
            conta101.setNome("=SUM(1+1)");
            conta101 = planoContasRepository.save(conta101);
            String orcCsv = orcamentoService.exportarCsv(
                    criado.orcamento().idOrcamento(), criado.versaoSelecionada().idOrcamentoVersao(),
                    null, false, null, tA.empresaId(), tA.filialId(), null);
            assertThat(orcCsv).contains("1.01;'=SUM(1+1)");
            assertThat(orcCsv).doesNotContain(";=SUM(1+1)");
        } finally {
            conta101.setNome(nomeContaOriginal);
            planoContasRepository.save(conta101);
        }

        // DRE CSV export neutraliza nome de filial iniciando com formula perigosa (+CMD)
        Filial fil = filialRepository.findById(tA.filialId()).orElseThrow();
        String nomeOriginal = fil.getNome();
        try {
            fil.setNome("+CMD|' /C calc'!A0");
            filialRepository.save(fil);
            String dreCsv = dreGerencialService.exportarCsv(
                    new FiltroDreRequest("MENSAL", ym.toString(), null, null, null,
                            null, null, false, null, null, null, null, null, false),
                    tA.empresaId(), tA.filialId(), null);
            assertThat(dreCsv).contains("'+CMD|");
            assertThat(dreCsv).doesNotContain(";+CMD|");
        } finally {
            fil.setNome(nomeOriginal);
            filialRepository.save(fil);
        }

        // P2 #3: Forecast exigir orcamentoReferenciaId quando versaoOrcamentoRefId for informada
        CriarForecastRequestDTO forecastOrfao = new CriarForecastRequestDTO(
                "FC-SEC-" + SEQ.incrementAndGet(),
                "Forecast Orfao",
                null,
                ym.getYear(),
                ym.toString(),
                6,
                TipoCenarioForecast.REALISTA,
                MetodoForecast.CRESCIMENTO_PARAMETRIZADO,
                6,
                false,
                true,
                null,
                null,
                null,
                999L, // versaoOrcamentoRefId sem orcamentoReferenciaId
                null,
                List.of(),
                null,
                null);
        assertThatThrownBy(() -> forecastService.criar(forecastOrfao, null, tA.empresaId(), tA.filialId(), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("orcamentoReferenciaId");

        // P2 #4: FluxoCaixa conciliarManualmente valida posse tenant de documentoOrigemId
        ContaFinanceiraResponseDTO cfA = fluxoCaixaService.criarConta(
                new ContaFinanceiraRequestDTO("CF-" + SEQ.incrementAndGet(), "Conta Sec", TipoContaFinanceira.CAIXA_FISICO,
                        null, null, null, null, BigDecimal.ZERO, LocalDate.now(), true, true),
                tA.empresaId(), tA.filialId(), null);
        fluxoCaixaService.importarExtratoConciliacao(
                new ImportacaoExtratoRequestDTO(cfA.idContaFinanceira(), "BANCARIA", "MANUAL", null,
                        List.of(new ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO(
                                "EXT-1", LocalDate.now(), "Pagamento extrato", new BigDecimal("75.00"), "DEBITO"))),
                tA.empresaId(), tA.filialId(), null);
        ConciliacaoFinanceiraItem itemA = conciliacaoRepository
                .findByEmpresaIdAndFilialIdOrderByDataExtratoDescIdConciliacaoItemDesc(tA.empresaId(), tA.filialId())
                .getFirst();

        Despesa despesaTenantB = criarDespesa(tB);
        ConciliacaoManualRequestDTO idorAttempt = new ConciliacaoManualRequestDTO(
                itemA.getIdConciliacaoItem(),
                null,
                "DESPESA",
                despesaTenantB.getIdDespesa(),
                StatusConciliacaoFinanceira.CONCILIADO_MANUAL,
                "Tentativa cross-tenant");
        assertThatThrownBy(() -> fluxoCaixaService.conciliarManualmente(idorAttempt, tA.empresaId(), tA.filialId(), null))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private record TenantIds(Long empresaId, Long filialId) {
    }

    private TenantIds seedEmpresaFilial(String tag) {
        long seq = SEQ.incrementAndGet();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa " + tag + " " + seq);
        emp.setNomeFantasia(tag + " " + seq);
        emp.setCnpj(String.format("96%012d", seq));
        emp.setStatus(1);
        emp.setCriadoEm(LocalDateTime.now());
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setCodigo("F-" + seq);
        fil.setNome("Filial " + tag);
        fil.setStatus(1);
        fil = filialRepository.save(fil);
        return new TenantIds(emp.getIdEmpresa(), fil.getIdFilial());
    }

    private CentroCusto buildCentroCusto(Long empresaId, Long filialId, String codigo) {
        CentroCusto cc = new CentroCusto();
        cc.setEmpresaId(empresaId);
        cc.setFilialId(filialId);
        cc.setCodigo(codigo + "-" + SEQ.incrementAndGet());
        cc.setNome("Centro " + codigo);
        cc.setTipoOperacional(TipoCentroCusto.ADMINISTRATIVO);
        cc.setAtivo(true);
        return cc;
    }

    private Despesa criarDespesa(TenantIds t) {
        TipoDespesa td = new TipoDespesa();
        td.setNome("TipoDesp Sec " + SEQ.incrementAndGet());
        td.setStatus(1);
        td.setEmpresaId(t.empresaId());
        td.setFilialId(t.filialId());
        td = tipoDespesaRepository.save(td);

        Despesa d = new Despesa();
        d.setEmpresaId(t.empresaId());
        d.setFilialId(t.filialId());
        d.setTipoDespesa(td);
        d.setDescricao("Despesa Sec B");
        d.setValor(new BigDecimal("75.00"));
        d.setDataVencimento(LocalDate.now());
        d.setStatus(1);
        return despesaRepository.save(d);
    }
}
