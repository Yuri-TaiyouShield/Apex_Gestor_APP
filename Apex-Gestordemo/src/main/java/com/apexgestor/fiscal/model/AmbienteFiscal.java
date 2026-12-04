package com.apexgestor.fiscal.model;

public enum AmbienteFiscal {
    PRODUCAO(1),
    HOMOLOGACAO(2);

    private final int codigoSefaz;

    AmbienteFiscal(int codigoSefaz) {
        this.codigoSefaz = codigoSefaz;
    }

    public int getCodigoSefaz() {
        return codigoSefaz;
    }

    public static AmbienteFiscal fromCodigo(int codigo) {
        return codigo == 1 ? PRODUCAO : HOMOLOGACAO;
    }

    public static AmbienteFiscal fromString(String value) {
        if (value == null || value.isBlank()) {
            return HOMOLOGACAO;
        }
        String norm = value.trim().toUpperCase();
        if ("1".equals(norm) || "PRODUCAO".equals(norm)) {
            return PRODUCAO;
        }
        return HOMOLOGACAO;
    }
}
