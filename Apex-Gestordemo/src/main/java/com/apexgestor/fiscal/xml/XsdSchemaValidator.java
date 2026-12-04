package com.apexgestor.fiscal.xml;

import com.apexgestor.fiscal.domain.ChaveAcessoGenerator;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Validador estrutural e anti-XXE offline do layout NF-e / NFC-e 4.00 + NT 2025.002-RTC.
 * Garante rejeicao de DOCTYPE/XXE, validade da chave mod-11 e obrigatoriedade das tags do MOC
 * antes da assinatura e transmissao a SEFAZ.
 */
@Component
public class XsdSchemaValidator {

    public record ValidationResult(boolean valid, List<String> errors) {
    }

    public ValidationResult validateNfeXml(String xml) {
        List<String> errors = new ArrayList<>();
        if (xml == null || xml.isBlank()) {
            return new ValidationResult(false, List.of("XML NF-e/NFC-e vazio."));
        }
        Document doc;
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
            dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            dbf.setXIncludeAware(false);
            dbf.setExpandEntityReferences(false);
            doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            return new ValidationResult(false, List.of("XML malformado ou bloqueado por protecao anti-XXE: " + ex.getMessage()));
        }

        Element root = doc.getDocumentElement();
        if (root == null || !"NFe".equals(root.getLocalName())) {
            errors.add("Elemento raiz deve ser <NFe>.");
            return new ValidationResult(false, errors);
        }
        if (!XmlNfe400Builder.NFE_NAMESPACE.equals(root.getNamespaceURI())) {
            errors.add("Namespace invalido: esperado " + XmlNfe400Builder.NFE_NAMESPACE);
        }

        Element infNFe = firstChild(root, "infNFe");
        if (infNFe == null) {
            errors.add("Tag obrigatoria <infNFe> ausente.");
            return new ValidationResult(false, errors);
        }
        if (!"4.00".equals(infNFe.getAttribute("versao"))) {
            errors.add("Versao de <infNFe> deve ser 4.00.");
        }
        String idAttr = infNFe.getAttribute("Id");
        if (idAttr == null || !idAttr.startsWith("NFe") || !ChaveAcessoGenerator.isChaveValida(idAttr.substring(3))) {
            errors.add("Atributo Id de <infNFe> deve conter 'NFe' + chave de acesso valida de 44 digitos.");
        }

        Element ide = firstChild(infNFe, "ide");
        if (ide == null) {
            errors.add("Grupo <ide> obrigatorio ausente.");
        } else {
            requireTag(ide, "cUF", errors);
            requireTag(ide, "mod", errors);
            requireTag(ide, "serie", errors);
            requireTag(ide, "nNF", errors);
            requireTag(ide, "dhEmi", errors);
            requireTag(ide, "tpAmb", errors);
        }

        Element emit = firstChild(infNFe, "emit");
        if (emit == null) {
            errors.add("Grupo <emit> obrigatorio ausente.");
        } else {
            requireTag(emit, "CNPJ", errors);
            requireTag(emit, "xNome", errors);
            requireTag(emit, "CRT", errors);
        }

        String mod = ide != null ? textOf(ide, "mod") : "";
        if ("55".equals(mod) && firstChild(infNFe, "dest") == null) {
            errors.add("Grupo <dest> obrigatorio para NF-e modelo 55.");
        }

        NodeList dets = infNFe.getElementsByTagNameNS("*", "det");
        if (dets.getLength() == 0) {
            errors.add("Ao menos um item <det> e obrigatorio.");
        }

        if (firstChild(infNFe, "total") == null) {
            errors.add("Grupo <total> obrigatorio ausente.");
        }
        if (firstChild(infNFe, "transp") == null) {
            errors.add("Grupo <transp> obrigatorio ausente.");
        }
        if (firstChild(infNFe, "pag") == null) {
            errors.add("Grupo <pag> obrigatorio ausente.");
        }

        if ("65".equals(mod)) {
            Element supl = firstChild(root, "infNFeSupl");
            if (supl == null || textOf(supl, "qrCode").isBlank()) {
                errors.add("NFC-e modelo 65 exige <infNFeSupl>/<qrCode>.");
            }
        }

        return new ValidationResult(errors.isEmpty(), errors);
    }

    public void validateOrThrow(String xml) {
        ValidationResult res = validateNfeXml(xml);
        if (!res.valid()) {
            throw new IllegalArgumentException("Falha na validacao estrutural NF-e 4.00: " + String.join("; ", res.errors()));
        }
    }

    private static Element firstChild(Element parent, String localName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element el && localName.equals(el.getLocalName())) {
                return el;
            }
        }
        return null;
    }

    private static String textOf(Element parent, String localName) {
        Element el = firstChild(parent, localName);
        return el == null ? "" : el.getTextContent().trim();
    }

    private static void requireTag(Element parent, String localName, List<String> errors) {
        if (textOf(parent, localName).isBlank()) {
            errors.add("Tag obrigatoria <" + localName + "> ausente ou vazia em <" + parent.getLocalName() + ">.");
        }
    }
}
