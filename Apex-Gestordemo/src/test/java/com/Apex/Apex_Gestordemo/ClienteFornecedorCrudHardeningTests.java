package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Categoria;
import Model.Cliente;
import Model.Endereco;
import Model.Fornecedor;
import Model.Produto;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.EnderecoRepository;
import Repository.FornecedorRepository;
import Repository.ProdutoRepository;
import Service.JwtTokenService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:apex_cliente_hardening_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "apex.license.enforcement.enabled=false",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ClienteFornecedorCrudHardeningTests {

    private static final AtomicLong SEQ = new AtomicLong(71000L);

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private FornecedorRepository fornecedorRepository;
    @Autowired private EnderecoRepository enderecoRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProdutoRepository produtoRepository;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void desativaEReativaClientePreservandoVisibilidadeEBloqueiaClienteAnonimizado() throws Exception {
        long empresaId = SEQ.incrementAndGet();
        long filialId = 1L;
        String donoTok = token(empresaId, "dono_" + empresaId, "ROLE_DONO", empresaId, filialId);

        Cliente ativo = criarCliente(empresaId, filialId, "Maria Clara", doc11());
        Cliente anonimizado = criarCliente(empresaId, filialId, "Titular anonimizado X", doc11());
        anonimizado.setStatus(0);
        anonimizado.setDeletedAt(LocalDateTime.now().minusDays(1));
        anonimizado.setAnonimizadoEm(LocalDateTime.now().minusDays(1));
        anonimizado.setAnonimizadoPor("dono_audit");
        clienteRepository.save(anonimizado);

        mvc.perform(patch("/api/clientes/{id}/desativar", ativo.getIdCliente())
                        .header("Authorization", donoTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(0));

        Cliente desativadoDb = clienteRepository.findById(ativo.getIdCliente()).orElseThrow();
        assertThat(desativadoDb.getDeletedAt()).isNotNull();
        assertThat(desativadoDb.getDeletedBy()).isEqualTo("dono_" + empresaId);

        String listJson = mvc.perform(get("/api/clientes")
                        .header("Authorization", donoTok))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode list = json.readTree(listJson);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("idCliente").asLong()).isEqualTo(ativo.getIdCliente());
        assertThat(list.get(0).get("status").asInt()).isEqualTo(0);

        mvc.perform(patch("/api/clientes/{id}/reativar", ativo.getIdCliente())
                        .header("Authorization", donoTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(1));

        Cliente reativadoDb = clienteRepository.findById(ativo.getIdCliente()).orElseThrow();
        assertThat(reativadoDb.getStatus()).isEqualTo(1);
        assertThat(reativadoDb.getDeletedAt()).isNull();
        assertThat(reativadoDb.getDeletedBy()).isNull();
        assertThat(reativadoDb.getMotivoRetencao()).isNull();

        mvc.perform(patch("/api/clientes/{id}/reativar", anonimizado.getIdCliente())
                        .header("Authorization", donoTok))
                .andExpect(status().isConflict());

        mvc.perform(put("/api/clientes/{id}", anonimizado.getIdCliente())
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(clientePayload("Tentativa", doc11(), "11999990000", "a@b.com", "70000000", null))))
                .andExpect(status().isConflict());
    }

    @Test
    void protegePiiMascaradaDeSupervisorERejeitaSentinelasLgpdEmPutPrivilegiado() throws Exception {
        long empresaId = SEQ.incrementAndGet();
        long filialId = 1L;
        String docReal = doc11();
        Cliente cliente = criarCliente(empresaId, filialId, "Joao da Silva", docReal);
        Long enderecoId = cliente.getEnderecos().iterator().next().getIdEndereco();

        String supervisorTok = token(empresaId + 1, "sup_" + empresaId, "ROLE_SUPERVISOR", empresaId, filialId);
        String donoTok = token(empresaId + 2, "dono_" + empresaId, "ROLE_DONO", empresaId, filialId);

        String maskedJson = mvc.perform(get("/api/clientes/{id}", cliente.getIdCliente())
                        .header("Authorization", supervisorTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dadosMascarados").value(true))
                .andExpect(jsonPath("$.cpfCnpj").value("***" + docReal.substring(docReal.length() - 4)))
                .andReturn().getResponse().getContentAsString();
        JsonNode maskedDto = json.readTree(maskedJson);

        Map<String, Object> supervisorPut = clientePayload(
                "Joao da Silva Atualizado",
                maskedDto.get("cpfCnpj").asText(),
                maskedDto.get("telefone").asText(),
                maskedDto.get("email").asText(),
                "70***-***",
                enderecoId);
        supervisorPut.put("nomeFantasia", "JS Comercio");

        mvc.perform(put("/api/clientes/{id}", cliente.getIdCliente())
                        .header("Authorization", supervisorTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(supervisorPut)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeRazao").value("Joao da Silva Atualizado"))
                .andExpect(jsonPath("$.dadosMascarados").value(true));

        Cliente db = clienteRepository.findById(cliente.getIdCliente()).orElseThrow();
        assertThat(db.getCpfCnpj()).isEqualTo(docReal);
        assertThat(db.getTelefone()).isEqualTo("61999998888");
        assertThat(db.getEmail()).isEqualTo("joao@apex.local");
        assertThat(db.getEnderecos().iterator().next().getCep()).isEqualTo("70070100");
        assertThat(db.getEnderecos().iterator().next().getLogradouro()).isEqualTo("Quadra Central");

        // ROLE_SUPERVISOR nao possui CUSTOMER_DISABLE e nao pode desativar via PUT
        Map<String, Object> supervisorDisablePut = new java.util.LinkedHashMap<>(supervisorPut);
        supervisorDisablePut.put("status", 0);
        mvc.perform(put("/api/clientes/{id}", cliente.getIdCliente())
                        .header("Authorization", supervisorTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(supervisorDisablePut)))
                .andExpect(status().isForbidden());
        assertThat(clienteRepository.findById(cliente.getIdCliente()).orElseThrow().getStatus()).isEqualTo(1);

        mvc.perform(put("/api/clientes/{id}", cliente.getIdCliente())
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(supervisorPut)))
                .andExpect(status().isBadRequest());

        // DONO com CUSTOMER_DISABLE pode desativar via PUT preenchendo metadados de retencao
        Map<String, Object> donoDisablePut = clientePayload(
                "Joao da Silva Desativado",
                docReal,
                "61999998888",
                "joao@apex.local",
                "70070100",
                enderecoId);
        donoDisablePut.put("status", 0);
        mvc.perform(put("/api/clientes/{id}", cliente.getIdCliente())
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(donoDisablePut)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(0));
        Cliente desativadoViaPut = clienteRepository.findById(cliente.getIdCliente()).orElseThrow();
        assertThat(desativadoViaPut.getDeletedAt()).isNotNull();
        assertThat(desativadoViaPut.getMotivoRetencao()).isNotBlank();
    }

    @Test
    void bloqueiaIdorCrossTenantEmEnderecoDeClienteEFornecedor() throws Exception {
        long empresaA = SEQ.incrementAndGet();
        long empresaB = SEQ.incrementAndGet();
        Cliente clienteA = criarCliente(empresaA, 1L, "Cliente A", doc11());
        Cliente clienteB = criarCliente(empresaB, 1L, "Cliente B", doc11());
        Fornecedor fornA = criarFornecedor(empresaA, 1L, "Fornecedor A", doc14());
        Fornecedor fornB = criarFornecedor(empresaB, 1L, "Fornecedor B", doc14());

        Long enderecoBCliente = clienteB.getEnderecos().iterator().next().getIdEndereco();
        Long enderecoBFornecedor = fornB.getEndereco().getIdEndereco();
        String donoATok = token(empresaA + 10, "dono_a_" + empresaA, "ROLE_DONO", empresaA, 1L);

        // POST de Cliente no Tenant A referenciando idEndereco do Tenant B cria novo endereco sem alterar Tenant B
        mvc.perform(post("/api/clientes")
                        .header("Authorization", donoATok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(clientePayload("Novo A", doc11(), "6133334444", "a@a.com", "70000111", enderecoBCliente))))
                .andExpect(status().isCreated());
        Endereco endBCheckPost = enderecoRepository.findById(enderecoBCliente).orElseThrow();
        assertThat(endBCheckPost.getCep()).isEqualTo("70070100");
        assertThat(endBCheckPost.getEmpresaId()).isEqualTo(empresaB);

        // PUT de Cliente no Tenant A tentando sequestrar/alterar idEndereco do Tenant B e bloqueado (403)
        mvc.perform(put("/api/clientes/{id}", clienteA.getIdCliente())
                        .header("Authorization", donoATok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(clientePayload("Cliente A", clienteA.getCpfCnpj(), "6133334444", "a@a.com", "99999000", enderecoBCliente))))
                .andExpect(status().isForbidden());
        assertThat(enderecoRepository.findById(enderecoBCliente).orElseThrow().getCep()).isEqualTo("70070100");

        // PUT de Fornecedor no Tenant A tentando alterar idEndereco do Tenant B e bloqueado (403)
        Map<String, Object> fornPayload = Map.of(
                "razaoSocial", "Fornecedor A",
                "nomeFantasia", "Forn A",
                "cnpj", fornA.getCnpj(),
                "telefone", "6132221111",
                "endereco", Map.of(
                        "idEndereco", enderecoBFornecedor,
                        "cep", "99999000",
                        "cidade", "Invasao",
                        "uf", "SP"));
        mvc.perform(put("/api/fornecedores/{id}", fornA.getIdFornecedor())
                        .header("Authorization", donoATok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(fornPayload)))
                .andExpect(status().isForbidden());
        assertThat(enderecoRepository.findById(enderecoBFornecedor).orElseThrow().getCep()).isEqualTo("71000100");

        // PUT de Cliente no mesmo tenant A tentando alterar idEndereco de outro cliente A2 e bloqueado (403)
        Cliente clienteA2 = criarCliente(empresaA, 1L, "Cliente A2", doc11());
        Long enderecoA2 = clienteA2.getEnderecos().iterator().next().getIdEndereco();
        mvc.perform(put("/api/clientes/{id}", clienteA.getIdCliente())
                        .header("Authorization", donoATok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(clientePayload("Cliente A", clienteA.getCpfCnpj(), "6133334444", "a@a.com", "88888000", enderecoA2))))
                .andExpect(status().isForbidden());
        assertThat(enderecoRepository.findById(enderecoA2).orElseThrow().getCep()).isEqualTo("70070100");
    }

    @Test
    void exigeProductDisableAoInativarProdutoViaPutEPermiteSupervisorManterMesmoPrecoComEscalaDiferente() throws Exception {
        long empresaId = SEQ.incrementAndGet();
        long filialId = 1L;
        Fornecedor fornecedor = criarFornecedor(empresaId, filialId, "Fornecedor Produto", doc14());
        Categoria categoria = new Categoria();
        categoria.setDescricao("Geral " + empresaId);
        categoria.setStatus(1);
        categoria.setEmpresaId(empresaId);
        categoria.setFilialId(filialId);
        categoria = categoriaRepository.save(categoria);

        Produto produto = new Produto();
        produto.setDescricao("Produto Teste");
        produto.setCodigoBarras("789" + empresaId);
        produto.setCusto(new BigDecimal("12.00"));
        produto.setValorVenda(new BigDecimal("25.50"));
        produto.setQuantidadeEstoque(BigDecimal.valueOf(10));
        produto.setEstoqueMinimo(BigDecimal.valueOf(2));
        produto.setStatus(1);
        produto.setEmpresaId(empresaId);
        produto.setFilialId(filialId);
        produto.setCategoria(categoria);
        produto.setFornecedor(fornecedor);
        produto = produtoRepository.save(produto);

        String supTok = token(empresaId + 1, "sup_" + empresaId, "ROLE_SUPERVISOR", empresaId, filialId);
        String gerenteTok = token(empresaId + 2, "ger_" + empresaId, "ROLE_GERENTE", empresaId, filialId);

        Map<String, Object> supervisorEditSamePrice = new java.util.LinkedHashMap<>();
        supervisorEditSamePrice.put("descricao", "Produto Teste Atualizado");
        supervisorEditSamePrice.put("codigoBarras", produto.getCodigoBarras());
        supervisorEditSamePrice.put("custo", 12);
        supervisorEditSamePrice.put("valorVenda", 25.5);
        supervisorEditSamePrice.put("quantidadeEstoque", 10);
        supervisorEditSamePrice.put("estoqueMinimo", 2);
        supervisorEditSamePrice.put("status", 1);
        supervisorEditSamePrice.put("categoria", Map.of("idCategoria", categoria.getIdCategoria()));
        supervisorEditSamePrice.put("fornecedor", Map.of("idFornecedor", fornecedor.getIdFornecedor()));

        mvc.perform(put("/api/produtos/{id}", produto.getIdProduto())
                        .header("Authorization", supTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(supervisorEditSamePrice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Produto Teste Atualizado"));

        supervisorEditSamePrice.put("status", 0);
        mvc.perform(put("/api/produtos/{id}", produto.getIdProduto())
                        .header("Authorization", supTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(supervisorEditSamePrice)))
                .andExpect(status().isForbidden());
        assertThat(produtoRepository.findById(produto.getIdProduto()).orElseThrow().getStatus()).isEqualTo(1);

        mvc.perform(put("/api/produtos/{id}", produto.getIdProduto())
                        .header("Authorization", gerenteTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(supervisorEditSamePrice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(0));
    }

    private Map<String, Object> clientePayload(
            String nome,
            String doc,
            String telefone,
            String email,
            String cep,
            Long idEndereco) {
        Map<String, Object> end = new java.util.LinkedHashMap<>();
        if (idEndereco != null) {
            end.put("idEndereco", idEndereco);
        }
        end.put("cep", cep);
        end.put("logradouro", "Rua Atualizada");
        end.put("cidade", "Brasilia");
        end.put("uf", "DF");

        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("nomeRazao", nome);
        body.put("telefone", telefone);
        body.put("email", email);
        body.put("tipoDocumento", 1);
        body.put("cpfCnpj", doc);
        body.put("enderecos", List.of(end));
        return body;
    }

    private Cliente criarCliente(long empresaId, long filialId, String nome, String doc) {
        Endereco e = new Endereco();
        e.setCep("70070100");
        e.setLogradouro("Quadra Central");
        e.setBairro("Asa Sul");
        e.setCidade("Brasilia");
        e.setEstado("Distrito Federal");
        e.setUf("DF");
        e.setNumero("10");
        e.setEmpresaId(empresaId);
        e.setFilialId(filialId);

        Cliente c = new Cliente();
        c.setNomeRazao(nome);
        c.setTelefone("61999998888");
        c.setEmail("joao@apex.local");
        c.setTipoDocumento(1);
        c.setCpfCnpj(doc);
        c.setStatus(1);
        c.setEmpresaId(empresaId);
        c.setFilialId(filialId);
        c.setDataCadastro(LocalDateTime.now());
        c.setEnderecos(Set.of(e));
        return clienteRepository.save(c);
    }

    private Fornecedor criarFornecedor(long empresaId, long filialId, String razao, String cnpj) {
        Endereco e = new Endereco();
        e.setCep("71000100");
        e.setCidade("Brasilia");
        e.setUf("DF");
        e.setEmpresaId(empresaId);
        e.setFilialId(filialId);

        Fornecedor f = new Fornecedor();
        f.setRazaoSocial(razao);
        f.setNomeFantasia(razao);
        f.setCnpj(cnpj);
        f.setTelefone("6132221111");
        f.setDadosBancarios("Banco 001 Ag 1234 CC 56789-0");
        f.setStatus(1);
        f.setEmpresaId(empresaId);
        f.setFilialId(filialId);
        f.setDataCadastro(LocalDateTime.now());
        f.setEndereco(e);
        return fornecedorRepository.save(f);
    }

    private String doc11() {
        return String.format("%011d", SEQ.incrementAndGet());
    }

    private String doc14() {
        return String.format("%014d", SEQ.incrementAndGet());
    }

    private String token(Long uid, String login, String role, Long empresaId, Long filialId) {
        return "Bearer " + jwtTokenService.issueAccessToken(
                uid, login, login, List.of(role), empresaId, filialId, Duration.ofMinutes(15));
    }
}
