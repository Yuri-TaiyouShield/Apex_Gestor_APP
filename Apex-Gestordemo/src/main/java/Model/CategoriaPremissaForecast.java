package Model;

/**
 * Categorias de premissas e direcionadores financeiros aplicaveis ao forecast.
 */
public enum CategoriaPremissaForecast {
    CRESCIMENTO_RECEITA,
    VARIACAO_CUSTO_CMV,
    VARIACAO_DESPESA_OPERACIONAL,
    VARIACAO_DESPESA_PESSOAL,
    INFLACAO_REAJUSTE,
    SAZONALIDADE_MENSAL,
    VARIACAO_PRECO,
    AJUSTE_OPERACIONAL_MANUAL,
    CAPITAL_GIRO_PRAZOS,
    REGRA_METODO_LINHA
}
