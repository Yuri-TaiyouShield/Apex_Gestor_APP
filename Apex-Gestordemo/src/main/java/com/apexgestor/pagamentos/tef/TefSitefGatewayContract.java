package com.apexgestor.pagamentos.tef;

import com.apexgestor.pagamentos.config.PagamentosProperties;
import org.springframework.stereotype.Component;

/**
 * Contrato de integracao para Pinpad / CliSiTef / PayGo em producao.
 * Nao simula autorizacao: exige servidor SiTef/bridge configurado e canal ativo.
 */
@Component
public class TefSitefGatewayContract implements TefProviderPort {

    public static final String PROVIDER_CODE = "sitef";

    private final PagamentosProperties properties;

    public TefSitefGatewayContract(PagamentosProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getProviderCode() {
        return PROVIDER_CODE;
    }

    @Override
    public AutorizarResult autorizar(AutorizarCommand command) {
        assertConfigured();
        throw new IllegalStateException(
                "Bridge CliSiTef/Pinpad (" + properties.getTef().getSitefHost() + ":"
                        + properties.getTef().getSitefPort() + ") requer agente local PDV/Pinpad ativo.");
    }

    @Override
    public AutorizarResult consultarPendencia(TefTransacao transacao) {
        assertConfigured();
        throw new IllegalStateException("Consulta de pendencia CliSiTef requer agente local PDV/Pinpad ativo.");
    }

    @Override
    public CancelarResult cancelar(CancelarCommand command) {
        assertConfigured();
        throw new IllegalStateException("Cancelamento CliSiTef requer agente local PDV/Pinpad ativo.");
    }

    private void assertConfigured() {
        String host = properties.getTef().getSitefHost();
        String empresa = properties.getTef().getEmpresaSitef();
        if (host == null || host.isBlank() || empresa == null || empresa.isBlank()) {
            throw new IllegalStateException(
                    "Provedor TEF 'sitef' nao configurado: defina apex.pagamentos.tef.sitef-host e "
                            + "apex.pagamentos.tef.empresa-sitef.");
        }
    }
}
