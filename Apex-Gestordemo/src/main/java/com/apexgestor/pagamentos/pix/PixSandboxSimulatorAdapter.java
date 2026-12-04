package com.apexgestor.pagamentos.pix;

import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Simulador de homologacao/dev/test para PIX Dinamico.
 * Explicitamente bloqueado quando o profile 'prod' esta ativo.
 */
@Component
public class PixSandboxSimulatorAdapter implements PixProviderPort {

    public static final String PROVIDER_CODE = "sandbox";

    private final PagamentosEnvironmentGuard environmentGuard;

    public PixSandboxSimulatorAdapter(PagamentosEnvironmentGuard environmentGuard) {
        this.environmentGuard = environmentGuard;
    }

    @Override
    public String getProviderCode() {
        return PROVIDER_CODE;
    }

    @Override
    public ChargeResult criarCobrancaDinamica(ChargeCommand command) {
        environmentGuard.assertSandboxAllowed("PIX");
        String location = "pix.sandbox.apexgestor.local/qr/v2/" + command.txid();
        return new ChargeResult(PROVIDER_CODE, location, command.fallbackQrCode());
    }

    @Override
    public StatusResult consultarCobranca(String txid, PixCobranca cobrancaAtual) {
        environmentGuard.assertSandboxAllowed("PIX");
        PixStatus status = cobrancaAtual.getStatus();
        if (status == PixStatus.ATIVA && LocalDateTime.now().isAfter(cobrancaAtual.getExpiracao())) {
            status = PixStatus.EXPIRADA;
        }
        return new StatusResult(PROVIDER_CODE, status, cobrancaAtual.getE2eId(), cobrancaAtual.getPagadorNome());
    }

    @Override
    public RefundResult solicitarDevolucao(RefundCommand command) {
        environmentGuard.assertSandboxAllowed("PIX");
        String rtrId = "D" + UUID.randomUUID().toString().replace("-", "").substring(0, 24).toUpperCase();
        return new RefundResult(PROVIDER_CODE, rtrId, PixDevolucaoStatus.CONCLUIDA);
    }
}
