-- ============================================================================
-- V29: Forecast Versao DECIMAL(19,2) Precision (BUG-8), RefreshToken @Version
--      (BUG-3) e Indice de Retencao LGPD (SEC-F4-02)
-- Dialeto: MySQL 8.4+ (idempotente por coluna)
-- ============================================================================

DROP PROCEDURE IF EXISTS reconcile_v29_forecast_and_lgpd;
DELIMITER $$
CREATE PROCEDURE reconcile_v29_forecast_and_lgpd()
BEGIN
  -- 1. forecast_versao (10 totalizadores DECIMAL(15,2) -> DECIMAL(19,2))
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'receita_bruta_projetada' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN receita_bruta_projetada DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'deducoes_projetadas' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN deducoes_projetadas DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'receita_liquida_projetada' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN receita_liquida_projetada DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'cmv_projetado' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN cmv_projetado DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'despesas_projetadas' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN despesas_projetadas DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'resultado_operacional_projetado' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN resultado_operacional_projetado DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'lucro_liquido_projetado' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN lucro_liquido_projetado DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'geracao_caixa_acumulada' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN geracao_caixa_acumulada DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'saldo_caixa_final_projetado' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN saldo_caixa_final_projetado DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao' AND LOWER(column_name) = 'ncg_final_projetada' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao MODIFY COLUMN ncg_final_projetada DECIMAL(19,2);
  END IF;

  -- 2. forecast_versao_aud (10 totalizadores DECIMAL(15,2) -> DECIMAL(19,2))
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'receita_bruta_projetada' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN receita_bruta_projetada DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'deducoes_projetadas' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN deducoes_projetadas DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'receita_liquida_projetada' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN receita_liquida_projetada DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'cmv_projetado' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN cmv_projetado DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'despesas_projetadas' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN despesas_projetadas DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'resultado_operacional_projetado' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN resultado_operacional_projetado DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'lucro_liquido_projetado' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN lucro_liquido_projetado DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'geracao_caixa_acumulada' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN geracao_caixa_acumulada DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'saldo_caixa_final_projetado' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN saldo_caixa_final_projetado DECIMAL(19,2);
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'forecast_versao_aud' AND LOWER(column_name) = 'ncg_final_projetada' AND IFNULL(NUMERIC_PRECISION, 0) < 19) THEN
    ALTER TABLE forecast_versao_aud MODIFY COLUMN ncg_final_projetada DECIMAL(19,2);
  END IF;

  -- 3. Optimistic locking (@Version) em refresh_token
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'refresh_token' AND LOWER(column_name) = 'version') THEN
    ALTER TABLE refresh_token ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
  END IF;

  -- 4. Indice de suporte ao job de retencao LGPD em consentimento_privacidade
  IF EXISTS (SELECT 1 FROM information_schema.TABLES WHERE table_schema = DATABASE() AND LOWER(table_name) = 'consentimento_privacidade')
     AND NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'consentimento_privacidade' AND index_name = 'idx_consentimento_privacidade_revogacao') THEN
    CREATE INDEX idx_consentimento_privacidade_revogacao ON consentimento_privacidade (status, revogado_em);
  END IF;
END$$
DELIMITER ;

CALL reconcile_v29_forecast_and_lgpd();
DROP PROCEDURE IF EXISTS reconcile_v29_forecast_and_lgpd;
