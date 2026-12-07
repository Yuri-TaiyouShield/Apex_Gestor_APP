package com.apexgestor.estoque;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.AuditLog;
import Model.Categoria;
import Model.Empresa;
import Model.EstoqueMovimentacao;
import Model.Filial;
import Model.Perfil;
import Model.Produto;
import Model.TipoMovimentacaoEstoque;
import Model.Usuario;
import Repository.AuditLogRepository;
import Repository.CategoriaRepository;
import Repository.EmpresaRepository;
import Repository.EstoqueMovimentacaoRepository;
import Repository.FilialRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import Service.EstoqueMovimentacaoService;
import Service.FilialAccessGuardService;
import Service.JwtTokenService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:apex_arc07_estoque_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.datasource.hikari.maximum-pool-size=30",
                "apex.license.enforcement.enabled=false",
                "apex.security.rate-limit.enabled=false",
                "spring.flyway.enabled=true",
                "spring.jpa.hibernate.ddl-auto=validate",
                "apex.security.require-auth=true",
                "apex.jwt.secret=arc07-estoque-test-secret-with-32-chars"
        })
@ActiveProfiles("test")
@AutoConfigureMockMvc
class EstoquePerdaAvariaTransferenciaTests {

    private static final AtomicInteger SEQ = new AtomicInteger(100);

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private EstoqueMovimentacaoRepository movRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private EstoqueMovimentacaoService estoqueMovimentacaoService;
    @Autowired private FilialAccessGuardService filialAccessGuardService;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void perdaEAvariaValidamMotivoSaldoAuditoriaEEstornoLimpo() throws Exception {
        TenantContextFixture t = criarTenantComDuasFiliais("PERDA");
        Produto prod = criarProduto(t.empresa.getIdEmpresa(), t.filial1.getIdFilial(), t.categoria,
                "SKU-PERDA-1", "7899000111222", new BigDecimal("20.0000"), new BigDecimal("15.0000"));
        String token = token(t.gerente, "ROLE_GERENTE");

        // Motivo vazio ou curto (< 5 chars) rejeitado com 400
        mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prod.getIdProduto(),
                                "tipo", "PERDA",
                                "quantidade", new BigDecimal("2.0000"),
                                "motivo", "   "))))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/estoque/movimentacoes")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prod.getIdProduto(),
                                "tipo", "AVARIA",
                                "quantidade", new BigDecimal("2.0000"),
                                "motivo", "abc"))))
                .andExpect(status().isBadRequest());

        // PERDA valida debita estoque e grava auditoria ESTOQUE_PERDA
        MvcResult perdaRes = mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prod.getIdProduto(),
                                "tipo", "PERDA",
                                "quantidade", new BigDecimal("3.0000"),
                                "motivo", "Vencimento de lote no deposito"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("PERDA"))
                .andExpect(jsonPath("$.saldoAnterior").value(20.0))
                .andExpect(jsonPath("$.saldoPosterior").value(17.0))
                .andReturn();
        long perdaId = json.readTree(perdaRes.getResponse().getContentAsString()).get("idMovimentacao").asLong();

        // AVARIA valida via /api/v1 debita estoque e grava auditoria ESTOQUE_AVARIA
        mvc.perform(post("/api/v1/estoque/movimentacoes")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prod.getIdProduto(),
                                "tipo", "AVARIA",
                                "quantidade", new BigDecimal("2.0000"),
                                "motivo", "Embalagem rompida no manuseio"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("AVARIA"))
                .andExpect(jsonPath("$.saldoAnterior").value(17.0))
                .andExpect(jsonPath("$.saldoPosterior").value(15.0));

        // Estoque insuficiente rejeitado sem alterar saldo
        mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prod.getIdProduto(),
                                "tipo", "PERDA",
                                "quantidade", new BigDecimal("50.0000"),
                                "motivo", "Tentativa acima do saldo disponivel"))))
                .andExpect(status().isBadRequest());

        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("15.0000");

        List<AuditLog> audits = auditLogRepository.findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(
                t.empresa.getIdEmpresa(), t.filial1.getIdFilial());
        assertThat(audits.stream().map(AuditLog::getAcao))
                .contains("ESTOQUE_PERDA", "ESTOQUE_AVARIA");

        // Estorno da PERDA restaura saldo exato e bloqueia segundo estorno (409 Conflict)
        mvc.perform(post("/api/v1/estoque/movimentacoes/{id}/estornar", perdaId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Lote localizado em outra prateleira"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("ESTORNO_MOVIMENTACAO"))
                .andExpect(jsonPath("$.movimentacaoRelacionadaId").value(perdaId))
                .andExpect(jsonPath("$.saldoPosterior").value(18.0));

        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("18.0000");

        EstoqueMovimentacao perdaAtualizada = movRepository.findById(perdaId).orElseThrow();
        assertThat(perdaAtualizada.isEstornada()).isTrue();
        assertThat(perdaAtualizada.getEstornadaEm()).isNotNull();
        assertThat(perdaAtualizada.getEstornadaPorUsuarioId()).isEqualTo(t.gerente.getIdUsuario());

        mvc.perform(post("/api/estoque/movimentacoes/{id}/estornar", perdaId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Tentativa de estorno duplicado"))))
                .andExpect(status().isConflict());
    }

    @Test
    void transferenciaAtomicaAtualizaCustoMedioRejeitaInvalidosEEstornaDuasPernas() throws Exception {
        TenantContextFixture t = criarTenantComDuasFiliais("TRANSF");
        TenantContextFixture outroTenant = criarTenantComDuasFiliais("OUTRO");

        Produto prodOrigem = criarProduto(t.empresa.getIdEmpresa(), t.filial1.getIdFilial(), t.categoria,
                "SKU-TR-1", "7899111222333", new BigDecimal("20.0000"), new BigDecimal("35.0000"));
        Produto prodDestino = criarProduto(t.empresa.getIdEmpresa(), t.filial2.getIdFilial(), t.categoria,
                "SKU-TR-1", "7899111222333", new BigDecimal("10.0000"), new BigDecimal("20.0000"));

        String gerenteToken = token(t.gerente, "ROLE_GERENTE");

        // 1. Usuario sem permissao na filial destino recebe 403
        mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prodOrigem.getIdProduto(),
                                "tipo", "TRANSFERENCIA",
                                "quantidade", new BigDecimal("5.0000"),
                                "filialDestinoId", t.filial2.getIdFilial(),
                                "motivo", "Transferencia sem permissao destino"))))
                .andExpect(status().isForbidden());

        // Concede acesso a filial 2 para o gerente
        filialAccessGuardService.concederAcessoFilial(
                t.gerente.getIdUsuario(), t.empresa.getIdEmpresa(), t.filial2.getIdFilial());

        // 2. Mesma filial rejeitada (400)
        mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prodOrigem.getIdProduto(),
                                "tipo", "TRANSFERENCIA",
                                "quantidade", new BigDecimal("5.0000"),
                                "filialDestinoId", t.filial1.getIdFilial(),
                                "motivo", "Mesma filial invalida"))))
                .andExpect(status().isBadRequest());

        // 3. Cross-tenant filial destino rejeitada (404)
        mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prodOrigem.getIdProduto(),
                                "tipo", "TRANSFERENCIA",
                                "quantidade", new BigDecimal("5.0000"),
                                "filialDestinoId", outroTenant.filial1.getIdFilial(),
                                "motivo", "Tentativa cross-tenant"))))
                .andExpect(status().isNotFound());

        // 4. Tipo interno manual TRANSFERENCIA_ENTRADA ou ESTORNO_MOVIMENTACAO bloqueado (400)
        mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prodOrigem.getIdProduto(),
                                "tipo", "TRANSFERENCIA_ENTRADA",
                                "quantidade", new BigDecimal("2.0000"),
                                "motivo", "Tentativa interna manual"))))
                .andExpect(status().isBadRequest());

        // 5. Saldo insuficiente faz rollback completo (origem e destino intactos)
        mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prodOrigem.getIdProduto(),
                                "tipo", "TRANSFERENCIA",
                                "quantidade", new BigDecimal("99.0000"),
                                "filialDestinoId", t.filial2.getIdFilial(),
                                "motivo", "Saldo insuficiente rollback"))))
                .andExpect(status().isBadRequest());

        assertThat(produtoRepository.findById(prodOrigem.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("20.0000");
        assertThat(produtoRepository.findById(prodDestino.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("10.0000");
        assertThat(produtoRepository.findById(prodDestino.getIdProduto()).orElseThrow().getCusto())
                .isEqualByComparingTo("20.0000");

        // 6. Transferencia valida de 5.0000 unidades (custo origem 35.0000 -> destino (10*20 + 5*35)/15 = 25.0000)
        MvcResult trRes = mvc.perform(post("/api/estoque/movimentacoes")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "produtoId", prodOrigem.getIdProduto(),
                                "tipo", "TRANSFERENCIA",
                                "quantidade", new BigDecimal("5.0000"),
                                "filialDestinoId", t.filial2.getIdFilial(),
                                "motivo", "Reposicao filial 2"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("TRANSFERENCIA"))
                .andExpect(jsonPath("$.filialDestinoId").value(t.filial2.getIdFilial()))
                .andExpect(jsonPath("$.produtoDestinoId").value(prodDestino.getIdProduto()))
                .andExpect(jsonPath("$.movimentacaoRelacionadaId").isNumber())
                .andExpect(jsonPath("$.saldoPosterior").value(15.0))
                .andReturn();

        JsonNode trJson = json.readTree(trRes.getResponse().getContentAsString());
        long legSaidaId = trJson.get("idMovimentacao").asLong();
        long legEntradaId = trJson.get("movimentacaoRelacionadaId").asLong();

        Produto origDepois = produtoRepository.findById(prodOrigem.getIdProduto()).orElseThrow();
        Produto destDepois = produtoRepository.findById(prodDestino.getIdProduto()).orElseThrow();
        assertThat(origDepois.getQuantidadeEstoque()).isEqualByComparingTo("15.0000");
        assertThat(destDepois.getQuantidadeEstoque()).isEqualByComparingTo("15.0000");
        assertThat(destDepois.getCusto()).isEqualByComparingTo("25.0000");

        EstoqueMovimentacao legEntrada = movRepository.findById(legEntradaId).orElseThrow();
        assertThat(legEntrada.getTipo()).isEqualTo(TipoMovimentacaoEstoque.TRANSFERENCIA_ENTRADA);
        assertThat(legEntrada.getFilialId()).isEqualTo(t.filial2.getIdFilial());
        assertThat(legEntrada.getMovimentacaoRelacionadaId()).isEqualTo(legSaidaId);
        assertThat(legEntrada.getCustoMedioAnterior()).isEqualByComparingTo("20.0000");
        assertThat(legEntrada.getCustoMedioPosterior()).isEqualByComparingTo("25.0000");

        // 7. Se destino consumir todo estoque abaixo da quantidade transferida, estorno e bloqueado
        estoqueMovimentacaoService.aplicar(
                prodDestino.getIdProduto(), TipoMovimentacaoEstoque.SAIDA,
                new BigDecimal("12.0000"), null, "Ajuste", null,
                "Consumo temporario no destino", t.empresa.getIdEmpresa(), t.filial2.getIdFilial(), t.gerente.getIdUsuario());

        mvc.perform(post("/api/estoque/movimentacoes/{id}/estornar", legSaidaId)
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Tentativa com saldo destino insuficiente"))))
                .andExpect(status().isBadRequest());

        assertThat(movRepository.findById(legSaidaId).orElseThrow().isEstornada()).isFalse();
        assertThat(movRepository.findById(legEntradaId).orElseThrow().isEstornada()).isFalse();

        // Repoe saldo no destino e efetua estorno completo das 2 pernas
        estoqueMovimentacaoService.aplicar(
                prodDestino.getIdProduto(), TipoMovimentacaoEstoque.ENTRADA,
                new BigDecimal("12.0000"), null, "Ajuste", null,
                "Reposicao antes do estorno", t.empresa.getIdEmpresa(), t.filial2.getIdFilial(), t.gerente.getIdUsuario());

        mvc.perform(post("/api/estoque/movimentacoes/{id}/estornar", legSaidaId)
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Estorno integral da transferencia entre filiais"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("ESTORNO_MOVIMENTACAO"))
                .andExpect(jsonPath("$.saldoPosterior").value(20.0));

        assertThat(produtoRepository.findById(prodOrigem.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("20.0000");
        assertThat(produtoRepository.findById(prodDestino.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("10.0000");
        assertThat(movRepository.findById(legSaidaId).orElseThrow().isEstornada()).isTrue();
        assertThat(movRepository.findById(legEntradaId).orElseThrow().isEstornada()).isTrue();

        // Duplo estorno (na perna origem OU na perna destino) bloqueado com 409 Conflict
        mvc.perform(post("/api/estoque/movimentacoes/{id}/estornar", legSaidaId)
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Duplo estorno origem"))))
                .andExpect(status().isConflict());

        String tokenFilial2 = jwtTokenService.issueAccessToken(
                t.gerente.getIdUsuario(), t.gerente.getNome(), t.gerente.getLogin(),
                List.of("ROLE_GERENTE"), t.empresa.getIdEmpresa(), t.filial2.getIdFilial(), Duration.ofMinutes(15));
        mvc.perform(post("/api/estoque/movimentacoes/{id}/estornar", legEntradaId)
                        .header("Authorization", bearer(tokenFilial2))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Duplo estorno destino"))))
                .andExpect(status().isConflict());
    }

    @Test
    void transferenciasConcorrentesBidirecionaisABvsBA_zeroDeadlocksEConservacaoExataDeEstoque() throws Exception {
        TenantContextFixture t = criarTenantComDuasFiliais("CONCTR");
        filialAccessGuardService.concederAcessoFilial(
                t.gerente.getIdUsuario(), t.empresa.getIdEmpresa(), t.filial1.getIdFilial());
        filialAccessGuardService.concederAcessoFilial(
                t.gerente.getIdUsuario(), t.empresa.getIdEmpresa(), t.filial2.getIdFilial());

        Produto prodA = criarProduto(t.empresa.getIdEmpresa(), t.filial1.getIdFilial(), t.categoria,
                "SKU-CONC-1", "7899222333444", new BigDecimal("100.0000"), new BigDecimal("10.0000"));
        Produto prodB = criarProduto(t.empresa.getIdEmpresa(), t.filial2.getIdFilial(), t.categoria,
                "SKU-CONC-1", "7899222333444", new BigDecimal("100.0000"), new BigDecimal("10.0000"));
        assertThat(prodA.getIdProduto()).isLessThan(prodB.getIdProduto());

        String tokenF1 = token(t.gerente, "ROLE_GERENTE");
        String tokenF2 = jwtTokenService.issueAccessToken(
                t.gerente.getIdUsuario(), t.gerente.getNome(), t.gerente.getLogin(),
                List.of("ROLE_GERENTE"), t.empresa.getIdEmpresa(), t.filial2.getIdFilial(), Duration.ofMinutes(15));

        int totalThreads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < totalThreads; i++) {
                final boolean aToB = (i % 2 == 0);
                final int idx = i;
                Callable<Integer> task = () -> {
                    ready.countDown();
                    assertThat(start.await(15, TimeUnit.SECONDS)).isTrue();
                    String body = json.writeValueAsString(Map.of(
                            "produtoId", aToB ? prodA.getIdProduto() : prodB.getIdProduto(),
                            "tipo", "TRANSFERENCIA",
                            "quantidade", new BigDecimal("2.5000"),
                            "filialDestinoId", aToB ? t.filial2.getIdFilial() : t.filial1.getIdFilial(),
                            "produtoDestinoId", aToB ? prodB.getIdProduto() : prodA.getIdProduto(),
                            "motivo", "Stress bidirecional #" + idx));
                    return mvc.perform(post("/api/estoque/movimentacoes")
                                    .header("Authorization", bearer(aToB ? tokenF1 : tokenF2))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                            .andReturn().getResponse().getStatus();
                };
                futures.add(pool.submit(task));
            }
            assertThat(ready.await(15, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Integer> statuses = new ArrayList<>(totalThreads);
            for (Future<Integer> future : futures) {
                statuses.add(future.get(45, TimeUnit.SECONDS));
            }
            assertThat(statuses).hasSize(totalThreads).allMatch(status -> status == 201);
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }

        BigDecimal saldoFinalA = produtoRepository.findById(prodA.getIdProduto()).orElseThrow().getQuantidadeEstoque();
        BigDecimal saldoFinalB = produtoRepository.findById(prodB.getIdProduto()).orElseThrow().getQuantidadeEstoque();
        assertThat(saldoFinalA.add(saldoFinalB)).isEqualByComparingTo("200.0000");
        assertThat(saldoFinalA).isEqualByComparingTo("100.0000");
        assertThat(saldoFinalB).isEqualByComparingTo("100.0000");
    }

    private TenantContextFixture criarTenantComDuasFiliais(String prefix) {
        int seq = SEQ.incrementAndGet();
        String tag = prefix + "_" + seq + "_" + UUID.randomUUID().toString().substring(0, 5);
        String cnpjBase = String.format("%08d", 30000000 + seq);

        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa " + tag);
        emp.setNomeFantasia("Fantasia " + tag);
        emp.setCnpj(cnpjBase + "000181");
        emp.setStatus(1);
        emp = empresaRepository.save(emp);

        Filial f1 = new Filial();
        f1.setEmpresa(emp);
        f1.setNome("Matriz " + tag);
        f1.setCodigo("F1-" + seq);
        f1.setCnpj(cnpjBase + "000181");
        f1.setMatriz(true);
        f1.setStatus(1);
        f1 = filialRepository.save(f1);

        Filial f2 = new Filial();
        f2.setEmpresa(emp);
        f2.setNome("Filial 2 " + tag);
        f2.setCodigo("F2-" + seq);
        f2.setCnpj(cnpjBase + "000262");
        f2.setMatriz(false);
        f2.setStatus(1);
        f2 = filialRepository.save(f2);

        Perfil perfilGerente = perfilRepository.findByNome("GERENTE").orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome("GERENTE");
            p.setStatus(1);
            return perfilRepository.save(p);
        });

        Usuario gerente = new Usuario();
        gerente.setLogin(("ger_" + tag).toLowerCase());
        gerente.setNome("Gerente " + tag);
        gerente.setSenha(passwordEncoder.encode("apex_test_only_pwd"));
        gerente.setDataNascimento(LocalDate.of(1990, 5, 10));
        gerente.setStatus(1);
        gerente.setEmpresaId(emp.getIdEmpresa());
        gerente.setFilialId(f1.getIdFilial());
        gerente.setPerfil(perfilGerente);
        gerente = usuarioRepository.save(gerente);

        Categoria cat = new Categoria();
        cat.setDescricao("Geral " + seq);
        cat.setEmpresaId(emp.getIdEmpresa());
        cat.setFilialId(f1.getIdFilial());
        cat.setStatus(1);
        cat = categoriaRepository.save(cat);

        return new TenantContextFixture(emp, f1, f2, gerente, cat);
    }

    private Produto criarProduto(
            Long empresaId,
            Long filialId,
            Categoria categoria,
            String codigoInterno,
            String codigoBarras,
            BigDecimal estoque,
            BigDecimal custo) {
        Produto p = new Produto();
        p.setDescricao("Produto " + codigoInterno + " F" + filialId);
        p.setCodigoInterno(codigoInterno);
        p.setCodigoBarras(codigoBarras);
        p.setCusto(custo);
        p.setValorVenda(custo.multiply(new BigDecimal("1.80")));
        p.setQuantidadeEstoque(estoque);
        p.setQuantidadeReservada(BigDecimal.ZERO);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setUnidadeMedida("KG");
        p.setUnidadeCompra("KG");
        p.setUnidadeVenda("KG");
        p.setFatorConversaoCompra(BigDecimal.ONE);
        p.setPermiteVendaFracionada(true);
        p.setCasasDecimaisQuantidade(4);
        p.setStatus(1);
        p.setEmpresaId(empresaId);
        p.setFilialId(filialId);
        p.setCategoria(categoria);
        return produtoRepository.save(p);
    }

    private String token(Usuario user, String role) {
        return jwtTokenService.issueAccessToken(
                user.getIdUsuario(),
                user.getNome(),
                user.getLogin(),
                List.of(role),
                user.getEmpresaId(),
                user.getFilialId(),
                Duration.ofMinutes(15));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private record TenantContextFixture(
            Empresa empresa,
            Filial filial1,
            Filial filial2,
            Usuario gerente,
            Categoria categoria) {
    }
}
