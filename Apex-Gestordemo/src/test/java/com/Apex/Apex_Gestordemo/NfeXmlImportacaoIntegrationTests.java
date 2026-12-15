package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Perfil;
import Model.Usuario;
import Repository.PerfilRepository;
import Repository.UsuarioRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.license.auto-trial-enabled=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class NfeXmlImportacaoIntegrationTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PerfilRepository perfilRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void rejeitaXxeEChaveInvalidaEValidaFluxoCompletoPreAnaliseConversaoDeParaContasPagarEIdempotencia() throws Exception {
        String managerToken = login("v5_gerente");
        String emitenteCnpj = validCnpj("334455660001");
        String destCnpj = jdbc.queryForObject("SELECT cnpj FROM filial WHERE id_filial=1", String.class);
        if (destCnpj == null || destCnpj.isBlank()) {
            destCnpj = validCnpj("112233440001");
            jdbc.update("UPDATE filial SET cnpj=? WHERE id_filial=1", destCnpj);
        }

        // 1. Rejeita XXE de forma segura
        String xxeXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
                <nfeProc><NFe><infNFe Id="NFe000">&xxe;</infNFe></NFe></nfeProc>
                """;
        MockMultipartFile xxeFile = new MockMultipartFile(
                "file", "xxe.xml", MediaType.APPLICATION_XML_VALUE, xxeXml.getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/nfs/xml/pre-analisar").file(xxeFile).header("Authorization", bearer(managerToken)))
                .andExpect(status().isBadRequest());

        // 2. Rejeita chave com DV mod-11 invalido
        String validChave1 = validChaveNfe("352611" + emitenteCnpj + "55001000000101100000101");
        String wrongDvChave = validChave1.substring(0, 43) + ((Character.getNumericValue(validChave1.charAt(43)) + 1) % 10);
        String invalidKeyXml = buildSampleNfeXml(wrongDvChave, "101", "1", emitenteCnpj, destCnpj, "CX-FORN-01", "SEM GTIN", "CX", "2.0000", "60.0000", "120.00", "10.00");
        mvc.perform(post("/api/nfs/xml/pre-analisar")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("xml", invalidKeyXml))))
                .andExpect(status().isBadRequest());

        // 3. Pre-analise valida -> sefazVerificada=false, detecta NOVO_FORNECEDOR e NOVO_PRODUTO
        String validXml1 = buildSampleNfeXml(validChave1, "101", "1", emitenteCnpj, destCnpj, "CX-FORN-01", "SEM GTIN", "CX", "2.0000", "60.0000", "120.00", "10.00");
        MockMultipartFile validFile1 = new MockMultipartFile(
                "file", "nfe101.xml", MediaType.APPLICATION_XML_VALUE, validXml1.getBytes(StandardCharsets.UTF_8));
        String previewJson1 = mvc.perform(multipart("/api/nfs/xml/pre-analisar").file(validFile1).header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sefazVerificada").value(false))
                .andExpect(jsonPath("$.notaDuplicada").value(false))
                .andExpect(jsonPath("$.destinatarioCompativel").value(true))
                .andExpect(jsonPath("$.fornecedor.existente").value(false))
                .andExpect(jsonPath("$.itens[0].nivelReconhecimento").value("NOVO_PRODUTO"))
                .andReturn().getResponse().getContentAsString();
        JsonNode p1 = json.readTree(previewJson1);
        JsonNode item1 = p1.get("itens").get(0);

        // 4. Efetiva entrada criando fornecedor + novo produto com conversao CX 12 -> 24 UN + frete rateado + duplicata Contas a Pagar
        // Total aquisicao = 120,00 produtos + 10,00 frete = 130,00 / 24 UN = 5,4167 (~5,42)
        String idemKey = UUID.randomUUID().toString();
        String commitBody = json.writeValueAsString(Map.ofEntries(
                Map.entry("chaveAcesso", p1.get("chaveAcesso").asText()),
                Map.entry("xmlOriginal", p1.get("xmlOriginal").asText()),
                Map.entry("numero", "101"),
                Map.entry("serie", "1"),
                Map.entry("modelo", "55"),
                Map.entry("naturezaOperacao", "COMPRA PARA COMERCIALIZACAO"),
                Map.entry("dataEmissao", p1.get("dataEmissao").asText()),
                Map.entry("cnpjEmitente", emitenteCnpj),
                Map.entry("cnpjDestinatario", destCnpj),
                Map.entry("fornecedorNovo", Map.of(
                        "razaoSocial", "Distribuidora Modelo XML Ltda",
                        "nomeFantasia", "Dist XML",
                        "cnpj", emitenteCnpj,
                        "telefone", "(11) 3000-1000",
                        "cep", "01001-000",
                        "logradouro", "Rua XML",
                        "numero", "100",
                        "bairro", "Centro",
                        "cidade", "Sao Paulo",
                        "uf", "SP")),
                Map.entry("valorProdutos", new BigDecimal("120.00")),
                Map.entry("valorFrete", new BigDecimal("10.00")),
                Map.entry("valorTotal", new BigDecimal("130.00")),
                Map.entry("gerarContasPagar", true),
                Map.entry("duplicatas", List.of(Map.of("numero", "001", "vencimento", "2027-02-10", "valor", new BigDecimal("130.00")))),
                Map.entry("itens", List.of(Map.ofEntries(
                        Map.entry("numeroItem", 1),
                        Map.entry("codigoFornecedor", "CX-FORN-01"),
                        Map.entry("descricaoXml", item1.get("descricaoXml").asText()),
                        Map.entry("ncm", "39269090"),
                        Map.entry("cfop", "5102"),
                        Map.entry("unidadeComercial", "CX"),
                        Map.entry("quantidadeComercial", new BigDecimal("2.0000")),
                        Map.entry("valorUnitarioComercial", new BigDecimal("60.0000")),
                        Map.entry("valorProdutosItem", new BigDecimal("120.00")),
                        Map.entry("valorFreteItem", new BigDecimal("10.00")),
                        Map.entry("acao", "CRIAR_NOVO"),
                        Map.entry("fatorConversao", new BigDecimal("12.0000")),
                        Map.entry("unidadeEstoque", "UN"),
                        Map.entry("descricaoComercial", "Produto Importado Caixa 12un"),
                        Map.entry("precoVenda", new BigDecimal("12.90")),
                        Map.entry("confirmarAtualizacaoDePara", true))))));

        String committedJson = mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(managerToken))
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commitBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sefazVerificada").value(false))
                .andExpect(jsonPath("$.itens[0].quantidade").value(24))
                .andReturn().getResponse().getContentAsString();
        JsonNode committed = json.readTree(committedJson);
        long createdNfId = committed.get("idNfEntrada").asLong();
        long createdProductId = committed.get("itens").get(0).get("produtoId").asLong();

        // Verifica estoque 24, fornecedor criado, De-Para memorizado, ContaPagar criada e referenciaId no EstoqueMovimentacao
        assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?", Integer.class, createdProductId))
                .isEqualTo(24);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM produto_fornecedor WHERE produto_id=? AND codigo_fornecedor='CX-FORN-01' AND fator_conversao=12.0000", Integer.class, createdProductId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conta_pagar WHERE nf_entrada_id=? AND valor=130.00", Integer.class, createdNfId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM estoque_movimentacao WHERE produto_id=? AND referencia_id=?", Integer.class, createdProductId, createdNfId))
                .isEqualTo(1);

        // 5. Idempotencia: mesmo Idempotency-Key retorna mesma NF sem duplicar estoque
        mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(managerToken))
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commitBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idNfEntrada").value(createdNfId));
        assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?", Integer.class, createdProductId))
                .isEqualTo(24);

        // 6. Chave duplicada com novo Idempotency-Key -> 409 Conflict
        mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(managerToken))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(commitBody))
                .andExpect(status().isConflict());

        // 7. Nova NF-e do mesmo fornecedor + cProd reconhece automaticamente via DE_PARA com fatorConversao=12!
        String validChave2 = validChaveNfe("352611" + emitenteCnpj + "55001000000102100000102");
        String validXml2 = buildSampleNfeXml(validChave2, "102", "1", emitenteCnpj, destCnpj, "CX-FORN-01", "SEM GTIN", "CX", "1.0000", "60.0000", "60.00", "0.00");
        mvc.perform(post("/api/nfs/xml/pre-analisar")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("xml", validXml2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fornecedor.existente").value(true))
                .andExpect(jsonPath("$.itens[0].nivelReconhecimento").value("DE_PARA"))
                .andExpect(jsonPath("$.itens[0].produtoSugeridoId").value(createdProductId))
                .andExpect(jsonPath("$.itens[0].fatorConversaoSugerido").value(12.0));

        // Consulta catalogo De-Para
        mvc.perform(get("/api/nfs/de-para").header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigoFornecedor").value("CX-FORN-01"));

        // 8. Integridade comercial + RBAC: quantidade divergente do XML -> 400; duplicata null -> 400; ESTOQUISTA criando produto -> 403
        String validChave3 = validChaveNfe("352611" + emitenteCnpj + "55001000000103100000103");
        String validXml3 = buildSampleNfeXml(validChave3, "103", "1", emitenteCnpj, destCnpj, "CX-FORN-02", "SEM GTIN", "CX", "1.0000", "50.0000", "50.00", "0.00");
        String previewJson3 = mvc.perform(post("/api/nfs/xml/pre-analisar")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("xml", validXml3))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode p3 = json.readTree(previewJson3);
        JsonNode item3 = p3.get("itens").get(0);

        String tamperedQtyBody = json.writeValueAsString(Map.ofEntries(
                Map.entry("chaveAcesso", p3.get("chaveAcesso").asText()),
                Map.entry("xmlOriginal", p3.get("xmlOriginal").asText()),
                Map.entry("numero", "103"),
                Map.entry("serie", "1"),
                Map.entry("cnpjEmitente", emitenteCnpj),
                Map.entry("cnpjDestinatario", destCnpj),
                Map.entry("fornecedorId", committed.get("fornecedorId").asLong()),
                Map.entry("itens", List.of(Map.ofEntries(
                        Map.entry("numeroItem", 1),
                        Map.entry("codigoFornecedor", "CX-FORN-02"),
                        Map.entry("descricaoXml", item3.get("descricaoXml").asText()),
                        Map.entry("unidadeComercial", "CX"),
                        Map.entry("quantidadeComercial", new BigDecimal("99.0000")),
                        Map.entry("valorUnitarioComercial", new BigDecimal("50.0000")),
                        Map.entry("valorProdutosItem", new BigDecimal("50.00")),
                        Map.entry("acao", "VINCULAR_EXISTENTE"),
                        Map.entry("produtoId", createdProductId),
                        Map.entry("fatorConversao", new BigDecimal("1.0000")))))));
        mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tamperedQtyBody))
                .andExpect(status().isBadRequest());

        // Valores fiscais/acessorios (frete/IPI) divergentes do XML -> 400 Bad Request
        String tamperedFreightBody = json.writeValueAsString(Map.ofEntries(
                Map.entry("chaveAcesso", p3.get("chaveAcesso").asText()),
                Map.entry("xmlOriginal", p3.get("xmlOriginal").asText()),
                Map.entry("numero", "103"),
                Map.entry("serie", "1"),
                Map.entry("cnpjEmitente", emitenteCnpj),
                Map.entry("cnpjDestinatario", destCnpj),
                Map.entry("fornecedorId", committed.get("fornecedorId").asLong()),
                Map.entry("itens", List.of(Map.ofEntries(
                        Map.entry("numeroItem", 1),
                        Map.entry("codigoFornecedor", "CX-FORN-02"),
                        Map.entry("descricaoXml", item3.get("descricaoXml").asText()),
                        Map.entry("unidadeComercial", "CX"),
                        Map.entry("quantidadeComercial", new BigDecimal("1.0000")),
                        Map.entry("valorUnitarioComercial", new BigDecimal("50.0000")),
                        Map.entry("valorProdutosItem", new BigDecimal("50.00")),
                        Map.entry("valorFreteItem", new BigDecimal("500.00")),
                        Map.entry("valorIpiItem", new BigDecimal("99.00")),
                        Map.entry("acao", "VINCULAR_EXISTENTE"),
                        Map.entry("produtoId", createdProductId),
                        Map.entry("fatorConversao", new BigDecimal("1.0000")))))));
        mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tamperedFreightBody))
                .andExpect(status().isBadRequest());

        String nullDupBody = json.writeValueAsString(Map.ofEntries(
                Map.entry("chaveAcesso", p3.get("chaveAcesso").asText()),
                Map.entry("xmlOriginal", p3.get("xmlOriginal").asText()),
                Map.entry("numero", "103"),
                Map.entry("serie", "1"),
                Map.entry("cnpjEmitente", emitenteCnpj),
                Map.entry("cnpjDestinatario", destCnpj),
                Map.entry("fornecedorId", committed.get("fornecedorId").asLong()),
                Map.entry("duplicatas", List.of(Map.of("numero", "001"))),
                Map.entry("itens", List.of(Map.ofEntries(
                        Map.entry("numeroItem", 1),
                        Map.entry("codigoFornecedor", "CX-FORN-02"),
                        Map.entry("descricaoXml", item3.get("descricaoXml").asText()),
                        Map.entry("unidadeComercial", "CX"),
                        Map.entry("quantidadeComercial", new BigDecimal("1.0000")),
                        Map.entry("valorUnitarioComercial", new BigDecimal("50.0000")),
                        Map.entry("valorProdutosItem", new BigDecimal("50.00")),
                        Map.entry("acao", "VINCULAR_EXISTENTE"),
                        Map.entry("produtoId", createdProductId),
                        Map.entry("fatorConversao", new BigDecimal("1.0000")))))));
        mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nullDupBody))
                .andExpect(status().isBadRequest());

        if (usuarioRepository.findByLogin("v5_estoquista").isEmpty()) {
            Perfil estPerfil = perfilRepository.findByNome("ESTOQUISTA").orElseGet(() -> {
                Perfil p = new Perfil();
                p.setNome("ESTOQUISTA");
                p.setStatus(1);
                return perfilRepository.save(p);
            });
            Usuario u = new Usuario();
            u.setLogin("v5_estoquista");
            u.setNome("Estoquista Teste");
            u.setSenha(passwordEncoder.encode("Apex@2026"));
            u.setDataNascimento(LocalDate.of(1992, 5, 10));
            u.setStatus(1);
            u.setEmpresaId(1L);
            u.setFilialId(1L);
            u.setPerfil(estPerfil);
            usuarioRepository.save(u);
        }
        String estoquistaToken = login("v5_estoquista");
        String createProdAsEstoquistaBody = json.writeValueAsString(Map.ofEntries(
                Map.entry("chaveAcesso", p3.get("chaveAcesso").asText()),
                Map.entry("xmlOriginal", p3.get("xmlOriginal").asText()),
                Map.entry("numero", "103"),
                Map.entry("serie", "1"),
                Map.entry("cnpjEmitente", emitenteCnpj),
                Map.entry("cnpjDestinatario", destCnpj),
                Map.entry("fornecedorId", committed.get("fornecedorId").asLong()),
                Map.entry("itens", List.of(Map.ofEntries(
                        Map.entry("numeroItem", 1),
                        Map.entry("codigoFornecedor", "CX-FORN-02"),
                        Map.entry("descricaoXml", item3.get("descricaoXml").asText()),
                        Map.entry("unidadeComercial", "CX"),
                        Map.entry("quantidadeComercial", new BigDecimal("1.0000")),
                        Map.entry("valorUnitarioComercial", new BigDecimal("50.0000")),
                        Map.entry("valorProdutosItem", new BigDecimal("50.00")),
                        Map.entry("acao", "CRIAR_NOVO"),
                        Map.entry("fatorConversao", new BigDecimal("1.0000")),
                        Map.entry("descricaoComercial", "Tentativa Estoquista"),
                        Map.entry("precoVenda", new BigDecimal("99.00")))))));
        mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(estoquistaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createProdAsEstoquistaBody))
                .andExpect(status().isForbidden());

        // ESTOQUISTA sem PRODUCT_PRICE_UPDATE NAO pode alterar precoVenda de produto existente (403)
        String updatePriceAsEstoquista = json.writeValueAsString(Map.ofEntries(
                Map.entry("chaveAcesso", p3.get("chaveAcesso").asText()),
                Map.entry("xmlOriginal", p3.get("xmlOriginal").asText()),
                Map.entry("numero", "103"),
                Map.entry("serie", "1"),
                Map.entry("cnpjEmitente", emitenteCnpj),
                Map.entry("cnpjDestinatario", destCnpj),
                Map.entry("fornecedorId", committed.get("fornecedorId").asLong()),
                Map.entry("itens", List.of(Map.ofEntries(
                        Map.entry("numeroItem", 1),
                        Map.entry("codigoFornecedor", "CX-FORN-02"),
                        Map.entry("descricaoXml", item3.get("descricaoXml").asText()),
                        Map.entry("unidadeComercial", "CX"),
                        Map.entry("quantidadeComercial", new BigDecimal("1.0000")),
                        Map.entry("valorUnitarioComercial", new BigDecimal("50.0000")),
                        Map.entry("valorProdutosItem", new BigDecimal("50.00")),
                        Map.entry("acao", "VINCULAR_EXISTENTE"),
                        Map.entry("produtoId", createdProductId),
                        Map.entry("precoVenda", new BigDecimal("999.90")),
                        Map.entry("fatorConversao", new BigDecimal("1.0000")))))));
        mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(estoquistaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePriceAsEstoquista))
                .andExpect(status().isForbidden());

        // ESTOQUISTA sem PRODUCT_PRICE_UPDATE pode vincular produto existente sem alterar preco
        String linkExistingAsEstoquista = json.writeValueAsString(Map.ofEntries(
                Map.entry("chaveAcesso", p3.get("chaveAcesso").asText()),
                Map.entry("xmlOriginal", p3.get("xmlOriginal").asText()),
                Map.entry("numero", "103"),
                Map.entry("serie", "1"),
                Map.entry("cnpjEmitente", emitenteCnpj),
                Map.entry("cnpjDestinatario", destCnpj),
                Map.entry("fornecedorId", committed.get("fornecedorId").asLong()),
                Map.entry("itens", List.of(Map.ofEntries(
                        Map.entry("numeroItem", 1),
                        Map.entry("codigoFornecedor", "CX-FORN-02"),
                        Map.entry("descricaoXml", item3.get("descricaoXml").asText()),
                        Map.entry("unidadeComercial", "CX"),
                        Map.entry("quantidadeComercial", new BigDecimal("1.0000")),
                        Map.entry("valorUnitarioComercial", new BigDecimal("50.0000")),
                        Map.entry("valorProdutosItem", new BigDecimal("50.00")),
                        Map.entry("acao", "VINCULAR_EXISTENTE"),
                        Map.entry("produtoId", createdProductId),
                        Map.entry("fatorConversao", new BigDecimal("1.0000")))))));
        mvc.perform(post("/api/nfs/xml/efetivar")
                        .header("Authorization", bearer(estoquistaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(linkExistingAsEstoquista))
                .andExpect(status().isCreated());
    }

    private String buildSampleNfeXml(
            String chave44, String nNF, String serie, String cnpjEmit, String cnpjDest,
            String cProd, String cEan, String uCom, String qCom, String vUnCom, String vProd, String vFrete) {
        BigDecimal total = new BigDecimal(vProd).add(new BigDecimal(vFrete));
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <nfeProc xmlns="http://www.portalfiscal.inf.br/nfe" versao="4.00">
                  <NFe>
                    <infNFe Id="NFe%s" versao="4.00">
                      <ide>
                        <cUF>35</cUF>
                        <natOp>COMPRA PARA COMERCIALIZACAO</natOp>
                        <mod>55</mod>
                        <serie>%s</serie>
                        <nNF>%s</nNF>
                        <dhEmi>2026-11-20T10:15:00-03:00</dhEmi>
                      </ide>
                      <emit>
                        <CNPJ>%s</CNPJ>
                        <xNome>Distribuidora Modelo XML Ltda</xNome>
                        <xFant>Dist XML</xFant>
                        <enderEmit>
                          <xLgr>Rua XML</xLgr>
                          <nro>100</nro>
                          <xBairro>Centro</xBairro>
                          <xMun>Sao Paulo</xMun>
                          <UF>SP</UF>
                          <CEP>01001000</CEP>
                          <fone>1130001000</fone>
                        </enderEmit>
                        <IE>110042490114</IE>
                      </emit>
                      <dest>
                        <CNPJ>%s</CNPJ>
                        <xNome>Apex Filial Ativa</xNome>
                      </dest>
                      <det nItem="1">
                        <prod>
                          <cProd>%s</cProd>
                          <cEAN>%s</cEAN>
                          <xProd>Produto Caixa 12 Unidades</xProd>
                          <NCM>39269090</NCM>
                          <CFOP>5102</CFOP>
                          <uCom>%s</uCom>
                          <qCom>%s</qCom>
                          <vUnCom>%s</vUnCom>
                          <vProd>%s</vProd>
                          <cEANTrib>%s</cEANTrib>
                          <uTrib>%s</uTrib>
                          <qTrib>%s</qTrib>
                          <vUnTrib>%s</vUnTrib>
                          <vFrete>%s</vFrete>
                        </prod>
                      </det>
                      <total>
                        <ICMSTot>
                          <vProd>%s</vProd>
                          <vFrete>%s</vFrete>
                          <vSeg>0.00</vSeg>
                          <vDesc>0.00</vDesc>
                          <vST>0.00</vST>
                          <vOutro>0.00</vOutro>
                          <vIPI>0.00</vIPI>
                          <vNF>%s</vNF>
                        </ICMSTot>
                      </total>
                      <cobr>
                        <dup>
                          <nDup>001</nDup>
                          <dVenc>2027-02-10</dVenc>
                          <vDup>%s</vDup>
                        </dup>
                      </cobr>
                    </infNFe>
                  </NFe>
                </nfeProc>
                """.formatted(chave44, serie, nNF, cnpjEmit, cnpjDest, cProd, cEan, uCom, qCom, vUnCom, vProd,
                        cEan, uCom, qCom, vUnCom, vFrete, vProd, vFrete, total.toPlainString(), total.toPlainString());
    }

    private String validChaveNfe(String base43) {
        int weight = 2;
        int sum = 0;
        for (int i = base43.length() - 1; i >= 0; i--) {
            sum += (base43.charAt(i) - '0') * weight;
            weight = weight == 9 ? 2 : weight + 1;
        }
        int mod = sum % 11;
        int dv = (mod == 0 || mod == 1) ? 0 : (11 - mod);
        return base43 + dv;
    }

    private String validCnpj(String base12) {
        int[] w1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int[] w2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int sum1 = 0;
        for (int i = 0; i < 12; i++) sum1 += (base12.charAt(i) - '0') * w1[i];
        int d1 = sum1 % 11 < 2 ? 0 : 11 - (sum1 % 11);
        String base13 = base12 + d1;
        int sum2 = 0;
        for (int i = 0; i < 13; i++) sum2 += (base13.charAt(i) - '0') * w2[i];
        int d2 = sum2 % 11 < 2 ? 0 : 11 - (sum2 % 11);
        return base13 + d2;
    }

    private String login(String username) throws Exception {
        String res = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", username,
                                "senha", "Apex@2026",
                                "consentVersion", "2026-01",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("accessToken").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
