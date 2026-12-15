package Service;

import DTO.NfeXmlDuplicataDTO;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

@Service
public class NfeXmlParserService {

    public static final int MAX_XML_BYTES = 5 * 1024 * 1024;
    private static final String PORTAL_NFE_NAMESPACE = "http://www.portalfiscal.inf.br/nfe";

    public record ParsedNfe(
            String chaveAcesso,
            String xmlHashSha256,
            String numero,
            String serie,
            String modelo,
            String naturezaOperacao,
            LocalDateTime dataEmissao,
            String cnpjEmitente,
            String razaoSocialEmitente,
            String nomeFantasiaEmitente,
            String inscricaoEstadualEmitente,
            String telefoneEmitente,
            String cepEmitente,
            String logradouroEmitente,
            String numeroEmitente,
            String complementoEmitente,
            String bairroEmitente,
            String cidadeEmitente,
            String ufEmitente,
            String cnpjDestinatario,
            String razaoSocialDestinatario,
            BigDecimal valorProdutos,
            BigDecimal valorFrete,
            BigDecimal valorSeguro,
            BigDecimal valorDesconto,
            BigDecimal outrasDespesas,
            BigDecimal valorIpi,
            BigDecimal valorIcmsSt,
            BigDecimal valorTotal,
            List<ParsedItem> itens,
            List<NfeXmlDuplicataDTO> duplicatas,
            String xmlOriginal) {
    }

    public record ParsedItem(
            int numeroItem,
            String codigoFornecedor,
            String descricaoXml,
            String eanXml,
            boolean eanValido,
            String eanTributavel,
            String ncm,
            String cfop,
            String unidadeComercial,
            BigDecimal quantidadeComercial,
            BigDecimal valorUnitarioComercial,
            String unidadeTributavel,
            BigDecimal quantidadeTributavel,
            BigDecimal valorProdutosItem,
            BigDecimal valorDescontoItem,
            BigDecimal valorFreteItem,
            BigDecimal valorSeguroItem,
            BigDecimal valorOutrosItem,
            BigDecimal valorIpiItem,
            BigDecimal valorIcmsStItem) {
    }

    public ParsedNfe parse(String rawXml) {
        if (rawXml == null || rawXml.isBlank()) {
            throw new IllegalArgumentException("Arquivo XML da NF-e vazio ou ausente.");
        }
        String trimmed = stripBom(rawXml).trim();
        byte[] bytes = trimmed.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_XML_BYTES) {
            throw new IllegalArgumentException("Arquivo XML excede o limite maximo de 5 MB.");
        }
        String sha256 = sha256(bytes);

        Document doc = parseSecureXml(bytes);
        Element root = doc.getDocumentElement();
        if (root == null) {
            throw new IllegalArgumentException("XML invalido: elemento raiz ausente.");
        }
        String ns = root.getNamespaceURI();
        if (ns != null && !ns.isBlank() && !PORTAL_NFE_NAMESPACE.equals(ns)) {
            throw new IllegalArgumentException("Namespace XML incompativel com NF-e oficial: " + ns);
        }

        Element infNFe = findFirstElementByLocalName(root, "infNFe");
        if (infNFe == null) {
            throw new IllegalArgumentException("Estrutura XML incompativel com NF-e: tag <infNFe> ausente.");
        }

        String chave = extractChaveAcesso(root, infNFe);
        if (!isChaveAcessoValida(chave)) {
            throw new IllegalArgumentException("Chave de acesso da NF-e invalida (esperados 44 digitos validos).");
        }

        Element ide = findChildByLocalName(infNFe, "ide");
        Element emit = findChildByLocalName(infNFe, "emit");
        Element dest = findChildByLocalName(infNFe, "dest");
        Element total = findChildByLocalName(infNFe, "total");
        Element icmsTot = total == null ? null : findChildByLocalName(total, "ICMSTot");

        if (ide == null || emit == null || dest == null || icmsTot == null) {
            throw new IllegalArgumentException("XML NF-e incompleto: tags obrigatorias (ide/emit/dest/ICMSTot) ausentes.");
        }

        String numero = requiredText(ide, "nNF", "Numero da NF-e (nNF) ausente.");
        String serie = optionalText(ide, "serie");
        String modelo = optionalText(ide, "mod");
        String naturezaOperacao = optionalText(ide, "natOp");
        LocalDateTime dataEmissao = parseDataEmissao(optionalText(ide, "dhEmi"), optionalText(ide, "dEmi"));

        String cnpjEmit = digitsOnly(requiredText(emit, "CNPJ", "CNPJ do emitente ausente no XML."));
        if (cnpjEmit.length() != 14) {
            throw new IllegalArgumentException("CNPJ do emitente invalido no XML.");
        }
        String razaoEmit = requiredText(emit, "xNome", "Razao social do emitente ausente no XML.");
        String fantasiaEmit = optionalText(emit, "xFant");
        String ieEmit = optionalText(emit, "IE");
        Element enderEmit = findChildByLocalName(emit, "enderEmit");
        String foneEmit = enderEmit == null ? null : digitsOnly(optionalText(enderEmit, "fone"));
        String cepEmit = enderEmit == null ? null : formatCep(optionalText(enderEmit, "CEP"));
        String logEmit = enderEmit == null ? null : optionalText(enderEmit, "xLgr");
        String numEmit = enderEmit == null ? null : optionalText(enderEmit, "nro");
        String compEmit = enderEmit == null ? null : optionalText(enderEmit, "xCpl");
        String bairroEmit = enderEmit == null ? null : optionalText(enderEmit, "xBairro");
        String cidadeEmit = enderEmit == null ? null : optionalText(enderEmit, "xMun");
        String ufEmit = enderEmit == null ? null : optionalText(enderEmit, "UF");

        String cnpjDest = digitsOnly(optionalText(dest, "CNPJ"));
        if (cnpjDest == null || cnpjDest.isBlank()) {
            cnpjDest = digitsOnly(optionalText(dest, "CPF"));
        }
        if (cnpjDest == null || cnpjDest.isBlank()) {
            throw new IllegalArgumentException("Documento do destinatario (CNPJ/CPF) ausente no XML.");
        }
        String razaoDest = optionalText(dest, "xNome");

        BigDecimal valorProdutos = decimalOrZero(icmsTot, "vProd");
        BigDecimal valorFrete = decimalOrZero(icmsTot, "vFrete");
        BigDecimal valorSeguro = decimalOrZero(icmsTot, "vSeg");
        BigDecimal valorDesconto = decimalOrZero(icmsTot, "vDesc");
        BigDecimal outrasDespesas = decimalOrZero(icmsTot, "vOutro");
        BigDecimal valorIpi = decimalOrZero(icmsTot, "vIPI");
        BigDecimal valorIcmsSt = decimalOrZero(icmsTot, "vST");
        BigDecimal valorTotal = decimalRequiredPositiveOrZero(icmsTot, "vNF", "Valor total da nota (vNF) ausente.");

        List<Element> detElements = findChildrenByLocalName(infNFe, "det");
        if (detElements.isEmpty()) {
            throw new IllegalArgumentException("XML NF-e nao possui itens (<det>).");
        }
        List<ParsedItem> itens = new ArrayList<>();
        int fallbackSeq = 1;
        for (Element det : detElements) {
            Element prod = findChildByLocalName(det, "prod");
            if (prod == null) {
                throw new IllegalArgumentException("Item <det> sem bloco <prod>.");
            }
            int nItem = parseIntOrDefault(det.getAttribute("nItem"), fallbackSeq);
            fallbackSeq++;
            String cProd = requiredText(prod, "cProd", "Codigo do produto no fornecedor (cProd) ausente no item " + nItem);
            String xProd = requiredText(prod, "xProd", "Descricao do produto (xProd) ausente no item " + nItem);
            String rawEan = optionalText(prod, "cEAN");
            String eanNorm = normalizeEan(rawEan);
            boolean eanValido = eanNorm != null && isValidGtin(eanNorm);
            String eanTrib = normalizeEan(optionalText(prod, "cEANTrib"));
            String ncm = optionalText(prod, "NCM");
            String cfop = optionalText(prod, "CFOP");
            String uCom = optionalText(prod, "uCom");
            BigDecimal qCom = decimalRequiredPositive(prod, "qCom", "Quantidade comercial (qCom) invalida no item " + nItem);
            BigDecimal vUnCom = decimalRequiredNonNegative(prod, "vUnCom", "Valor unitario (vUnCom) invalido no item " + nItem);
            String uTrib = optionalText(prod, "uTrib");
            BigDecimal qTrib = optionalDecimal(prod, "qTrib");
            BigDecimal vProdItem = decimalRequiredNonNegative(prod, "vProd", "Valor total do item (vProd) invalido no item " + nItem);
            BigDecimal vDescItem = decimalOrZero(prod, "vDesc");
            BigDecimal vFreteItem = decimalOrZero(prod, "vFrete");
            BigDecimal vSegItem = decimalOrZero(prod, "vSeg");
            BigDecimal vOutroItem = decimalOrZero(prod, "vOutro");

            Element imposto = findChildByLocalName(det, "imposto");
            BigDecimal vIpiItem = extractIpiValue(imposto);
            BigDecimal vIcmsStItem = extractIcmsStValue(imposto);

            itens.add(new ParsedItem(
                    nItem,
                    cProd,
                    xProd,
                    eanNorm,
                    eanValido,
                    eanTrib,
                    ncm,
                    cfop,
                    uCom == null ? "UN" : uCom.toUpperCase(Locale.ROOT),
                    qCom,
                    vUnCom,
                    uTrib,
                    qTrib,
                    vProdItem,
                    vDescItem,
                    vFreteItem,
                    vSegItem,
                    vOutroItem,
                    vIpiItem,
                    vIcmsStItem));
        }

        List<NfeXmlDuplicataDTO> duplicatas = extractDuplicatas(infNFe);
        return new ParsedNfe(
                chave,
                sha256,
                numero,
                serie,
                modelo,
                naturezaOperacao,
                dataEmissao,
                cnpjEmit,
                razaoEmit,
                fantasiaEmit,
                ieEmit,
                foneEmit,
                cepEmit,
                logEmit,
                numEmit,
                compEmit,
                bairroEmit,
                cidadeEmit,
                ufEmit,
                cnpjDest,
                razaoDest,
                valorProdutos,
                valorFrete,
                valorSeguro,
                valorDesconto,
                outrasDespesas,
                valorIpi,
                valorIcmsSt,
                valorTotal,
                itens,
                duplicatas,
                trimmed);
    }

    public static boolean isChaveAcessoValida(String chave) {
        if (chave == null || !chave.matches("\\d{44}")) {
            return false;
        }
        int soma = 0;
        int peso = 2;
        for (int i = 42; i >= 0; i--) {
            int dig = chave.charAt(i) - '0';
            soma += dig * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int resto = soma % 11;
        int dvCalculado = (resto == 0 || resto == 1) ? 0 : (11 - resto);
        int dvInformado = chave.charAt(43) - '0';
        return dvCalculado == dvInformado;
    }

    public static boolean isValidGtin(String code) {
        if (code == null || !code.matches("\\d{8}|\\d{12}|\\d{13}|\\d{14}")) {
            return false;
        }
        int sum = 0;
        int len = code.length();
        for (int i = 0; i < len - 1; i++) {
            int digit = code.charAt(len - 2 - i) - '0';
            sum += (i % 2 == 0) ? digit * 3 : digit;
        }
        int check = (10 - (sum % 10)) % 10;
        return check == (code.charAt(len - 1) - '0');
    }

    private Document parseSecureXml(byte[] bytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setNamespaceAware(true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder.parse(new ByteArrayInputStream(bytes));
        } catch (Exception ex) {
            throw new IllegalArgumentException("XML malformado ou bloqueado pela validacao de seguranca: " + ex.getMessage());
        }
    }

    private String extractChaveAcesso(Element root, Element infNFe) {
        Element protNFe = findFirstElementByLocalName(root, "protNFe");
        if (protNFe != null) {
            Element chNFe = findFirstElementByLocalName(protNFe, "chNFe");
            if (chNFe != null && chNFe.getTextContent() != null) {
                String digits = digitsOnly(chNFe.getTextContent());
                if (digits.length() == 44) {
                    return digits;
                }
            }
        }
        String idAttr = infNFe.getAttribute("Id");
        if (idAttr != null && !idAttr.isBlank()) {
            String digits = digitsOnly(idAttr);
            if (digits.length() == 44) {
                return digits;
            }
        }
        throw new IllegalArgumentException("Chave de acesso da NF-e nao encontrada no XML.");
    }

    private List<NfeXmlDuplicataDTO> extractDuplicatas(Element infNFe) {
        List<NfeXmlDuplicataDTO> list = new ArrayList<>();
        Element cobr = findChildByLocalName(infNFe, "cobr");
        if (cobr == null) {
            return list;
        }
        for (Element dup : findChildrenByLocalName(cobr, "dup")) {
            String nDup = optionalText(dup, "nDup");
            String dVenc = optionalText(dup, "dVenc");
            BigDecimal vDup = optionalDecimal(dup, "vDup");
            if (vDup != null && vDup.signum() > 0) {
                LocalDate venc = dVenc == null ? LocalDate.now().plusDays(30) : LocalDate.parse(dVenc.substring(0, 10));
                list.add(new NfeXmlDuplicataDTO(nDup, venc, vDup));
            }
        }
        return list;
    }

    private BigDecimal extractIpiValue(Element imposto) {
        if (imposto == null) return BigDecimal.ZERO;
        Element ipi = findChildByLocalName(imposto, "IPI");
        if (ipi == null) return BigDecimal.ZERO;
        Element vIpi = findFirstElementByLocalName(ipi, "vIPI");
        return vIpi == null ? BigDecimal.ZERO : parseDecimal(vIpi.getTextContent(), BigDecimal.ZERO);
    }

    private BigDecimal extractIcmsStValue(Element imposto) {
        if (imposto == null) return BigDecimal.ZERO;
        Element icms = findChildByLocalName(imposto, "ICMS");
        if (icms == null) return BigDecimal.ZERO;
        Element vIcmsSt = findFirstElementByLocalName(icms, "vICMSST");
        Element vFcpSt = findFirstElementByLocalName(icms, "vFCPST");
        BigDecimal st = vIcmsSt == null ? BigDecimal.ZERO : parseDecimal(vIcmsSt.getTextContent(), BigDecimal.ZERO);
        BigDecimal fcp = vFcpSt == null ? BigDecimal.ZERO : parseDecimal(vFcpSt.getTextContent(), BigDecimal.ZERO);
        return st.add(fcp);
    }

    private LocalDateTime parseDataEmissao(String dhEmi, String dEmi) {
        try {
            if (dhEmi != null && !dhEmi.isBlank()) {
                if (dhEmi.length() >= 19 && (dhEmi.contains("+") || dhEmi.endsWith("Z") || dhEmi.lastIndexOf('-') > 10)) {
                    return OffsetDateTime.parse(dhEmi.trim()).toLocalDateTime();
                }
                return LocalDateTime.parse(dhEmi.trim().substring(0, 19));
            }
            if (dEmi != null && !dEmi.isBlank()) {
                return LocalDate.parse(dEmi.trim().substring(0, 10)).atStartOfDay();
            }
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Data de emissao invalida no XML da NF-e.");
        }
        return LocalDateTime.now();
    }

    private Element findFirstElementByLocalName(Element root, String localName) {
        if (localName.equals(localName(root))) {
            return root;
        }
        NodeList children = root.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n instanceof Element el) {
                Element found = findFirstElementByLocalName(el, localName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private Element findChildByLocalName(Element parent, String localName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n instanceof Element el && localName.equals(localName(el))) {
                return el;
            }
        }
        return null;
    }

    private List<Element> findChildrenByLocalName(Element parent, String localName) {
        List<Element> list = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n instanceof Element el && localName.equals(localName(el))) {
                list.add(el);
            }
        }
        return list;
    }

    private String localName(Element el) {
        return el.getLocalName() != null ? el.getLocalName() : el.getTagName();
    }

    private String requiredText(Element parent, String tag, String errorMessage) {
        String val = optionalText(parent, tag);
        if (val == null || val.isBlank()) {
            throw new IllegalArgumentException(errorMessage);
        }
        return val;
    }

    private String optionalText(Element parent, String tag) {
        Element el = findChildByLocalName(parent, tag);
        if (el == null || el.getTextContent() == null) {
            return null;
        }
        String trimmed = el.getTextContent().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private BigDecimal decimalOrZero(Element parent, String tag) {
        BigDecimal v = optionalDecimal(parent, tag);
        return v == null ? BigDecimal.ZERO : v;
    }

    private BigDecimal optionalDecimal(Element parent, String tag) {
        String raw = optionalText(parent, tag);
        return raw == null ? null : parseDecimal(raw, null);
    }

    private BigDecimal decimalRequiredPositive(Element parent, String tag, String msg) {
        BigDecimal v = optionalDecimal(parent, tag);
        if (v == null || v.signum() <= 0) {
            throw new IllegalArgumentException(msg);
        }
        return v;
    }

    private BigDecimal decimalRequiredNonNegative(Element parent, String tag, String msg) {
        BigDecimal v = optionalDecimal(parent, tag);
        if (v == null || v.signum() < 0) {
            throw new IllegalArgumentException(msg);
        }
        return v;
    }

    private BigDecimal decimalRequiredPositiveOrZero(Element parent, String tag, String msg) {
        BigDecimal v = optionalDecimal(parent, tag);
        if (v == null || v.signum() < 0) {
            throw new IllegalArgumentException(msg);
        }
        return v;
    }

    private BigDecimal parseDecimal(String raw, BigDecimal fallback) {
        try {
            return new BigDecimal(raw.trim().replace(",", "."));
        } catch (RuntimeException ex) {
            if (fallback != null) {
                return fallback;
            }
            throw new IllegalArgumentException("Valor numerico invalido no XML: " + raw);
        }
    }

    private int parseIntOrDefault(String raw, int fallback) {
        try {
            return raw == null || raw.isBlank() ? fallback : Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private String normalizeEan(String raw) {
        if (raw == null || raw.isBlank() || "SEM GTIN".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        String clean = raw.trim();
        return clean.isEmpty() ? null : clean;
    }

    private String digitsOnly(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }

    private String formatCep(String raw) {
        String d = digitsOnly(raw);
        if (d.length() == 8) {
            return d.substring(0, 5) + "-" + d.substring(5);
        }
        return "00000-000";
    }

    private String stripBom(String raw) {
        return raw.startsWith("\uFEFF") ? raw.substring(1) : raw;
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel", ex);
        }
    }
}
