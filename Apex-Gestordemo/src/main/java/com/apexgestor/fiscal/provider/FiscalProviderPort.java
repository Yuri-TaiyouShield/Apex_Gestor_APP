package com.apexgestor.fiscal.provider;

import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.ProvedorFiscalTipo;
import java.time.LocalDateTime;

/**
 * Porta plugavel para transmissao e consulta de documentos fiscais eletronicos
 * (SEFAZ Nativo SOAP mTLS, provedores REST SaaS ou Homologacao Simulada em dev/test).
 */
public interface FiscalProviderPort {

    ProvedorFiscalTipo getTipo();

    record AutorizacaoRequest(
            Long empresaId,
            Long filialId,
            String uf,
            AmbienteFiscal ambiente,
            ModeloDocumentoFiscal modelo,
            String chaveAcesso,
            int tipoEmissao,
            String xmlAssinado,
            String provedorEndpoint,
            String provedorTokenDecrypted) {
    }

    record AutorizacaoResponse(
            boolean autorizado,
            boolean emProcessamento,
            String codigoStatusSefaz,
            String motivoSefaz,
            String numeroRecibo,
            String numeroProtocolo,
            LocalDateTime autorizadoEm,
            String xmlProtocolado,
            String referenciaExterna) {
    }

    record ConsultaRequest(
            Long empresaId,
            Long filialId,
            String uf,
            AmbienteFiscal ambiente,
            ModeloDocumentoFiscal modelo,
            String chaveAcesso,
            String provedorEndpoint,
            String provedorTokenDecrypted) {
    }

    record EventoRequest(
            Long empresaId,
            Long filialId,
            String uf,
            AmbienteFiscal ambiente,
            ModeloDocumentoFiscal modelo,
            String chaveAcesso,
            String cnpjEmitente,
            String tipoEvento,
            int sequenciaEvento,
            String justificativaOuCorrecao,
            String protocoloNota,
            String xmlEventoAssinado,
            String provedorEndpoint,
            String provedorTokenDecrypted) {
    }

    record EventoResponse(
            boolean homologado,
            String codigoStatusSefaz,
            String motivoSefaz,
            String numeroProtocolo,
            String xmlRetorno) {
    }

    record InutilizacaoRequest(
            Long empresaId,
            Long filialId,
            String uf,
            AmbienteFiscal ambiente,
            ModeloDocumentoFiscal modelo,
            String cnpjEmitente,
            int serie,
            int ano,
            long numeroInicial,
            long numeroFinal,
            String justificativa,
            String xmlInutilizacaoAssinado,
            String provedorEndpoint,
            String provedorTokenDecrypted) {
    }

    record InutilizacaoResponse(
            boolean homologada,
            String codigoStatusSefaz,
            String motivoSefaz,
            String numeroProtocolo,
            String xmlRetorno) {
    }

    record StatusServicoResponse(
            boolean disponivel,
            String codigoStatusSefaz,
            String motivoSefaz,
            String autorizador,
            boolean requerCertificadoA1Real) {
    }

    AutorizacaoResponse autorizar(AutorizacaoRequest request);

    AutorizacaoResponse consultarProtocolo(ConsultaRequest request);

    EventoResponse enviarEvento(EventoRequest request);

    InutilizacaoResponse inutilizarNumeracao(InutilizacaoRequest request);

    StatusServicoResponse consultarStatusServico(
            String uf,
            ModeloDocumentoFiscal modelo,
            AmbienteFiscal ambiente,
            Long empresaId,
            Long filialId,
            String provedorEndpoint,
            String provedorTokenDecrypted);
}
