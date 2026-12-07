-- ============================================================================
-- V30: ARC-07 Estoque (Perda, Avaria, Transferencia entre Filiais e Estorno)
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

ALTER TABLE estoque_movimentacao ADD COLUMN IF NOT EXISTS filial_destino_id BIGINT NULL;
ALTER TABLE estoque_movimentacao ADD COLUMN IF NOT EXISTS produto_destino_id BIGINT NULL;
ALTER TABLE estoque_movimentacao ADD COLUMN IF NOT EXISTS movimentacao_relacionada_id BIGINT NULL;
ALTER TABLE estoque_movimentacao ADD COLUMN IF NOT EXISTS estornada BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE estoque_movimentacao ADD COLUMN IF NOT EXISTS estornada_em DATETIME NULL;
ALTER TABLE estoque_movimentacao ADD COLUMN IF NOT EXISTS estornada_por_usuario_id BIGINT NULL;

CREATE INDEX IF NOT EXISTS idx_estoque_mov_relacionada
  ON estoque_movimentacao (movimentacao_relacionada_id);

CREATE INDEX IF NOT EXISTS idx_estoque_mov_filial_destino
  ON estoque_movimentacao (filial_destino_id, empresa_id, criado_em);

ALTER TABLE estoque_movimentacao ADD CONSTRAINT IF NOT EXISTS fk_estoque_mov_filial_destino
  FOREIGN KEY (filial_destino_id) REFERENCES filial(id_filial) ON DELETE RESTRICT;

ALTER TABLE estoque_movimentacao ADD CONSTRAINT IF NOT EXISTS fk_estoque_mov_produto_destino
  FOREIGN KEY (produto_destino_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
