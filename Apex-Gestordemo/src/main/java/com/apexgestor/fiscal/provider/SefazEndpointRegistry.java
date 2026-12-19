package com.apexgestor.fiscal.provider;

import com.apexgestor.fiscal.domain.UfIbgeRegistry;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import java.util.Map;

/**
 * Registro de endpoints SOAP 1.2 dos WebServices NF-e 4.00 / NFC-e 4.00
 * por autorizador SEFAZ (UF propria, SVRS, SVAN, SVC-AN, SVC-RS).
 */
public final class SefazEndpointRegistry {

    public enum ServicoSefaz {
        NFE_AUTORIZACAO_4,
        NFE_RET_AUTORIZACAO_4,
        NFE_CONSULTA_PROTOCOLO_4,
        NFE_RECEPCAO_EVENTO_4,
        NFE_INUTILIZACAO_4,
        NFE_STATUS_SERVICO_4
    }

    private static final Map<String, String> BASE_HOMOLOGACAO = Map.ofEntries(
            Map.entry("SVRS", "https://nfe-homologacao.svrs.rs.gov.br/ws"),
            Map.entry("SVRS_NFCE", "https://nfce-homologacao.svrs.rs.gov.br/ws"),
            Map.entry("SP", "https://homologacao.nfe.fazenda.sp.gov.br/ws"),
            Map.entry("SP_NFCE", "https://homologacao.nfce.fazenda.sp.gov.br/ws"),
            Map.entry("MG", "https://hnfe.fazenda.mg.gov.br/nfe2/services"),
            Map.entry("PR", "https://homologacao.nfe.sefa.pr.gov.br/nfe"),
            Map.entry("RS", "https://nfe-homologacao.sefazrs.rs.gov.br/ws"),
            Map.entry("BA", "https://hnfe.sefaz.ba.gov.br/webservices"),
            Map.entry("GO", "https://homolog.sefaz.go.gov.br/nfe/services"),
            Map.entry("MT", "https://homologacao.sefaz.mt.gov.br/nfews/v2/services"),
            Map.entry("MS", "https://homologacao.nfe.ms.gov.br/ws"),
            Map.entry("PE", "https://nfehomolog.sefaz.pe.gov.br/nfe-service/services"),
            Map.entry("AM", "https://homnfe.sefaz.am.gov.br/services2/services"),
            Map.entry("SVAN", "https://hom.sefazvirtual.fazenda.gov.br"),
            Map.entry("SVC-AN", "https://hom.svc.fazenda.gov.br"),
            Map.entry("SVC-RS", "https://nfe-homologacao.svrs.rs.gov.br/ws")
    );

    private static final Map<String, String> BASE_PRODUCAO = Map.ofEntries(
            Map.entry("SVRS", "https://nfe.svrs.rs.gov.br/ws"),
            Map.entry("SVRS_NFCE", "https://nfce.svrs.rs.gov.br/ws"),
            Map.entry("SP", "https://nfe.fazenda.sp.gov.br/ws"),
            Map.entry("SP_NFCE", "https://nfce.fazenda.sp.gov.br/ws"),
            Map.entry("MG", "https://nfe.fazenda.mg.gov.br/nfe2/services"),
            Map.entry("PR", "https://nfe.sefa.pr.gov.br/nfe"),
            Map.entry("RS", "https://nfe.sefazrs.rs.gov.br/ws"),
            Map.entry("BA", "https://nfe.sefaz.ba.gov.br/webservices"),
            Map.entry("GO", "https://nfe.sefaz.go.gov.br/nfe/services"),
            Map.entry("MT", "https://nfe.sefaz.mt.gov.br/nfews/v2/services"),
            Map.entry("MS", "https://nfe.fazenda.ms.gov.br/ws"),
            Map.entry("PE", "https://nfe.sefaz.pe.gov.br/nfe-service/services"),
            Map.entry("AM", "https://nfe.sefaz.am.gov.br/services2/services"),
            Map.entry("SVAN", "https://www.sefazvirtual.fazenda.gov.br"),
            Map.entry("SVC-AN", "https://www.svc.fazenda.gov.br"),
            Map.entry("SVC-RS", "https://nfe.svrs.rs.gov.br/ws")
    );

    private SefazEndpointRegistry() {
    }

    public static String resolveEndpoint(
            String uf,
            ModeloDocumentoFiscal modelo,
            AmbienteFiscal ambiente,
            ServicoSefaz servico,
            boolean contingenciaSvc) {
        var ufInfo = UfIbgeRegistry.resolve(uf);
        String autorizador = contingenciaSvc
                ? ufInfo.autorizadorContingenciaNfe()
                : ufInfo.autorizadorNfe();
        String key = (modelo == ModeloDocumentoFiscal.NFCE && ("SVRS".equals(autorizador) || "SP".equals(autorizador)))
                ? autorizador + "_NFCE"
                : autorizador;

        Map<String, String> table = ambiente == AmbienteFiscal.PRODUCAO ? BASE_PRODUCAO : BASE_HOMOLOGACAO;
        String base = table.getOrDefault(key, table.get("SVRS"));

        String path = switch (servico) {
            case NFE_AUTORIZACAO_4 -> "/NfeAutorizacao4/NFeAutorizacao4.asmx";
            case NFE_RET_AUTORIZACAO_4 -> "/NfeRetAutorizacao4/NFeRetAutorizacao4.asmx";
            case NFE_CONSULTA_PROTOCOLO_4 -> "/NfeConsulta4/NFeConsultaProtocolo4.asmx";
            case NFE_RECEPCAO_EVENTO_4 -> "/NFeRecepcaoEvento4/NFeRecepcaoEvento4.asmx";
            case NFE_INUTILIZACAO_4 -> "/NfeInutilizacao4/NFeInutilizacao4.asmx";
            case NFE_STATUS_SERVICO_4 -> "/NfeStatusServico4/NFeStatusServico4.asmx";
        };
        return base + path;
    }
}
