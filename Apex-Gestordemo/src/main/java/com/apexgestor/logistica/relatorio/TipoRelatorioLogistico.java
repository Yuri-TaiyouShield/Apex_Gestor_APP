package com.apexgestor.logistica.relatorio;

public enum TipoRelatorioLogistico {
    ENTREGAS_PERIODO("Entregas por Periodo", "Visao consolidada de todas as ordens de entrega no periodo"),
    ENTREGAS_ATRASADAS("Entregas Atrasadas", "Ordens de entrega com prazo vencido ou entregues fora do prazo"),
    ENTREGAS_PARCIAIS("Entregas Parciais", "Ordens com entrega parcial e saldos pendentes"),
    ENTREGAS_CANCELADAS("Entregas Canceladas", "Ordens de entrega canceladas e motivos registrados"),
    ENTREGAS_POR_MOTORISTA("Entregas por Motorista", "Desempenho, volume de entregas e pontualidade por motorista"),
    ENTREGAS_POR_VEICULO("Entregas por Veiculo", "Utilizacao, viagens e ocupacao media por veiculo"),
    ENTREGAS_POR_REGIAO("Entregas por Regiao", "Volume de ordens, concluidas e atrasos por regiao de entrega"),
    ENTREGAS_POR_CLIENTE("Entregas por Cliente", "Historico de entregas, peso e frete agrupado por cliente"),
    PEDIDOS_SEM_AGENDAMENTO("Pedidos sem Agendamento", "Vendas de entrega em domicilio ainda sem agendamento logistico"),
    AGENDAMENTOS_CAPACIDADE("Agendamentos e Capacidade", "Agendamentos logisticos por data, modalidade e status"),
    SEPARACAO_PRODUTIVIDADE("Produtividade de Separacao", "Linhas/h, UPH e acuracidade por separador"),
    DIVERGENCIAS_SEPARACAO("Divergencias de Separacao", "Divergencias registradas na separacao/conferencia e resolucao"),
    CARGAS_ROMANEIOS("Cargas e Romaneios", "Romaneios emitidos, ocupacao peso/cubagem e sobrecargas"),
    OCORRENCIAS_POR_MOTIVO("Ocorrencias por Motivo", "Ocorrencias logisticas agrupadas por tipo, motivo e encaminhamento"),
    RETORNOS_DEVOLUCOES("Retornos e Devolucoes", "Retornos de mercadoria, triagem fisica e pendencia financeira"),
    AVARIAS_PERDAS_TRANSPORTE("Avarias e Perdas no Transporte", "Itens retornados com avaria ou perda e impacto de custo"),
    COMPROVANTES_POD("Comprovantes de Entrega (POD)", "Comprovantes digitais registrados, tipo de entrega e satisfacao"),
    CUSTO_FRETE_LOGISTICO("Custo Logistico e Frete", "Analise de valor de frete e custo medio por entrega e carga"),
    SLA_OTIF_PERIODO("SLA, OTIF e Lead Time", "Consolidado de OTIF, On-Time, In-Full, Fill Rates e Lead Time"),
    CUSTODIA_ESTOQUE_LOGISTICO("Custodia Logistica de Estoque", "Movimentos de custodia: reserva, expedicao, transito e retorno");

    private final String titulo;
    private final String descricao;

    TipoRelatorioLogistico(String titulo, String descricao) {
        this.titulo = titulo;
        this.descricao = descricao;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getDescricao() {
        return descricao;
    }
}
