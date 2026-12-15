-- ============================================================================
-- V36: Logistica - Indices Analiticos Compostos (Dashboard, KPIs, 20 Relatorios)
--      e Hardening de Indices em entrega_pedido
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Indices analiticos em logistica_agendamento
CREATE INDEX IF NOT EXISTS idx_log_agend_analytics_status_data
  ON logistica_agendamento (empresa_id, filial_id, status, data_agendada, criado_em);
CREATE INDEX IF NOT EXISTS idx_log_agend_analytics_regiao
  ON logistica_agendamento (empresa_id, filial_id, regiao_id, data_agendada);
CREATE INDEX IF NOT EXISTS idx_log_agend_analytics_modalidade
  ON logistica_agendamento (empresa_id, filial_id, modalidade, status, data_agendada);

-- 2. Indices analiticos em logistica_separacao_lote
CREATE INDEX IF NOT EXISTS idx_log_sep_lote_analytics_op
  ON logistica_separacao_lote (empresa_id, filial_id, separador_usuario_id, status, concluido_em);
CREATE INDEX IF NOT EXISTS idx_log_sep_lote_analytics_concl
  ON logistica_separacao_lote (empresa_id, filial_id, concluido_em, iniciado_em);

-- 3. Indices analiticos em logistica_ordem_entrega
CREATE INDEX IF NOT EXISTS idx_log_ordem_analytics_data_status
  ON logistica_ordem_entrega (empresa_id, filial_id, data_programada, status);
CREATE INDEX IF NOT EXISTS idx_log_ordem_analytics_regiao
  ON logistica_ordem_entrega (empresa_id, filial_id, regiao_id, data_programada, status);
CREATE INDEX IF NOT EXISTS idx_log_ordem_analytics_emitida
  ON logistica_ordem_entrega (empresa_id, filial_id, emitida_em, status);

-- 4. Indices analiticos em logistica_carga
CREATE INDEX IF NOT EXISTS idx_log_carga_analytics_data_status
  ON logistica_carga (empresa_id, filial_id, data_programada, status);
CREATE INDEX IF NOT EXISTS idx_log_carga_analytics_regiao
  ON logistica_carga (empresa_id, filial_id, regiao_id, data_programada);
CREATE INDEX IF NOT EXISTS idx_log_carga_analytics_saida
  ON logistica_carga (empresa_id, filial_id, saida_em, encerrada_em);

-- 5. Indices analiticos em logistica_comprovante_entrega
CREATE INDEX IF NOT EXISTS idx_log_pod_analytics_entregue
  ON logistica_comprovante_entrega (empresa_id, filial_id, entregue_em, tipo_entrega);

-- 6. Indices analiticos em logistica_ocorrencia
CREATE INDEX IF NOT EXISTS idx_log_ocorr_analytics_tipo_data
  ON logistica_ocorrencia (empresa_id, filial_id, tipo_codigo, ocorrido_em);
CREATE INDEX IF NOT EXISTS idx_log_ocorr_analytics_motivo
  ON logistica_ocorrencia (empresa_id, filial_id, motivo_id, ocorrido_em);
CREATE INDEX IF NOT EXISTS idx_log_ocorr_analytics_encam
  ON logistica_ocorrencia (empresa_id, filial_id, encaminhamento, status);

-- 7. Indices analiticos em logistica_retorno_mercadoria
CREATE INDEX IF NOT EXISTS idx_log_retorno_analytics_status_data
  ON logistica_retorno_mercadoria (empresa_id, filial_id, status, criado_em);
CREATE INDEX IF NOT EXISTS idx_log_retorno_analytics_conferido
  ON logistica_retorno_mercadoria (empresa_id, filial_id, conferido_em, status);

-- 8. Hardening de indices em entrega_pedido (legado V27)
CREATE INDEX IF NOT EXISTS idx_entrega_pedido_tenant_criado
  ON entrega_pedido (empresa_id, filial_id, criado_em, status);
CREATE INDEX IF NOT EXISTS idx_entrega_pedido_tenant_cliente
  ON entrega_pedido (empresa_id, filial_id, cliente_id, status);
CREATE INDEX IF NOT EXISTS idx_entrega_pedido_tenant_entregue
  ON entrega_pedido (empresa_id, filial_id, entregue_em, status);
