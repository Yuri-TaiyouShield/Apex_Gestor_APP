package com.apexgestor.fiscal.provider;

import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.ProvedorFiscalTipo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Contrato REST compartilhado para integracao plugavel com provedores fiscais
 * terceirizados (FocusNFe, NuvemFiscal e Tecnospeed).
 */
public abstract class AbstractRestFiscalProviderAdapter implements FiscalProviderPort {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    protected abstract String defaultBaseUrl(AmbienteFiscal ambiente);

    protected abstract String authHeaderValue(String token);

    @Override
    public AutorizacaoResponse autorizar(AutorizacaoRequest request) {
        requireTokenAndEndpoint(request.provedorTokenDecrypted(), request.provedorEndpoint(), request.ambiente());
        String baseUrl = resolveBaseUrl(request.provedorEndpoint(), request.ambiente());
        String payload = toJson(Map.of(
                "modelo", request.modelo().getCodigo(),
                "chaveAcesso", request.chaveAcesso(),
                "ambiente", request.ambiente().name(),
                "xmlAssinadoBase64", Base64.getEncoder().encodeToString(request.xmlAssinado().getBytes(StandardCharsets.UTF_8))));
        JsonNode json = sendJson("POST", baseUrl + "/v2/fiscal/documentos", request.provedorTokenDecrypted(), payload);
        String status = json.path("status").asText("");
        boolean autorizado = "autorizado".equalsIgnoreCase(status) || "autorizada".equalsIgnoreCase(status);
        boolean processando = "processando_autorizacao".equalsIgnoreCase(status) || "processando".equalsIgnoreCase(status);
        return new AutorizacaoResponse(
                autorizado,
                processando,
                json.path("codigo_sefaz").asText(autorizado ? "100" : ""),
                json.path("mensagem_sefaz").asText(status),
                json.path("recibo").asText(""),
                json.path("protocolo").asText(""),
                autorizado ? LocalDateTime.now() : null,
                json.path("xml_protocolado").asText(request.xmlAssinado()),
                json.path("ref").asText(request.chaveAcesso()));
    }

    @Override
    public AutorizacaoResponse consultarProtocolo(ConsultaRequest request) {
        requireTokenAndEndpoint(request.provedorTokenDecrypted(), request.provedorEndpoint(), request.ambiente());
        String baseUrl = resolveBaseUrl(request.provedorEndpoint(), request.ambiente());
        JsonNode json = sendJson("GET", baseUrl + "/v2/fiscal/documentos/" + request.chaveAcesso(),
                request.provedorTokenDecrypted(), null);
        String status = json.path("status").asText("");
        boolean autorizado = "autorizado".equalsIgnoreCase(status) || "autorizada".equalsIgnoreCase(status);
        return new AutorizacaoResponse(
                autorizado,
                "processando".equalsIgnoreCase(status),
                json.path("codigo_sefaz").asText(""),
                json.path("mensagem_sefaz").asText(status),
                "",
                json.path("protocolo").asText(""),
                autorizado ? LocalDateTime.now() : null,
                json.path("xml_protocolado").asText(""),
                json.path("ref").asText(request.chaveAcesso()));
    }

    @Override
    public EventoResponse enviarEvento(EventoRequest request) {
        requireTokenAndEndpoint(request.provedorTokenDecrypted(), request.provedorEndpoint(), request.ambiente());
        String baseUrl = resolveBaseUrl(request.provedorEndpoint(), request.ambiente());
        String payload = toJson(Map.of(
                "chaveAcesso", request.chaveAcesso(),
                "tipoEvento", request.tipoEvento(),
                "sequencia", request.sequenciaEvento(),
                "justificativa", request.justificativaOuCorrecao()));
        JsonNode json = sendJson("POST", baseUrl + "/v2/fiscal/documentos/" + request.chaveAcesso() + "/eventos",
                request.provedorTokenDecrypted(), payload);
        String status = json.path("status").asText("");
        boolean ok = "autorizado".equalsIgnoreCase(status) || "homologado".equalsIgnoreCase(status);
        return new EventoResponse(
                ok,
                json.path("codigo_sefaz").asText(ok ? "135" : ""),
                json.path("mensagem_sefaz").asText(status),
                json.path("protocolo").asText(""),
                json.toString());
    }

    @Override
    public InutilizacaoResponse inutilizarNumeracao(InutilizacaoRequest request) {
        requireTokenAndEndpoint(request.provedorTokenDecrypted(), request.provedorEndpoint(), request.ambiente());
        String baseUrl = resolveBaseUrl(request.provedorEndpoint(), request.ambiente());
        String payload = toJson(Map.of(
                "modelo", request.modelo().getCodigo(),
                "serie", request.serie(),
                "numeroInicial", request.numeroInicial(),
                "numeroFinal", request.numeroFinal(),
                "justificativa", request.justificativa()));
        JsonNode json = sendJson("POST", baseUrl + "/v2/fiscal/inutilizacoes", request.provedorTokenDecrypted(), payload);
        boolean ok = "autorizado".equalsIgnoreCase(json.path("status").asText(""));
        return new InutilizacaoResponse(
                ok,
                json.path("codigo_sefaz").asText(ok ? "102" : ""),
                json.path("mensagem_sefaz").asText(""),
                json.path("protocolo").asText(""),
                json.toString());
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
        requireTokenAndEndpoint(provedorTokenDecrypted, provedorEndpoint, ambiente);
        return new StatusServicoResponse(true, "107", "Provedor REST configurado (" + getTipo() + ")", getTipo().name(), false);
    }

    private void requireTokenAndEndpoint(String token, String customEndpoint, AmbienteFiscal ambiente) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Token/credencial do provedor fiscal " + getTipo() + " nao configurado no cofre da filial.");
        }
        String base = resolveBaseUrl(customEndpoint, ambiente);
        if (!base.startsWith("https://")) {
            throw new IllegalStateException("Endpoint do provedor fiscal deve usar HTTPS.");
        }
    }

    private String resolveBaseUrl(String customEndpoint, AmbienteFiscal ambiente) {
        String raw = (customEndpoint != null && !customEndpoint.isBlank()) ? customEndpoint.trim() : defaultBaseUrl(ambiente);
        return raw.endsWith("/") ? raw.substring(0, raw.length() - 1) : raw;
    }

    private JsonNode sendJson(String method, String url, String token, String body) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", authHeaderValue(token))
                    .header("Content-Type", "application/json");
            if ("POST".equals(method)) {
                builder.POST(HttpRequest.BodyPublishers.ofString(body == null ? "{}" : body, StandardCharsets.UTF_8));
            } else {
                builder.GET();
            }
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Provedor " + getTipo() + " retornou HTTP " + response.statusCode());
            }
            return objectMapper.readTree(response.body());
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Falha na comunicacao REST com provedor " + getTipo(), ex);
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao serializar payload JSON fiscal.", ex);
        }
    }

    @Component
    public static class FocusNfeFiscalAdapter extends AbstractRestFiscalProviderAdapter {
        @Override
        public ProvedorFiscalTipo getTipo() {
            return ProvedorFiscalTipo.FOCUS_NFE;
        }

        @Override
        protected String defaultBaseUrl(AmbienteFiscal ambiente) {
            return ambiente == AmbienteFiscal.PRODUCAO
                    ? "https://api.focusnfe.com.br"
                    : "https://homologacao.focusnfe.com.br";
        }

        @Override
        protected String authHeaderValue(String token) {
            return "Basic " + Base64.getEncoder().encodeToString((token + ":").getBytes(StandardCharsets.UTF_8));
        }
    }

    @Component
    public static class NuvemFiscalAdapter extends AbstractRestFiscalProviderAdapter {
        @Override
        public ProvedorFiscalTipo getTipo() {
            return ProvedorFiscalTipo.NUVEM_FISCAL;
        }

        @Override
        protected String defaultBaseUrl(AmbienteFiscal ambiente) {
            return ambiente == AmbienteFiscal.PRODUCAO
                    ? "https://api.nuvemfiscal.com.br"
                    : "https://api.sandbox.nuvemfiscal.com.br";
        }

        @Override
        protected String authHeaderValue(String token) {
            return "Bearer " + token;
        }
    }

    @Component
    public static class TecnospeedFiscalAdapter extends AbstractRestFiscalProviderAdapter {
        @Override
        public ProvedorFiscalTipo getTipo() {
            return ProvedorFiscalTipo.TECNOSPEED;
        }

        @Override
        protected String defaultBaseUrl(AmbienteFiscal ambiente) {
            return ambiente == AmbienteFiscal.PRODUCAO
                    ? "https://api.plugnotas.com.br"
                    : "https://api.sandbox.plugnotas.com.br";
        }

        @Override
        protected String authHeaderValue(String token) {
            return "Bearer " + token;
        }
    }
}
