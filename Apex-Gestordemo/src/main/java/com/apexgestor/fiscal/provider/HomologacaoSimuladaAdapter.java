package com.apexgestor.fiscal.provider;

import com.apexgestor.fiscal.domain.UfIbgeRegistry;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.ProvedorFiscalTipo;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Adaptador de simulacao estritamente restrito aos perfis {@code dev}, {@code test} e {@code local}
 * e exclusivamente em ambiente {@code HOMOLOGACAO (tpAmb=2)}.
 *
 * <p>Bloqueado de forma fail-closed quando o perfil {@code prod} estiver ativo ou {@code tpAmb=1}.
 */
@Component
public class HomologacaoSimuladaAdapter implements FiscalProviderPort {

    private static final DateTimeFormatter ISO_BR = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'-03:00'");

    @Autowired(required = false)
    private Environment environment;

    @Override
    public ProvedorFiscalTipo getTipo() {
        return ProvedorFiscalTipo.HOMOLOGACAO_SIMULADA;
    }

    @Override
    public AutorizacaoResponse autorizar(AutorizacaoRequest request) {
        assertAllowed(request.ambiente());
        String protocol = gerarProtocoloSimulado(request.uf());
        LocalDateTime agora = LocalDateTime.now();
        String xmlProc = buildNfeProc(request.xmlAssinado(), request.chaveAcesso(), protocol, agora);
        return new AutorizacaoResponse(
                true,
                false,
                "100",
                "Autorizado o uso da NF-e (SIMULACAO HOMOLOGACAO DEV/TEST - SEM VALOR FISCAL SEFAZ)",
                null,
                protocol,
                agora,
                xmlProc,
                "SIM-" + protocol);
    }

    @Override
    public AutorizacaoResponse consultarProtocolo(ConsultaRequest request) {
        assertAllowed(request.ambiente());
        String protocol = gerarProtocoloSimulado(request.uf());
        return new AutorizacaoResponse(
                true,
                false,
                "100",
                "Autorizado o uso da NF-e (SIMULACAO HOMOLOGACAO DEV/TEST)",
                null,
                protocol,
                LocalDateTime.now(),
                null,
                "SIM-" + protocol);
    }

    @Override
    public EventoResponse enviarEvento(EventoRequest request) {
        assertAllowed(request.ambiente());
        String protocol = gerarProtocoloSimulado(request.uf());
        String retorno = "<retEnvEvento xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"1.00\">"
                + "<cStat>135</cStat><xMotivo>Evento registrado e vinculado a NF-e (SIMULACAO DEV/TEST)</xMotivo>"
                + "<chNFe>" + request.chaveAcesso() + "</chNFe>"
                + "<tpEvento>" + request.tipoEvento() + "</tpEvento>"
                + "<nSeqEvento>" + request.sequenciaEvento() + "</nSeqEvento>"
                + "<nProt>" + protocol + "</nProt>"
                + "</retEnvEvento>";
        return new EventoResponse(true, "135", "Evento registrado (SIMULACAO DEV/TEST)", protocol, retorno);
    }

    @Override
    public InutilizacaoResponse inutilizarNumeracao(InutilizacaoRequest request) {
        assertAllowed(request.ambiente());
        String protocol = gerarProtocoloSimulado(request.uf());
        String retorno = "<retInutNFe xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"4.00\">"
                + "<infInut><cStat>102</cStat><xMotivo>Inutilizacao de numero homologado (SIMULACAO DEV/TEST)</xMotivo>"
                + "<nProt>" + protocol + "</nProt></infInut></retInutNFe>";
        return new InutilizacaoResponse(true, "102", "Inutilizacao homologada (SIMULACAO DEV/TEST)", protocol, retorno);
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
        assertAllowed(ambiente);
        return new StatusServicoResponse(
                true,
                "107",
                "Servico em Operacao (SIMULACAO HOMOLOGACAO DEV/TEST)",
                UfIbgeRegistry.resolve(uf).autorizadorNfe(),
                false);
    }

    public void assertAllowed(AmbienteFiscal ambiente) {
        if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException(
                    "HomologacaoSimuladaAdapter e estritamente proibido no perfil prod. Configure certificado A1 + SEFAZ_NATIVO ou provedor homologado.");
        }
        if (ambiente == AmbienteFiscal.PRODUCAO) {
            throw new IllegalStateException(
                    "HomologacaoSimuladaAdapter nao pode operar em ambiente PRODUCAO (tpAmb=1).");
        }
    }

    private String gerarProtocoloSimulado(String uf) {
        String cUf = UfIbgeRegistry.codigoUf(uf);
        long suffix = Math.abs(System.nanoTime() % 1_000_000_000_000L);
        return "9" + cUf + String.format("%012d", suffix);
    }

    private String buildNfeProc(String xmlAssinado, String chave, String protocolo, LocalDateTime agora) {
        String nfeBody = xmlAssinado == null ? "" : xmlAssinado.replaceFirst("^<\\?xml[^>]*\\?>\\s*", "");
        String dhRecbto = OffsetDateTime.of(agora, ZoneOffset.ofHours(-3)).format(ISO_BR);
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<nfeProc xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"4.00\">"
                + nfeBody
                + "<protNFe versao=\"4.00\"><infProt>"
                + "<tpAmb>2</tpAmb><verAplic>APEX-SIM-4.00</verAplic>"
                + "<chNFe>" + chave + "</chNFe>"
                + "<dhRecbto>" + dhRecbto + "</dhRecbto>"
                + "<nProt>" + protocolo + "</nProt>"
                + "<cStat>100</cStat>"
                + "<xMotivo>Autorizado o uso da NF-e (SIMULACAO DEV/TEST)</xMotivo>"
                + "</infProt></protNFe>"
                + "</nfeProc>";
    }
}
