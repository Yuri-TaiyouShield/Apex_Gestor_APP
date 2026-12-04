package com.apexgestor.fiscal.dto;

import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ProvedorFiscalTipo;
import com.apexgestor.fiscal.model.StatusContingenciaOutbox;
import com.apexgestor.fiscal.model.StatusNotaFiscal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class FiscalDtos {

    private FiscalDtos() {
    }

    public record ConfiguracaoFiscalRequest(
            @Min(1) @Max(4) Integer crt,
            String inscricaoMunicipal,
            String cnae,
            @Size(min = 2, max = 2) String uf,
            String codigoMunicipioIbge,
            String cep,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cidade,
            AmbienteFiscal ambienteFiscal,
            @Min(1) @Max(999) Integer serieNfe,
            @Min(1) Long proximoNumeroNfe,
            @Min(1) @Max(999) Integer serieNfce,
            @Min(1) Long proximoNumeroNfce,
            String cscId,
            String cscTokenPlaintext,
            String qrcodeVersao,
            ProvedorFiscalTipo provedorFiscal,
            String provedorEndpoint,
            String provedorTokenPlaintext,
            Boolean habilitarReformaTributaria,
            String contadorNome,
            String contadorCpf,
            String contadorCrc,
            String contadorCnpj,
            String contadorEmail) {
    }

    public record ConfiguracaoFiscalResponse(
            Long idConfigFiscal,
            Long empresaId,
            Long filialId,
            Integer crt,
            String inscricaoMunicipal,
            String cnae,
            String uf,
            String codigoMunicipioIbge,
            String cep,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cidade,
            AmbienteFiscal ambienteFiscal,
            Integer serieNfe,
            Long proximoNumeroNfe,
            Integer serieNfce,
            Long proximoNumeroNfce,
            String cscId,
            boolean cscTokenConfigurado,
            String qrcodeVersao,
            ProvedorFiscalTipo provedorFiscal,
            String provedorEndpoint,
            boolean provedorTokenConfigurado,
            String modoContingencia,
            boolean contingenciaAtiva,
            String contingenciaMotivo,
            LocalDateTime contingenciaInicio,
            boolean habilitarReformaTributaria,
            String contadorNome,
            String contadorCrc,
            String contadorEmail) {
    }

    public record RegraTributariaRequest(
            @NotBlank @Size(max = 120) String nome,
            @NotNull @Min(1) @Max(4) Integer regimeTributario,
            @NotBlank @Size(max = 24) String tipoOperacao,
            @Size(max = 2) String ufOrigem,
            @Size(max = 2) String ufDestino,
            @Size(max = 8) String ncmPrefixo,
            @Size(max = 10) String cest,
            @NotBlank @Size(min = 4, max = 4) String cfop,
            @Size(max = 4) String cstIcms,
            @Size(max = 4) String csosn,
            BigDecimal aliqIcms,
            BigDecimal reducaoBcIcms,
            BigDecimal aliqFcp,
            BigDecimal mvaSt,
            BigDecimal aliqIcmsSt,
            @Size(max = 4) String cstIpi,
            BigDecimal aliqIpi,
            @Size(max = 4) String cstPis,
            BigDecimal aliqPis,
            @Size(max = 4) String cstCofins,
            BigDecimal aliqCofins,
            @Size(max = 12) String cBenef,
            @Size(max = 20) String cClassTrib,
            @Size(max = 4) String cstIbsCbs,
            BigDecimal aliqIbsUf,
            BigDecimal aliqIbsMun,
            BigDecimal aliqCbs,
            BigDecimal aliqIs,
            @NotNull LocalDate vigenciaInicio,
            LocalDate vigenciaFim,
            Integer prioridade,
            Boolean ativo) {
    }

    public record ProdutoFiscalPerfilRequest(
            @NotNull Long produtoId,
            String cest,
            Integer origemMercadoria,
            String cstIcms,
            String csosn,
            String cstIpi,
            String cstPis,
            String cstCofins,
            String cBenef,
            String exTipi,
            String gtinTributavel,
            String unidadeTributavel,
            BigDecimal fatorTributavel,
            String cClassTrib,
            String cstIbsCbs,
            Boolean sujeitoImpostoSeletivo) {
    }

    public record ItemEmissaoRequest(
            Long produtoId,
            @Size(max = 60) String codigoProduto,
            String gtin,
            @NotBlank @Size(max = 120) String descricao,
            @NotBlank @Size(max = 10) String ncm,
            String cest,
            String cfop,
            Integer origemMercadoria,
            @NotBlank @Size(max = 10) String unidade,
            @NotNull @DecimalMin("0.0001") BigDecimal quantidade,
            @NotNull @DecimalMin("0.0001") BigDecimal valorUnitario,
            BigDecimal valorDesconto,
            BigDecimal valorFrete,
            BigDecimal valorSeguro,
            BigDecimal valorOutros) {
    }

    public record PagamentoEmissaoRequest(
            @NotBlank String meioPagamentoSefaz,
            @NotNull @DecimalMin("0.01") BigDecimal valorPago,
            BigDecimal valorTroco) {
    }

    public record DestinatarioRequest(
            Long clienteId,
            String cpfCnpj,
            String nomeRazao,
            Integer indIeDest,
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

    public record EmitirNotaFiscalRequest(
            Long vendaId,
            @NotBlank String modelo,
            Integer finalidade,
            String naturezaOperacao,
            String tipoEmissao,
            String justificativaContingencia,
            String informacoesComplementares,
            String idempotencyKey,
            @Valid DestinatarioRequest destinatario,
            @Valid List<ItemEmissaoRequest> itens,
            @Valid List<PagamentoEmissaoRequest> pagamentos) {
    }

    public record NotaFiscalItemResponse(
            Long idItemNfSaida,
            Integer numeroItem,
            Long produtoId,
            String codigoProduto,
            String descricao,
            String ncm,
            String cfop,
            String unidadeComercial,
            BigDecimal quantidadeComercial,
            BigDecimal valorUnitarioComercial,
            BigDecimal valorBruto,
            BigDecimal valorDesconto,
            String cstIcms,
            String csosn,
            BigDecimal valorIcms,
            BigDecimal valorIcmsSt,
            BigDecimal valorIpi,
            BigDecimal valorPis,
            BigDecimal valorCofins,
            String cClassTrib,
            String cstIbsCbs,
            BigDecimal valorIbsUf,
            BigDecimal valorIbsMun,
            BigDecimal valorCbs,
            BigDecimal valorIs,
            BigDecimal valorTributosAproxIbpt) {
    }

    public record NotaFiscalEventoResponse(
            Long idEventoNf,
            String tipoEvento,
            Integer sequenciaEvento,
            String justificativaOuCorrecao,
            String statusSefaz,
            String codigoStatusSefaz,
            String motivoSefaz,
            String numeroProtocolo,
            LocalDateTime criadoEm) {
    }

    public record NotaFiscalResponse(
            Long idNfSaida,
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long clienteId,
            String modelo,
            Integer serie,
            Long numero,
            String chaveAcesso,
            Integer ambiente,
            Integer tipoEmissao,
            Integer finalidade,
            String naturezaOperacao,
            LocalDateTime dataEmissao,
            StatusNotaFiscal statusSefaz,
            String codigoStatusSefaz,
            String motivoSefaz,
            String numeroProtocolo,
            LocalDateTime protocoloAutorizadoEm,
            String qrcodeUrl,
            String qrcodeVersao,
            String urlConsultaChave,
            BigDecimal valorProdutos,
            BigDecimal valorDesconto,
            BigDecimal valorIcms,
            BigDecimal valorIcmsSt,
            BigDecimal valorIpi,
            BigDecimal valorPis,
            BigDecimal valorCofins,
            BigDecimal valorIbsUf,
            BigDecimal valorIbsMun,
            BigDecimal valorCbs,
            BigDecimal valorIs,
            BigDecimal valorTributosAproxIbpt,
            BigDecimal valorTotal,
            String provedorFiscal,
            List<NotaFiscalItemResponse> itens) {
    }

    public record EventoCancelamentoRequest(
            @NotBlank @Size(min = 15, max = 255) String justificativa) {
    }

    public record EventoCartaCorrecaoRequest(
            @NotBlank @Size(min = 15, max = 1000) String correcao) {
    }

    public record InutilizarNumeracaoRequest(
            @NotBlank String modelo,
            @NotNull @Min(1) @Max(999) Integer serie,
            @NotNull @Min(1) Long numeroInicial,
            @NotNull @Min(1) Long numeroFinal,
            @NotBlank @Size(min = 15, max = 255) String justificativa) {
    }

    public record AtivarContingenciaRequest(
            @NotBlank String tipoContingencia,
            @NotBlank @Size(min = 15, max = 255) String motivo) {
    }

    public record ContingenciaOutboxResponse(
            Long idContingenciaOutbox,
            Long nfSaidaId,
            String chaveAcesso,
            String modelo,
            Long numero,
            Integer serie,
            String tipoContingencia,
            StatusContingenciaOutbox status,
            LocalDateTime prazoLegalAte,
            boolean alertaPrazoEmitido,
            Integer tentativas,
            LocalDateTime proximaTentativaEm,
            String ultimoErro,
            LocalDateTime transmitidoEm) {
    }

    public record AlertaValidacaoContabil(
            String severidade,
            String codigo,
            String documentoReferencia,
            String mensagem) {
    }

    public record RelatorioValidacaoContabil(
            String competencia,
            boolean aptoParaEntrega,
            int totalDocumentos,
            int totalAlertas,
            List<AlertaValidacaoContabil> alertas) {
    }
}
