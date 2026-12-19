-- ============================================================================
-- V20: Renomeia coluna exigir_aprovador_distinto -> exigir_aprovador_diferente
-- Compativel com MySQL 8.4+ (idempotente via information_schema)
-- Motivo: bug no parser QueryInfo do mysql-connector-j 9.5.0 que interpreta
-- sufixo 'into' em 'distinto' como clausula SELECT ... INTO.
-- ============================================================================
DROP PROCEDURE IF EXISTS upgrade_v20_politica_sod_column;
DELIMITER $$
CREATE PROCEDURE upgrade_v20_politica_sod_column()
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'politica_segregacao_aprovacao'
          AND COLUMN_NAME = 'exigir_aprovador_distinto'
    ) AND NOT EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'politica_segregacao_aprovacao'
          AND COLUMN_NAME = 'exigir_aprovador_diferente'
    ) THEN
        ALTER TABLE politica_segregacao_aprovacao
            RENAME COLUMN exigir_aprovador_distinto TO exigir_aprovador_diferente;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'politica_segregacao_aprovacao_aud'
          AND COLUMN_NAME = 'exigir_aprovador_distinto'
    ) AND NOT EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'politica_segregacao_aprovacao_aud'
          AND COLUMN_NAME = 'exigir_aprovador_diferente'
    ) THEN
        ALTER TABLE politica_segregacao_aprovacao_aud
            RENAME COLUMN exigir_aprovador_distinto TO exigir_aprovador_diferente;
    END IF;
END$$
DELIMITER ;
CALL upgrade_v20_politica_sod_column();
DROP PROCEDURE IF EXISTS upgrade_v20_politica_sod_column;
