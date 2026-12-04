package com.apexgestor.fiscal.model;

public enum ModeloDocumentoFiscal {
    NFE("55"),
    NFCE("65");

    private final String codigo;

    ModeloDocumentoFiscal(String codigo) {
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }

    public static ModeloDocumentoFiscal fromCodigo(String codigo) {
        if ("65".equals(codigo) || "NFCE".equalsIgnoreCase(codigo)) {
            return NFCE;
        }
        if ("55".equals(codigo) || "NFE".equalsIgnoreCase(codigo)) {
            return NFE;
        }
        throw new IllegalArgumentException("Modelo fiscal invalido (use 55 para NF-e ou 65 para NFC-e): " + codigo);
    }
}
