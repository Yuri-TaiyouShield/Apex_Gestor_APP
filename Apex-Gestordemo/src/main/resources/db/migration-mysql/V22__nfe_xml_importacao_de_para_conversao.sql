-- ============================================================================
-- V22: Importacao Inteligente de NF-e XML, De-Para Produto-Fornecedor,
--      Conversao de Unidades e Rastreabilidade de Entrada (PROMPT 02)
-- Dialeto: MySQL 8.4+
-- ============================================================================

CREATE TABLE IF NOT EXISTS produto_fornecedor (
  id_produto_fornecedor BIGINT NOT NULL AUTO_INCREMENT,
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
  PRIMARY KEY (id_produto_fornecedor),
  UNIQUE KEY uk_prod_forn_tenant_cod (empresa_id, filial_id, fornecedor_id, codigo_fornecedor),
  INDEX idx_prod_forn_produto (empresa_id, filial_id, produto_id)
);

DROP PROCEDURE IF EXISTS upgrade_v22_nfe_xml_import;
DELIMITER $$
CREATE PROCEDURE upgrade_v22_nfe_xml_import()
BEGIN
  ALTER TABLE produtos MODIFY COLUMN descricao VARCHAR(160) NOT NULL;
  ALTER TABLE produtos_aud MODIFY COLUMN descricao VARCHAR(160);

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'chave_acesso') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN chave_acesso VARCHAR(44);
    ALTER TABLE nota_fiscal_entrada ADD COLUMN xml_hash_sha256 VARCHAR(64);
    ALTER TABLE nota_fiscal_entrada ADD COLUMN xml_original LONGTEXT;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN cnpj_emitente VARCHAR(18);
    ALTER TABLE nota_fiscal_entrada ADD COLUMN cnpj_destinatario VARCHAR(18);
    ALTER TABLE nota_fiscal_entrada ADD COLUMN natureza_operacao VARCHAR(120);
    ALTER TABLE nota_fiscal_entrada ADD COLUMN modelo VARCHAR(10);
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_produtos DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_frete DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_seguro DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_desconto DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN outras_despesas DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_ipi DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_icms_st DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN status_importacao VARCHAR(30) NOT NULL DEFAULT 'EFETIVADA';
    ALTER TABLE nota_fiscal_entrada ADD COLUMN sefaz_verificada BOOLEAN NOT NULL DEFAULT FALSE;
    ALTER TABLE nota_fiscal_entrada ADD COLUMN usuario_importacao VARCHAR(80);
    ALTER TABLE nota_fiscal_entrada ADD COLUMN usuario_efetivacao VARCHAR(80);
    ALTER TABLE nota_fiscal_entrada ADD COLUMN observacoes VARCHAR(500);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND index_name = 'uk_nf_entrada_tenant_chave') THEN
    ALTER TABLE nota_fiscal_entrada ADD CONSTRAINT uk_nf_entrada_tenant_chave UNIQUE (empresa_id, filial_id, chave_acesso);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'numero_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN numero_item INT;
    ALTER TABLE item_nota_fiscal ADD COLUMN codigo_fornecedor VARCHAR(60);
    ALTER TABLE item_nota_fiscal ADD COLUMN descricao_xml VARCHAR(160);
    ALTER TABLE item_nota_fiscal ADD COLUMN ean_xml VARCHAR(20);
    ALTER TABLE item_nota_fiscal ADD COLUMN ncm VARCHAR(12);
    ALTER TABLE item_nota_fiscal ADD COLUMN cfop VARCHAR(12);
    ALTER TABLE item_nota_fiscal ADD COLUMN unidade_comercial VARCHAR(20);
    ALTER TABLE item_nota_fiscal ADD COLUMN quantidade_comercial DECIMAL(14,4);
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_unitario_comercial DECIMAL(14,4);
    ALTER TABLE item_nota_fiscal ADD COLUMN unidade_tributavel VARCHAR(20);
    ALTER TABLE item_nota_fiscal ADD COLUMN quantidade_tributavel DECIMAL(14,4);
    ALTER TABLE item_nota_fiscal ADD COLUMN unidade_estoque VARCHAR(20);
    ALTER TABLE item_nota_fiscal ADD COLUMN fator_conversao DECIMAL(14,4) NOT NULL DEFAULT 1.0000;
    ALTER TABLE item_nota_fiscal ADD COLUMN quantidade_estoque_efetivada INT;
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_produtos_item DECIMAL(12,2);
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_desconto_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_frete_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_seguro_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_outros_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_ipi_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_icms_st_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE item_nota_fiscal ADD COLUMN custo_aquisicao_total DECIMAL(12,2);
    ALTER TABLE item_nota_fiscal ADD COLUMN custo_unitario_efetivo DECIMAL(14,4);
    ALTER TABLE item_nota_fiscal ADD COLUMN nivel_reconhecimento VARCHAR(30);
    ALTER TABLE item_nota_fiscal ADD COLUMN produto_criado_na_entrada BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'conta_pagar' AND column_name = 'nf_entrada_id') THEN
    ALTER TABLE conta_pagar ADD COLUMN nf_entrada_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'conta_pagar_aud' AND column_name = 'nf_entrada_id') THEN
    ALTER TABLE conta_pagar_aud ADD COLUMN nf_entrada_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'conta_pagar' AND index_name = 'idx_cp_nf_entrada') THEN
    CREATE INDEX idx_cp_nf_entrada ON conta_pagar (nf_entrada_id);
  END IF;
END$$
DELIMITER ;

CALL upgrade_v22_nfe_xml_import();
DROP PROCEDURE IF EXISTS upgrade_v22_nfe_xml_import;
