package com.apexgestor.fiscal.xml;

import com.apexgestor.fiscal.vault.CertificadoDigitalService;
import com.apexgestor.fiscal.vault.CertificadoDigitalService.DecryptedA1Material;
import com.apexgestor.fiscal.vault.XmlSignerPort;
import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.PublicKey;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.crypto.AlgorithmMethod;
import javax.xml.crypto.KeySelector;
import javax.xml.crypto.KeySelectorException;
import javax.xml.crypto.KeySelectorResult;
import javax.xml.crypto.XMLCryptoContext;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.SignatureMethod;
import javax.xml.crypto.dsig.SignedInfo;
import javax.xml.crypto.dsig.Transform;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.dom.DOMValidateContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfo;
import javax.xml.crypto.dsig.keyinfo.KeyInfoFactory;
import javax.xml.crypto.dsig.keyinfo.X509Data;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Assinador XMLDSig nativo via JDK {@code javax.xml.crypto.dsig} (Enveloped + C14N + RSA-SHA1/SHA256)
 * utilizando certificado digital A1 descriptografado sob demanda em memoria.
 */
@Service
public class XmlDsigSigner implements XmlSignerPort {

    private final CertificadoDigitalService certificadoDigitalService;

    public XmlDsigSigner(CertificadoDigitalService certificadoDigitalService) {
        this.certificadoDigitalService = certificadoDigitalService;
    }

    @Override
    public SignedXmlResult signEnvelopedXml(
            String unsignedXml,
            String referenceElementTag,
            Long empresaId,
            Long filialId,
            SignatureAlgorithm algorithm) {
        try (DecryptedA1Material material = certificadoDigitalService.loadActiveMaterial(empresaId, filialId)) {
            return signWithMaterial(unsignedXml, referenceElementTag, material, algorithm);
        }
    }

    public SignedXmlResult signWithMaterial(
            String unsignedXml,
            String referenceElementTag,
            DecryptedA1Material material,
            SignatureAlgorithm algorithm) {
        try {
            Document doc = parseSecureXml(unsignedXml);
            NodeList nodes = doc.getElementsByTagNameNS("*", referenceElementTag);
            if (nodes.getLength() == 0) {
                nodes = doc.getElementsByTagName(referenceElementTag);
            }
            if (nodes.getLength() == 0 || !(nodes.item(0) instanceof Element targetElement)) {
                throw new IllegalArgumentException("Elemento XML <" + referenceElementTag + "> nao encontrado para assinatura.");
            }
            String idAttr = targetElement.getAttribute("Id");
            if (idAttr == null || idAttr.isBlank()) {
                throw new IllegalArgumentException("Elemento <" + referenceElementTag + "> sem atributo Id para XMLDSig.");
            }
            targetElement.setIdAttribute("Id", true);

            XMLSignatureFactory fac = XMLSignatureFactory.getInstance("DOM");
            String digestUri = algorithm == SignatureAlgorithm.RSA_SHA256
                    ? DigestMethod.SHA256
                    : DigestMethod.SHA1;
            String sigUri = algorithm == SignatureAlgorithm.RSA_SHA256
                    ? SignatureMethod.RSA_SHA256
                    : SignatureMethod.RSA_SHA1;

            List<Transform> transforms = List.of(
                    fac.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null),
                    fac.newTransform(CanonicalizationMethod.INCLUSIVE, (TransformParameterSpec) null));

            Reference ref = fac.newReference(
                    "#" + idAttr,
                    fac.newDigestMethod(digestUri, null),
                    transforms,
                    null,
                    null);

            SignedInfo signedInfo = fac.newSignedInfo(
                    fac.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                    fac.newSignatureMethod(sigUri, null),
                    Collections.singletonList(ref));

            KeyInfoFactory kif = fac.getKeyInfoFactory();
            X509Data x509Data = kif.newX509Data(Collections.singletonList(material.certificate()));
            KeyInfo keyInfo = kif.newKeyInfo(Collections.singletonList(x509Data));

            Element parentForSignature = (Element) targetElement.getParentNode();
            DOMSignContext dsc = new DOMSignContext(material.privateKey(), parentForSignature);
            XMLSignature signature = fac.newXMLSignature(signedInfo, keyInfo);
            signature.sign(dsc);

            String digestBase64 = extractDigestValue(doc);
            return new SignedXmlResult(
                    serialize(doc),
                    digestBase64,
                    material.certificate().getSerialNumber().toString(16).toUpperCase(),
                    material.sha256Fingerprint());
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao assinar XML com XMLDSig Enveloped.", ex);
        }
    }

    public boolean verifySignature(String signedXml, String referenceElementTag) {
        try {
            Document doc = parseSecureXml(signedXml);
            NodeList targets = doc.getElementsByTagNameNS("*", referenceElementTag);
            if (targets.getLength() == 0) {
                targets = doc.getElementsByTagName(referenceElementTag);
            }
            if (targets.getLength() > 0 && targets.item(0) instanceof Element targetEl && targetEl.hasAttribute("Id")) {
                targetEl.setIdAttribute("Id", true);
            }

            NodeList sigNodes = doc.getElementsByTagNameNS(XMLSignature.XMLNS, "Signature");
            if (sigNodes.getLength() == 0) {
                return false;
            }
            DOMValidateContext valContext = new DOMValidateContext(new X509KeySelector(), sigNodes.item(0));
            XMLSignatureFactory fac = XMLSignatureFactory.getInstance("DOM");
            XMLSignature signature = fac.unmarshalXMLSignature(valContext);
            return signature.validate(valContext);
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    public String getA3SupportDocumentation() {
        return certificadoDigitalService.getA3SupportDocumentation();
    }

    private Document parseSecureXml(String xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        dbf.setXIncludeAware(false);
        dbf.setExpandEntityReferences(false);
        return dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private String serialize(Document doc) throws Exception {
        TransformerFactory tf = TransformerFactory.newInstance();
        tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "no");
        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(doc), new StreamResult(writer));
        return writer.toString();
    }

    private String extractDigestValue(Document doc) {
        NodeList digests = doc.getElementsByTagNameNS(XMLSignature.XMLNS, "DigestValue");
        if (digests.getLength() > 0) {
            return digests.item(0).getTextContent().trim();
        }
        return "";
    }

    private static final class X509KeySelector extends KeySelector {
        @Override
        public KeySelectorResult select(KeyInfo keyInfo, Purpose purpose, AlgorithmMethod method, XMLCryptoContext context)
                throws KeySelectorException {
            if (keyInfo == null) {
                throw new KeySelectorException("KeyInfo ausente na assinatura XML.");
            }
            for (Object info : keyInfo.getContent()) {
                if (info instanceof X509Data x509Data) {
                    for (Object certObj : x509Data.getContent()) {
                        if (certObj instanceof X509Certificate cert) {
                            PublicKey key = cert.getPublicKey();
                            if (algEquals(method.getAlgorithm(), key.getAlgorithm())) {
                                return () -> (Key) key;
                            }
                        }
                    }
                }
            }
            throw new KeySelectorException("Nenhuma chave publica compativel encontrada em KeyInfo.");
        }

        private boolean algEquals(String algURI, String algName) {
            return "RSA".equalsIgnoreCase(algName)
                    && (SignatureMethod.RSA_SHA1.equalsIgnoreCase(algURI)
                            || SignatureMethod.RSA_SHA256.equalsIgnoreCase(algURI));
        }
    }
}
