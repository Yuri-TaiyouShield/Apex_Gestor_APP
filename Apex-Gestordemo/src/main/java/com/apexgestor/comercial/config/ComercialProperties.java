package com.apexgestor.comercial.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "apex.comercial")
public class ComercialProperties {

    private final CrediarioProperties crediario = new CrediarioProperties();
    private final OrcamentoProperties orcamento = new OrcamentoProperties();

    public CrediarioProperties getCrediario() {
        return crediario;
    }

    public OrcamentoProperties getOrcamento() {
        return orcamento;
    }

    public static class CrediarioProperties {
        private String bureauProvider = "sandbox";
        private String spcSerasaBaseUrl = "";
        private String spcSerasaClientId = "";
        private String lgpdLegalBasis = "PROTECAO_AO_CREDITO_LGPD_ART_7_X";

        public String getBureauProvider() {
            return bureauProvider;
        }

        public void setBureauProvider(String bureauProvider) {
            this.bureauProvider = bureauProvider;
        }

        public String getSpcSerasaBaseUrl() {
            return spcSerasaBaseUrl;
        }

        public void setSpcSerasaBaseUrl(String spcSerasaBaseUrl) {
            this.spcSerasaBaseUrl = spcSerasaBaseUrl;
        }

        public String getSpcSerasaClientId() {
            return spcSerasaClientId;
        }

        public void setSpcSerasaClientId(String spcSerasaClientId) {
            this.spcSerasaClientId = spcSerasaClientId;
        }

        public String getLgpdLegalBasis() {
            return lgpdLegalBasis;
        }

        public void setLgpdLegalBasis(String lgpdLegalBasis) {
            this.lgpdLegalBasis = lgpdLegalBasis;
        }
    }

    public static class OrcamentoProperties {
        private String whatsappProvider = "sandbox";
        private String whatsappGraphApiUrl = "https://graph.facebook.com/v21.0";
        private String whatsappPhoneNumberId = "";
        private String whatsappBearerToken = "";

        public String getWhatsappProvider() {
            return whatsappProvider;
        }

        public void setWhatsappProvider(String whatsappProvider) {
            this.whatsappProvider = whatsappProvider;
        }

        public String getWhatsappGraphApiUrl() {
            return whatsappGraphApiUrl;
        }

        public void setWhatsappGraphApiUrl(String whatsappGraphApiUrl) {
            this.whatsappGraphApiUrl = whatsappGraphApiUrl;
        }

        public String getWhatsappPhoneNumberId() {
            return whatsappPhoneNumberId;
        }

        public void setWhatsappPhoneNumberId(String whatsappPhoneNumberId) {
            this.whatsappPhoneNumberId = whatsappPhoneNumberId;
        }

        public String getWhatsappBearerToken() {
            return whatsappBearerToken;
        }

        public void setWhatsappBearerToken(String whatsappBearerToken) {
            this.whatsappBearerToken = whatsappBearerToken;
        }
    }
}
