package com.apexgestor.fiscal.provider;

import com.apexgestor.fiscal.domain.UfIbgeRegistry;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.ProvedorFiscalTipo;
import com.apexgestor.fiscal.provider.SefazEndpointRegistry.ServicoSefaz;
import com.apexgestor.fiscal.vault.CertificadoDigitalService;
import com.apexgestor.fiscal.vault.CertificadoDigitalService.DecryptedA1Material;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

/**
 * Adaptador SOAP 1.2 mTLS (TLS 1.2+ com certificado A1 PKCS#12) para comunicacao direta
 * com os WebServices oficiais da SEFAZ (NFeAutorizacao4, NFeRetAutorizacao4, NFeConsultaProtocolo4,
 * NFeRecepcaoEvento4, NFeInutilizacao4, NFeStatusServico4).
 *
 * <p>Exige obrigatoriamente certificado A1 valido da empresa e credenciamento ativo na SEFAZ da UF.
 */
@Component
public class SefazNativoSoapAdapter implements FiscalProviderPort {

    private final CertificadoDigitalService certificadoDigitalService;

    public SefazNativoSoapAdapter(CertificadoDigitalService certificadoDigitalService) {
        this.certificadoDigitalService = certificadoDigitalService;
    }

    @Override
    public ProvedorFiscalTipo getTipo() {
        return ProvedorFiscalTipo.SEFAZ_NATIVO;
    }

    @Override
    public AutorizacaoResponse autorizar(AutorizacaoRequest request) {
        String cUf = UfIbgeRegistry.codigoUf(request.uf());
        boolean svc = request.tipoEmissao() == 6 || request.tipoEmissao() == 7;
        String endpoint = nonBlank(request.provedorEndpoint(),
                SefazEndpointRegistry.resolveEndpoint(request.uf(), request.modelo(), request.ambiente(),
                        ServicoSefaz.NFE_AUTORIZACAO_4, svc));

        String loteBody = "<enviNFe xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"4.00\">"
                + "<idLote>" + System.currentTimeMillis() + "</idLote>"
                + "<indSinc>1</indSinc>"
                + stripXmlDeclaration(request.xmlAssinado())
                + "</enviNFe>";
        String soap = buildSoap12Envelope("http://www.portalfiscal.inf.br/nfe/wsdl/NFeAutorizacao4", "nfeAutorizacaoLote", loteBody, cUf);
        String xmlRetorno = postSoapMtls(request.empresaId(), request.filialId(), endpoint, soap);
        return parseAutorizacaoRetorno(xmlRetorno);
    }

    @Override
    public AutorizacaoResponse consultarProtocolo(ConsultaRequest request) {
        String cUf = UfIbgeRegistry.codigoUf(request.uf());
        String endpoint = nonBlank(request.provedorEndpoint(),
                SefazEndpointRegistry.resolveEndpoint(request.uf(), request.modelo(), request.ambiente(),
                        ServicoSefaz.NFE_CONSULTA_PROTOCOLO_4, false));

        String body = "<consSitNFe xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"4.00\">"
                + "<tpAmb>" + request.ambiente().getCodigoSefaz() + "</tpAmb>"
                + "<xServ>CONSULTAR</xServ>"
                + "<chNFe>" + request.chaveAcesso() + "</chNFe>"
                + "</consSitNFe>";
        String soap = buildSoap12Envelope("http://www.portalfiscal.inf.br/nfe/wsdl/NFeConsultaProtocolo4", "nfeConsultaNF", body, cUf);
        String xmlRetorno = postSoapMtls(request.empresaId(), request.filialId(), endpoint, soap);
        return parseAutorizacaoRetorno(xmlRetorno);
    }

    @Override
    public EventoResponse enviarEvento(EventoRequest request) {
        String cUf = UfIbgeRegistry.codigoUf(request.uf());
        String endpoint = nonBlank(request.provedorEndpoint(),
                SefazEndpointRegistry.resolveEndpoint(request.uf(), request.modelo(), request.ambiente(),
                        ServicoSefaz.NFE_RECEPCAO_EVENTO_4, false));

        String body = "<envEvento xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"1.00\">"
                + "<idLote>" + System.currentTimeMillis() + "</idLote>"
                + stripXmlDeclaration(request.xmlEventoAssinado())
                + "</envEvento>";
        String soap = buildSoap12Envelope("http://www.portalfiscal.inf.br/nfe/wsdl/NFeRecepcaoEvento4", "nfeRecepcaoEvento", body, cUf);
        String xmlRetorno = postSoapMtls(request.empresaId(), request.filialId(), endpoint, soap);
        String cStat = extractTag(xmlRetorno, "cStat");
        String xMotivo = extractTag(xmlRetorno, "xMotivo");
        String nProt = extractTag(xmlRetorno, "nProt");
        boolean ok = "135".equals(cStat) || "136".equals(cStat) || "128".equals(cStat);
        return new EventoResponse(ok, cStat, xMotivo, nProt, xmlRetorno);
    }

    @Override
    public InutilizacaoResponse inutilizarNumeracao(InutilizacaoRequest request) {
        String cUf = UfIbgeRegistry.codigoUf(request.uf());
        String endpoint = nonBlank(request.provedorEndpoint(),
                SefazEndpointRegistry.resolveEndpoint(request.uf(), request.modelo(), request.ambiente(),
                        ServicoSefaz.NFE_INUTILIZACAO_4, false));

        String soap = buildSoap12Envelope("http://www.portalfiscal.inf.br/nfe/wsdl/NFeInutilizacao4", "nfeInutilizacaoNF",
                stripXmlDeclaration(request.xmlInutilizacaoAssinado()), cUf);
        String xmlRetorno = postSoapMtls(request.empresaId(), request.filialId(), endpoint, soap);
        String cStat = extractTag(xmlRetorno, "cStat");
        String xMotivo = extractTag(xmlRetorno, "xMotivo");
        String nProt = extractTag(xmlRetorno, "nProt");
        return new InutilizacaoResponse("102".equals(cStat), cStat, xMotivo, nProt, xmlRetorno);
    }

    @Override
    public StatusServicoResponse consultarStatusServico(
            String uf,
            ModeloDocumentoFiscal modelo,
            AmbienteFiscal ambiente,
            Long empresaId,
            Long filialId,
            String provedorEndpoint,
            String provedorTokenDecrypted) {
        String cUf = UfIbgeRegistry.codigoUf(uf);
        String endpoint = nonBlank(provedorEndpoint,
                SefazEndpointRegistry.resolveEndpoint(uf, modelo, ambiente, ServicoSefaz.NFE_STATUS_SERVICO_4, false));
        String body = "<consStatServ xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"4.00\">"
                + "<tpAmb>" + ambiente.getCodigoSefaz() + "</tpAmb>"
                + "<cUF>" + cUf + "</cUF>"
                + "<xServ>STATUS</xServ>"
                + "</consStatServ>";
        String soap = buildSoap12Envelope("http://www.portalfiscal.inf.br/nfe/wsdl/NFeStatusServico4", "nfeStatusServicoNF", body, cUf);
        String xmlRetorno = postSoapMtls(empresaId, filialId, endpoint, soap);
        String cStat = extractTag(xmlRetorno, "cStat");
        String xMotivo = extractTag(xmlRetorno, "xMotivo");
        return new StatusServicoResponse("107".equals(cStat), cStat, xMotivo, UfIbgeRegistry.resolve(uf).autorizadorNfe(), true);
    }

    protected String postSoapMtls(Long empresaId, Long filialId, String endpointUrl, String soapPayload) {
        try (DecryptedA1Material material = certificadoDigitalService.loadActiveMaterial(empresaId, filialId)) {
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(material.keyStore(), material.passwordChars());
            SSLContext sslContext = SSLContext.getInstance("TLSv1.2");
            sslContext.init(kmf.getKeyManagers(), null, new SecureRandom());

            HttpClient client = HttpClient.newBuilder()
                    .sslContext(sslContext)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(endpointUrl))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/soap+xml; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(soapPayload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("SEFAZ retornou HTTP " + response.statusCode() + " no endpoint " + endpointUrl);
            }
            return response.body();
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException(
                    "Falha na comunicacao mTLS SOAP com a SEFAZ (" + endpointUrl + "): verifique certificado A1, credenciamento e conectividade.",
                    ex);
        }
    }

    private AutorizacaoResponse parseAutorizacaoRetorno(String xmlRetorno) {
        String cStat = extractTag(xmlRetorno, "cStat");
        String xMotivo = extractTag(xmlRetorno, "xMotivo");
        String nProt = extractTag(xmlRetorno, "nProt");
        String nRec = extractTag(xmlRetorno, "nRec");
        boolean autorizado = "100".equals(cStat) || "150".equals(cStat) || "104".equals(cStat);
        boolean emProcessamento = "103".equals(cStat) || "105".equals(cStat);
        return new AutorizacaoResponse(
                autorizado,
                emProcessamento,
                cStat,
                xMotivo,
                nRec,
                nProt,
                autorizado ? LocalDateTime.now() : null,
                xmlRetorno,
                nProt);
    }

    private String buildSoap12Envelope(String wsdlNamespace, String operation, String bodyContent, String cUf) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<soap12:Envelope xmlns:soap12=\"http://www.w3.org/2003/05/soap-envelope\">"
                + "<soap12:Header>"
                + "<nfeCabecMsg xmlns=\"" + wsdlNamespace + "\">"
                + "<cUF>" + cUf + "</cUF><versaoDados>4.00</versaoDados>"
                + "</nfeCabecMsg>"
                + "</soap12:Header>"
                + "<soap12:Body>"
                + "<nfeDadosMsg xmlns=\"" + wsdlNamespace + "\">" + bodyContent + "</nfeDadosMsg>"
                + "</soap12:Body>"
                + "</soap12:Envelope>";
    }

    private String extractTag(String xml, String tagName) {
        if (xml == null || xml.isBlank()) {
            return "";
        }
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            NodeList list = doc.getElementsByTagNameNS("*", tagName);
            if (list.getLength() == 0) {
                list = doc.getElementsByTagName(tagName);
            }
            return list.getLength() > 0 ? list.item(0).getTextContent().trim() : "";
        } catch (Exception ex) {
            return "";
        }
    }

    private static String stripXmlDeclaration(String xml) {
        if (xml == null) {
            return "";
        }
        return xml.replaceFirst("^<\\?xml[^>]*\\?>\\s*", "");
    }

    private static String nonBlank(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }
}
