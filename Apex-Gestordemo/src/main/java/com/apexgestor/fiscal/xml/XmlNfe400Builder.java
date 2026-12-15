package com.apexgestor.fiscal.xml;

import com.apexgestor.fiscal.domain.UfIbgeRegistry;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.TipoEmissaoFiscal;
import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Construtor oficial de XML NF-e 4.00 (modelo 55) e NFC-e 4.00 (modelo 65),
 * incluindo suporte a Reforma Tributaria NT 2025.002-RTC (&lt;IBSCBS&gt;, &lt;IS&gt;, &lt;ISTot&gt;, &lt;IBSCBSTot&gt;)
 * e &lt;infNFeSupl&gt; para QR Code NFC-e v2.00 / v3.00.
 */
@Component
public class XmlNfe400Builder {

    public static final String NFE_NAMESPACE = "http://www.portalfiscal.inf.br/nfe";
    private static final DateTimeFormatter ISO_BR_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'-03:00'");

    public record EmitenteXmlData(
            String cnpj,
            String razaoSocial,
            String nomeFantasia,
            String inscricaoEstadual,
            String inscricaoMunicipal,
            String cnae,
            int crt,
            String uf,
            String codigoMunicipioIbge,
            String cidade,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cep) {
    }

    public record DestinatarioXmlData(
            String documento,
            String nomeRazao,
            int indIeDest,
            String inscricaoEstadual,
            String email,
            String uf,
            String codigoMunicipioIbge,
            String cidade,
            String logradouro,
            String numero,
            String bairro,
            String cep) {
    }

    public record PagamentoXmlData(
            String meioPagamentoSefaz,
            BigDecimal valorPago,
            BigDecimal valorTroco) {
    }

    public String buildNfeXml(
            NotaFiscalSaida nota,
            ConfiguracaoFiscalFilial cfg,
            EmitenteXmlData emitente,
            DestinatarioXmlData destinatario,
            List<PagamentoXmlData> pagamentos,
            String cNf8,
            int cDv,
            String informacoesComplementares) {
        return buildNfeXml(nota, cfg, emitente, destinatario, pagamentos, cNf8, cDv, informacoesComplementares, null);
    }

    public String buildNfeXml(
            NotaFiscalSaida nota,
            ConfiguracaoFiscalFilial cfg,
            EmitenteXmlData emitente,
            DestinatarioXmlData destinatario,
            List<PagamentoXmlData> pagamentos,
            String cNf8,
            int cDv,
            String informacoesComplementares,
            String modFreteOverride) {
        try {
            DocumentBuilderFactory dbf = createSecureDbf();
            DocumentBuilder builder = dbf.newDocumentBuilder();
            Document doc = builder.newDocument();

            Element nfe = doc.createElementNS(NFE_NAMESPACE, "NFe");
            doc.appendChild(nfe);

            Element infNFe = doc.createElementNS(NFE_NAMESPACE, "infNFe");
            infNFe.setAttribute("versao", "4.00");
            infNFe.setAttribute("Id", "NFe" + nota.getChaveAcesso());
            nfe.appendChild(infNFe);

            appendIde(doc, infNFe, nota, emitente, destinatario, cfg, cNf8, cDv);
            appendEmit(doc, infNFe, emitente);
            if (destinatario != null && ((destinatario.documento() != null && !destinatario.documento().isBlank())
                    || ModeloDocumentoFiscal.NFE.getCodigo().equals(nota.getModelo()))) {
                appendDest(doc, infNFe, nota, destinatario);
            }

            boolean temRtc = false;
            boolean temIs = false;
            for (NotaFiscalSaidaItem item : nota.getItens()) {
                boolean itemRtc = (item.getCstIbsCbs() != null && !item.getCstIbsCbs().isBlank())
                        || (item.getCClassTrib() != null && !item.getCClassTrib().isBlank())
                        || item.getValorIbsUf().compareTo(BigDecimal.ZERO) > 0
                        || item.getValorIbsMun().compareTo(BigDecimal.ZERO) > 0
                        || item.getValorCbs().compareTo(BigDecimal.ZERO) > 0;
                boolean itemIs = item.getValorIs().compareTo(BigDecimal.ZERO) > 0
                        || item.getAliqIs().compareTo(BigDecimal.ZERO) > 0;
                if (itemRtc) {
                    temRtc = true;
                }
                if (itemIs) {
                    temIs = true;
                }
                appendDet(doc, infNFe, item, emitente.crt(), itemRtc, itemIs);
            }

            appendTotal(doc, infNFe, nota, temRtc, temIs);
            appendTransp(doc, infNFe, nota, modFreteOverride);
            appendPag(doc, infNFe, nota, pagamentos);
            appendInfAdic(doc, infNFe, nota, informacoesComplementares);

            return serialize(doc);
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao construir XML NF-e/NFC-e 4.00.", ex);
        }
    }

    public String appendInfNFeSupl(String nfeXml, String qrCodeUrl, String urlChave) {
        if (qrCodeUrl == null || qrCodeUrl.isBlank()) {
            return nfeXml;
        }
        try {
            DocumentBuilderFactory dbf = createSecureDbf();
            Document doc = dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(nfeXml.getBytes(StandardCharsets.UTF_8)));
            Element root = doc.getDocumentElement();
            if (!"NFe".equals(root.getLocalName())) {
                throw new IllegalArgumentException("Elemento raiz deve ser <NFe>.");
            }
            Element existing = findChild(root, "infNFeSupl");
            if (existing != null) {
                root.removeChild(existing);
            }
            Element supl = doc.createElementNS(NFE_NAMESPACE, "infNFeSupl");
            Element qrEl = doc.createElementNS(NFE_NAMESPACE, "qrCode");
            qrEl.appendChild(doc.createCDATASection(qrCodeUrl));
            supl.appendChild(qrEl);
            addText(doc, supl, "urlChave", nonBlank(urlChave, "www.fazenda.gov.br/nfce/consulta"));

            Element sig = findChild(root, "Signature");
            if (sig != null) {
                root.insertBefore(supl, sig);
            } else {
                root.appendChild(supl);
            }
            return serialize(doc);
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao inserir <infNFeSupl> no XML NFC-e.", ex);
        }
    }

    private void appendIde(
            Document doc,
            Element infNFe,
            NotaFiscalSaida nota,
            EmitenteXmlData emitente,
            DestinatarioXmlData destinatario,
            ConfiguracaoFiscalFilial cfg,
            String cNf8,
            int cDv) {
        Element ide = doc.createElementNS(NFE_NAMESPACE, "ide");
        infNFe.appendChild(ide);

        String cUf = UfIbgeRegistry.codigoUf(emitente.uf());
        boolean interestadual = destinatario != null && destinatario.uf() != null
                && !destinatario.uf().isBlank()
                && !destinatario.uf().equalsIgnoreCase(emitente.uf());
        String idDest = ModeloDocumentoFiscal.NFCE.getCodigo().equals(nota.getModelo())
                ? "1"
                : (interestadual ? "2" : "1");

        addText(doc, ide, "cUF", cUf);
        addText(doc, ide, "cNF", cNf8);
        addText(doc, ide, "natOp", limit(nonBlank(nota.getNaturezaOperacao(), "VENDA DE MERCADORIA"), 60));
        addText(doc, ide, "mod", nota.getModelo());
        addText(doc, ide, "serie", String.valueOf(nota.getSerie()));
        addText(doc, ide, "nNF", String.valueOf(nota.getNumero()));
        addText(doc, ide, "dhEmi", nota.getDataEmissao().atOffset(ZoneOffset.ofHours(-3)).format(ISO_BR_FORMATTER));
        if (ModeloDocumentoFiscal.NFE.getCodigo().equals(nota.getModelo()) && nota.getDataSaidaEntrada() != null) {
            addText(doc, ide, "dhSaiEnt", nota.getDataSaidaEntrada().atOffset(ZoneOffset.ofHours(-3)).format(ISO_BR_FORMATTER));
        }
        addText(doc, ide, "tpNF", "1");
        addText(doc, ide, "idDest", idDest);
        addText(doc, ide, "cMunFG", nonBlank(emitente.codigoMunicipioIbge(), cUf + "00100"));
        addText(doc, ide, "tpImp", ModeloDocumentoFiscal.NFCE.getCodigo().equals(nota.getModelo()) ? "4" : "1");
        addText(doc, ide, "tpEmis", String.valueOf(nota.getTipoEmissao()));
        addText(doc, ide, "cDV", String.valueOf(cDv));
        addText(doc, ide, "tpAmb", String.valueOf(nota.getAmbiente()));
        addText(doc, ide, "finNFe", String.valueOf(nota.getFinalidade()));
        addText(doc, ide, "indFinal", ModeloDocumentoFiscal.NFCE.getCodigo().equals(nota.getModelo()) ? "1" : "1");
        addText(doc, ide, "indPres", ModeloDocumentoFiscal.NFCE.getCodigo().equals(nota.getModelo()) ? "1" : "1");
        addText(doc, ide, "procEmi", "0");
        addText(doc, ide, "verProc", "ApexGestor-4.00");

        if (nota.getTipoEmissao() != TipoEmissaoFiscal.NORMAL.getCodigo()) {
            addText(doc, ide, "dhCont", nota.getDataEmissao().atOffset(ZoneOffset.ofHours(-3)).format(ISO_BR_FORMATTER));
            addText(doc, ide, "xJust", limit(nonBlank(
                    cfg != null ? cfg.getContingenciaMotivo() : null,
                    "Indisponibilidade temporaria de comunicacao com a SEFAZ"), 255));
        }
    }

    private void appendEmit(Document doc, Element infNFe, EmitenteXmlData emitente) {
        Element emit = doc.createElementNS(NFE_NAMESPACE, "emit");
        infNFe.appendChild(emit);

        addText(doc, emit, "CNPJ", digitsOnly(emitente.cnpj()));
        addText(doc, emit, "xNome", limit(nonBlank(emitente.razaoSocial(), "EMITENTE NAO INFORMADO"), 60));
        if (emitente.nomeFantasia() != null && !emitente.nomeFantasia().isBlank()) {
            addText(doc, emit, "xFant", limit(emitente.nomeFantasia(), 60));
        }

        Element enderEmit = doc.createElementNS(NFE_NAMESPACE, "enderEmit");
        emit.appendChild(enderEmit);
        String cUf = UfIbgeRegistry.codigoUf(emitente.uf());
        addText(doc, enderEmit, "xLgr", limit(nonBlank(emitente.logradouro(), "RUA NAO INFORMADA"), 60));
        addText(doc, enderEmit, "nro", limit(nonBlank(emitente.numero(), "S/N"), 60));
        if (emitente.complemento() != null && !emitente.complemento().isBlank()) {
            addText(doc, enderEmit, "xCpl", limit(emitente.complemento(), 60));
        }
        addText(doc, enderEmit, "xBairro", limit(nonBlank(emitente.bairro(), "CENTRO"), 60));
        addText(doc, enderEmit, "cMun", nonBlank(emitente.codigoMunicipioIbge(), cUf + "00100"));
        addText(doc, enderEmit, "xMun", limit(nonBlank(emitente.cidade(), "MUNICIPIO"), 60));
        addText(doc, enderEmit, "UF", emitente.uf().trim().toUpperCase());
        addText(doc, enderEmit, "CEP", padLeft(digitsOnly(nonBlank(emitente.cep(), "01001000")), 8, '0'));
        addText(doc, enderEmit, "cPais", "1058");
        addText(doc, enderEmit, "xPais", "BRASIL");

        addText(doc, emit, "IE", nonBlank(digitsOnly(emitente.inscricaoEstadual()), "ISENTO"));
        if (emitente.inscricaoMunicipal() != null && !emitente.inscricaoMunicipal().isBlank()) {
            addText(doc, emit, "IM", limit(emitente.inscricaoMunicipal(), 15));
        }
        if (emitente.cnae() != null && !emitente.cnae().isBlank()) {
            addText(doc, emit, "CNAE", limit(digitsOnly(emitente.cnae()), 7));
        }
        addText(doc, emit, "CRT", String.valueOf(emitente.crt()));
    }

    private void appendDest(Document doc, Element infNFe, NotaFiscalSaida nota, DestinatarioXmlData dest) {
        Element destEl = doc.createElementNS(NFE_NAMESPACE, "dest");
        infNFe.appendChild(destEl);

        String docDigits = digitsOnly(dest.documento());
        if (docDigits.length() == 14) {
            addText(doc, destEl, "CNPJ", docDigits);
        } else if (docDigits.length() == 11) {
            addText(doc, destEl, "CPF", docDigits);
        }
        String xNome = Integer.valueOf(AmbienteFiscal.HOMOLOGACAO.getCodigoSefaz()).equals(nota.getAmbiente())
                ? "NF-E EMITIDA EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL"
                : limit(nonBlank(dest.nomeRazao(), "CONSUMIDOR"), 60);
        addText(doc, destEl, "xNome", xNome);

        if (ModeloDocumentoFiscal.NFE.getCodigo().equals(nota.getModelo())) {
            Element enderDest = doc.createElementNS(NFE_NAMESPACE, "enderDest");
            destEl.appendChild(enderDest);
            String ufDest = nonBlank(dest.uf(), "SP").toUpperCase();
            String cUfDest = UfIbgeRegistry.isUfValida(ufDest) ? UfIbgeRegistry.codigoUf(ufDest) : "35";
            addText(doc, enderDest, "xLgr", limit(nonBlank(dest.logradouro(), "NAO INFORMADO"), 60));
            addText(doc, enderDest, "nro", limit(nonBlank(dest.numero(), "S/N"), 60));
            addText(doc, enderDest, "xBairro", limit(nonBlank(dest.bairro(), "CENTRO"), 60));
            addText(doc, enderDest, "cMun", nonBlank(dest.codigoMunicipioIbge(), cUfDest + "00100"));
            addText(doc, enderDest, "xMun", limit(nonBlank(dest.cidade(), "MUNICIPIO"), 60));
            addText(doc, enderDest, "UF", ufDest);
            addText(doc, enderDest, "CEP", padLeft(digitsOnly(nonBlank(dest.cep(), "01001000")), 8, '0'));
            addText(doc, enderDest, "cPais", "1058");
            addText(doc, enderDest, "xPais", "BRASIL");
        }

        int indIe = dest.indIeDest() > 0 ? dest.indIeDest() : 9;
        addText(doc, destEl, "indIEDest", String.valueOf(indIe));
        if (indIe == 1 && dest.inscricaoEstadual() != null && !dest.inscricaoEstadual().isBlank()) {
            addText(doc, destEl, "IE", digitsOnly(dest.inscricaoEstadual()));
        }
        if (dest.email() != null && !dest.email().isBlank()) {
            addText(doc, destEl, "email", limit(dest.email(), 60));
        }
    }

    private void appendDet(
            Document doc,
            Element infNFe,
            NotaFiscalSaidaItem item,
            int crt,
            boolean incluirRtc,
            boolean incluirIs) {
        Element det = doc.createElementNS(NFE_NAMESPACE, "det");
        det.setAttribute("nItem", String.valueOf(item.getNumeroItem()));
        infNFe.appendChild(det);

        Element prod = doc.createElementNS(NFE_NAMESPACE, "prod");
        det.appendChild(prod);
        addText(doc, prod, "cProd", limit(item.getCodigoProduto(), 60));
        addText(doc, prod, "cEAN", validGtinOrSemGtin(item.getGtin()));
        addText(doc, prod, "xProd", limit(item.getDescricao(), 120));
        addText(doc, prod, "NCM", padLeft(digitsOnly(item.getNcm()), 8, '0'));
        if (item.getCest() != null && !item.getCest().isBlank()) {
            addText(doc, prod, "CEST", padLeft(digitsOnly(item.getCest()), 7, '0'));
        }
        if (item.getCBenef() != null && !item.getCBenef().isBlank()) {
            addText(doc, prod, "cBenef", limit(item.getCBenef(), 10));
        }
        addText(doc, prod, "CFOP", item.getCfop());
        addText(doc, prod, "uCom", limit(item.getUnidadeComercial(), 6));
        addText(doc, prod, "qCom", formatDecimal(item.getQuantidadeComercial(), 4));
        addText(doc, prod, "vUnCom", formatDecimal(item.getValorUnitarioComercial(), 4));
        addText(doc, prod, "vProd", formatDecimal(item.getValorBruto(), 2));
        addText(doc, prod, "cEANTrib", validGtinOrSemGtin(item.getGtin()));
        addText(doc, prod, "uTrib", limit(item.getUnidadeTributavel(), 6));
        addText(doc, prod, "qTrib", formatDecimal(item.getQuantidadeTributavel(), 4));
        addText(doc, prod, "vUnTrib", formatDecimal(item.getValorUnitarioTributavel(), 4));
        if (item.getValorFrete().compareTo(BigDecimal.ZERO) > 0) {
            addText(doc, prod, "vFrete", formatDecimal(item.getValorFrete(), 2));
        }
        if (item.getValorSeguro().compareTo(BigDecimal.ZERO) > 0) {
            addText(doc, prod, "vSeg", formatDecimal(item.getValorSeguro(), 2));
        }
        if (item.getValorDesconto().compareTo(BigDecimal.ZERO) > 0) {
            addText(doc, prod, "vDesc", formatDecimal(item.getValorDesconto(), 2));
        }
        if (item.getValorOutros().compareTo(BigDecimal.ZERO) > 0) {
            addText(doc, prod, "vOutro", formatDecimal(item.getValorOutros(), 2));
        }
        addText(doc, prod, "indTot", "1");

        Element imposto = doc.createElementNS(NFE_NAMESPACE, "imposto");
        det.appendChild(imposto);
        if (item.getValorTributosAproxIbpt().compareTo(BigDecimal.ZERO) > 0) {
            addText(doc, imposto, "vTotTrib", formatDecimal(item.getValorTributosAproxIbpt(), 2));
        }

        appendIcmsTag(doc, imposto, item, crt);
        appendIpiTag(doc, imposto, item);
        appendPisTag(doc, imposto, item);
        appendCofinsTag(doc, imposto, item);

        if (incluirIs) {
            Element isEl = doc.createElementNS(NFE_NAMESPACE, "IS");
            imposto.appendChild(isEl);
            addText(doc, isEl, "CSTIS", "000");
            addText(doc, isEl, "cClassTribIS", nonBlank(item.getCClassTrib(), "000001"));
            addText(doc, isEl, "vBCIS", formatDecimal(item.getBaseIbsCbs(), 2));
            addText(doc, isEl, "pIS", formatDecimal(item.getAliqIs(), 4));
            addText(doc, isEl, "vIS", formatDecimal(item.getValorIs(), 2));
        }
        if (incluirRtc) {
            Element ibscbs = doc.createElementNS(NFE_NAMESPACE, "IBSCBS");
            imposto.appendChild(ibscbs);
            addText(doc, ibscbs, "CST", nonBlank(item.getCstIbsCbs(), "000"));
            addText(doc, ibscbs, "cClassTrib", nonBlank(item.getCClassTrib(), "000001"));
            Element gIbsCbs = doc.createElementNS(NFE_NAMESPACE, "gIBSCBS");
            ibscbs.appendChild(gIbsCbs);
            addText(doc, gIbsCbs, "vBC", formatDecimal(item.getBaseIbsCbs(), 2));

            Element gIbsUf = doc.createElementNS(NFE_NAMESPACE, "gIBSUF");
            gIbsCbs.appendChild(gIbsUf);
            addText(doc, gIbsUf, "pIBSUF", formatDecimal(item.getAliqIbsUf(), 4));
            addText(doc, gIbsUf, "vIBSUF", formatDecimal(item.getValorIbsUf(), 2));

            Element gIbsMun = doc.createElementNS(NFE_NAMESPACE, "gIBSMun");
            gIbsCbs.appendChild(gIbsMun);
            addText(doc, gIbsMun, "pIBSMun", formatDecimal(item.getAliqIbsMun(), 4));
            addText(doc, gIbsMun, "vIBSMun", formatDecimal(item.getValorIbsMun(), 2));

            Element gCbs = doc.createElementNS(NFE_NAMESPACE, "gCBS");
            gIbsCbs.appendChild(gCbs);
            addText(doc, gCbs, "pCBS", formatDecimal(item.getAliqCbs(), 4));
            addText(doc, gCbs, "vCBS", formatDecimal(item.getValorCbs(), 2));
        }
    }

    private void appendIcmsTag(Document doc, Element imposto, NotaFiscalSaidaItem item, int crt) {
        Element icms = doc.createElementNS(NFE_NAMESPACE, "ICMS");
        imposto.appendChild(icms);
        String orig = String.valueOf(item.getOrigemMercadoria() != null ? item.getOrigemMercadoria() : 0);

        if (crt == 1 || crt == 2 || crt == 4) {
            String csosn = nonBlank(item.getCsosn(), "102");
            String tag = switch (csosn) {
                case "101" -> "ICMSSN101";
                case "102", "103", "300", "400" -> "ICMSSN102";
                case "500" -> "ICMSSN500";
                default -> "ICMSSN900";
            };
            Element group = doc.createElementNS(NFE_NAMESPACE, tag);
            icms.appendChild(group);
            addText(doc, group, "orig", orig);
            addText(doc, group, "CSOSN", csosn);
            if ("ICMSSN101".equals(tag)) {
                addText(doc, group, "pCredSN", formatDecimal(item.getAliqIcms(), 4));
                addText(doc, group, "vCredICMSSN", formatDecimal(item.getValorIcms(), 2));
            } else if ("ICMSSN900".equals(tag) && item.getValorIcms().compareTo(BigDecimal.ZERO) > 0) {
                addText(doc, group, "modBC", "3");
                addText(doc, group, "vBC", formatDecimal(item.getBaseIcms(), 2));
                addText(doc, group, "pICMS", formatDecimal(item.getAliqIcms(), 4));
                addText(doc, group, "vICMS", formatDecimal(item.getValorIcms(), 2));
            }
            return;
        }

        String cst = nonBlank(item.getCstIcms(), "00");
        String tag = switch (cst) {
            case "10" -> "ICMS10";
            case "20" -> "ICMS20";
            case "40", "41", "50" -> "ICMS40";
            case "60" -> "ICMS60";
            case "90" -> "ICMS90";
            default -> "ICMS00";
        };
        Element group = doc.createElementNS(NFE_NAMESPACE, tag);
        icms.appendChild(group);
        addText(doc, group, "orig", orig);
        addText(doc, group, "CST", cst);
        if ("ICMS00".equals(tag) || "ICMS20".equals(tag) || "ICMS10".equals(tag) || "ICMS90".equals(tag)) {
            addText(doc, group, "modBC", "3");
            addText(doc, group, "vBC", formatDecimal(item.getBaseIcms(), 2));
            addText(doc, group, "pICMS", formatDecimal(item.getAliqIcms(), 4));
            addText(doc, group, "vICMS", formatDecimal(item.getValorIcms(), 2));
            if (item.getValorFcp().compareTo(BigDecimal.ZERO) > 0) {
                addText(doc, group, "vFCP", formatDecimal(item.getValorFcp(), 2));
            }
            if ("ICMS10".equals(tag) || ("ICMS90".equals(tag) && item.getValorIcmsSt().compareTo(BigDecimal.ZERO) > 0)) {
                addText(doc, group, "modBCST", "4");
                addText(doc, group, "vBCST", formatDecimal(item.getBaseIcmsSt(), 2));
                addText(doc, group, "vICMSST", formatDecimal(item.getValorIcmsSt(), 2));
            }
        }
    }

    private void appendIpiTag(Document doc, Element imposto, NotaFiscalSaidaItem item) {
        if (item.getValorIpi().compareTo(BigDecimal.ZERO) <= 0 && item.getCstIpi() == null) {
            return;
        }
        Element ipi = doc.createElementNS(NFE_NAMESPACE, "IPI");
        imposto.appendChild(ipi);
        addText(doc, ipi, "cEnq", "999");
        String cst = nonBlank(item.getCstIpi(), "99");
        if ("00".equals(cst) || "49".equals(cst) || "50".equals(cst) || "99".equals(cst)) {
            Element ipiTrib = doc.createElementNS(NFE_NAMESPACE, "IPITrib");
            ipi.appendChild(ipiTrib);
            addText(doc, ipiTrib, "CST", cst);
            addText(doc, ipiTrib, "vBC", formatDecimal(item.getValorBruto(), 2));
            addText(doc, ipiTrib, "pIPI", "0.00");
            addText(doc, ipiTrib, "vIPI", formatDecimal(item.getValorIpi(), 2));
        } else {
            Element ipiNt = doc.createElementNS(NFE_NAMESPACE, "IPINT");
            ipi.appendChild(ipiNt);
            addText(doc, ipiNt, "CST", cst);
        }
    }

    private void appendPisTag(Document doc, Element imposto, NotaFiscalSaidaItem item) {
        Element pis = doc.createElementNS(NFE_NAMESPACE, "PIS");
        imposto.appendChild(pis);
        String cst = nonBlank(item.getCstPis(), "49");
        if ("01".equals(cst) || "02".equals(cst)) {
            Element pisAliq = doc.createElementNS(NFE_NAMESPACE, "PISAliq");
            pis.appendChild(pisAliq);
            addText(doc, pisAliq, "CST", cst);
            addText(doc, pisAliq, "vBC", formatDecimal(item.getValorBruto(), 2));
            addText(doc, pisAliq, "pPIS", calcularPercentual(item.getValorPis(), item.getValorBruto()));
            addText(doc, pisAliq, "vPIS", formatDecimal(item.getValorPis(), 2));
        } else if ("04".equals(cst) || "05".equals(cst) || "06".equals(cst) || "07".equals(cst) || "08".equals(cst) || "09".equals(cst)) {
            Element pisNt = doc.createElementNS(NFE_NAMESPACE, "PISNT");
            pis.appendChild(pisNt);
            addText(doc, pisNt, "CST", cst);
        } else {
            Element pisOutr = doc.createElementNS(NFE_NAMESPACE, "PISOutr");
            pis.appendChild(pisOutr);
            addText(doc, pisOutr, "CST", cst);
            addText(doc, pisOutr, "vBC", "0.00");
            addText(doc, pisOutr, "pPIS", "0.00");
            addText(doc, pisOutr, "vPIS", formatDecimal(item.getValorPis(), 2));
        }
    }

    private void appendCofinsTag(Document doc, Element imposto, NotaFiscalSaidaItem item) {
        Element cofins = doc.createElementNS(NFE_NAMESPACE, "COFINS");
        imposto.appendChild(cofins);
        String cst = nonBlank(item.getCstCofins(), "49");
        if ("01".equals(cst) || "02".equals(cst)) {
            Element cofinsAliq = doc.createElementNS(NFE_NAMESPACE, "COFINSAliq");
            cofins.appendChild(cofinsAliq);
            addText(doc, cofinsAliq, "CST", cst);
            addText(doc, cofinsAliq, "vBC", formatDecimal(item.getValorBruto(), 2));
            addText(doc, cofinsAliq, "pCOFINS", calcularPercentual(item.getValorCofins(), item.getValorBruto()));
            addText(doc, cofinsAliq, "vCOFINS", formatDecimal(item.getValorCofins(), 2));
        } else if ("04".equals(cst) || "05".equals(cst) || "06".equals(cst) || "07".equals(cst) || "08".equals(cst) || "09".equals(cst)) {
            Element cofinsNt = doc.createElementNS(NFE_NAMESPACE, "COFINSNT");
            cofins.appendChild(cofinsNt);
            addText(doc, cofinsNt, "CST", cst);
        } else {
            Element cofinsOutr = doc.createElementNS(NFE_NAMESPACE, "COFINSOutr");
            cofins.appendChild(cofinsOutr);
            addText(doc, cofinsOutr, "CST", cst);
            addText(doc, cofinsOutr, "vBC", "0.00");
            addText(doc, cofinsOutr, "pCOFINS", "0.00");
            addText(doc, cofinsOutr, "vCOFINS", formatDecimal(item.getValorCofins(), 2));
        }
    }

    private void appendTotal(Document doc, Element infNFe, NotaFiscalSaida nota, boolean temRtc, boolean temIs) {
        Element total = doc.createElementNS(NFE_NAMESPACE, "total");
        infNFe.appendChild(total);

        Element icmsTot = doc.createElementNS(NFE_NAMESPACE, "ICMSTot");
        total.appendChild(icmsTot);

        BigDecimal baseIcmsTotal = nota.getItens().stream()
                .map(NotaFiscalSaidaItem::getBaseIcms)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal baseStTotal = nota.getItens().stream()
                .map(NotaFiscalSaidaItem::getBaseIcmsSt)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        addText(doc, icmsTot, "vBC", formatDecimal(baseIcmsTotal, 2));
        addText(doc, icmsTot, "vICMS", formatDecimal(nota.getValorIcms(), 2));
        addText(doc, icmsTot, "vICMSDeson", "0.00");
        addText(doc, icmsTot, "vFCP", formatDecimal(nota.getValorFcp(), 2));
        addText(doc, icmsTot, "vBCST", formatDecimal(baseStTotal, 2));
        addText(doc, icmsTot, "vST", formatDecimal(nota.getValorIcmsSt(), 2));
        addText(doc, icmsTot, "vFCPST", "0.00");
        addText(doc, icmsTot, "vFCPSTRet", "0.00");
        addText(doc, icmsTot, "vProd", formatDecimal(nota.getValorProdutos(), 2));
        addText(doc, icmsTot, "vFrete", formatDecimal(nota.getValorFrete(), 2));
        addText(doc, icmsTot, "vSeg", formatDecimal(nota.getValorSeguro(), 2));
        addText(doc, icmsTot, "vDesc", formatDecimal(nota.getValorDesconto(), 2));
        addText(doc, icmsTot, "vII", "0.00");
        addText(doc, icmsTot, "vIPI", formatDecimal(nota.getValorIpi(), 2));
        addText(doc, icmsTot, "vIPIDevol", "0.00");
        addText(doc, icmsTot, "vPIS", formatDecimal(nota.getValorPis(), 2));
        addText(doc, icmsTot, "vCOFINS", formatDecimal(nota.getValorCofins(), 2));
        addText(doc, icmsTot, "vOutro", formatDecimal(nota.getValorOutros(), 2));
        addText(doc, icmsTot, "vNF", formatDecimal(nota.getValorTotal(), 2));
        if (nota.getValorTributosAproxIbpt().compareTo(BigDecimal.ZERO) > 0) {
            addText(doc, icmsTot, "vTotTrib", formatDecimal(nota.getValorTributosAproxIbpt(), 2));
        }

        if (temIs) {
            Element isTot = doc.createElementNS(NFE_NAMESPACE, "ISTot");
            total.appendChild(isTot);
            addText(doc, isTot, "vIS", formatDecimal(nota.getValorIs(), 2));
        }
        if (temRtc) {
            Element ibscbsTot = doc.createElementNS(NFE_NAMESPACE, "IBSCBSTot");
            total.appendChild(ibscbsTot);
            BigDecimal baseRtc = nota.getItens().stream()
                    .map(NotaFiscalSaidaItem::getBaseIbsCbs)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            addText(doc, ibscbsTot, "vBCIBSCBS", formatDecimal(baseRtc, 2));
            Element gIbs = doc.createElementNS(NFE_NAMESPACE, "gIBS");
            ibscbsTot.appendChild(gIbs);
            addText(doc, gIbs, "vIBSUF", formatDecimal(nota.getValorIbsUf(), 2));
            addText(doc, gIbs, "vIBSMun", formatDecimal(nota.getValorIbsMun(), 2));
            addText(doc, gIbs, "vIBS", formatDecimal(nota.getValorIbsUf().add(nota.getValorIbsMun()), 2));
            Element gCbs = doc.createElementNS(NFE_NAMESPACE, "gCBS");
            ibscbsTot.appendChild(gCbs);
            addText(doc, gCbs, "vCBS", formatDecimal(nota.getValorCbs(), 2));
        }
    }

    private void appendTransp(Document doc, Element infNFe, NotaFiscalSaida nota, String modFreteOverride) {
        Element transp = doc.createElementNS(NFE_NAMESPACE, "transp");
        infNFe.appendChild(transp);
        String modFrete;
        if (modFreteOverride != null && !modFreteOverride.isBlank()) {
            modFrete = modFreteOverride.trim();
        } else if (nota.getValorFrete() != null && nota.getValorFrete().compareTo(BigDecimal.ZERO) > 0) {
            modFrete = "0";
        } else {
            modFrete = "9";
        }
        addText(doc, transp, "modFrete", modFrete);
    }

    private void appendPag(Document doc, Element infNFe, NotaFiscalSaida nota, List<PagamentoXmlData> pagamentos) {
        Element pag = doc.createElementNS(NFE_NAMESPACE, "pag");
        infNFe.appendChild(pag);
        BigDecimal troco = BigDecimal.ZERO;
        if (pagamentos == null || pagamentos.isEmpty()) {
            Element detPag = doc.createElementNS(NFE_NAMESPACE, "detPag");
            pag.appendChild(detPag);
            addText(doc, detPag, "tPag", "01");
            addText(doc, detPag, "vPag", formatDecimal(nota.getValorTotal(), 2));
        } else {
            for (PagamentoXmlData p : pagamentos) {
                Element detPag = doc.createElementNS(NFE_NAMESPACE, "detPag");
                pag.appendChild(detPag);
                addText(doc, detPag, "tPag", nonBlank(p.meioPagamentoSefaz(), "99"));
                addText(doc, detPag, "vPag", formatDecimal(p.valorPago(), 2));
                if (p.valorTroco() != null && p.valorTroco().compareTo(BigDecimal.ZERO) > 0) {
                    troco = troco.add(p.valorTroco());
                }
            }
        }
        if (troco.compareTo(BigDecimal.ZERO) > 0) {
            addText(doc, pag, "vTroco", formatDecimal(troco, 2));
        }
    }

    private void appendInfAdic(Document doc, Element infNFe, NotaFiscalSaida nota, String extraInfo) {
        StringBuilder sb = new StringBuilder();
        if (nota.getValorTributosAproxIbpt().compareTo(BigDecimal.ZERO) > 0) {
            sb.append("Val Aprox Tributos: R$ ").append(formatDecimal(nota.getValorTributosAproxIbpt(), 2))
                    .append(" - Fonte: IBPT (Lei 12.741/2012).");
        }
        if (extraInfo != null && !extraInfo.isBlank()) {
            if (!sb.isEmpty()) {
                sb.append(" ");
            }
            sb.append(extraInfo.trim());
        }
        if (!sb.isEmpty()) {
            Element infAdic = doc.createElementNS(NFE_NAMESPACE, "infAdic");
            infNFe.appendChild(infAdic);
            addText(doc, infAdic, "infCpl", limit(sb.toString(), 5000));
        }
    }

    private static DocumentBuilderFactory createSecureDbf() throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        dbf.setXIncludeAware(false);
        dbf.setExpandEntityReferences(false);
        return dbf;
    }

    private static String serialize(Document doc) throws Exception {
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

    private static Element findChild(Element parent, String localName) {
        var children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element el && localName.equals(el.getLocalName())) {
                return el;
            }
        }
        return null;
    }

    private static void addText(Document doc, Element parent, String tagName, String value) {
        Element el = doc.createElementNS(NFE_NAMESPACE, tagName);
        el.setTextContent(value == null ? "" : value);
        parent.appendChild(el);
    }

    private static String validGtinOrSemGtin(String gtin) {
        String digits = digitsOnly(gtin);
        if (digits.length() == 8 || digits.length() == 12 || digits.length() == 13 || digits.length() == 14) {
            return digits;
        }
        return "SEM GTIN";
    }

    private static String calcularPercentual(BigDecimal valor, BigDecimal base) {
        if (valor == null || base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
            return "0.00";
        }
        return valor.multiply(new BigDecimal("100")).divide(base, 2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String formatDecimal(BigDecimal value, int scale) {
        return (value == null ? BigDecimal.ZERO : value).setScale(scale, RoundingMode.HALF_UP).toPlainString();
    }

    private static String digitsOnly(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }

    private static String nonBlank(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }

    private static String limit(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String padLeft(String value, int len, char pad) {
        if (value.length() >= len) {
            return value.substring(0, len);
        }
        return String.valueOf(pad).repeat(len - value.length()) + value;
    }
}
