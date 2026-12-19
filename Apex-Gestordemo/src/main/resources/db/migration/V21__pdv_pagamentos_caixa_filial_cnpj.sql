-- ============================================================================
-- V21: Multi-Filial CNPJ, Caixa Hierarquico, Descontos, Observacoes de Venda,
--      Pagamentos Divididos/Parciais e Isolamento Multi-Tenant/Filial (PROMPT 01)
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Identidade juridica (CNPJ) na Filial e vinculo Usuario <-> Filial
ALTER TABLE filial ADD COLUMN IF NOT EXISTS cnpj VARCHAR(18);
ALTER TABLE filial ADD COLUMN IF NOT EXISTS razao_social VARCHAR(120);
ALTER TABLE filial ADD COLUMN IF NOT EXISTS nome_fantasia VARCHAR(120);
ALTER TABLE filial ADD COLUMN IF NOT EXISTS inscricao_estadual VARCHAR(20);
ALTER TABLE filial ADD COLUMN IF NOT EXISTS matriz BOOLEAN NOT NULL DEFAULT FALSE;
CREATE UNIQUE INDEX IF NOT EXISTS uk_filial_empresa_cnpj ON filial (empresa_id, cnpj);

CREATE TABLE IF NOT EXISTS usuario_filial (
  id_usuario_filial BIGINT PRIMARY KEY AUTO_INCREMENT,
  usuario_id BIGINT NOT NULL,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_em DATETIME NOT NULL,
  CONSTRAINT uk_usuario_filial UNIQUE (usuario_id, filial_id),
  INDEX idx_usuario_filial_tenant (empresa_id, filial_id, ativo)
);

-- 2. Escopar unicidade de Cliente e Fornecedor por (empresa_id, filial_id)
ALTER TABLE cliente DROP CONSTRAINT IF EXISTS uk_cliente_documento;
CREATE UNIQUE INDEX IF NOT EXISTS uk_cliente_tenant_doc
  ON cliente (empresa_id, filial_id, tipo_documento, cpf_cnpj);

ALTER TABLE fornecedor DROP CONSTRAINT IF EXISTS uk_fornecedor_cnpj;
CREATE UNIQUE INDEX IF NOT EXISTS uk_fornecedor_tenant_cnpj
  ON fornecedor (empresa_id, filial_id, cnpj);

-- 3. Venda e Produto_Venda (+ tabelas _aud Envers): observacoes por venda, descontos %/R$, saldo parcial
ALTER TABLE venda ALTER COLUMN observacao TEXT;
ALTER TABLE venda ADD COLUMN IF NOT EXISTS observacao_entrega TEXT;
ALTER TABLE venda ADD COLUMN IF NOT EXISTS observacao_financeira TEXT;
ALTER TABLE venda ADD COLUMN IF NOT EXISTS valor_bruto DECIMAL(12,2);
ALTER TABLE venda ADD COLUMN IF NOT EXISTS desconto_tipo VARCHAR(20);
ALTER TABLE venda ADD COLUMN IF NOT EXISTS desconto_percentual DECIMAL(7,4);
ALTER TABLE venda ADD COLUMN IF NOT EXISTS motivo_desconto VARCHAR(255);
ALTER TABLE venda ADD COLUMN IF NOT EXISTS valor_pago_parcial DECIMAL(12,2);
ALTER TABLE venda ADD COLUMN IF NOT EXISTS valor_saldo_pendente DECIMAL(12,2);

ALTER TABLE venda_aud ALTER COLUMN observacao TEXT;
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS observacao_entrega TEXT;
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS observacao_financeira TEXT;
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS valor_bruto DECIMAL(12,2);
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS desconto_tipo VARCHAR(20);
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS desconto_percentual DECIMAL(7,4);
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS motivo_desconto VARCHAR(255);
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS valor_pago_parcial DECIMAL(12,2);
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS valor_saldo_pendente DECIMAL(12,2);

UPDATE venda
   SET valor_bruto = valor_total + COALESCE(desconto, 0)
 WHERE valor_bruto IS NULL;

ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS valor_bruto DECIMAL(12,2);
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS desconto_tipo VARCHAR(20);
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS desconto_percentual DECIMAL(7,4);
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS desconto_valor DECIMAL(12,2);

ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS valor_bruto DECIMAL(12,2);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS desconto_tipo VARCHAR(20);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS desconto_percentual DECIMAL(7,4);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS desconto_valor DECIMAL(12,2);

UPDATE produto_venda
   SET valor_bruto = COALESCE(preco_total, preco_unitario * quantidade)
 WHERE valor_bruto IS NULL;

-- 4. Metadados de liquidacao em formas_pagamento
ALTER TABLE formas_pagamento ADD COLUMN IF NOT EXISTS gera_recebivel BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE formas_pagamento ADD COLUMN IF NOT EXISTS baixa_automatica BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE formas_pagamento ADD COLUMN IF NOT EXISTS permite_parcelamento BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE formas_pagamento ADD COLUMN IF NOT EXISTS max_parcelas INT NOT NULL DEFAULT 1;
ALTER TABLE formas_pagamento ADD COLUMN IF NOT EXISTS prazo_repasse_dias INT NOT NULL DEFAULT 0;
ALTER TABLE formas_pagamento ADD COLUMN IF NOT EXISTS taxa_percentual_padrao DECIMAL(7,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE formas_pagamento ADD COLUMN IF NOT EXISTS aceita_troco BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE formas_pagamento ADD COLUMN IF NOT EXISTS modalidade_padrao VARCHAR(30);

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
   SET aceita_troco = CASE WHEN modalidade_padrao = 'DINHEIRO' THEN TRUE ELSE FALSE END,
       gera_recebivel = CASE WHEN modalidade_padrao IN ('CARTAO_CREDITO', 'CARTAO_DEBITO', 'CREDIARIO') THEN TRUE ELSE FALSE END,
       baixa_automatica = CASE WHEN modalidade_padrao IN ('DINHEIRO', 'PIX', 'CREDITO_VALE', 'DIRETO') THEN TRUE ELSE FALSE END,
       permite_parcelamento = CASE WHEN modalidade_padrao IN ('CARTAO_CREDITO', 'CREDIARIO') THEN TRUE ELSE FALSE END,
       max_parcelas = CASE WHEN modalidade_padrao IN ('CARTAO_CREDITO', 'CREDIARIO') THEN 12 ELSE 1 END,
       prazo_repasse_dias = CASE
           WHEN modalidade_padrao = 'CARTAO_DEBITO' THEN 1
           WHEN modalidade_padrao = 'CARTAO_CREDITO' THEN 30
           WHEN modalidade_padrao = 'CREDIARIO' THEN 30
           ELSE 0
       END;

-- 5. Pagamentos divididos multi-linha em venda_formas_pagamento (PK substituta)
CREATE INDEX IF NOT EXISTS idx_vfp_venda ON venda_formas_pagamento (venda_id);
CREATE INDEX IF NOT EXISTS idx_vfp_forma ON venda_formas_pagamento (forma_pagamento_id);
ALTER TABLE venda_formas_pagamento DROP PRIMARY KEY;
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS id_venda_pagamento BIGINT AUTO_INCREMENT PRIMARY KEY;
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS ordem INT NOT NULL DEFAULT 1;
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS status_pagamento VARCHAR(30) NOT NULL DEFAULT 'RECEBIDO';
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS valor_troco DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS taxa_percentual DECIMAL(7,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS valor_taxa DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS valor_liquido DECIMAL(12,2);
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS bandeira VARCHAR(40);
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS codigo_autorizacao VARCHAR(80);
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS nsu VARCHAR(80);
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS data_vencimento DATE;
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS registrado_por VARCHAR(80);
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS registrado_em DATETIME;
ALTER TABLE venda_formas_pagamento ADD COLUMN IF NOT EXISTS observacao VARCHAR(255);

-- 6. Vinculo Conta_Receber -> venda_formas_pagamento (+ Envers _aud)
ALTER TABLE conta_receber ADD COLUMN IF NOT EXISTS venda_pagamento_id BIGINT;
ALTER TABLE conta_receber_aud ADD COLUMN IF NOT EXISTS venda_pagamento_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_cr_venda_pagamento ON conta_receber (venda_pagamento_id);

-- 7. Controle Hierarquico de Caixa: Operacao da Filial, Terminais e Sessoes/Movimentacoes
CREATE TABLE IF NOT EXISTS caixa_operacao_filial (
  id_caixa_operacao BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_caixa_op_filial_aberta UNIQUE (empresa_id, filial_id, operacao_aberta_unica),
  INDEX idx_caixa_op_tenant_status (empresa_id, filial_id, status, aberto_em)
);

CREATE TABLE IF NOT EXISTS caixa_terminal (
  id_caixa_terminal BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  codigo VARCHAR(30) NOT NULL,
  nome VARCHAR(80) NOT NULL,
  status INT NOT NULL DEFAULT 1,
  criado_em DATETIME NOT NULL,
  CONSTRAINT uk_caixa_terminal_filial_cod UNIQUE (empresa_id, filial_id, codigo),
  INDEX idx_caixa_terminal_tenant (empresa_id, filial_id, status)
);

ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS operacao_filial_id BIGINT;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS terminal_id BIGINT;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS terminal_nome VARCHAR(80);
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS aberto_por VARCHAR(80);
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS fechado_por VARCHAR(80);
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS valor_troco_inicial DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS total_vendas_dinheiro DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS total_vendas_pix DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS total_vendas_cartao DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS total_vendas_outros DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS total_estornos DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS conferido_dinheiro DECIMAL(12,2);
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS conferido_pix DECIMAL(12,2);
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS conferido_cartao DECIMAL(12,2);
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS conferido_outros DECIMAL(12,2);
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS conferencia_confirmada BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS justificativa_fechamento VARCHAR(500);
ALTER TABLE caixa_sessao ADD COLUMN IF NOT EXISTS observacao_abertura VARCHAR(255);
CREATE UNIQUE INDEX IF NOT EXISTS uk_caixa_terminal_aberto ON caixa_sessao (terminal_id, caixa_aberto_unico);
CREATE INDEX IF NOT EXISTS idx_caixa_sessao_operacao ON caixa_sessao (operacao_filial_id, status);

UPDATE caixa_sessao
   SET total_vendas_dinheiro = COALESCE(total_vendas, 0.00)
 WHERE total_vendas_dinheiro = 0.00 AND total_vendas > 0;

ALTER TABLE caixa_movimentacao ADD COLUMN IF NOT EXISTS empresa_id BIGINT;
ALTER TABLE caixa_movimentacao ADD COLUMN IF NOT EXISTS filial_id BIGINT;
ALTER TABLE caixa_movimentacao ADD COLUMN IF NOT EXISTS forma_pagamento_id BIGINT;
ALTER TABLE caixa_movimentacao ADD COLUMN IF NOT EXISTS operador_login VARCHAR(80);

-- 8. Contexto de filial no refresh token (preserva troca de filial no refresh)
ALTER TABLE refresh_token ADD COLUMN IF NOT EXISTS filial_id BIGINT;
