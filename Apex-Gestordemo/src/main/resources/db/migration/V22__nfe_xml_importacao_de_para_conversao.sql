-- ============================================================================
-- V22: Importacao Inteligente de NF-e XML, De-Para Produto-Fornecedor,
--      Conversao de Unidades e Rastreabilidade de Entrada (PROMPT 02)
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Ampliar descricao de produtos para suportar xProd NF-e (ate 160 chars)
ALTER TABLE produtos ALTER COLUMN descricao VARCHAR(160) NOT NULL;
ALTER TABLE produtos_aud ALTER COLUMN descricao VARCHAR(160);

-- 2. Relacionamento De-Para Produto <-> Fornecedor
CREATE TABLE IF NOT EXISTS produto_fornecedor (
  id_produto_fornecedor BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  fornecedor_id BIGINT NOT NULL,
  codigo_fornecedor VARCHAR(60) NOT NULL,
  produto_id BIGINT NOT NULL,
  unidade_compra VARCHAR(20),
  unidade_estoque VARCHAR(20),
  fator_conversao DECIMAL(14,4) NOT NULL DEFAULT 1.0000,
  ultimo_custo DECIMAL(14,4),
  ultima_compra_em DATETIME,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME NOT NULL,
  criado_por VARCHAR(80),
  atualizado_por VARCHAR(80),
  CONSTRAINT uk_prod_forn_tenant_cod UNIQUE (empresa_id, filial_id, fornecedor_id, codigo_fornecedor),
  INDEX idx_prod_forn_produto (empresa_id, filial_id, produto_id)
);

-- 3. Evolucao de Nota_Fiscal_Entrada para XML, chave de acesso e auditoria
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS chave_acesso VARCHAR(44);
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS xml_hash_sha256 VARCHAR(64);
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS xml_original LONGTEXT;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS cnpj_emitente VARCHAR(18);
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS cnpj_destinatario VARCHAR(18);
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS natureza_operacao VARCHAR(120);
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS modelo VARCHAR(10);
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS valor_produtos DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS valor_frete DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS valor_seguro DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS valor_desconto DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS outras_despesas DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS valor_ipi DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS valor_icms_st DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS status_importacao VARCHAR(30) NOT NULL DEFAULT 'EFETIVADA';
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS sefaz_verificada BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS usuario_importacao VARCHAR(80);
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS usuario_efetivacao VARCHAR(80);
ALTER TABLE nota_fiscal_entrada ADD COLUMN IF NOT EXISTS observacoes VARCHAR(500);
CREATE UNIQUE INDEX IF NOT EXISTS uk_nf_entrada_tenant_chave
  ON nota_fiscal_entrada (empresa_id, filial_id, chave_acesso);

-- 4. Evolucao de item_nota_fiscal para preservar dados originais do XML e conversao
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS numero_item INT;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS codigo_fornecedor VARCHAR(60);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS descricao_xml VARCHAR(160);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS ean_xml VARCHAR(20);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS ncm VARCHAR(12);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS cfop VARCHAR(12);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS unidade_comercial VARCHAR(20);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS quantidade_comercial DECIMAL(14,4);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS valor_unitario_comercial DECIMAL(14,4);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS unidade_tributavel VARCHAR(20);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS quantidade_tributavel DECIMAL(14,4);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS unidade_estoque VARCHAR(20);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS fator_conversao DECIMAL(14,4) NOT NULL DEFAULT 1.0000;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS quantidade_estoque_efetivada INT;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS valor_produtos_item DECIMAL(12,2);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS valor_desconto_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS valor_frete_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS valor_seguro_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS valor_outros_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS valor_ipi_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS valor_icms_st_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS custo_aquisicao_total DECIMAL(12,2);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS custo_unitario_efetivo DECIMAL(14,4);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS nivel_reconhecimento VARCHAR(30);
ALTER TABLE item_nota_fiscal ADD COLUMN IF NOT EXISTS produto_criado_na_entrada BOOLEAN NOT NULL DEFAULT FALSE;

-- 5. Vinculo Conta_Pagar -> Nota_Fiscal_Entrada (+ Envers _aud)
ALTER TABLE conta_pagar ADD COLUMN IF NOT EXISTS nf_entrada_id BIGINT;
ALTER TABLE conta_pagar_aud ADD COLUMN IF NOT EXISTS nf_entrada_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_cp_nf_entrada ON conta_pagar (nf_entrada_id);
