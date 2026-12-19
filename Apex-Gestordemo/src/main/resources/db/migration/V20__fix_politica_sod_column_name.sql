-- ============================================================================
-- V20: Renomeia coluna exigir_aprovador_distinto -> exigir_aprovador_diferente
-- Motivo: bug no parser QueryInfo do mysql-connector-j 9.5.0 que interpreta
-- sufixo 'into' em 'distinto' como clausula SELECT ... INTO.
-- ============================================================================
ALTER TABLE politica_segregacao_aprovacao
    RENAME COLUMN exigir_aprovador_distinto TO exigir_aprovador_diferente;

ALTER TABLE politica_segregacao_aprovacao_aud
    RENAME COLUMN exigir_aprovador_distinto TO exigir_aprovador_diferente;
