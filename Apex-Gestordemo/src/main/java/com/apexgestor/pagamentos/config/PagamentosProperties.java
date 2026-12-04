package com.apexgestor.pagamentos.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "apex.pagamentos")
public class PagamentosProperties {

    private final PixProperties pix = new PixProperties();
    private final TefProperties tef = new TefProperties();
    private final BoletoProperties boleto = new BoletoProperties();

    public PixProperties getPix() {
        return pix;
    }

    public TefProperties getTef() {
        return tef;
    }

    public BoletoProperties getBoleto() {
        return boleto;
    }

    public static class PixProperties {
        private String provider = "sandbox";
        private String apiBaseUrl = "";
        private String clientId = "";
        private String certAlias = "";
        private String webhookHmacSecret = "";
        private boolean mtlsRequired = false;
        private String mtlsVerifyHeader = "X-SSL-Client-Verify";
        private String mtlsFingerprintHeader = "X-SSL-Client-Fingerprint";

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getApiBaseUrl() {
            return apiBaseUrl;
        }

        public void setApiBaseUrl(String apiBaseUrl) {
            this.apiBaseUrl = apiBaseUrl;
        }

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public String getCertAlias() {
            return certAlias;
        }

        public void setCertAlias(String certAlias) {
            this.certAlias = certAlias;
        }

        public String getWebhookHmacSecret() {
            return webhookHmacSecret;
        }

        public void setWebhookHmacSecret(String webhookHmacSecret) {
            this.webhookHmacSecret = webhookHmacSecret;
        }

        public boolean isMtlsRequired() {
            return mtlsRequired;
        }

        public void setMtlsRequired(boolean mtlsRequired) {
            this.mtlsRequired = mtlsRequired;
        }

        public String getMtlsVerifyHeader() {
            return mtlsVerifyHeader;
        }

        public void setMtlsVerifyHeader(String mtlsVerifyHeader) {
            this.mtlsVerifyHeader = mtlsVerifyHeader;
        }

        public String getMtlsFingerprintHeader() {
            return mtlsFingerprintHeader;
        }

        public void setMtlsFingerprintHeader(String mtlsFingerprintHeader) {
            this.mtlsFingerprintHeader = mtlsFingerprintHeader;
        }
    }

    public static class TefProperties {
        private String provider = "sandbox";
        private String sitefHost = "";
        private int sitefPort = 4096;
        private String empresaSitef = "";

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getSitefHost() {
            return sitefHost;
        }

        public void setSitefHost(String sitefHost) {
            this.sitefHost = sitefHost;
        }

        public int getSitefPort() {
            return sitefPort;
        }

        public void setSitefPort(int sitefPort) {
            this.sitefPort = sitefPort;
        }

        public String getEmpresaSitef() {
            return empresaSitef;
        }

        public void setEmpresaSitef(String empresaSitef) {
            this.empresaSitef = empresaSitef;
        }
    }

    public static class BoletoProperties {
        private String provider = "febraban";

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }
    }
}
