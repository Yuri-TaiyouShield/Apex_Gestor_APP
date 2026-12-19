-- ============================================================================
-- V25: Estoque Fracionado (DECIMAL(15,4)) e Unidades de Medida / Conversoes
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Evoluir colunas de quantidade/estoque e custos para DECIMAL(15,4)
ALTER TABLE produtos ALTER COLUMN quantidade_estoque DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE produtos ALTER COLUMN estoque_minimo DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE produtos ALTER COLUMN custo DECIMAL(15,4) NOT NULL DEFAULT 0.0000;

ALTER TABLE produtos_aud ALTER COLUMN quantidade_estoque DECIMAL(15,4);
ALTER TABLE produtos_aud ALTER COLUMN estoque_minimo DECIMAL(15,4);
ALTER TABLE produtos_aud ALTER COLUMN custo DECIMAL(15,4);

ALTER TABLE produtos ADD COLUMN IF NOT EXISTS permite_venda_fracionada BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS casas_decimais_quantidade INT NOT NULL DEFAULT 0;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS unidade_compra VARCHAR(10);
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS unidade_venda VARCHAR(10);
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS fator_conversao_compra DECIMAL(18,6) NOT NULL DEFAULT 1.000000;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS quantidade_reservada DECIMAL(15,4) NOT NULL DEFAULT 0.0000;

ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS permite_venda_fracionada BOOLEAN;
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS casas_decimais_quantidade INT;
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS unidade_compra VARCHAR(10);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS unidade_venda VARCHAR(10);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS fator_conversao_compra DECIMAL(18,6);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS quantidade_reservada DECIMAL(15,4);

ALTER TABLE produto_venda ALTER COLUMN quantidade DECIMAL(15,4) NOT NULL;
ALTER TABLE produto_venda ALTER COLUMN custo_unitario DECIMAL(15,4) NOT NULL;
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS unidade_venda VARCHAR(10);
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS fator_conversao_venda DECIMAL(18,6) NOT NULL DEFAULT 1.000000;
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS quantidade_estoque_baixada DECIMAL(15,4);

ALTER TABLE produto_venda_aud ALTER COLUMN quantidade DECIMAL(15,4);
ALTER TABLE produto_venda_aud ALTER COLUMN custo_unitario DECIMAL(15,4);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS unidade_venda VARCHAR(10);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS fator_conversao_venda DECIMAL(18,6);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS quantidade_estoque_baixada DECIMAL(15,4);

ALTER TABLE estoque_movimentacao ALTER COLUMN quantidade DECIMAL(15,4) NOT NULL;
ALTER TABLE estoque_movimentacao ALTER COLUMN saldo_anterior DECIMAL(15,4) NOT NULL;
ALTER TABLE estoque_movimentacao ALTER COLUMN saldo_posterior DECIMAL(15,4) NOT NULL;
ALTER TABLE estoque_movimentacao ADD COLUMN IF NOT EXISTS unidade_movimentacao VARCHAR(10);
ALTER TABLE estoque_movimentacao ADD COLUMN IF NOT EXISTS fator_conversao DECIMAL(18,6) NOT NULL DEFAULT 1.000000;

ALTER TABLE item_nota_fiscal ALTER COLUMN quantidade DECIMAL(15,4) NOT NULL;
ALTER TABLE item_nota_fiscal ALTER COLUMN quantidade_estoque_efetivada DECIMAL(15,4);
ALTER TABLE item_nota_fiscal ALTER COLUMN valor_custo_unitario DECIMAL(15,4) NOT NULL;

ALTER TABLE venda_devolucao_item ALTER COLUMN quantidade DECIMAL(15,4) NOT NULL;

-- 2. Catalogo de Unidades de Medida (padrao global + override por tenant)
CREATE TABLE IF NOT EXISTS unidade_medida (
  id_unidade_medida BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT,
  filial_id BIGINT,
  codigo VARCHAR(10) NOT NULL,
  descricao VARCHAR(60) NOT NULL,
  codigo_sefaz VARCHAR(10),
  permite_fracionado BOOLEAN NOT NULL DEFAULT FALSE,
  casas_decimais INT NOT NULL DEFAULT 0,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_unidade_medida_tenant_codigo UNIQUE (empresa_id, filial_id, codigo),
  INDEX idx_unidade_medida_codigo (codigo, ativo)
);

-- Seed idempotente das unidades de medida padrao
INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'UN', 'Unidade', 'UN', FALSE, 0, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'UN');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'CX', 'Caixa', 'CX', FALSE, 0, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'CX');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'PCT', 'Pacote', 'PCT', FALSE, 0, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'PCT');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'FD', 'Fardo', 'FD', FALSE, 0, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'FD');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'PAR', 'Par', 'PAR', FALSE, 0, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'PAR');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'KG', 'Quilograma', 'KG', TRUE, 3, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'KG');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'G', 'Grama', 'G', TRUE, 2, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'G');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'TON', 'Tonelada', 'TON', TRUE, 4, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'TON');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'L', 'Litro', 'L', TRUE, 3, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'L');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'ML', 'Mililitro', 'ML', TRUE, 2, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'ML');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'M', 'Metro', 'M', TRUE, 3, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'M');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'M2', 'Metro Quadrado', 'M2', TRUE, 4, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'M2');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'M3', 'Metro Cubico', 'M3', TRUE, 4, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'M3');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'BARRA', 'Barra', 'BARRA', TRUE, 2, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'BARRA');

INSERT INTO unidade_medida (empresa_id, filial_id, codigo, descricao, codigo_sefaz, permite_fracionado, casas_decimais, ativo)
SELECT NULL, NULL, 'ROLO', 'Rolo', 'ROLO', TRUE, 2, TRUE
WHERE NOT EXISTS (SELECT 1 FROM unidade_medida WHERE empresa_id IS NULL AND filial_id IS NULL AND codigo = 'ROLO');

-- 3. Tabela de Conversao de Unidades por Produto e Contexto
CREATE TABLE IF NOT EXISTS produto_unidade_conversao (
  id_produto_unidade_conversao BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  produto_id BIGINT NOT NULL,
  unidade_origem VARCHAR(10) NOT NULL,
  unidade_destino VARCHAR(10) NOT NULL,
  contexto VARCHAR(20) NOT NULL,
  fator_conversao DECIMAL(18,6) NOT NULL,
  codigo_barras_embalagem VARCHAR(32),
  preco_venda_especifico DECIMAL(12,2),
  padrao_contexto BOOLEAN NOT NULL DEFAULT FALSE,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_prod_conv_produto FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT,
  CONSTRAINT uk_prod_conv_tenant_ctx UNIQUE (empresa_id, filial_id, produto_id, unidade_origem, contexto),
  INDEX idx_prod_conv_produto (empresa_id, filial_id, produto_id, contexto, ativo),
  INDEX idx_prod_conv_barras (empresa_id, filial_id, codigo_barras_embalagem)
);
