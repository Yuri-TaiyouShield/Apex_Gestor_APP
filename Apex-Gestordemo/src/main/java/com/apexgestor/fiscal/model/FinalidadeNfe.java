package com.apexgestor.fiscal.model;

public enum FinalidadeNfe {
    NORMAL(1),
    COMPLEMENTAR(2),
    AJUSTE(3),
    DEVOLUCAO(4),
    NOTA_CREDITO(5),
    NOTA_DEBITO(6);

    private final int codigo;

    FinalidadeNfe(int codigo) {
        this.codigo = codigo;
    }

    public int getCodigo() {
        return codigo;
    }

    public static FinalidadeNfe fromCodigo(int codigo) {
        for (FinalidadeNfe f : values()) {
            if (f.codigo == codigo) {
                return f;
            }
        }
        throw new IllegalArgumentException("Finalidade NF-e invalida: " + codigo);
    }
}
