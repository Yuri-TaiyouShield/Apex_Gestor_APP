-- ============================================================================
-- V26: Nucleo Fiscal Brasileiro (NF-e 55, NFC-e 65, Certificados A1,
--      Matriz Tributaria + RTC NT 2025.002, IBPT, Contingencia e SPED)
-- Dialeto: MySQL 8.4+
-- ============================================================================

DROP PROCEDURE IF EXISTS upgrade_v26_fiscal_emissao;
DELIMITER $$
CREATE PROCEDURE upgrade_v26_fiscal_emissao()
BEGIN
  -- 1. Endereco (IBGE municipio + codigo pais BACEN)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'codigo_municipio_ibge') THEN
    ALTER TABLE endereco ADD COLUMN codigo_municipio_ibge VARCHAR(7);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'codigo_pais') THEN
    ALTER TABLE endereco ADD COLUMN codigo_pais VARCHAR(4) DEFAULT '1058';
  END IF;

  -- 2. Filial (parametros fiscais de emissao)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'crt') THEN
    ALTER TABLE filial ADD COLUMN crt INT DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'inscricao_municipal') THEN
    ALTER TABLE filial ADD COLUMN inscricao_municipal VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'cnae') THEN
    ALTER TABLE filial ADD COLUMN cnae VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'cnae_principal') THEN
    ALTER TABLE filial ADD COLUMN cnae_principal VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'endereco_id') THEN
    ALTER TABLE filial ADD COLUMN endereco_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'ambiente_fiscal') THEN
    ALTER TABLE filial ADD COLUMN ambiente_fiscal VARCHAR(16) NOT NULL DEFAULT 'HOMOLOGACAO';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'serie_nfe') THEN
    ALTER TABLE filial ADD COLUMN serie_nfe INT NOT NULL DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'proximo_numero_nfe') THEN
    ALTER TABLE filial ADD COLUMN proximo_numero_nfe BIGINT NOT NULL DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'serie_nfce') THEN
    ALTER TABLE filial ADD COLUMN serie_nfce INT NOT NULL DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'proximo_numero_nfce') THEN
    ALTER TABLE filial ADD COLUMN proximo_numero_nfce BIGINT NOT NULL DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'csc_id') THEN
    ALTER TABLE filial ADD COLUMN csc_id VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'csc_token_enc') THEN
    ALTER TABLE filial ADD COLUMN csc_token_enc TEXT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'qrcode_versao') THEN
    ALTER TABLE filial ADD COLUMN qrcode_versao VARCHAR(8) NOT NULL DEFAULT '3.00';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'provedor_fiscal') THEN
    ALTER TABLE filial ADD COLUMN provedor_fiscal VARCHAR(30) NOT NULL DEFAULT 'SEFAZ_NATIVO';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'provedor_config_enc') THEN
    ALTER TABLE filial ADD COLUMN provedor_config_enc TEXT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'modo_contingencia') THEN
    ALTER TABLE filial ADD COLUMN modo_contingencia VARCHAR(16);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'contingencia_ativa') THEN
    ALTER TABLE filial ADD COLUMN contingencia_ativa BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'contingencia_tipo') THEN
    ALTER TABLE filial ADD COLUMN contingencia_tipo VARCHAR(16);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'contingencia_motivo') THEN
    ALTER TABLE filial ADD COLUMN contingencia_motivo VARCHAR(255);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'contingencia_inicio') THEN
    ALTER TABLE filial ADD COLUMN contingencia_inicio DATETIME;
  END IF;

  -- 3. Cliente (indicador IE destinatario, SUFRAMA, consumidor final)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'cliente' AND column_name = 'ind_ie_dest') THEN
    ALTER TABLE cliente ADD COLUMN ind_ie_dest INT NOT NULL DEFAULT 9;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'cliente' AND column_name = 'inscricao_suframa') THEN
    ALTER TABLE cliente ADD COLUMN inscricao_suframa VARCHAR(15);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'cliente' AND column_name = 'consumidor_final') THEN
    ALTER TABLE cliente ADD COLUMN consumidor_final BOOLEAN NOT NULL DEFAULT TRUE;
  END IF;

  -- 4. Produtos e Produtos_AUD (CEST, origem, CST/CSOSN, RTC cClassTrib/cstIbsCbs/IS)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'cest') THEN
    ALTER TABLE produtos ADD COLUMN cest VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'origem_mercadoria') THEN
    ALTER TABLE produtos ADD COLUMN origem_mercadoria INT NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'cst_icms') THEN
    ALTER TABLE produtos ADD COLUMN cst_icms VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'csosn') THEN
    ALTER TABLE produtos ADD COLUMN csosn VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'cst_ipi') THEN
    ALTER TABLE produtos ADD COLUMN cst_ipi VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'cst_pis') THEN
    ALTER TABLE produtos ADD COLUMN cst_pis VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'cst_cofins') THEN
    ALTER TABLE produtos ADD COLUMN cst_cofins VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'c_benef') THEN
    ALTER TABLE produtos ADD COLUMN c_benef VARCHAR(12);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'ex_tipi') THEN
    ALTER TABLE produtos ADD COLUMN ex_tipi VARCHAR(3);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'gtin_tributavel') THEN
    ALTER TABLE produtos ADD COLUMN gtin_tributavel VARCHAR(32);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'unidade_tributavel') THEN
    ALTER TABLE produtos ADD COLUMN unidade_tributavel VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'fator_tributavel') THEN
    ALTER TABLE produtos ADD COLUMN fator_tributavel DECIMAL(18,6) DEFAULT 1.000000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'c_class_trib') THEN
    ALTER TABLE produtos ADD COLUMN c_class_trib VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'cst_ibs_cbs') THEN
    ALTER TABLE produtos ADD COLUMN cst_ibs_cbs VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'sujeito_imposto_seletivo') THEN
    ALTER TABLE produtos ADD COLUMN sujeito_imposto_seletivo BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'cest') THEN
    ALTER TABLE produtos_aud ADD COLUMN cest VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'origem_mercadoria') THEN
    ALTER TABLE produtos_aud ADD COLUMN origem_mercadoria INT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'cst_icms') THEN
    ALTER TABLE produtos_aud ADD COLUMN cst_icms VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'csosn') THEN
    ALTER TABLE produtos_aud ADD COLUMN csosn VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'cst_ipi') THEN
    ALTER TABLE produtos_aud ADD COLUMN cst_ipi VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'cst_pis') THEN
    ALTER TABLE produtos_aud ADD COLUMN cst_pis VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'cst_cofins') THEN
    ALTER TABLE produtos_aud ADD COLUMN cst_cofins VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'c_benef') THEN
    ALTER TABLE produtos_aud ADD COLUMN c_benef VARCHAR(12);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'ex_tipi') THEN
    ALTER TABLE produtos_aud ADD COLUMN ex_tipi VARCHAR(3);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'gtin_tributavel') THEN
    ALTER TABLE produtos_aud ADD COLUMN gtin_tributavel VARCHAR(32);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'unidade_tributavel') THEN
    ALTER TABLE produtos_aud ADD COLUMN unidade_tributavel VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'fator_tributavel') THEN
    ALTER TABLE produtos_aud ADD COLUMN fator_tributavel DECIMAL(18,6);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'c_class_trib') THEN
    ALTER TABLE produtos_aud ADD COLUMN c_class_trib VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'cst_ibs_cbs') THEN
    ALTER TABLE produtos_aud ADD COLUMN cst_ibs_cbs VARCHAR(4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos_aud' AND column_name = 'sujeito_imposto_seletivo') THEN
    ALTER TABLE produtos_aud ADD COLUMN sujeito_imposto_seletivo BOOLEAN;
  END IF;
END$$
DELIMITER ;

CALL upgrade_v26_fiscal_emissao();
DROP PROCEDURE IF EXISTS upgrade_v26_fiscal_emissao;

CREATE TABLE IF NOT EXISTS configuracao_fiscal_filial (
  id_config_fiscal BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  crt INT NOT NULL DEFAULT 1,
  inscricao_municipal VARCHAR(20),
  cnae VARCHAR(10),
  uf CHAR(2),
  codigo_municipio_ibge VARCHAR(7),
  codigo_pais VARCHAR(4) NOT NULL DEFAULT '1058',
  cep VARCHAR(9),
  logradouro VARCHAR(100),
  numero VARCHAR(10),
  complemento VARCHAR(100),
  bairro VARCHAR(100),
  cidade VARCHAR(45),
  ambiente_fiscal VARCHAR(16) NOT NULL DEFAULT 'HOMOLOGACAO',
  serie_nfe INT NOT NULL DEFAULT 1,
  proximo_numero_nfe BIGINT NOT NULL DEFAULT 1,
  serie_nfce INT NOT NULL DEFAULT 1,
  proximo_numero_nfce BIGINT NOT NULL DEFAULT 1,
  csc_id VARCHAR(10),
  csc_token_enc TEXT,
  csc_token_iv VARBINARY(16),
  qrcode_versao VARCHAR(8) NOT NULL DEFAULT '3.00',
  provedor_fiscal VARCHAR(30) NOT NULL DEFAULT 'SEFAZ_NATIVO',
  provedor_endpoint VARCHAR(255),
  provedor_config_enc TEXT,
  provedor_config_iv VARBINARY(16),
  modo_contingencia VARCHAR(16),
  contingencia_ativa BOOLEAN NOT NULL DEFAULT FALSE,
  contingencia_motivo VARCHAR(255),
  contingencia_inicio DATETIME,
  habilitar_reforma_tributaria BOOLEAN NOT NULL DEFAULT FALSE,
  contador_nome VARCHAR(100),
  contador_cpf VARCHAR(11),
  contador_crc VARCHAR(15),
  contador_cnpj VARCHAR(14),
  contador_email VARCHAR(120),
  atualizado_em DATETIME NOT NULL,
  atualizado_por VARCHAR(80),
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_config_fiscal),
  UNIQUE KEY uk_cfg_fiscal_tenant (empresa_id, filial_id),
  INDEX idx_cfg_fiscal_tenant (empresa_id, filial_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS produto_fiscal_perfil (
  id_produto_fiscal BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  produto_id BIGINT NOT NULL,
  cest VARCHAR(10),
  origem_mercadoria INT NOT NULL DEFAULT 0,
  cst_icms VARCHAR(4),
  csosn VARCHAR(4),
  cst_ipi VARCHAR(4),
  cst_pis VARCHAR(4),
  cst_cofins VARCHAR(4),
  c_benef VARCHAR(12),
  ex_tipi VARCHAR(3),
  gtin_tributavel VARCHAR(32),
  unidade_tributavel VARCHAR(10),
  fator_tributavel DECIMAL(18,6) NOT NULL DEFAULT 1.000000,
  c_class_trib VARCHAR(20),
  cst_ibs_cbs VARCHAR(4),
  sujeito_imposto_seletivo BOOLEAN NOT NULL DEFAULT FALSE,
  atualizado_em DATETIME NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_produto_fiscal),
  UNIQUE KEY uk_prod_fiscal_tenant (empresa_id, filial_id, produto_id),
  INDEX idx_prod_fiscal_produto (empresa_id, filial_id, produto_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS certificado_digital_fiscal (
  id_certificado BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  tipo VARCHAR(16) NOT NULL DEFAULT 'A1_PKCS12',
  alias_certificado VARCHAR(120),
  cnpj_titular VARCHAR(14) NOT NULL,
  razao_social_titular VARCHAR(160),
  numero_serie VARCHAR(128) NOT NULL,
  emissor_dn VARCHAR(255),
  valido_de DATETIME NOT NULL,
  valido_ate DATETIME NOT NULL,
  pfx_cipher_blob LONGBLOB NOT NULL,
  pfx_iv VARBINARY(16) NOT NULL,
  senha_cipher_blob VARBINARY(512) NOT NULL,
  senha_iv VARBINARY(16) NOT NULL,
  kek_version VARCHAR(20) NOT NULL,
  sha256_fingerprint VARCHAR(64) NOT NULL,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  status VARCHAR(24) NOT NULL DEFAULT 'ATIVO',
  ultimo_alerta_em DATETIME,
  ultimo_alerta_dias INT,
  criado_em DATETIME NOT NULL,
  criado_por VARCHAR(80) NOT NULL,
  revogado_em DATETIME,
  revogado_por VARCHAR(80),
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_certificado),
  INDEX idx_cert_fiscal_tenant (empresa_id, filial_id, ativo, valido_ate),
  INDEX idx_cert_fiscal_fp (empresa_id, filial_id, sha256_fingerprint)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS regra_tributaria_fiscal (
  id_regra_tributaria BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  nome VARCHAR(120) NOT NULL,
  regime_tributario INT NOT NULL,
  tipo_operacao VARCHAR(24) NOT NULL,
  uf_origem CHAR(2),
  uf_destino CHAR(2),
  ncm_prefixo VARCHAR(8),
  cest VARCHAR(10),
  cfop VARCHAR(4) NOT NULL,
  cst_icms VARCHAR(4),
  csosn VARCHAR(4),
  aliq_icms DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  reducao_bc_icms DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  aliq_fcp DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  mva_st DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  aliq_icms_st DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  cst_ipi VARCHAR(4),
  aliq_ipi DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  cst_pis VARCHAR(4),
  aliq_pis DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  cst_cofins VARCHAR(4),
  aliq_cofins DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  c_benef VARCHAR(12),
  c_class_trib VARCHAR(20),
  cst_ibs_cbs VARCHAR(4),
  aliq_ibs_uf DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  aliq_ibs_mun DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  aliq_cbs DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  aliq_is DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  vigencia_inicio DATE NOT NULL,
  vigencia_fim DATE,
  prioridade INT NOT NULL DEFAULT 100,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_regra_tributaria),
  INDEX idx_regra_trib_lookup (empresa_id, filial_id, ativo, regime_tributario, tipo_operacao, prioridade)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ibpt_tabela_tributos (
  id_ibpt BIGINT NOT NULL AUTO_INCREMENT,
  ncm VARCHAR(10) NOT NULL,
  ex_tipi VARCHAR(3) NOT NULL DEFAULT '',
  uf CHAR(2) NOT NULL,
  descricao VARCHAR(255),
  aliq_nacional_federal DECIMAL(7,4) NOT NULL,
  aliq_importados_federal DECIMAL(7,4) NOT NULL,
  aliq_estadual DECIMAL(7,4) NOT NULL,
  aliq_municipal DECIMAL(7,4) NOT NULL,
  vigencia_inicio DATE NOT NULL,
  vigencia_fim DATE NOT NULL,
  versao_tabela VARCHAR(30) NOT NULL,
  fonte VARCHAR(80) NOT NULL DEFAULT 'IBPT',
  PRIMARY KEY (id_ibpt),
  UNIQUE KEY uk_ibpt_ncm_uf_vig (ncm, ex_tipi, uf, vigencia_inicio),
  INDEX idx_ibpt_lookup (ncm, uf, vigencia_inicio, vigencia_fim)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS nota_fiscal_saida (
  id_nf_saida BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  venda_id BIGINT,
  cliente_id BIGINT,
  modelo VARCHAR(2) NOT NULL,
  serie INT NOT NULL,
  numero BIGINT NOT NULL,
  chave_acesso VARCHAR(44) NOT NULL,
  ambiente INT NOT NULL,
  tipo_emissao INT NOT NULL DEFAULT 1,
  finalidade INT NOT NULL DEFAULT 1,
  natureza_operacao VARCHAR(60) NOT NULL,
  data_emissao DATETIME NOT NULL,
  data_saida_entrada DATETIME,
  status_sefaz VARCHAR(30) NOT NULL,
  codigo_status_sefaz VARCHAR(10),
  motivo_sefaz VARCHAR(500),
  numero_recibo VARCHAR(30),
  numero_protocolo VARCHAR(30),
  protocolo_autorizado_em DATETIME,
  digest_value VARCHAR(64),
  qrcode_url TEXT,
  qrcode_versao VARCHAR(8),
  url_consulta_chave VARCHAR(255),
  valor_produtos DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_desconto DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_frete DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_seguro DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_outros DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_icms DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_icms_st DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_fcp DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_ipi DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_pis DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_cofins DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_ibs_uf DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_ibs_mun DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_cbs DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_is DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_tributos_aprox_ibpt DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_total DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  xml_envio LONGTEXT,
  xml_autorizado LONGTEXT,
  xml_hash_sha256 VARCHAR(64),
  provedor_fiscal VARCHAR(30),
  referencia_externa VARCHAR(120),
  idempotency_key VARCHAR(128),
  idempotency_payload_hash VARCHAR(64),
  criado_por VARCHAR(80) NOT NULL,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_nf_saida),
  UNIQUE KEY uk_nf_saida_chave (chave_acesso),
  UNIQUE KEY uk_nf_saida_tenant_num (empresa_id, filial_id, modelo, serie, numero, ambiente),
  UNIQUE KEY uk_nf_saida_tenant_idemp (empresa_id, filial_id, idempotency_key),
  INDEX idx_nf_saida_tenant_data (empresa_id, filial_id, data_emissao, status_sefaz),
  INDEX idx_nf_saida_venda (empresa_id, filial_id, venda_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS nota_fiscal_saida_item (
  id_item_nf_saida BIGINT NOT NULL AUTO_INCREMENT,
  nf_saida_id BIGINT NOT NULL,
  produto_id BIGINT,
  numero_item INT NOT NULL,
  codigo_produto VARCHAR(60) NOT NULL,
  gtin VARCHAR(32),
  descricao VARCHAR(120) NOT NULL,
  ncm VARCHAR(10) NOT NULL,
  cest VARCHAR(10),
  cfop VARCHAR(4) NOT NULL,
  origem_mercadoria INT NOT NULL DEFAULT 0,
  unidade_comercial VARCHAR(10) NOT NULL,
  quantidade_comercial DECIMAL(15,4) NOT NULL,
  valor_unitario_comercial DECIMAL(15,4) NOT NULL,
  unidade_tributavel VARCHAR(10) NOT NULL,
  quantidade_tributavel DECIMAL(15,4) NOT NULL,
  valor_unitario_tributavel DECIMAL(15,4) NOT NULL,
  valor_bruto DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_desconto DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_frete DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_seguro DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_outros DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  cst_icms VARCHAR(4),
  csosn VARCHAR(4),
  base_icms DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  aliq_icms DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  valor_icms DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_fcp DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  base_icms_st DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_icms_st DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  cst_ipi VARCHAR(4),
  valor_ipi DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  cst_pis VARCHAR(4),
  valor_pis DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  cst_cofins VARCHAR(4),
  valor_cofins DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  c_benef VARCHAR(12),
  c_class_trib VARCHAR(20),
  cst_ibs_cbs VARCHAR(4),
  base_ibs_cbs DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  aliq_ibs_uf DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  valor_ibs_uf DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  aliq_ibs_mun DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  valor_ibs_mun DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  aliq_cbs DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  valor_cbs DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  aliq_is DECIMAL(7,4) NOT NULL DEFAULT 0.0000,
  valor_is DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  valor_tributos_aprox_ibpt DECIMAL(14,2) NOT NULL DEFAULT 0.00,
  PRIMARY KEY (id_item_nf_saida),
  CONSTRAINT fk_nf_saida_item_nf FOREIGN KEY (nf_saida_id) REFERENCES nota_fiscal_saida (id_nf_saida),
  INDEX idx_nf_saida_item_nf (nf_saida_id, numero_item)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS nota_fiscal_evento (
  id_evento_nf BIGINT NOT NULL AUTO_INCREMENT,
  nf_saida_id BIGINT NOT NULL,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  tipo_evento VARCHAR(12) NOT NULL,
  sequencia_evento INT NOT NULL,
  justificativa_ou_correcao VARCHAR(1000) NOT NULL,
  status_sefaz VARCHAR(30) NOT NULL,
  codigo_status_sefaz VARCHAR(10),
  motivo_sefaz VARCHAR(500),
  numero_protocolo VARCHAR(30),
  xml_envio LONGTEXT,
  xml_retorno LONGTEXT,
  criado_por VARCHAR(80) NOT NULL,
  criado_em DATETIME NOT NULL,
  PRIMARY KEY (id_evento_nf),
  CONSTRAINT fk_nf_evento_nf FOREIGN KEY (nf_saida_id) REFERENCES nota_fiscal_saida (id_nf_saida),
  UNIQUE KEY uk_nf_evento_seq (nf_saida_id, tipo_evento, sequencia_evento),
  INDEX idx_nf_evento_tenant (empresa_id, filial_id, criado_em)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS nota_fiscal_inutilizacao (
  id_inutilizacao BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  modelo VARCHAR(2) NOT NULL,
  serie INT NOT NULL,
  ano INT NOT NULL,
  numero_inicial BIGINT NOT NULL,
  numero_final BIGINT NOT NULL,
  ambiente INT NOT NULL,
  justificativa VARCHAR(255) NOT NULL,
  status_sefaz VARCHAR(30) NOT NULL,
  codigo_status_sefaz VARCHAR(10),
  motivo_sefaz VARCHAR(500),
  numero_protocolo VARCHAR(30),
  xml_envio LONGTEXT,
  xml_retorno LONGTEXT,
  criado_por VARCHAR(80) NOT NULL,
  criado_em DATETIME NOT NULL,
  PRIMARY KEY (id_inutilizacao),
  INDEX idx_nf_inut_tenant (empresa_id, filial_id, modelo, serie, ano)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS nota_fiscal_contingencia_outbox (
  id_contingencia_outbox BIGINT NOT NULL AUTO_INCREMENT,
  nf_saida_id BIGINT NOT NULL,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  tipo_contingencia VARCHAR(16) NOT NULL,
  status VARCHAR(24) NOT NULL,
  prazo_legal_ate DATETIME NOT NULL,
  alerta_prazo_emitido BOOLEAN NOT NULL DEFAULT FALSE,
  tentativas INT NOT NULL DEFAULT 0,
  proxima_tentativa_em DATETIME NOT NULL,
  ultimo_erro VARCHAR(500),
  criado_em DATETIME NOT NULL,
  transmitido_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_contingencia_outbox),
  CONSTRAINT fk_nf_cont_nf FOREIGN KEY (nf_saida_id) REFERENCES nota_fiscal_saida (id_nf_saida),
  UNIQUE KEY uk_nf_cont_nf_saida (nf_saida_id),
  INDEX idx_nf_cont_due (status, proxima_tentativa_em),
  INDEX idx_nf_cont_tenant (empresa_id, filial_id, status, prazo_legal_ate)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exportacao_contabil_lote (
  id_exportacao BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  tipo_exportacao VARCHAR(32) NOT NULL,
  competencia_ano_mes VARCHAR(7) NOT NULL,
  status VARCHAR(24) NOT NULL,
  total_documentos INT NOT NULL DEFAULT 0,
  total_alertas_validacao INT NOT NULL DEFAULT 0,
  relatorio_validacao_json TEXT,
  arquivo_sha256 VARCHAR(64),
  gerado_por VARCHAR(80) NOT NULL,
  gerado_em DATETIME NOT NULL,
  PRIMARY KEY (id_exportacao),
  INDEX idx_exp_contabil_tenant (empresa_id, filial_id, competencia_ano_mes, tipo_exportacao)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
