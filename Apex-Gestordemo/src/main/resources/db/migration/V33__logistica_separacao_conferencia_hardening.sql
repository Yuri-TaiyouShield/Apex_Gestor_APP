-- ============================================================================
-- V33: Logistica - Separacao, Conferencia, SoD, Rateio e Retirada na Expedicao
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Parametro de SoD entre Separacao e Conferencia
ALTER TABLE logistica_parametro_filial ADD COLUMN IF NOT EXISTS exigir_sod_separacao_conferencia BOOLEAN NOT NULL DEFAULT TRUE;

-- 2. Extensoes de Lote de Separacao (canal, idempotencia, entrega balcao, cancelamento)
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS modalidade_canal VARCHAR(30) NULL;
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(128) NULL;
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS retirada_entregue_em DATETIME NULL;
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS retirada_recebedor_nome VARCHAR(120) NULL;
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS retirada_recebedor_doc VARCHAR(40) NULL;
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS retirada_observacoes VARCHAR(255) NULL;
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS retirada_idempotency_key VARCHAR(128) NULL;
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS cancelado_em DATETIME NULL;
ALTER TABLE logistica_separacao_lote ADD COLUMN IF NOT EXISTS motivo_cancelamento VARCHAR(255) NULL;
ALTER TABLE logistica_separacao_lote ADD CONSTRAINT IF NOT EXISTS uk_log_sep_lote_idemp UNIQUE (empresa_id, filial_id, idempotency_key);
CREATE INDEX IF NOT EXISTS idx_log_sep_lote_canal ON logistica_separacao_lote (empresa_id, filial_id, modalidade_canal, status);

-- 3. Extensoes de Item de Separacao (unidade, faltante, bipagem, ordem, fragilidade, encaminhamento)
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS unidade_medida VARCHAR(12) NOT NULL DEFAULT 'UN';
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS quantidade_faltante DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS codigo_barras_lido VARCHAR(64) NULL;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS ordem_picking INT NOT NULL DEFAULT 100;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS fragil BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS cuidados_especiais VARCHAR(255) NULL;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS motivo_divergencia VARCHAR(255) NULL;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS encaminhamento VARCHAR(40) NULL;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS separado_por VARCHAR(80) NULL;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS separado_em DATETIME NULL;
ALTER TABLE logistica_separacao_item ADD COLUMN IF NOT EXISTS observacoes VARCHAR(255) NULL;

-- 4. Extensoes de Rateio (vinculo direto ao agendamento_item + quantidades separada/faltante/conferida)
ALTER TABLE logistica_separacao_rateio ADD COLUMN IF NOT EXISTS agendamento_item_id BIGINT NULL;
ALTER TABLE logistica_separacao_rateio ADD COLUMN IF NOT EXISTS quantidade_separada_rateada DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE logistica_separacao_rateio ADD COLUMN IF NOT EXISTS quantidade_faltante_rateada DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE logistica_separacao_rateio ADD COLUMN IF NOT EXISTS quantidade_conferida_rateada DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
CREATE INDEX IF NOT EXISTS idx_log_sep_rateio_ag_item ON logistica_separacao_rateio (empresa_id, filial_id, agendamento_item_id);

-- 5. Extensoes de Conferencia e Divergencia
ALTER TABLE logistica_conferencia ADD COLUMN IF NOT EXISTS volumes_esperados INT NULL;
ALTER TABLE logistica_conferencia ADD COLUMN IF NOT EXISTS volumes_conferidos INT NULL;
ALTER TABLE logistica_conferencia ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(128) NULL;
CREATE INDEX IF NOT EXISTS idx_log_conf_lote ON logistica_conferencia (empresa_id, filial_id, lote_id);

ALTER TABLE logistica_divergencia_separacao ADD COLUMN IF NOT EXISTS encaminhamento VARCHAR(40) NULL;
ALTER TABLE logistica_divergencia_separacao ADD COLUMN IF NOT EXISTS justificativa_resolucao VARCHAR(255) NULL;
ALTER TABLE logistica_divergencia_separacao ADD COLUMN IF NOT EXISTS codigo_barras_lido VARCHAR(64) NULL;
