package Service;

import DTO.NfeXmlDuplicataDTO;
import DTO.NfeXmlEfetivacaoRequestDTO;
import DTO.NfeXmlFornecedorPreviewDTO;
import DTO.NfeXmlItemEfetivacaoDTO;
import DTO.NfeXmlItemPreviewDTO;
import DTO.NfeXmlPreviewResponseDTO;
import DTO.ProdutoFornecedorResponseDTO;
import Model.*;
import Repository.*;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.estoque.UnidadeMedidaConversaoService;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NfeImportacaoService {

    public static final int MAX_XML_BYTES = 2 * 1024 * 1024;
    private static final int ESCALA_ESTOQUE = 4;
    private static final Pattern XXE_DECLARATION_PATTERN =
            Pattern.compile("<!\\s*(DOCTYPE|ENTITY)\\b", Pattern.CASE_INSENSITIVE);
    private static final String AVISO_SEFAZ_MANUAL =
            "Importacao manual de XML: a situacao cadastral ou eventual cancelamento desta NF-e perante a SEFAZ nao foi verificada automaticamente.";

    private final NfeXmlParserService xmlParserService;
    private final NfeCustoConversaoCalculator custoCalculator;
    private final NotaFiscalEntradaRepository nfRepository;
    private final FornecedorRepository fornecedorRepository;
    private final ProdutoRepository produtoRepository;
    private final ProdutoFornecedorRepository produtoFornecedorRepository;
    private final CategoriaRepository categoriaRepository;
    private final FilialRepository filialRepository;
    private final ContaPagarRepository contaPagarRepository;
    private final EstoqueMovimentacaoService estoqueMovimentacaoService;
    private final AuditTrailService auditTrailService;
    private final PrivacyGuardService privacyGuardService;
    private final AuthorizationService authorizationService;
    private final UnidadeMedidaConversaoService unidadeMedidaConversaoService;

    @Autowired
    public NfeImportacaoService(
            NfeXmlParserService xmlParserService,
            NfeCustoConversaoCalculator custoCalculator,
            NotaFiscalEntradaRepository nfRepository,
            FornecedorRepository fornecedorRepository,
            ProdutoRepository produtoRepository,
            ProdutoFornecedorRepository produtoFornecedorRepository,
            CategoriaRepository categoriaRepository,
            FilialRepository filialRepository,
            ContaPagarRepository contaPagarRepository,
            EstoqueMovimentacaoService estoqueMovimentacaoService,
            AuditTrailService auditTrailService,
            PrivacyGuardService privacyGuardService,
            ObjectProvider<AuthorizationService> authorizationProvider,
            ObjectProvider<UnidadeMedidaConversaoService> unidadeMedidaConversaoProvider) {
        this.xmlParserService = xmlParserService;
        this.custoCalculator = custoCalculator;
        this.nfRepository = nfRepository;
        this.fornecedorRepository = fornecedorRepository;
        this.produtoRepository = produtoRepository;
        this.produtoFornecedorRepository = produtoFornecedorRepository;
        this.categoriaRepository = categoriaRepository;
        this.filialRepository = filialRepository;
        this.contaPagarRepository = contaPagarRepository;
        this.estoqueMovimentacaoService = estoqueMovimentacaoService;
        this.auditTrailService = auditTrailService;
        this.privacyGuardService = privacyGuardService;
        this.authorizationService = authorizationProvider == null ? null : authorizationProvider.getIfAvailable();
        this.unidadeMedidaConversaoService = unidadeMedidaConversaoProvider == null ? null : unidadeMedidaConversaoProvider.getIfAvailable();
    }

    @Transactional(readOnly = true)
    public NfeXmlPreviewResponseDTO preAnalisar(String rawXml, Long empresaId, Long filialId, HttpServletRequest request) {
        validarXmlSeguro(rawXml);
        NfeXmlParserService.ParsedNfe parsed = xmlParserService.parse(rawXml);
        List<String> avisos = new ArrayList<>();
        List<String> impedimentos = new ArrayList<>();
        avisos.add(AVISO_SEFAZ_MANUAL);

        String cnpjFilialAtiva = resolverCnpjFilialAtiva(empresaId, filialId);
        boolean destinatarioCompativel = cnpjFilialAtiva == null || cnpjFilialAtiva.isBlank()
                || Objects.equals(cnpjFilialAtiva, parsed.cnpjDestinatario());
        if (!destinatarioCompativel) {
            impedimentos.add("CNPJ destinatario do XML (" + parsed.cnpjDestinatario()
                    + ") difere do CNPJ da filial selecionada (" + cnpjFilialAtiva + ").");
        }

        Optional<Fornecedor> fornOpt = fornecedorRepository
                .findByCnpjAndEmpresaIdAndFilialId(parsed.cnpjEmitente(), empresaId, filialId);
        NfeXmlFornecedorPreviewDTO fornecedorPreview = fornOpt
                .map(f -> new NfeXmlFornecedorPreviewDTO(
                        true,
                        f.getIdFornecedor(),
                        f.getCnpj(),
                        f.getRazaoSocial(),
                        f.getNomeFantasia(),
                        f.getInscricaoEstadual(),
                        f.getTelefone(),
                        f.getEndereco() == null ? null : f.getEndereco().getCep(),
                        f.getEndereco() == null ? null : f.getEndereco().getLogradouro(),
                        f.getEndereco() == null ? null : f.getEndereco().getNumero(),
                        f.getEndereco() == null ? null : f.getEndereco().getComplemento(),
                        f.getEndereco() == null ? null : f.getEndereco().getBairro(),
                        f.getEndereco() == null ? null : f.getEndereco().getCidade(),
                        f.getEndereco() == null ? null : f.getEndereco().getUf()))
                .orElseGet(() -> new NfeXmlFornecedorPreviewDTO(
                        false,
                        null,
                        parsed.cnpjEmitente(),
                        limit(parsed.razaoSocialEmitente(), 100),
                        limit(parsed.nomeFantasiaEmitente() != null ? parsed.nomeFantasiaEmitente() : parsed.razaoSocialEmitente(), 45),
                        limit(parsed.inscricaoEstadualEmitente(), 20),
                        limit(parsed.telefoneEmitente() == null || parsed.telefoneEmitente().isBlank() ? "0000000000" : parsed.telefoneEmitente(), 15),
                        limit(parsed.cepEmitente() == null ? "00000-000" : parsed.cepEmitente(), 9),
                        limit(parsed.logradouroEmitente(), 100),
                        limit(parsed.numeroEmitente(), 10),
                        limit(parsed.complementoEmitente(), 100),
                        limit(parsed.bairroEmitente(), 100),
                        limit(parsed.cidadeEmitente(), 45),
                        limit(parsed.ufEmitente(), 2)));

        boolean notaDuplicada = nfRepository
                .existsByChaveAcessoAndEmpresaIdAndFilialId(parsed.chaveAcesso(), empresaId, filialId);
        if (!notaDuplicada && fornOpt.isPresent()) {
            notaDuplicada = nfRepository.findByFornecedorIdFornecedorAndNumeroAndSerieAndEmpresaIdAndFilialId(
                    fornOpt.get().getIdFornecedor(), parsed.numero(), parsed.serie(), empresaId, filialId).isPresent();
        }
        if (notaDuplicada) {
            impedimentos.add("Esta NF-e (chave " + parsed.chaveAcesso() + " / numero " + parsed.numero()
                    + ") ja foi efetivada nesta filial.");
        }

        List<Produto> catalogoFilial = produtoRepository.findByEmpresaIdAndFilialIdOrderByDescricaoAsc(empresaId, filialId);
        List<NfeXmlItemPreviewDTO> itensPreview = new ArrayList<>();
        int countDePara = 0;
        int countEan = 0;
        int countNovo = 0;
        int countRevisao = 0;

        BigDecimal somaVProdItens = somarValorProdutosItens(parsed);
        boolean usarRateioCabecalho = deveRatearCabecalho(parsed);

        for (NfeXmlParserService.ParsedItem item : parsed.itens()) {
            ValoresAcessoriosItem acess = resolverValoresAcessoriosXml(parsed, item, somaVProdItens, usarRateioCabecalho);
            BigDecimal freteItem = acess.frete();
            BigDecimal segItem = acess.seguro();
            BigDecimal outItem = acess.outros();
            BigDecimal descItem = acess.desconto();

            String nivel;
            String statusConf;
            String mensagem;
            Produto sugerido = null;
            BigDecimal fatorSugerido = BigDecimal.ONE;
            List<Long> ambiguos = List.of();

            Optional<ProdutoFornecedor> dePara = fornOpt.isEmpty() ? Optional.empty()
                    : produtoFornecedorRepository
                            .findByEmpresaIdAndFilialIdAndFornecedorIdFornecedorAndCodigoFornecedorAndAtivoTrue(
                                    empresaId, filialId, fornOpt.get().getIdFornecedor(), item.codigoFornecedor());

            if (dePara.isPresent()) {
                nivel = "DE_PARA";
                statusConf = "RECONHECIDO_DE_PARA";
                sugerido = dePara.get().getProduto();
                fatorSugerido = dePara.get().getFatorConversao() == null ? BigDecimal.ONE : dePara.get().getFatorConversao();
                mensagem = "Vinculo conhecido De-Para com o fornecedor.";
                countDePara++;
            } else if (item.eanValido()) {
                List<Produto> porEan = produtoRepository
                        .findAllByCodigoBarrasAndEmpresaIdAndFilialId(item.eanXml(), empresaId, filialId);
                if (porEan.size() == 1) {
                    nivel = "EAN_GTIN";
                    statusConf = "IDENTIFICADO_EAN";
                    sugerido = porEan.get(0);
                    mensagem = "Produto identificado por codigo de barras (EAN/GTIN). Confirmar vinculo.";
                    countEan++;
                } else if (porEan.size() > 1) {
                    nivel = "AMBIGUO";
                    statusConf = "REVISAO_OBRIGATORIA";
                    ambiguos = porEan.stream().map(Produto::getIdProduto).toList();
                    mensagem = "Mais de um produto encontrado para o mesmo EAN/GTIN. Selecione manualmente.";
                    countRevisao++;
                } else {
                    nivel = "NOVO_PRODUTO";
                    statusConf = "NOVO_PRODUTO";
                    mensagem = "Produto nao identificado no catalogo. Pre-cadastro preparado.";
                    countNovo++;
                }
            } else {
                List<Produto> candidatosDescricao = buscarSimilares(catalogoFilial, item.codigoFornecedor(), item.descricaoXml());
                if (candidatosDescricao.size() == 1) {
                    nivel = "NOVO_PRODUTO";
                    statusConf = "REVISAO_SUGESTAO";
                    sugerido = candidatosDescricao.get(0);
                    mensagem = item.eanXml() == null
                            ? "Sem GTIN valido; possivel produto similar localizado por codigo/descricao."
                            : "GTIN invalido (" + item.eanXml() + "); revisar sugestao ou cadastrar novo.";
                    countRevisao++;
                } else {
                    nivel = "NOVO_PRODUTO";
                    statusConf = "NOVO_PRODUTO";
                    mensagem = item.eanXml() == null
                            ? "Produto sem GTIN valido. Preparado para novo cadastro ou vinculo manual."
                            : "GTIN invalido no XML (" + item.eanXml() + "). Revisar antes de efetivar.";
                    if (item.eanXml() != null) {
                        countRevisao++;
                    } else {
                        countNovo++;
                    }
                }
            }

            NfeCustoConversaoCalculator.ResultadoConversaoCusto calc = custoCalculator.calcular(
                    item.quantidadeComercial(),
                    fatorSugerido,
                    item.valorProdutosItem(),
                    descItem,
                    freteItem,
                    segItem,
                    outItem,
                    item.valorIpiItem(),
                    item.valorIcmsStItem(),
                    sugerido == null ? BigDecimal.ZERO : sugerido.getQuantidadeEstoque(),
                    sugerido == null ? BigDecimal.ZERO : sugerido.getCusto());

            itensPreview.add(new NfeXmlItemPreviewDTO(
                    item.numeroItem(),
                    item.codigoFornecedor(),
                    item.descricaoXml(),
                    item.eanXml(),
                    item.eanValido(),
                    item.eanTributavel(),
                    item.ncm(),
                    item.cfop(),
                    item.unidadeComercial(),
                    item.quantidadeComercial(),
                    item.valorUnitarioComercial(),
                    item.unidadeTributavel(),
                    item.quantidadeTributavel(),
                    item.valorProdutosItem(),
                    descItem,
                    freteItem,
                    segItem,
                    outItem,
                    item.valorIpiItem(),
                    item.valorIcmsStItem(),
                    calc.custoAquisicaoTotal(),
                    nivel,
                    statusConf,
                    mensagem,
                    sugerido == null ? null : sugerido.getIdProduto(),
                    sugerido == null ? null : sugerido.getCodigoInterno(),
                    sugerido == null ? null : sugerido.getDescricao(),
                    sugerido == null ? null : sugerido.getUnidadeMedida(),
                    calc.fatorConversao(),
                    calc.quantidadeEstoqueEntrada(),
                    calc.custoUnitarioEfetivo(),
                    sugerido == null ? null : sugerido.getValorVenda(),
                    ambiguos));
        }

        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("NFE_XML_PRE_ANALISE", "NotaFiscalEntrada", null, "Compras",
                    null, "chave=" + parsed.chaveAcesso() + ";itens=" + parsed.itens().size() + ";duplicada=" + notaDuplicada,
                    request, "Pre-analise de NF-e XML sem movimentacao de estoque.");
        }

        return new NfeXmlPreviewResponseDTO(
                parsed.chaveAcesso(),
                parsed.xmlHashSha256(),
                parsed.numero(),
                parsed.serie(),
                parsed.modelo(),
                parsed.naturezaOperacao(),
                parsed.dataEmissao(),
                parsed.cnpjDestinatario(),
                parsed.razaoSocialDestinatario(),
                cnpjFilialAtiva,
                destinatarioCompativel,
                notaDuplicada,
                false,
                AVISO_SEFAZ_MANUAL,
                avisos,
                impedimentos,
                fornecedorPreview,
                parsed.valorProdutos(),
                parsed.valorFrete(),
                parsed.valorSeguro(),
                parsed.valorDesconto(),
                parsed.outrasDespesas(),
                parsed.valorIpi(),
                parsed.valorIcmsSt(),
                parsed.valorTotal(),
                itensPreview.size(),
                countDePara,
                countEan,
                countNovo,
                countRevisao,
                itensPreview,
                parsed.duplicatas(),
                parsed.xmlOriginal());
    }

    @Transactional
    public NotaFiscalEntrada efetivar(
            NfeXmlEfetivacaoRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request,
            String idempotencyKey) {
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        String payloadHash = efetivacaoPayloadHash(body);
        if (normalizedKey != null) {
            Optional<NotaFiscalEntrada> prev = nfRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(normalizedKey, empresaId, filialId);
            if (prev.isPresent()) {
                if (!payloadHash.equals(prev.get().getIdempotencyPayloadHash())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada com outro payload na importacao de NF-e.");
                }
                initializeNota(prev.get());
                return prev.get();
            }
        }

        validarXmlSeguro(body == null ? null : body.xmlOriginal());
        NfeXmlParserService.ParsedNfe parsed = xmlParserService.parse(body.xmlOriginal());
        if (!Objects.equals(parsed.chaveAcesso(), digitsOnly(body.chaveAcesso()))) {
            throw new IllegalArgumentException("Chave de acesso informada nao confere com o XML original.");
        }

        String cnpjFilialAtiva = resolverCnpjFilialAtiva(empresaId, filialId);
        if (cnpjFilialAtiva != null && !cnpjFilialAtiva.isBlank()
                && !Objects.equals(cnpjFilialAtiva, parsed.cnpjDestinatario())) {
            throw new IllegalArgumentException(
                    "NF-e destinada ao CNPJ " + parsed.cnpjDestinatario()
                            + " nao pode ser efetivada na filial com CNPJ " + cnpjFilialAtiva + ".");
        }

        if (nfRepository.existsByChaveAcessoAndEmpresaIdAndFilialId(parsed.chaveAcesso(), empresaId, filialId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "NF-e com chave de acesso " + parsed.chaveAcesso() + " ja foi efetivada nesta filial.");
        }

        Fornecedor fornecedor = resolverOuCriarFornecedor(body, parsed, empresaId, filialId, request);
        if (nfRepository.findByFornecedorIdFornecedorAndNumeroAndSerieAndEmpresaIdAndFilialId(
                fornecedor.getIdFornecedor(), parsed.numero(), parsed.serie(), empresaId, filialId).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nota fiscal numero " + parsed.numero() + " serie " + parsed.serie()
                            + " ja existe para este fornecedor nesta filial.");
        }

        String ator = privacyGuardService.currentUserLogin(request);
        Long usuarioId = privacyGuardService.currentUserId(request);
        LocalDateTime agora = LocalDateTime.now();

        NotaFiscalEntrada nf = new NotaFiscalEntrada();
        nf.setEmpresaId(empresaId);
        nf.setFilialId(filialId);
        nf.setFornecedor(fornecedor);
        nf.setNumero(parsed.numero());
        nf.setSerie(parsed.serie());
        nf.setModelo(parsed.modelo());
        nf.setNaturezaOperacao(limit(parsed.naturezaOperacao(), 120));
        nf.setDataEmissao(parsed.dataEmissao());
        nf.setDataEntrada(agora);
        nf.setDataCompetencia(parsed.dataEmissao().toLocalDate());
        nf.setChaveAcesso(parsed.chaveAcesso());
        nf.setXmlHashSha256(parsed.xmlHashSha256());
        nf.setXmlOriginal(parsed.xmlOriginal());
        nf.setCnpjEmitente(parsed.cnpjEmitente());
        nf.setCnpjDestinatario(parsed.cnpjDestinatario());
        nf.setValorProdutos(parsed.valorProdutos());
        nf.setValorFrete(parsed.valorFrete());
        nf.setValorSeguro(parsed.valorSeguro());
        nf.setValorDesconto(parsed.valorDesconto());
        nf.setOutrasDespesas(parsed.outrasDespesas());
        nf.setValorIpi(parsed.valorIpi());
        nf.setValorIcmsSt(parsed.valorIcmsSt());
        nf.setValorTotal(parsed.valorTotal().setScale(2, RoundingMode.HALF_UP));
        nf.setStatusImportacao("EFETIVADA");
        nf.setSefazVerificada(false);
        nf.setUsuarioImportacao(ator);
        nf.setUsuarioEfetivacao(ator);
        nf.setObservacoes(limit(body.observacoes(), 500));
        nf.setIdempotencyKey(normalizedKey);
        nf.setIdempotencyPayloadHash(normalizedKey == null ? null : payloadHash);

        List<ItemNotaFiscal> itensPersistir = new ArrayList<>();
        List<ItemEstoquePendente> movimentacoesPendentes = new ArrayList<>();
        int produtosCriados = 0;

        Map<Integer, NfeXmlParserService.ParsedItem> parsedItensPorNumero = indexarItensParsed(parsed.itens(), body.itens().size());
        BigDecimal somaVProdItens = somarValorProdutosItens(parsed);
        boolean usarRateioCabecalho = deveRatearCabecalho(parsed);

        // Ordenacao deterministica por produtoId para adquirir PESSIMISTIC_WRITE sem deadlocks.
        Set<Long> produtoIdsOrdenados = new TreeSet<>();
        for (NfeXmlItemEfetivacaoDTO itemReq : body.itens()) {
            String acaoTmp = itemReq.acao() == null ? "" : itemReq.acao().trim().toUpperCase(Locale.ROOT);
            if (!"CRIAR_NOVO".equals(acaoTmp) && !"NOVO".equals(acaoTmp) && itemReq.produtoId() != null) {
                produtoIdsOrdenados.add(itemReq.produtoId());
            }
        }
        Map<Long, Produto> produtosBloqueados = new LinkedHashMap<>();
        for (Long pid : produtoIdsOrdenados) {
            Produto locked = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(pid, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Produto #" + pid + " nao encontrado na filial ativa."));
            produtosBloqueados.put(pid, locked);
        }

        for (NfeXmlItemEfetivacaoDTO itemReq : body.itens()) {
            NfeXmlParserService.ParsedItem xmlItem = validarConferenciaComercialItem(itemReq, parsedItensPorNumero);
            ValoresAcessoriosItem xmlAcess = resolverValoresAcessoriosXml(parsed, xmlItem, somaVProdItens, usarRateioCabecalho);
            validarValoresAcessoriosItem(itemReq, xmlAcess);

            String acao = itemReq.acao().trim().toUpperCase(Locale.ROOT);
            boolean criarNovo = "CRIAR_NOVO".equals(acao) || "NOVO".equals(acao);
            Produto produto;

            if (criarNovo) {
                if (authorizationService != null) {
                    authorizationService.require(request, ApexPermission.PRODUCT_CREATE,
                            "NotaFiscal", "criar produto na entrada NF-e");
                }
                produto = criarNovoProdutoNaEntrada(itemReq, fornecedor, empresaId, filialId, agora);
                produtosCriados++;
            } else {
                if (itemReq.produtoId() == null) {
                    throw new IllegalArgumentException(
                            "Item " + itemReq.numeroItem() + " (" + itemReq.codigoFornecedor()
                                    + ") exige produtoId vinculado.");
                }
                produto = produtosBloqueados.get(itemReq.produtoId());
                if (produto == null) {
                    throw new IllegalArgumentException(
                            "Produto #" + itemReq.produtoId() + " nao encontrado na filial ativa.");
                }
                if (itemReq.precoVenda() != null && itemReq.precoVenda().compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal novoPrecoVenda = itemReq.precoVenda().setScale(2, RoundingMode.HALF_UP);
                    if (produto.getValorVenda() == null || produto.getValorVenda().compareTo(novoPrecoVenda) != 0) {
                        if (authorizationService != null) {
                            authorizationService.require(request, ApexPermission.PRODUCT_PRICE_UPDATE,
                                    "NotaFiscal", "alterar preco de venda na entrada NF-e");
                        }
                        produto.setValorVenda(novoPrecoVenda);
                    }
                }
            }

            NfeCustoConversaoCalculator.ResultadoConversaoCusto calc = custoCalculator.calcular(
                    xmlItem.quantidadeComercial(),
                    itemReq.fatorConversao(),
                    xmlItem.valorProdutosItem(),
                    xmlAcess.desconto(),
                    xmlAcess.frete(),
                    xmlAcess.seguro(),
                    xmlAcess.outros(),
                    xmlAcess.ipi(),
                    xmlAcess.icmsSt(),
                    produto.getQuantidadeEstoque(),
                    produto.getCusto());

            if (unidadeMedidaConversaoService != null) {
                String unidadeRef = itemReq.unidadeEstoque() != null && !itemReq.unidadeEstoque().isBlank()
                        ? itemReq.unidadeEstoque()
                        : produto.getUnidadeMedida();
                unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                        empresaId, filialId, produto, unidadeRef, calc.quantidadeEstoqueEntrada());
            }

            BigDecimal saldoAnterior = nvl(produto.getQuantidadeEstoque()).setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP);
            BigDecimal saldoPosterior = saldoAnterior.add(calc.quantidadeEstoqueEntrada())
                    .setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP);
            BigDecimal custoAnterior = produto.getCusto() == null ? BigDecimal.ZERO : produto.getCusto();

            produto.setCusto(calc.novoCustoMedio());
            produto.setQuantidadeEstoque(saldoPosterior);
            produto.setDataAquisicao(agora);
            if (itemReq.ncm() != null && !itemReq.ncm().isBlank()) {
                produto.setNcm(limit(itemReq.ncm(), 12));
            }
            if (itemReq.cfop() != null && !itemReq.cfop().isBlank()) {
                produto.setCfop(limit(itemReq.cfop(), 12));
            }
            produto = produtoRepository.save(produto);

            salvarOuAtualizarDePara(
                    empresaId, filialId, fornecedor, produto, itemReq,
                    calc.fatorConversao(), calc.custoUnitarioEfetivo(), agora, ator, request);

            ItemNotaFiscal itemNf = new ItemNotaFiscal();
            itemNf.setNotaFiscal(nf);
            itemNf.setProduto(produto);
            itemNf.setQuantidade(calc.quantidadeEstoqueEntrada());
            itemNf.setValorCustoUnitario(calc.custoUnitarioEfetivo().setScale(2, RoundingMode.HALF_UP));
            itemNf.setNumeroItem(itemReq.numeroItem());
            itemNf.setCodigoFornecedor(limit(xmlItem.codigoFornecedor(), 60));
            itemNf.setDescricaoXml(limit(xmlItem.descricaoXml(), 160));
            itemNf.setEanXml(limit(itemReq.eanXml(), 20));
            itemNf.setNcm(limit(itemReq.ncm(), 12));
            itemNf.setCfop(limit(itemReq.cfop(), 12));
            itemNf.setUnidadeComercial(limit(itemReq.unidadeComercial(), 20));
            itemNf.setQuantidadeComercial(xmlItem.quantidadeComercial());
            itemNf.setValorUnitarioComercial(itemReq.valorUnitarioComercial());
            itemNf.setUnidadeTributavel(limit(itemReq.unidadeTributavel(), 20));
            itemNf.setQuantidadeTributavel(itemReq.quantidadeTributavel());
            itemNf.setUnidadeEstoque(limit(
                    itemReq.unidadeEstoque() != null ? itemReq.unidadeEstoque() : produto.getUnidadeMedida(), 20));
            itemNf.setFatorConversao(calc.fatorConversao());
            itemNf.setQuantidadeEstoqueEfetivada(calc.quantidadeEstoqueEntrada());
            itemNf.setValorProdutosItem(xmlItem.valorProdutosItem());
            itemNf.setValorDescontoItem(xmlAcess.desconto());
            itemNf.setValorFreteItem(xmlAcess.frete());
            itemNf.setValorSeguroItem(xmlAcess.seguro());
            itemNf.setValorOutrosItem(xmlAcess.outros());
            itemNf.setValorIpiItem(xmlAcess.ipi());
            itemNf.setValorIcmsStItem(xmlAcess.icmsSt());
            itemNf.setCustoAquisicaoTotal(calc.custoAquisicaoTotal());
            itemNf.setCustoUnitarioEfetivo(calc.custoUnitarioEfetivo());
            itemNf.setNivelReconhecimento(limit(
                    itemReq.nivelReconhecimento() == null ? acao : itemReq.nivelReconhecimento(), 30));
            itemNf.setProdutoCriadoNaEntrada(criarNovo);
            itensPersistir.add(itemNf);

            movimentacoesPendentes.add(new ItemEstoquePendente(
                    produto,
                    calc.quantidadeEstoqueEntrada(),
                    saldoAnterior,
                    saldoPosterior,
                    calc.custoUnitarioEfetivo(),
                    custoAnterior,
                    calc.novoCustoMedio(),
                    calc.custoAquisicaoTotal(),
                    "Entrada NF-e " + parsed.numero() + " (fator " + calc.fatorConversao() + ")"));
        }

        nf.setItens(itensPersistir);
        NotaFiscalEntrada salva = nfRepository.save(nf);

        for (ItemEstoquePendente mov : movimentacoesPendentes) {
            estoqueMovimentacaoService.registrar(
                    mov.produto(),
                    TipoMovimentacaoEstoque.ENTRADA,
                    mov.quantidade(),
                    mov.saldoAnterior(),
                    mov.saldoPosterior(),
                    "NotaFiscalEntrada",
                    salva.getIdNfEntrada(),
                    mov.motivo(),
                    usuarioId,
                    mov.custoUnitario(),
                    mov.custoMedioAnterior(),
                    mov.custoMedioPosterior(),
                    mov.custoTotal());
        }

        if (Boolean.TRUE.equals(body.gerarContasPagar())) {
            gerarContasPagarEntrada(salva, fornecedor, body, parsed, empresaId, filialId, agora);
        }

        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("NFE_XML_EFETIVADA", "NotaFiscalEntrada",
                    salva.getIdNfEntrada(), "Compras", null,
                    "chave=" + salva.getChaveAcesso() + ";numero=" + salva.getNumero()
                            + ";fornecedor=" + fornecedor.getIdFornecedor()
                            + ";itens=" + itensPersistir.size()
                            + ";produtosCriados=" + produtosCriados
                            + ";valor=" + salva.getValorTotal(),
                    request, "Efetivacao transacional de entrada NF-e via XML.");
        }
        initializeNota(salva);
        return salva;
    }

    @Transactional(readOnly = true)
    public List<ProdutoFornecedorResponseDTO> listarDePara(Long empresaId, Long filialId) {
        return produtoFornecedorRepository.findByEmpresaIdAndFilialIdOrderByAtualizadoEmDesc(empresaId, filialId)
                .stream()
                .map(pf -> new ProdutoFornecedorResponseDTO(
                        pf.getIdProdutoFornecedor(),
                        pf.getFornecedor().getIdFornecedor(),
                        pf.getFornecedor().getRazaoSocial(),
                        pf.getFornecedor().getCnpj(),
                        pf.getCodigoFornecedor(),
                        pf.getProduto().getIdProduto(),
                        pf.getProduto().getCodigoInterno(),
                        pf.getProduto().getDescricao(),
                        pf.getUnidadeCompra(),
                        pf.getUnidadeEstoque(),
                        pf.getFatorConversao(),
                        pf.getUltimoCusto(),
                        pf.getUltimaCompraEm(),
                        pf.isAtivo()))
                .toList();
    }

    private Fornecedor resolverOuCriarFornecedor(
            NfeXmlEfetivacaoRequestDTO body,
            NfeXmlParserService.ParsedNfe parsed,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        if (body.fornecedorId() != null) {
            return fornecedorRepository.findByIdFornecedorAndEmpresaIdAndFilialId(body.fornecedorId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Fornecedor informado nao pertence a filial ativa."));
        }
        Optional<Fornecedor> existentePorCnpj = fornecedorRepository
                .findByCnpjAndEmpresaIdAndFilialId(parsed.cnpjEmitente(), empresaId, filialId);
        if (existentePorCnpj.isPresent()) {
            return existentePorCnpj.get();
        }
        NfeXmlEfetivacaoRequestDTO.FornecedorNovoDTO novoDto = body.fornecedorNovo();
        if (novoDto == null) {
            throw new IllegalArgumentException(
                    "Fornecedor do XML nao cadastrado. Confirme os dados para criacao do fornecedor.");
        }
        String cnpjNorm = digitsOnly(novoDto.cnpj());
        if (!Objects.equals(cnpjNorm, parsed.cnpjEmitente())) {
            throw new IllegalArgumentException("CNPJ do fornecedor diverge do emitente do XML.");
        }
        Endereco end = new Endereco();
        end.setCep(limit(novoDto.cep() == null || novoDto.cep().isBlank() ? "00000-000" : novoDto.cep(), 9));
        end.setLogradouro(limit(novoDto.logradouro(), 100));
        end.setNumero(limit(novoDto.numero(), 10));
        end.setComplemento(limit(novoDto.complemento(), 100));
        end.setBairro(limit(novoDto.bairro(), 100));
        end.setCidade(limit(novoDto.cidade(), 45));
        end.setUf(limit(novoDto.uf(), 2));
        end.setEstado(limit(novoDto.uf(), 45));
        end.setEmpresaId(empresaId);
        end.setFilialId(filialId);

        Fornecedor fornecedor = new Fornecedor();
        fornecedor.setStatus(1);
        fornecedor.setRazaoSocial(limit(novoDto.razaoSocial(), 100));
        fornecedor.setNomeFantasia(limit(
                novoDto.nomeFantasia() == null || novoDto.nomeFantasia().isBlank()
                        ? novoDto.razaoSocial()
                        : novoDto.nomeFantasia(),
                45));
        fornecedor.setCnpj(cnpjNorm);
        fornecedor.setInscricaoEstadual(limit(novoDto.inscricaoEstadual(), 20));
        String fone = digitsOnly(novoDto.telefone());
        fornecedor.setTelefone(limit(fone.isBlank() ? "0000000000" : fone, 15));
        fornecedor.setEmpresaId(empresaId);
        fornecedor.setFilialId(filialId);
        fornecedor.setDataCadastro(LocalDateTime.now());
        fornecedor.setEndereco(end);
        Fornecedor salvo = fornecedorRepository.save(fornecedor);

        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("FORNECEDOR_CRIADO_NFE", "Fornecedor",
                    salvo.getIdFornecedor(), "Compras", null,
                    "cnpj=" + salvo.getCnpj() + ";razao=" + salvo.getRazaoSocial(),
                    request, "Fornecedor cadastrado automaticamente na efetivacao da NF-e.");
        }
        return salvo;
    }

    private Produto criarNovoProdutoNaEntrada(
            NfeXmlItemEfetivacaoDTO itemReq,
            Fornecedor fornecedor,
            Long empresaId,
            Long filialId,
            LocalDateTime agora) {
        String descricao = itemReq.descricaoComercial() != null && !itemReq.descricaoComercial().isBlank()
                ? itemReq.descricaoComercial().trim()
                : (itemReq.descricaoXml() == null ? "" : itemReq.descricaoXml().trim());
        if (descricao.isBlank()) {
            throw new IllegalArgumentException(
                    "Descricao comercial obrigatoria para criar produto do item " + itemReq.codigoFornecedor());
        }
        if (itemReq.precoVenda() == null || itemReq.precoVenda().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Preco de venda maior que zero e obrigatorio para criar produto (" + descricao + ").");
        }
        Categoria categoria = resolverCategoria(itemReq.categoriaId(), empresaId, filialId);
        String eanNorm = normalizeEan(itemReq.eanXml());
        String eanValido = eanNorm != null && NfeXmlParserService.isValidGtin(eanNorm) ? eanNorm : null;
        if (eanValido != null
                && !produtoRepository.findAllByCodigoBarrasAndEmpresaIdAndFilialId(eanValido, empresaId, filialId).isEmpty()) {
            throw new IllegalArgumentException(
                    "Ja existe produto cadastrado com o EAN " + eanValido + " nesta filial. Vincule ao existente.");
        }

        Produto p = new Produto();
        p.setDescricao(limit(descricao, 160));
        p.setCodigoBarras(eanValido);
        p.setCodigoInterno(gerarProximoCodigoInterno(empresaId, filialId));
        p.setCodigoOriginal(limit(itemReq.codigoFornecedor(), 60));
        p.setMarca(limit(itemReq.marca(), 45));
        p.setUnidadeMedida(limit(
                itemReq.unidadeEstoque() != null && !itemReq.unidadeEstoque().isBlank()
                        ? itemReq.unidadeEstoque().toUpperCase(Locale.ROOT)
                        : (itemReq.unidadeComercial() != null ? itemReq.unidadeComercial().toUpperCase(Locale.ROOT) : "UN"),
                10));
        p.setNcm(limit(itemReq.ncm(), 12));
        p.setCfop(limit(itemReq.cfop(), 12));
        p.setCusto(BigDecimal.ZERO);
        p.setQuantidadeEstoque(BigDecimal.ZERO.setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP));
        p.setEstoqueMinimo(itemReq.estoqueMinimo() != null && itemReq.estoqueMinimo().signum() >= 0
                ? itemReq.estoqueMinimo().setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(ESCALA_ESTOQUE, RoundingMode.HALF_UP));
        p.setValorVenda(itemReq.precoVenda().setScale(2, RoundingMode.HALF_UP));
        p.setStatus(1);
        p.setDataAquisicao(agora);
        p.setEmpresaId(empresaId);
        p.setFilialId(filialId);
        p.setFornecedor(fornecedor);
        p.setCategoria(categoria);
        return produtoRepository.save(p);
    }

    private Categoria resolverCategoria(Long categoriaId, Long empresaId, Long filialId) {
        if (categoriaId != null) {
            return categoriaRepository.findVisibleById(categoriaId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Categoria #" + categoriaId + " nao encontrada no tenant."));
        }
        return categoriaRepository.findVisibleToTenant(empresaId, filialId).stream()
                .filter(c -> c.getStatus() != 0)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Selecione uma categoria para cadastrar novos produtos da NF-e."));
    }

    private String gerarProximoCodigoInterno(Long empresaId, Long filialId) {
        long seq = produtoRepository.countByEmpresaIdAndFilialId(empresaId, filialId) + 1;
        String candidate = String.format(Locale.ROOT, "PRD-%d-%06d", filialId, seq);
        while (produtoRepository.existsByCodigoInternoAndEmpresaIdAndFilialId(candidate, empresaId, filialId)) {
            seq++;
            candidate = String.format(Locale.ROOT, "PRD-%d-%06d", filialId, seq);
        }
        return candidate;
    }

    private void salvarOuAtualizarDePara(
            Long empresaId,
            Long filialId,
            Fornecedor fornecedor,
            Produto produto,
            NfeXmlItemEfetivacaoDTO itemReq,
            BigDecimal fatorConversao,
            BigDecimal ultimoCusto,
            LocalDateTime agora,
            String ator,
            HttpServletRequest request) {
        Optional<ProdutoFornecedor> existenteOpt = produtoFornecedorRepository
                .findByEmpresaIdAndFilialIdAndFornecedorIdFornecedorAndCodigoFornecedorAndAtivoTrue(
                        empresaId, filialId, fornecedor.getIdFornecedor(), itemReq.codigoFornecedor());
        if (existenteOpt.isPresent()) {
            ProdutoFornecedor existente = existenteOpt.get();
            boolean produtoAlterado = !Objects.equals(existente.getProduto().getIdProduto(), produto.getIdProduto());
            boolean fatorAlterado = existente.getFatorConversao() != null
                    && existente.getFatorConversao().compareTo(fatorConversao) != 0;
            if ((produtoAlterado || fatorAlterado) && !Boolean.TRUE.equals(itemReq.confirmarAtualizacaoDePara())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Alteracao do vinculo De-Para ou fator de conversao para o codigo "
                                + itemReq.codigoFornecedor() + " exige confirmacao explicita.");
            }
            String anterior = "produto=" + existente.getProduto().getIdProduto() + ";fator=" + existente.getFatorConversao();
            existente.setProduto(produto);
            existente.setFatorConversao(fatorConversao);
            existente.setUnidadeCompra(limit(itemReq.unidadeComercial(), 20));
            existente.setUnidadeEstoque(limit(
                    itemReq.unidadeEstoque() != null ? itemReq.unidadeEstoque() : produto.getUnidadeMedida(), 20));
            existente.setUltimoCusto(ultimoCusto);
            existente.setUltimaCompraEm(agora);
            existente.setAtualizadoPor(ator);
            produtoFornecedorRepository.save(existente);
            if ((produtoAlterado || fatorAlterado) && auditTrailService != null) {
                auditTrailService.registrarPrivacidade("DE_PARA_ATUALIZADO", "ProdutoFornecedor",
                        existente.getIdProdutoFornecedor(), "Compras", anterior,
                        "produto=" + produto.getIdProduto() + ";fator=" + fatorConversao,
                        request, "Vinculo produto-fornecedor atualizado com confirmacao.");
            }
            return;
        }
        ProdutoFornecedor novo = new ProdutoFornecedor();
        novo.setEmpresaId(empresaId);
        novo.setFilialId(filialId);
        novo.setFornecedor(fornecedor);
        novo.setCodigoFornecedor(limit(itemReq.codigoFornecedor(), 60));
        novo.setProduto(produto);
        novo.setUnidadeCompra(limit(itemReq.unidadeComercial(), 20));
        novo.setUnidadeEstoque(limit(
                itemReq.unidadeEstoque() != null ? itemReq.unidadeEstoque() : produto.getUnidadeMedida(), 20));
        novo.setFatorConversao(fatorConversao);
        novo.setUltimoCusto(ultimoCusto);
        novo.setUltimaCompraEm(agora);
        novo.setAtivo(true);
        novo.setCriadoPor(ator);
        novo.setAtualizadoPor(ator);
        produtoFornecedorRepository.save(novo);
    }

    private void gerarContasPagarEntrada(
            NotaFiscalEntrada nf,
            Fornecedor fornecedor,
            NfeXmlEfetivacaoRequestDTO body,
            NfeXmlParserService.ParsedNfe parsed,
            Long empresaId,
            Long filialId,
            LocalDateTime agora) {
        Long categoriaContaPagarIdValidada = null;
        if (body.categoriaContaPagarId() != null) {
            categoriaContaPagarIdValidada = categoriaRepository
                    .findVisibleById(body.categoriaContaPagarId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Categoria #" + body.categoriaContaPagarId() + " nao encontrada no tenant."))
                    .getIdCategoria();
        }
        List<NfeXmlDuplicataDTO> dups = body.duplicatas() != null && !body.duplicatas().isEmpty()
                ? body.duplicatas()
                : parsed.duplicatas();
        LocalDate emissao = parsed.dataEmissao().toLocalDate();
        String grupo = "NFE-" + nf.getIdNfEntrada();
        if (dups == null || dups.isEmpty()) {
            ContaPagar cp = new ContaPagar();
            cp.setFornecedorId(fornecedor.getIdFornecedor());
            cp.setCategoriaId(categoriaContaPagarIdValidada);
            cp.setEmpresaId(empresaId);
            cp.setFilialId(filialId);
            cp.setNfEntradaId(nf.getIdNfEntrada());
            cp.setDescricao(limit("NF-e " + nf.getNumero() + " - " + fornecedor.getRazaoSocial(), 160));
            cp.setValor(nf.getValorTotal());
            cp.setValorPago(BigDecimal.ZERO);
            cp.setSaldo(nf.getValorTotal());
            cp.setVencimento(emissao.plusDays(30));
            cp.setDataEmissao(emissao);
            cp.setDataCompetencia(emissao);
            cp.setStatus(FinanceiroStatus.ABERTO);
            cp.setNumeroParcela(1);
            cp.setTotalParcelas(1);
            cp.setGrupoParcelamento(grupo);
            cp.setCriadoEm(agora);
            contaPagarRepository.save(cp);
            return;
        }
        int total = dups.size();
        for (int i = 0; i < total; i++) {
            NfeXmlDuplicataDTO dup = dups.get(i);
            if (dup == null || dup.valor() == null || dup.valor().signum() <= 0) {
                throw new IllegalArgumentException("Duplicata #" + (i + 1) + " possui valor invalido para Contas a Pagar.");
            }
            ContaPagar cp = new ContaPagar();
            cp.setFornecedorId(fornecedor.getIdFornecedor());
            cp.setCategoriaId(categoriaContaPagarIdValidada);
            cp.setEmpresaId(empresaId);
            cp.setFilialId(filialId);
            cp.setNfEntradaId(nf.getIdNfEntrada());
            cp.setDescricao(limit("NF-e " + nf.getNumero() + " (" + (i + 1) + "/" + total + ") - "
                    + fornecedor.getRazaoSocial(), 160));
            cp.setValor(dup.valor().setScale(2, RoundingMode.HALF_UP));
            cp.setValorPago(BigDecimal.ZERO);
            cp.setSaldo(dup.valor().setScale(2, RoundingMode.HALF_UP));
            cp.setVencimento(dup.vencimento() != null ? dup.vencimento() : emissao.plusDays(30L * (i + 1)));
            cp.setDataEmissao(emissao);
            cp.setDataCompetencia(emissao);
            cp.setStatus(FinanceiroStatus.ABERTO);
            cp.setNumeroParcela(i + 1);
            cp.setTotalParcelas(total);
            cp.setGrupoParcelamento(grupo);
            cp.setCriadoEm(agora);
            contaPagarRepository.save(cp);
        }
    }

    private Map<Integer, NfeXmlParserService.ParsedItem> indexarItensParsed(
            List<NfeXmlParserService.ParsedItem> parsedItens, int requestSize) {
        if (parsedItens == null || parsedItens.size() != requestSize) {
            throw new IllegalArgumentException(
                    "Quantidade de itens enviada (" + requestSize + ") diverge do XML original ("
                            + (parsedItens == null ? 0 : parsedItens.size()) + ").");
        }
        Map<Integer, NfeXmlParserService.ParsedItem> map = new LinkedHashMap<>();
        for (NfeXmlParserService.ParsedItem pi : parsedItens) {
            map.put(pi.numeroItem(), pi);
        }
        return map;
    }

    private NfeXmlParserService.ParsedItem validarConferenciaComercialItem(
            NfeXmlItemEfetivacaoDTO itemReq,
            Map<Integer, NfeXmlParserService.ParsedItem> parsedPorNumero) {
        NfeXmlParserService.ParsedItem parsed = parsedPorNumero.remove(itemReq.numeroItem());
        if (parsed == null) {
            throw new IllegalArgumentException(
                    "Item #" + itemReq.numeroItem() + " ausente ou duplicado em relacao ao XML original.");
        }
        if (itemReq.quantidadeComercial() == null
                || itemReq.quantidadeComercial().compareTo(parsed.quantidadeComercial()) != 0
                || itemReq.valorProdutosItem() == null
                || itemReq.valorProdutosItem().compareTo(parsed.valorProdutosItem()) != 0
                || itemReq.codigoFornecedor() == null
                || !Objects.equals(itemReq.codigoFornecedor().trim(), parsed.codigoFornecedor().trim())) {
            throw new IllegalArgumentException(
                    "Dados comerciais do item #" + itemReq.numeroItem() + " divergem do XML original.");
        }
        return parsed;
    }

    private List<Produto> buscarSimilares(List<Produto> catalogo, String codigoFornecedor, String descricaoXml) {
        String codLower = codigoFornecedor == null ? "" : codigoFornecedor.trim().toLowerCase(Locale.ROOT);
        String descNorm = normalizeText(descricaoXml);
        List<Produto> matches = new ArrayList<>();
        for (Produto p : catalogo) {
            if (p.getStatus() == 0) continue;
            if (!codLower.isEmpty() && ((p.getCodigoOriginal() != null && p.getCodigoOriginal().equalsIgnoreCase(codLower))
                    || (p.getCodigoInterno() != null && p.getCodigoInterno().equalsIgnoreCase(codLower)))) {
                matches.add(p);
                continue;
            }
            if (!descNorm.isEmpty() && normalizeText(p.getDescricao()).equals(descNorm)) {
                matches.add(p);
            }
        }
        return matches;
    }

    private String resolverCnpjFilialAtiva(Long empresaId, Long filialId) {
        return filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .map(f -> {
                    if (f.getCnpj() != null && !f.getCnpj().isBlank()) {
                        return digitsOnly(f.getCnpj());
                    }
                    return f.getEmpresa() != null && f.getEmpresa().getCnpj() != null
                            ? digitsOnly(f.getEmpresa().getCnpj())
                            : null;
                })
                .orElse(null);
    }

    private void initializeNota(NotaFiscalEntrada n) {
        org.hibernate.Hibernate.initialize(n.getFornecedor());
        org.hibernate.Hibernate.initialize(n.getItens());
        if (n.getItens() != null) {
            n.getItens().forEach(i -> org.hibernate.Hibernate.initialize(i.getProduto()));
        }
    }

    private String normalizeText(String raw) {
        if (raw == null) return "";
        return Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private String normalizeEan(String raw) {
        if (raw == null || raw.isBlank() || "SEM GTIN".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return raw.trim();
    }

    private String digitsOnly(String raw) {
        return raw == null ? "" : raw.replaceAll("\\D", "");
    }

    private String limit(String raw, int max) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String normalizeIdempotencyKey(String value) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        if (trimmed.length() > 128) {
            throw new IllegalArgumentException("Idempotency-Key excede 128 caracteres.");
        }
        return trimmed;
    }

    private String efetivacaoPayloadHash(NfeXmlEfetivacaoRequestDTO body) {
        StringBuilder sb = new StringBuilder()
                .append(body.chaveAcesso()).append('|')
                .append(body.fornecedorId()).append('|')
                .append(body.gerarContasPagar()).append('|');
        for (NfeXmlItemEfetivacaoDTO item : body.itens()) {
            sb.append(item.numeroItem()).append(':').append(item.codigoFornecedor()).append(':')
                    .append(item.acao()).append(':').append(item.produtoId()).append(':')
                    .append(item.fatorConversao()).append(':').append(item.precoVenda()).append('|');
        }
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel", ex);
        }
    }

    private BigDecimal somarValorProdutosItens(NfeXmlParserService.ParsedNfe parsed) {
        return parsed.itens().stream()
                .map(NfeXmlParserService.ParsedItem::valorProdutosItem)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private boolean deveRatearCabecalho(NfeXmlParserService.ParsedNfe parsed) {
        return parsed.itens().stream()
                .allMatch(i -> i.valorFreteItem().signum() == 0 && i.valorSeguroItem().signum() == 0
                        && i.valorOutrosItem().signum() == 0 && i.valorDescontoItem().signum() == 0);
    }

    private ValoresAcessoriosItem resolverValoresAcessoriosXml(
            NfeXmlParserService.ParsedNfe parsed,
            NfeXmlParserService.ParsedItem item,
            BigDecimal somaVProdItens,
            boolean usarRateioCabecalho) {
        BigDecimal frete = item.valorFreteItem();
        BigDecimal seguro = item.valorSeguroItem();
        BigDecimal outros = item.valorOutrosItem();
        BigDecimal desconto = item.valorDescontoItem();
        if (usarRateioCabecalho && somaVProdItens.signum() > 0) {
            BigDecimal peso = item.valorProdutosItem().divide(somaVProdItens, 6, RoundingMode.HALF_UP);
            if (parsed.valorFrete().signum() > 0) frete = parsed.valorFrete().multiply(peso).setScale(2, RoundingMode.HALF_UP);
            if (parsed.valorSeguro().signum() > 0) seguro = parsed.valorSeguro().multiply(peso).setScale(2, RoundingMode.HALF_UP);
            if (parsed.outrasDespesas().signum() > 0) outros = parsed.outrasDespesas().multiply(peso).setScale(2, RoundingMode.HALF_UP);
            if (parsed.valorDesconto().signum() > 0) desconto = parsed.valorDesconto().multiply(peso).setScale(2, RoundingMode.HALF_UP);
        }
        return new ValoresAcessoriosItem(
                nvl(desconto), nvl(frete), nvl(seguro), nvl(outros),
                nvl(item.valorIpiItem()), nvl(item.valorIcmsStItem()));
    }

    private void validarValoresAcessoriosItem(NfeXmlItemEfetivacaoDTO itemReq, ValoresAcessoriosItem xmlAcess) {
        if (diverge(itemReq.valorDescontoItem(), xmlAcess.desconto())
                || diverge(itemReq.valorFreteItem(), xmlAcess.frete())
                || diverge(itemReq.valorSeguroItem(), xmlAcess.seguro())
                || diverge(itemReq.valorOutrosItem(), xmlAcess.outros())
                || diverge(itemReq.valorIpiItem(), xmlAcess.ipi())
                || diverge(itemReq.valorIcmsStItem(), xmlAcess.icmsSt())) {
            throw new IllegalArgumentException(
                    "Valores fiscais e acessorios do item #" + itemReq.numeroItem() + " divergem do XML original.");
        }
    }

    private boolean diverge(BigDecimal informado, BigDecimal esperadoXml) {
        return informado != null && informado.compareTo(nvl(esperadoXml)) != 0;
    }

    public static void validarXmlSeguro(String rawXml) {
        if (rawXml == null || rawXml.isBlank()) {
            throw new IllegalArgumentException("Conteudo XML obrigatorio.");
        }
        byte[] bytes = rawXml.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_XML_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "Arquivo XML excede o limite de 2 MB.");
        }
        if (XXE_DECLARATION_PATTERN.matcher(rawXml).find()) {
            throw new IllegalArgumentException(
                    "XML contem declaracao DOCTYPE ou ENTITY nao permitida (protecao XXE).");
        }
    }

    private record ValoresAcessoriosItem(
            BigDecimal desconto,
            BigDecimal frete,
            BigDecimal seguro,
            BigDecimal outros,
            BigDecimal ipi,
            BigDecimal icmsSt) {
    }

    private record ItemEstoquePendente(
            Produto produto,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            BigDecimal custoUnitario,
            BigDecimal custoMedioAnterior,
            BigDecimal custoMedioPosterior,
            BigDecimal custoTotal,
            String motivo) {
    }
}
