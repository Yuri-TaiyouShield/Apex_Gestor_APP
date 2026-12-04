package com.apexgestor.fiscal.vault;

/**
 * Contrato de assinatura XMLDSig para documentos e eventos fiscais.
 *
 * <p>Implementacao padrao em servidor: certificado A1 PKCS#12 armazenado no cofre AES-256-GCM.
 * Certificados A3 (token/smartcard) nao permitem exportacao da chave privada para servidor web/cloud
 * e dependem de bridge local PKCS#11 no cliente desktop.
 */
public interface XmlSignerPort {

    enum SignatureAlgorithm {
        RSA_SHA1,
        RSA_SHA256
    }

    record SignedXmlResult(
            String signedXml,
            String digestValueBase64,
            String certificateSerial,
            String certificateSha256) {
    }

    SignedXmlResult signEnvelopedXml(
            String unsignedXml,
            String referenceElementTag,
            Long empresaId,
            Long filialId,
            SignatureAlgorithm algorithm);

    String getA3SupportDocumentation();
}
