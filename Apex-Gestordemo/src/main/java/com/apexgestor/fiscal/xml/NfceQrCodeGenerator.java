package com.apexgestor.fiscal.xml;

import com.apexgestor.fiscal.domain.UfIbgeRegistry;
import com.apexgestor.fiscal.domain.UfIbgeRegistry.UfFiscalInfo;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * Gerador de QR Code oficial da NFC-e (modelo 65):
 * - Versao 2.00: concatenacao com CSC + hash SHA-1 em hexadecimal maiusculo
 * - Versao 3.00 (NT 2025.001): dispensa CSC; em contingencia offline assina com chave privada A1
 */
@Component
public class NfceQrCodeGenerator {

    public record QrCodeResult(
            String qrCodeUrl,
            String urlChave,
            String versao) {
    }

    public QrCodeResult gerar(
            String uf,
            AmbienteFiscal ambiente,
            String chaveAcesso44,
            String versaoQrCode,
            boolean offlineContingencia,
            LocalDateTime dataEmissao,
            BigDecimal valorTotalNf,
            String digestValueBase64,
            String tipoIdDestinatario,
            String documentoDestinatario,
            String cscId,
            String cscToken,
            PrivateKey privateKeyParaV3Offline) {
        UfFiscalInfo ufInfo = UfIbgeRegistry.resolve(uf);
        String baseQrUrl = ambiente == AmbienteFiscal.PRODUCAO
                ? ufInfo.urlConsultaQrCodeProducao()
                : ufInfo.urlConsultaQrCodeHomologacao();
        String urlChave = ambiente == AmbienteFiscal.PRODUCAO
                ? ufInfo.urlConsultaChaveProducao()
                : ufInfo.urlConsultaChaveHomologacao();

        String versao = (versaoQrCode == null || versaoQrCode.isBlank()) ? "3.00" : versaoQrCode.trim();
        if (versao.startsWith("2")) {
            return gerarV2(
                    baseQrUrl, urlChave, ambiente, chaveAcesso44, offlineContingencia,
                    dataEmissao, valorTotalNf, digestValueBase64, cscId, cscToken);
        }
        return gerarV3(
                baseQrUrl, urlChave, ambiente, chaveAcesso44, offlineContingencia,
                dataEmissao, valorTotalNf, tipoIdDestinatario, documentoDestinatario,
                privateKeyParaV3Offline);
    }

    private QrCodeResult gerarV2(
            String baseQrUrl,
            String urlChave,
            AmbienteFiscal ambiente,
            String chave44,
            boolean offline,
            LocalDateTime dataEmissao,
            BigDecimal valorTotal,
            String digestValueBase64,
            String cscId,
            String cscToken) {
        if (cscId == null || cscId.isBlank() || cscToken == null || cscToken.isBlank()) {
            throw new IllegalStateException("CSC ID e CSC Token sao obrigatorios para QR Code NFC-e versao 2.00.");
        }
        String cscIdNum = String.valueOf(Integer.parseInt(cscId.replaceAll("\\D", "")));
        String params;
        if (!offline) {
            params = chave44 + "|2|" + ambiente.getCodigoSefaz() + "|" + cscIdNum;
        } else {
            String dia = String.format("%02d", dataEmissao.getDayOfMonth());
            String vNf = valorTotal.setScale(2, RoundingMode.HALF_UP).toPlainString();
            String digHex = HexFormat.of().formatHex(
                    (digestValueBase64 == null ? "" : digestValueBase64).getBytes(StandardCharsets.UTF_8));
            params = chave44 + "|2|" + ambiente.getCodigoSefaz() + "|" + dia + "|" + vNf + "|" + digHex + "|" + cscIdNum;
        }
        String hash = sha1HexUpper(params + cscToken.trim());
        return new QrCodeResult(baseQrUrl + "?p=" + params + "|" + hash, urlChave, "2.00");
    }

    private QrCodeResult gerarV3(
            String baseQrUrl,
            String urlChave,
            AmbienteFiscal ambiente,
            String chave44,
            boolean offline,
            LocalDateTime dataEmissao,
            BigDecimal valorTotal,
            String tipoIdDestinatario,
            String documentoDestinatario,
            PrivateKey privateKey) {
        if (!offline) {
            String params = chave44 + "|3|" + ambiente.getCodigoSefaz();
            return new QrCodeResult(baseQrUrl + "?p=" + params, urlChave, "3.00");
        }
        String dia = String.format("%02d", dataEmissao.getDayOfMonth());
        String vNf = valorTotal.setScale(2, RoundingMode.HALF_UP).toPlainString();
        String tpIdDest = (documentoDestinatario == null || documentoDestinatario.isBlank())
                ? ""
                : (tipoIdDestinatario == null ? "1" : tipoIdDestinatario);
        String cDest = documentoDestinatario == null ? "" : documentoDestinatario.replaceAll("\\D", "");
        String payloadToSign = chave44 + "|3|" + ambiente.getCodigoSefaz() + "|" + dia + "|" + vNf + "|" + tpIdDest + "|" + cDest;
        if (privateKey == null) {
            throw new IllegalStateException("Chave privada A1 obrigatoria para assinar QR Code v3.00 em contingencia offline.");
        }
        String assinaturaBase64 = signRsaSha1Base64(payloadToSign, privateKey);
        return new QrCodeResult(baseQrUrl + "?p=" + payloadToSign + "|" + assinaturaBase64, urlChave, "3.00");
    }

    private String sha1HexUpper(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().withUpperCase().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao calcular SHA-1 do QR Code NFC-e.", ex);
        }
    }

    private String signRsaSha1Base64(String payload, PrivateKey privateKey) {
        try {
            Signature sig = Signature.getInstance("SHA1withRSA");
            sig.initSign(privateKey);
            sig.update(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(sig.sign());
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao assinar QR Code v3.00 offline com certificado A1.", ex);
        }
    }
}
