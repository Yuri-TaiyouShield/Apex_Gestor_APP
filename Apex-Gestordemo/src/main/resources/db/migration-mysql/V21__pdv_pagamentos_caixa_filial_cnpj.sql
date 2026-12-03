-- ============================================================================
-- V21: Multi-Filial CNPJ, Caixa Hierarquico, Descontos, Observacoes de Venda,
--      Pagamentos Divididos/Parciais e Isolamento Multi-Tenant/Filial (PROMPT 01)
-- Dialeto: MySQL 8.4+
-- ============================================================================

CREATE TABLE IF NOT EXISTS usuario_filial (
  id_usuario_filial BIGINT NOT NULL AUTO_INCREMENT,
  usuario_id BIGINT NOT NULL,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_em DATETIME NOT NULL,
  PRIMARY KEY (id_usuario_filial),
  UNIQUE KEY uk_usuario_filial (usuario_id, filial_id),
  INDEX idx_usuario_filial_tenant (empresa_id, filial_id, ativo)
);

CREATE TABLE IF NOT EXISTS caixa_operacao_filial (
  id_caixa_operacao BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  filial_cnpj VARCHAR(18),
  operacao_aberta_unica INT,
  status VARCHAR(24) NOT NULL,
  aberto_por VARCHAR(80) NOT NULL,
  aberto_em DATETIME NOT NULL,
  fechado_por VARCHAR(80),
  fechado_em DATETIME,
  total_esperado_dinheiro DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total_esperado_pix DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total_esperado_cartao DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total_esperado_outros DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total_conferido_dinheiro DECIMAL(12,2),
  total_conferido_pix DECIMAL(12,2),
  total_conferido_cartao DECIMAL(12,2),
  total_conferido_outros DECIMAL(12,2),
  total_diferenca DECIMAL(12,2),
  conferencia_confirmada BOOLEAN NOT NULL DEFAULT FALSE,
  justificativa_fechamento VARCHAR(500),
  observacao VARCHAR(500),
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_caixa_operacao),
  UNIQUE KEY uk_caixa_op_filial_aberta (empresa_id, filial_id, operacao_aberta_unica),
  INDEX idx_caixa_op_tenant_status (empresa_id, filial_id, status, aberto_em)
);

CREATE TABLE IF NOT EXISTS caixa_terminal (
  id_caixa_terminal BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  codigo VARCHAR(30) NOT NULL,
  nome VARCHAR(80) NOT NULL,
  status INT NOT NULL DEFAULT 1,
  criado_em DATETIME NOT NULL,
  PRIMARY KEY (id_caixa_terminal),
  UNIQUE KEY uk_caixa_terminal_filial_cod (empresa_id, filial_id, codigo),
  INDEX idx_caixa_terminal_tenant (empresa_id, filial_id, status)
);

DROP PROCEDURE IF EXISTS upgrade_v21_pdv_caixa_filial;
DELIMITER $$
CREATE PROCEDURE upgrade_v21_pdv_caixa_filial()
BEGIN
  -- 1. Filial CNPJ e identidade juridica
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'cnpj') THEN
    ALTER TABLE filial ADD COLUMN cnpj VARCHAR(18);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'razao_social') THEN
    ALTER TABLE filial ADD COLUMN razao_social VARCHAR(120);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'nome_fantasia') THEN
    ALTER TABLE filial ADD COLUMN nome_fantasia VARCHAR(120);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'inscricao_estadual') THEN
    ALTER TABLE filial ADD COLUMN inscricao_estadual VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'filial' AND column_name = 'matriz') THEN
    ALTER TABLE filial ADD COLUMN matriz BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'filial' AND index_name = 'uk_filial_empresa_cnpj') THEN
    ALTER TABLE filial ADD CONSTRAINT uk_filial_empresa_cnpj UNIQUE (empresa_id, cnpj);
  END IF;

  -- 2. Escopar unicidade de Cliente e Fornecedor por (empresa_id, filial_id)
  IF EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'cliente' AND index_name = 'uk_cliente_documento') THEN
    ALTER TABLE cliente DROP INDEX uk_cliente_documento;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'cliente' AND index_name = 'uk_cliente_tenant_doc') THEN
    ALTER TABLE cliente ADD CONSTRAINT uk_cliente_tenant_doc UNIQUE (empresa_id, filial_id, tipo_documento, cpf_cnpj);
  END IF;

  IF EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'fornecedor' AND index_name = 'uk_fornecedor_cnpj') THEN
    ALTER TABLE fornecedor DROP INDEX uk_fornecedor_cnpj;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'fornecedor' AND index_name = 'uk_fornecedor_tenant_cnpj') THEN
    ALTER TABLE fornecedor ADD CONSTRAINT uk_fornecedor_tenant_cnpj UNIQUE (empresa_id, filial_id, cnpj);
  END IF;

  -- 3. Venda e Venda_AUD
  ALTER TABLE venda MODIFY COLUMN observacao TEXT;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'observacao_entrega') THEN
    ALTER TABLE venda ADD COLUMN observacao_entrega TEXT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'observacao_financeira') THEN
    ALTER TABLE venda ADD COLUMN observacao_financeira TEXT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'valor_bruto') THEN
    ALTER TABLE venda ADD COLUMN valor_bruto DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'desconto_tipo') THEN
    ALTER TABLE venda ADD COLUMN desconto_tipo VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'desconto_percentual') THEN
    ALTER TABLE venda ADD COLUMN desconto_percentual DECIMAL(7,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'motivo_desconto') THEN
    ALTER TABLE venda ADD COLUMN motivo_desconto VARCHAR(255);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'valor_pago_parcial') THEN
    ALTER TABLE venda ADD COLUMN valor_pago_parcial DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'valor_saldo_pendente') THEN
    ALTER TABLE venda ADD COLUMN valor_saldo_pendente DECIMAL(12,2);
  END IF;

  ALTER TABLE venda_aud MODIFY COLUMN observacao TEXT;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'observacao_entrega') THEN
    ALTER TABLE venda_aud ADD COLUMN observacao_entrega TEXT;
    ALTER TABLE venda_aud ADD COLUMN observacao_financeira TEXT;
    ALTER TABLE venda_aud ADD COLUMN valor_bruto DECIMAL(12,2);
    ALTER TABLE venda_aud ADD COLUMN desconto_tipo VARCHAR(20);
    ALTER TABLE venda_aud ADD COLUMN desconto_percentual DECIMAL(7,4);
    ALTER TABLE venda_aud ADD COLUMN motivo_desconto VARCHAR(255);
    ALTER TABLE venda_aud ADD COLUMN valor_pago_parcial DECIMAL(12,2);
    ALTER TABLE venda_aud ADD COLUMN valor_saldo_pendente DECIMAL(12,2);
  END IF;

  -- Produto_Venda e Produto_Venda_AUD
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda' AND column_name = 'valor_bruto') THEN
    ALTER TABLE produto_venda ADD COLUMN valor_bruto DECIMAL(12,2);
    ALTER TABLE produto_venda ADD COLUMN desconto_tipo VARCHAR(20);
    ALTER TABLE produto_venda ADD COLUMN desconto_percentual DECIMAL(7,4);
    ALTER TABLE produto_venda ADD COLUMN desconto_valor DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda_aud' AND column_name = 'valor_bruto') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN valor_bruto DECIMAL(12,2);
    ALTER TABLE produto_venda_aud ADD COLUMN desconto_tipo VARCHAR(20);
    ALTER TABLE produto_venda_aud ADD COLUMN desconto_percentual DECIMAL(7,4);
    ALTER TABLE produto_venda_aud ADD COLUMN desconto_valor DECIMAL(12,2);
  END IF;

  -- 4. Metadados em formas_pagamento
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'gera_recebivel') THEN
    ALTER TABLE formas_pagamento ADD COLUMN gera_recebivel BOOLEAN NOT NULL DEFAULT FALSE;
    ALTER TABLE formas_pagamento ADD COLUMN baixa_automatica BOOLEAN NOT NULL DEFAULT TRUE;
    ALTER TABLE formas_pagamento ADD COLUMN permite_parcelamento BOOLEAN NOT NULL DEFAULT FALSE;
    ALTER TABLE formas_pagamento ADD COLUMN max_parcelas INT NOT NULL DEFAULT 1;
    ALTER TABLE formas_pagamento ADD COLUMN prazo_repasse_dias INT NOT NULL DEFAULT 0;
    ALTER TABLE formas_pagamento ADD COLUMN taxa_percentual_padrao DECIMAL(7,4) NOT NULL DEFAULT 0.0000;
    ALTER TABLE formas_pagamento ADD COLUMN aceita_troco BOOLEAN NOT NULL DEFAULT FALSE;
    ALTER TABLE formas_pagamento ADD COLUMN modalidade_padrao VARCHAR(30);
  END IF;

  -- 5. Pagamentos divididos multi-linha em venda_formas_pagamento
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND index_name = 'idx_vfp_venda') THEN
    CREATE INDEX idx_vfp_venda ON venda_formas_pagamento (venda_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND index_name = 'idx_vfp_forma') THEN
    CREATE INDEX idx_vfp_forma ON venda_formas_pagamento (forma_pagamento_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'id_venda_pagamento') THEN
    ALTER TABLE venda_formas_pagamento DROP PRIMARY KEY,
      ADD COLUMN id_venda_pagamento BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'ordem') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN ordem INT NOT NULL DEFAULT 1;
    ALTER TABLE venda_formas_pagamento ADD COLUMN status_pagamento VARCHAR(30) NOT NULL DEFAULT 'RECEBIDO';
    ALTER TABLE venda_formas_pagamento ADD COLUMN valor_troco DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE venda_formas_pagamento ADD COLUMN taxa_percentual DECIMAL(7,4) NOT NULL DEFAULT 0.0000;
    ALTER TABLE venda_formas_pagamento ADD COLUMN valor_taxa DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE venda_formas_pagamento ADD COLUMN valor_liquido DECIMAL(12,2);
    ALTER TABLE venda_formas_pagamento ADD COLUMN bandeira VARCHAR(40);
    ALTER TABLE venda_formas_pagamento ADD COLUMN codigo_autorizacao VARCHAR(80);
    ALTER TABLE venda_formas_pagamento ADD COLUMN nsu VARCHAR(80);
    ALTER TABLE venda_formas_pagamento ADD COLUMN data_vencimento DATE;
    ALTER TABLE venda_formas_pagamento ADD COLUMN registrado_por VARCHAR(80);
    ALTER TABLE venda_formas_pagamento ADD COLUMN registrado_em DATETIME;
    ALTER TABLE venda_formas_pagamento ADD COLUMN observacao VARCHAR(255);
  END IF;

  -- 6. Conta_Receber e Conta_Receber_AUD
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'conta_receber' AND column_name = 'venda_pagamento_id') THEN
    ALTER TABLE conta_receber ADD COLUMN venda_pagamento_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'conta_receber_aud' AND column_name = 'venda_pagamento_id') THEN
    ALTER TABLE conta_receber_aud ADD COLUMN venda_pagamento_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'conta_receber' AND index_name = 'idx_cr_venda_pagamento') THEN
    CREATE INDEX idx_cr_venda_pagamento ON conta_receber (venda_pagamento_id);
  END IF;

  -- 7. Caixa_Sessao e Caixa_Movimentacao
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'operacao_filial_id') THEN
    ALTER TABLE caixa_sessao ADD COLUMN operacao_filial_id BIGINT;
    ALTER TABLE caixa_sessao ADD COLUMN terminal_id BIGINT;
    ALTER TABLE caixa_sessao ADD COLUMN terminal_nome VARCHAR(80);
    ALTER TABLE caixa_sessao ADD COLUMN aberto_por VARCHAR(80);
    ALTER TABLE caixa_sessao ADD COLUMN fechado_por VARCHAR(80);
    ALTER TABLE caixa_sessao ADD COLUMN valor_troco_inicial DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE caixa_sessao ADD COLUMN total_vendas_dinheiro DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE caixa_sessao ADD COLUMN total_vendas_pix DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE caixa_sessao ADD COLUMN total_vendas_cartao DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE caixa_sessao ADD COLUMN total_vendas_outros DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE caixa_sessao ADD COLUMN total_estornos DECIMAL(12,2) NOT NULL DEFAULT 0.00;
    ALTER TABLE caixa_sessao ADD COLUMN conferido_dinheiro DECIMAL(12,2);
    ALTER TABLE caixa_sessao ADD COLUMN conferido_pix DECIMAL(12,2);
    ALTER TABLE caixa_sessao ADD COLUMN conferido_cartao DECIMAL(12,2);
    ALTER TABLE caixa_sessao ADD COLUMN conferido_outros DECIMAL(12,2);
    ALTER TABLE caixa_sessao ADD COLUMN conferencia_confirmada BOOLEAN NOT NULL DEFAULT FALSE;
    ALTER TABLE caixa_sessao ADD COLUMN justificativa_fechamento VARCHAR(500);
    ALTER TABLE caixa_sessao ADD COLUMN observacao_abertura VARCHAR(255);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND index_name = 'uk_caixa_terminal_aberto') THEN
    ALTER TABLE caixa_sessao ADD CONSTRAINT uk_caixa_terminal_aberto UNIQUE (terminal_id, caixa_aberto_unico);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND index_name = 'idx_caixa_sessao_operacao') THEN
    CREATE INDEX idx_caixa_sessao_operacao ON caixa_sessao (operacao_filial_id, status);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_movimentacao' AND column_name = 'empresa_id') THEN
    ALTER TABLE caixa_movimentacao ADD COLUMN empresa_id BIGINT;
    ALTER TABLE caixa_movimentacao ADD COLUMN filial_id BIGINT;
    ALTER TABLE caixa_movimentacao ADD COLUMN forma_pagamento_id BIGINT;
    ALTER TABLE caixa_movimentacao ADD COLUMN operador_login VARCHAR(80);
  END IF;

  -- 8. Contexto de filial no refresh token (preserva troca de filial no refresh)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'refresh_token' AND column_name = 'filial_id') THEN
    ALTER TABLE refresh_token ADD COLUMN filial_id BIGINT;
  END IF;
END$$
DELIMITER ;

CALL upgrade_v21_pdv_caixa_filial();
DROP PROCEDURE IF EXISTS upgrade_v21_pdv_caixa_filial;

UPDATE venda
   SET valor_bruto = valor_total + COALESCE(desconto, 0)
 WHERE valor_bruto IS NULL;

UPDATE produto_venda
   SET valor_bruto = COALESCE(preco_total, preco_unitario * quantidade)
 WHERE valor_bruto IS NULL;

UPDATE formas_pagamento
   SET modalidade_padrao = CASE
       WHEN UPPER(nome) LIKE '%DINHEIRO%' OR tipo_pagamento = 1 THEN 'DINHEIRO'
       WHEN UPPER(nome) LIKE '%PIX%' OR tipo_pagamento = 2 THEN 'PIX'
       WHEN UPPER(nome) LIKE '%DEBITO%' OR UPPER(nome) LIKE '%DÉBITO%' THEN 'CARTAO_DEBITO'
       WHEN UPPER(nome) LIKE '%CREDITO%LOJA%' OR UPPER(nome) LIKE '%VALE%' OR tipo_pagamento = 4 THEN 'CREDITO_VALE'
       WHEN UPPER(nome) LIKE '%CREDIARIO%' OR UPPER(nome) LIKE '%PRAZO%' OR UPPER(nome) LIKE '%BOLETO%' THEN 'CREDIARIO'
       WHEN UPPER(nome) LIKE '%CART%' OR tipo_pagamento = 3 THEN 'CARTAO_CREDITO'
       ELSE 'DIRETO'
   END
 WHERE modalidade_padrao IS NULL;

UPDATE formas_pagamento
   SET aceita_troco = CASE WHEN modalidade_padrao = 'DINHEIRO' THEN 1 ELSE 0 END,
       gera_recebivel = CASE WHEN modalidade_padrao IN ('CARTAO_CREDITO', 'CARTAO_DEBITO', 'CREDIARIO') THEN 1 ELSE 0 END,
       baixa_automatica = CASE WHEN modalidade_padrao IN ('DINHEIRO', 'PIX', 'CREDITO_VALE', 'DIRETO') THEN 1 ELSE 0 END,
       permite_parcelamento = CASE WHEN modalidade_padrao IN ('CARTAO_CREDITO', 'CREDIARIO') THEN 1 ELSE 0 END,
       max_parcelas = CASE WHEN modalidade_padrao IN ('CARTAO_CREDITO', 'CREDIARIO') THEN 12 ELSE 1 END,
       prazo_repasse_dias = CASE
           WHEN modalidade_padrao = 'CARTAO_DEBITO' THEN 1
           WHEN modalidade_padrao = 'CARTAO_CREDITO' THEN 30
           WHEN modalidade_padrao = 'CREDIARIO' THEN 30
           ELSE 0
       END;

UPDATE caixa_sessao
   SET total_vendas_dinheiro = COALESCE(total_vendas, 0.00)
 WHERE total_vendas_dinheiro = 0.00 AND total_vendas > 0;
