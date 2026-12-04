-- ============================================================================
-- V24: Integridade Referencial (Foreign Keys) no Nucleo Operacional (MySQL)
-- Dialeto: MySQL 8.4+
-- ============================================================================

DROP PROCEDURE IF EXISTS apply_v24_operational_fks;
DELIMITER $$
CREATE PROCEDURE apply_v24_operational_fks()
BEGIN
  -- Sanitizacao segura apenas para referencias nullable orfas preexistentes
  UPDATE produtos SET fornecedor_id = NULL
   WHERE fornecedor_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM fornecedor f WHERE f.id_fornecedor = produtos.fornecedor_id);
  UPDATE caixa_sessao SET terminal_id = NULL
   WHERE terminal_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM caixa_terminal t WHERE t.id_caixa_terminal = caixa_sessao.terminal_id);
  UPDATE caixa_movimentacao SET forma_pagamento_id = NULL
   WHERE forma_pagamento_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM formas_pagamento fp WHERE fp.id_forma_pagamento = caixa_movimentacao.forma_pagamento_id);
  UPDATE venda SET condicao_pagamento_id = NULL
   WHERE condicao_pagamento_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM condicoes_pagamento cp WHERE cp.id_condicao_pagamento = venda.condicao_pagamento_id);
  UPDATE venda SET forma_pagamento_real_id = NULL
   WHERE forma_pagamento_real_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM formas_pagamento fp WHERE fp.id_forma_pagamento = venda.forma_pagamento_real_id);
  UPDATE venda SET venda_original_id = NULL
   WHERE venda_original_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM (SELECT id_venda FROM venda) v2 WHERE v2.id_venda = venda.venda_original_id);
  UPDATE venda_formas_pagamento SET credito_id = NULL
   WHERE credito_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM credito_cliente cc WHERE cc.id_credito = venda_formas_pagamento.credito_id);
  UPDATE venda_devolucao_item SET produto_novo_id = NULL
   WHERE produto_novo_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM produtos p WHERE p.id_produto = venda_devolucao_item.produto_novo_id);
  UPDATE conta_receber SET cliente_id = NULL
   WHERE cliente_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM cliente c WHERE c.id_cliente = conta_receber.cliente_id);
  UPDATE conta_receber SET venda_pagamento_id = NULL
   WHERE venda_pagamento_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM venda_formas_pagamento vfp WHERE vfp.id_venda_pagamento = conta_receber.venda_pagamento_id);
  UPDATE conta_pagar SET fornecedor_id = NULL
   WHERE fornecedor_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM fornecedor f WHERE f.id_fornecedor = conta_pagar.fornecedor_id);
  UPDATE conta_pagar SET nf_entrada_id = NULL
   WHERE nf_entrada_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM nota_fiscal_entrada nf WHERE nf.id_nf_entrada = conta_pagar.nf_entrada_id);
  UPDATE conciliacao_financeira_item SET movimentacao_vinculada_id = NULL
   WHERE movimentacao_vinculada_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM movimentacao_financeira mf WHERE mf.id_movimentacao_financeira = conciliacao_financeira_item.movimentacao_vinculada_id);

  -- Tenant & IAM
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'filial' AND constraint_name = 'fk_filial_empresa') THEN
    ALTER TABLE filial ADD CONSTRAINT fk_filial_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id_empresa) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'usuario' AND constraint_name = 'fk_usuario_perfil') THEN
    ALTER TABLE usuario ADD CONSTRAINT fk_usuario_perfil FOREIGN KEY (perfil_id) REFERENCES perfil(id_perfil) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'usuario_filial' AND constraint_name = 'fk_uf_usuario') THEN
    ALTER TABLE usuario_filial ADD CONSTRAINT fk_uf_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id_usuario) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'usuario_filial' AND constraint_name = 'fk_uf_empresa') THEN
    ALTER TABLE usuario_filial ADD CONSTRAINT fk_uf_empresa FOREIGN KEY (empresa_id) REFERENCES empresa(id_empresa) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'usuario_filial' AND constraint_name = 'fk_uf_filial') THEN
    ALTER TABLE usuario_filial ADD CONSTRAINT fk_uf_filial FOREIGN KEY (filial_id) REFERENCES filial(id_filial) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'menu_perfil' AND constraint_name = 'fk_menu_perfil_menu') THEN
    ALTER TABLE menu_perfil ADD CONSTRAINT fk_menu_perfil_menu FOREIGN KEY (menu_id) REFERENCES menu(id_menu) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'menu_perfil' AND constraint_name = 'fk_menu_perfil_perfil') THEN
    ALTER TABLE menu_perfil ADD CONSTRAINT fk_menu_perfil_perfil FOREIGN KEY (perfil_id) REFERENCES perfil(id_perfil) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'refresh_token' AND constraint_name = 'fk_refresh_token_usuario') THEN
    ALTER TABLE refresh_token ADD CONSTRAINT fk_refresh_token_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id_usuario) ON DELETE CASCADE;
  END IF;

  -- Cadastros & Catalogo
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'cliente_endereco' AND constraint_name = 'fk_cliente_end_cliente') THEN
    ALTER TABLE cliente_endereco ADD CONSTRAINT fk_cliente_end_cliente FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'cliente_endereco' AND constraint_name = 'fk_cliente_end_endereco') THEN
    ALTER TABLE cliente_endereco ADD CONSTRAINT fk_cliente_end_endereco FOREIGN KEY (endereco_id) REFERENCES endereco(id_endereco) ON DELETE CASCADE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'fornecedor' AND constraint_name = 'fk_fornecedor_endereco') THEN
    ALTER TABLE fornecedor ADD CONSTRAINT fk_fornecedor_endereco FOREIGN KEY (endereco_id) REFERENCES endereco(id_endereco) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'produtos' AND constraint_name = 'fk_produtos_categoria') THEN
    ALTER TABLE produtos ADD CONSTRAINT fk_produtos_categoria FOREIGN KEY (categoria_id) REFERENCES categoria(id_categoria) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'produtos' AND constraint_name = 'fk_produtos_fornecedor') THEN
    ALTER TABLE produtos ADD CONSTRAINT fk_produtos_fornecedor FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id_fornecedor) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'produto_fornecedor' AND constraint_name = 'fk_prod_forn_fornecedor') THEN
    ALTER TABLE produto_fornecedor ADD CONSTRAINT fk_prod_forn_fornecedor FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id_fornecedor) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'produto_fornecedor' AND constraint_name = 'fk_prod_forn_produto') THEN
    ALTER TABLE produto_fornecedor ADD CONSTRAINT fk_prod_forn_produto FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
  END IF;

  -- Estoque & Compras (NF-e Entrada)
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'estoque_movimentacao' AND constraint_name = 'fk_estoque_mov_produto') THEN
    ALTER TABLE estoque_movimentacao ADD CONSTRAINT fk_estoque_mov_produto FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'nota_fiscal_entrada' AND constraint_name = 'fk_nf_entrada_fornecedor') THEN
    ALTER TABLE nota_fiscal_entrada ADD CONSTRAINT fk_nf_entrada_fornecedor FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id_fornecedor) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND constraint_name = 'fk_item_nf_entrada') THEN
    ALTER TABLE item_nota_fiscal ADD CONSTRAINT fk_item_nf_entrada FOREIGN KEY (nf_entrada_id) REFERENCES nota_fiscal_entrada(id_nf_entrada) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'item_nota_fiscal' AND constraint_name = 'fk_item_nf_produto') THEN
    ALTER TABLE item_nota_fiscal ADD CONSTRAINT fk_item_nf_produto FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
  END IF;

  -- Caixa, Vendas & Devolucoes
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'caixa_operacao_filial' AND constraint_name = 'fk_caixa_op_filial') THEN
    ALTER TABLE caixa_operacao_filial ADD CONSTRAINT fk_caixa_op_filial FOREIGN KEY (filial_id) REFERENCES filial(id_filial) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'caixa_terminal' AND constraint_name = 'fk_caixa_term_filial') THEN
    ALTER TABLE caixa_terminal ADD CONSTRAINT fk_caixa_term_filial FOREIGN KEY (filial_id) REFERENCES filial(id_filial) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'caixa_sessao' AND constraint_name = 'fk_caixa_sessao_op') THEN
    ALTER TABLE caixa_sessao ADD CONSTRAINT fk_caixa_sessao_op FOREIGN KEY (operacao_filial_id) REFERENCES caixa_operacao_filial(id_caixa_operacao) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'caixa_sessao' AND constraint_name = 'fk_caixa_sessao_term') THEN
    ALTER TABLE caixa_sessao ADD CONSTRAINT fk_caixa_sessao_term FOREIGN KEY (terminal_id) REFERENCES caixa_terminal(id_caixa_terminal) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'caixa_movimentacao' AND constraint_name = 'fk_caixa_mov_forma_pag') THEN
    ALTER TABLE caixa_movimentacao ADD CONSTRAINT fk_caixa_mov_forma_pag FOREIGN KEY (forma_pagamento_id) REFERENCES formas_pagamento(id_forma_pagamento) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda' AND constraint_name = 'fk_venda_usuario') THEN
    ALTER TABLE venda ADD CONSTRAINT fk_venda_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id_usuario) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda' AND constraint_name = 'fk_venda_cliente') THEN
    ALTER TABLE venda ADD CONSTRAINT fk_venda_cliente FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda' AND constraint_name = 'fk_venda_caixa') THEN
    ALTER TABLE venda ADD CONSTRAINT fk_venda_caixa FOREIGN KEY (caixa_sessao_id) REFERENCES caixa_sessao(id_caixa_sessao) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda' AND constraint_name = 'fk_venda_cond_pag') THEN
    ALTER TABLE venda ADD CONSTRAINT fk_venda_cond_pag FOREIGN KEY (condicao_pagamento_id) REFERENCES condicoes_pagamento(id_condicao_pagamento) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda' AND constraint_name = 'fk_venda_forma_real') THEN
    ALTER TABLE venda ADD CONSTRAINT fk_venda_forma_real FOREIGN KEY (forma_pagamento_real_id) REFERENCES formas_pagamento(id_forma_pagamento) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda' AND constraint_name = 'fk_venda_original') THEN
    ALTER TABLE venda ADD CONSTRAINT fk_venda_original FOREIGN KEY (venda_original_id) REFERENCES venda(id_venda) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'produto_venda' AND constraint_name = 'fk_prod_venda_produto') THEN
    ALTER TABLE produto_venda ADD CONSTRAINT fk_prod_venda_produto FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'produto_venda' AND constraint_name = 'fk_prod_venda_venda') THEN
    ALTER TABLE produto_venda ADD CONSTRAINT fk_prod_venda_venda FOREIGN KEY (venda_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND constraint_name = 'fk_vfp_venda') THEN
    ALTER TABLE venda_formas_pagamento ADD CONSTRAINT fk_vfp_venda FOREIGN KEY (venda_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND constraint_name = 'fk_vfp_forma') THEN
    ALTER TABLE venda_formas_pagamento ADD CONSTRAINT fk_vfp_forma FOREIGN KEY (forma_pagamento_id) REFERENCES formas_pagamento(id_forma_pagamento) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda_formas_pagamento' AND constraint_name = 'fk_vfp_credito') THEN
    ALTER TABLE venda_formas_pagamento ADD CONSTRAINT fk_vfp_credito FOREIGN KEY (credito_id) REFERENCES credito_cliente(id_credito) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda_evento' AND constraint_name = 'fk_venda_evento_venda') THEN
    ALTER TABLE venda_evento ADD CONSTRAINT fk_venda_evento_venda FOREIGN KEY (venda_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda_devolucao' AND constraint_name = 'fk_venda_devolucao_venda') THEN
    ALTER TABLE venda_devolucao ADD CONSTRAINT fk_venda_devolucao_venda FOREIGN KEY (venda_original_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda_devolucao_item' AND constraint_name = 'fk_dev_item_prod_orig') THEN
    ALTER TABLE venda_devolucao_item ADD CONSTRAINT fk_dev_item_prod_orig FOREIGN KEY (produto_original_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'venda_devolucao_item' AND constraint_name = 'fk_dev_item_prod_novo') THEN
    ALTER TABLE venda_devolucao_item ADD CONSTRAINT fk_dev_item_prod_novo FOREIGN KEY (produto_novo_id) REFERENCES produtos(id_produto) ON DELETE SET NULL;
  END IF;

  -- Financeiro
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'despesas' AND constraint_name = 'fk_despesas_tipo') THEN
    ALTER TABLE despesas ADD CONSTRAINT fk_despesas_tipo FOREIGN KEY (tipo_despesa_id) REFERENCES tipo_despesa(id_tipo_despesa) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'conta_receber' AND constraint_name = 'fk_cr_venda') THEN
    ALTER TABLE conta_receber ADD CONSTRAINT fk_cr_venda FOREIGN KEY (venda_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'conta_receber' AND constraint_name = 'fk_cr_cliente') THEN
    ALTER TABLE conta_receber ADD CONSTRAINT fk_cr_cliente FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'conta_receber' AND constraint_name = 'fk_cr_vfp') THEN
    ALTER TABLE conta_receber ADD CONSTRAINT fk_cr_vfp FOREIGN KEY (venda_pagamento_id) REFERENCES venda_formas_pagamento(id_venda_pagamento) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'conta_pagar' AND constraint_name = 'fk_cp_fornecedor') THEN
    ALTER TABLE conta_pagar ADD CONSTRAINT fk_cp_fornecedor FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id_fornecedor) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'conta_pagar' AND constraint_name = 'fk_cp_nf_entrada') THEN
    ALTER TABLE conta_pagar ADD CONSTRAINT fk_cp_nf_entrada FOREIGN KEY (nf_entrada_id) REFERENCES nota_fiscal_entrada(id_nf_entrada) ON DELETE SET NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'credito_cliente' AND constraint_name = 'fk_credito_cliente') THEN
    ALTER TABLE credito_cliente ADD CONSTRAINT fk_credito_cliente FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'movimentacao_financeira' AND constraint_name = 'fk_mov_fin_conta') THEN
    ALTER TABLE movimentacao_financeira ADD CONSTRAINT fk_mov_fin_conta FOREIGN KEY (conta_financeira_id) REFERENCES conta_financeira(id_conta_financeira) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'conciliacao_financeira_item' AND constraint_name = 'fk_conc_conta') THEN
    ALTER TABLE conciliacao_financeira_item ADD CONSTRAINT fk_conc_conta FOREIGN KEY (conta_financeira_id) REFERENCES conta_financeira(id_conta_financeira) ON DELETE RESTRICT;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS WHERE constraint_schema = DATABASE() AND table_name = 'conciliacao_financeira_item' AND constraint_name = 'fk_conc_mov') THEN
    ALTER TABLE conciliacao_financeira_item ADD CONSTRAINT fk_conc_mov FOREIGN KEY (movimentacao_vinculada_id) REFERENCES movimentacao_financeira(id_movimentacao_financeira) ON DELETE SET NULL;
  END IF;
END $$
DELIMITER ;

CALL apply_v24_operational_fks();
DROP PROCEDURE IF EXISTS apply_v24_operational_fks;
