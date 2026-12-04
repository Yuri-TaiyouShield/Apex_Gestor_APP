package com.apexgestor.fiscal.model;

public enum TipoEventoFiscal {
    CANCELAMENTO("110111", "Cancelamento"),
    CARTA_CORRECAO("110110", "Carta de Correcao"),
    EPEC("110140", "EPEC");

    private final String codigo;
    private final String descricao;

    TipoEventoFiscal(String codigo, String descricao) {
        this.codigo = codigo;
        this.descricao = descricao;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    public static TipoEventoFiscal fromCodigo(String codigo) {
        for (TipoEventoFiscal t : values()) {
            if (t.codigo.equals(codigo) || t.name().equalsIgnoreCase(codigo)) {
                return t;
            }
        }
        throw new IllegalArgumentException("Tipo de evento fiscal invalido: " + codigo);
    }
}
