-- ============================================================================
-- V30: ARC-07 Estoque (Perda, Avaria, Transferencia entre Filiais e Estorno)
-- Dialeto: MySQL 8.4+ (idempotente por coluna, indice e constraint)
-- ============================================================================

DROP PROCEDURE IF EXISTS reconcile_v30_estoque_arc07;
DELIMITER $$
CREATE PROCEDURE reconcile_v30_estoque_arc07()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND LOWER(column_name) = 'filial_destino_id') THEN
    ALTER TABLE estoque_movimentacao ADD COLUMN filial_destino_id BIGINT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND LOWER(column_name) = 'produto_destino_id') THEN
    ALTER TABLE estoque_movimentacao ADD COLUMN produto_destino_id BIGINT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND LOWER(column_name) = 'movimentacao_relacionada_id') THEN
    ALTER TABLE estoque_movimentacao ADD COLUMN movimentacao_relacionada_id BIGINT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND LOWER(column_name) = 'estornada') THEN
    ALTER TABLE estoque_movimentacao ADD COLUMN estornada BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND LOWER(column_name) = 'estornada_em') THEN
    ALTER TABLE estoque_movimentacao ADD COLUMN estornada_em DATETIME NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND LOWER(column_name) = 'estornada_por_usuario_id') THEN
    ALTER TABLE estoque_movimentacao ADD COLUMN estornada_por_usuario_id BIGINT NULL;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND index_name = 'idx_estoque_mov_relacionada') THEN
    CREATE INDEX idx_estoque_mov_relacionada ON estoque_movimentacao (movimentacao_relacionada_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND index_name = 'idx_estoque_mov_filial_destino') THEN
    CREATE INDEX idx_estoque_mov_filial_destino ON estoque_movimentacao (filial_destino_id, empresa_id, criado_em);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND constraint_name = 'fk_estoque_mov_filial_destino') THEN
    ALTER TABLE estoque_movimentacao
      ADD CONSTRAINT fk_estoque_mov_filial_destino FOREIGN KEY (filial_destino_id) REFERENCES filial(id_filial) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND LOWER(table_name) = 'estoque_movimentacao' AND constraint_name = 'fk_estoque_mov_produto_destino') THEN
    ALTER TABLE estoque_movimentacao
      ADD CONSTRAINT fk_estoque_mov_produto_destino FOREIGN KEY (produto_destino_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
  END IF;
END$$
DELIMITER ;

CALL reconcile_v30_estoque_arc07();
DROP PROCEDURE IF EXISTS reconcile_v30_estoque_arc07;
