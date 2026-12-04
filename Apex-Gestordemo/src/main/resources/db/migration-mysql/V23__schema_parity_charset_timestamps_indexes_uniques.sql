-- ============================================================================
-- V23: Reconciliacao Por-Coluna V9-V22, Alinhamento codigo_barras VARCHAR(32),
--      V19 TIMESTAMP -> DATETIME, Engine/Charset utf8mb4_unicode_ci,
--      Tabelas Envers (_aud), 22 Indices e 5 Uniques
-- Dialeto: MySQL 8.4+
-- ============================================================================

-- 1. Reconciliacao idempotente POR COLUNA (sem sentinelas unicas)
DROP PROCEDURE IF EXISTS reconcile_v23_columns;
DELIMITER $$
CREATE PROCEDURE reconcile_v23_columns()
BEGIN
  -- produtos (V9/V10/V11/V22)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'descricao') THEN
    ALTER TABLE produtos ADD COLUMN descricao VARCHAR(160);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'custo') THEN
    ALTER TABLE produtos ADD COLUMN custo DECIMAL(10,2) NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'codigo_barras') THEN
    ALTER TABLE produtos ADD COLUMN codigo_barras VARCHAR(32);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'codigo_interno') THEN
    ALTER TABLE produtos ADD COLUMN codigo_interno VARCHAR(40);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'codigo_original') THEN
    ALTER TABLE produtos ADD COLUMN codigo_original VARCHAR(60);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'marca') THEN
    ALTER TABLE produtos ADD COLUMN marca VARCHAR(45);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'grupo') THEN
    ALTER TABLE produtos ADD COLUMN grupo VARCHAR(60);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'subgrupo') THEN
    ALTER TABLE produtos ADD COLUMN subgrupo VARCHAR(60);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'unidade_medida') THEN
    ALTER TABLE produtos ADD COLUMN unidade_medida VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'embalagem') THEN
    ALTER TABLE produtos ADD COLUMN embalagem VARCHAR(40);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'data_aquisicao') THEN
    ALTER TABLE produtos ADD COLUMN data_aquisicao DATETIME;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'quantidade_estoque') THEN
    ALTER TABLE produtos ADD COLUMN quantidade_estoque INT NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'estoque_minimo') THEN
    ALTER TABLE produtos ADD COLUMN estoque_minimo INT NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'valor_venda') THEN
    ALTER TABLE produtos ADD COLUMN valor_venda DECIMAL(10,2) NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'margem') THEN
    ALTER TABLE produtos ADD COLUMN margem DECIMAL(10,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'localizacao') THEN
    ALTER TABLE produtos ADD COLUMN localizacao VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'situacao_fiscal') THEN
    ALTER TABLE produtos ADD COLUMN situacao_fiscal VARCHAR(60);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'ncm') THEN
    ALTER TABLE produtos ADD COLUMN ncm VARCHAR(12);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'cfop') THEN
    ALTER TABLE produtos ADD COLUMN cfop VARCHAR(12);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'icms') THEN
    ALTER TABLE produtos ADD COLUMN icms DECIMAL(7,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'ipi') THEN
    ALTER TABLE produtos ADD COLUMN ipi DECIMAL(7,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'pis') THEN
    ALTER TABLE produtos ADD COLUMN pis DECIMAL(7,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'cofins') THEN
    ALTER TABLE produtos ADD COLUMN cofins DECIMAL(7,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'observacoes') THEN
    ALTER TABLE produtos ADD COLUMN observacoes VARCHAR(500);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'status') THEN
    ALTER TABLE produtos ADD COLUMN status INT NOT NULL DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'version') THEN
    ALTER TABLE produtos ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'fornecedor_id') THEN
    ALTER TABLE produtos ADD COLUMN fornecedor_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND column_name = 'categoria_id') THEN
    ALTER TABLE produtos ADD COLUMN categoria_id BIGINT;
  END IF;

  -- endereco (V9)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'estado') THEN
    ALTER TABLE endereco ADD COLUMN estado VARCHAR(45);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'cidade') THEN
    ALTER TABLE endereco ADD COLUMN cidade VARCHAR(45);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'bairro') THEN
    ALTER TABLE endereco ADD COLUMN bairro VARCHAR(100);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'logradouro') THEN
    ALTER TABLE endereco ADD COLUMN logradouro VARCHAR(100);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'uf') THEN
    ALTER TABLE endereco ADD COLUMN uf VARCHAR(2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'numero') THEN
    ALTER TABLE endereco ADD COLUMN numero VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'endereco' AND column_name = 'complemento') THEN
    ALTER TABLE endereco ADD COLUMN complemento VARCHAR(100);
  END IF;

  -- venda (V12)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'status') THEN
    ALTER TABLE venda ADD COLUMN status INT NOT NULL DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'valor_total') THEN
    ALTER TABLE venda ADD COLUMN valor_total DECIMAL(10,2) NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'desconto') THEN
    ALTER TABLE venda ADD COLUMN desconto DECIMAL(10,2) NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'observacao') THEN
    ALTER TABLE venda ADD COLUMN observacao TEXT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda' AND column_name = 'data_venda') THEN
    ALTER TABLE venda ADD COLUMN data_venda DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
  END IF;

  -- venda_aud (V21)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'observacao_entrega') THEN
    ALTER TABLE venda_aud ADD COLUMN observacao_entrega TEXT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'observacao_financeira') THEN
    ALTER TABLE venda_aud ADD COLUMN observacao_financeira TEXT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'valor_bruto') THEN
    ALTER TABLE venda_aud ADD COLUMN valor_bruto DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'desconto_tipo') THEN
    ALTER TABLE venda_aud ADD COLUMN desconto_tipo VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'desconto_percentual') THEN
    ALTER TABLE venda_aud ADD COLUMN desconto_percentual DECIMAL(7,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'motivo_desconto') THEN
    ALTER TABLE venda_aud ADD COLUMN motivo_desconto VARCHAR(255);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'valor_pago_parcial') THEN
    ALTER TABLE venda_aud ADD COLUMN valor_pago_parcial DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_aud' AND column_name = 'valor_saldo_pendente') THEN
    ALTER TABLE venda_aud ADD COLUMN valor_saldo_pendente DECIMAL(12,2);
  END IF;

  -- produto_venda e produto_venda_aud (V21)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda' AND column_name = 'valor_bruto') THEN
    ALTER TABLE produto_venda ADD COLUMN valor_bruto DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda' AND column_name = 'desconto_tipo') THEN
    ALTER TABLE produto_venda ADD COLUMN desconto_tipo VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda' AND column_name = 'desconto_percentual') THEN
    ALTER TABLE produto_venda ADD COLUMN desconto_percentual DECIMAL(7,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda' AND column_name = 'desconto_valor') THEN
    ALTER TABLE produto_venda ADD COLUMN desconto_valor DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda_aud' AND column_name = 'valor_bruto') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN valor_bruto DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda_aud' AND column_name = 'desconto_tipo') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN desconto_tipo VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda_aud' AND column_name = 'desconto_percentual') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN desconto_percentual DECIMAL(7,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'produto_venda_aud' AND column_name = 'desconto_valor') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN desconto_valor DECIMAL(12,2);
  END IF;

  -- formas_pagamento (V21)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'gera_recebivel') THEN
    ALTER TABLE formas_pagamento ADD COLUMN gera_recebivel BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'baixa_automatica') THEN
    ALTER TABLE formas_pagamento ADD COLUMN baixa_automatica BOOLEAN NOT NULL DEFAULT TRUE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'permite_parcelamento') THEN
    ALTER TABLE formas_pagamento ADD COLUMN permite_parcelamento BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'max_parcelas') THEN
    ALTER TABLE formas_pagamento ADD COLUMN max_parcelas INT NOT NULL DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'prazo_repasse_dias') THEN
    ALTER TABLE formas_pagamento ADD COLUMN prazo_repasse_dias INT NOT NULL DEFAULT 0;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'taxa_percentual_padrao') THEN
    ALTER TABLE formas_pagamento ADD COLUMN taxa_percentual_padrao DECIMAL(7,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'aceita_troco') THEN
    ALTER TABLE formas_pagamento ADD COLUMN aceita_troco BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'formas_pagamento' AND column_name = 'modalidade_padrao') THEN
    ALTER TABLE formas_pagamento ADD COLUMN modalidade_padrao VARCHAR(30);
  END IF;

  -- venda_formas_pagamento (V9/V21)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'valor_pago') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN valor_pago DECIMAL(10,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'numero_parcelas') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN numero_parcelas INT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'credito_id') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN credito_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'id_venda_pagamento') THEN
    ALTER TABLE venda_formas_pagamento DROP PRIMARY KEY,
      ADD COLUMN id_venda_pagamento BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'ordem') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN ordem INT NOT NULL DEFAULT 1;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'status_pagamento') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN status_pagamento VARCHAR(30) NOT NULL DEFAULT 'RECEBIDO';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'valor_troco') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN valor_troco DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'taxa_percentual') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN taxa_percentual DECIMAL(7,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'valor_taxa') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN valor_taxa DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'valor_liquido') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN valor_liquido DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'bandeira') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN bandeira VARCHAR(40);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'codigo_autorizacao') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN codigo_autorizacao VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'nsu') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN nsu VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'data_vencimento') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN data_vencimento DATE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'registrado_por') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN registrado_por VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'registrado_em') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN registrado_em DATETIME;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND column_name = 'observacao') THEN
    ALTER TABLE venda_formas_pagamento ADD COLUMN observacao VARCHAR(255);
  END IF;

  -- caixa_sessao (V21)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'operacao_filial_id') THEN
    ALTER TABLE caixa_sessao ADD COLUMN operacao_filial_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'terminal_id') THEN
    ALTER TABLE caixa_sessao ADD COLUMN terminal_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'terminal_nome') THEN
    ALTER TABLE caixa_sessao ADD COLUMN terminal_nome VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'aberto_por') THEN
    ALTER TABLE caixa_sessao ADD COLUMN aberto_por VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'fechado_por') THEN
    ALTER TABLE caixa_sessao ADD COLUMN fechado_por VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'valor_troco_inicial') THEN
    ALTER TABLE caixa_sessao ADD COLUMN valor_troco_inicial DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'total_vendas_dinheiro') THEN
    ALTER TABLE caixa_sessao ADD COLUMN total_vendas_dinheiro DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'total_vendas_pix') THEN
    ALTER TABLE caixa_sessao ADD COLUMN total_vendas_pix DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'total_vendas_cartao') THEN
    ALTER TABLE caixa_sessao ADD COLUMN total_vendas_cartao DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'total_vendas_outros') THEN
    ALTER TABLE caixa_sessao ADD COLUMN total_vendas_outros DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'total_estornos') THEN
    ALTER TABLE caixa_sessao ADD COLUMN total_estornos DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'conferido_dinheiro') THEN
    ALTER TABLE caixa_sessao ADD COLUMN conferido_dinheiro DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'conferido_pix') THEN
    ALTER TABLE caixa_sessao ADD COLUMN conferido_pix DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'conferido_cartao') THEN
    ALTER TABLE caixa_sessao ADD COLUMN conferido_cartao DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'conferido_outros') THEN
    ALTER TABLE caixa_sessao ADD COLUMN conferido_outros DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'conferencia_confirmada') THEN
    ALTER TABLE caixa_sessao ADD COLUMN conferencia_confirmada BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'justificativa_fechamento') THEN
    ALTER TABLE caixa_sessao ADD COLUMN justificativa_fechamento VARCHAR(500);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_sessao' AND column_name = 'observacao_abertura') THEN
    ALTER TABLE caixa_sessao ADD COLUMN observacao_abertura VARCHAR(255);
  END IF;

  -- caixa_movimentacao (V21)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_movimentacao' AND column_name = 'empresa_id') THEN
    ALTER TABLE caixa_movimentacao ADD COLUMN empresa_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_movimentacao' AND column_name = 'filial_id') THEN
    ALTER TABLE caixa_movimentacao ADD COLUMN filial_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_movimentacao' AND column_name = 'forma_pagamento_id') THEN
    ALTER TABLE caixa_movimentacao ADD COLUMN forma_pagamento_id BIGINT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'caixa_movimentacao' AND column_name = 'operador_login') THEN
    ALTER TABLE caixa_movimentacao ADD COLUMN operador_login VARCHAR(80);
  END IF;

  -- nota_fiscal_entrada (V22)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'chave_acesso') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN chave_acesso VARCHAR(44);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'xml_hash_sha256') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN xml_hash_sha256 VARCHAR(64);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'xml_original') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN xml_original LONGTEXT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'cnpj_emitente') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN cnpj_emitente VARCHAR(18);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'cnpj_destinatario') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN cnpj_destinatario VARCHAR(18);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'natureza_operacao') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN natureza_operacao VARCHAR(120);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'modelo') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN modelo VARCHAR(10);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'valor_produtos') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_produtos DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'valor_frete') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_frete DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'valor_seguro') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_seguro DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'valor_desconto') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_desconto DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'outras_despesas') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN outras_despesas DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'valor_ipi') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_ipi DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'valor_icms_st') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN valor_icms_st DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'status_importacao') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN status_importacao VARCHAR(30) NOT NULL DEFAULT 'EFETIVADA';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'sefaz_verificada') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN sefaz_verificada BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'usuario_importacao') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN usuario_importacao VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'usuario_efetivacao') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN usuario_efetivacao VARCHAR(80);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND column_name = 'observacoes') THEN
    ALTER TABLE nota_fiscal_entrada ADD COLUMN observacoes VARCHAR(500);
  END IF;

  -- item_nota_fiscal (V22)
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'numero_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN numero_item INT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'codigo_fornecedor') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN codigo_fornecedor VARCHAR(60);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'descricao_xml') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN descricao_xml VARCHAR(160);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'ean_xml') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN ean_xml VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'ncm') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN ncm VARCHAR(12);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'cfop') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN cfop VARCHAR(12);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'unidade_comercial') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN unidade_comercial VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'quantidade_comercial') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN quantidade_comercial DECIMAL(14,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'valor_unitario_comercial') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_unitario_comercial DECIMAL(14,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'unidade_tributavel') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN unidade_tributavel VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'quantidade_tributavel') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN quantidade_tributavel DECIMAL(14,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'unidade_estoque') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN unidade_estoque VARCHAR(20);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'fator_conversao') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN fator_conversao DECIMAL(14,4) NOT NULL DEFAULT 1.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'quantidade_estoque_efetivada') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN quantidade_estoque_efetivada INT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'valor_produtos_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_produtos_item DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'valor_desconto_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_desconto_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'valor_frete_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_frete_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'valor_seguro_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_seguro_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'valor_outros_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_outros_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'valor_ipi_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_ipi_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'valor_icms_st_item') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN valor_icms_st_item DECIMAL(12,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'custo_aquisicao_total') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN custo_aquisicao_total DECIMAL(12,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'custo_unitario_efetivo') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN custo_unitario_efetivo DECIMAL(14,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'nivel_reconhecimento') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN nivel_reconhecimento VARCHAR(30);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND column_name = 'produto_criado_na_entrada') THEN
    ALTER TABLE item_nota_fiscal ADD COLUMN produto_criado_na_entrada BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
END $$
DELIMITER ;

CALL reconcile_v23_columns();
DROP PROCEDURE IF EXISTS reconcile_v23_columns;

-- 2. Backfill seguro e alinhamento NOT NULL + codigo_barras VARCHAR(32)
UPDATE produtos SET codigo_barras = NULL WHERE codigo_barras IS NOT NULL AND TRIM(codigo_barras) = '';
UPDATE produtos SET codigo_interno = NULL WHERE codigo_interno IS NOT NULL AND TRIM(codigo_interno) = '';
UPDATE venda SET idempotency_key = NULL WHERE idempotency_key IS NOT NULL AND TRIM(idempotency_key) = '';
UPDATE venda SET recebimento_idempotency_key = NULL WHERE recebimento_idempotency_key IS NOT NULL AND TRIM(recebimento_idempotency_key) = '';
UPDATE movimentacao_financeira SET idempotency_key = NULL WHERE idempotency_key IS NOT NULL AND TRIM(idempotency_key) = '';

UPDATE produtos SET descricao = 'Produto sem descricao' WHERE descricao IS NULL;
UPDATE produtos SET custo = 0 WHERE custo IS NULL;
UPDATE produtos SET quantidade_estoque = 0 WHERE quantidade_estoque IS NULL;
UPDATE produtos SET estoque_minimo = 0 WHERE estoque_minimo IS NULL;
UPDATE produtos SET valor_venda = 0 WHERE valor_venda IS NULL;
UPDATE produtos SET status = 1 WHERE status IS NULL;
UPDATE produtos SET version = 0 WHERE version IS NULL;

ALTER TABLE produtos
  MODIFY COLUMN descricao VARCHAR(160) NOT NULL,
  MODIFY COLUMN custo DECIMAL(10,2) NOT NULL DEFAULT 0,
  MODIFY COLUMN codigo_barras VARCHAR(32),
  MODIFY COLUMN quantidade_estoque INT NOT NULL DEFAULT 0,
  MODIFY COLUMN estoque_minimo INT NOT NULL DEFAULT 0,
  MODIFY COLUMN valor_venda DECIMAL(10,2) NOT NULL DEFAULT 0,
  MODIFY COLUMN status INT NOT NULL DEFAULT 1,
  MODIFY COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE produtos_aud
  MODIFY COLUMN codigo_barras VARCHAR(32);

-- 3. Converter todas as 24 colunas TIMESTAMP da V19 para DATETIME
ALTER TABLE forecast_planejamento
  MODIFY COLUMN criado_em DATETIME NOT NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;
ALTER TABLE forecast_planejamento_aud
  MODIFY COLUMN criado_em DATETIME NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;

ALTER TABLE forecast_versao
  MODIFY COLUMN gerado_em DATETIME NOT NULL,
  MODIFY COLUMN publicado_em DATETIME NULL,
  MODIFY COLUMN criado_em DATETIME NOT NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;
ALTER TABLE forecast_versao_aud
  MODIFY COLUMN gerado_em DATETIME NULL,
  MODIFY COLUMN publicado_em DATETIME NULL,
  MODIFY COLUMN criado_em DATETIME NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;

ALTER TABLE forecast_premissa
  MODIFY COLUMN criado_em DATETIME NOT NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;
ALTER TABLE forecast_premissa_aud
  MODIFY COLUMN criado_em DATETIME NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;

ALTER TABLE forecast_linha_dre_mensal
  MODIFY COLUMN criado_em DATETIME NOT NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;
ALTER TABLE forecast_linha_dre_mensal_aud
  MODIFY COLUMN criado_em DATETIME NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;

ALTER TABLE forecast_fluxo_ncg_mensal
  MODIFY COLUMN criado_em DATETIME NOT NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;
ALTER TABLE forecast_fluxo_ncg_mensal_aud
  MODIFY COLUMN criado_em DATETIME NULL,
  MODIFY COLUMN atualizado_em DATETIME NULL;

-- 4. Padronizar ENGINE=InnoDB e CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci em todas as tabelas
DROP PROCEDURE IF EXISTS standardize_v23_charset;
DELIMITER $$
CREATE PROCEDURE standardize_v23_charset()
BEGIN
  DECLARE done INT DEFAULT FALSE;
  DECLARE v_table VARCHAR(128);
  DECLARE cur CURSOR FOR
    SELECT TABLE_NAME
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_TYPE = 'BASE TABLE'
      AND TABLE_NAME <> 'flyway_schema_history';
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = TRUE;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    SET FOREIGN_KEY_CHECKS = 1;
    RESIGNAL;
  END;

  SET FOREIGN_KEY_CHECKS = 0;
  OPEN cur;
  read_loop: LOOP
    FETCH cur INTO v_table;
    IF done THEN
      LEAVE read_loop;
    END IF;
    SET @sql = CONCAT('ALTER TABLE `', v_table, '` ENGINE=InnoDB, CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci');
    PREPARE stmt FROM @sql;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END LOOP;
  CLOSE cur;
  SET FOREIGN_KEY_CHECKS = 1;
END $$
DELIMITER ;

CALL standardize_v23_charset();
DROP PROCEDURE IF EXISTS standardize_v23_charset;

-- 5. Tabelas Envers (_aud) para entidades operacionais criticas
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Todos os 21 @Index ausentes + idx_produtos_tenant_status + 5 UNIQUEs (idempotente via information_schema.STATISTICS)
DROP PROCEDURE IF EXISTS create_v23_indexes_and_uniques;
DELIMITER $$
CREATE PROCEDURE create_v23_indexes_and_uniques()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'despesas' AND index_name = 'idx_despesas_status_vencimento') THEN
    CREATE INDEX idx_despesas_status_vencimento ON despesas (status, data_vencimento);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'despesas' AND index_name = 'idx_despesas_tipo') THEN
    CREATE INDEX idx_despesas_tipo ON despesas (tipo_despesa_id);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'financial_audit_event' AND index_name = 'idx_fin_audit_alvo') THEN
    CREATE INDEX idx_fin_audit_alvo ON financial_audit_event (alvo_tipo, alvo_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'financial_audit_event' AND index_name = 'idx_fin_audit_evento_data') THEN
    CREATE INDEX idx_fin_audit_evento_data ON financial_audit_event (tipo_evento, criado_em);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'financial_audit_event' AND index_name = 'idx_fin_audit_ator') THEN
    CREATE INDEX idx_fin_audit_ator ON financial_audit_event (ator_login);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'financial_calculation' AND index_name = 'idx_fin_calc_tipo_data') THEN
    CREATE INDEX idx_fin_calc_tipo_data ON financial_calculation (tipo_calculo, criado_em);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'financial_calculation' AND index_name = 'idx_fin_calc_ator') THEN
    CREATE INDEX idx_fin_calc_ator ON financial_calculation (ator_login);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'financial_digital_document' AND index_name = 'idx_fin_doc_status_data') THEN
    CREATE INDEX idx_fin_doc_status_data ON financial_digital_document (status, gerado_em);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'financial_digital_document' AND index_name = 'idx_fin_doc_funcionario') THEN
    CREATE INDEX idx_fin_doc_funcionario ON financial_digital_document (funcionario_email);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'financial_digital_document' AND index_name = 'idx_fin_doc_referencia') THEN
    CREATE INDEX idx_fin_doc_referencia ON financial_digital_document (referencia);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'license_activation' AND index_name = 'idx_license_key_hash') THEN
    CREATE INDEX idx_license_key_hash ON license_activation (license_key_hash);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'license_activation' AND index_name = 'idx_license_device_hash') THEN
    CREATE INDEX idx_license_device_hash ON license_activation (device_hash);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND index_name = 'idx_produtos_status') THEN
    CREATE INDEX idx_produtos_status ON produtos (status);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND index_name = 'idx_produtos_descricao') THEN
    CREATE INDEX idx_produtos_descricao ON produtos (descricao);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND index_name = 'idx_produtos_codigo_barras') THEN
    CREATE INDEX idx_produtos_codigo_barras ON produtos (codigo_barras);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND index_name = 'idx_produtos_tenant_status') THEN
    CREATE INDEX idx_produtos_tenant_status ON produtos (empresa_id, filial_id, status);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'refresh_token' AND index_name = 'idx_refresh_token_hash') THEN
    CREATE UNIQUE INDEX idx_refresh_token_hash ON refresh_token (token_hash);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda' AND index_name = 'idx_venda_status_data') THEN
    CREATE INDEX idx_venda_status_data ON venda (status, data_venda);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda' AND index_name = 'idx_venda_cliente') THEN
    CREATE INDEX idx_venda_cliente ON venda (cliente_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda' AND index_name = 'idx_venda_usuario') THEN
    CREATE INDEX idx_venda_usuario ON venda (usuario_id);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda' AND index_name = 'idx_venda_idempotency') THEN
    CREATE INDEX idx_venda_idempotency ON venda (empresa_id, filial_id, idempotency_key);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda' AND index_name = 'idx_venda_recebimento_idempotency') THEN
    CREATE INDEX idx_venda_recebimento_idempotency ON venda (empresa_id, filial_id, recebimento_idempotency_key);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda' AND index_name = 'uk_venda_tenant_idemp') THEN
    ALTER TABLE venda ADD CONSTRAINT uk_venda_tenant_idemp UNIQUE (empresa_id, filial_id, idempotency_key);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'venda' AND index_name = 'uk_venda_tenant_rec_idemp') THEN
    ALTER TABLE venda ADD CONSTRAINT uk_venda_tenant_rec_idemp UNIQUE (empresa_id, filial_id, recebimento_idempotency_key);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'movimentacao_financeira' AND index_name = 'uk_mov_fin_tenant_idemp') THEN
    ALTER TABLE movimentacao_financeira ADD CONSTRAINT uk_mov_fin_tenant_idemp UNIQUE (empresa_id, filial_id, idempotency_key);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND index_name = 'uk_produtos_tenant_codigo_interno') THEN
    ALTER TABLE produtos ADD CONSTRAINT uk_produtos_tenant_codigo_interno UNIQUE (empresa_id, filial_id, codigo_interno);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND table_name = 'produtos' AND index_name = 'uk_produtos_tenant_codigo_barras') THEN
    ALTER TABLE produtos ADD CONSTRAINT uk_produtos_tenant_codigo_barras UNIQUE (empresa_id, filial_id, codigo_barras);
  END IF;
END $$
DELIMITER ;

CALL create_v23_indexes_and_uniques();
DROP PROCEDURE IF EXISTS create_v23_indexes_and_uniques;
