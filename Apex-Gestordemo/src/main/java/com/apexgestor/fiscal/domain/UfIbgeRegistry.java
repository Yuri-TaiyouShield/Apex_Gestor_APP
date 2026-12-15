package com.apexgestor.fiscal.domain;

import java.util.Map;
import java.util.Set;

/**
 * Registro oficial de codigos IBGE por UF, autorizadores SEFAZ, URLs de consulta NFC-e
 * e regras legais estaduais de contingencia (EPEC / SVC / NFC-e off-line).
 */
public final class UfIbgeRegistry {

    public record UfFiscalInfo(
            String uf,
            String codigoUf,
            String autorizadorNfe,
            String autorizadorContingenciaNfe,
            boolean permiteEpec,
            boolean permiteOfflineNfce,
            int prazoHorasOfflineNfce,
            String urlConsultaQrCodeHomologacao,
            String urlConsultaQrCodeProducao,
            String urlConsultaChaveHomologacao,
            String urlConsultaChaveProducao) {
    }

    private static final Map<String, UfFiscalInfo> REGISTRY = Map.ofEntries(
            entry("AC", "12", "SVRS", "SVC-AN", true, true, 24, "http://www.sefaznet.ac.gov.br/nfce/qrcode", "http://www.sefaznet.ac.gov.br/nfce/qrcode", "http://www.sefaznet.ac.gov.br/nfce/consulta", "http://www.sefaznet.ac.gov.br/nfce/consulta"),
            entry("AL", "27", "SVRS", "SVC-AN", true, true, 24, "http://nfce.sefaz.al.gov.br/QRCode/consultarNFCe.jsp", "http://nfce.sefaz.al.gov.br/QRCode/consultarNFCe.jsp", "www.sefaz.al.gov.br/nfce/consulta", "www.sefaz.al.gov.br/nfce/consulta"),
            entry("AP", "16", "SVRS", "SVC-AN", true, true, 24, "https://www.sefaz.ap.gov.br/nfcehml/nfce.php", "https://www.sefaz.ap.gov.br/nfce/nfce.php", "https://www.sefaz.ap.gov.br/nfce/consulta", "https://www.sefaz.ap.gov.br/nfce/consulta"),
            entry("AM", "13", "AM", "SVC-RS", true, true, 24, "https://sistemas.sefaz.am.gov.br/nfceweb-hom/consultarNFCe.jsp", "https://sistemas.sefaz.am.gov.br/nfceweb/consultarNFCe.jsp", "www.sefaz.am.gov.br/nfce/consulta", "www.sefaz.am.gov.br/nfce/consulta"),
            entry("BA", "29", "BA", "SVC-RS", true, true, 24, "http://hnfe.sefaz.ba.gov.br/servicos/nfce/modulos/geral/NFCEC_consulta_chave_acesso.aspx", "http://nfe.sefaz.ba.gov.br/servicos/nfce/modulos/geral/NFCEC_consulta_chave_acesso.aspx", "www.sefaz.ba.gov.br/nfce/consulta", "www.sefaz.ba.gov.br/nfce/consulta"),
            entry("CE", "23", "SVRS", "SVC-AN", true, true, 24, "http://nfceh.sefaz.ce.gov.br/pages/ShowNFCe.html", "http://nfce.sefaz.ce.gov.br/pages/ShowNFCe.html", "www.sefaz.ce.gov.br/nfce/consulta", "www.sefaz.ce.gov.br/nfce/consulta"),
            entry("DF", "53", "SVRS", "SVC-AN", true, true, 24, "http://dec.fazenda.df.gov.br/ConsultarNFCe.aspx", "http://www.fazenda.df.gov.br/nfce/qrcode", "www.fazenda.df.gov.br/nfce/consulta", "www.fazenda.df.gov.br/nfce/consulta"),
            entry("ES", "32", "SVRS", "SVC-AN", true, true, 24, "http://homologacao.sefaz.es.gov.br/ConsultaNFCe/qrcode.aspx", "http://app.sefaz.es.gov.br/ConsultaNFCe/qrcode.aspx", "www.sefaz.es.gov.br/nfce/consulta", "www.sefaz.es.gov.br/nfce/consulta"),
            entry("GO", "52", "GO", "SVC-RS", true, true, 24, "https://nfewebhomolog.sefaz.go.gov.br/nfeweb/sites/nfce/danfeNFCe", "https://nfeweb.sefaz.go.gov.br/nfeweb/sites/nfce/danfeNFCe", "www.sefaz.go.gov.br/nfce/consulta", "www.sefaz.go.gov.br/nfce/consulta"),
            entry("MA", "21", "SVAN", "SVC-RS", true, true, 24, "http://homologacao.sefaz.ma.gov.br/portal/nfce/consulta", "http://nfce.sefaz.ma.gov.br/portal/nfce/consulta", "www.sefaz.ma.gov.br/nfce/consulta", "www.sefaz.ma.gov.br/nfce/consulta"),
            entry("MT", "51", "MT", "SVC-RS", true, true, 24, "http://homologacao.sefaz.mt.gov.br/nfce/consultanfce", "https://www.sefaz.mt.gov.br/nfce/consultanfce", "www.sefaz.mt.gov.br/nfce/consulta", "www.sefaz.mt.gov.br/nfce/consulta"),
            entry("MS", "50", "MS", "SVC-RS", true, true, 24, "http://www.dfe.ms.gov.br/nfce/qrcode", "http://www.dfe.ms.gov.br/nfce/qrcode", "www.dfe.ms.gov.br/nfce/consulta", "www.dfe.ms.gov.br/nfce/consulta"),
            entry("MG", "31", "MG", "SVC-AN", true, true, 24, "https://portalsped.fazenda.mg.gov.br/portalnfce/sistema/qrcode.xhtml", "https://portalsped.fazenda.mg.gov.br/portalnfce/sistema/qrcode.xhtml", "portalsped.fazenda.mg.gov.br/portalnfce", "portalsped.fazenda.mg.gov.br/portalnfce"),
            entry("PA", "15", "SVRS", "SVC-AN", true, true, 24, "https://appnfc.sefa.pa.gov.br/portal-homologacao/view/consultas/nfce/nfceForm.seam", "https://appnfc.sefa.pa.gov.br/portal/view/consultas/nfce/nfceForm.seam", "www.sefa.pa.gov.br/nfce/consulta", "www.sefa.pa.gov.br/nfce/consulta"),
            entry("PB", "25", "SVRS", "SVC-AN", false, true, 24, "http://www.sefaz.pb.gov.br/nfcehom", "http://www.sefaz.pb.gov.br/nfce", "www.sefaz.pb.gov.br/nfce/consulta", "www.sefaz.pb.gov.br/nfce/consulta"),
            entry("PR", "41", "PR", "SVC-RS", false, true, 24, "http://www.fazenda.pr.gov.br/nfce/qrcode", "http://www.fazenda.pr.gov.br/nfce/qrcode", "www.fazenda.pr.gov.br/nfce/consulta", "www.fazenda.pr.gov.br/nfce/consulta"),
            entry("PE", "26", "PE", "SVC-RS", true, true, 24, "http://nfcehomolog.sefaz.pe.gov.br/nfce/consulta", "http://nfce.sefaz.pe.gov.br/nfce/consulta", "nfce.sefaz.pe.gov.br/nfce/consulta", "nfce.sefaz.pe.gov.br/nfce/consulta"),
            entry("PI", "22", "SVRS", "SVC-AN", true, true, 24, "http://www.sefaz.pi.gov.br/nfce/qrcode", "http://www.sefaz.pi.gov.br/nfce/qrcode", "www.sefaz.pi.gov.br/nfce/consulta", "www.sefaz.pi.gov.br/nfce/consulta"),
            entry("RJ", "33", "SVRS", "SVC-AN", true, true, 24, "https://consultadfe.fazenda.rj.gov.br/consultaNFCe/QRCode", "https://consultadfe.fazenda.rj.gov.br/consultaNFCe/QRCode", "www.fazenda.rj.gov.br/nfce/consulta", "www.fazenda.rj.gov.br/nfce/consulta"),
            entry("RN", "24", "SVRS", "SVC-AN", true, true, 24, "http://hom.nfce.set.rn.gov.br/consultarNFCe.aspx", "http://nfce.set.rn.gov.br/consultarNFCe.aspx", "www.set.rn.gov.br/nfce/consulta", "www.set.rn.gov.br/nfce/consulta"),
            entry("RS", "43", "RS", "SVC-AN", true, true, 24, "https://www.sefaz.rs.gov.br/NFCE/NFCE-COM.aspx", "https://www.sefaz.rs.gov.br/NFCE/NFCE-COM.aspx", "www.sefaz.rs.gov.br/nfce/consulta", "www.sefaz.rs.gov.br/nfce/consulta"),
            entry("RO", "11", "SVRS", "SVC-AN", true, true, 24, "http://www.nfce.sefin.ro.gov.br/consultanfce/consulta.jsp", "http://www.nfce.sefin.ro.gov.br/consultanfce/consulta.jsp", "www.nfce.sefin.ro.gov.br", "www.nfce.sefin.ro.gov.br"),
            entry("RR", "14", "SVRS", "SVC-AN", true, true, 24, "http://200.174.88.103:8080/nfce/servlet/qrcode", "https://www.sefaz.rr.gov.br/nfce/servlet/qrcode", "www.sefaz.rr.gov.br/nfce/consulta", "www.sefaz.rr.gov.br/nfce/consulta"),
            entry("SC", "42", "SVRS", "SVC-AN", true, true, 24, "https://hom.sat.sef.sc.gov.br/nfce/consulta", "https://sat.sef.sc.gov.br/nfce/consulta", "sat.sef.sc.gov.br/nfce/consulta", "sat.sef.sc.gov.br/nfce/consulta"),
            entry("SP", "35", "SP", "SVC-AN", true, true, 24, "https://www.homologacao.nfce.fazenda.sp.gov.br/NFCeConsultaPublica/Paginas/ConsultaQRCode.aspx", "https://www.nfce.fazenda.sp.gov.br/NFCeConsultaPublica/Paginas/ConsultaQRCode.aspx", "www.nfce.fazenda.sp.gov.br/consulta", "www.nfce.fazenda.sp.gov.br/consulta"),
            entry("SE", "28", "SVRS", "SVC-AN", true, true, 24, "http://www.hom.nfe.se.gov.br/nfce/qrcode", "http://www.nfce.se.gov.br/nfce/qrcode", "www.nfce.se.gov.br/nfce/consulta", "www.nfce.se.gov.br/nfce/consulta"),
            entry("TO", "17", "SVRS", "SVC-AN", true, true, 24, "http://homologacao.sefaz.to.gov.br/nfce/qrcode", "http://www.sefaz.to.gov.br/nfce/qrcode", "www.sefaz.to.gov.br/nfce/consulta", "www.sefaz.to.gov.br/nfce/consulta")
    );

    private static final Set<String> VALID_UFS = REGISTRY.keySet();

    private UfIbgeRegistry() {
    }

    public static UfFiscalInfo resolve(String uf) {
        if (uf == null || uf.isBlank()) {
            throw new IllegalArgumentException("UF da filial e obrigatoria para operacoes fiscais SEFAZ.");
        }
        UfFiscalInfo info = REGISTRY.get(uf.trim().toUpperCase());
        if (info == null) {
            throw new IllegalArgumentException("UF invalida ou nao suportada: " + uf);
        }
        return info;
    }

    public static String codigoUf(String uf) {
        return resolve(uf).codigoUf();
    }

    public static boolean isUfValida(String uf) {
        return uf != null && VALID_UFS.contains(uf.trim().toUpperCase());
    }

    private static Map.Entry<String, UfFiscalInfo> entry(
            String uf,
            String codigoUf,
            String autorizadorNfe,
            String autorizadorCont,
            boolean permiteEpec,
            boolean permiteOfflineNfce,
            int prazoHorasOffline,
            String urlQrHml,
            String urlQrProd,
            String urlChaveHml,
            String urlChaveProd) {
        return Map.entry(uf, new UfFiscalInfo(
                uf, codigoUf, autorizadorNfe, autorizadorCont,
                permiteEpec, permiteOfflineNfce, prazoHorasOffline,
                urlQrHml, urlQrProd, urlChaveHml, urlChaveProd));
    }
}
