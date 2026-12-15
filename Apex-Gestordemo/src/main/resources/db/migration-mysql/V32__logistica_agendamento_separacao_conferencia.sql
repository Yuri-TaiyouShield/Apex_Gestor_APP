-- ============================================================================
-- V32: Logistica - Agendamentos, Custodia Logistica, Separacao e Conferencia
-- Dialeto: MySQL 8.4+ (InnoDB, utf8mb4_unicode_ci)
-- ============================================================================

-- 1. Agendamentos de Entrega / Retirada (3 Modalidades + Splits)
CREATE TABLE IF NOT EXISTS logistica_agendamento (
  id_logistica_agendamento BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  venda_id BIGINT NOT NULL,
  cliente_id BIGINT NOT NULL,
  endereco_entrega_id BIGINT,
  regiao_id BIGINT,
  rota_id BIGINT,
  janela_id BIGINT,
  capacidade_dia_id BIGINT,
  codigo_agendamento VARCHAR(40) NOT NULL,
  modalidade VARCHAR(30) NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'AGENDADO',
  data_agendada DATE,
  codigo_retirada VARCHAR(16),
  destinatario_nome VARCHAR(120),
  destinatario_telefone VARCHAR(20),
  endereco_resumo VARCHAR(500),
  peso_total_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  volume_total_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000,
  motivo_reagendamento VARCHAR(255),
  motivo_cancelamento VARCHAR(255),
  idempotency_key VARCHAR(128),
  idempotency_payload_hash VARCHAR(64),
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  cancelado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_agendamento),
  UNIQUE KEY uk_log_agend_codigo (empresa_id, filial_id, codigo_agendamento),
  UNIQUE KEY uk_log_agend_idemp (empresa_id, filial_id, idempotency_key),
  INDEX idx_log_agend_tenant_data_status (empresa_id, filial_id, data_agendada, status),
  INDEX idx_log_agend_tenant_venda (empresa_id, filial_id, venda_id),
  INDEX idx_log_agend_cod_retirada (empresa_id, filial_id, codigo_retirada)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_agendamento_item (
  id_logistica_agendamento_item BIGINT NOT NULL AUTO_INCREMENT,
  agendamento_id BIGINT NOT NULL,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  venda_id BIGINT NOT NULL,
  produto_id BIGINT NOT NULL,
  descricao_produto VARCHAR(180) NOT NULL,
  unidade_medida VARCHAR(12) NOT NULL DEFAULT 'UN',
  modalidade VARCHAR(30) NOT NULL,
  quantidade_solicitada DECIMAL(15,4) NOT NULL,
  quantidade_atendida DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  peso_total_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  volume_total_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_agendamento_item),
  INDEX idx_log_agend_item_agend (agendamento_id),
  INDEX idx_log_agend_item_venda_prod (empresa_id, filial_id, venda_id, produto_id),
  CONSTRAINT fk_log_agend_item_agend FOREIGN KEY (agendamento_id) REFERENCES logistica_agendamento(id_logistica_agendamento) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Ledger de Custodia Logistica (SSOT anti-dupla-baixa)
CREATE TABLE IF NOT EXISTS logistica_custodia_movimento (
  id_logistica_custodia_movimento BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  venda_id BIGINT NOT NULL,
  agendamento_id BIGINT,
  produto_id BIGINT NOT NULL,
  modalidade VARCHAR(30) NOT NULL,
  tipo_movimento VARCHAR(40) NOT NULL,
  status_custodia VARCHAR(30) NOT NULL,
  quantidade DECIMAL(15,4) NOT NULL,
  codigo_retirada VARCHAR(16),
  observacao VARCHAR(255),
  idempotency_key VARCHAR(128) NOT NULL,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_custodia_movimento),
  UNIQUE KEY uk_log_custodia_emp_idemp (empresa_id, idempotency_key),
  INDEX idx_log_custodia_tenant_venda (empresa_id, filial_id, venda_id, status_custodia),
  INDEX idx_log_custodia_tenant_prod (empresa_id, filial_id, produto_id, criado_em)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Separacao (Lotes/Ondas, Itens e Rateio)
CREATE TABLE IF NOT EXISTS logistica_separacao_lote (
  id_logistica_separacao_lote BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  codigo_lote VARCHAR(40) NOT NULL,
  tipo_lote VARCHAR(30) NOT NULL DEFAULT 'PEDIDO',
  agendamento_id BIGINT,
  separador_usuario_id BIGINT,
  status VARCHAR(30) NOT NULL DEFAULT 'AGUARDANDO',
  prioridade INT NOT NULL DEFAULT 100,
  sla_limite_em DATETIME,
  iniciado_em DATETIME,
  concluido_em DATETIME,
  observacoes VARCHAR(500),
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_separacao_lote),
  UNIQUE KEY uk_log_sep_lote_cod (empresa_id, filial_id, codigo_lote),
  INDEX idx_log_sep_lote_tenant_status (empresa_id, filial_id, status, criado_em)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_separacao_item (
  id_logistica_separacao_item BIGINT NOT NULL AUTO_INCREMENT,
  lote_id BIGINT NOT NULL,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  agendamento_item_id BIGINT,
  produto_id BIGINT NOT NULL,
  deposito_endereco_id BIGINT,
  localizacao_codigo VARCHAR(60),
  lote_produto VARCHAR(60),
  validade_produto DATE,
  numero_serie VARCHAR(80),
  quantidade_solicitada DECIMAL(15,4) NOT NULL,
  quantidade_separada DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  quantidade_conferida DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  status VARCHAR(30) NOT NULL DEFAULT 'PENDENTE',
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_separacao_item),
  INDEX idx_log_sep_item_lote (lote_id),
  INDEX idx_log_sep_item_tenant_prod (empresa_id, filial_id, produto_id),
  CONSTRAINT fk_log_sep_item_lote FOREIGN KEY (lote_id) REFERENCES logistica_separacao_lote(id_logistica_separacao_lote) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_separacao_rateio (
  id_logistica_separacao_rateio BIGINT NOT NULL AUTO_INCREMENT,
  separacao_item_id BIGINT NOT NULL,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  agendamento_id BIGINT NOT NULL,
  venda_id BIGINT NOT NULL,
  quantidade_rateada DECIMAL(15,4) NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_separacao_rateio),
  INDEX idx_log_sep_rateio_item (separacao_item_id),
  INDEX idx_log_sep_rateio_tenant_venda (empresa_id, filial_id, venda_id),
  CONSTRAINT fk_log_sep_rateio_item FOREIGN KEY (separacao_item_id) REFERENCES logistica_separacao_item(id_logistica_separacao_item) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Conferencia e Divergencias de Separacao
CREATE TABLE IF NOT EXISTS logistica_conferencia (
  id_logistica_conferencia BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  lote_id BIGINT NOT NULL,
  conferente_usuario_id BIGINT,
  conferencia_cega BOOLEAN NOT NULL DEFAULT FALSE,
  status VARCHAR(30) NOT NULL DEFAULT 'EM_CONFERENCIA',
  observacoes VARCHAR(500),
  iniciado_em DATETIME NOT NULL,
  concluido_em DATETIME,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_conferencia),
  INDEX idx_log_conf_tenant_status (empresa_id, filial_id, status, criado_em),
  CONSTRAINT fk_log_conf_lote FOREIGN KEY (lote_id) REFERENCES logistica_separacao_lote(id_logistica_separacao_lote) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_divergencia_separacao (
  id_logistica_divergencia_separacao BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  lote_id BIGINT NOT NULL,
  separacao_item_id BIGINT NOT NULL,
  conferencia_id BIGINT,
  produto_id BIGINT NOT NULL,
  tipo_divergencia VARCHAR(40) NOT NULL,
  quantidade_esperada DECIMAL(15,4) NOT NULL,
  quantidade_encontrada DECIMAL(15,4) NOT NULL,
  quantidade_diferenca DECIMAL(15,4) NOT NULL,
  status_resolucao VARCHAR(30) NOT NULL DEFAULT 'PENDENTE',
  motivo VARCHAR(255) NOT NULL,
  resolvido_por VARCHAR(80),
  resolvido_em DATETIME,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_divergencia_separacao),
  INDEX idx_log_div_tenant_status (empresa_id, filial_id, status_resolucao, criado_em),
  CONSTRAINT fk_log_div_lote FOREIGN KEY (lote_id) REFERENCES logistica_separacao_lote(id_logistica_separacao_lote) ON DELETE RESTRICT,
  CONSTRAINT fk_log_div_item FOREIGN KEY (separacao_item_id) REFERENCES logistica_separacao_item(id_logistica_separacao_item) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Hardening V27 (idempotencia por acao em entrega_pedido)
DROP PROCEDURE IF EXISTS reconcile_v32_entrega_idemp;
DELIMITER $$
CREATE PROCEDURE reconcile_v32_entrega_idemp()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'entrega_pedido' AND LOWER(column_name) = 'despacho_idempotency_key') THEN
    ALTER TABLE entrega_pedido ADD COLUMN despacho_idempotency_key VARCHAR(128) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'entrega_pedido' AND LOWER(column_name) = 'confirmacao_idempotency_key') THEN
    ALTER TABLE entrega_pedido ADD COLUMN confirmacao_idempotency_key VARCHAR(128) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'entrega_pedido' AND LOWER(column_name) = 'cancelamento_idempotency_key') THEN
    ALTER TABLE entrega_pedido ADD COLUMN cancelamento_idempotency_key VARCHAR(128) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'entrega_ocorrencia' AND LOWER(column_name) = 'idempotency_key') THEN
    ALTER TABLE entrega_ocorrencia ADD COLUMN idempotency_key VARCHAR(128) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'entrega_ocorrencia' AND index_name = 'idx_entrega_ocorr_idemp') THEN
    CREATE INDEX idx_entrega_ocorr_idemp ON entrega_ocorrencia (entrega_id, empresa_id, filial_id, idempotency_key);
  END IF;
END$$
DELIMITER ;

CALL reconcile_v32_entrega_idemp();
DROP PROCEDURE IF EXISTS reconcile_v32_entrega_idemp;
