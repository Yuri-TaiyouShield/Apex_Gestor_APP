-- ============================================================================
-- V29: Forecast Versao DECIMAL(19,2) Precision (BUG-8), RefreshToken @Version
--      (BUG-3) e Indice de Retencao LGPD (SEC-F4-02)
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Ampliar 10 colunas totalizadoras de forecast_versao e forecast_versao_aud para DECIMAL(19,2)
ALTER TABLE forecast_versao ALTER COLUMN receita_bruta_projetada DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN deducoes_projetadas DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN receita_liquida_projetada DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN cmv_projetado DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN despesas_projetadas DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN resultado_operacional_projetado DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN lucro_liquido_projetado DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN geracao_caixa_acumulada DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN saldo_caixa_final_projetado DECIMAL(19,2);
ALTER TABLE forecast_versao ALTER COLUMN ncg_final_projetada DECIMAL(19,2);

ALTER TABLE forecast_versao_aud ALTER COLUMN receita_bruta_projetada DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN deducoes_projetadas DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN receita_liquida_projetada DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN cmv_projetado DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN despesas_projetadas DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN resultado_operacional_projetado DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN lucro_liquido_projetado DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN geracao_caixa_acumulada DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN saldo_caixa_final_projetado DECIMAL(19,2);
ALTER TABLE forecast_versao_aud ALTER COLUMN ncg_final_projetada DECIMAL(19,2);

-- 2. Optimistic locking (@Version) em refresh_token para complementar PESSIMISTIC_WRITE
ALTER TABLE refresh_token ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- 3. Indice de suporte ao job de retencao LGPD em Consentimento_Privacidade
CREATE INDEX IF NOT EXISTS idx_consentimento_privacidade_revogacao
  ON Consentimento_Privacidade (status, revogado_em);
