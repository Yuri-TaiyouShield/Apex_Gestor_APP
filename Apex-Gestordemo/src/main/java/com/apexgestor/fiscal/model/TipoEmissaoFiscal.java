package com.apexgestor.fiscal.model;

public enum TipoEmissaoFiscal {
    NORMAL(1, "Normal"),
    FS_DA(2, "Contingencia FS-DA"),
    EPEC(4, "Contingencia EPEC"),
    SVC_AN(6, "Contingencia SVC-AN"),
    SVC_RS(7, "Contingencia SVC-RS"),
    OFFLINE_NFCE(9, "Contingencia Off-line NFC-e");

    private final int codigo;
    private final String descricao;

    TipoEmissaoFiscal(int codigo, String descricao) {
        this.codigo = codigo;
        this.descricao = descricao;
    }

    public int getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    public static TipoEmissaoFiscal fromCodigo(int codigo) {
        for (TipoEmissaoFiscal tipo : values()) {
            if (tipo.codigo == codigo) {
                return tipo;
            }
        }
        throw new IllegalArgumentException("Tipo de emissao SEFAZ invalido: " + codigo);
    }

    public static TipoEmissaoFiscal fromStringOrCodigo(String value) {
        if (value == null || value.isBlank()) {
            return NORMAL;
        }
        String trimmed = value.trim().toUpperCase();
        for (TipoEmissaoFiscal tipo : values()) {
            if (tipo.name().equals(trimmed) || String.valueOf(tipo.codigo).equals(trimmed)) {
                return tipo;
            }
        }
        throw new IllegalArgumentException("Tipo de emissao/contingencia invalido: " + value);
    }
}
