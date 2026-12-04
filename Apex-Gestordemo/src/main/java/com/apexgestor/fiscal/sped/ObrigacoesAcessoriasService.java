package com.apexgestor.fiscal.sped;

import Model.Filial;
import Model.NotaFiscalEntrada;
import Model.Produto;
import Repository.FilialRepository;
import Repository.NotaFiscalEntradaRepository;
import Repository.ProdutoRepository;
import com.apexgestor.fiscal.dto.FiscalDtos.AlertaValidacaoContabil;
import com.apexgestor.fiscal.dto.FiscalDtos.RelatorioValidacaoContabil;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.ExportacaoContabilLote;
import com.apexgestor.fiscal.model.IbptTabelaTributos;
import com.apexgestor.fiscal.model.NotaFiscalEvento;
import com.apexgestor.fiscal.model.NotaFiscalInutilizacao;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.StatusNotaFiscal;
import com.apexgestor.fiscal.repository.ExportacaoContabilLoteRepository;
import com.apexgestor.fiscal.repository.IbptTabelaTributosRepository;
import com.apexgestor.fiscal.repository.NotaFiscalEventoRepository;
import com.apexgestor.fiscal.repository.NotaFiscalInutilizacaoRepository;
import com.apexgestor.fiscal.repository.NotaFiscalSaidaRepository;
import com.apexgestor.fiscal.service.ConfiguracaoFiscalService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servico de obrigacoes acessorias brasileiras:
 * - Validador pre-exportacao (NCM, CFOP, IBGE, CNPJ, quebras de numeracao)
 * - Importador de tabela IBPT (Lei 12.741/2012)
 * - Geradores SPED EFD ICMS/IPI (Blocos 0, C, E, H, 9), EFD Contribuicoes (Blocos 0, C, M, 9)
 *   e Sintegra (Registros 10, 11, 50, 54, 74, 75, 90)
 * - Pacote mensal do Portal do Contador em ZIP com manifesto SHA-256
 */
@Service
public class ObrigacoesAcessoriasService {

    private static final DateTimeFormatter SPED_DATE = DateTimeFormatter.ofPattern("ddMMyyyy");
    private static final DateTimeFormatter SINTEGRA_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter IBPT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final FilialRepository filialRepository;
    private final ProdutoRepository produtoRepository;
    private final NotaFiscalSaidaRepository notaSaidaRepository;
    private final NotaFiscalEntradaRepository notaEntradaRepository;
    private final NotaFiscalEventoRepository eventoRepository;
    private final NotaFiscalInutilizacaoRepository inutilizacaoRepository;
    private final IbptTabelaTributosRepository ibptRepository;
    private final ExportacaoContabilLoteRepository exportacaoRepository;
    private final ConfiguracaoFiscalService configService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ObrigacoesAcessoriasService(
            FilialRepository filialRepository,
            ProdutoRepository produtoRepository,
            NotaFiscalSaidaRepository notaSaidaRepository,
            NotaFiscalEntradaRepository notaEntradaRepository,
            NotaFiscalEventoRepository eventoRepository,
            NotaFiscalInutilizacaoRepository inutilizacaoRepository,
            IbptTabelaTributosRepository ibptRepository,
            ExportacaoContabilLoteRepository exportacaoRepository,
            ConfiguracaoFiscalService configService) {
        this.filialRepository = filialRepository;
        this.produtoRepository = produtoRepository;
        this.notaSaidaRepository = notaSaidaRepository;
        this.notaEntradaRepository = notaEntradaRepository;
        this.eventoRepository = eventoRepository;
        this.inutilizacaoRepository = inutilizacaoRepository;
        this.ibptRepository = ibptRepository;
        this.exportacaoRepository = exportacaoRepository;
        this.configService = configService;
    }

    public record ExportacaoResult(
            Long idExportacao,
            String nomeArquivo,
            String conteudoTexto,
            byte[] conteudoBytes,
            String sha256,
            RelatorioValidacaoContabil validacao) {
    }

    @Transactional
    public int importarIbptCsv(String uf, String versaoTabela, String csvContent) {
        if (uf == null || uf.trim().length() != 2) {
            throw new IllegalArgumentException("UF valida de 2 caracteres e obrigatoria para importar tabela IBPT.");
        }
        if (csvContent == null || csvContent.isBlank()) {
            throw new IllegalArgumentException("Conteudo CSV IBPT vazio.");
        }
        String ufUpper = uf.trim().toUpperCase();
        String versao = nonBlank(versaoTabela, "IBPT-MANUAL");
        int imported = 0;

        String[] lines = csvContent.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || (i == 0 && line.toLowerCase().startsWith("codigo"))) {
                continue;
            }
            String[] cols = line.split(";", -1);
            if (cols.length < 10) {
                continue;
            }
            String ncm = digitsOnly(cols[0]);
            if (ncm.isEmpty()) {
                continue;
            }
            String ex = cols[1].trim();
            String desc = cols[3].trim();
            BigDecimal nacFed = parseDecimal(cols[4]);
            BigDecimal impFed = parseDecimal(cols[5]);
            BigDecimal est = parseDecimal(cols[6]);
            BigDecimal mun = parseDecimal(cols[7]);
            LocalDate vigIni = LocalDate.parse(cols[8].trim(), IBPT_DATE);
            LocalDate vigFim = LocalDate.parse(cols[9].trim(), IBPT_DATE);
            String fonte = cols.length > 12 && !cols[12].isBlank() ? cols[12].trim() : "IBPT";

            IbptTabelaTributos entity = ibptRepository
                    .findByNcmAndExTipiAndUfAndVigenciaInicio(ncm, ex, ufUpper, vigIni)
                    .orElseGet(IbptTabelaTributos::new);
            entity.setNcm(ncm);
            entity.setExTipi(ex);
            entity.setUf(ufUpper);
            entity.setDescricao(limit(desc, 255));
            entity.setAliqNacionalFederal(nacFed);
            entity.setAliqImportadosFederal(impFed);
            entity.setAliqEstadual(est);
            entity.setAliqMunicipal(mun);
            entity.setVigenciaInicio(vigIni);
            entity.setVigenciaFim(vigFim);
            entity.setVersaoTabela(limit(versao, 30));
            entity.setFonte(limit(fonte, 80));
            ibptRepository.save(entity);
            imported++;
        }
        return imported;
    }

    @Transactional(readOnly = true)
    public RelatorioValidacaoContabil validarCompetencia(Long empresaId, Long filialId, YearMonth competencia) {
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);

        LocalDateTime inicio = competencia.atDay(1).atStartOfDay();
        LocalDateTime fim = competencia.atEndOfMonth().atTime(23, 59, 59);
        List<NotaFiscalSaida> notasSaida = notaSaidaRepository
                .findByEmpresaIdAndFilialIdAndDataEmissaoBetweenOrderByDataEmissaoAscNumeroAsc(
                        empresaId, filialId, inicio, fim);
        List<NotaFiscalInutilizacao> inutilizacoes = inutilizacaoRepository
                .findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(empresaId, filialId);
        List<Produto> produtos = produtoRepository.findByEmpresaIdAndFilialIdOrderByDescricaoAsc(empresaId, filialId);

        List<AlertaValidacaoContabil> alertas = new ArrayList<>();

        if (digitsOnly(filial.getCnpj()).length() != 14) {
            alertas.add(new AlertaValidacaoContabil("ERRO", "CNPJ_FILIAL_INVALIDO",
                    "Filial " + filialId, "CNPJ da filial ausente ou invalido (14 digitos obrigatorios)."));
        }
        if (digitsOnly(cfg.getCodigoMunicipioIbge()).length() != 7) {
            alertas.add(new AlertaValidacaoContabil("ERRO", "IBGE_MUNICIPIO_AUSENTE",
                    "Filial " + filialId, "Codigo do municipio IBGE (7 digitos) ausente na configuracao fiscal."));
        }

        for (Produto prod : produtos) {
            if (prod.getStatus() == 1 && digitsOnly(prod.getNcm()).length() != 8) {
                alertas.add(new AlertaValidacaoContabil("ERRO", "PRODUTO_NCM_INVALIDO",
                        "Produto #" + prod.getIdProduto() + " (" + prod.getDescricao() + ")",
                        "NCM ausente ou diferente de 8 digitos: '" + nonBlank(prod.getNcm(), "") + "'."));
            }
        }

        Map<String, List<Long>> numerosPorSerieModelo = new HashMap<>();
        for (NotaFiscalSaida nf : notasSaida) {
            if (nf.getStatusSefaz() == StatusNotaFiscal.REJEITADA) {
                continue;
            }
            String key = nf.getModelo() + "-" + nf.getSerie();
            numerosPorSerieModelo.computeIfAbsent(key, k -> new ArrayList<>()).add(nf.getNumero());

            for (NotaFiscalSaidaItem item : nf.getItens()) {
                if (digitsOnly(item.getNcm()).length() != 8) {
                    alertas.add(new AlertaValidacaoContabil("ERRO", "ITEM_NCM_INVALIDO",
                            "NF " + nf.getModelo() + "/" + nf.getNumero() + " item " + item.getNumeroItem(),
                            "NCM invalido no item: '" + item.getNcm() + "'."));
                }
                if (digitsOnly(item.getCfop()).length() != 4) {
                    alertas.add(new AlertaValidacaoContabil("ERRO", "ITEM_CFOP_INVALIDO",
                            "NF " + nf.getModelo() + "/" + nf.getNumero() + " item " + item.getNumeroItem(),
                            "CFOP invalido no item: '" + item.getCfop() + "'."));
                }
            }
            if (nf.getStatusSefaz() == StatusNotaFiscal.CONTINGENCIA) {
                alertas.add(new AlertaValidacaoContabil("ALERTA", "NF_CONTINGENCIA_PENDENTE",
                        "NF " + nf.getModelo() + "/" + nf.getNumero(),
                        "Nota emitida em contingencia ainda pendente de autorizacao SEFAZ."));
            }
        }

        // Detecta quebras de numeracao nao cobertas por inutilizacao
        for (Map.Entry<String, List<Long>> entry : numerosPorSerieModelo.entrySet()) {
            String[] parts = entry.getKey().split("-");
            String modelo = parts[0];
            int serie = Integer.parseInt(parts[1]);
            List<Long> nums = entry.getValue().stream().distinct().sorted().toList();
            for (int i = 1; i < nums.size(); i++) {
                long prev = nums.get(i - 1);
                long curr = nums.get(i);
                for (long gap = prev + 1; gap < curr; gap++) {
                    long missingNum = gap;
                    boolean inutilizado = inutilizacoes.stream().anyMatch(inut ->
                            modelo.equals(inut.getModelo())
                                    && serie == inut.getSerie()
                                    && missingNum >= inut.getNumeroInicial()
                                    && missingNum <= inut.getNumeroFinal()
                                    && "HOMOLOGADA".equals(inut.getStatusSefaz()));
                    if (!inutilizado) {
                        alertas.add(new AlertaValidacaoContabil("ERRO", "QUEBRA_NUMERACAO_NAO_INUTILIZADA",
                                "Modelo " + modelo + " Serie " + serie + " Numero " + missingNum,
                                "Salto de numeracao sem registro de inutilizacao homologado."));
                    }
                }
            }
        }

        boolean apto = alertas.stream().noneMatch(a -> "ERRO".equals(a.severidade()));
        return new RelatorioValidacaoContabil(
                competencia.toString(),
                apto,
                notasSaida.size(),
                alertas.size(),
                alertas);
    }

    @Transactional
    public ExportacaoResult gerarSpedEfdIcmsIpi(
            Long empresaId,
            Long filialId,
            YearMonth competencia,
            String actorLogin) {
        RelatorioValidacaoContabil validacao = validarCompetencia(empresaId, filialId, competencia);
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);

        LocalDate dtIni = competencia.atDay(1);
        LocalDate dtFim = competencia.atEndOfMonth();
        List<NotaFiscalSaida> notasSaida = notaSaidaRepository
                .findByEmpresaIdAndFilialIdAndDataEmissaoBetweenOrderByDataEmissaoAscNumeroAsc(
                        empresaId, filialId, dtIni.atStartOfDay(), dtFim.atTime(23, 59, 59))
                .stream()
                .filter(n -> n.getStatusSefaz() == StatusNotaFiscal.AUTORIZADA
                        || n.getStatusSefaz() == StatusNotaFiscal.CANCELADA)
                .toList();
        List<NotaFiscalEntrada> notasEntrada = notaEntradaRepository
                .findByEmpresaIdAndFilialIdAndDataCompetenciaBetweenOrderByDataCompetenciaDesc(
                        empresaId, filialId, dtIni, dtFim);
        List<Produto> produtos = produtoRepository.findByEmpresaIdAndFilialIdOrderByDescricaoAsc(empresaId, filialId);

        List<String> lines = new ArrayList<>();
        // Bloco 0
        lines.add(spedLine("0000", "018", "0", dtIni.format(SPED_DATE), dtFim.format(SPED_DATE),
                nonBlank(filial.getRazaoSocial(), filial.getNome()),
                digitsOnly(filial.getCnpj()), "", nonBlank(cfg.getUf(), "SP"),
                digitsOnly(filial.getInscricaoEstadual()),
                nonBlank(cfg.getCodigoMunicipioIbge(), "3550308"),
                nonBlank(cfg.getInscricaoMunicipal(), ""), "", "A", "1"));
        lines.add(spedLine("0001", "0"));
        lines.add(spedLine("0005", nonBlank(filial.getNomeFantasia(), filial.getNome()),
                digitsOnly(nonBlank(cfg.getCep(), "01001000")),
                nonBlank(cfg.getLogradouro(), "RUA"),
                nonBlank(cfg.getNumero(), "SN"),
                nonBlank(cfg.getComplemento(), ""),
                nonBlank(cfg.getBairro(), "CENTRO"), "", "", nonBlank(cfg.getContadorEmail(), "")));
        lines.add(spedLine("0100",
                nonBlank(cfg.getContadorNome(), "CONTADOR RESPONSAVEL"),
                digitsOnly(nonBlank(cfg.getContadorCpf(), "00000000000")),
                nonBlank(cfg.getContadorCrc(), "CRC000000"),
                digitsOnly(nonBlank(cfg.getContadorCnpj(), "")),
                "", "", "", "", "", "", "", "", nonBlank(cfg.getContadorEmail(), ""),
                nonBlank(cfg.getCodigoMunicipioIbge(), "3550308")));

        Set<String> unidades = new HashSet<>();
        Set<String> produtosEmitidos = new HashSet<>();
        for (NotaFiscalSaida nf : notasSaida) {
            for (NotaFiscalSaidaItem item : nf.getItens()) {
                unidades.add(nonBlank(item.getUnidadeComercial(), "UN"));
                produtosEmitidos.add(item.getCodigoProduto());
            }
        }
        for (Produto prod : produtos) {
            unidades.add(nonBlank(prod.getUnidadeMedida(), "UN"));
        }
        if (unidades.isEmpty()) {
            unidades.add("UN");
        }
        for (String un : unidades.stream().sorted().toList()) {
            lines.add(spedLine("0190", un, "Unidade " + un));
        }

        Set<String> codigos0200 = new HashSet<>();
        for (Produto prod : produtos) {
            String cod = nonBlank(prod.getCodigoInterno(), String.valueOf(prod.getIdProduto()));
            codigos0200.add(cod);
            lines.add(spedLine("0200", cod, prod.getDescricao(), nonBlank(prod.getCodigoBarras(), ""),
                    "", nonBlank(prod.getUnidadeMedida(), "UN"), "00", digitsOnly(prod.getNcm()), "", "", "", ""));
        }
        for (NotaFiscalSaida nf : notasSaida) {
            for (NotaFiscalSaidaItem item : nf.getItens()) {
                if (codigos0200.add(item.getCodigoProduto())) {
                    lines.add(spedLine("0200", item.getCodigoProduto(), item.getDescricao(),
                            nonBlank(item.getGtin(), ""), "", nonBlank(item.getUnidadeComercial(), "UN"),
                            "00", digitsOnly(item.getNcm()), "", "", "", ""));
                }
            }
        }
        int bloco0Count = lines.size() + 1;
        lines.add(spedLine("0990", String.valueOf(bloco0Count)));

        // Bloco C
        int cStart = lines.size();
        boolean temDocBlocoC = !notasSaida.isEmpty() || !notasEntrada.isEmpty();
        lines.add(spedLine("C001", temDocBlocoC ? "0" : "1"));

        BigDecimal totalDebitosIcms = BigDecimal.ZERO;
        BigDecimal totalCreditosIcms = BigDecimal.ZERO;

        for (NotaFiscalSaida nf : notasSaida) {
            String codSit = nf.getStatusSefaz() == StatusNotaFiscal.CANCELADA ? "02" : "00";
            lines.add(spedLine("C100", "1", "0", "", nf.getModelo(), codSit,
                    String.valueOf(nf.getSerie()), String.valueOf(nf.getNumero()), nf.getChaveAcesso(),
                    nf.getDataEmissao().format(SPED_DATE), nf.getDataEmissao().format(SPED_DATE),
                    fmtDec(nf.getValorTotal()), "0", fmtDec(nf.getValorDesconto()), "0,00",
                    fmtDec(nf.getValorProdutos()), "9", fmtDec(nf.getValorFrete()), fmtDec(nf.getValorSeguro()),
                    fmtDec(nf.getValorOutros()), fmtDec(sumBaseIcms(nf)), fmtDec(nf.getValorIcms()),
                    fmtDec(sumBaseIcmsSt(nf)), fmtDec(nf.getValorIcmsSt()), fmtDec(nf.getValorIpi()),
                    fmtDec(nf.getValorPis()), fmtDec(nf.getValorCofins()), "0,00", "0,00"));

            if (!"02".equals(codSit)) {
                totalDebitosIcms = totalDebitosIcms.add(nf.getValorIcms());
                Map<String, List<NotaFiscalSaidaItem>> analitico = new LinkedHashMap<>();
                for (NotaFiscalSaidaItem item : nf.getItens()) {
                    if ("55".equals(nf.getModelo())) {
                        lines.add(spedLine("C170", String.valueOf(item.getNumeroItem()), item.getCodigoProduto(),
                                item.getDescricao(), fmtQty(item.getQuantidadeComercial()), item.getUnidadeComercial(),
                                fmtDec(item.getValorBruto()), fmtDec(item.getValorDesconto()), "0",
                                nonBlank(item.getCstIcms(), item.getCsosn()), item.getCfop(), "",
                                fmtDec(item.getBaseIcms()), fmtDec(item.getAliqIcms()), fmtDec(item.getValorIcms()),
                                fmtDec(item.getBaseIcmsSt()), "0,00", fmtDec(item.getValorIcmsSt()),
                                "0", nonBlank(item.getCstIpi(), "99"), "", fmtDec(item.getValorBruto()), "0,00", fmtDec(item.getValorIpi()),
                                nonBlank(item.getCstPis(), "49"), fmtDec(item.getValorBruto()), "0,00", "0,0000", "0,00", fmtDec(item.getValorPis()),
                                nonBlank(item.getCstCofins(), "49"), fmtDec(item.getValorBruto()), "0,00", "0,0000", "0,00", fmtDec(item.getValorCofins()), ""));
                    }
                    String keyC190 = nonBlank(item.getCstIcms(), nonBlank(item.getCsosn(), "102"))
                            + "|" + item.getCfop() + "|" + fmtDec(item.getAliqIcms());
                    analitico.computeIfAbsent(keyC190, k -> new ArrayList<>()).add(item);
                }
                for (Map.Entry<String, List<NotaFiscalSaidaItem>> e : analitico.entrySet()) {
                    String[] k = e.getKey().split("\\|");
                    BigDecimal vlOpr = e.getValue().stream().map(NotaFiscalSaidaItem::getValorBruto).reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal vlBc = e.getValue().stream().map(NotaFiscalSaidaItem::getBaseIcms).reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal vlIcms = e.getValue().stream().map(NotaFiscalSaidaItem::getValorIcms).reduce(BigDecimal.ZERO, BigDecimal::add);
                    lines.add(spedLine("C190", k[0], k[1], k[2], fmtDec(vlOpr), fmtDec(vlBc), fmtDec(vlIcms),
                            "0,00", "0,00", "0,00", "0,00", ""));
                }
            }
        }

        for (NotaFiscalEntrada ent : notasEntrada) {
            lines.add(spedLine("C100", "0", "1", "FORN" + ent.getFornecedor().getIdFornecedor(),
                    nonBlank(ent.getModelo(), "55"), "00", nonBlank(ent.getSerie(), "1"), ent.getNumero(),
                    nonBlank(ent.getChaveAcesso(), ""), ent.getDataEmissao().format(SPED_DATE),
                    ent.getDataEntrada().format(SPED_DATE), fmtDec(ent.getValorTotal()), "0",
                    fmtDec(ent.getValorDesconto()), "0,00", fmtDec(ent.getValorProdutos()), "0",
                    fmtDec(ent.getValorFrete()), fmtDec(ent.getValorSeguro()), fmtDec(ent.getOutrasDespesas()),
                    "0,00", "0,00", "0,00", fmtDec(ent.getValorIcmsSt()), fmtDec(ent.getValorIpi()),
                    "0,00", "0,00", "0,00", "0,00"));
        }
        int blocoCCount = lines.size() - cStart + 1;
        lines.add(spedLine("C990", String.valueOf(blocoCCount)));

        // Bloco E (Apuracao ICMS)
        int eStart = lines.size();
        lines.add(spedLine("E001", "0"));
        lines.add(spedLine("E100", dtIni.format(SPED_DATE), dtFim.format(SPED_DATE)));
        BigDecimal saldoRecolher = totalDebitosIcms.subtract(totalCreditosIcms).max(BigDecimal.ZERO);
        lines.add(spedLine("E110", fmtDec(totalDebitosIcms), "0,00", "0,00", "0,00",
                fmtDec(totalCreditosIcms), "0,00", "0,00", "0,00", "0,00",
                fmtDec(saldoRecolher), "0,00", fmtDec(saldoRecolher), "0,00", "0,00"));
        int blocoECount = lines.size() - eStart + 1;
        lines.add(spedLine("E990", String.valueOf(blocoECount)));

        // Bloco H (Inventario Fisico)
        int hStart = lines.size();
        boolean temEstoque = !produtos.isEmpty();
        lines.add(spedLine("H001", temEstoque ? "0" : "1"));
        if (temEstoque) {
            BigDecimal totalInv = produtos.stream()
                    .map(p -> safeDec(p.getCusto()).multiply(safeQty(p.getQuantidadeEstoque())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            lines.add(spedLine("H005", dtFim.format(SPED_DATE), fmtDec(totalInv), "01"));
            for (Produto p : produtos) {
                String cod = nonBlank(p.getCodigoInterno(), String.valueOf(p.getIdProduto()));
                BigDecimal qtd = safeQty(p.getQuantidadeEstoque());
                BigDecimal vlItem = safeDec(p.getCusto()).multiply(qtd);
                lines.add(spedLine("H010", cod, nonBlank(p.getUnidadeMedida(), "UN"),
                        fmtQty(qtd), fmtDec(p.getCusto()), fmtDec(vlItem), "0", "", "", "", "0,00"));
            }
        }
        int blocoHCount = lines.size() - hStart + 1;
        lines.add(spedLine("H990", String.valueOf(blocoHCount)));

        // Bloco 9 (Totalizador exato de registros)
        String conteudoFinal = finalizeWithBlock9(lines);
        return persistExportacao(empresaId, filialId, "SPED_EFD_ICMS_IPI", competencia,
                "SPED_EFD_ICMS_IPI_" + competencia.toString().replace("-", "") + ".txt",
                conteudoFinal, validacao, actorLogin);
    }

    @Transactional
    public ExportacaoResult gerarSpedEfdContribuicoes(
            Long empresaId,
            Long filialId,
            YearMonth competencia,
            String actorLogin) {
        RelatorioValidacaoContabil validacao = validarCompetencia(empresaId, filialId, competencia);
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);

        LocalDate dtIni = competencia.atDay(1);
        LocalDate dtFim = competencia.atEndOfMonth();
        List<NotaFiscalSaida> notasSaida = notaSaidaRepository
                .findByEmpresaIdAndFilialIdAndDataEmissaoBetweenOrderByDataEmissaoAscNumeroAsc(
                        empresaId, filialId, dtIni.atStartOfDay(), dtFim.atTime(23, 59, 59))
                .stream()
                .filter(n -> n.getStatusSefaz() == StatusNotaFiscal.AUTORIZADA)
                .toList();

        List<String> lines = new ArrayList<>();
        // Bloco 0
        lines.add(spedLine("0000", "006", "0", "", "", dtIni.format(SPED_DATE), dtFim.format(SPED_DATE),
                nonBlank(filial.getRazaoSocial(), filial.getNome()),
                digitsOnly(filial.getCnpj()), nonBlank(cfg.getUf(), "SP"),
                nonBlank(cfg.getCodigoMunicipioIbge(), "3550308"), "", "00", "0"));
        lines.add(spedLine("0001", "0"));
        lines.add(spedLine("0100",
                nonBlank(cfg.getContadorNome(), "CONTADOR RESPONSAVEL"),
                digitsOnly(nonBlank(cfg.getContadorCpf(), "00000000000")),
                nonBlank(cfg.getContadorCrc(), "CRC000000"),
                digitsOnly(nonBlank(cfg.getContadorCnpj(), "")),
                "", "", "", "", "", "", "", "", nonBlank(cfg.getContadorEmail(), ""),
                nonBlank(cfg.getCodigoMunicipioIbge(), "3550308")));
        lines.add(spedLine("0110", "1", "1", "1", ""));
        lines.add(spedLine("0140", String.valueOf(filialId), nonBlank(filial.getRazaoSocial(), filial.getNome()),
                digitsOnly(filial.getCnpj()), nonBlank(cfg.getUf(), "SP"), digitsOnly(filial.getInscricaoEstadual()),
                nonBlank(cfg.getCodigoMunicipioIbge(), "3550308"), "", ""));
        lines.add(spedLine("0990", String.valueOf(lines.size() + 1)));

        // Bloco C
        int cStart = lines.size();
        lines.add(spedLine("C001", notasSaida.isEmpty() ? "1" : "0"));
        if (!notasSaida.isEmpty()) {
            lines.add(spedLine("C010", digitsOnly(filial.getCnpj()), "2"));
            for (NotaFiscalSaida nf : notasSaida) {
                lines.add(spedLine("C100", "1", "0", "", nf.getModelo(), "00",
                        String.valueOf(nf.getSerie()), String.valueOf(nf.getNumero()), nf.getChaveAcesso(),
                        nf.getDataEmissao().format(SPED_DATE), nf.getDataEmissao().format(SPED_DATE),
                        fmtDec(nf.getValorTotal()), "0", fmtDec(nf.getValorDesconto()), "0,00",
                        fmtDec(nf.getValorProdutos()), "9", fmtDec(nf.getValorFrete()), fmtDec(nf.getValorSeguro()),
                        fmtDec(nf.getValorOutros()), fmtDec(sumBaseIcms(nf)), fmtDec(nf.getValorIcms()),
                        "0,00", "0,00", fmtDec(nf.getValorIpi()),
                        fmtDec(nf.getValorPis()), fmtDec(nf.getValorCofins()), "0,00", "0,00"));
                for (NotaFiscalSaidaItem item : nf.getItens()) {
                    lines.add(spedLine("C170", String.valueOf(item.getNumeroItem()), item.getCodigoProduto(),
                            item.getDescricao(), fmtQty(item.getQuantidadeComercial()), item.getUnidadeComercial(),
                            fmtDec(item.getValorBruto()), fmtDec(item.getValorDesconto()), "0",
                            nonBlank(item.getCstIcms(), item.getCsosn()), item.getCfop(), "",
                            fmtDec(item.getBaseIcms()), fmtDec(item.getAliqIcms()), fmtDec(item.getValorIcms()),
                            "0,00", "0,00", "0,00", "0", nonBlank(item.getCstIpi(), "99"), "", "0,00", "0,00", "0,00",
                            nonBlank(item.getCstPis(), "49"), fmtDec(item.getValorBruto()), "0,00", "0,0000", "0,00", fmtDec(item.getValorPis()),
                            nonBlank(item.getCstCofins(), "49"), fmtDec(item.getValorBruto()), "0,00", "0,0000", "0,00", fmtDec(item.getValorCofins()), ""));
                }
            }
        }
        lines.add(spedLine("C990", String.valueOf(lines.size() - cStart + 1)));

        // Bloco M (Apuracao PIS/COFINS)
        int mStart = lines.size();
        BigDecimal totalPis = notasSaida.stream().map(NotaFiscalSaida::getValorPis).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCofins = notasSaida.stream().map(NotaFiscalSaida::getValorCofins).reduce(BigDecimal.ZERO, BigDecimal::add);
        lines.add(spedLine("M001", "0"));
        lines.add(spedLine("M200", fmtDec(totalPis), "0,00", "0,00", fmtDec(totalPis), "0,00", "0,00", "0,00",
                fmtDec(totalPis), "0,00", "0,00", "0,00", fmtDec(totalPis)));
        lines.add(spedLine("M600", fmtDec(totalCofins), "0,00", "0,00", fmtDec(totalCofins), "0,00", "0,00", "0,00",
                fmtDec(totalCofins), "0,00", "0,00", "0,00", fmtDec(totalCofins)));
        lines.add(spedLine("M990", String.valueOf(lines.size() - mStart + 1)));

        String conteudoFinal = finalizeWithBlock9(lines);
        return persistExportacao(empresaId, filialId, "SPED_EFD_CONTRIB", competencia,
                "SPED_EFD_CONTRIB_" + competencia.toString().replace("-", "") + ".txt",
                conteudoFinal, validacao, actorLogin);
    }

    @Transactional
    public ExportacaoResult gerarSintegra(
            Long empresaId,
            Long filialId,
            YearMonth competencia,
            String actorLogin) {
        RelatorioValidacaoContabil validacao = validarCompetencia(empresaId, filialId, competencia);
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);

        LocalDate dtIni = competencia.atDay(1);
        LocalDate dtFim = competencia.atEndOfMonth();
        List<NotaFiscalSaida> notasSaida = notaSaidaRepository
                .findByEmpresaIdAndFilialIdAndDataEmissaoBetweenOrderByDataEmissaoAscNumeroAsc(
                        empresaId, filialId, dtIni.atStartOfDay(), dtFim.atTime(23, 59, 59));
        List<Produto> produtos = produtoRepository.findByEmpresaIdAndFilialIdOrderByDescricaoAsc(empresaId, filialId);

        List<String> lines = new ArrayList<>();
        // Registro 10: Mestre do estabelecimento
        lines.add(String.format("10%-14s%-14s%-35s%-30s%-2s%-10s%8s%8s%1s%1s%1s",
                padLeft(digitsOnly(filial.getCnpj()), 14, '0'),
                padRight(digitsOnly(nonBlank(filial.getInscricaoEstadual(), "ISENTO")), 14),
                limitPad(nonBlank(filial.getRazaoSocial(), filial.getNome()), 35),
                limitPad(nonBlank(cfg.getCidade(), "SAO PAULO"), 30),
                nonBlank(cfg.getUf(), "SP"),
                padRight("", 10),
                dtIni.format(SINTEGRA_DATE),
                dtFim.format(SINTEGRA_DATE),
                "3", "3", "1"));
        // Registro 11: Dados complementares
        lines.add(String.format("11%-34s%05d%-22s%-15s%-8s%-28s%-12s",
                limitPad(nonBlank(cfg.getLogradouro(), "RUA"), 34),
                parseIntSafe(cfg.getNumero(), 0),
                limitPad(nonBlank(cfg.getComplemento(), ""), 22),
                limitPad(nonBlank(cfg.getBairro(), "CENTRO"), 15),
                padLeft(digitsOnly(nonBlank(cfg.getCep(), "01001000")), 8, '0'),
                limitPad(nonBlank(cfg.getContadorNome(), "CONTATO"), 28),
                padLeft("", 12, '0')));

        int count50 = 0;
        int count54 = 0;
        for (NotaFiscalSaida nf : notasSaida) {
            String sit = nf.getStatusSefaz() == StatusNotaFiscal.CANCELADA ? "S" : "N";
            String cfopNota = nf.getItens().isEmpty() ? "5102" : nf.getItens().get(0).getCfop();
            lines.add(String.format("50%-14s%-14s%8s%-2s%-2s%-3s%06d%-4s%1s%013d%013d%013d%013d%013d%04d%1s",
                    padLeft(digitsOnly(filial.getCnpj()), 14, '0'),
                    padRight("ISENTO", 14),
                    nf.getDataEmissao().toLocalDate().format(SINTEGRA_DATE),
                    nonBlank(cfg.getUf(), "SP"),
                    nf.getModelo(),
                    padRight(String.valueOf(nf.getSerie()), 3),
                    nf.getNumero() % 1_000_000L,
                    cfopNota,
                    "P",
                    toCents(nf.getValorTotal()),
                    toCents(sumBaseIcms(nf)),
                    toCents(nf.getValorIcms()),
                    0L, 0L, 0, sit));
            count50++;
            for (NotaFiscalSaidaItem item : nf.getItens()) {
                lines.add(String.format("54%-14s%-2s%-3s%06d%-4s%-3s%03d%-14s%011d%012d%012d%012d%012d%012d%04d",
                        padLeft(digitsOnly(filial.getCnpj()), 14, '0'),
                        nf.getModelo(),
                        padRight(String.valueOf(nf.getSerie()), 3),
                        nf.getNumero() % 1_000_000L,
                        item.getCfop(),
                        padLeft(nonBlank(item.getCstIcms(), item.getCsosn()), 3, '0'),
                        item.getNumeroItem(),
                        limitPad(item.getCodigoProduto(), 14),
                        item.getQuantidadeComercial().multiply(new BigDecimal("1000")).longValue(),
                        toCents(item.getValorBruto()),
                        toCents(item.getValorDesconto()),
                        toCents(item.getBaseIcms()),
                        toCents(item.getBaseIcmsSt()),
                        toCents(item.getValorIpi()),
                        item.getAliqIcms().multiply(new BigDecimal("100")).intValue()));
                count54++;
            }
        }

        int count74 = 0;
        int count75 = 0;
        for (Produto p : produtos) {
            String cod = nonBlank(p.getCodigoInterno(), String.valueOf(p.getIdProduto()));
            BigDecimal estoqueQtd = safeQty(p.getQuantidadeEstoque()).max(BigDecimal.ZERO);
            long estoqueMil = estoqueQtd.multiply(new BigDecimal("1000")).setScale(0, RoundingMode.HALF_UP).longValue();
            lines.add(String.format("74%8s%-14s%013d%013d%1s%-14s%-2s%-45s",
                    dtFim.format(SINTEGRA_DATE),
                    limitPad(cod, 14),
                    estoqueMil,
                    toCents(safeDec(p.getCusto()).multiply(estoqueQtd)),
                    "1",
                    padLeft(digitsOnly(filial.getCnpj()), 14, '0'),
                    nonBlank(cfg.getUf(), "SP"),
                    ""));
            count74++;
            lines.add(String.format("75%8s%8s%-14s%-8s%-53s%-6s%05d%04d%05d%013d",
                    dtIni.format(SINTEGRA_DATE),
                    dtFim.format(SINTEGRA_DATE),
                    limitPad(cod, 14),
                    padLeft(digitsOnly(p.getNcm()), 8, '0'),
                    limitPad(p.getDescricao(), 53),
                    limitPad(nonBlank(p.getUnidadeMedida(), "UN"), 6),
                    0, 0, 0, 0L));
            count75++;
        }
        int totalRegistros = lines.size() + 1;
        lines.add(String.format("90%-14s%-14s50%08d54%08d74%08d75%08d99%08d%47s%1d",
                padLeft(digitsOnly(filial.getCnpj()), 14, '0'),
                padRight(digitsOnly(nonBlank(filial.getInscricaoEstadual(), "ISENTO")), 14),
                count50, count54, count74, count75, totalRegistros, "", 1));

        String content = String.join("\r\n", lines) + "\r\n";
        return persistExportacao(empresaId, filialId, "SINTEGRA", competencia,
                "SINTEGRA_" + competencia.toString().replace("-", "") + ".txt",
                content, validacao, actorLogin);
    }

    @Transactional
    public ExportacaoResult gerarPacoteContadorZip(
            Long empresaId,
            Long filialId,
            YearMonth competencia,
            String actorLogin) {
        RelatorioValidacaoContabil validacao = validarCompetencia(empresaId, filialId, competencia);
        LocalDateTime inicio = competencia.atDay(1).atStartOfDay();
        LocalDateTime fim = competencia.atEndOfMonth().atTime(23, 59, 59);

        List<NotaFiscalSaida> notasSaida = notaSaidaRepository
                .findByEmpresaIdAndFilialIdAndDataEmissaoBetweenOrderByDataEmissaoAscNumeroAsc(empresaId, filialId, inicio, fim);
        List<NotaFiscalEvento> eventos = eventoRepository
                .findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmAsc(empresaId, filialId, inicio, fim);
        List<NotaFiscalInutilizacao> inuts = inutilizacaoRepository
                .findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmAsc(empresaId, filialId, inicio, fim);

        ExportacaoResult spedIcms = gerarSpedEfdIcmsIpi(empresaId, filialId, competencia, actorLogin);
        ExportacaoResult spedContrib = gerarSpedEfdContribuicoes(empresaId, filialId, competencia, actorLogin);
        ExportacaoResult sintegra = gerarSintegra(empresaId, filialId, competencia, actorLogin);

        Map<String, String> manifest = new LinkedHashMap<>();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {

            for (NotaFiscalSaida nf : notasSaida) {
                String xml = nonBlank(nf.getXmlAutorizado(), nf.getXmlEnvio());
                if (xml != null && !xml.isBlank()) {
                    addZipEntry(zos, "xml-autorizados/" + nf.getChaveAcesso() + ".xml",
                            xml.getBytes(StandardCharsets.UTF_8), manifest);
                }
            }
            for (NotaFiscalEvento ev : eventos) {
                String xml = nonBlank(ev.getXmlRetorno(), ev.getXmlEnvio());
                if (xml != null && !xml.isBlank()) {
                    String name = "xml-eventos/" + ev.getNotaFiscalSaida().getChaveAcesso()
                            + "_" + ev.getTipoEvento() + "_" + ev.getSequenciaEvento() + ".xml";
                    addZipEntry(zos, name, xml.getBytes(StandardCharsets.UTF_8), manifest);
                }
            }
            for (NotaFiscalInutilizacao inut : inuts) {
                String xml = nonBlank(inut.getXmlRetorno(), inut.getXmlEnvio());
                if (xml != null && !xml.isBlank()) {
                    String name = "xml-inutilizacoes/inut_" + inut.getModelo() + "_" + inut.getSerie()
                            + "_" + inut.getNumeroInicial() + "_" + inut.getNumeroFinal() + ".xml";
                    addZipEntry(zos, name, xml.getBytes(StandardCharsets.UTF_8), manifest);
                }
            }

            addZipEntry(zos, "obrigacoes/" + spedIcms.nomeArquivo(),
                    spedIcms.conteudoBytes(), manifest);
            addZipEntry(zos, "obrigacoes/" + spedContrib.nomeArquivo(),
                    spedContrib.conteudoBytes(), manifest);
            addZipEntry(zos, "obrigacoes/" + sintegra.nomeArquivo(),
                    sintegra.conteudoBytes(), manifest);

            byte[] relatorioBytes = objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValueAsBytes(validacao);
            addZipEntry(zos, "relatorio-conferencia.json", relatorioBytes, manifest);

            StringBuilder manifestSb = new StringBuilder();
            for (Map.Entry<String, String> entry : manifest.entrySet()) {
                manifestSb.append(entry.getValue()).append("  ").append(entry.getKey()).append('\n');
            }
            zos.putNextEntry(new ZipEntry("MANIFEST_SHA256.txt"));
            zos.write(manifestSb.toString().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.finish();

            byte[] zipBytes = baos.toByteArray();
            String zipSha = sha256Hex(zipBytes);
            String nomeZip = "portal-contador-" + competencia.toString().replace("-", "") + ".zip";
            ExportacaoContabilLote lote = saveLote(empresaId, filialId, "PACOTE_XML_CONTADOR", competencia,
                    validacao, zipSha, actorLogin);
            return new ExportacaoResult(lote.getIdExportacao(), nomeZip, null, zipBytes, zipSha, validacao);
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar pacote ZIP do Portal do Contador.", ex);
        }
    }

    @Transactional(readOnly = true)
    public List<ExportacaoContabilLote> listarLotes(Long empresaId, Long filialId) {
        return exportacaoRepository.findByEmpresaIdAndFilialIdOrderByGeradoEmDesc(empresaId, filialId);
    }

    private void addZipEntry(ZipOutputStream zos, String name, byte[] content, Map<String, String> manifest) throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content);
        zos.closeEntry();
        manifest.put(name, sha256Hex(content));
    }

    private String finalizeWithBlock9(List<String> linesBeforeBlock9) {
        Map<String, Integer> counts = new TreeMap<>();
        for (String line : linesBeforeBlock9) {
            String reg = extractReg(line);
            counts.merge(reg, 1, Integer::sum);
        }

        List<String> block9 = new ArrayList<>();
        block9.add(spedLine("9001", "0"));
        counts.put("9001", 1);

        int reg9900Total = counts.size() + 3; // + 9900, 9990, 9999
        counts.put("9900", reg9900Total);
        counts.put("9990", 1);
        counts.put("9999", 1);

        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            block9.add(spedLine("9900", e.getKey(), String.valueOf(e.getValue())));
        }
        int qtdBlock9 = block9.size() + 2; // + 9990 e 9999
        block9.add(spedLine("9990", String.valueOf(qtdBlock9)));
        int totalArquivo = linesBeforeBlock9.size() + block9.size() + 1;
        block9.add(spedLine("9999", String.valueOf(totalArquivo)));

        List<String> all = new ArrayList<>(linesBeforeBlock9.size() + block9.size());
        all.addAll(linesBeforeBlock9);
        all.addAll(block9);
        return String.join("\r\n", all) + "\r\n";
    }

    private ExportacaoResult persistExportacao(
            Long empresaId,
            Long filialId,
            String tipo,
            YearMonth competencia,
            String nomeArquivo,
            String conteudo,
            RelatorioValidacaoContabil validacao,
            String actor) {
        byte[] bytes = conteudo.getBytes(StandardCharsets.UTF_8);
        String sha = sha256Hex(bytes);
        ExportacaoContabilLote lote = saveLote(empresaId, filialId, tipo, competencia, validacao, sha, actor);
        return new ExportacaoResult(lote.getIdExportacao(), nomeArquivo, conteudo, bytes, sha, validacao);
    }

    private ExportacaoContabilLote saveLote(
            Long empresaId,
            Long filialId,
            String tipo,
            YearMonth competencia,
            RelatorioValidacaoContabil validacao,
            String sha256,
            String actor) {
        ExportacaoContabilLote lote = new ExportacaoContabilLote();
        lote.setEmpresaId(empresaId);
        lote.setFilialId(filialId);
        lote.setTipoExportacao(tipo);
        lote.setCompetenciaAnoMes(competencia.toString());
        lote.setStatus(validacao.aptoParaEntrega() ? "GERADO" : "GERADO_COM_ALERTAS");
        lote.setTotalDocumentos(validacao.totalDocumentos());
        lote.setTotalAlertasValidacao(validacao.totalAlertas());
        try {
            lote.setRelatorioValidacaoJson(objectMapper.writeValueAsString(validacao));
        } catch (Exception ignored) {
            lote.setRelatorioValidacaoJson("{}");
        }
        lote.setArquivoSha256(sha256);
        lote.setGeradoPor(limit(nonBlank(actor, "sistema"), 80));
        return exportacaoRepository.save(lote);
    }

    private static BigDecimal sumBaseIcms(NotaFiscalSaida nf) {
        return nf.getItens().stream().map(NotaFiscalSaidaItem::getBaseIcms).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal sumBaseIcmsSt(NotaFiscalSaida nf) {
        return nf.getItens().stream().map(NotaFiscalSaidaItem::getBaseIcmsSt).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String spedLine(String... fields) {
        StringBuilder sb = new StringBuilder("|");
        for (String f : fields) {
            sb.append(f == null ? "" : f.replace('|', ' ')).append('|');
        }
        return sb.toString();
    }

    private static String extractReg(String line) {
        int secondPipe = line.indexOf('|', 1);
        return secondPipe > 1 ? line.substring(1, secondPipe) : "";
    }

    private static BigDecimal safeQty(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal safeDec(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String fmtDec(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP)
                .toPlainString().replace('.', ',');
    }

    private static String fmtQty(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP)
                .toPlainString().replace('.', ',');
    }

    private static BigDecimal parseDecimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(raw.trim().replace(',', '.'));
    }

    private static long toCents(BigDecimal val) {
        return (val == null ? BigDecimal.ZERO : val).multiply(new BigDecimal("100"))
                .setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private static int parseIntSafe(String raw, int fallback) {
        try {
            String d = digitsOnly(raw);
            return d.isEmpty() ? fallback : Integer.parseInt(d);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static String sha256Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception ex) {
            return "";
        }
    }

    private static String digitsOnly(String v) {
        return v == null ? "" : v.replaceAll("\\D", "");
    }

    private static String nonBlank(String v, String fallback) {
        return v != null && !v.isBlank() ? v.trim() : fallback;
    }

    private static String limit(String v, int max) {
        if (v == null) {
            return "";
        }
        return v.length() <= max ? v : v.substring(0, max);
    }

    private static String limitPad(String v, int len) {
        String s = v == null ? "" : v.trim();
        return s.length() >= len ? s.substring(0, len) : padRight(s, len);
    }

    private static String padRight(String s, int len) {
        if (s.length() >= len) {
            return s.substring(0, len);
        }
        return s + " ".repeat(len - s.length());
    }

    private static String padLeft(String s, int len, char pad) {
        if (s.length() >= len) {
            return s.substring(0, len);
        }
        return String.valueOf(pad).repeat(len - s.length()) + s;
    }
}
