package com.apexgestor.pagamentos.boleto;

/**
 * Adapter plugavel por banco (FEBRABAN padrao + especificacoes 001 BB, 033 Santander, 237 Bradesco, 341 Itau, 756 Sicoob).
 */
public interface BoletoBancoAdapter {

    String getCodigoBanco();

    String getNomeBanco();

    /**
     * Monta o campo livre de exatamente 25 digitos para compor o codigo de barras FEBRABAN.
     */
    String montarCampoLivre(
            String agencia,
            String contaCorrente,
            String carteira,
            String convenio,
            String nossoNumero);
}
