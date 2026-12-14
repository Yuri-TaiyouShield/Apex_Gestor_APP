-- ============================================================================
-- V36: Logistica - Indices Analiticos Compostos (Dashboard, KPIs, 20 Relatorios)
--      e Hardening de Indices em entrega_pedido
-- Dialeto: MySQL 8.4+ (InnoDB, utf8mb4_unicode_ci)
-- ============================================================================

DROP PROCEDURE IF EXISTS reconcile_v36_logistica_indices;
DELIMITER $$
CREATE PROCEDURE reconcile_v36_logistica_indices()
BEGIN
  -- 1. Indices analiticos em logistica_agendamento
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_agendamento' AND index_name = 'idx_log_agend_analytics_status_data') THEN
    CREATE INDEX idx_log_agend_analytics_status_data ON logistica_agendamento (empresa_id, filial_id, status, data_agendada, criado_em);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_agendamento' AND index_name = 'idx_log_agend_analytics_regiao') THEN
    CREATE INDEX idx_log_agend_analytics_regiao ON logistica_agendamento (empresa_id, filial_id, regiao_id, data_agendada);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_agendamento' AND index_name = 'idx_log_agend_analytics_modalidade') THEN
    CREATE INDEX idx_log_agend_analytics_modalidade ON logistica_agendamento (empresa_id, filial_id, modalidade, status, data_agendada);
  END IF;

  -- 2. Indices analiticos em logistica_separacao_lote
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND index_name = 'idx_log_sep_lote_analytics_op') THEN
    CREATE INDEX idx_log_sep_lote_analytics_op ON logistica_separacao_lote (empresa_id, filial_id, separador_usuario_id, status, concluido_em);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND index_name = 'idx_log_sep_lote_analytics_concl') THEN
    CREATE INDEX idx_log_sep_lote_analytics_concl ON logistica_separacao_lote (empresa_id, filial_id, concluido_em, iniciado_em);
  END IF;

  -- 3. Indices analiticos em logistica_ordem_entrega
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_ordem_entrega' AND index_name = 'idx_log_ordem_analytics_data_status') THEN
    CREATE INDEX idx_log_ordem_analytics_data_status ON logistica_ordem_entrega (empresa_id, filial_id, data_programada, status);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_ordem_entrega' AND index_name = 'idx_log_ordem_analytics_regiao') THEN
    CREATE INDEX idx_log_ordem_analytics_regiao ON logistica_ordem_entrega (empresa_id, filial_id, regiao_id, data_programada, status);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_ordem_entrega' AND index_name = 'idx_log_ordem_analytics_emitida') THEN
    CREATE INDEX idx_log_ordem_analytics_emitida ON logistica_ordem_entrega (empresa_id, filial_id, emitida_em, status);
  END IF;

  -- 4. Indices analiticos em logistica_carga
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_carga' AND index_name = 'idx_log_carga_analytics_data_status') THEN
    CREATE INDEX idx_log_carga_analytics_data_status ON logistica_carga (empresa_id, filial_id, data_programada, status);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_carga' AND index_name = 'idx_log_carga_analytics_regiao') THEN
    CREATE INDEX idx_log_carga_analytics_regiao ON logistica_carga (empresa_id, filial_id, regiao_id, data_programada);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_carga' AND index_name = 'idx_log_carga_analytics_saida') THEN
    CREATE INDEX idx_log_carga_analytics_saida ON logistica_carga (empresa_id, filial_id, saida_em, encerrada_em);
  END IF;

  -- 5. Indices analiticos em logistica_comprovante_entrega
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_comprovante_entrega' AND index_name = 'idx_log_pod_analytics_entregue') THEN
    CREATE INDEX idx_log_pod_analytics_entregue ON logistica_comprovante_entrega (empresa_id, filial_id, entregue_em, tipo_entrega);
  END IF;

  -- 6. Indices analiticos em logistica_ocorrencia
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_ocorrencia' AND index_name = 'idx_log_ocorr_analytics_tipo_data') THEN
    CREATE INDEX idx_log_ocorr_analytics_tipo_data ON logistica_ocorrencia (empresa_id, filial_id, tipo_codigo, ocorrido_em);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_ocorrencia' AND index_name = 'idx_log_ocorr_analytics_motivo') THEN
    CREATE INDEX idx_log_ocorr_analytics_motivo ON logistica_ocorrencia (empresa_id, filial_id, motivo_id, ocorrido_em);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_ocorrencia' AND index_name = 'idx_log_ocorr_analytics_encam') THEN
    CREATE INDEX idx_log_ocorr_analytics_encam ON logistica_ocorrencia (empresa_id, filial_id, encaminhamento, status);
  END IF;

  -- 7. Indices analiticos em logistica_retorno_mercadoria
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_retorno_mercadoria' AND index_name = 'idx_log_retorno_analytics_status_data') THEN
    CREATE INDEX idx_log_retorno_analytics_status_data ON logistica_retorno_mercadoria (empresa_id, filial_id, status, criado_em);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_retorno_mercadoria' AND index_name = 'idx_log_retorno_analytics_conferido') THEN
    CREATE INDEX idx_log_retorno_analytics_conferido ON logistica_retorno_mercadoria (empresa_id, filial_id, conferido_em, status);
  END IF;

  -- 8. Hardening de indices em entrega_pedido (legado V27)
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'entrega_pedido' AND index_name = 'idx_entrega_pedido_tenant_criado') THEN
    CREATE INDEX idx_entrega_pedido_tenant_criado ON entrega_pedido (empresa_id, filial_id, criado_em, status);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'entrega_pedido' AND index_name = 'idx_entrega_pedido_tenant_cliente') THEN
    CREATE INDEX idx_entrega_pedido_tenant_cliente ON entrega_pedido (empresa_id, filial_id, cliente_id, status);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'entrega_pedido' AND index_name = 'idx_entrega_pedido_tenant_entregue') THEN
    CREATE INDEX idx_entrega_pedido_tenant_entregue ON entrega_pedido (empresa_id, filial_id, entregue_em, status);
  END IF;
END$$
DELIMITER ;

CALL reconcile_v36_logistica_indices();
DROP PROCEDURE IF EXISTS reconcile_v36_logistica_indices;
