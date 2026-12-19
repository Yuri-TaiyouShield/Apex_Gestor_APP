-- ============================================================================
-- V28: PDV Offline-First Sync Outbox, Idempotencia e Auditoria de Conflitos
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

CREATE TABLE IF NOT EXISTS pdv_sync_operacao (
  id_pdv_sync_operacao BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  terminal_codigo VARCHAR(60) NOT NULL,
  operador_login VARCHAR(80) NOT NULL,
  idempotency_key VARCHAR(128) NOT NULL,
  payload_hash VARCHAR(64) NOT NULL,
  operation_type VARCHAR(40) NOT NULL,
  fiscal_mode VARCHAR(40) NOT NULL DEFAULT 'OFFLINE_CAPABLE',
  offline_created_at DATETIME NOT NULL,
  status VARCHAR(32) NOT NULL,
  venda_id BIGINT,
  numero_venda VARCHAR(40),
  receipt_code VARCHAR(64),
  conflict_code VARCHAR(64),
  conflict_reason VARCHAR(500),
  resolution_action VARCHAR(40),
  resolved_by VARCHAR(80),
  resolved_at DATETIME,
  payload_json TEXT NOT NULL,
  response_json TEXT,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_pdv_sync_empresa_idem UNIQUE (empresa_id, idempotency_key),
  INDEX idx_pdv_sync_tenant_status (empresa_id, filial_id, status, criado_em),
  INDEX idx_pdv_sync_terminal (empresa_id, filial_id, terminal_codigo, criado_em)
);

CREATE TABLE IF NOT EXISTS pdv_sync_audit (
  id_pdv_sync_audit BIGINT PRIMARY KEY AUTO_INCREMENT,
  operacao_id BIGINT NOT NULL,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  idempotency_key VARCHAR(128) NOT NULL,
  evento VARCHAR(40) NOT NULL,
  actor_login VARCHAR(80) NOT NULL,
  detalhe VARCHAR(500),
  criado_em DATETIME NOT NULL,
  INDEX idx_pdv_sync_audit_op (operacao_id, criado_em),
  INDEX idx_pdv_sync_audit_tenant (empresa_id, filial_id, criado_em)
);
