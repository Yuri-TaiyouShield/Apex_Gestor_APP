package com.apexgestor.pagamentos.boleto;

import static com.apexgestor.pagamentos.boleto.FebrabanCodigoBarrasCalculator.padLeftDigits;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Implementacoes FEBRABAN e bancarias do campo livre (25 digitos) + registro central.
 */
@Component
public class BoletoBancoAdapters {

    private final Map<String, BoletoBancoAdapter> byCode;
    private final BoletoBancoAdapter fallback;

    public BoletoBancoAdapters(FebrabanCodigoBarrasCalculator calculator) {
        List<BoletoBancoAdapter> adapters = List.of(
                new BancoDoBrasil001Adapter(),
                new Santander033Adapter(),
                new Bradesco237Adapter(),
                new Itau341Adapter(calculator),
                new Sicoob756Adapter());
        this.byCode = adapters.stream()
                .collect(Collectors.toMap(BoletoBancoAdapter::getCodigoBanco, Function.identity()));
        this.fallback = new FebrabanPadraoBancoAdapter();
    }

    public BoletoBancoAdapter resolve(String codigoBanco) {
        String code = padLeftDigits(codigoBanco, 3);
        return byCode.getOrDefault(code, fallback);
    }

    public static final class FebrabanPadraoBancoAdapter implements BoletoBancoAdapter {
        @Override
        public String getCodigoBanco() {
            return "000";
        }

        @Override
        public String getNomeBanco() {
            return "FEBRABAN PADRAO";
        }

        @Override
        public String montarCampoLivre(
                String agencia, String contaCorrente, String carteira, String convenio, String nossoNumero) {
            return padLeftDigits(agencia, 4)
                    + padLeftDigits(carteira, 2)
                    + padLeftDigits(nossoNumero, 11)
                    + padLeftDigits(contaCorrente, 8);
        }
    }

    public static final class BancoDoBrasil001Adapter implements BoletoBancoAdapter {
        @Override
        public String getCodigoBanco() {
            return "001";
        }

        @Override
        public String getNomeBanco() {
            return "BANCO DO BRASIL";
        }

        @Override
        public String montarCampoLivre(
                String agencia, String contaCorrente, String carteira, String convenio, String nossoNumero) {
            String conv = padLeftDigits(convenio != null && !convenio.isBlank() ? convenio : contaCorrente, 7);
            String nn = padLeftDigits(nossoNumero, 10);
            String cart = padLeftDigits(carteira, 2);
            return "000000" + conv + nn + cart;
        }
    }

    public static final class Santander033Adapter implements BoletoBancoAdapter {
        @Override
        public String getCodigoBanco() {
            return "033";
        }

        @Override
        public String getNomeBanco() {
            return "SANTANDER";
        }

        @Override
        public String montarCampoLivre(
                String agencia, String contaCorrente, String carteira, String convenio, String nossoNumero) {
            String conv = padLeftDigits(convenio != null && !convenio.isBlank() ? convenio : contaCorrente, 7);
            String nn = padLeftDigits(nossoNumero, 13);
            String cart = padLeftDigits(carteira, 3);
            return "9" + conv + nn + "0" + cart;
        }
    }

    public static final class Bradesco237Adapter implements BoletoBancoAdapter {
        @Override
        public String getCodigoBanco() {
            return "237";
        }

        @Override
        public String getNomeBanco() {
            return "BRADESCO";
        }

        @Override
        public String montarCampoLivre(
                String agencia, String contaCorrente, String carteira, String convenio, String nossoNumero) {
            return padLeftDigits(agencia, 4)
                    + padLeftDigits(carteira, 2)
                    + padLeftDigits(nossoNumero, 11)
                    + padLeftDigits(contaCorrente, 7)
                    + "0";
        }
    }

    public static final class Itau341Adapter implements BoletoBancoAdapter {
        private final FebrabanCodigoBarrasCalculator calculator;

        public Itau341Adapter(FebrabanCodigoBarrasCalculator calculator) {
            this.calculator = calculator;
        }

        @Override
        public String getCodigoBanco() {
            return "341";
        }

        @Override
        public String getNomeBanco() {
            return "ITAU UNIBANCO";
        }

        @Override
        public String montarCampoLivre(
                String agencia, String contaCorrente, String carteira, String convenio, String nossoNumero) {
            String ag = padLeftDigits(agencia, 4);
            String cc = padLeftDigits(contaCorrente, 5);
            String cart = padLeftDigits(carteira, 3);
            String nn = padLeftDigits(nossoNumero, 8);
            int dacNn = calculator.calcularDvMod10(ag + cc + cart + nn);
            int dacAgCc = calculator.calcularDvMod10(ag + cc);
            return cart + nn + dacNn + ag + cc + dacAgCc + "000";
        }
    }

    public static final class Sicoob756Adapter implements BoletoBancoAdapter {
        @Override
        public String getCodigoBanco() {
            return "756";
        }

        @Override
        public String getNomeBanco() {
            return "SICOOB";
        }

        @Override
        public String montarCampoLivre(
                String agencia, String contaCorrente, String carteira, String convenio, String nossoNumero) {
            String modal = padLeftDigits(carteira, 1);
            String coop = padLeftDigits(agencia, 4);
            String cliente = padLeftDigits(convenio != null && !convenio.isBlank() ? convenio : contaCorrente, 10);
            String nn = padLeftDigits(nossoNumero, 8);
            return modal + coop + "01" + cliente + nn;
        }
    }
}
