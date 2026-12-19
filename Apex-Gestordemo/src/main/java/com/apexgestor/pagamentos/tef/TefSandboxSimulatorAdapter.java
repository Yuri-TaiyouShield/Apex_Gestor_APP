package com.apexgestor.pagamentos.tef;

import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/**
 * Simulador de homologacao/dev/test para fluxo TEF / Pinpad.
 * Explicitamente bloqueado no profile 'prod'.
 */
@Component
public class TefSandboxSimulatorAdapter implements TefProviderPort {

    public static final String PROVIDER_CODE = "sandbox";
    private static final DateTimeFormatter RECEIPT_DT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final PagamentosEnvironmentGuard environmentGuard;

    public TefSandboxSimulatorAdapter(PagamentosEnvironmentGuard environmentGuard) {
        this.environmentGuard = environmentGuard;
    }

    @Override
    public String getProviderCode() {
        return PROVIDER_CODE;
    }

    @Override
    public AutorizarResult autorizar(AutorizarCommand command) {
        environmentGuard.assertSandboxAllowed("TEF");
        TefTransacao tx = command.transacao();

        if (command.simularFalhaComunicacao()) {
            return new AutorizarResult(
                    PROVIDER_CODE,
                    TefStatus.PENDENTE,
                    true,
                    null,
                    null,
                    null,
                    null,
                    "SANDBOX-SITEF",
                    null,
                    "91",
                    "Timeout de comunicacao com o Pinpad/Autorizadora. Execute recuperacao.",
                    null,
                    null);
        }

        if (command.simularNegacao()) {
            String motivo = (command.motivoNegacao() != null && !command.motivoNegacao().isBlank())
                    ? command.motivoNegacao().trim()
                    : "Transacao negada pelo emissor (Sandbox 51).";
            return new AutorizarResult(
                    PROVIDER_CODE,
                    TefStatus.NEGADA,
                    false,
                    null,
                    null,
                    defaultString(command.bandeiraInformada(), "VISA"),
                    null,
                    defaultString(command.redeAdquirente(), "SANDBOX-REDE"),
                    defaultString(command.ultimosDigitosCartao(), "4242"),
                    "51",
                    motivo,
                    null,
                    null);
        }

        String nsuHost = defaultString(command.nsuHostInformado(), generateDigits(9));
        String nsuSitef = defaultString(command.nsuSitefInformado(), generateDigits(6));
        String authCode = defaultString(command.codigoAutorizacaoInformado(), generateDigits(6));
        String bandeira = defaultString(command.bandeiraInformada(), "VISA");
        String rede = defaultString(command.redeAdquirente(), "SANDBOX-ADQ");
        String panSuffix = defaultString(command.ultimosDigitosCartao(), "4242");

        String receiptClient = formatReceipt("VIA CLIENTE", tx, nsuSitef, nsuHost, authCode, bandeira, panSuffix);
        String receiptMerchant = formatReceipt("VIA ESTABELECIMENTO", tx, nsuSitef, nsuHost, authCode, bandeira, panSuffix);

        return new AutorizarResult(
                PROVIDER_CODE,
                TefStatus.AUTORIZADA,
                false,
                nsuHost,
                nsuSitef,
                bandeira,
                authCode,
                rede,
                panSuffix,
                "00",
                "Autorizada com sucesso",
                receiptClient,
                receiptMerchant);
    }

    @Override
    public AutorizarResult consultarPendencia(TefTransacao transacao) {
        environmentGuard.assertSandboxAllowed("TEF");
        String nsuHost = defaultString(transacao.getNsuHost(), generateDigits(9));
        String nsuSitef = defaultString(transacao.getNsuSitef(), generateDigits(6));
        String authCode = defaultString(transacao.getCodigoAutorizacao(), generateDigits(6));
        String bandeira = defaultString(transacao.getBandeira(), "MASTERCARD");
        String panSuffix = defaultString(transacao.getUltimosDigitosCartao(), "5151");

        return new AutorizarResult(
                PROVIDER_CODE,
                TefStatus.AUTORIZADA,
                false,
                nsuHost,
                nsuSitef,
                bandeira,
                authCode,
                defaultString(transacao.getRedeAdquirente(), "SANDBOX-ADQ"),
                panSuffix,
                "00",
                "Pendencia recuperada e confirmada junto ao host TEF",
                formatReceipt("VIA CLIENTE (RECUPERADA)", transacao, nsuSitef, nsuHost, authCode, bandeira, panSuffix),
                formatReceipt("VIA ESTABELECIMENTO (RECUPERADA)", transacao, nsuSitef, nsuHost, authCode, bandeira, panSuffix));
    }

    @Override
    public CancelarResult cancelar(CancelarCommand command) {
        environmentGuard.assertSandboxAllowed("TEF");
        TefTransacao tx = command.transacao();
        BigDecimal totalRestante = tx.getValor().subtract(tx.getValorEstornado()).subtract(command.valorCancelar());
        TefStatus statusResultante = totalRestante.signum() <= 0 ? TefStatus.CANCELADA : TefStatus.ESTORNADA;
        String comprovante = String.format(
                "COMPROVANTE CANCELAMENTO TEF (SANDBOX)%nNSU SITEF: %s | NSU HOST: %s%nVALOR CANCELADO: R$ %s%nMOTIVO: %s%nDATA: %s",
                tx.getNsuSitef(),
                tx.getNsuHost(),
                command.valorCancelar().setScale(2, RoundingMode.HALF_UP).toPlainString(),
                defaultString(command.motivo(), "Solicitacao operacional"),
                LocalDateTime.now().format(RECEIPT_DT));
        return new CancelarResult(statusResultante, "00", "Cancelamento/estorno TEF confirmado", comprovante);
    }

    private String formatReceipt(
            String via,
            TefTransacao tx,
            String nsuSitef,
            String nsuHost,
            String authCode,
            String bandeira,
            String panSuffix) {
        return String.format(
                "APEX GESTOR TEF - %s%nMODALIDADE: %s (%s %dx)%nBANDEIRA: %s FINAL ****%s%nVALOR: R$ %s%nNSU SITEF: %s | NSU HOST: %s | AUT: %s%nDATA: %s",
                via,
                tx.getModalidade(),
                tx.getTipoParcelamento(),
                tx.getParcelas(),
                bandeira,
                panSuffix,
                tx.getValor().setScale(2, RoundingMode.HALF_UP).toPlainString(),
                nsuSitef,
                nsuHost,
                authCode,
                LocalDateTime.now().format(RECEIPT_DT));
    }

    private String generateDigits(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(ThreadLocalRandom.current().nextInt(10));
        }
        return sb.toString();
    }

    private String defaultString(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
