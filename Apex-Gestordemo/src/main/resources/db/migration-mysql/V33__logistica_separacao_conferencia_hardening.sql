-- ============================================================================
-- V33: Logistica - Separacao, Conferencia, SoD, Rateio e Retirada na Expedicao
-- Dialeto: MySQL 8.4 (InnoDB / utf8mb4_unicode_ci)
-- ============================================================================

DROP PROCEDURE IF EXISTS reconcile_v33_logistica_separacao;
DELIMITER $$
CREATE PROCEDURE reconcile_v33_logistica_separacao()
BEGIN
  -- 1. Parametro SoD
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_parametro_filial' AND LOWER(column_name) = 'exigir_sod_separacao_conferencia') THEN
    ALTER TABLE logistica_parametro_filial ADD COLUMN exigir_sod_separacao_conferencia TINYINT(1) NOT NULL DEFAULT 1;
  END IF;

  -- 2. Lote de Separacao
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'modalidade_canal') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN modalidade_canal VARCHAR(30) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'idempotency_key') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN idempotency_key VARCHAR(128) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'retirada_entregue_em') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN retirada_entregue_em DATETIME NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'retirada_recebedor_nome') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN retirada_recebedor_nome VARCHAR(120) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'retirada_recebedor_doc') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN retirada_recebedor_doc VARCHAR(40) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'retirada_observacoes') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN retirada_observacoes VARCHAR(255) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'retirada_idempotency_key') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN retirada_idempotency_key VARCHAR(128) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'cancelado_em') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN cancelado_em DATETIME NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND LOWER(column_name) = 'motivo_cancelamento') THEN
    ALTER TABLE logistica_separacao_lote ADD COLUMN motivo_cancelamento VARCHAR(255) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND constraint_name = 'uk_log_sep_lote_idemp') THEN
    ALTER TABLE logistica_separacao_lote ADD CONSTRAINT uk_log_sep_lote_idemp UNIQUE (empresa_id, filial_id, idempotency_key);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_lote' AND index_name = 'idx_log_sep_lote_canal') THEN
    CREATE INDEX idx_log_sep_lote_canal ON logistica_separacao_lote (empresa_id, filial_id, modalidade_canal, status);
  END IF;

  -- 3. Item de Separacao
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'unidade_medida') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN unidade_medida VARCHAR(12) NOT NULL DEFAULT 'UN';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'quantidade_faltante') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN quantidade_faltante DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'codigo_barras_lido') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN codigo_barras_lido VARCHAR(64) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'ordem_picking') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN ordem_picking INT NOT NULL DEFAULT 100;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'fragil') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN fragil TINYINT(1) NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'cuidados_especiais') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN cuidados_especiais VARCHAR(255) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'motivo_divergencia') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN motivo_divergencia VARCHAR(255) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'encaminhamento') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN encaminhamento VARCHAR(40) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'separado_por') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN separado_por VARCHAR(80) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'separado_em') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN separado_em DATETIME NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_item' AND LOWER(column_name) = 'observacoes') THEN
    ALTER TABLE logistica_separacao_item ADD COLUMN observacoes VARCHAR(255) NULL;
  END IF;

  -- 4. Rateio
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_rateio' AND LOWER(column_name) = 'agendamento_item_id') THEN
    ALTER TABLE logistica_separacao_rateio ADD COLUMN agendamento_item_id BIGINT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_rateio' AND LOWER(column_name) = 'quantidade_separada_rateada') THEN
    ALTER TABLE logistica_separacao_rateio ADD COLUMN quantidade_separada_rateada DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_rateio' AND LOWER(column_name) = 'quantidade_faltante_rateada') THEN
    ALTER TABLE logistica_separacao_rateio ADD COLUMN quantidade_faltante_rateada DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_rateio' AND LOWER(column_name) = 'quantidade_conferida_rateada') THEN
    ALTER TABLE logistica_separacao_rateio ADD COLUMN quantidade_conferida_rateada DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_separacao_rateio' AND index_name = 'idx_log_sep_rateio_ag_item') THEN
    CREATE INDEX idx_log_sep_rateio_ag_item ON logistica_separacao_rateio (empresa_id, filial_id, agendamento_item_id);
  END IF;

  -- 5. Conferencia e Divergencia
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_conferencia' AND LOWER(column_name) = 'volumes_esperados') THEN
    ALTER TABLE logistica_conferencia ADD COLUMN volumes_esperados INT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_conferencia' AND LOWER(column_name) = 'volumes_conferidos') THEN
    ALTER TABLE logistica_conferencia ADD COLUMN volumes_conferidos INT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_conferencia' AND LOWER(column_name) = 'idempotency_key') THEN
    ALTER TABLE logistica_conferencia ADD COLUMN idempotency_key VARCHAR(128) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_conferencia' AND index_name = 'idx_log_conf_lote') THEN
    CREATE INDEX idx_log_conf_lote ON logistica_conferencia (empresa_id, filial_id, lote_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_divergencia_separacao' AND LOWER(column_name) = 'encaminhamento') THEN
    ALTER TABLE logistica_divergencia_separacao ADD COLUMN encaminhamento VARCHAR(40) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_divergencia_separacao' AND LOWER(column_name) = 'justificativa_resolucao') THEN
    ALTER TABLE logistica_divergencia_separacao ADD COLUMN justificativa_resolucao VARCHAR(255) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'logistica_divergencia_separacao' AND LOWER(column_name) = 'codigo_barras_lido') THEN
    ALTER TABLE logistica_divergencia_separacao ADD COLUMN codigo_barras_lido VARCHAR(64) NULL;
  END IF;
END$$
DELIMITER ;

CALL reconcile_v33_logistica_separacao();
DROP PROCEDURE IF EXISTS reconcile_v33_logistica_separacao;
