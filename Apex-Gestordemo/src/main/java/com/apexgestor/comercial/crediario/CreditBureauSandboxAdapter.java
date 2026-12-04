package com.apexgestor.comercial.crediario;

import com.apexgestor.comercial.config.ComercialEnvironmentGuard;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Simulador sandbox para analise de credito em dev/test.
 * Explicitamente bloqueado no profile 'prod'.
 */
@Component
public class CreditBureauSandboxAdapter implements CreditBureauPort {

    public static final String PROVIDER_CODE = "sandbox";

    private final ComercialEnvironmentGuard environmentGuard;

    public CreditBureauSandboxAdapter(ComercialEnvironmentGuard environmentGuard) {
        this.environmentGuard = environmentGuard;
    }

    @Override
    public String getProviderCode() {
        return PROVIDER_CODE;
    }

    @Override
    public ConsultaCreditoResult consultar(ConsultaCreditoCommand command) {
        environmentGuard.assertSandboxAllowed("Bureau de Credito");
        String digits = command.documentoCpfCnpj() == null ? "" : command.documentoCpfCnpj().replaceAll("\\D", "");
        String legalBasis = (command.baseLegalLgpd() != null && !command.baseLegalLgpd().isBlank())
                ? command.baseLegalLgpd().trim()
                : "PROTECAO_AO_CREDITO_LGPD_ART_7_X";

        if (digits.endsWith("999")) {
            return new ConsultaCreditoResult(
                    PROVIDER_CODE,
                    AnaliseCreditoStatus.NEGADA,
                    290,
                    BigDecimal.ZERO,
                    true,
                    legalBasis,
                    "Restricao cadastral detectada em sandbox.");
        }

        return new ConsultaCreditoResult(
                PROVIDER_CODE,
                AnaliseCreditoStatus.APROVADA,
                780,
                new BigDecimal("5000.00"),
                false,
                legalBasis,
                "Sem restricoes cadastrais em sandbox.");
    }
}
