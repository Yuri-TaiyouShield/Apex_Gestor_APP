-- ============================================================================
-- V23: Paridade de Schema H2 <-> MySQL, Cleanup de Tabelas Zumbis, Alinhamento
--      codigo_barras VARCHAR(32), Tabelas Envers (_aud), Indices e Uniques
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Remover tabelas zumbis legadas da familia H2 (V3/V5) sem afetar tabelas canonicas V9+
DROP TABLE IF EXISTS produto;
DROP TABLE IF EXISTS venda_formaspagamento;

-- 2. Normalizar strings vazias para NULL antes de criar constraints UNIQUE
UPDATE produtos SET codigo_barras = NULL WHERE codigo_barras IS NOT NULL AND TRIM(codigo_barras) = '';
UPDATE produtos SET codigo_interno = NULL WHERE codigo_interno IS NOT NULL AND TRIM(codigo_interno) = '';
UPDATE venda SET idempotency_key = NULL WHERE idempotency_key IS NOT NULL AND TRIM(idempotency_key) = '';
UPDATE venda SET recebimento_idempotency_key = NULL WHERE recebimento_idempotency_key IS NOT NULL AND TRIM(recebimento_idempotency_key) = '';
UPDATE movimentacao_financeira SET idempotency_key = NULL WHERE idempotency_key IS NOT NULL AND TRIM(idempotency_key) = '';

-- 3. Alinhar codigo_barras para VARCHAR(32) em produtos e produtos_aud + garantir NOT NULL em produtos
UPDATE produtos SET descricao = 'Produto sem descricao' WHERE descricao IS NULL;
UPDATE produtos SET custo = 0 WHERE custo IS NULL;
UPDATE produtos SET quantidade_estoque = 0 WHERE quantidade_estoque IS NULL;
UPDATE produtos SET estoque_minimo = 0 WHERE estoque_minimo IS NULL;
UPDATE produtos SET valor_venda = 0 WHERE valor_venda IS NULL;
UPDATE produtos SET status = 1 WHERE status IS NULL;
UPDATE produtos SET version = 0 WHERE version IS NULL;

ALTER TABLE produtos ALTER COLUMN descricao VARCHAR(160) NOT NULL;
ALTER TABLE produtos ALTER COLUMN custo DECIMAL(10,2) NOT NULL DEFAULT 0;
ALTER TABLE produtos ALTER COLUMN codigo_barras VARCHAR(32);
ALTER TABLE produtos ALTER COLUMN quantidade_estoque INT NOT NULL DEFAULT 0;
ALTER TABLE produtos ALTER COLUMN estoque_minimo INT NOT NULL DEFAULT 0;
ALTER TABLE produtos ALTER COLUMN valor_venda DECIMAL(10,2) NOT NULL DEFAULT 0;
ALTER TABLE produtos ALTER COLUMN status INT NOT NULL DEFAULT 1;
ALTER TABLE produtos ALTER COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE produtos_aud ALTER COLUMN codigo_barras VARCHAR(32);

-- 4. Tabelas Envers (_aud) para entidades operacionais criticas
CREATE TABLE IF NOT EXISTS usuario_aud (
  id_usuario BIGINT NOT NULL,
  REV INT NOT NULL,
  REVTYPE TINYINT NOT NULL,
  nome VARCHAR(45),
  login VARCHAR(45),
  data_nascimento DATE,
  status INT,
  empresa_id BIGINT,
  filial_id BIGINT,
  perfil_id BIGINT,
  PRIMARY KEY (id_usuario, REV),
  CONSTRAINT fk_usuario_aud_revision FOREIGN KEY (REV) REFERENCES audit_revision(revision_id)
);

CREATE TABLE IF NOT EXISTS cliente_aud (
  id_cliente BIGINT NOT NULL,
  REV INT NOT NULL,
  REVTYPE TINYINT NOT NULL,
  nome_razao VARCHAR(100),
  nome_fantasia VARCHAR(100),
  telefone VARCHAR(15),
  celular VARCHAR(15),
  email VARCHAR(120),
  tipo_documento INT,
  cpf_cnpj VARCHAR(14),
  rg_ie VARCHAR(20),
  situacao_fiscal VARCHAR(60),
  observacoes VARCHAR(500),
  data_cadastro DATETIME,
  status INT,
  empresa_id BIGINT,
  filial_id BIGINT,
  deleted_at DATETIME,
  deleted_by VARCHAR(80),
  anonimizado_em DATETIME,
  anonimizado_por VARCHAR(80),
  motivo_retencao VARCHAR(255),
  base_legal VARCHAR(120),
  PRIMARY KEY (id_cliente, REV),
  CONSTRAINT fk_cliente_aud_revision FOREIGN KEY (REV) REFERENCES audit_revision(revision_id)
);

CREATE TABLE IF NOT EXISTS fornecedor_aud (
  id_fornecedor BIGINT NOT NULL,
  REV INT NOT NULL,
  REVTYPE TINYINT NOT NULL,
  status INT,
  razao_social VARCHAR(100),
  nome_fantasia VARCHAR(45),
  cnpj VARCHAR(18),
  inscricao_estadual VARCHAR(20),
  email VARCHAR(120),
  celular VARCHAR(15),
  situacao_fiscal VARCHAR(60),
  condicoes_pagamento VARCHAR(255),
  dados_bancarios VARCHAR(255),
  observacoes VARCHAR(500),
  empresa_id BIGINT,
  filial_id BIGINT,
  data_cadastro DATETIME,
  telefone VARCHAR(15),
  endereco_id BIGINT,
  PRIMARY KEY (id_fornecedor, REV),
  CONSTRAINT fk_fornecedor_aud_revision FOREIGN KEY (REV) REFERENCES audit_revision(revision_id)
);

CREATE TABLE IF NOT EXISTS caixa_sessao_aud (
  id_caixa_sessao BIGINT NOT NULL,
  REV INT NOT NULL,
  REVTYPE TINYINT NOT NULL,
  operador_login VARCHAR(80),
  empresa_id BIGINT,
  filial_id BIGINT,
  operacao_filial_id BIGINT,
  terminal_id BIGINT,
  terminal_nome VARCHAR(80),
  aberto_por VARCHAR(80),
  fechado_por VARCHAR(80),
  caixa_aberto_unico INT,
  status VARCHAR(16),
  saldo_inicial DECIMAL(12,2),
  valor_troco_inicial DECIMAL(12,2),
  total_vendas DECIMAL(12,2),
  total_vendas_dinheiro DECIMAL(12,2),
  total_vendas_pix DECIMAL(12,2),
  total_vendas_cartao DECIMAL(12,2),
  total_vendas_outros DECIMAL(12,2),
  total_estornos DECIMAL(12,2),
  total_suprimentos DECIMAL(12,2),
  total_sangrias DECIMAL(12,2),
  saldo_final DECIMAL(12,2),
  saldo_informado DECIMAL(12,2),
  diferenca_fechamento DECIMAL(12,2),
  conferido_dinheiro DECIMAL(12,2),
  conferido_pix DECIMAL(12,2),
  conferido_cartao DECIMAL(12,2),
  conferido_outros DECIMAL(12,2),
  conferencia_confirmada BOOLEAN,
  justificativa_fechamento VARCHAR(500),
  observacao_abertura VARCHAR(255),
  aberto_em DATETIME,
  fechado_em DATETIME,
  version BIGINT,
  PRIMARY KEY (id_caixa_sessao, REV),
  CONSTRAINT fk_caixa_sessao_aud_revision FOREIGN KEY (REV) REFERENCES audit_revision(revision_id)
);

CREATE TABLE IF NOT EXISTS venda_devolucao_aud (
  id_venda_devolucao BIGINT NOT NULL,
  REV INT NOT NULL,
  REVTYPE TINYINT NOT NULL,
  venda_original_id BIGINT,
  empresa_id BIGINT,
  filial_id BIGINT,
  idempotency_key VARCHAR(128),
  idempotency_payload_hash VARCHAR(64),
  tipo VARCHAR(16),
  motivo VARCHAR(255),
  valor_ajuste DECIMAL(12,2),
  criado_por VARCHAR(80),
  criado_em DATETIME,
  PRIMARY KEY (id_venda_devolucao, REV),
  CONSTRAINT fk_venda_devolucao_aud_revision FOREIGN KEY (REV) REFERENCES audit_revision(revision_id)
);

CREATE TABLE IF NOT EXISTS nota_fiscal_entrada_aud (
  id_nf_entrada BIGINT NOT NULL,
  REV INT NOT NULL,
  REVTYPE TINYINT NOT NULL,
  numero VARCHAR(20),
  serie VARCHAR(5),
  fornecedor_id BIGINT,
  data_emissao DATETIME,
  data_entrada DATETIME,
  data_competencia DATE,
  valor_total DECIMAL(10,2),
  empresa_id BIGINT,
  filial_id BIGINT,
  plano_conta_id BIGINT,
  centro_custo_id BIGINT,
  idempotency_key VARCHAR(128),
  idempotency_payload_hash VARCHAR(64),
  chave_acesso VARCHAR(44),
  xml_hash_sha256 VARCHAR(64),
  xml_original LONGTEXT,
  cnpj_emitente VARCHAR(18),
  cnpj_destinatario VARCHAR(18),
  natureza_operacao VARCHAR(120),
  modelo VARCHAR(10),
  valor_produtos DECIMAL(12,2),
  valor_frete DECIMAL(12,2),
  valor_seguro DECIMAL(12,2),
  valor_desconto DECIMAL(12,2),
  outras_despesas DECIMAL(12,2),
  valor_ipi DECIMAL(12,2),
  valor_icms_st DECIMAL(12,2),
  status_importacao VARCHAR(30),
  sefaz_verificada BOOLEAN,
  usuario_importacao VARCHAR(80),
  usuario_efetivacao VARCHAR(80),
  observacoes VARCHAR(500),
  version BIGINT,
  PRIMARY KEY (id_nf_entrada, REV),
  CONSTRAINT fk_nf_entrada_aud_revision FOREIGN KEY (REV) REFERENCES audit_revision(revision_id)
);

-- 5. Todos os 21 @Index ausentes + idx_produtos_tenant_status
CREATE INDEX IF NOT EXISTS idx_despesas_status_vencimento ON despesas (status, data_vencimento);
CREATE INDEX IF NOT EXISTS idx_despesas_tipo ON despesas (tipo_despesa_id);

CREATE INDEX IF NOT EXISTS idx_fin_audit_alvo ON financial_audit_event (alvo_tipo, alvo_id);
CREATE INDEX IF NOT EXISTS idx_fin_audit_evento_data ON financial_audit_event (tipo_evento, criado_em);
CREATE INDEX IF NOT EXISTS idx_fin_audit_ator ON financial_audit_event (ator_login);

CREATE INDEX IF NOT EXISTS idx_fin_calc_tipo_data ON financial_calculation (tipo_calculo, criado_em);
CREATE INDEX IF NOT EXISTS idx_fin_calc_ator ON financial_calculation (ator_login);

CREATE INDEX IF NOT EXISTS idx_fin_doc_status_data ON financial_digital_document (status, gerado_em);
CREATE INDEX IF NOT EXISTS idx_fin_doc_funcionario ON financial_digital_document (funcionario_email);
CREATE INDEX IF NOT EXISTS idx_fin_doc_referencia ON financial_digital_document (referencia);

CREATE INDEX IF NOT EXISTS idx_license_key_hash ON license_activation (license_key_hash);
CREATE INDEX IF NOT EXISTS idx_license_device_hash ON license_activation (device_hash);

CREATE INDEX IF NOT EXISTS idx_produtos_status ON produtos (status);
CREATE INDEX IF NOT EXISTS idx_produtos_descricao ON produtos (descricao);
CREATE INDEX IF NOT EXISTS idx_produtos_codigo_barras ON produtos (codigo_barras);
CREATE INDEX IF NOT EXISTS idx_produtos_tenant_status ON produtos (empresa_id, filial_id, status);

CREATE UNIQUE INDEX IF NOT EXISTS idx_refresh_token_hash ON refresh_token (token_hash);

CREATE INDEX IF NOT EXISTS idx_venda_status_data ON venda (status, data_venda);
CREATE INDEX IF NOT EXISTS idx_venda_cliente ON venda (cliente_id);
CREATE INDEX IF NOT EXISTS idx_venda_usuario ON venda (usuario_id);
CREATE INDEX IF NOT EXISTS idx_venda_idempotency ON venda (empresa_id, filial_id, idempotency_key);
CREATE INDEX IF NOT EXISTS idx_venda_recebimento_idempotency ON venda (empresa_id, filial_id, recebimento_idempotency_key);

-- 6. Constraints UNIQUE operacionais por tenant
CREATE UNIQUE INDEX IF NOT EXISTS uk_venda_tenant_idemp ON venda (empresa_id, filial_id, idempotency_key);
CREATE UNIQUE INDEX IF NOT EXISTS uk_venda_tenant_rec_idemp ON venda (empresa_id, filial_id, recebimento_idempotency_key);
CREATE UNIQUE INDEX IF NOT EXISTS uk_mov_fin_tenant_idemp ON movimentacao_financeira (empresa_id, filial_id, idempotency_key);
CREATE UNIQUE INDEX IF NOT EXISTS uk_produtos_tenant_codigo_interno ON produtos (empresa_id, filial_id, codigo_interno);
CREATE UNIQUE INDEX IF NOT EXISTS uk_produtos_tenant_codigo_barras ON produtos (empresa_id, filial_id, codigo_barras);
