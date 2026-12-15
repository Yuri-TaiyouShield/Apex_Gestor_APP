-- ============================================================================
-- V34: Logistica - Ordem de Entrega, Volumes, Documentos, Cargas/Romaneios,
--      Paradas FIFO/LIFO e Expedicao/Carregamento
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Ordem de Entrega
CREATE TABLE IF NOT EXISTS logistica_ordem_entrega (
  id_logistica_ordem_entrega BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  numero_ordem VARCHAR(40) NOT NULL,
  qr_token_hash VARCHAR(64) NOT NULL,
  qr_token_salt VARCHAR(64) NOT NULL,
  venda_id BIGINT,
  agendamento_id BIGINT,
  separacao_lote_id BIGINT,
  cliente_id BIGINT NOT NULL,
  endereco_entrega_id BIGINT,
  regiao_id BIGINT,
  rota_id BIGINT,
  janela_id BIGINT,
  status VARCHAR(30) NOT NULL DEFAULT 'PENDENTE',
  cliente_nome VARCHAR(160),
  cliente_documento VARCHAR(24),
  destinatario_nome VARCHAR(120),
  destinatario_telefone VARCHAR(24),
  endereco_entrega_resumo VARCHAR(500),
  endereco_referencia VARCHAR(160),
  endereco_instrucoes_acesso VARCHAR(255),
  transporte_resumo VARCHAR(255),
  peso_total_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  volume_total_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000,
  quantidade_volumes INT NOT NULL DEFAULT 1,
  valor_frete DECIMAL(15,2) NOT NULL DEFAULT 0.00,
  data_programada DATE,
  janela_nome VARCHAR(80),
  observacao_motorista VARCHAR(500),
  instrucoes_manuseio VARCHAR(500),
  observacoes_internas VARCHAR(500),
  reimpressoes_count INT NOT NULL DEFAULT 0,
  emitida_em DATETIME NOT NULL,
  emitida_por_usuario_id BIGINT,
  emitida_por VARCHAR(80),
  idempotency_key VARCHAR(128),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_ordem_numero UNIQUE (empresa_id, filial_id, numero_ordem),
  CONSTRAINT uk_log_ordem_idemp UNIQUE (empresa_id, idempotency_key),
  CONSTRAINT uk_log_ordem_qr_hash UNIQUE (empresa_id, qr_token_hash)
);
CREATE INDEX IF NOT EXISTS idx_log_ordem_tenant_status ON logistica_ordem_entrega (empresa_id, filial_id, status, data_programada);
CREATE INDEX IF NOT EXISTS idx_log_ordem_tenant_cliente ON logistica_ordem_entrega (empresa_id, filial_id, cliente_id);
CREATE INDEX IF NOT EXISTS idx_log_ordem_tenant_agend ON logistica_ordem_entrega (empresa_id, filial_id, agendamento_id);
CREATE INDEX IF NOT EXISTS idx_log_ordem_tenant_lote ON logistica_ordem_entrega (empresa_id, filial_id, separacao_lote_id);

-- 2. Itens da Ordem de Entrega (rastreio por venda_id preservado mesmo em agrupamento multi-pedido)
CREATE TABLE IF NOT EXISTS logistica_ordem_entrega_item (
  id_logistica_ordem_entrega_item BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT NOT NULL,
  venda_id BIGINT NOT NULL,
  agendamento_id BIGINT,
  agendamento_item_id BIGINT,
  produto_id BIGINT NOT NULL,
  descricao_produto VARCHAR(180) NOT NULL,
  codigo_barras VARCHAR(64),
  unidade_medida VARCHAR(12) NOT NULL DEFAULT 'UN',
  quantidade_programada DECIMAL(15,4) NOT NULL,
  quantidade_carregada DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  quantidade_entregue DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  quantidade_retornada DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  peso_bruto_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  volume_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000,
  lote_produto VARCHAR(60),
  numero_serie VARCHAR(80),
  validade_produto DATE,
  fragil BOOLEAN NOT NULL DEFAULT FALSE,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_log_ordem_item_ordem FOREIGN KEY (ordem_entrega_id) REFERENCES logistica_ordem_entrega(id_logistica_ordem_entrega) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_log_ordem_item_ordem ON logistica_ordem_entrega_item (ordem_entrega_id);
CREATE INDEX IF NOT EXISTS idx_log_ordem_item_venda ON logistica_ordem_entrega_item (empresa_id, filial_id, venda_id);
CREATE INDEX IF NOT EXISTS idx_log_ordem_item_ag_item ON logistica_ordem_entrega_item (empresa_id, filial_id, agendamento_item_id);

-- 3. Volumes da Ordem de Entrega
CREATE TABLE IF NOT EXISTS logistica_ordem_volume (
  id_logistica_ordem_volume BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT NOT NULL,
  codigo_volume VARCHAR(64) NOT NULL,
  etiqueta_codigo VARCHAR(80) NOT NULL,
  numero_sequencia INT NOT NULL,
  total_volumes INT NOT NULL,
  peso_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  volume_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000,
  descricao VARCHAR(200),
  carregado BOOLEAN NOT NULL DEFAULT FALSE,
  carregado_em DATETIME,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_ordem_vol_cod UNIQUE (empresa_id, filial_id, codigo_volume),
  CONSTRAINT fk_log_ordem_vol_ordem FOREIGN KEY (ordem_entrega_id) REFERENCES logistica_ordem_entrega(id_logistica_ordem_entrega) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_log_ordem_vol_ordem ON logistica_ordem_volume (ordem_entrega_id);
CREATE INDEX IF NOT EXISTS idx_log_ordem_vol_etiqueta ON logistica_ordem_volume (empresa_id, filial_id, etiqueta_codigo);

-- 4. Documentos Relacionados a Ordem de Entrega
CREATE TABLE IF NOT EXISTS logistica_ordem_documento (
  id_logistica_ordem_documento BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT NOT NULL,
  tipo_documento VARCHAR(30) NOT NULL,
  referencia_id BIGINT,
  numero_documento VARCHAR(64),
  chave_acesso VARCHAR(64),
  observacao VARCHAR(255),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_log_ordem_doc_ordem FOREIGN KEY (ordem_entrega_id) REFERENCES logistica_ordem_entrega(id_logistica_ordem_entrega) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_log_ordem_doc_ordem ON logistica_ordem_documento (ordem_entrega_id);
CREATE INDEX IF NOT EXISTS idx_log_ordem_doc_ref ON logistica_ordem_documento (empresa_id, filial_id, tipo_documento, referencia_id);

-- 5. Carga / Romaneio / Manifesto
CREATE TABLE IF NOT EXISTS logistica_carga (
  id_logistica_carga BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  numero_romaneio VARCHAR(40) NOT NULL,
  codigo_manifesto VARCHAR(40) NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'PLANEJADA',
  veiculo_id BIGINT,
  motorista_id BIGINT,
  rota_id BIGINT,
  regiao_id BIGINT,
  data_programada DATE NOT NULL,
  horario_previsto_saida TIME,
  peso_total_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  volume_total_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000,
  volumes_totais INT NOT NULL DEFAULT 0,
  capacidade_peso_util_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  capacidade_volume_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000,
  capacidade_volumes_max INT NOT NULL DEFAULT 0,
  sobrecarga_autorizada BOOLEAN NOT NULL DEFAULT FALSE,
  sobrecarga_justificativa VARCHAR(500),
  sobrecarga_autorizada_por_usuario_id BIGINT,
  reimpressoes_count INT NOT NULL DEFAULT 0,
  saida_em DATETIME,
  saida_autorizada_por_usuario_id BIGINT,
  saida_idempotency_key VARCHAR(128),
  encerrada_em DATETIME,
  observacoes VARCHAR(500),
  idempotency_key VARCHAR(128),
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_carga_romaneio UNIQUE (empresa_id, filial_id, numero_romaneio),
  CONSTRAINT uk_log_carga_manifesto UNIQUE (empresa_id, filial_id, codigo_manifesto),
  CONSTRAINT uk_log_carga_idemp UNIQUE (empresa_id, idempotency_key),
  CONSTRAINT uk_log_carga_saida_idemp UNIQUE (empresa_id, saida_idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_log_carga_tenant_status ON logistica_carga (empresa_id, filial_id, status, data_programada);
CREATE INDEX IF NOT EXISTS idx_log_carga_veiculo ON logistica_carga (empresa_id, filial_id, veiculo_id, data_programada, status);
CREATE INDEX IF NOT EXISTS idx_log_carga_motorista ON logistica_carga (empresa_id, filial_id, motorista_id, data_programada, status);

-- 6. Ajudantes da Carga
CREATE TABLE IF NOT EXISTS logistica_carga_ajudante (
  id_logistica_carga_ajudante BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  carga_id BIGINT NOT NULL,
  ajudante_id BIGINT NOT NULL,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_carga_ajudante UNIQUE (carga_id, ajudante_id),
  CONSTRAINT fk_log_carga_ajud_carga FOREIGN KEY (carga_id) REFERENCES logistica_carga(id_logistica_carga) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_log_carga_ajud_tenant ON logistica_carga_ajudante (empresa_id, filial_id, carga_id);

-- 7. Paradas da Carga (FIFO entrega vs LIFO carregamento)
CREATE TABLE IF NOT EXISTS logistica_carga_parada (
  id_logistica_carga_parada BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  carga_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT NOT NULL,
  sequencia_entrega_fifo INT NOT NULL,
  ordem_carregamento_lifo INT NOT NULL,
  cliente_id BIGINT NOT NULL,
  endereco_resumo VARCHAR(500),
  horario_previsto TIME,
  prioridade INT NOT NULL DEFAULT 100,
  status_parada VARCHAR(30) NOT NULL DEFAULT 'PENDENTE',
  carregada BOOLEAN NOT NULL DEFAULT FALSE,
  chegada_em DATETIME,
  concluida_em DATETIME,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_carga_parada_ordem UNIQUE (carga_id, ordem_entrega_id),
  CONSTRAINT fk_log_carga_parada_carga FOREIGN KEY (carga_id) REFERENCES logistica_carga(id_logistica_carga) ON DELETE CASCADE,
  CONSTRAINT fk_log_carga_parada_oe FOREIGN KEY (ordem_entrega_id) REFERENCES logistica_ordem_entrega(id_logistica_ordem_entrega) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS idx_log_carga_parada_carga ON logistica_carga_parada (empresa_id, filial_id, carga_id, sequencia_entrega_fifo);
CREATE INDEX IF NOT EXISTS idx_log_carga_parada_oe ON logistica_carga_parada (empresa_id, filial_id, ordem_entrega_id);

-- 8. Registros de Carregamento na Expedicao (conferencia/bipagem de saida)
CREATE TABLE IF NOT EXISTS logistica_carregamento_registro (
  id_logistica_carregamento_registro BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  carga_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT NOT NULL,
  volume_id BIGINT,
  produto_id BIGINT,
  codigo_barras_lido VARCHAR(80),
  quantidade_carregada DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  divergencia VARCHAR(255),
  observacao VARCHAR(255),
  operador_usuario_id BIGINT,
  iniciado_em DATETIME NOT NULL,
  concluido_em DATETIME,
  idempotency_key VARCHAR(128),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_carreg_reg_idemp UNIQUE (empresa_id, idempotency_key),
  CONSTRAINT fk_log_carreg_reg_carga FOREIGN KEY (carga_id) REFERENCES logistica_carga(id_logistica_carga) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_log_carreg_reg_carga ON logistica_carregamento_registro (empresa_id, filial_id, carga_id, ordem_entrega_id);
