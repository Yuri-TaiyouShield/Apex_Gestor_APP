-- ============================================================================
-- V24: Integridade Referencial (Foreign Keys) no Nucleo Operacional (H2)
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- Tenant & IAM
ALTER TABLE filial ADD CONSTRAINT IF NOT EXISTS fk_filial_empresa
  FOREIGN KEY (empresa_id) REFERENCES empresa(id_empresa) ON DELETE RESTRICT;
ALTER TABLE usuario ADD CONSTRAINT IF NOT EXISTS fk_usuario_perfil
  FOREIGN KEY (perfil_id) REFERENCES perfil(id_perfil) ON DELETE RESTRICT;
ALTER TABLE usuario_filial ADD CONSTRAINT IF NOT EXISTS fk_uf_usuario
  FOREIGN KEY (usuario_id) REFERENCES usuario(id_usuario) ON DELETE CASCADE;
ALTER TABLE usuario_filial ADD CONSTRAINT IF NOT EXISTS fk_uf_empresa
  FOREIGN KEY (empresa_id) REFERENCES empresa(id_empresa) ON DELETE RESTRICT;
ALTER TABLE usuario_filial ADD CONSTRAINT IF NOT EXISTS fk_uf_filial
  FOREIGN KEY (filial_id) REFERENCES filial(id_filial) ON DELETE RESTRICT;
ALTER TABLE menu_perfil ADD CONSTRAINT IF NOT EXISTS fk_menu_perfil_menu
  FOREIGN KEY (menu_id) REFERENCES menu(id_menu) ON DELETE CASCADE;
ALTER TABLE menu_perfil ADD CONSTRAINT IF NOT EXISTS fk_menu_perfil_perfil
  FOREIGN KEY (perfil_id) REFERENCES perfil(id_perfil) ON DELETE CASCADE;
ALTER TABLE refresh_token ADD CONSTRAINT IF NOT EXISTS fk_refresh_token_usuario
  FOREIGN KEY (usuario_id) REFERENCES usuario(id_usuario) ON DELETE CASCADE;

-- Cadastros & Catalogo
ALTER TABLE cliente_endereco ADD CONSTRAINT IF NOT EXISTS fk_cliente_end_cliente
  FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente) ON DELETE CASCADE;
ALTER TABLE cliente_endereco ADD CONSTRAINT IF NOT EXISTS fk_cliente_end_endereco
  FOREIGN KEY (endereco_id) REFERENCES endereco(id_endereco) ON DELETE CASCADE;
ALTER TABLE fornecedor ADD CONSTRAINT IF NOT EXISTS fk_fornecedor_endereco
  FOREIGN KEY (endereco_id) REFERENCES endereco(id_endereco) ON DELETE RESTRICT;
ALTER TABLE produtos ADD CONSTRAINT IF NOT EXISTS fk_produtos_categoria
  FOREIGN KEY (categoria_id) REFERENCES categoria(id_categoria) ON DELETE RESTRICT;
ALTER TABLE produtos ADD CONSTRAINT IF NOT EXISTS fk_produtos_fornecedor
  FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id_fornecedor) ON DELETE SET NULL;
ALTER TABLE produto_fornecedor ADD CONSTRAINT IF NOT EXISTS fk_prod_forn_fornecedor
  FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id_fornecedor) ON DELETE RESTRICT;
ALTER TABLE produto_fornecedor ADD CONSTRAINT IF NOT EXISTS fk_prod_forn_produto
  FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;

-- Estoque & Compras (NF-e Entrada)
ALTER TABLE estoque_movimentacao ADD CONSTRAINT IF NOT EXISTS fk_estoque_mov_produto
  FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
ALTER TABLE nota_fiscal_entrada ADD CONSTRAINT IF NOT EXISTS fk_nf_entrada_fornecedor
  FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id_fornecedor) ON DELETE RESTRICT;
ALTER TABLE item_nota_fiscal ADD CONSTRAINT IF NOT EXISTS fk_item_nf_entrada
  FOREIGN KEY (nf_entrada_id) REFERENCES nota_fiscal_entrada(id_nf_entrada) ON DELETE RESTRICT;
ALTER TABLE item_nota_fiscal ADD CONSTRAINT IF NOT EXISTS fk_item_nf_produto
  FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;

-- Caixa, Vendas & Devolucoes
ALTER TABLE caixa_operacao_filial ADD CONSTRAINT IF NOT EXISTS fk_caixa_op_filial
  FOREIGN KEY (filial_id) REFERENCES filial(id_filial) ON DELETE RESTRICT;
ALTER TABLE caixa_terminal ADD CONSTRAINT IF NOT EXISTS fk_caixa_term_filial
  FOREIGN KEY (filial_id) REFERENCES filial(id_filial) ON DELETE RESTRICT;
ALTER TABLE caixa_sessao ADD CONSTRAINT IF NOT EXISTS fk_caixa_sessao_op
  FOREIGN KEY (operacao_filial_id) REFERENCES caixa_operacao_filial(id_caixa_operacao) ON DELETE RESTRICT;
ALTER TABLE caixa_sessao ADD CONSTRAINT IF NOT EXISTS fk_caixa_sessao_term
  FOREIGN KEY (terminal_id) REFERENCES caixa_terminal(id_caixa_terminal) ON DELETE SET NULL;
ALTER TABLE caixa_movimentacao ADD CONSTRAINT IF NOT EXISTS fk_caixa_mov_forma_pag
  FOREIGN KEY (forma_pagamento_id) REFERENCES formas_pagamento(id_forma_pagamento) ON DELETE SET NULL;
ALTER TABLE venda ADD CONSTRAINT IF NOT EXISTS fk_venda_usuario
  FOREIGN KEY (usuario_id) REFERENCES usuario(id_usuario) ON DELETE RESTRICT;
ALTER TABLE venda ADD CONSTRAINT IF NOT EXISTS fk_venda_cliente
  FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente) ON DELETE RESTRICT;
ALTER TABLE venda ADD CONSTRAINT IF NOT EXISTS fk_venda_caixa
  FOREIGN KEY (caixa_sessao_id) REFERENCES caixa_sessao(id_caixa_sessao) ON DELETE RESTRICT;
ALTER TABLE venda ADD CONSTRAINT IF NOT EXISTS fk_venda_cond_pag
  FOREIGN KEY (condicao_pagamento_id) REFERENCES condicoes_pagamento(id_condicao_pagamento) ON DELETE SET NULL;
ALTER TABLE venda ADD CONSTRAINT IF NOT EXISTS fk_venda_forma_real
  FOREIGN KEY (forma_pagamento_real_id) REFERENCES formas_pagamento(id_forma_pagamento) ON DELETE SET NULL;
ALTER TABLE venda ADD CONSTRAINT IF NOT EXISTS fk_venda_original
  FOREIGN KEY (venda_original_id) REFERENCES venda(id_venda) ON DELETE SET NULL;
ALTER TABLE produto_venda ADD CONSTRAINT IF NOT EXISTS fk_prod_venda_produto
  FOREIGN KEY (produto_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
ALTER TABLE produto_venda ADD CONSTRAINT IF NOT EXISTS fk_prod_venda_venda
  FOREIGN KEY (venda_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
ALTER TABLE venda_formas_pagamento ADD CONSTRAINT IF NOT EXISTS fk_vfp_venda
  FOREIGN KEY (venda_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
ALTER TABLE venda_formas_pagamento ADD CONSTRAINT IF NOT EXISTS fk_vfp_forma
  FOREIGN KEY (forma_pagamento_id) REFERENCES formas_pagamento(id_forma_pagamento) ON DELETE RESTRICT;
ALTER TABLE venda_formas_pagamento ADD CONSTRAINT IF NOT EXISTS fk_vfp_credito
  FOREIGN KEY (credito_id) REFERENCES credito_cliente(id_credito) ON DELETE SET NULL;
ALTER TABLE venda_evento ADD CONSTRAINT IF NOT EXISTS fk_venda_evento_venda
  FOREIGN KEY (venda_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
ALTER TABLE venda_devolucao ADD CONSTRAINT IF NOT EXISTS fk_venda_devolucao_venda
  FOREIGN KEY (venda_original_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
ALTER TABLE venda_devolucao_item ADD CONSTRAINT IF NOT EXISTS fk_dev_item_prod_orig
  FOREIGN KEY (produto_original_id) REFERENCES produtos(id_produto) ON DELETE RESTRICT;
ALTER TABLE venda_devolucao_item ADD CONSTRAINT IF NOT EXISTS fk_dev_item_prod_novo
  FOREIGN KEY (produto_novo_id) REFERENCES produtos(id_produto) ON DELETE SET NULL;

-- Financeiro
ALTER TABLE despesas ADD CONSTRAINT IF NOT EXISTS fk_despesas_tipo
  FOREIGN KEY (tipo_despesa_id) REFERENCES tipo_despesa(id_tipo_despesa) ON DELETE RESTRICT;
ALTER TABLE conta_receber ADD CONSTRAINT IF NOT EXISTS fk_cr_venda
  FOREIGN KEY (venda_id) REFERENCES venda(id_venda) ON DELETE RESTRICT;
ALTER TABLE conta_receber ADD CONSTRAINT IF NOT EXISTS fk_cr_cliente
  FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente) ON DELETE SET NULL;
ALTER TABLE conta_receber ADD CONSTRAINT IF NOT EXISTS fk_cr_vfp
  FOREIGN KEY (venda_pagamento_id) REFERENCES venda_formas_pagamento(id_venda_pagamento) ON DELETE SET NULL;
ALTER TABLE conta_pagar ADD CONSTRAINT IF NOT EXISTS fk_cp_fornecedor
  FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id_fornecedor) ON DELETE SET NULL;
ALTER TABLE conta_pagar ADD CONSTRAINT IF NOT EXISTS fk_cp_nf_entrada
  FOREIGN KEY (nf_entrada_id) REFERENCES nota_fiscal_entrada(id_nf_entrada) ON DELETE SET NULL;
ALTER TABLE credito_cliente ADD CONSTRAINT IF NOT EXISTS fk_credito_cliente
  FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente) ON DELETE RESTRICT;
ALTER TABLE movimentacao_financeira ADD CONSTRAINT IF NOT EXISTS fk_mov_fin_conta
  FOREIGN KEY (conta_financeira_id) REFERENCES conta_financeira(id_conta_financeira) ON DELETE RESTRICT;
ALTER TABLE conciliacao_financeira_item ADD CONSTRAINT IF NOT EXISTS fk_conc_conta
  FOREIGN KEY (conta_financeira_id) REFERENCES conta_financeira(id_conta_financeira) ON DELETE RESTRICT;
ALTER TABLE conciliacao_financeira_item ADD CONSTRAINT IF NOT EXISTS fk_conc_mov
  FOREIGN KEY (movimentacao_vinculada_id) REFERENCES movimentacao_financeira(id_movimentacao_financeira) ON DELETE SET NULL;
